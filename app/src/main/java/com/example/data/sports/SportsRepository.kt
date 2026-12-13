package com.example.data.sports

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.example.data.cache.PermanentSportsRegistry
import com.example.data.sports.providers.CloudflareVerificationManager
import com.example.data.sports.providers.CloudflareVerificationUiState
import com.example.data.sports.providers.EspnLeagueDataHelper
import com.example.data.sports.providers.EspnScoreboardClient
import com.example.data.sports.providers.FootballProvider
import com.example.data.sports.providers.LiveSoccerTvClient
import java.io.File
import java.time.Clock
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/**
 * High-speed Live Sports Repository with stale-while-revalidate local caching.
 * - Loads today's cached matches immediately on cold start (<100ms) while refreshing live scores.
 * - Streams Today's soccer/all batch immediately for instant first paint, then fills Yesterday/Tomorrow.
 * - Preserves Yesterday & Tomorrow fixtures across lightweight 2-request live polls.
 */
class SportsRepository(
    private val context: Context,
    private val providers: List<SportsProvider>,
    private val clock: Clock = Clock.systemUTC(),
    private val espnClient: EspnScoreboardClient? = null,
    private val liveSoccerTvClient: LiveSoccerTvClient? = null,
    private val cloudflareVerificationManager: CloudflareVerificationManager? = null,
    private val precomputedCoverageRepository: PrecomputedCoverageRepository? = null,
    private val liveSoccerTvGuideStore: LiveSoccerTvGuideStore = LiveSoccerTvGuideStore(context, clock)
) {
    private val fetchMutex = Mutex()
    private val liveSoccerTvMutex = Mutex()
    private val cacheJson = Json { ignoreUnknownKeys = true; isLenient = true }
    private val summaryCache = ConcurrentHashMap<String, Pair<Long, MatchSummaryDetails>>()
    private val leagueStandingsCache = ConcurrentHashMap<String, Pair<Long, List<StandingsGroup>>>()
    private val leagueDetailsCache = ConcurrentHashMap<String, Pair<Long, LeagueDetailsData>>()
    private val teamProfileCache = ConcurrentHashMap<String, Pair<Long, TeamProfileData>>()
    private val playerProfileCache = ConcurrentHashMap<String, Pair<Long, PlayerProfileData>>()
    private val directoryMutex = Mutex()
    private val permanentRegistry = PermanentSportsRegistry(context)
    private val cacheFile: File get() = File(context.filesDir, CACHE_FILENAME)
    private val legacyCacheFile: File get() = File(context.cacheDir, CACHE_FILENAME)
    private val leagueDirectoryCacheFile: File get() = File(context.filesDir, LEAGUE_DIRECTORY_CACHE_FILENAME)

    @Volatile
    private var activeZone: ZoneId = ZoneId.systemDefault()

    @Volatile
    private var prioritizedLeagues: Set<String> = emptySet()

    @Volatile
    private var favoriteTeams: Set<String> = emptySet()

    @Volatile
    private var lastFullMultiDayFetchMs: Long = 0L

    @Volatile
    private var lastDiskCacheWriteMs: Long = 0L

    @Volatile
    private var lastRefreshCompletedMs: Long = 0L

    @Volatile
    private var cachedYesterdayEvents: List<SportEvent> = emptyList()

    @Volatile
    private var cachedFutureEvents: List<SportEvent> = emptyList()

    // Remembers exact per-event (competitionName, leagueSlug) resolved from specific league
    // feeds so lightweight soccer/all live polls never downgrade them to "International Football".
    private val resolvedCompetitionByEventId = ConcurrentHashMap<String, Pair<String, String?>>()

    private fun isGenericFallbackCompetition(competitionName: String, leagueSlug: String?): Boolean {
        val normName = competitionName.trim()
        val normSlug = leagueSlug?.trim()?.lowercase().orEmpty()
        return normName.isBlank() ||
            normName.equals("International Football", ignoreCase = true) ||
            normName.equals("Football", ignoreCase = true) ||
            normName.equals("All Soccer", ignoreCase = true) ||
            (normSlug == "all" && normName.equals("International Football", ignoreCase = true))
    }

    private fun recordOrPreserveCompetition(incoming: SportEvent, existing: SportEvent? = null): SportEvent {
        val enrichedIncoming = permanentRegistry.enrichEvent(incoming)
        val incomingIsGeneric = isGenericFallbackCompetition(enrichedIncoming.competitionName, enrichedIncoming.leagueSlug)
        val mergedWithIdentity = if (!incomingIsGeneric) {
            resolvedCompetitionByEventId[enrichedIncoming.id] = enrichedIncoming.competitionName to enrichedIncoming.leagueSlug
            enrichedIncoming
        } else {
            val knownFromExisting = existing?.takeUnless {
                isGenericFallbackCompetition(it.competitionName, it.leagueSlug)
            }?.let { it.competitionName to it.leagueSlug }
            val known = knownFromExisting
                ?: resolvedCompetitionByEventId[enrichedIncoming.id]
                ?: permanentRegistry.lookupCompetition(enrichedIncoming.id)?.let { it.competitionName to it.leagueSlug }
            if (known != null) {
                enrichedIncoming.copy(
                    competitionName = known.first,
                    leagueSlug = known.second?.takeIf { it.isNotBlank() } ?: enrichedIncoming.leagueSlug
                )
            } else {
                enrichedIncoming
            }
        }
        return if (existing != null && existing.broadcastChannels.size > mergedWithIdentity.broadcastChannels.size) {
            mergedWithIdentity.copy(
                broadcastChannels = (mergedWithIdentity.broadcastChannels + existing.broadcastChannels).distinct(),
                highlights = mergedWithIdentity.highlights.ifEmpty { existing.highlights }
            )
        } else {
            mergedWithIdentity
        }
    }

    private val _liveSoccerTvChannelsByEventId = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val liveSoccerTvChannelsByEventId: StateFlow<Map<String, List<String>>> =
        _liveSoccerTvChannelsByEventId.asStateFlow()

    private val _liveSoccerTvFetchingEventIds = MutableStateFlow<Set<String>>(emptySet())
    val liveSoccerTvFetchingEventIds: StateFlow<Set<String>> =
        _liveSoccerTvFetchingEventIds.asStateFlow()

    val tvGuideUpdateState: StateFlow<TvGuideUpdateUiState> = liveSoccerTvGuideStore.uiState

    private val _snapshot = MutableStateFlow(
        SportsFeedSnapshot(
            ethiopianDateIso = SportsDateFilter.todayInZone(activeZone, clock).toString(),
            fetchedAtEpochMs = null,
            liveNow = emptyList(),
            upcomingToday = emptyList(),
            incomingGames = emptyList(),
            finishedToday = emptyList(),
            isLoading = false
        )
    )
    val snapshot: StateFlow<SportsFeedSnapshot> = _snapshot.asStateFlow()

    fun hasFreshSnapshotWithin(windowMs: Long): Boolean {
        val snap = _snapshot.value
        val fetchedAt = maxOf(snap.fetchedAtEpochMs ?: 0L, lastRefreshCompletedMs)
        if (fetchedAt <= 0L) return false
        return !snap.isStale && (clock.millis() - fetchedAt) < windowMs
    }

    fun updateZone(zone: ZoneId) {
        if (activeZone != zone) {
            activeZone = zone
            lastFullMultiDayFetchMs = 0L
        }
    }

    fun updateLookupPriorities(pinnedLeagues: Set<String>, favoriteTeams: Set<String>) {
        this.prioritizedLeagues = pinnedLeagues
        this.favoriteTeams = favoriteTeams
        val resolvedPinned = pinnedLeagues.mapNotNull { name ->
            val slug = EspnScoreboardClient.resolveSoccerSlugByName(name) ?: return@mapNotNull null
            slug to name
        }
        providers.filterIsInstance<FootballProvider>().forEach { provider ->
            provider.updatePinnedOverlayLeagues(resolvedPinned)
        }
    }

    /**
     * Loads today's cached match slate from disk immediately on startup (stale-while-revalidate)
     * so returning users see matches in <100ms while fresh live scores fetch in the background.
     */
    suspend fun loadTodayCacheIfPresent() = withContext(Dispatchers.IO) {
        val current = _snapshot.value
        if (current.fetchedAtEpochMs != null && !current.isStale) return@withContext

        val zone = activeZone
        val today = SportsDateFilter.todayInZone(zone, clock)
        val nowMs = clock.millis()
        val online = isOnline()

        permanentRegistry.loadIfNeeded()
        val savedTvGuide = liveSoccerTvGuideStore.loadIfNeeded()
        if (savedTvGuide.isNotEmpty() && _liveSoccerTvChannelsByEventId.value.isEmpty()) {
            _liveSoccerTvChannelsByEventId.value = savedTvGuide
        }
        val diskCache = runCatching {
            val sourceFile = when {
                cacheFile.exists() -> cacheFile
                legacyCacheFile.exists() -> legacyCacheFile
                else -> return@runCatching null
            }
            cacheJson.decodeFromString<SportsDiskCache>(sourceFile.readText())
        }.getOrNull()

        if (diskCache != null && (nowMs - diskCache.fetchedAtEpochMs) <= DISK_CACHE_MAX_AGE_MS) {
            val cachedDomain = diskCache.events.mapNotNull { it.toDomain(isStale = true)?.let(permanentRegistry::enrichEvent) }
            if (cachedDomain.isNotEmpty()) {
                permanentRegistry.recordEvents(cachedDomain)
                cachedDomain.forEach { ev ->
                    if (!isGenericFallbackCompetition(ev.competitionName, ev.leagueSlug)) {
                        resolvedCompetitionByEventId[ev.id] = ev.competitionName to ev.leagueSlug
                    }
                }
                val filtered = SportsDateFilter.filterForLiveCenter(
                    events = cachedDomain,
                    todayEat = today,
                    zone = zone
                )
                if (filtered.yesterdayGames.isNotEmpty()) {
                    cachedYesterdayEvents = filtered.yesterdayGames
                }
                if (filtered.incomingGames.isNotEmpty()) {
                    cachedFutureEvents = filtered.incomingGames
                }
                if (_snapshot.value.fetchedAtEpochMs == null) {
                    _snapshot.value = SportsFeedSnapshot(
                        ethiopianDateIso = today.toString(),
                        fetchedAtEpochMs = diskCache.fetchedAtEpochMs,
                        yesterdayGames = filtered.yesterdayGames,
                        liveNow = filtered.liveNow,
                        upcomingToday = filtered.upcomingToday,
                        incomingGames = filtered.incomingGames,
                        finishedToday = filtered.finishedToday,
                        isStale = true,
                        isLoading = online,
                        errorMessage = if (online) null else NO_CONNECTION_MESSAGE
                    )
                }
                return@withContext
            }
        }

        if (!online) {
            _snapshot.value = SportsFeedSnapshot(
                ethiopianDateIso = today.toString(),
                fetchedAtEpochMs = null,
                liveNow = emptyList(),
                upcomingToday = emptyList(),
                incomingGames = emptyList(),
                finishedToday = emptyList(),
                isStale = false,
                isLoading = false,
                errorMessage = NO_CONNECTION_MESSAGE
            )
        }
    }

    /**
     * Fetches live data from all sports providers concurrently.
     * - Cold start: streams Today's global scoreboard immediately on first response, then fetches
     *   only the missing Yesterday/Tomorrow dates + 8-league today overlay (zero duplicate requests).
     * - Background live polls: 2 lightweight requests (today + overlap) preserving Yesterday/Tomorrow.
     */
    suspend fun refresh(forceShowLoading: Boolean = false) {
        if (forceShowLoading) {
            fetchMutex.withLock {
                performRefreshLocked(forceShowLoading = true)
            }
        } else {
            if (!fetchMutex.tryLock()) return
            try {
                performRefreshLocked(forceShowLoading = false)
            } finally {
                fetchMutex.unlock()
            }
        }
    }

    private suspend fun performRefreshLocked(forceShowLoading: Boolean) {
            val zone = activeZone
            val today = SportsDateFilter.todayInZone(zone, clock)

            if (!isOnline()) {
                val existing = _snapshot.value
                if (existing.totalVisibleCount > 0) {
                    _snapshot.value = existing.copy(
                        isStale = true,
                        isLoading = false,
                        errorMessage = NO_CONNECTION_MESSAGE
                    )
                } else {
                    _snapshot.value = SportsFeedSnapshot(
                        ethiopianDateIso = today.toString(),
                        fetchedAtEpochMs = null,
                        liveNow = emptyList(),
                        upcomingToday = emptyList(),
                        incomingGames = emptyList(),
                        finishedToday = emptyList(),
                        isStale = false,
                        isLoading = false,
                        errorMessage = NO_CONNECTION_MESSAGE
                    )
                }
                return
            }

            val dateChanged = _snapshot.value.ethiopianDateIso != today.toString()
            if (dateChanged) {
                cachedYesterdayEvents = emptyList()
                cachedFutureEvents = emptyList()
                lastFullMultiDayFetchMs = 0L
                _snapshot.value = SportsFeedSnapshot(
                    ethiopianDateIso = today.toString(),
                    fetchedAtEpochMs = null,
                    liveNow = emptyList(),
                    upcomingToday = emptyList(),
                    incomingGames = emptyList(),
                    finishedToday = emptyList(),
                    isLoading = true
                )
            } else if (forceShowLoading || _snapshot.value.fetchedAtEpochMs == null) {
                _snapshot.value = _snapshot.value.copy(isLoading = true, errorMessage = null)
            }

            val nowMs = clock.millis()
            val needsMultiDay = forceShowLoading ||
                dateChanged ||
                lastFullMultiDayFetchMs == 0L ||
                (nowMs - lastFullMultiDayFetchMs) >= FUTURE_DAYS_CACHE_MS

            val isColdStart = _snapshot.value.fetchedAtEpochMs == null || _snapshot.value.isStale || dateChanged
            if (isColdStart) {
                val quickPartialLock = Mutex()
                val quickAccumulated = LinkedHashMap<String, SportEvent>()

                val quickResults = coroutineScope {
                    providers.map { provider ->
                        async(Dispatchers.IO) {
                            provider.fetchQuickTodayEvents(
                                todayEat = today,
                                onPartialEvents = { batch ->
                                    if (batch.isEmpty()) return@fetchQuickTodayEvents
                                    val snapshotToEmit = quickPartialLock.withLock {
                                        batch.forEach { ev ->
                                            quickAccumulated[ev.id] = recordOrPreserveCompetition(ev, quickAccumulated[ev.id])
                                        }
                                        val combinedForPaint = LinkedHashMap<String, SportEvent>()
                                        cachedYesterdayEvents.forEach { combinedForPaint[it.id] = it }
                                        cachedFutureEvents.forEach { combinedForPaint[it.id] = it }
                                        quickAccumulated.values.forEach { ev ->
                                            combinedForPaint[ev.id] = recordOrPreserveCompetition(ev, combinedForPaint[ev.id])
                                        }

                                        val filtered = SportsDateFilter.filterForLiveCenter(
                                            events = combinedForPaint.values.toList(),
                                            todayEat = today,
                                            zone = zone
                                        )
                                        SportsFeedSnapshot(
                                            ethiopianDateIso = today.toString(),
                                            fetchedAtEpochMs = clock.millis(),
                                            yesterdayGames = filtered.yesterdayGames,
                                            liveNow = filtered.liveNow,
                                            upcomingToday = filtered.upcomingToday,
                                            incomingGames = filtered.incomingGames,
                                            finishedToday = filtered.finishedToday,
                                            isStale = false,
                                            isLoading = false,
                                            errorMessage = null
                                        )
                                    }
                                    _snapshot.value = snapshotToEmit
                                }
                            )
                        }
                    }.awaitAll().filterNotNull()
                }
                val quickEvents = quickResults
                    .filter { it.isSuccess }
                    .flatMap { it.events }

                if (quickEvents.isNotEmpty()) {
                    val quickMerged = LinkedHashMap<String, SportEvent>()
                    cachedYesterdayEvents.forEach { quickMerged[it.id] = it }
                    cachedFutureEvents.forEach { quickMerged[it.id] = it }
                    quickEvents.forEach { ev ->
                        quickMerged[ev.id] = recordOrPreserveCompetition(ev, quickMerged[ev.id])
                    }
                    val filteredQuick = SportsDateFilter.filterForLiveCenter(
                        events = quickMerged.values.toList(),
                        todayEat = today,
                        zone = zone
                    )
                    val quickFetchedMs = clock.millis()
                    _snapshot.value = SportsFeedSnapshot(
                        ethiopianDateIso = today.toString(),
                        fetchedAtEpochMs = quickFetchedMs,
                        yesterdayGames = filteredQuick.yesterdayGames,
                        liveNow = filteredQuick.liveNow,
                        upcomingToday = filteredQuick.upcomingToday,
                        incomingGames = filteredQuick.incomingGames,
                        finishedToday = filteredQuick.finishedToday,
                        isStale = false,
                        isLoading = false,
                        errorMessage = null
                    )
                }

                // Stage 2: Fetch ONLY the remaining dates (-2d, +1d, +2d) + compact flagship/international overlay
                // (never re-fetches today/yesterday-overlap soccer/all!)
                val supplementalResults = coroutineScope {
                    providers.map { provider ->
                        async(Dispatchers.IO) {
                            provider.fetchEventsForDate(
                                todayEat = today,
                                includeFutureDays = true,
                                futureOnly = quickEvents.isNotEmpty()
                            )
                        }
                    }.awaitAll()
                }
                val supplementalSucceeded = supplementalResults.filter { it.isSuccess }
                val supplementalFailed = supplementalResults.filter { !it.isSuccess }.map { it.sportType }.toSet()

                if (quickEvents.isNotEmpty() || supplementalSucceeded.isNotEmpty()) {
                    val mergedById = LinkedHashMap<String, SportEvent>()
                    quickEvents.forEach { ev ->
                        mergedById[ev.id] = recordOrPreserveCompetition(ev, mergedById[ev.id])
                    }
                    supplementalSucceeded.flatMap { it.events }.forEach { ev ->
                        mergedById[ev.id] = recordOrPreserveCompetition(ev, mergedById[ev.id])
                    }

                    val allFreshEvents = mergedById.values.toList()
                    val filteredAll = SportsDateFilter.filterForLiveCenter(
                        events = allFreshEvents,
                        todayEat = today,
                        zone = zone
                    )
                    cachedYesterdayEvents = filteredAll.yesterdayGames
                    cachedFutureEvents = filteredAll.incomingGames
                    val finalFetchedMs = clock.millis()
                    lastFullMultiDayFetchMs = finalFetchedMs
                    lastRefreshCompletedMs = finalFetchedMs

                    _snapshot.value = SportsFeedSnapshot(
                        ethiopianDateIso = today.toString(),
                        fetchedAtEpochMs = finalFetchedMs,
                        yesterdayGames = filteredAll.yesterdayGames,
                        liveNow = filteredAll.liveNow,
                        upcomingToday = filteredAll.upcomingToday,
                        incomingGames = filteredAll.incomingGames,
                        finishedToday = filteredAll.finishedToday,
                        isStale = false,
                        isLoading = false,
                        errorMessage = if (quickEvents.isEmpty() && supplementalFailed.isNotEmpty()) {
                            "Some feeds unavailable: ${supplementalFailed.joinToString { it.displayName }}"
                        } else null,
                        unavailableSports = if (quickEvents.isEmpty()) supplementalFailed else emptySet()
                    )
                    saveTodayCache(today.toString(), finalFetchedMs, allFreshEvents, force = true)
                } else {
                    val errMsg = if (!isOnline()) {
                        NO_CONNECTION_MESSAGE
                    } else {
                        supplementalResults.firstNotNullOfOrNull { it.errorMessage } ?: NO_CONNECTION_MESSAGE
                    }
                    val existing = _snapshot.value
                    if (existing.totalVisibleCount > 0) {
                        _snapshot.value = existing.copy(isLoading = false, errorMessage = errMsg)
                    } else {
                        _snapshot.value = SportsFeedSnapshot(
                            ethiopianDateIso = today.toString(),
                            fetchedAtEpochMs = null,
                            liveNow = emptyList(),
                            upcomingToday = emptyList(),
                            incomingGames = emptyList(),
                            finishedToday = emptyList(),
                            isStale = false,
                            isLoading = false,
                            errorMessage = errMsg,
                            unavailableSports = supplementalFailed
                        )
                    }
                }
            } else {
                val results = coroutineScope {
                    providers.map { provider ->
                        async(Dispatchers.IO) {
                            provider.fetchEventsForDate(
                                todayEat = today,
                                includeFutureDays = needsMultiDay,
                                futureOnly = false
                            )
                        }
                    }.awaitAll()
                }

                val succeeded = results.filter { it.isSuccess }
                val failedSports = results.filter { !it.isSuccess }.map { it.sportType }.toSet()

                if (succeeded.isNotEmpty()) {
                    val freshEvents = succeeded.flatMap { it.events }
                    val mergedById = LinkedHashMap<String, SportEvent>()
                    if (!needsMultiDay) {
                        cachedYesterdayEvents.forEach { mergedById[it.id] = it }
                        cachedFutureEvents.forEach { mergedById[it.id] = it }
                    }
                    freshEvents.forEach { ev ->
                        mergedById[ev.id] = recordOrPreserveCompetition(ev, mergedById[ev.id])
                    }

                    val allMergedEvents = mergedById.values.toList()
                    val filtered = SportsDateFilter.filterForLiveCenter(
                        events = allMergedEvents,
                        todayEat = today,
                        zone = zone
                    )

                    val fetchedMs = clock.millis()
                    lastRefreshCompletedMs = fetchedMs
                    if (needsMultiDay) {
                        cachedYesterdayEvents = filtered.yesterdayGames
                        cachedFutureEvents = filtered.incomingGames
                        lastFullMultiDayFetchMs = fetchedMs
                    } else {
                        if (filtered.yesterdayGames.isNotEmpty()) {
                            cachedYesterdayEvents = filtered.yesterdayGames
                        }
                    }

                    val candidate = SportsFeedSnapshot(
                        ethiopianDateIso = today.toString(),
                        fetchedAtEpochMs = fetchedMs,
                        yesterdayGames = filtered.yesterdayGames,
                        liveNow = filtered.liveNow,
                        upcomingToday = filtered.upcomingToday,
                        incomingGames = filtered.incomingGames,
                        finishedToday = filtered.finishedToday,
                        isStale = false,
                        isLoading = false,
                        errorMessage = if (failedSports.isNotEmpty()) {
                            "Some feeds unavailable: ${failedSports.joinToString { it.displayName }}"
                        } else null,
                        unavailableSports = failedSports
                    )
                    val currentSnap = _snapshot.value
                    val contentChanged = hasSnapshotContentChanged(currentSnap, candidate)
                    if (contentChanged || forceShowLoading || currentSnap.isLoading) {
                        _snapshot.value = candidate
                    }
                    if (contentChanged || needsMultiDay) {
                        saveTodayCache(today.toString(), fetchedMs, allMergedEvents, force = needsMultiDay)
                    }
                } else if (_snapshot.value.fetchedAtEpochMs == null) {
                    val errMsg = if (!isOnline()) {
                        NO_CONNECTION_MESSAGE
                    } else {
                        results.firstNotNullOfOrNull { it.errorMessage } ?: NO_CONNECTION_MESSAGE
                    }
                    _snapshot.value = SportsFeedSnapshot(
                        ethiopianDateIso = today.toString(),
                        fetchedAtEpochMs = null,
                        liveNow = emptyList(),
                        upcomingToday = emptyList(),
                        incomingGames = emptyList(),
                        finishedToday = emptyList(),
                        isStale = false,
                        isLoading = false,
                        errorMessage = errMsg,
                        unavailableSports = failedSports
                    )
                } else {
                    _snapshot.value = _snapshot.value.copy(isLoading = false)
                }
            }
    }

    /**
     * Fetches real football fixtures/results for a specific Ethiopia (GMT+3) calendar date,
     * querying both the date and its adjacent UTC-overlap token so no EAT match is missed.
     */
    suspend fun fetchEventsForExactEatDate(targetEatDate: java.time.LocalDate): Result<List<SportEvent>> =
        withContext(Dispatchers.IO) {
            val client = espnClient ?: return@withContext Result.failure(IllegalStateException("Sports client unavailable"))
            val fmt = java.time.format.DateTimeFormatter.BASIC_ISO_DATE
            val tokens = listOf(
                targetEatDate.minusDays(1).format(fmt),
                targetEatDate.format(fmt)
            )
            val eatZone = SportsDateFilter.ETHIOPIA_ZONE
            val res = client.fetchAllSoccerScoreboard(
                todayEat = targetEatDate,
                dateTokensOverride = tokens
            )
            val allEvents = LinkedHashMap<String, SportEvent>()
            res.getOrNull().orEmpty().forEach { ev ->
                val evDate = ev.startTimeUtc.atZone(eatZone).toLocalDate()
                if (evDate == targetEatDate) {
                    allEvents[ev.id] = recordOrPreserveCompetition(ev, allEvents[ev.id])
                }
            }
            if (allEvents.isEmpty()) {
                // Fallback to core flagship leagues if soccer/all returned empty for that date
                val flagships = listOf(
                    "eng.1" to "Premier League",
                    "esp.1" to "La Liga",
                    "ita.1" to "Serie A",
                    "ger.1" to "Bundesliga",
                    "fra.1" to "Ligue 1",
                    "uefa.champions" to "UEFA Champions League",
                    "uefa.europa" to "UEFA Europa League",
                    "uefa.europa.conf" to "UEFA Conference League",
                    "ksa.1" to "Saudi Pro League",
                    "usa.1" to "MLS"
                )
                coroutineScope {
                    flagships.map { (slug, name) ->
                        async {
                            client.fetchTeamSportScoreboard(
                                sportPath = "soccer",
                                leagueSlug = slug,
                                fallbackLeagueName = name,
                                sportType = SportType.FOOTBALL,
                                todayEat = targetEatDate,
                                dateTokensOverride = tokens
                            ).getOrNull().orEmpty()
                        }
                    }.awaitAll().flatten().forEach { ev ->
                        val evDate = ev.startTimeUtc.atZone(eatZone).toLocalDate()
                        if (evDate == targetEatDate) {
                            allEvents[ev.id] = recordOrPreserveCompetition(ev, allEvents[ev.id])
                        }
                    }
                }
            }
            if (allEvents.isNotEmpty() || res.isSuccess) {
                Result.success(allEvents.values.sortedBy { it.startTimeUtc })
            } else {
                Result.failure(res.exceptionOrNull() ?: IllegalStateException("Unable to load matches for $targetEatDate"))
            }
        }

    suspend fun fetchMatchSummary(
        event: SportEvent,
        forceRefresh: Boolean = false,
        onPartialSummary: ((MatchSummaryDetails) -> Unit)? = null
    ): Result<MatchSummaryDetails> {
        val nowMs = clock.millis()
        val cached = summaryCache[event.id]
        val isLiveOrStarting = event.status == EventStatus.LIVE ||
            cached?.second?.liveStatus == EventStatus.LIVE ||
            (event.status == EventStatus.UPCOMING && nowMs >= event.startTimeUtc.toEpochMilli() - 60_000L)
        val ttlMs = if (isLiveOrStarting) 15_000L else 90_000L
        if (!forceRefresh && cached != null && (nowMs - cached.first) < ttlMs) {
            return Result.success(cached.second)
        }
        val client = espnClient ?: return Result.success(
            MatchSummaryDetails(
                eventId = event.id,
                timeline = event.highlights,
                homeLinescores = event.homeTeam?.linescores.orEmpty(),
                awayLinescores = event.awayTeam?.linescores.orEmpty(),
                venue = event.venue
            )
        )
        return client.fetchMatchSummary(
            event = event,
            onBaseSummaryReady = { base ->
                // Preserve any previously hydrated standings/form while immediately delivering fresh stats & timeline
                val prev = summaryCache[event.id]?.second
                val mergedBase = if (prev != null) {
                    base.copy(
                        standingsGroups = base.standingsGroups.ifEmpty { prev.standingsGroups },
                        homeForm = base.homeForm?.takeIf { it.recentMatches.isNotEmpty() } ?: prev.homeForm ?: base.homeForm,
                        awayForm = base.awayForm?.takeIf { it.recentMatches.isNotEmpty() } ?: prev.awayForm ?: base.awayForm,
                        headToHead = base.headToHead.ifEmpty { prev.headToHead }
                    )
                } else {
                    base
                }
                onPartialSummary?.invoke(mergedBase)
            }
        ).onSuccess { summary ->
            summaryCache[event.id] = clock.millis() to summary
        }
    }

    private val _leagueDirectory = MutableStateFlow(
        loadCachedLeagueDirectoryPayload()?.items?.takeIf { it.isNotEmpty() }?.also {
            espnClient?.seedDynamicLeagueDirectory(it)
        } ?: espnClient?.getSoccerLeagueDirectory().orEmpty()
    )
    val leagueDirectory: StateFlow<List<LeagueDirectoryItem>> = _leagueDirectory.asStateFlow()

    fun getLeagueDirectory(): List<LeagueDirectoryItem> {
        return _leagueDirectory.value.ifEmpty { espnClient?.getSoccerLeagueDirectory().orEmpty() }
    }

    /**
     * Fetches the live world football league directory from ESPN Core API and caches it
     * persistently on disk so all leagues/cups stay up to date without a fixed hardcoded list.
     */
    suspend fun refreshLeagueDirectoryIfNeeded(force: Boolean = false) = withContext(Dispatchers.IO) {
        val client = espnClient ?: return@withContext
        if (!isOnline()) return@withContext
        directoryMutex.withLock {
            val nowMs = clock.millis()
            val cached = loadCachedLeagueDirectoryPayload()
            if (!force && cached != null && cached.items.isNotEmpty() &&
                (nowMs - cached.fetchedAtEpochMs) < LEAGUE_DIRECTORY_CACHE_MAX_AGE_MS
            ) {
                if (_leagueDirectory.value != cached.items) {
                    client.seedDynamicLeagueDirectory(cached.items)
                    _leagueDirectory.value = cached.items
                }
                return@withLock
            }
            client.fetchDynamicSoccerLeagueDirectory().onSuccess { liveItems ->
                if (liveItems.isNotEmpty()) {
                    _leagueDirectory.value = liveItems
                    saveLeagueDirectoryCache(nowMs, liveItems)
                }
            }
        }
    }

    private fun loadCachedLeagueDirectoryPayload(): CachedLeagueDirectory? {
        return runCatching {
            val file = leagueDirectoryCacheFile
            if (!file.exists()) return null
            val raw = file.readText()
            if (raw.isBlank()) return null
            cacheJson.decodeFromString<CachedLeagueDirectory>(raw)
        }.getOrNull()
    }

    private fun saveLeagueDirectoryCache(fetchedAtMs: Long, items: List<LeagueDirectoryItem>) {
        runCatching {
            val payload = CachedLeagueDirectory(fetchedAtEpochMs = fetchedAtMs, items = items)
            val encoded = cacheJson.encodeToString(payload)
            val tmp = File(context.filesDir, "$LEAGUE_DIRECTORY_CACHE_FILENAME.tmp")
            tmp.writeText(encoded)
            if (!tmp.renameTo(leagueDirectoryCacheFile)) {
                leagueDirectoryCacheFile.writeText(encoded)
                tmp.delete()
            }
        }
    }

    suspend fun fetchLeagueStandings(
        leagueSlug: String,
        forceRefresh: Boolean = false,
        seasonLabel: String = LeagueSeasons.defaultSeason
    ): Result<List<StandingsGroup>> {
        val cleanSlug = leagueSlug.trim().lowercase(java.util.Locale.US)
        if (cleanSlug.isBlank() || cleanSlug == "all") {
            return Result.success(emptyList())
        }
        val cacheKey = "${cleanSlug}_$seasonLabel"
        val nowMs = clock.millis()
        val cached = leagueStandingsCache[cacheKey]
        if (!forceRefresh && cached != null && (nowMs - cached.first) < LEAGUE_STANDINGS_CACHE_MS) {
            return Result.success(cached.second)
        }
        if (!isOnline()) {
            return cached?.let { Result.success(it.second) }
                ?: Result.failure(IllegalStateException(NO_CONNECTION_MESSAGE))
        }
        val client = espnClient ?: return Result.success(emptyList())
        val seasonYear = LeagueSeasons.toEspnYear(seasonLabel)
        return client.fetchLeagueStandings(cleanSlug, seasonYear).onSuccess { groups ->
            leagueStandingsCache[cacheKey] = clock.millis() to groups
        }
    }

    suspend fun fetchLeagueDetails(
        leagueSlug: String,
        competitionName: String,
        logoUrl: String?,
        regionLabel: String,
        isCup: Boolean,
        seasonLabel: String = LeagueSeasons.defaultSeason,
        forceRefresh: Boolean = false
    ): Result<LeagueDetailsData> {
        val cleanSlug = leagueSlug.trim().lowercase(java.util.Locale.US)
        val cacheKey = "${cleanSlug}_$seasonLabel"
        val nowMs = clock.millis()
        val cached = leagueDetailsCache[cacheKey]
        if (!forceRefresh && cached != null && (nowMs - cached.first) < LEAGUE_STANDINGS_CACHE_MS) {
            return Result.success(cached.second)
        }
        if (!isOnline()) {
            return cached?.let { Result.success(it.second) }
                ?: Result.failure(IllegalStateException(NO_CONNECTION_MESSAGE))
        }
        val client = espnClient ?: return Result.failure(IllegalStateException("Sports client unavailable"))
        val todayEat = SportsDateFilter.todayInZone(activeZone, clock)
        return EspnLeagueDataHelper.fetchLeagueDetails(
            client = client,
            leagueSlug = cleanSlug,
            competitionName = competitionName,
            logoUrl = logoUrl,
            regionLabel = regionLabel,
            isCup = isCup,
            seasonLabel = seasonLabel,
            todayEat = todayEat
        ).onSuccess { details ->
            leagueDetailsCache[cacheKey] = clock.millis() to details
        }
    }

    suspend fun fetchTeamProfile(
        leagueSlug: String,
        teamId: String,
        competitionName: String,
        seasonLabel: String = LeagueSeasons.defaultSeason,
        forceRefresh: Boolean = false
    ): Result<TeamProfileData> {
        val cleanSlug = leagueSlug.trim().lowercase(java.util.Locale.US)
        val cacheKey = "${cleanSlug}_${teamId}_$seasonLabel"
        val nowMs = clock.millis()
        val cached = teamProfileCache[cacheKey]
        if (!forceRefresh && cached != null && (nowMs - cached.first) < LEAGUE_STANDINGS_CACHE_MS) {
            return Result.success(cached.second)
        }
        if (!isOnline()) {
            return cached?.let { Result.success(it.second) }
                ?: Result.failure(IllegalStateException(NO_CONNECTION_MESSAGE))
        }
        val client = espnClient ?: return Result.failure(IllegalStateException("Sports client unavailable"))
        return EspnLeagueDataHelper.fetchTeamProfile(
            client = client,
            leagueSlug = cleanSlug,
            teamId = teamId,
            competitionName = competitionName,
            seasonLabel = seasonLabel
        ).onSuccess { data ->
            teamProfileCache[cacheKey] = clock.millis() to data
        }
    }

    suspend fun fetchPlayerProfile(
        leagueSlug: String,
        playerId: String,
        seasonLabel: String = LeagueSeasons.defaultSeason,
        fallbackBio: LeaguePlayerBio? = null,
        forceRefresh: Boolean = false
    ): Result<PlayerProfileData> {
        val cleanSlug = leagueSlug.trim().lowercase(java.util.Locale.US)
        val cacheKey = "${cleanSlug}_${playerId}_$seasonLabel"
        val nowMs = clock.millis()
        val cached = playerProfileCache[cacheKey]
        if (!forceRefresh && cached != null && (nowMs - cached.first) < LEAGUE_STANDINGS_CACHE_MS) {
            return Result.success(cached.second)
        }
        if (!isOnline()) {
            return cached?.let { Result.success(it.second) }
                ?: Result.failure(IllegalStateException(NO_CONNECTION_MESSAGE))
        }
        val client = espnClient ?: return Result.failure(IllegalStateException("Sports client unavailable"))
        return EspnLeagueDataHelper.fetchPlayerProfile(
            client = client,
            leagueSlug = cleanSlug,
            playerId = playerId,
            seasonLabel = seasonLabel,
            fallbackBio = fallbackBio
        ).onSuccess { data ->
            playerProfileCache[cacheKey] = clock.millis() to data
        }
    }

    /**
     * Fetches international TV coverage from LiveSoccerTV once per day and saves it locally.
     *
     * - If today's TV guide is already saved and checked within 24 hours, skips all network calls
     *   so opening the app shows linked TV channels with games immediately and never asks again.
     * - When checking for website changes (daily rollover or explicit Check), stages an
     *   incremental diff; existing TV entries remain intact until [applyTvGuideUpdate] runs.
     */
    suspend fun syncLiveSoccerTvCoverage(forceRefresh: Boolean = false) {
        val savedGuide = liveSoccerTvGuideStore.loadIfNeeded()
        if (savedGuide.isNotEmpty() && _liveSoccerTvChannelsByEventId.value.isEmpty()) {
            _liveSoccerTvChannelsByEventId.value = savedGuide
        }
        val today = SportsDateFilter.todayInZone(activeZone, clock)
        val todayIso = today.toString()
        val nowMs = clock.millis()

        if (!forceRefresh && !liveSoccerTvGuideStore.shouldAutoSyncToday(todayIso, nowMs)) {
            return
        }

        val client = liveSoccerTvClient ?: return
        if (!isOnline()) {
            if (forceRefresh) {
                liveSoccerTvGuideStore.markCheckFailed(NO_CONNECTION_MESSAGE)
            }
            return
        }
        if (!liveSoccerTvMutex.tryLock()) return
        try {
            if (forceRefresh) {
                liveSoccerTvGuideStore.markChecking()
            }
            val snap = _snapshot.value
            val activeToday = (snap.liveNow + snap.upcomingToday).distinctBy { it.id }
            val hadSavedEntries = liveSoccerTvGuideStore.hasSavedEntries()
            val targetEvents = if (forceRefresh || hadSavedEntries || precomputedCoverageRepository == null) {
                activeToday
            } else {
                activeToday.filterNot { ev ->
                    precomputedCoverageRepository.hasFreshLiveSoccerTvCoverage(ev, nowMs)
                }
            }
            if (targetEvents.isNotEmpty()) {
                val hasVerifiedSession = cloudflareVerificationManager?.state?.value?.status ==
                    com.example.data.sports.providers.CloudflareVerificationStatus.VERIFIED
                val hasPrecomputed = precomputedCoverageRepository?.hasActivePrecomputedCoverage() == true
                val coverage = client.fetchCoverageForEvents(
                    events = targetEvents,
                    date = today,
                    forceRefresh = forceRefresh,
                    allowWebViewFallback = hasVerifiedSession,
                    reportChallengeOnBlock = forceRefresh || (!hasPrecomputed && !hadSavedEntries),
                    prioritizedLeagues = prioritizedLeagues,
                    favoriteTeams = favoriteTeams,
                    nowEpochMs = nowMs,
                    onInlineChannelsReady = { inlineMap ->
                        // Only stream inline before any saved TV guide exists; later updates wait
                        // for incremental diffing so existing TV channels are never disrupted.
                        if (!hadSavedEntries) {
                            mergeLiveSoccerTvCoverage(inlineMap)
                        }
                    }
                )
                if (coverage.isEmpty() && hadSavedEntries) {
                    if (forceRefresh) {
                        liveSoccerTvGuideStore.markCheckFailed("Could not reach LiveSoccerTV right now.")
                    }
                    return
                }
                val incomingEntries = LiveSoccerTvGuideStore.buildEntriesFromEvents(
                    coverageByEventId = coverage,
                    events = activeToday,
                    zone = activeZone,
                    nowEpochMs = nowMs
                )
                val updatedChannelsMap = liveSoccerTvGuideStore.processFetchedSnapshot(
                    incomingByEventId = incomingEntries,
                    activeTodayEventIds = activeToday.map { it.id }.toSet(),
                    todayIso = todayIso,
                    nowEpochMs = nowMs,
                    announceUpToDate = forceRefresh
                )
                _liveSoccerTvChannelsByEventId.value = updatedChannelsMap
            } else if (forceRefresh) {
                val updatedChannelsMap = liveSoccerTvGuideStore.processFetchedSnapshot(
                    incomingByEventId = emptyMap(),
                    activeTodayEventIds = activeToday.map { it.id }.toSet(),
                    todayIso = todayIso,
                    nowEpochMs = nowMs,
                    announceUpToDate = true
                )
                _liveSoccerTvChannelsByEventId.value = updatedChannelsMap
            }
        } catch (_: Throwable) {
            if (forceRefresh) {
                liveSoccerTvGuideStore.markCheckFailed("TV guide check failed.")
            }
        } finally {
            liveSoccerTvMutex.unlock()
        }
    }

    suspend fun checkTvGuideForUpdates() {
        syncLiveSoccerTvCoverage(forceRefresh = true)
    }

    suspend fun applyTvGuideUpdate() {
        val updatedMap = liveSoccerTvGuideStore.applyPendingUpdate(clock.millis())
        _liveSoccerTvChannelsByEventId.value = updatedMap
    }

    fun dismissTvGuideUpdateBanner() {
        liveSoccerTvGuideStore.dismissBanner()
    }

    /**
     * On-demand LiveSoccerTV TV-channel lookup when the user opens a specific match.
     * Skipped when already saved in today's guide or bundled offline coverage.
     */
    suspend fun fetchLiveSoccerTvCoverageForEvent(event: SportEvent) {
        val savedGuide = liveSoccerTvGuideStore.loadIfNeeded()
        if (savedGuide.isNotEmpty() && _liveSoccerTvChannelsByEventId.value.isEmpty()) {
            _liveSoccerTvChannelsByEventId.value = savedGuide
        }
        val client = liveSoccerTvClient ?: return
        if (event.status == EventStatus.FINISHED || event.status == EventStatus.CANCELLED || !isOnline()) return
        if (precomputedCoverageRepository?.hasFreshLiveSoccerTvCoverage(event, clock.millis()) == true) return
        if (!_liveSoccerTvChannelsByEventId.value[event.id].isNullOrEmpty()) return
        if (event.id in _liveSoccerTvFetchingEventIds.value) return
        _liveSoccerTvFetchingEventIds.value = _liveSoccerTvFetchingEventIds.value + event.id
        try {
            runCatching {
                val eventDate = event.startTimeUtc.atZone(activeZone).toLocalDate()
                val hasVerifiedSession = cloudflareVerificationManager?.state?.value?.status ==
                    com.example.data.sports.providers.CloudflareVerificationStatus.VERIFIED
                val hasPrecomputed = precomputedCoverageRepository?.hasActivePrecomputedCoverage() == true
                val hadSavedEntries = liveSoccerTvGuideStore.hasSavedEntries()
                val channels = client.fetchCoverageForSingleEvent(
                    event = event,
                    date = eventDate,
                    allowWebViewFallback = hasVerifiedSession,
                    reportChallengeOnBlock = !hasPrecomputed && !hadSavedEntries
                )
                if (channels.isNotEmpty()) {
                    val nowMs = clock.millis()
                    val todayIso = SportsDateFilter.todayInZone(activeZone, clock).toString()
                    val updatedMap = liveSoccerTvGuideStore.upsertSingleEntry(
                        entry = SavedTvGuideEntry(
                            eventId = event.id,
                            matchDateIso = eventDate.toString(),
                            homeTeam = event.homeTeam?.name.orEmpty(),
                            awayTeam = event.awayTeam?.name.orEmpty(),
                            startTimeEpochMs = event.startTimeUtc.toEpochMilli(),
                            channels = channels,
                            updatedAtEpochMs = nowMs
                        ),
                        todayIso = todayIso,
                        nowEpochMs = nowMs
                    )
                    _liveSoccerTvChannelsByEventId.value = updatedMap
                }
            }
        } finally {
            _liveSoccerTvFetchingEventIds.value = _liveSoccerTvFetchingEventIds.value - event.id
        }
    }

    private fun mergeLiveSoccerTvCoverage(incoming: Map<String, List<String>>) {
        if (incoming.isEmpty()) return
        val merged = LinkedHashMap(_liveSoccerTvChannelsByEventId.value)
        var changed = false
        for ((eventId, channels) in incoming) {
            if (channels.isEmpty()) continue
            val existing = merged[eventId].orEmpty()
            val combined = (existing + channels).distinct()
            if (combined != existing) {
                merged[eventId] = combined
                changed = true
            }
        }
        if (changed) {
            _liveSoccerTvChannelsByEventId.value = merged
        }
    }

    val cloudflareVerificationState: StateFlow<CloudflareVerificationUiState> =
        cloudflareVerificationManager?.state
            ?: MutableStateFlow(CloudflareVerificationUiState()).asStateFlow()

    fun openCloudflareVerification(overrideUrl: String? = null, requireChannels: Boolean? = null) {
        cloudflareVerificationManager?.openVerificationSheet(
            overrideUrl = overrideUrl,
            requireChannels = requireChannels
        )
    }

    fun dismissCloudflareVerification() {
        cloudflareVerificationManager?.dismissVerificationSheet()
    }

    fun dismissCloudflareBanner() {
        cloudflareVerificationManager?.dismissBanner()
    }

    fun requestCloudflareRetry() {
        cloudflareVerificationManager?.requestRetry()
    }

    fun reportCloudflareBlockedError(message: String) {
        cloudflareVerificationManager?.markBlockedError(message)
    }

    /**
     * Validates that the user-assisted WebView page actually unlocked real LiveSoccerTV content
     * (never assuming a click alone succeeded). Only marks the session verified and resumes
     * permitted TV coverage extraction once real schedule or channel content is confirmed.
     */
    suspend fun confirmCloudflareVerificationAndResume(
        url: String,
        html: String,
        requireChannels: Boolean
    ): Boolean {
        val client = liveSoccerTvClient ?: return false
        val verified = withContext(Dispatchers.IO) {
            client.ingestVerifiedHtml(
                url = url,
                html = html,
                requireChannels = requireChannels
            )
        }
        if (verified) {
            cloudflareVerificationManager?.markVerified()
            syncLiveSoccerTvCoverage(forceRefresh = true)
        }
        return verified
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        clearCacheFile()
        summaryCache.clear()
        leagueStandingsCache.clear()
        leagueDetailsCache.clear()
        teamProfileCache.clear()
        playerProfileCache.clear()
        liveSoccerTvClient?.clearCache()
        liveSoccerTvGuideStore.clear()
        _liveSoccerTvChannelsByEventId.value = emptyMap()
        resolvedCompetitionByEventId.clear()
        cachedYesterdayEvents = emptyList()
        cachedFutureEvents = emptyList()
        lastFullMultiDayFetchMs = 0L
        lastDiskCacheWriteMs = 0L
        val today = SportsDateFilter.todayInZone(activeZone, clock)
        _snapshot.value = SportsFeedSnapshot(
            ethiopianDateIso = today.toString(),
            fetchedAtEpochMs = null,
            liveNow = emptyList(),
            upcomingToday = emptyList(),
            incomingGames = emptyList(),
            finishedToday = emptyList()
        )
    }

    private suspend fun saveTodayCache(
        todayIso: String,
        fetchedAtMs: Long,
        events: List<SportEvent>,
        force: Boolean = false
    ) {
        if (events.isEmpty()) return
        permanentRegistry.recordEvents(events)
        permanentRegistry.persistIfDirty(force = force, nowMs = fetchedAtMs)
        if (!force && (fetchedAtMs - lastDiskCacheWriteMs) < DISK_CACHE_WRITE_THROTTLE_MS) return
        lastDiskCacheWriteMs = fetchedAtMs
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = SportsDiskCache(
                    ethiopianDateIso = todayIso,
                    fetchedAtEpochMs = fetchedAtMs,
                    events = events.map { it.toCached() }
                )
                val encoded = cacheJson.encodeToString(payload)
                val tmp = File(context.filesDir, "$CACHE_FILENAME.tmp")
                tmp.writeText(encoded)
                if (!tmp.renameTo(cacheFile)) {
                    cacheFile.writeText(encoded)
                    tmp.delete()
                }
            }
        }
    }

    private fun isOnline(): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private fun clearCacheFile() {
        runCatching { if (cacheFile.exists()) cacheFile.delete() }
        runCatching { if (legacyCacheFile.exists()) legacyCacheFile.delete() }
    }

    companion object {
        private const val CACHE_FILENAME = "sports_today_cache.json"
        private const val LEAGUE_DIRECTORY_CACHE_FILENAME = "espn_league_directory.json"
        private const val LEAGUE_DIRECTORY_CACHE_MAX_AGE_MS = 24 * 60 * 60 * 1000L
        private const val FUTURE_DAYS_CACHE_MS = 15 * 60 * 1000L // 15 min cache for +1d/+2d fixtures
        private const val DISK_CACHE_MAX_AGE_MS = 18 * 60 * 60 * 1000L
        private const val DISK_CACHE_WRITE_THROTTLE_MS = 30 * 1000L
        private const val LEAGUE_STANDINGS_CACHE_MS = 5 * 60 * 1000L
        private const val NO_CONNECTION_MESSAGE = "Connect to the internet to load live matches."

        internal fun hasSnapshotContentChanged(
            current: SportsFeedSnapshot,
            incoming: SportsFeedSnapshot
        ): Boolean {
            return current.ethiopianDateIso != incoming.ethiopianDateIso ||
                current.isStale != incoming.isStale ||
                current.errorMessage != incoming.errorMessage ||
                current.unavailableSports != incoming.unavailableSports ||
                current.yesterdayGames != incoming.yesterdayGames ||
                current.liveNow != incoming.liveNow ||
                current.upcomingToday != incoming.upcomingToday ||
                current.incomingGames != incoming.incomingGames ||
                current.finishedToday != incoming.finishedToday
        }
    }
}

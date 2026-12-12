package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.ai.AiChannelMapper
import com.example.data.epg.EpgIndex
import com.example.data.epg.EpgRepository
import com.example.data.local.entities.ChannelEntity
import com.example.data.local.entities.PlaylistEntity
import com.example.data.playlist.CustomPlaylistLoadUiState
import com.example.data.playlist.PlaylistRepository
import com.example.data.predictions.AiPredictionRepository
import com.example.data.predictions.AiPredictionsUiState
import com.example.data.predictions.MatchPrediction
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.TimezoneMode
import com.example.data.sports.EventStatus
import com.example.data.sports.LeagueDetailsData
import com.example.data.sports.LeagueDirectoryItem
import com.example.data.sports.LeaguePlayerBio
import com.example.data.sports.LeagueSeasons
import com.example.data.sports.MatchSummaryDetails
import com.example.data.sports.PlayerProfileData
import com.example.data.sports.PrecomputedCoverageRepository
import com.example.data.sports.PrecomputedCoverageState
import com.example.data.sports.SportEvent
import com.example.data.sports.SportsDateFilter
import com.example.data.sports.SportsFeedSnapshot
import com.example.data.sports.SportsRefreshManager
import com.example.data.sports.SportsRepository
import com.example.data.sports.StandingsGroup
import com.example.data.sports.TeamProfileData
import com.example.data.sports.TvGuideUpdateUiState
import com.example.data.sports.providers.CloudflareVerificationUiState
import com.example.notifications.KickoffReminderScheduler
import com.example.notifications.MatchEventNotificationTracker
import com.example.ui.channels.TvBrandClassifier
import com.example.ui.channels.TvBrandIndex
import com.example.ui.live.ChannelMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

sealed interface LeagueDetailsUiState {
    data object Loading : LeagueDetailsUiState
    data class Success(val data: LeagueDetailsData) : LeagueDetailsUiState
    data class Error(val message: String) : LeagueDetailsUiState
}

sealed interface TeamProfileUiState {
    data object Loading : TeamProfileUiState
    data class Success(val data: TeamProfileData) : TeamProfileUiState
    data class Error(val message: String) : TeamProfileUiState
}

sealed interface PlayerProfileUiState {
    data object Loading : PlayerProfileUiState
    data class Success(val data: PlayerProfileData) : PlayerProfileUiState
    data class Error(val message: String) : PlayerProfileUiState
}

class SportSkyViewModel(
    private val playlistRepository: PlaylistRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val sportsRepository: SportsRepository,
    private val sportsRefreshManager: SportsRefreshManager,
    private val epgRepository: EpgRepository,
    private val aiChannelMapper: AiChannelMapper? = null,
    private val aiPredictionRepository: AiPredictionRepository? = null,
    private val reminderScheduler: KickoffReminderScheduler? = null,
    private val matchNotificationTracker: MatchEventNotificationTracker? = null,
    private val precomputedCoverageRepository: PrecomputedCoverageRepository? = null
) : ViewModel() {

    private var leagueLoadJob: Job? = null
    private var teamLoadJob: Job? = null
    private var playerLoadJob: Job? = null

    val sportsSnapshot: StateFlow<SportsFeedSnapshot> = sportsRepository.snapshot
    val epgIndex: StateFlow<EpgIndex> = epgRepository.epgIndex
    val leagueDirectory: List<LeagueDirectoryItem> by lazy { sportsRepository.getLeagueDirectory() }

    private val _channelRefreshTrigger = MutableStateFlow(0)
    val uiReloadNonce: StateFlow<Int> = _channelRefreshTrigger.asStateFlow()

    val allLeagueDirectory: StateFlow<List<LeagueDirectoryItem>> = sportsRepository.snapshot
        .map { snap ->
            val base = leagueDirectory
            val seenSlugs = HashSet<String>(base.size * 2)
            val seenNames = HashSet<String>(base.size * 2)
            base.forEach { item ->
                seenSlugs.add(item.slug.lowercase(java.util.Locale.US))
                seenNames.add(item.name.lowercase(java.util.Locale.US))
            }
            val dynamicExtras = ArrayList<LeagueDirectoryItem>()
            val allEvents = snap.liveNow + snap.upcomingToday + snap.finishedToday + snap.incomingGames + snap.yesterdayGames
            for (ev in allEvents) {
                val compName = ev.competitionName.trim()
                if (compName.isBlank()) continue
                val slug = ev.leagueSlug?.trim()?.lowercase(java.util.Locale.US)
                    ?.takeIf { it.isNotBlank() && it != "all" }
                    ?: compName.lowercase(java.util.Locale.US).replace(Regex("[^a-z0-9]+"), ".")
                if (slug in seenSlugs || compName.lowercase(java.util.Locale.US) in seenNames) continue
                seenSlugs.add(slug)
                seenNames.add(compName.lowercase(java.util.Locale.US))
                val lower = "$slug $compName".lowercase(java.util.Locale.US)
                val looksLikeCup = lower.contains("cup") ||
                    lower.contains("copa") ||
                    lower.contains("pokal") ||
                    lower.contains("coppa") ||
                    lower.contains("coupe") ||
                    lower.contains("trophy") ||
                    lower.contains("shield") ||
                    lower.contains("taca") ||
                    lower.contains("taça") ||
                    lower.contains("champions") ||
                    lower.contains("europa") ||
                    lower.contains("conference") ||
                    lower.contains("libertadores") ||
                    lower.contains("sudamericana") ||
                    lower.contains("nations") ||
                    lower.contains("euro") ||
                    lower.contains("world") ||
                    lower.contains("playoff") ||
                    lower.contains("knockout")
                val country = inferCountrySectionFromSlug(slug, compName)
                dynamicExtras.add(
                    LeagueDirectoryItem(
                        id = slug,
                        name = compName,
                        slug = slug,
                        region = country,
                        countrySection = country,
                        logoUrl = null,
                        isCup = looksLikeCup
                    )
                )
            }
            if (dynamicExtras.isEmpty()) base else base + dynamicExtras.sortedBy { it.name }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = sportsRepository.getLeagueDirectory()
        )

    val aiPredictionsUiState: StateFlow<AiPredictionsUiState> =
        aiPredictionRepository?.uiState ?: MutableStateFlow(AiPredictionsUiState()).asStateFlow()

    val todayPredictions: StateFlow<List<MatchPrediction>> =
        (aiPredictionRepository?.todayPredictions ?: flowOf(emptyList()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    val yesterdayPredictions: StateFlow<List<MatchPrediction>> =
        (aiPredictionRepository?.yesterdayPredictions ?: flowOf(emptyList()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    fun observePredictionById(id: String) =
        aiPredictionRepository?.observePredictionById(id) ?: flowOf(null)

    private val _selectedLeagueSeason = MutableStateFlow(LeagueSeasons.defaultSeason)
    val selectedLeagueSeason: StateFlow<String> = _selectedLeagueSeason.asStateFlow()

    private val _leagueDetailsState = MutableStateFlow<LeagueDetailsUiState>(LeagueDetailsUiState.Loading)
    val leagueDetailsState: StateFlow<LeagueDetailsUiState> = _leagueDetailsState.asStateFlow()

    private val _isRefreshingLeagueDetails = MutableStateFlow(false)
    val isRefreshingLeagueDetails: StateFlow<Boolean> = _isRefreshingLeagueDetails.asStateFlow()

    private val _teamProfileState = MutableStateFlow<TeamProfileUiState>(TeamProfileUiState.Loading)
    val teamProfileState: StateFlow<TeamProfileUiState> = _teamProfileState.asStateFlow()

    private val _playerProfileState = MutableStateFlow<PlayerProfileUiState>(PlayerProfileUiState.Loading)
    val playerProfileState: StateFlow<PlayerProfileUiState> = _playerProfileState.asStateFlow()

    private val _extraLeagueEvents = MutableStateFlow<Map<String, SportEvent>>(emptyMap())
    val extraLeagueEvents: StateFlow<List<SportEvent>> = _extraLeagueEvents
        .map { it.values.toList() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val knownPlayersById = HashMap<String, LeaguePlayerBio>()

    val preferences: StateFlow<AppPreferences> = preferencesRepository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppPreferences()
        )

    val activeChannels: StateFlow<List<ChannelEntity>> = playlistRepository.activeChannels
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val customPlaylists: StateFlow<List<PlaylistEntity>> = playlistRepository.customPlaylists
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val customPlaylistLoadState: StateFlow<CustomPlaylistLoadUiState> =
        playlistRepository.customPlaylistLoadState

    private data class EventChannelMatchKey(
        val id: String,
        val status: EventStatus,
        val startTimeMs: Long,
        val homeName: String?,
        val homeShort: String?,
        val awayName: String?,
        val awayShort: String?,
        val broadcasts: List<String>
    )

    /**
     * Pre-computed match -> live M3U channels map calculated on [Dispatchers.Default].
     * Skips finished matches and deduplicates by structural match identity so 15s live score/clock
     * ticks do not re-run fuzzy matching across the whole playlist.
     */
    val liveSoccerTvFetchingEventIds: StateFlow<Set<String>> =
        sportsRepository.liveSoccerTvFetchingEventIds

    val cloudflareVerificationState: StateFlow<CloudflareVerificationUiState> =
        sportsRepository.cloudflareVerificationState

    val tvGuideUpdateState: StateFlow<TvGuideUpdateUiState> =
        sportsRepository.tvGuideUpdateState

    private val preparedChannelIndex = combine(
        activeChannels,
        epgRepository.epgIndex,
        aiChannelMapper?.aliasesByNormChannelName ?: flowOf(emptyMap())
    ) { channels, epg, aiAliases ->
        ChannelMatcher.buildIndex(
            allChannels = channels,
            epgIndex = epg,
            aiChannelAliasesByNormName = aiAliases
        )
    }.flowOn(Dispatchers.Default)

    private val preferredChannelUrlsFlow = preferencesRepository.preferences
        .map { it.preferredChannelUrls }
        .distinctUntilChanged()

    private val precomputedCoverageInputsFlow = combine(
        precomputedCoverageRepository?.coverageState ?: flowOf(PrecomputedCoverageState()),
        playlistRepository.activePlaylist.map { it?.checksumSha256 }.distinctUntilChanged()
    ) { state, activeSha -> state to activeSha }

    val matchedChannelsByEventId: StateFlow<Map<String, List<ChannelEntity>>> = combine(
        combine(
            sportsRepository.snapshot,
            _extraLeagueEvents,
            _channelRefreshTrigger
        ) { snap, extraMap, trigger ->
            // Match channels for live and upcoming (not started) matches so TV-available upcoming
            // games display the grey Watch badge while finished matches never show Watch.
            trigger to (snap.liveNow +
                snap.upcomingToday +
                snap.incomingGames +
                extraMap.values.filter {
                    it.status != EventStatus.FINISHED && it.status != EventStatus.CANCELLED
                }).distinctBy { it.id }
        }.distinctUntilChangedBy { (trigger, events) ->
            trigger to events.map { ev ->
                EventChannelMatchKey(
                    id = ev.id,
                    status = ev.status,
                    startTimeMs = ev.startTimeUtc.toEpochMilli(),
                    homeName = ev.homeTeam?.name,
                    homeShort = ev.homeTeam?.shortName,
                    awayName = ev.awayTeam?.name,
                    awayShort = ev.awayTeam?.shortName,
                    broadcasts = ev.broadcastChannels
                )
            }
        },
        preparedChannelIndex,
        sportsRepository.liveSoccerTvChannelsByEventId,
        preferredChannelUrlsFlow,
        precomputedCoverageInputsFlow
    ) { (_, events), channelIndex, liveSoccerTvChannels, preferredUrls, (precomputedState, activeSha) ->
        val resolutions = PrecomputedCoverageRepository.buildResolutionsForEvents(
            events = events,
            state = precomputedState,
            activePlaylistSha256 = activeSha
        )
        ChannelMatcher.matchAllEventsWithIndex(
            events = events,
            index = channelIndex,
            extraBroadcastChannelsByEventId = liveSoccerTvChannels,
            preferredChannelUrls = preferredUrls,
            enableCompetitionFallback = true,
            precomputedCoverageByEventId = resolutions
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    val todayStreamingSummary: StateFlow<ChannelMatcher.TodayStreamingChannelsSummary> = combine(
        sportsRepository.snapshot,
        matchedChannelsByEventId,
        activeChannels
    ) { snap, matchedByEventId, channels ->
        ChannelMatcher.collectTodayGameStreamingChannels(
            liveEvents = snap.liveNow,
            upcomingTodayEvents = snap.upcomingToday,
            matchedChannelsByEventId = matchedByEventId,
            activeChannels = channels
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ChannelMatcher.TodayStreamingChannelsSummary()
        )

    /**
     * Merges today's match channels first ahead of all active channels on [Dispatchers.Default]
     * so TV browsing & player screens never block the main UI thread.
     */
    val orderedTvChannels: StateFlow<List<ChannelEntity>> = combine(
        todayStreamingSummary,
        activeChannels
    ) { summary, channels ->
        if (summary.channels.isEmpty()) channels
        else (summary.channels + channels).distinctBy { it.id }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val channelBrandIndex: StateFlow<TvBrandIndex> = orderedTvChannels
        .map { TvBrandClassifier.buildBrandIndex(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = TvBrandIndex(emptyList(), emptyMap())
        )

    init {
        // Keep SportsRepository timezone & lookup priorities synced with user preferences
        viewModelScope.launch {
            preferencesRepository.preferences
                .map { it.timezoneMode }
                .distinctUntilChanged()
                .collectLatest { tzMode ->
                    sportsRepository.updateZone(SportsDateFilter.resolveZone(tzMode))
                }
        }
        viewModelScope.launch {
            preferencesRepository.preferences
                .map { it.pinnedLeagues to it.favoriteTeams }
                .distinctUntilChanged()
                .collectLatest { (pinned, favTeams) ->
                    sportsRepository.updateLookupPriorities(pinned, favTeams)
                }
        }
        // Trigger real Android notifications on goal alerts, kickoffs & full-time results
        matchNotificationTracker?.let { tracker ->
            viewModelScope.launch {
                sportsRepository.snapshot
                    .filter { !it.isStale && it.fetchedAtEpochMs != null }
                    .distinctUntilChangedBy { it.fetchedAtEpochMs }
                    .collect { snap ->
                        tracker.onSnapshotUpdated(snap, preferences.value)
                    }
            }
        }
        viewModelScope.launch {
            precomputedCoverageRepository?.loadInitialCoverage()
            sportsRepository.loadTodayCacheIfPresent()
            sportsRepository.refresh(forceShowLoading = sportsRepository.snapshot.value.fetchedAtEpochMs == null)
        }
        // Seed hardcoded built-in M3U playlists from APK assets immediately on startup
        // (preserving any custom M3U/M3U8 playlists the user previously loaded in Settings).
        viewModelScope.launch {
            val seeded = playlistRepository.ensureBundledPlaylistLoaded()
            if (seeded) {
                _channelRefreshTrigger.value += 1
            }
        }
        // Sync precomputed coverage + LiveSoccerTV international TV coverage once fresh fixtures arrive
        viewModelScope.launch {
            sportsRepository.snapshot
                .map { snap ->
                    val liveIds = if (snap.isStale) emptySet() else {
                        snap.liveNow.map { it.id }.toSet()
                    }
                    val hasUpcomingToday = !snap.isStale && snap.upcomingToday.isNotEmpty()
                    Triple(snap.ethiopianDateIso, liveIds, hasUpcomingToday)
                }
                .distinctUntilChanged()
                .collectLatest { (_, liveIds, hasUpcomingToday) ->
                    if (liveIds.isNotEmpty() || hasUpcomingToday) {
                        precomputedCoverageRepository?.loadInitialCoverage()
                        sportsRepository.syncLiveSoccerTvCoverage(forceRefresh = false)
                    }
                }
        }
        // Silently sync XMLTV/EPG guide after fresh matches paint
        viewModelScope.launch {
            withTimeoutOrNull(5000L) {
                sportsRepository.snapshot.first {
                    (it.fetchedAtEpochMs != null && !it.isStale) || it.errorMessage != null
                }
            }
            combine(
                playlistRepository.activePlaylist,
                playlistRepository.activeChannels,
                preferencesRepository.preferences
            ) { playlist, channels, prefs ->
                Triple(playlist, channels, prefs.customEpgUrl)
            }
                .distinctUntilChanged { a, b ->
                    a.first?.id == b.first?.id &&
                        a.first?.checksumSha256 == b.first?.checksumSha256 &&
                        a.second.size == b.second.size &&
                        a.third == b.third
                }
                .collectLatest { (playlist, channels, customUrl) ->
                    epgRepository.syncForPlaylist(
                        activePlaylist = playlist,
                        activeChannels = channels,
                        customEpgUrl = customUrl,
                        forceRefresh = false
                    )
                }
        }
        // Silently load cached AI channel aliases and index unmapped playlists in the background
        if (aiChannelMapper != null) {
            viewModelScope.launch {
                aiChannelMapper.loadCacheIfPresent()
                withTimeoutOrNull(5000L) {
                    sportsRepository.snapshot.first {
                        (it.fetchedAtEpochMs != null && !it.isStale) || it.errorMessage != null
                    }
                }
                delay(2500L)
                combine(
                    playlistRepository.activePlaylist,
                    playlistRepository.activeChannels
                ) { playlist, channels ->
                    playlist to channels
                }
                    .filter { (_, channels) -> channels.isNotEmpty() }
                    .distinctUntilChanged { a, b ->
                        a.first?.id == b.first?.id &&
                            a.first?.checksumSha256 == b.first?.checksumSha256 &&
                            a.second.size == b.second.size
                    }
                    .collect { (playlist, channels) ->
                        aiChannelMapper.ensureIndexed(
                            playlistChecksum = playlist?.checksumSha256,
                            channels = channels
                        )
                    }
            }
        }
    }

    fun ensureDailyAiPredictions(forceRetryOnError: Boolean = false) {
        if (aiPredictionRepository == null) return
        viewModelScope.launch {
            aiPredictionRepository.ensureDailyPredictionsAndSync(forceRetryOnError = forceRetryOnError)
        }
    }

    fun loadCustomPlaylistUrl(url: String) {
        viewModelScope.launch {
            val result = playlistRepository.loadCustomM3uUrl(url)
            if (result.isSuccess) {
                _channelRefreshTrigger.value += 1
                syncEpgNow()
                val latestChannels = playlistRepository.activeChannels.first()
                if (aiChannelMapper != null && latestChannels.isNotEmpty()) {
                    viewModelScope.launch {
                        aiChannelMapper.ensureIndexed(
                            playlistChecksum = result.getOrNull()?.contentSha256,
                            channels = latestChannels
                        )
                        _channelRefreshTrigger.value += 1
                    }
                }
            }
        }
    }

    fun removeCustomPlaylist(playlistId: String) {
        viewModelScope.launch {
            playlistRepository.removeCustomPlaylist(playlistId)
            _channelRefreshTrigger.value += 1
        }
    }

    private fun inferCountrySectionFromSlug(slug: String, competitionName: String): String {
        val prefix = slug.substringBefore('.').lowercase(java.util.Locale.US)
        return when (prefix) {
            "eng" -> "England"
            "esp" -> "Spain"
            "ger" -> "Germany"
            "ita" -> "Italy"
            "fra" -> "France"
            "ksa" -> "Saudi Arabia"
            "por" -> "Portugal"
            "ned" -> "Netherlands"
            "bel" -> "Belgium"
            "tur" -> "Turkey"
            "sco" -> "Scotland"
            "bra" -> "Brazil"
            "arg" -> "Argentina"
            "usa", "can" -> "USA & Canada"
            "mex" -> "Mexico"
            "jpn" -> "Japan"
            "kor" -> "South Korea"
            "egy" -> "Egypt"
            "rsa" -> "South Africa"
            "eth" -> "Ethiopia"
            "col" -> "Colombia"
            "chi" -> "Chile"
            "uru" -> "Uruguay"
            "ecu" -> "Ecuador"
            "per" -> "Peru"
            "aus" -> "Australia"
            "uefa", "fifa", "caf", "afc", "conmebol", "concacaf" -> "International Competitions"
            else -> if (competitionName.contains("UEFA", ignoreCase = true) ||
                competitionName.contains("FIFA", ignoreCase = true) ||
                competitionName.contains("CAF", ignoreCase = true) ||
                competitionName.contains("AFC", ignoreCase = true) ||
                competitionName.contains("CONCACAF", ignoreCase = true) ||
                competitionName.contains("CONMEBOL", ignoreCase = true)
            ) "International Competitions" else "World Football"
        }
    }

    fun onChannelReady(channelId: String) {
        viewModelScope.launch {
            playlistRepository.markChannelPlayed(channelId)
            activeChannels.value.firstOrNull { it.id == channelId }?.let { ch ->
                preferencesRepository.recordPreferredChannelUrl(ch.streamUrl)
            }
        }
    }

    fun onChannelSelected(channelId: String) {
        viewModelScope.launch {
            activeChannels.value.firstOrNull { it.id == channelId }?.let { ch ->
                preferencesRepository.recordPreferredChannelUrl(ch.streamUrl)
            }
        }
    }

    fun onChannelFailed(channelId: String) {
        viewModelScope.launch {
            playlistRepository.markChannelOffline(channelId, isOffline = true)
        }
    }

    fun toggleFavoriteChannel(channelId: String, isFavorite: Boolean) {
        viewModelScope.launch {
            playlistRepository.toggleFavoriteChannel(channelId, isFavorite)
        }
    }

    fun toggleFavoriteTeam(teamName: String) {
        viewModelScope.launch {
            preferencesRepository.toggleFavoriteTeam(teamName)
        }
    }

    fun toggleMatchReminder(event: SportEvent) {
        viewModelScope.launch {
            val isNowReminded = preferencesRepository.toggleRemindedEvent(event.id)
            if (isNowReminded) {
                reminderScheduler?.scheduleReminder(event)
            } else {
                reminderScheduler?.cancelReminder(event.id)
            }
        }
    }

    // Live football center actions
    suspend fun fetchMatchSummary(
        event: SportEvent,
        forceRefresh: Boolean = false,
        onPartialSummary: ((MatchSummaryDetails) -> Unit)? = null
    ): Result<MatchSummaryDetails> {
        return sportsRepository.fetchMatchSummary(
            event = event,
            forceRefresh = forceRefresh,
            onPartialSummary = onPartialSummary
        )
    }

    fun ensureLiveSoccerTvCoverageForMatch(event: SportEvent) {
        viewModelScope.launch {
            sportsRepository.fetchLiveSoccerTvCoverageForEvent(event)
        }
    }

    fun checkTvGuideForUpdates() {
        viewModelScope.launch {
            sportsRepository.checkTvGuideForUpdates()
        }
    }

    fun applyTvGuideUpdate() {
        viewModelScope.launch {
            sportsRepository.applyTvGuideUpdate()
            _channelRefreshTrigger.value += 1
        }
    }

    fun dismissTvGuideUpdateBanner() {
        sportsRepository.dismissTvGuideUpdateBanner()
    }

    fun openCloudflareVerification() {
        sportsRepository.openCloudflareVerification()
    }

    fun dismissCloudflareVerification() {
        sportsRepository.dismissCloudflareVerification()
    }

    fun dismissCloudflareBanner() {
        sportsRepository.dismissCloudflareBanner()
    }

    fun retryCloudflareVerification() {
        sportsRepository.requestCloudflareRetry()
    }

    fun reportCloudflareBlockedError(message: String) {
        sportsRepository.reportCloudflareBlockedError(message)
    }

    fun confirmCloudflareVerification(
        url: String,
        html: String,
        requireChannels: Boolean,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val verified = sportsRepository.confirmCloudflareVerificationAndResume(
                url = url,
                html = html,
                requireChannels = requireChannels
            )
            if (verified) {
                _channelRefreshTrigger.value += 1
            }
            onResult(verified)
        }
    }

    fun selectLeagueSeason(seasonLabel: String) {
        if (seasonLabel in LeagueSeasons.available) {
            _selectedLeagueSeason.value = seasonLabel
        }
    }

    fun loadLeagueDetails(
        leagueSlug: String,
        leagueNameFallback: String = "",
        seasonLabel: String = LeagueSeasons.defaultSeason,
        forceRefresh: Boolean = false
    ) {
        val cleanSlug = leagueSlug.trim().lowercase(java.util.Locale.US)
        val entry = allLeagueDirectory.value.firstOrNull { it.slug.equals(cleanSlug, ignoreCase = true) }
            ?: leagueDirectory.firstOrNull { it.slug.equals(cleanSlug, ignoreCase = true) }
        val compName = entry?.name ?: leagueNameFallback.ifBlank { cleanSlug.uppercase(java.util.Locale.US) }
        val regionLabel = entry?.countrySection ?: entry?.region ?: "Football"
        val logoUrl = entry?.logoUrl
        val isCup = entry?.isCup ?: isLikelyCupCompetition(cleanSlug, compName)

        leagueLoadJob?.cancel()
        if (!forceRefresh) {
            _leagueDetailsState.value = LeagueDetailsUiState.Loading
        } else {
            _isRefreshingLeagueDetails.value = true
        }
        leagueLoadJob = viewModelScope.launch {
            try {
                sportsRepository.fetchLeagueDetails(
                    leagueSlug = cleanSlug,
                    competitionName = compName,
                    logoUrl = logoUrl,
                    regionLabel = regionLabel,
                    isCup = isCup,
                    seasonLabel = seasonLabel,
                    forceRefresh = forceRefresh
                ).onSuccess { details ->
                    registerLeagueEvents(details.matches)
                    _leagueDetailsState.value = LeagueDetailsUiState.Success(details)
                }.onFailure { err ->
                    _leagueDetailsState.value = LeagueDetailsUiState.Error(
                        err.message ?: "Unable to load $compName data."
                    )
                }
            } finally {
                _isRefreshingLeagueDetails.value = false
            }
        }
    }

    private fun isLikelyCupCompetition(slug: String, name: String): Boolean {
        val lower = "$slug $name".lowercase(java.util.Locale.US)
        return lower.contains("cup") ||
            lower.contains("copa") ||
            lower.contains("pokal") ||
            lower.contains("coppa") ||
            lower.contains("coupe") ||
            lower.contains("trophy") ||
            lower.contains("shield") ||
            lower.contains("taca") ||
            lower.contains("taça") ||
            lower.contains("champions") ||
            lower.contains("europa") ||
            lower.contains("conference") ||
            lower.contains("libertadores") ||
            lower.contains("sudamericana") ||
            lower.contains("nations") ||
            lower.contains("euro") ||
            lower.contains("world")
    }

    fun loadTeamProfile(
        leagueSlug: String,
        teamId: String,
        teamNameFallback: String = "",
        seasonLabel: String = _selectedLeagueSeason.value,
        forceRefresh: Boolean = false
    ) {
        val cleanSlug = leagueSlug.trim().lowercase(java.util.Locale.US)
        val compName = leagueDirectory.firstOrNull { it.slug.equals(cleanSlug, ignoreCase = true) }?.name
            ?: teamNameFallback.ifBlank { cleanSlug.uppercase(java.util.Locale.US) }
        teamLoadJob?.cancel()
        if (!forceRefresh) {
            _teamProfileState.value = TeamProfileUiState.Loading
        }
        teamLoadJob = viewModelScope.launch {
            sportsRepository.fetchTeamProfile(
                leagueSlug = cleanSlug,
                teamId = teamId,
                competitionName = compName,
                seasonLabel = seasonLabel,
                forceRefresh = forceRefresh
            ).onSuccess { data ->
                data.squad.forEach { player -> knownPlayersById[player.id] = player }
                registerLeagueEvents(data.schedule)
                _teamProfileState.value = TeamProfileUiState.Success(data)
            }.onFailure { err ->
                _teamProfileState.value = TeamProfileUiState.Error(
                    err.message ?: "Unable to load club profile."
                )
            }
        }
    }

    fun loadPlayerProfile(
        leagueSlug: String,
        playerId: String,
        seasonLabel: String = _selectedLeagueSeason.value,
        forceRefresh: Boolean = false
    ) {
        val cleanSlug = leagueSlug.trim().lowercase(java.util.Locale.US).ifBlank { "eng.1" }
        val fallback = knownPlayersById[playerId]
        playerLoadJob?.cancel()
        if (!forceRefresh) {
            _playerProfileState.value = PlayerProfileUiState.Loading
        }
        playerLoadJob = viewModelScope.launch {
            sportsRepository.fetchPlayerProfile(
                leagueSlug = cleanSlug,
                playerId = playerId,
                seasonLabel = seasonLabel,
                fallbackBio = fallback,
                forceRefresh = forceRefresh
            ).onSuccess { data ->
                knownPlayersById[data.bio.id] = data.bio
                registerLeagueEvents(data.recentMatches)
                _playerProfileState.value = PlayerProfileUiState.Success(data)
            }.onFailure { err ->
                if (fallback != null) {
                    _playerProfileState.value = PlayerProfileUiState.Success(
                        PlayerProfileData(
                            playerId = playerId,
                            leagueSlug = cleanSlug,
                            seasonLabel = seasonLabel,
                            bio = fallback
                        )
                    )
                } else {
                    _playerProfileState.value = PlayerProfileUiState.Error(
                        err.message ?: "Unable to load player profile."
                    )
                }
            }
        }
    }

    fun rememberPlayerBio(bio: LeaguePlayerBio) {
        knownPlayersById[bio.id] = bio
    }

    private fun registerLeagueEvents(events: List<SportEvent>) {
        if (events.isEmpty()) return
        val updated = LinkedHashMap(_extraLeagueEvents.value)
        events.forEach { ev -> updated[ev.id] = ev }
        _extraLeagueEvents.value = updated
    }

    suspend fun fetchLeagueStandings(
        leagueSlug: String,
        forceRefresh: Boolean = false
    ): Result<List<StandingsGroup>> = sportsRepository.fetchLeagueStandings(
        leagueSlug = leagueSlug,
        forceRefresh = forceRefresh,
        seasonLabel = _selectedLeagueSeason.value
    )

    fun togglePinnedLeague(leagueName: String) {
        viewModelScope.launch {
            preferencesRepository.togglePinnedLeague(leagueName)
        }
    }

    fun recordRecentlyViewedLeague(leagueSlug: String) {
        viewModelScope.launch {
            preferencesRepository.recordRecentlyViewedLeague(leagueSlug)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotificationsEnabled(enabled)
        }
    }

    fun setNotifyMatchStarting(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotifyMatchStarting(enabled)
        }
    }

    fun setNotifyGoalAlerts(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotifyGoalAlerts(enabled)
        }
    }

    fun setNotifyMatchResults(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotifyMatchResults(enabled)
        }
    }

    fun setNotifyFavoriteTeams(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotifyFavoriteTeams(enabled)
        }
    }

    fun setNotifyFavoriteLeagues(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotifyFavoriteLeagues(enabled)
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSoundEnabled(enabled)
        }
    }

    fun setMatchNotificationSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setMatchNotificationSoundEnabled(enabled)
        }
    }

    fun setGoalAlertSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setGoalAlertSoundEnabled(enabled)
        }
    }

    fun setNotificationVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotificationVibrationEnabled(enabled)
        }
    }

    fun setTimezoneMode(mode: TimezoneMode) {
        viewModelScope.launch {
            preferencesRepository.setTimezoneMode(mode)
        }
    }

    fun setDataSaverEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDataSaverEnabled(enabled)
        }
    }

    fun startLivePolling() {
        matchNotificationTracker?.onForegroundResumed()
        sportsRefreshManager.startPolling(
            scope = viewModelScope,
            intervalSecondsProvider = {
                val prefs = preferences.value
                val hasLiveGames = sportsRepository.snapshot.value.liveNow.isNotEmpty()
                when {
                    hasLiveGames && prefs.dataSaverEnabled -> 25
                    hasLiveGames -> minOf(prefs.sportsRefreshSeconds, 15)
                    prefs.dataSaverEnabled -> maxOf(prefs.sportsRefreshSeconds, 60)
                    else -> prefs.sportsRefreshSeconds
                }
            },
            zoneProvider = {
                SportsDateFilter.resolveZone(preferences.value.timezoneMode)
            }
        )
    }

    fun stopLivePolling() {
        sportsRefreshManager.stopPolling()
    }

    fun onAppBackgrounded() {
        stopLivePolling()
        matchNotificationTracker?.scheduleBackgroundWatchIfNeeded(
            snapshot = sportsRepository.snapshot.value,
            prefs = preferences.value,
            zone = SportsDateFilter.resolveZone(preferences.value.timezoneMode)
        )
    }

    fun manualRefreshSports() {
        viewModelScope.launch {
            sportsRepository.updateZone(SportsDateFilter.resolveZone(preferences.value.timezoneMode))
            sportsRepository.refresh(forceShowLoading = true)
            // Keep once-per-day LiveSoccerTV schedule cached cleanly on pull-to-refresh
            sportsRepository.syncLiveSoccerTvCoverage(forceRefresh = false)
        }
        val currentEpg = epgRepository.epgIndex.value
        if (!currentEpg.isSyncing && (currentEpg.totalProgrammes == 0 || currentEpg.errorMessage != null)) {
            syncEpgNow()
        }
    }

    private fun syncEpgNow() {
        viewModelScope.launch {
            val active = playlistRepository.activePlaylist.first()
            val channels = playlistRepository.activeChannels.first()
            val customUrl = preferences.value.customEpgUrl
            epgRepository.syncForPlaylist(
                activePlaylist = active,
                activeChannels = channels,
                customEpgUrl = customUrl,
                forceRefresh = true
            )
        }
    }

    override fun onCleared() {
        sportsRefreshManager.stopPolling()
        super.onCleared()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SportSkyViewModel(
                playlistRepository = container.playlistRepository,
                preferencesRepository = container.preferencesRepository,
                sportsRepository = container.sportsRepository,
                sportsRefreshManager = container.sportsRefreshManager,
                epgRepository = container.epgRepository,
                aiChannelMapper = container.aiChannelMapper,
                aiPredictionRepository = container.aiPredictionRepository,
                reminderScheduler = container.reminderScheduler,
                matchNotificationTracker = container.matchNotificationTracker,
                precomputedCoverageRepository = container.precomputedCoverageRepository
            ) as T
        }
    }
}

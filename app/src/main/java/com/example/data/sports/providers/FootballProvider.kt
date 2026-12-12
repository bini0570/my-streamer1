package com.example.data.sports.providers

import com.example.data.sports.ProviderFetchResult
import com.example.data.sports.SportEvent
import com.example.data.sports.SportType
import com.example.data.sports.SportsDateFilter
import com.example.data.sports.SportsProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate

class FootballProvider(
    private val client: EspnScoreboardClient
) : SportsProvider {
    override val sportType: SportType = SportType.FOOTBALL
    override val providerName: String = "ESPN Soccer Scoreboard"

    @Volatile
    private var extraPinnedLeagues: List<Pair<String, String>> = emptyList()

    fun updatePinnedOverlayLeagues(leagues: List<Pair<String, String>>) {
        extraPinnedLeagues = leagues.distinctBy { it.first.lowercase(java.util.Locale.US) }
    }

    // Compact international & European competition overlay queried across yesterday/today/tomorrow
    // so UEFA Europa League, Conference League, Nations League, and International Friendlies
    // always carry their exact competition name even when soccer/all returns generic metadata.
    private val internationalOverlayLeagues = listOf(
        "uefa.champions" to "UEFA Champions League",
        "uefa.europa" to "UEFA Europa League",
        "uefa.europa.conf" to "UEFA Conference League",
        "uefa.nations" to "UEFA Nations League",
        "fifa.friendly" to "International Friendly",
        "fifa.friendly.w" to "International Friendly (Women)"
    )

    // Compact domestic flagship list queried for yesterday + today (US Eastern overlap)
    // so busy matchdays never truncate top leagues from soccer/all?limit=300.
    private val domesticFlagshipOverlayLeagues = listOf(
        "eng.1" to "Premier League",
        "esp.1" to "La Liga",
        "ita.1" to "Serie A",
        "ger.1" to "Bundesliga",
        "fra.1" to "Ligue 1",
        "ksa.1" to "Saudi Pro League"
    )

    override suspend fun fetchQuickTodayEvents(
        todayEat: LocalDate,
        onPartialEvents: (suspend (List<SportEvent>) -> Unit)?
    ): ProviderFetchResult = coroutineScope {
        // Put TODAY first so it dispatches and paints on screen immediately via onPartialEvents,
        // followed right behind by yesterday's token for timezone-crossing matches.
        val quickDates = SportsDateFilter.espnQuickTodayDateParams(todayEat).reversed()
        val res = client.fetchAllSoccerScoreboard(
            todayEat = todayEat,
            dateTokensOverride = quickDates,
            onDateBatchReady = onPartialEvents
        )
        var events: List<SportEvent> = emptyList()
        var errorMsg: String? = null
        res.onSuccess { events = it }.onFailure { errorMsg = it.message }

        if (events.isNotEmpty()) {
            return@coroutineScope ProviderFetchResult(
                sportType = SportType.FOOTBALL,
                events = events,
                isSuccess = true,
                errorMessage = null
            )
        }

        // Fallback: if ESPN soccer/all returned empty or failed, query flagship competitions directly
        val fallbackLeagues = (domesticFlagshipOverlayLeagues + internationalOverlayLeagues)
        val fallbackResults = fallbackLeagues.map { (slug, name) ->
            async {
                val r = client.fetchTeamSportScoreboard(
                    sportPath = "soccer",
                    leagueSlug = slug,
                    fallbackLeagueName = name,
                    sportType = SportType.FOOTBALL,
                    todayEat = todayEat,
                    dateTokensOverride = quickDates
                )
                r.getOrNull()?.takeIf { it.isNotEmpty() }?.let { batch ->
                    onPartialEvents?.invoke(batch)
                }
                r
            }
        }.awaitAll()

        val merged = LinkedHashMap<String, SportEvent>()
        var anyFallbackSuccess = res.isSuccess
        for (fr in fallbackResults) {
            fr.onSuccess { batch ->
                anyFallbackSuccess = true
                batch.forEach { merged[it.id] = it }
            }.onFailure { err ->
                if (errorMsg == null) errorMsg = err.message
            }
        }

        ProviderFetchResult(
            sportType = SportType.FOOTBALL,
            events = merged.values.toList(),
            isSuccess = anyFallbackSuccess,
            errorMessage = if (anyFallbackSuccess) null else errorMsg
        )
    }

    override suspend fun fetchEventsForDate(
        todayEat: LocalDate,
        includeFutureDays: Boolean,
        futureOnly: Boolean
    ): ProviderFetchResult = coroutineScope {
        val quickDates = SportsDateFilter.espnQuickTodayDateParams(todayEat).reversed()
        val quickSet = quickDates.toSet()
        val allFiveDates = SportsDateFilter.espnSingleDateParams(todayEat, includeFutureDays = true)
        val todayOnlyToken = listOf(allFiveDates[2])
        val internationalOverlayDates = if (futureOnly) {
            listOf(allFiveDates[2], allFiveDates[3]) // today + tomorrow (Stage 1 already fetched yesterday)
        } else {
            listOf(
                allFiveDates[2], // today
                allFiveDates[1], // yesterday (US Eastern timezone overlap)
                allFiveDates[3]  // tomorrow
            )
        }
        val domesticOverlayDates = if (futureOnly) todayOnlyToken else quickDates

        val allDateTokens = when {
            // Cold-start Stage 2: only fetch the dates Stage 1 hasn't already downloaded (-2d, +1d, +2d)
            futureOnly -> allFiveDates.filterNot { it in quickSet }
            // Full refresh / 15-min multi-day sync: all 5 single-day tokens
            includeFutureDays -> allFiveDates
            // Fast 15-60s live score poll: today & yesterday-overlap only (2 requests total)
            else -> quickDates
        }

        val allDeferred = async {
            client.fetchAllSoccerScoreboard(
                todayEat = todayEat,
                dateTokensOverride = allDateTokens
            )
        }

        // Run the compact flagship + international overlay on cold-start Stage 2 or full multi-day syncs.
        // Live 15-60s polls skip overlays (2 requests total) because SportsRepository preserves
        // each event's resolved competition name & EspnScoreboardClient learns ESPN numeric IDs.
        val shouldOverlayFlagships = futureOnly || includeFutureDays
        val leagueDeferreds = if (shouldOverlayFlagships) {
            val intlCalls = internationalOverlayLeagues.map { (slug, fallbackName) ->
                async {
                    client.fetchTeamSportScoreboard(
                        sportPath = "soccer",
                        leagueSlug = slug,
                        fallbackLeagueName = fallbackName,
                        sportType = SportType.FOOTBALL,
                        todayEat = todayEat,
                        dateTokensOverride = internationalOverlayDates
                    )
                }
            }
            val domesticCalls = domesticFlagshipOverlayLeagues.map { (slug, fallbackName) ->
                async {
                    client.fetchTeamSportScoreboard(
                        sportPath = "soccer",
                        leagueSlug = slug,
                        fallbackLeagueName = fallbackName,
                        sportType = SportType.FOOTBALL,
                        todayEat = todayEat,
                        dateTokensOverride = domesticOverlayDates
                    )
                }
            }
            intlCalls + domesticCalls
        } else {
            emptyList()
        }

        val allResult = allDeferred.await()
        val rawAllEvents = allResult.getOrNull().orEmpty()

        // Ensure user-pinned leagues are never lost if soccer/all hits ESPN's 300-match limit
        val builtinSlugs = (internationalOverlayLeagues + domesticFlagshipOverlayLeagues)
            .map { it.first.lowercase(java.util.Locale.US) }
            .toSet()
        val pinnedExtra = extraPinnedLeagues.filter { (slug, _) ->
            slug.lowercase(java.util.Locale.US) !in builtinSlugs
        }
        val extraPinnedDeferreds = if (!shouldOverlayFlagships && rawAllEvents.size >= 285 && pinnedExtra.isNotEmpty()) {
            pinnedExtra.map { (slug, fallbackName) ->
                async {
                    client.fetchTeamSportScoreboard(
                        sportPath = "soccer",
                        leagueSlug = slug,
                        fallbackLeagueName = fallbackName,
                        sportType = SportType.FOOTBALL,
                        todayEat = todayEat,
                        dateTokensOverride = domesticOverlayDates
                    )
                }
            }
        } else {
            emptyList()
        }
        val extraPinnedInitial = if (shouldOverlayFlagships && pinnedExtra.isNotEmpty()) {
            pinnedExtra.map { (slug, fallbackName) ->
                async {
                    client.fetchTeamSportScoreboard(
                        sportPath = "soccer",
                        leagueSlug = slug,
                        fallbackLeagueName = fallbackName,
                        sportType = SportType.FOOTBALL,
                        todayEat = todayEat,
                        dateTokensOverride = domesticOverlayDates
                    )
                }
            }
        } else {
            emptyList()
        }

        val leagueResults = (leagueDeferreds + extraPinnedDeferreds + extraPinnedInitial).awaitAll()

        val combined = LinkedHashMap<String, SportEvent>()
        var anySuccess = false
        var firstError: String? = null

        allResult.onSuccess { list ->
            anySuccess = true
            list.forEach { combined[it.id] = it }
        }.onFailure { err ->
            if (firstError == null) firstError = err.message
        }

        for (res in leagueResults) {
            res.onSuccess { list ->
                anySuccess = true
                list.forEach { event ->
                    val existing = combined[event.id]
                    combined[event.id] = if (existing != null && existing.broadcastChannels.size > event.broadcastChannels.size) {
                        event.copy(
                            broadcastChannels = (event.broadcastChannels + existing.broadcastChannels).distinct(),
                            highlights = event.highlights.ifEmpty { existing.highlights }
                        )
                    } else {
                        event
                    }
                }
            }.onFailure { err ->
                if (firstError == null) firstError = err.message
            }
        }

        ProviderFetchResult(
            sportType = SportType.FOOTBALL,
            events = combined.values.toList(),
            isSuccess = anySuccess,
            errorMessage = if (anySuccess) null else (firstError ?: "Football feed unavailable")
        )
    }
}

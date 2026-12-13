package com.example.data.sports.providers

import com.example.data.sports.EventStatus
import com.example.data.sports.HeadToHeadMatch
import com.example.data.sports.LeagueDirectoryItem
import com.example.data.sports.LeaguePriority
import com.example.data.sports.LeagueSeasons
import com.example.data.sports.LineupPlayer
import com.example.data.sports.MatchEventType
import com.example.data.sports.MatchHighlightEvent
import com.example.data.sports.MatchStatItem
import com.example.data.sports.MatchSummaryDetails
import com.example.data.sports.RecentFormMatch
import com.example.data.sports.SportEvent
import com.example.data.sports.SportType
import com.example.data.sports.SportsDateFilter
import com.example.data.sports.StandingRow
import com.example.data.sports.StandingsGroup
import com.example.data.sports.TeamFormSummary
import com.example.data.sports.TeamInfo
import com.example.data.sports.TeamLineup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * HTTP client for ESPN's public, no-key scoreboard & match summary JSON endpoints:
 * - https://site.api.espn.com/apis/site/v2/sports/{sport}/{league}/scoreboard?dates=YYYYMMDD
 * - https://site.api.espn.com/apis/site/v2/sports/{sport}/{league}/summary?event={eventId}
 */
class EspnScoreboardClient(
    private val httpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    internal val requestSemaphore = Semaphore(permits = 6)
    private val learnedSoccerLeaguesById = ConcurrentHashMap<String, Pair<String, String>>()

    @Volatile
    private var cachedDynamicDirectory: List<LeagueDirectoryItem> = emptyList()

    internal fun learnSoccerLeagueId(leagueId: String?, leagueName: String, leagueSlug: String) {
        val cleanId = leagueId?.trim()
        if (cleanId.isNullOrBlank() || cleanId == "0") return
        val cleanSlug = leagueSlug.trim().lowercase(Locale.US)
        if (cleanSlug.isBlank() || cleanSlug == "all") return
        val cleanName = normalizeLeagueDisplayName(leagueName, cleanSlug)
        if (cleanName.equals("International Football", ignoreCase = true) || cleanName.equals("Football", ignoreCase = true)) {
            return
        }
        learnedSoccerLeaguesById[cleanId] = cleanName to cleanSlug
    }

    suspend fun fetchTeamSportScoreboard(
        sportPath: String,
        leagueSlug: String,
        fallbackLeagueName: String,
        sportType: SportType,
        todayEat: LocalDate,
        includeFutureDays: Boolean = true,
        futureOnly: Boolean = false,
        dateTokensOverride: List<String>? = null
    ): Result<List<SportEvent>> = withContext(Dispatchers.IO) {
        val dateTokens = dateTokensOverride ?: if (futureOnly) {
            SportsDateFilter.espnFutureOnlyDateParams(todayEat)
        } else {
            SportsDateFilter.espnSingleDateParams(todayEat, includeFutureDays)
        }
        val results = coroutineScope {
            dateTokens.map { dateToken ->
                async(Dispatchers.IO) {
                    requestSemaphore.withPermit {
                        val url = "$BASE_URL/$sportPath/$leagueSlug/scoreboard?dates=$dateToken&limit=100"
                        executeJsonRequest(url).recoverCatching {
                            val fallbackUrl = "$BASE_URL/$sportPath/$leagueSlug/scoreboard?dates=$dateToken"
                            executeJsonRequest(fallbackUrl).getOrThrow()
                        }
                    }
                }
            }.awaitAll()
        }

        val merged = LinkedHashMap<String, SportEvent>()
        var anySuccess = false
        var firstFailure: Throwable? = null

        for (res in results) {
            res.onSuccess { root ->
                anySuccess = true
                val leagueObj = root["leagues"]
                    ?.asArrayOrNull()
                    ?.firstOrNull()
                    ?.asObjectOrNull()
                val rawLeagueName = leagueObj?.stringOrNull("name")
                val resolvedLeagueName = cleanTournamentName(rawLeagueName)
                    ?.takeUnless { isGenericStageName(it) || it.equals("All Soccer", ignoreCase = true) }
                    ?: fallbackLeagueName
                val leagueName = normalizeLeagueDisplayName(resolvedLeagueName, leagueSlug)

                if (sportPath == "soccer" && leagueSlug != "all") {
                    learnSoccerLeagueId(leagueObj?.stringOrNull("id"), leagueName, leagueSlug)
                    val headerUidId = leagueObj?.stringOrNull("uid")
                        ?.let { UID_LEAGUE_REGEX.find(it)?.groupValues?.getOrNull(1) }
                    learnSoccerLeagueId(headerUidId, leagueName, leagueSlug)
                }

                val eventsArray = root["events"]?.asArrayOrNull().orEmpty()
                for (el in eventsArray) {
                    val evObj = el.asObjectOrNull() ?: continue
                    if (sportPath == "soccer" && leagueSlug != "all") {
                        val evUid = evObj.stringOrNull("uid")
                            ?: evObj["competitions"]?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("uid")
                        val evLeagueId = evUid?.let { UID_LEAGUE_REGEX.find(it)?.groupValues?.getOrNull(1) }
                        learnSoccerLeagueId(evLeagueId, leagueName, leagueSlug)
                    }
                    val parsed = parseTeamEvent(
                        obj = evObj,
                        sportType = sportType,
                        leagueName = leagueName,
                        sportPath = sportPath,
                        leagueSlug = leagueSlug
                    ) ?: continue
                    merged[parsed.id] = parsed
                }
            }.onFailure { err ->
                if (firstFailure == null) firstFailure = err
            }
        }

        if (anySuccess) {
            Result.success(merged.values.toList())
        } else {
            Result.failure(firstFailure ?: IOException("Unable to load $fallbackLeagueName scoreboard"))
        }
    }

    /**
     * Fetches ALL football competitions worldwide per date via ESPN's aggregated
     * `soccer/all/scoreboard` endpoint, resolving each match's exact competition
     * name and verified ESPN slug via `root.leagues[]`, `event.uid` (`s:600~l:{leagueId}`),
     * event links, and the built-in ESPN soccer league registry.
     */
    suspend fun fetchAllSoccerScoreboard(
        todayEat: LocalDate,
        includeFutureDays: Boolean = true,
        futureOnly: Boolean = false,
        dateTokensOverride: List<String>? = null,
        onDateBatchReady: (suspend (List<SportEvent>) -> Unit)? = null
    ): Result<List<SportEvent>> = withContext(Dispatchers.IO) {
        val dateTokens = dateTokensOverride ?: if (futureOnly) {
            SportsDateFilter.espnFutureOnlyDateParams(todayEat)
        } else {
            SportsDateFilter.espnSingleDateParams(todayEat, includeFutureDays)
        }
        val results = coroutineScope {
            dateTokens.map { dateToken ->
                async(Dispatchers.IO) {
                    val res = requestSemaphore.withPermit {
                        val url = "$BASE_URL/soccer/all/scoreboard?dates=$dateToken&limit=300"
                        executeJsonRequest(url).recoverCatching {
                            val fallbackUrl = "$BASE_URL/soccer/all/scoreboard?dates=$dateToken"
                            executeJsonRequest(fallbackUrl).getOrThrow()
                        }
                    }
                    res.map { root ->
                        val parsedBatch = parseAllSoccerResponse(root)
                        if (onDateBatchReady != null && parsedBatch.isNotEmpty()) {
                            onDateBatchReady(parsedBatch)
                        }
                        parsedBatch
                    }
                }
            }.awaitAll()
        }

        val merged = LinkedHashMap<String, SportEvent>()
        var anySuccess = false
        var firstFailure: Throwable? = null

        for (res in results) {
            res.onSuccess { batch ->
                anySuccess = true
                for (event in batch) {
                    merged[event.id] = event
                }
            }.onFailure { err ->
                if (firstFailure == null) firstFailure = err
            }
        }

        if (anySuccess) {
            Result.success(merged.values.toList())
        } else {
            Result.failure(firstFailure ?: IOException("Unable to load Football scoreboard"))
        }
    }

    private fun parseAllSoccerResponse(root: JsonObject): List<SportEvent> {
        val leagueById = HashMap<String, Pair<String, String>>()
        val leagueBySlug = HashMap<String, Pair<String, String>>()
        root["leagues"]?.asArrayOrNull()?.forEach { lEl ->
            val lObj = lEl.asObjectOrNull() ?: return@forEach
            val lId = lObj.stringOrNull("id")
            val rawLName = lObj.stringOrNull("name") ?: lObj.stringOrNull("shortName") ?: return@forEach
            val lName = cleanTournamentName(rawLName)
                ?.takeUnless { isGenericStageName(it) || it.equals("All Soccer", ignoreCase = true) }
                ?: return@forEach
            val lSlug = lObj.stringOrNull("slug")
                ?.takeIf { it.isNotBlank() && it != "all" }
                ?: lObj.stringOrNull("abbreviation")?.lowercase(Locale.US)?.takeIf { it != "all" }
                ?: resolveSoccerSlugByName(lName)
                ?: "all"
            if (!lId.isNullOrBlank() && lId != "0") {
                leagueById[lId] = lName to lSlug
            }
            if (lSlug != "all") {
                leagueBySlug[lSlug.lowercase(Locale.US)] = lName to lSlug
            }
        }

        val eventsArray = root["events"]?.asArrayOrNull().orEmpty()
        val parsed = ArrayList<SportEvent>(eventsArray.size)
        for (el in eventsArray) {
            val evObj = el.asObjectOrNull() ?: continue
            val (rawResolvedName, resolvedSlug) = resolveSoccerEventLeague(evObj, leagueById, leagueBySlug)
            val resolvedName = normalizeLeagueDisplayName(rawResolvedName, resolvedSlug)
            val event = parseTeamEvent(
                obj = evObj,
                sportType = SportType.FOOTBALL,
                leagueName = resolvedName,
                sportPath = "soccer",
                leagueSlug = resolvedSlug
            ) ?: continue
            parsed.add(event)
        }
        return parsed
    }

    internal fun resolveSoccerEventLeague(
        evObj: JsonObject,
        leagueById: Map<String, Pair<String, String>> = emptyMap(),
        leagueBySlug: Map<String, Pair<String, String>> = emptyMap()
    ): Pair<String, String> {
        val firstComp = evObj["competitions"]?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()

        // 1) Direct event.league or competitions[0].league object if present
        val directLeague = evObj["league"]?.asObjectOrNull()
            ?: firstComp?.get("league")?.asObjectOrNull()
        val directId = directLeague?.stringOrNull("id")
        val directName = cleanTournamentName(
            directLeague?.stringOrNull("name") ?: directLeague?.stringOrNull("shortName")
        )?.takeUnless { isGenericStageName(it) || it.equals("All Soccer", ignoreCase = true) }
        val directSlug = directLeague?.stringOrNull("slug")?.takeIf { it.isNotBlank() && it != "all" }
        if (directName != null) {
            val resolvedSlug = directSlug
                ?: directId?.let { KNOWN_SOCCER_LEAGUES_BY_ID[it]?.second }
                ?: resolveSoccerSlugByName(directName)
                ?: "all"
            return directName to resolvedSlug
        }

        // 2) Extract league id from event.uid ("s:600~l:23~e:401547417") or competitions[0].uid
        val uid = evObj.stringOrNull("uid") ?: firstComp?.stringOrNull("uid")
        if (!uid.isNullOrBlank()) {
            val leagueId = UID_LEAGUE_REGEX.find(uid)?.groupValues?.getOrNull(1)
            if (!leagueId.isNullOrBlank() && leagueId != "0") {
                leagueById[leagueId]?.let { (name, slug) ->
                    val cleaned = cleanTournamentName(name)
                    if (cleaned != null && !isGenericStageName(cleaned)) {
                        val betterSlug = slug.takeIf { it != "all" }
                            ?: learnedSoccerLeaguesById[leagueId]?.second
                            ?: KNOWN_SOCCER_LEAGUES_BY_ID[leagueId]?.second
                            ?: resolveSoccerSlugByName(cleaned)
                            ?: "all"
                        return cleaned to betterSlug
                    }
                }
                learnedSoccerLeaguesById[leagueId]?.let { return it }
                KNOWN_SOCCER_LEAGUES_BY_ID[leagueId]?.let { return it }
            }
        }

        // 3) Check event.links[], competitions[0].links[], and $ref URLs for an embedded ESPN league slug
        val linkSlug = extractLeagueSlugFromLinks(evObj)
            ?: firstComp?.let { extractLeagueSlugFromLinks(it) }
            ?: evObj["season"]?.asObjectOrNull()?.let { extractLeagueSlugFromLinks(it) }
        if (!linkSlug.isNullOrBlank()) {
            leagueBySlug[linkSlug.lowercase(Locale.US)]?.let { (name, slug) ->
                val cleaned = cleanTournamentName(name)
                if (cleaned != null && !isGenericStageName(cleaned)) return cleaned to slug
            }
            KNOWN_SOCCER_LEAGUES_BY_SLUG[linkSlug.lowercase(Locale.US)]?.let { return it to linkSlug }
        }

        // 4) Check competitions[0].notes[].headline and event.notes[].headline
        //    (e.g. "UEFA Europa League - League Phase" or "Quarterfinals - UEFA Europa League")
        val noteName = extractLeagueNameFromNotes(firstComp)
            ?: extractLeagueNameFromNotes(evObj)
        if (noteName != null) {
            val slug = linkSlug ?: resolveSoccerSlugByName(noteName) ?: "all"
            return noteName to slug
        }

        // 5) Check season.displayName / season.name (prefer full tournament name over stage slug)
        val seasonObj = evObj["season"]?.asObjectOrNull()
        val seasonCandidates = listOfNotNull(
            seasonObj?.stringOrNull("displayName"),
            seasonObj?.stringOrNull("name"),
            evObj["league"]?.asObjectOrNull()?.stringOrNull("displayName")
        )
        for (rawCandidate in seasonCandidates) {
            val cleaned = cleanTournamentName(rawCandidate)
            if (cleaned != null && !isGenericStageName(cleaned) && !cleaned.equals("All Soccer", ignoreCase = true)) {
                val slug = linkSlug ?: resolveSoccerSlugByName(cleaned) ?: "all"
                return cleaned to slug
            }
        }

        // 6) Match season.slug ONLY when it refers to an actual competition, never a stage like "league-phase"
        val seasonSlug = seasonObj?.stringOrNull("slug")
        if (!seasonSlug.isNullOrBlank()) {
            val lower = seasonSlug.lowercase(Locale.US)
            leagueBySlug[lower]?.let { (name, slug) ->
                val cleaned = cleanTournamentName(name)
                if (cleaned != null && !isGenericStageName(cleaned)) return cleaned to slug
            }
            leagueBySlug.entries.firstOrNull { (slugKey, _) ->
                slugKey.length >= 4 && lower.contains(slugKey)
            }?.value?.let { (name, slug) ->
                val cleaned = cleanTournamentName(name)
                if (cleaned != null && !isGenericStageName(cleaned)) return cleaned to slug
            }

            val prettified = cleanTournamentName(prettifySlug(seasonSlug))
            if (prettified != null && !isGenericStageName(prettified)) {
                val guessedSlug = linkSlug ?: resolveSoccerSlugByName(prettified) ?: "all"
                return prettified to guessedSlug
            }
        }

        // 7) Check competitions[0].type text/abbreviation for explicit competition markers (e.g. Friendly)
        val compTypeObj = firstComp?.get("type")?.asObjectOrNull()
        val compTypeCandidates = listOfNotNull(
            compTypeObj?.stringOrNull("text"),
            compTypeObj?.stringOrNull("abbreviation")
        )
        for (typeText in compTypeCandidates) {
            val matchedSlug = resolveSoccerSlugByName(typeText)
            if (matchedSlug != null) {
                val canonical = KNOWN_SOCCER_LEAGUES_BY_SLUG[matchedSlug] ?: typeText
                return canonical to matchedSlug
            }
        }

        // 8) Prettify non-"all" linkSlug if present (e.g. "uefa.wchampions" -> "UEFA Wchampions" fallback)
        if (!linkSlug.isNullOrBlank()) {
            val fromSlug = cleanTournamentName(prettifySlug(linkSlug.replace('.', '-')))
            if (fromSlug != null && !isGenericStageName(fromSlug)) {
                return fromSlug to linkSlug
            }
        }

        return "International Football" to (linkSlug ?: "all")
    }

    private fun extractLeagueNameFromNotes(containerObj: JsonObject?): String? {
        val notes = containerObj?.get("notes")?.asArrayOrNull().orEmpty()
        for (el in notes) {
            val headline = el.asObjectOrNull()?.stringOrNull("headline") ?: continue
            // First check if any known tournament name appears anywhere in the headline
            // (handles stage-first headlines like "Quarterfinals - 1st Leg - UEFA Europa League").
            val matchedSlug = resolveSoccerSlugByName(headline)
            if (matchedSlug != null) {
                KNOWN_SOCCER_LEAGUES_BY_SLUG[matchedSlug]?.let { return it }
            }
            // Otherwise inspect every delimited segment rather than only the first token.
            val segments = headline.split(" - ", " — ", ": ", ", ")
            for (segment in segments) {
                val cleaned = cleanTournamentName(segment.trim())
                if (cleaned != null && !isGenericStageName(cleaned) && !cleaned.equals("All Soccer", ignoreCase = true)) {
                    return cleaned
                }
            }
        }
        return null
    }

    private fun prettifySlug(slug: String): String {
        return slug
            .replace(Regex("^\\d{4}(-\\d{2,4})?-"), "")
            .replace("-", " ")
            .replace("_", " ")
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                if (word.lowercase(Locale.US) in UPPERCASE_ACRONYMS) {
                    word.uppercase(Locale.US)
                } else {
                    word.replaceFirstChar { it.titlecase(Locale.US) }
                }
            }
    }

    private fun cleanTournamentName(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var cleaned = raw.trim()
            // Strip leading season year prefixes like "2025-26 " or "2026 "
            .replace(Regex("^\\d{4}([/-]\\d{2,4})?\\s+"), "")
            // Strip trailing stage/phase suffixes like " - League Phase", ", Group Stage", " (Group A)"
            .replace(
                Regex(
                    "\\s*([-—:,]|\\()\\s*(league\\s+phase|league\\s+stage|group\\s+phase|group\\s+stage|group\\s+[a-z0-9]+|regular\\s+season|knockout\\s+(stage|phase|round|play-?offs?)|round\\s+of\\s+\\d+|quarter-?finals?|semi-?finals?|play-?offs?|qualifying.*|preliminary.*|opening\\s+round|(first|second|third|fourth|fifth|1st|2nd|3rd|4th|5th)\\s+round)\\)?$",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .trim()
        // Strip wrapping punctuation if any remained
        cleaned = cleaned.trimEnd('-', '—', ':', ',', ' ').trim()
        return cleaned.takeIf { it.isNotBlank() }
    }

    internal fun isGenericStageName(name: String): Boolean {
        val norm = name.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (norm.isEmpty()) return true
        if (norm in GENERIC_STAGE_NAMES) return true
        return GENERIC_STAGE_PATTERNS.any { it.matches(norm) }
    }

    private fun extractLeagueSlugFromLinks(obj: JsonObject): String? {
        // Check $ref URL if present (e.g., ".../v2/sports/soccer/leagues/uefa.europa/...")
        obj.stringOrNull("\$ref")?.let { refUrl ->
            extractLeagueSlugFromUrl(refUrl)?.let { return it }
        }
        val links = obj["links"]?.asArrayOrNull().orEmpty()
        for (el in links) {
            val href = el.asObjectOrNull()?.stringOrNull("href") ?: continue
            extractLeagueSlugFromUrl(href)?.let { return it }
        }
        return null
    }

    private fun extractLeagueSlugFromUrl(url: String): String? {
        for (regex in LEAGUE_HREF_SLUG_REGEXES) {
            val candidate = regex.find(url)?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
            if (!candidate.isNullOrBlank() && candidate !in IGNORED_HREF_SLUGS) {
                return candidate
            }
        }
        return null
    }

    /**
     * Fetches rich live football match summary (boxscore stats, goal/card timeline,
     * positional lineups with player ratings, standings, and last-5 form) from ESPN's public summary endpoint.
     * Emits [onBaseSummaryReady] immediately once the primary summary JSON parses so live Stats and
     * Timeline render without waiting on secondary Standings or Last-5 fallback requests.
     */
    suspend fun fetchMatchSummary(
        event: SportEvent,
        onBaseSummaryReady: ((MatchSummaryDetails) -> Unit)? = null
    ): Result<MatchSummaryDetails> =
        withContext(Dispatchers.IO) {
            val sportPath = event.sportPath ?: "soccer"
            val providerId = event.providerEventId
            if (providerId.isNullOrBlank()) {
                return@withContext Result.success(
                    MatchSummaryDetails(
                        eventId = event.id,
                        timeline = event.highlights,
                        homeLinescores = event.homeTeam?.linescores.orEmpty(),
                        awayLinescores = event.awayTeam?.linescores.orEmpty(),
                        venue = event.venue
                    )
                )
            }

            val preferredSlug = event.leagueSlug?.takeIf { it.isNotBlank() && it != "all" }
                ?: resolveSoccerSlugByName(event.competitionName)
                ?: "all"

            val primaryUrl = "$BASE_URL/$sportPath/$preferredSlug/summary?event=$providerId"
            var summaryRes = requestSemaphore.withPermit { executeJsonRequest(primaryUrl) }

            // If preferred slug failed and isn't "all", fall back to soccer/all/summary
            if (summaryRes.isFailure && preferredSlug != "all") {
                summaryRes = requestSemaphore.withPermit {
                    executeJsonRequest("$BASE_URL/soccer/all/summary?event=$providerId")
                }
            }

            summaryRes.map { root ->
                val baseSummary = parseMatchSummary(root, event)
                // Deliver Stats, Timeline, Score & Lineups immediately before any fallback calls
                onBaseSummaryReady?.invoke(baseSummary)

                val resolvedLeagueSlug = root["header"]?.asObjectOrNull()
                    ?.get("league")?.asObjectOrNull()
                    ?.stringOrNull("slug")
                    ?.takeIf { it.isNotBlank() && it != "all" }
                    ?: root["header"]?.asObjectOrNull()
                        ?.get("competitions")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()
                        ?.get("league")?.asObjectOrNull()
                        ?.stringOrNull("slug")
                        ?.takeIf { it.isNotBlank() && it != "all" }
                    ?: preferredSlug.takeIf { it != "all" }
                    ?: resolveSoccerSlugByName(event.competitionName)

                // Concurrently hydrate standings, last-5-games, and H2H if missing from summary JSON
                coroutineScope {
                    val standingsDeferred = if (baseSummary.standingsGroups.isEmpty() && !resolvedLeagueSlug.isNullOrBlank()) {
                        async(Dispatchers.IO) {
                            fetchStandingsFallback(sportPath, resolvedLeagueSlug)
                        }
                    } else null

                    val headerCompForIds = root["header"]?.asObjectOrNull()
                        ?.get("competitions")?.asArrayOrNull()
                        ?.firstOrNull()?.asObjectOrNull()
                    val headerCompsForIds = headerCompForIds?.get("competitions")?.asArrayOrNull()
                        ?.firstOrNull()?.asObjectOrNull()
                        ?.get("competitors")?.asArrayOrNull()?.mapNotNull { it.asObjectOrNull() }
                        ?: headerCompForIds?.get("competitors")?.asArrayOrNull().orEmpty().mapNotNull { it.asObjectOrNull() }
                    val resolvedHomeId = headerCompsForIds.firstOrNull {
                        it.stringOrNull("homeAway").equals("home", ignoreCase = true)
                    }?.let { it["team"]?.asObjectOrNull()?.stringOrNull("id") ?: it.stringOrNull("id") }
                        ?: event.homeTeam?.id?.takeIf { it.isNotBlank() }
                    val resolvedAwayId = headerCompsForIds.firstOrNull {
                        it.stringOrNull("homeAway").equals("away", ignoreCase = true)
                    }?.let { it["team"]?.asObjectOrNull()?.stringOrNull("id") ?: it.stringOrNull("id") }
                        ?: event.awayTeam?.id?.takeIf { it.isNotBlank() }

                    val homeTeam = event.homeTeam?.let { t ->
                        if (t.id.isBlank() && !resolvedHomeId.isNullOrBlank()) t.copy(id = resolvedHomeId) else t
                    }
                    val awayTeam = event.awayTeam?.let { t ->
                        if (t.id.isBlank() && !resolvedAwayId.isNullOrBlank()) t.copy(id = resolvedAwayId) else t
                    }
                    val homeFormDeferred = if (baseSummary.homeForm?.recentMatches.isNullOrEmpty() &&
                        homeTeam != null && homeTeam.id.isNotBlank()
                    ) {
                        async(Dispatchers.IO) {
                            fetchTeamRecentFiveFallback(
                                sportPath = sportPath,
                                leagueSlug = resolvedLeagueSlug,
                                team = homeTeam,
                                fallbackLetters = baseSummary.homeForm?.fallbackFormLetters.orEmpty()
                            )
                        }
                    } else null

                    val awayFormDeferred = if (baseSummary.awayForm?.recentMatches.isNullOrEmpty() &&
                        awayTeam != null && awayTeam.id.isNotBlank()
                    ) {
                        async(Dispatchers.IO) {
                            fetchTeamRecentFiveFallback(
                                sportPath = sportPath,
                                leagueSlug = resolvedLeagueSlug,
                                team = awayTeam,
                                fallbackLetters = baseSummary.awayForm?.fallbackFormLetters.orEmpty()
                            )
                        }
                    } else null

                    val finalStandings = baseSummary.standingsGroups.ifEmpty {
                        standingsDeferred?.await().orEmpty()
                    }
                    val finalHomeForm = if (!baseSummary.homeForm?.recentMatches.isNullOrEmpty()) {
                        baseSummary.homeForm
                    } else {
                        homeFormDeferred?.await() ?: baseSummary.homeForm
                    }
                    val finalAwayForm = if (!baseSummary.awayForm?.recentMatches.isNullOrEmpty()) {
                        baseSummary.awayForm
                    } else {
                        awayFormDeferred?.await() ?: baseSummary.awayForm
                    }

                    baseSummary.copy(
                        standingsGroups = finalStandings,
                        homeForm = finalHomeForm,
                        awayForm = finalAwayForm
                    )
                }
            }
        }

    internal fun parseMatchSummary(root: JsonObject, event: SportEvent): MatchSummaryDetails {
        val fallbackHomeId = event.homeTeam?.id?.takeIf { it.isNotBlank() }
        val fallbackAwayId = event.awayTeam?.id?.takeIf { it.isNotBlank() }

        // 1) Header competition, live status/score, linescores & canonical home/away IDs
        val headerComp = root["header"]?.asObjectOrNull()
            ?.get("competitions")?.asArrayOrNull()
            ?.firstOrNull()?.asObjectOrNull()

        val headerCompetitors = headerComp?.get("competitions")?.asArrayOrNull()
            ?.firstOrNull()?.asObjectOrNull()
            ?.get("competitors")?.asArrayOrNull()?.mapNotNull { it.asObjectOrNull() }
            ?: headerComp?.get("competitors")?.asArrayOrNull().orEmpty().mapNotNull { it.asObjectOrNull() }

        val homeHeader = headerCompetitors.firstOrNull {
            it.stringOrNull("homeAway").equals("home", ignoreCase = true)
        } ?: headerCompetitors.firstOrNull {
            fallbackHomeId != null && (it.stringOrNull("id") == fallbackHomeId ||
                it["team"]?.asObjectOrNull()?.stringOrNull("id") == fallbackHomeId)
        }
        val awayHeader = headerCompetitors.firstOrNull {
            it.stringOrNull("homeAway").equals("away", ignoreCase = true)
        } ?: headerCompetitors.firstOrNull {
            fallbackAwayId != null && (it.stringOrNull("id") == fallbackAwayId ||
                it["team"]?.asObjectOrNull()?.stringOrNull("id") == fallbackAwayId)
        } ?: headerCompetitors.firstOrNull { it != homeHeader }

        val homeId = homeHeader?.get("team")?.asObjectOrNull()?.stringOrNull("id")
            ?: homeHeader?.stringOrNull("id")
            ?: fallbackHomeId
        val awayId = awayHeader?.get("team")?.asObjectOrNull()?.stringOrNull("id")
            ?: awayHeader?.stringOrNull("id")
            ?: fallbackAwayId

        val headerStatusObj = headerComp?.get("status")?.asObjectOrNull()
        val (liveStatus, liveStatusDetail, liveClock) = if (headerStatusObj != null) {
            parseStatus(headerStatusObj)
        } else {
            Triple(null, null, null)
        }
        val showHeaderScore = liveStatus == EventStatus.LIVE || liveStatus == EventStatus.FINISHED
        val liveHomeScore = if (showHeaderScore) extractScoreString(homeHeader) else null
        val liveAwayScore = if (showHeaderScore) extractScoreString(awayHeader) else null

        val homeLines = parseLinescores(homeHeader).ifEmpty { event.homeTeam?.linescores.orEmpty() }
        val awayLines = parseLinescores(awayHeader).ifEmpty { event.awayTeam?.linescores.orEmpty() }

        val effectiveStatus = liveStatus ?: event.status
        val hasMatchStarted = effectiveStatus == EventStatus.LIVE || effectiveStatus == EventStatus.FINISHED

        // 2) Boxscore team statistics — ONLY for live or finished games (never pre-match/season stats before kickoff)
        val stats = if (hasMatchStarted) {
            val boxTeams = root["boxscore"]?.asObjectOrNull()
                ?.get("teams")?.asArrayOrNull()
                .orEmpty().mapNotNull { it.asObjectOrNull() }

            var homeBox: JsonObject? = null
            var awayBox: JsonObject? = null
            if (boxTeams.size >= 2) {
                homeBox = boxTeams.firstOrNull { box ->
                    box.stringOrNull("homeAway").equals("home", ignoreCase = true) ||
                        (homeId != null && box["team"]?.asObjectOrNull()?.stringOrNull("id") == homeId)
                }
                awayBox = boxTeams.firstOrNull { box ->
                    box != homeBox && (box.stringOrNull("homeAway").equals("away", ignoreCase = true) ||
                        (awayId != null && box["team"]?.asObjectOrNull()?.stringOrNull("id") == awayId))
                }
                if (homeBox == null && awayBox != null) {
                    homeBox = boxTeams.firstOrNull { it != awayBox }
                }
                if (awayBox == null && homeBox != null) {
                    awayBox = boxTeams.firstOrNull { it != homeBox }
                }
                if (homeBox == null || awayBox == null) {
                    homeBox = boxTeams[0]
                    awayBox = boxTeams[1]
                }
            }

            val homeStatsMap = homeBox?.let(::extractStatMap).orEmpty()
            val awayStatsMap = awayBox?.let(::extractStatMap).orEmpty()
            buildStatComparisons(
                homeMap = homeStatsMap,
                awayMap = awayStatsMap,
                homeBox = homeBox,
                awayBox = awayBox
            )
        } else {
            emptyList()
        }

        // 3) Key timeline events (goals, penalties, own goals, cards) — ONLY once match has started
        val parsedTimeline = if (hasMatchStarted) {
            parseSummaryKeyEvents(root, homeId)
                .ifEmpty { parseCompetitionDetails(headerComp, homeId) }
                .ifEmpty { event.highlights }
        } else {
            emptyList()
        }

        // 4) Football Lineups (`rosters`) with computed out-of-10 match ratings for live/finished games
        val (homeLineup, awayLineup) = parseLineups(root, homeId, awayId, effectiveStatus)

        // 5) Standings embedded in summary JSON
        val standingsGroups = parseStandingsFromRoot(root["standings"]?.asObjectOrNull())

        // 6) Last 5 games across all competitions (`boxscore.form` / `lastFiveGames` / header form string)
        val homeFallbackLetters = parseFormLetters(homeHeader?.stringOrNull("form"))
        val awayFallbackLetters = parseFormLetters(awayHeader?.stringOrNull("form"))
        val (homeForm, awayForm) = parseRecentForm(
            root = root,
            event = event,
            resolvedHomeId = homeId,
            resolvedAwayId = awayId,
            homeFallbackLetters = homeFallbackLetters,
            awayFallbackLetters = awayFallbackLetters
        )

        // 7) Last 5 Head-to-Head meetings (`headToHeadGames`) if available
        val headToHead = parseHeadToHead(
            root = root,
            event = event,
            resolvedHomeId = homeId,
            resolvedAwayId = awayId,
            homeHeader = homeHeader,
            awayHeader = awayHeader
        )

        // 8) Venue & attendance
        val gameInfo = root["gameInfo"]?.asObjectOrNull()
        val venueName = gameInfo?.get("venue")?.asObjectOrNull()?.stringOrNull("fullName")
            ?: event.venue
        val attendanceRaw = gameInfo?.stringOrNull("attendance")?.toLongOrNull()
        val attendanceFormatted = attendanceRaw?.takeIf { it > 0L }?.let {
            NumberFormat.getIntegerInstance(Locale.US).format(it)
        }

        return MatchSummaryDetails(
            eventId = event.id,
            stats = stats,
            timeline = parsedTimeline,
            homeLinescores = homeLines,
            awayLinescores = awayLines,
            homeLineup = homeLineup,
            awayLineup = awayLineup,
            standingsGroups = standingsGroups,
            homeForm = homeForm,
            awayForm = awayForm,
            headToHead = headToHead,
            venue = venueName,
            attendance = attendanceFormatted,
            liveStatus = liveStatus,
            liveStatusDetail = liveStatusDetail?.takeIf { it.isNotBlank() },
            liveClockDisplay = liveClock,
            liveHomeScore = liveHomeScore,
            liveAwayScore = liveAwayScore,
            isLoading = false,
            errorMessage = null
        )
    }

    private fun extractScoreString(compObj: JsonObject?): String? {
        if (compObj == null) return null
        val scoreEl = compObj["score"] ?: return null
        val raw = scoreEl.asObjectOrNull()?.stringOrNull("displayValue")
            ?: scoreEl.asObjectOrNull()?.stringOrNull("value")
            ?: runCatching { scoreEl.jsonPrimitive.contentOrNull }.getOrNull()
        return raw?.trim()?.takeIf { it.isNotBlank() }?.removeSuffix(".0")
    }

    private fun parseSubFlag(el: JsonElement?): Boolean {
        if (el == null) return false
        val objFlag = el.asObjectOrNull()?.get("didSub")?.jsonPrimitive?.booleanOrNull
        if (objFlag != null) return objFlag
        return runCatching { el.jsonPrimitive.booleanOrNull == true }.getOrDefault(false)
    }

    private fun parseLineups(
        root: JsonObject,
        homeId: String?,
        awayId: String?,
        effectiveStatus: EventStatus
    ): Pair<TeamLineup?, TeamLineup?> {
        val rosters = root["rosters"]?.asArrayOrNull().orEmpty().mapNotNull { it.asObjectOrNull() }
        if (rosters.isEmpty()) return null to null

        val parsed = rosters.mapNotNull { teamObj ->
            val tInfo = teamObj["team"]?.asObjectOrNull()
            val tId = tInfo?.stringOrNull("id").orEmpty()
            val tName = tInfo?.stringOrNull("shortDisplayName")
                ?: tInfo?.stringOrNull("displayName")
                ?: return@mapNotNull null
            val tLogo = tInfo?.stringOrNull("logo")
                ?: tInfo?.get("logos")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
            val formation = teamObj.stringOrNull("formation")
                ?: teamObj["formation"]?.asObjectOrNull()?.stringOrNull("displayName")
                ?: teamObj["formation"]?.asObjectOrNull()?.stringOrNull("name")
            val homeAway = teamObj.stringOrNull("homeAway")
            val playersArr = teamObj["roster"]?.asArrayOrNull().orEmpty().mapNotNull { it.asObjectOrNull() }
            if (playersArr.isEmpty()) return@mapNotNull null

            val startersWithOrder = ArrayList<Pair<Int, LineupPlayer>>()
            val subs = ArrayList<LineupPlayer>()
            playersArr.forEachIndexed { idx, pObj ->
                val athlete = pObj["athlete"]?.asObjectOrNull()
                val name = athlete?.stringOrNull("shortName")
                    ?: athlete?.stringOrNull("displayName")
                    ?: athlete?.stringOrNull("fullName")
                    ?: return@forEachIndexed
                val jersey = pObj.stringOrNull("jersey") ?: athlete?.stringOrNull("jersey")
                val pos = pObj["position"]?.asObjectOrNull()?.stringOrNull("abbreviation")
                    ?: athlete?.get("position")?.asObjectOrNull()?.stringOrNull("abbreviation")
                val isStarter = pObj["starter"]?.jsonPrimitive?.booleanOrNull == true
                val subIn = parseSubFlag(pObj["subbedIn"])
                val subOut = parseSubFlag(pObj["subbedOut"])
                val rawPlace = pObj.stringOrNull("formationPlace")?.toIntOrNull()
                val place = rawPlace ?: (idx + 1)

                val playerStats = extractPlayerNumericStats(pObj)
                val rating = computePlayerRating(
                    stats = playerStats,
                    position = pos,
                    isStarter = isStarter,
                    subbedIn = subIn,
                    effectiveStatus = effectiveStatus
                )

                val player = LineupPlayer(
                    name = name,
                    jersey = jersey,
                    position = pos,
                    isStarter = isStarter,
                    subbedIn = subIn,
                    subbedOut = subOut,
                    formationPlace = rawPlace,
                    rating = rating
                )
                if (isStarter) {
                    startersWithOrder.add(place to player)
                } else {
                    subs.add(player)
                }
            }
            val starters = startersWithOrder.sortedBy { it.first }.map { it.second }
            if (starters.isEmpty() && subs.isEmpty()) return@mapNotNull null
            Triple(
                homeAway,
                tId,
                TeamLineup(
                    teamId = tId,
                    teamName = tName,
                    teamLogoUrl = tLogo,
                    formation = formation,
                    starters = starters,
                    substitutes = subs
                )
            )
        }
        if (parsed.isEmpty()) return null to null

        val home = parsed.firstOrNull {
            it.first.equals("home", ignoreCase = true) || (homeId != null && it.second == homeId)
        }?.third ?: parsed.getOrNull(0)?.third
        val away = parsed.firstOrNull {
            it.third != home && (it.first.equals("away", ignoreCase = true) || (awayId != null && it.second == awayId))
        }?.third ?: parsed.firstOrNull { it.third != home }?.third
        return home to away
    }

    private fun extractPlayerNumericStats(pObj: JsonObject): Map<String, Double> {
        val statsArr = pObj["stats"]?.asArrayOrNull() ?: return emptyMap()
        val result = HashMap<String, Double>()
        for (el in statsArr) {
            val sObj = el.asObjectOrNull() ?: continue
            val value = sObj.stringOrNull("value")?.toDoubleOrNull()
                ?: sObj.stringOrNull("displayValue")?.toDoubleOrNull()
                ?: continue
            sObj.stringOrNull("name")?.lowercase(Locale.US)?.let { result[it] = value }
            sObj.stringOrNull("abbreviation")?.lowercase(Locale.US)?.let { result.putIfAbsent(it, value) }
        }
        return result
    }

    private fun computePlayerRating(
        stats: Map<String, Double>,
        position: String?,
        isStarter: Boolean,
        subbedIn: Boolean,
        effectiveStatus: EventStatus
    ): Double? {
        if (effectiveStatus != EventStatus.LIVE && effectiveStatus != EventStatus.FINISHED) {
            return null
        }
        val appearances = stats["appearances"] ?: 0.0
        if (!isStarter && !subbedIn && appearances <= 0.0) {
            return null
        }
        val directRating = stats["rating"]
        if (directRating != null && directRating in 1.0..10.0) {
            return kotlin.math.round(directRating * 10.0) / 10.0
        }

        val goals = stats["totalgoals"] ?: stats["goals"] ?: 0.0
        val assists = stats["goalassists"] ?: stats["assists"] ?: 0.0
        val shotsOnTarget = stats["shotsontarget"] ?: 0.0
        val totalShots = stats["totalshots"] ?: 0.0
        val saves = stats["saves"] ?: 0.0
        val goalsConceded = stats["goalsconceded"] ?: 0.0
        val foulsCommitted = stats["foulscommitted"] ?: 0.0
        val foulsSuffered = stats["foulssuffered"] ?: 0.0
        val yellowCards = stats["yellowcards"] ?: 0.0
        val redCards = stats["redcards"] ?: 0.0
        val ownGoals = stats["owngoals"] ?: 0.0

        val pos = position.orEmpty().uppercase(Locale.US)
        val isGkOrDef = pos == "G" || pos == "GK" || pos.contains("D") || pos.contains("B")

        var score = if (isStarter) 6.5 else 6.2
        score += goals * 1.05
        score += assists * 0.70
        score += shotsOnTarget * 0.22
        score += (totalShots - shotsOnTarget).coerceAtLeast(0.0) * 0.05
        score += saves * 0.28
        score += foulsSuffered * 0.07
        score -= foulsCommitted * 0.09
        score -= yellowCards * 0.35
        score -= redCards * 1.50
        score -= ownGoals * 0.90
        if (isGkOrDef) {
            if (goalsConceded <= 0.0) {
                score += 0.40
            } else {
                score -= goalsConceded * 0.22
            }
        }
        val clamped = score.coerceIn(3.5, 9.9)
        return kotlin.math.round(clamped * 10.0) / 10.0
    }

    suspend fun fetchLeagueStandings(
        leagueSlug: String,
        seasonYear: Int? = null
    ): Result<List<StandingsGroup>> =
        withContext(Dispatchers.IO) {
            val cleanSlug = leagueSlug.trim().lowercase(Locale.US)
            if (cleanSlug.isBlank() || cleanSlug == "all") {
                return@withContext Result.success(emptyList())
            }
            val seasonUrl = if (seasonYear != null) {
                "$STANDINGS_BASE_URL/soccer/$cleanSlug/standings?season=$seasonYear"
            } else {
                "$STANDINGS_BASE_URL/soccer/$cleanSlug/standings"
            }
            val primary = requestSemaphore.withPermit { executeJsonRequest(seasonUrl) }
                .map { root -> parseStandingsFromRoot(root) }
            val primaryGroups = primary.getOrNull().orEmpty()
            val isDefaultSeason = seasonYear == null || seasonYear == LeagueSeasons.toEspnYear(LeagueSeasons.defaultSeason)
            if (primaryGroups.isNotEmpty()) {
                return@withContext primary
            }
            if (!isDefaultSeason && primary.isSuccess) {
                return@withContext primary
            }
            // Fallback to default current standings URL when requested season is empty or unavailable
            val fallbackUrl = "$STANDINGS_BASE_URL/soccer/$cleanSlug/standings"
            val fallback = requestSemaphore.withPermit { executeJsonRequest(fallbackUrl) }
                .map { root -> parseStandingsFromRoot(root) }
            if (fallback.isSuccess) fallback else primary
        }

    fun seedDynamicLeagueDirectory(items: List<LeagueDirectoryItem>) {
        if (items.isEmpty()) return
        cachedDynamicDirectory = items
        items.forEach { item ->
            val numericId = Regex("/(\\d+)\\.png").find(item.logoUrl.orEmpty())?.groupValues?.getOrNull(1)
            learnSoccerLeagueId(numericId, item.name, item.slug)
        }
    }

    fun getSoccerLeagueDirectory(): List<LeagueDirectoryItem> {
        return cachedDynamicDirectory.takeIf { it.isNotEmpty() } ?: OFFICIAL_LEAGUE_DIRECTORY
    }

    /**
     * Dynamically fetches the global football competition directory from ESPN's Core API
     * (`/v2/sports/soccer/leagues?limit=300`) instead of relying on a fixed static list,
     * hydrating each league's display name, cup flag, numeric ID, and logo URL.
     */
    suspend fun fetchDynamicSoccerLeagueDirectory(
        maxItems: Int = 180
    ): Result<List<LeagueDirectoryItem>> = withContext(Dispatchers.IO) {
        val listUrl = "$CORE_LEAGUES_URL?limit=300"
        val listRes = requestSemaphore.withPermit { executeJsonRequest(listUrl) }
        val root = listRes.getOrElse { err -> return@withContext Result.failure(err) }

        val refSlugs = root["items"]?.asArrayOrNull().orEmpty()
            .mapNotNull { el ->
                val ref = el.asObjectOrNull()?.stringOrNull("\$ref") ?: return@mapNotNull null
                CORE_LEAGUE_REF_REGEX.find(ref)?.groupValues?.getOrNull(1)
                    ?.trim()
                    ?.lowercase(Locale.US)
                    ?.takeIf { it.isNotBlank() && it != "all" }
            }
            .distinct()
            .take(maxItems)

        if (refSlugs.isEmpty()) {
            return@withContext Result.failure(IOException("ESPN league directory returned empty list"))
        }

        val resolved = coroutineScope {
            refSlugs.mapIndexed { idx, slug ->
                async(Dispatchers.IO) {
                    val itemUrl = "$CORE_LEAGUES_URL/$slug?lang=en&region=us"
                    val detailObj = requestSemaphore.withPermit { executeJsonRequest(itemUrl) }.getOrNull()
                    val parsed = if (detailObj != null) parseCoreLeagueItem(slug, detailObj) else null
                    idx to parsed
                }
            }.awaitAll()
        }
            .sortedBy { it.first }
            .mapNotNull { it.second }
            .distinctBy { it.slug.lowercase(Locale.US) }

        if (resolved.isNotEmpty()) {
            cachedDynamicDirectory = resolved
            Result.success(resolved)
        } else {
            Result.failure(IOException("Unable to hydrate dynamic ESPN league entries"))
        }
    }

    internal fun parseCoreLeagueItem(slug: String, obj: JsonObject): LeagueDirectoryItem? {
        val cleanSlug = slug.trim().lowercase(Locale.US)
        if (cleanSlug.isBlank() || cleanSlug == "all") return null
        val rawName = obj.stringOrNull("name") ?: obj.stringOrNull("shortName") ?: return null
        val cleanedName = cleanTournamentName(rawName) ?: rawName
        val normalizedName = normalizeLeagueDisplayName(cleanedName, cleanSlug)
        val espnId = obj.stringOrNull("id")
        if (!espnId.isNullOrBlank()) {
            learnSoccerLeagueId(espnId, normalizedName, cleanSlug)
        }
        val isCup = runCatching { obj["isTournament"]?.jsonPrimitive?.booleanOrNull }.getOrNull()
            ?: run {
                val lower = "$cleanSlug $normalizedName".lowercase(Locale.US)
                lower.contains("cup") || lower.contains("copa") || lower.contains("champions") ||
                    lower.contains("europa") || lower.contains("conference") || lower.contains("world") ||
                    lower.contains("euro") || lower.contains("nations") || lower.contains("libertadores")
            }
        val logoUrl = obj["logos"]?.asArrayOrNull()
            ?.firstOrNull()
            ?.asObjectOrNull()
            ?.stringOrNull("href")
            ?: espnLogo(espnId)
        val country = LeagueDirectoryItem.inferCountrySection(cleanSlug, normalizedName)
        return LeagueDirectoryItem(
            id = cleanSlug,
            name = normalizedName,
            slug = cleanSlug,
            region = country,
            countrySection = country,
            logoUrl = logoUrl,
            isCup = isCup
        )
    }

    private suspend fun fetchStandingsFallback(
        sportPath: String,
        leagueSlug: String
    ): List<StandingsGroup> {
        val url = "$STANDINGS_BASE_URL/$sportPath/$leagueSlug/standings"
        return requestSemaphore.withPermit { executeJsonRequest(url) }.getOrNull()?.let { root ->
            parseStandingsFromRoot(root)
        }.orEmpty()
    }

    internal fun parseStandingsFromRoot(
        standingsObj: JsonObject?
    ): List<StandingsGroup> {
        if (standingsObj == null) return emptyList()
        val groups = ArrayList<StandingsGroup>()

        fun collectGroups(node: JsonObject, fallbackTitle: String) {
            val nodeTitle = node.stringOrNull("header")
                ?: node.stringOrNull("name")
                ?: node.stringOrNull("shortName")
                ?: fallbackTitle

            val entries = node["standings"]?.asObjectOrNull()
                ?.get("entries")?.asArrayOrNull()
                .orEmpty().mapNotNull { it.asObjectOrNull() }
            if (entries.isNotEmpty()) {
                val rows = parseStandingEntries(entries)
                if (rows.isNotEmpty()) {
                    groups.add(StandingsGroup(groupName = nodeTitle, rows = rows))
                }
            }

            val children = node["groups"]?.asArrayOrNull() ?: node["children"]?.asArrayOrNull()
            children?.forEach { el ->
                el.asObjectOrNull()?.let { child -> collectGroups(child, nodeTitle) }
            }
        }

        collectGroups(standingsObj, "Standings")
        return groups
    }

    private fun parseStandingEntries(
        entries: List<JsonObject>
    ): List<StandingRow> {
        if (entries.isEmpty()) return emptyList()
        val rows = ArrayList<StandingRow>(entries.size)
        entries.forEachIndexed { idx, entry ->
            val teamObj = entry["team"]?.asObjectOrNull() ?: return@forEachIndexed
            val tId = teamObj.stringOrNull("id").orEmpty()
            val tName = teamObj.stringOrNull("displayName") ?: teamObj.stringOrNull("name") ?: return@forEachIndexed
            val tShort = teamObj.stringOrNull("shortDisplayName")
                ?: teamObj.stringOrNull("abbreviation")
                ?: tName
            val tLogo = teamObj.stringOrNull("logo")
                ?: teamObj["logos"]?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
            val noteObj = entry["note"]?.asObjectOrNull()
            val noteColor = noteObj?.stringOrNull("color")
            val noteDesc = noteObj?.stringOrNull("description")

            val statMap = HashMap<String, String>()
            entry["stats"]?.asArrayOrNull()?.forEach { sEl ->
                val sObj = sEl.asObjectOrNull() ?: return@forEach
                val display = sObj.stringOrNull("displayValue")
                    ?: sObj.stringOrNull("value")?.removeSuffix(".0")
                    ?: return@forEach
                sObj.stringOrNull("name")?.lowercase(Locale.US)?.let { statMap[it] = display }
                sObj.stringOrNull("type")?.lowercase(Locale.US)?.let { statMap[it] = display }
                sObj.stringOrNull("abbreviation")?.lowercase(Locale.US)?.let { abbr ->
                    // Do not let short abbreviations overwrite full canonical stat names
                    statMap.putIfAbsent(abbr, display)
                }
            }

            val rank = statMap["rank"]?.toIntOrNull()
                ?: statMap["playoffseed"]?.toIntOrNull()
                ?: (idx + 1)

            val gp = statMap["gamesplayed"] ?: statMap["gp"] ?: statMap["p"] ?: "0"
            val wins = statMap["wins"] ?: statMap["w"] ?: "0"
            val draws = statMap["ties"] ?: statMap["draws"] ?: statMap["d"] ?: "0"
            val losses = statMap["losses"] ?: statMap["l"] ?: "0"
            val gf = statMap["pointsfor"] ?: statMap["goalsfor"] ?: statMap["pf"] ?: statMap["gf"]
            val ga = statMap["pointsagainst"] ?: statMap["goalsagainst"] ?: statMap["pa"] ?: statMap["ga"]
            val gd = statMap["pointdifferential"]
                ?: statMap["goaldifference"]
                ?: statMap["gd"]
                ?: statMap["diff"]
                ?: "0"
            val pts = statMap["points"] ?: statMap["pts"] ?: "0"
            val rawForm = entry.stringOrNull("form") ?: statMap["form"] ?: statMap["recentform"]
            val formLetters = rawForm
                ?.uppercase(Locale.US)
                ?.filter { it == 'W' || it == 'D' || it == 'L' || it == 'T' }
                ?.map { if (it == 'T') "D" else it.toString() }
                ?.takeLast(5)
                .orEmpty()
            rows.add(
                StandingRow(
                    rank = rank,
                    teamId = tId,
                    teamName = tName,
                    teamShortName = tShort,
                    teamLogoUrl = tLogo,
                    played = gp,
                    wins = wins,
                    draws = draws,
                    losses = losses,
                    goalDiff = gd,
                    points = pts,
                    noteColorHex = noteColor,
                    goalsFor = gf,
                    goalsAgainst = ga,
                    form = formLetters,
                    noteDescription = noteDesc
                )
            )
        }
        return rows.sortedBy { it.rank }
    }

    private fun parseRecentForm(
        root: JsonObject,
        event: SportEvent,
        resolvedHomeId: String?,
        resolvedAwayId: String?,
        homeFallbackLetters: List<String>,
        awayFallbackLetters: List<String>
    ): Pair<TeamFormSummary?, TeamFormSummary?> {
        val homeTeam = event.homeTeam
        val awayTeam = event.awayTeam
        val homeId = resolvedHomeId ?: homeTeam?.id
        val awayId = resolvedAwayId ?: awayTeam?.id

        // ESPN soccer uses `boxscore.form`, basketball uses `lastFiveGames`
        val formArray = root["boxscore"]?.asObjectOrNull()?.get("form")?.asArrayOrNull()
            ?: root["lastFiveGames"]?.asArrayOrNull()

        val parsedByTeamId = LinkedHashMap<String, TeamFormSummary>()
        formArray?.forEach { el ->
            val block = el.asObjectOrNull() ?: return@forEach
            val teamObj = block["team"]?.asObjectOrNull() ?: return@forEach
            val tId = teamObj.stringOrNull("id").orEmpty()
            val tName = teamObj.stringOrNull("shortDisplayName")
                ?: teamObj.stringOrNull("displayName")
                ?: return@forEach
            val tLogo = teamObj.stringOrNull("logo")
                ?: teamObj["logos"]?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")

            val eventsArr = block["events"]?.asArrayOrNull().orEmpty().mapNotNull { it.asObjectOrNull() }
            val datedMatches = eventsArr.mapIndexedNotNull { idx, evObj ->
                val oppObj = evObj["opponent"]?.asObjectOrNull()
                val oppName = oppObj?.stringOrNull("displayName")
                    ?: oppObj?.stringOrNull("shortDisplayName")
                    ?: oppObj?.stringOrNull("abbreviation")
                    ?: "Opponent"
                val oppShort = oppObj?.stringOrNull("shortDisplayName")
                    ?: oppObj?.stringOrNull("abbreviation")
                    ?: oppName
                val oppLogo = oppObj?.stringOrNull("logo")
                    ?: oppObj?.get("logos")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")

                val homeScore = evObj.stringOrNull("homeTeamScore")?.removeSuffix(".0")
                val awayScore = evObj.stringOrNull("awayTeamScore")?.removeSuffix(".0")
                val score = evObj.stringOrNull("score")
                    ?: if (homeScore != null && awayScore != null) "$homeScore - $awayScore" else "-"
                val atVs = evObj.stringOrNull("atVs")
                val evHomeTeamId = evObj.stringOrNull("homeTeamId")
                val isHome = when {
                    atVs != null -> !atVs.contains("@")
                    evHomeTeamId != null && tId.isNotBlank() -> evHomeTeamId == tId
                    else -> true
                }

                val rawResult = evObj.stringOrNull("gameResult")?.uppercase(Locale.US)
                val result = when {
                    rawResult != null && rawResult.startsWith("W") -> "W"
                    rawResult != null && (rawResult.startsWith("D") || rawResult.startsWith("T")) -> "D"
                    rawResult != null && rawResult.startsWith("L") -> "L"
                    homeScore != null && awayScore != null -> {
                        val hInt = homeScore.toIntOrNull()
                        val aInt = awayScore.toIntOrNull()
                        if (hInt != null && aInt != null) {
                            val selfPts = if (isHome) hInt else aInt
                            val oppPts = if (isHome) aInt else hInt
                            when {
                                selfPts > oppPts -> "W"
                                selfPts < oppPts -> "L"
                                else -> "D"
                            }
                        } else return@mapIndexedNotNull null
                    }
                    else -> return@mapIndexedNotNull null
                }

                val rawCompName = evObj.stringOrNull("leagueName")
                    ?: evObj.stringOrNull("leagueAbbreviation")
                    ?: evObj.stringOrNull("league")
                val compName = rawCompName?.let { normalizeLeagueDisplayName(it, evObj.stringOrNull("leagueSlug")) }
                val gameDateRaw = evObj.stringOrNull("gameDate")
                val parsedInstant = parseIsoInstant(gameDateRaw)
                val dateLabel = parsedInstant?.let { FORM_DATE_FORMATTER.format(it.atZone(ZoneOffset.UTC)) }

                Triple(
                    parsedInstant?.epochSecond ?: (Long.MIN_VALUE + idx),
                    idx,
                    RecentFormMatch(
                        result = result,
                        opponentName = oppName,
                        opponentShortName = oppShort,
                        opponentLogoUrl = oppLogo,
                        score = score,
                        competitionName = compName,
                        dateLabel = dateLabel,
                        isHome = isHome
                    )
                )
            }

            // Sort newest-first when timestamps exist, otherwise keep provider order
            val hasDates = datedMatches.any { it.first > 0L }
            val matches = if (hasDates) {
                datedMatches.sortedByDescending { it.first }.take(5).map { it.third }
            } else {
                datedMatches.take(5).map { it.third }
            }

            if (tId.isNotBlank()) {
                parsedByTeamId[tId] = TeamFormSummary(
                    teamId = tId,
                    teamName = tName,
                    teamLogoUrl = tLogo,
                    recentMatches = matches,
                    fallbackFormLetters = if (tId == homeId) homeFallbackLetters else awayFallbackLetters
                )
            }
        }

        val homeForm = homeId?.let { parsedByTeamId[it] } ?: homeTeam?.let {
            TeamFormSummary(
                teamId = it.id,
                teamName = it.shortName.ifBlank { it.name },
                teamLogoUrl = it.logoUrl,
                recentMatches = emptyList(),
                fallbackFormLetters = homeFallbackLetters
            )
        }
        val awayForm = awayId?.let { parsedByTeamId[it] } ?: awayTeam?.let {
            TeamFormSummary(
                teamId = it.id,
                teamName = it.shortName.ifBlank { it.name },
                teamLogoUrl = it.logoUrl,
                recentMatches = emptyList(),
                fallbackFormLetters = awayFallbackLetters
            )
        }
        return homeForm to awayForm
    }

    private fun parseHeadToHead(
        root: JsonObject,
        event: SportEvent,
        resolvedHomeId: String?,
        resolvedAwayId: String?,
        homeHeader: JsonObject? = null,
        awayHeader: JsonObject? = null
    ): List<HeadToHeadMatch> {
        val h2hArray = root["headToHeadGames"]?.asArrayOrNull()
            ?: root["boxscore"]?.asObjectOrNull()?.get("headToHeadGames")?.asArrayOrNull()
            ?: return emptyList()
        if (h2hArray.isEmpty()) return emptyList()

        fun teamInfoFromHeader(headerObj: JsonObject?, fallback: TeamInfo?, fallbackId: String?): TeamInfo? {
            val tObj = headerObj?.get("team")?.asObjectOrNull()
            val id = tObj?.stringOrNull("id")
                ?: headerObj?.stringOrNull("id")
                ?: fallbackId
                ?: fallback?.id
                ?: ""
            val name = tObj?.stringOrNull("displayName")
                ?: tObj?.stringOrNull("name")
                ?: fallback?.name
                ?: return fallback
            val shortName = tObj?.stringOrNull("shortDisplayName")
                ?: tObj?.stringOrNull("abbreviation")
                ?: fallback?.shortName
                ?: name
            val logo = tObj?.stringOrNull("logo")
                ?: tObj?.get("logos")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
                ?: fallback?.logoUrl
            return TeamInfo(
                id = id,
                name = name,
                shortName = shortName,
                logoUrl = logo
            )
        }

        val matchHomeTeam = teamInfoFromHeader(homeHeader, event.homeTeam, resolvedHomeId)
        val matchAwayTeam = teamInfoFromHeader(awayHeader, event.awayTeam, resolvedAwayId)

        val knownTeams = HashMap<String, TeamInfo>()
        matchHomeTeam?.let { t ->
            if (t.id.isNotBlank()) knownTeams[t.id] = t
            if (!resolvedHomeId.isNullOrBlank()) knownTeams[resolvedHomeId] = t
            event.homeTeam?.id?.takeIf { it.isNotBlank() }?.let { knownTeams[it] = t }
        }
        matchAwayTeam?.let { t ->
            if (t.id.isNotBlank()) knownTeams[t.id] = t
            if (!resolvedAwayId.isNullOrBlank()) knownTeams[resolvedAwayId] = t
            event.awayTeam?.id?.takeIf { it.isNotBlank() }?.let { knownTeams[it] = t }
        }

        fun extractTwoScores(evObj: JsonObject): Pair<String, String>? {
            var h = evObj.stringOrNull("homeTeamScore")?.removeSuffix(".0")?.trim()
                ?: evObj.stringOrNull("homeScore")?.removeSuffix(".0")?.trim()
            var a = evObj.stringOrNull("awayTeamScore")?.removeSuffix(".0")?.trim()
                ?: evObj.stringOrNull("awayScore")?.removeSuffix(".0")?.trim()
            if (h.isNullOrBlank() || a.isNullOrBlank()) {
                val rawScore = evObj.stringOrNull("score")?.trim()
                if (!rawScore.isNullOrBlank()) {
                    val m = SCORE_PAIR_REGEX.find(rawScore)
                    if (m != null) {
                        h = m.groupValues[1]
                        a = m.groupValues[2]
                    }
                }
            }
            val hValid = h?.takeIf { it.toIntOrNull() != null }
            val aValid = a?.takeIf { it.toIntOrNull() != null }
            return if (hValid != null && aValid != null) hValid to aValid else null
        }

        fun otherMatchTeamFor(teamId: String, teamName: String): TeamInfo? {
            if (teamId.isNotBlank()) {
                if (teamId == resolvedHomeId || teamId == matchHomeTeam?.id) return matchAwayTeam
                if (teamId == resolvedAwayId || teamId == matchAwayTeam?.id) return matchHomeTeam
            }
            val lower = teamName.lowercase(Locale.US)
            val homeLower = matchHomeTeam?.name?.lowercase(Locale.US).orEmpty()
            val awayLower = matchAwayTeam?.name?.lowercase(Locale.US).orEmpty()
            return when {
                homeLower.isNotBlank() && (lower == homeLower || lower.contains(homeLower) || homeLower.contains(lower)) -> matchAwayTeam
                awayLower.isNotBlank() && (lower == awayLower || lower.contains(awayLower) || awayLower.contains(lower)) -> matchHomeTeam
                else -> null
            }
        }

        val now = Instant.now()
        val deduped = LinkedHashMap<String, Pair<Long, HeadToHeadMatch>>()

        fun addMatchIfNew(
            evId: String?,
            parsedInstant: Instant?,
            fallbackOrder: Long,
            histHomeId: String,
            histHomeName: String,
            histHomeShort: String,
            histHomeLogo: String?,
            histAwayId: String,
            histAwayName: String,
            histAwayShort: String,
            histAwayLogo: String?,
            homeScore: String,
            awayScore: String,
            compName: String?
        ) {
            val dateLabel = parsedInstant?.let {
                H2H_DATE_FORMATTER.format(it.atZone(ZoneOffset.UTC))
            }
            val dedupKey = evId?.takeIf { it.isNotBlank() }
                ?: "${dateLabel.orEmpty()}_${histHomeId}_${histAwayId}_${homeScore}_${awayScore}"
            if (dedupKey in deduped) return

            deduped[dedupKey] = (parsedInstant?.epochSecond ?: fallbackOrder) to HeadToHeadMatch(
                id = dedupKey,
                homeTeamId = histHomeId.takeIf { it.isNotBlank() },
                homeTeamName = histHomeName,
                homeTeamShortName = histHomeShort,
                homeTeamLogoUrl = histHomeLogo,
                awayTeamId = histAwayId.takeIf { it.isNotBlank() },
                awayTeamName = histAwayName,
                awayTeamShortName = histAwayShort,
                awayTeamLogoUrl = histAwayLogo,
                homeScore = homeScore,
                awayScore = awayScore,
                competitionName = compName,
                dateLabel = dateLabel
            )
        }

        h2hArray.forEachIndexed { blockIdx, el ->
            val block = el.asObjectOrNull() ?: return@forEachIndexed
            val teamObj = block["team"]?.asObjectOrNull()
            val eventsArr = block["events"]?.asArrayOrNull()?.mapNotNull { it.asObjectOrNull() }

            if (teamObj != null && !eventsArr.isNullOrEmpty()) {
                // Shape 1: { "team": {...}, "events": [...] } — with or without nested "opponent"
                val blockTeamId = teamObj.stringOrNull("id").orEmpty()
                val knownBlock = knownTeams[blockTeamId]
                val blockTeamName = teamObj.stringOrNull("displayName")
                    ?: teamObj.stringOrNull("shortDisplayName")
                    ?: knownBlock?.name
                    ?: return@forEachIndexed
                val blockTeamShort = teamObj.stringOrNull("shortDisplayName")
                    ?: teamObj.stringOrNull("abbreviation")
                    ?: knownBlock?.shortName
                    ?: blockTeamName
                val blockTeamLogo = teamObj.stringOrNull("logo")
                    ?: teamObj["logos"]?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
                    ?: knownBlock?.logoUrl

                eventsArr.forEachIndexed { evIdx, evObj ->
                    val evId = evObj.stringOrNull("id")
                    if (!evId.isNullOrBlank() && evId == event.providerEventId) return@forEachIndexed

                    val gameDateRaw = evObj.stringOrNull("gameDate") ?: evObj.stringOrNull("date")
                    val parsedInstant = parseIsoInstant(gameDateRaw)
                    if (parsedInstant != null && parsedInstant.isAfter(now)) return@forEachIndexed

                    val (homeScore, awayScore) = extractTwoScores(evObj) ?: return@forEachIndexed

                    val evHomeId = evObj.stringOrNull("homeTeamId")
                    val evAwayId = evObj.stringOrNull("awayTeamId")
                    val atVs = evObj.stringOrNull("atVs")

                    val oppObj = evObj["opponent"]?.asObjectOrNull()
                    val inferredOppId = when {
                        !oppObj?.stringOrNull("id").isNullOrBlank() -> oppObj?.stringOrNull("id").orEmpty()
                        !evHomeId.isNullOrBlank() && evHomeId != blockTeamId -> evHomeId
                        !evAwayId.isNullOrBlank() && evAwayId != blockTeamId -> evAwayId
                        else -> otherMatchTeamFor(blockTeamId, blockTeamName)?.id.orEmpty()
                    }
                    val knownOpp = knownTeams[inferredOppId] ?: otherMatchTeamFor(blockTeamId, blockTeamName)
                    val oppId = inferredOppId.ifBlank { knownOpp?.id.orEmpty() }
                    val oppName = oppObj?.stringOrNull("displayName")
                        ?: oppObj?.stringOrNull("shortDisplayName")
                        ?: knownOpp?.name
                        ?: return@forEachIndexed
                    val oppShort = oppObj?.stringOrNull("shortDisplayName")
                        ?: oppObj?.stringOrNull("abbreviation")
                        ?: knownOpp?.shortName
                        ?: oppName
                    val oppLogo = oppObj?.stringOrNull("logo")
                        ?: oppObj?.get("logos")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
                        ?: knownOpp?.logoUrl

                    val blockWasHome = when {
                        !evHomeId.isNullOrBlank() && blockTeamId.isNotBlank() -> evHomeId == blockTeamId
                        !evAwayId.isNullOrBlank() && blockTeamId.isNotBlank() -> evAwayId != blockTeamId
                        atVs != null -> !atVs.contains("@")
                        else -> true
                    }

                    val histHomeId = if (blockWasHome) blockTeamId else oppId
                    val histHomeName = if (blockWasHome) blockTeamName else oppName
                    val histHomeShort = if (blockWasHome) blockTeamShort else oppShort
                    val histHomeLogo = if (blockWasHome) blockTeamLogo else oppLogo

                    val histAwayId = if (blockWasHome) oppId else blockTeamId
                    val histAwayName = if (blockWasHome) oppName else blockTeamName
                    val histAwayShort = if (blockWasHome) oppShort else blockTeamShort
                    val histAwayLogo = if (blockWasHome) oppLogo else blockTeamLogo

                    val rawCompName = evObj.stringOrNull("leagueName")
                        ?: evObj.stringOrNull("leagueAbbreviation")
                        ?: evObj.stringOrNull("league")
                    val compName = rawCompName?.let {
                        normalizeLeagueDisplayName(it, evObj.stringOrNull("leagueSlug"))
                    }

                    addMatchIfNew(
                        evId = evId,
                        parsedInstant = parsedInstant,
                        fallbackOrder = Long.MIN_VALUE + blockIdx * 100L + evIdx,
                        histHomeId = histHomeId,
                        histHomeName = histHomeName,
                        histHomeShort = histHomeShort,
                        histHomeLogo = histHomeLogo,
                        histAwayId = histAwayId,
                        histAwayName = histAwayName,
                        histAwayShort = histAwayShort,
                        histAwayLogo = histAwayLogo,
                        homeScore = homeScore,
                        awayScore = awayScore,
                        compName = compName
                    )
                }
            } else {
                // Shape 2: Direct event object with `competitions[0].competitors` (or top-level `competitors`)
                val comp = block["competitions"]?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull() ?: block
                val competitors = comp["competitors"]?.asArrayOrNull().orEmpty().mapNotNull { it.asObjectOrNull() }
                val evId = block.stringOrNull("id") ?: comp.stringOrNull("id")
                if (!evId.isNullOrBlank() && evId == event.providerEventId) return@forEachIndexed

                val gameDateRaw = block.stringOrNull("date")
                    ?: block.stringOrNull("gameDate")
                    ?: comp.stringOrNull("date")
                val parsedInstant = parseIsoInstant(gameDateRaw)
                if (parsedInstant != null && parsedInstant.isAfter(now)) return@forEachIndexed

                if (competitors.size >= 2) {
                    val homeComp = competitors.firstOrNull {
                        it.stringOrNull("homeAway").equals("home", ignoreCase = true) ||
                            it.stringOrNull("type").equals("home", ignoreCase = true)
                    } ?: competitors[0]
                    val awayComp = competitors.firstOrNull { it != homeComp } ?: competitors[1]

                    val hScore = extractScoreString(homeComp)?.takeIf { it.toIntOrNull() != null } ?: return@forEachIndexed
                    val aScore = extractScoreString(awayComp)?.takeIf { it.toIntOrNull() != null } ?: return@forEachIndexed

                    val hTeamObj = homeComp["team"]?.asObjectOrNull()
                    val aTeamObj = awayComp["team"]?.asObjectOrNull()
                    val hId = hTeamObj?.stringOrNull("id") ?: homeComp.stringOrNull("id").orEmpty()
                    val aId = aTeamObj?.stringOrNull("id") ?: awayComp.stringOrNull("id").orEmpty()
                    val hKnown = knownTeams[hId]
                    val aKnown = knownTeams[aId]

                    val hName = hTeamObj?.stringOrNull("displayName")
                        ?: hTeamObj?.stringOrNull("name")
                        ?: hKnown?.name
                        ?: return@forEachIndexed
                    val hShort = hTeamObj?.stringOrNull("shortDisplayName")
                        ?: hTeamObj?.stringOrNull("abbreviation")
                        ?: hKnown?.shortName
                        ?: hName
                    val hLogo = hTeamObj?.stringOrNull("logo")
                        ?: hTeamObj?.get("logos")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
                        ?: hKnown?.logoUrl

                    val aName = aTeamObj?.stringOrNull("displayName")
                        ?: aTeamObj?.stringOrNull("name")
                        ?: aKnown?.name
                        ?: return@forEachIndexed
                    val aShort = aTeamObj?.stringOrNull("shortDisplayName")
                        ?: aTeamObj?.stringOrNull("abbreviation")
                        ?: aKnown?.shortName
                        ?: aName
                    val aLogo = aTeamObj?.stringOrNull("logo")
                        ?: aTeamObj?.get("logos")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
                        ?: aKnown?.logoUrl

                    val rawCompName = block["league"]?.asObjectOrNull()?.stringOrNull("name")
                        ?: block.stringOrNull("leagueName")
                        ?: block.stringOrNull("leagueAbbreviation")
                    val compName = rawCompName?.let {
                        normalizeLeagueDisplayName(it, block["league"]?.asObjectOrNull()?.stringOrNull("slug"))
                    }

                    addMatchIfNew(
                        evId = evId,
                        parsedInstant = parsedInstant,
                        fallbackOrder = Long.MIN_VALUE + blockIdx * 100L,
                        histHomeId = hId,
                        histHomeName = hName,
                        histHomeShort = hShort,
                        histHomeLogo = hLogo,
                        histAwayId = aId,
                        histAwayName = aName,
                        histAwayShort = aShort,
                        histAwayLogo = aLogo,
                        homeScore = hScore,
                        awayScore = aScore,
                        compName = compName
                    )
                } else {
                    // Shape 3: Flat event object with homeTeamId / awayTeamId + scores
                    val evHomeId = block.stringOrNull("homeTeamId").orEmpty()
                    val evAwayId = block.stringOrNull("awayTeamId").orEmpty()
                    if (evHomeId.isBlank() && evAwayId.isBlank()) return@forEachIndexed
                    val (hScore, aScore) = extractTwoScores(block) ?: return@forEachIndexed
                    val hKnown = knownTeams[evHomeId]
                    val aKnown = knownTeams[evAwayId]
                    val hName = hKnown?.name ?: return@forEachIndexed
                    val aName = aKnown?.name ?: return@forEachIndexed

                    val rawCompName = block.stringOrNull("leagueName")
                        ?: block.stringOrNull("leagueAbbreviation")
                        ?: block.stringOrNull("league")
                    val compName = rawCompName?.let {
                        normalizeLeagueDisplayName(it, block.stringOrNull("leagueSlug"))
                    }

                    addMatchIfNew(
                        evId = evId,
                        parsedInstant = parsedInstant,
                        fallbackOrder = Long.MIN_VALUE + blockIdx * 100L,
                        histHomeId = evHomeId,
                        histHomeName = hName,
                        histHomeShort = hKnown.shortName.ifBlank { hName },
                        histHomeLogo = hKnown.logoUrl,
                        histAwayId = evAwayId,
                        histAwayName = aName,
                        histAwayShort = aKnown.shortName.ifBlank { aName },
                        histAwayLogo = aKnown.logoUrl,
                        homeScore = hScore,
                        awayScore = aScore,
                        compName = compName
                    )
                }
            }
        }

        if (deduped.isEmpty()) return emptyList()
        val hasDates = deduped.values.any { it.first > 0L }
        val sorted = if (hasDates) {
            deduped.values.sortedByDescending { it.first }
        } else {
            deduped.values.toList()
        }
        return sorted.take(5).map { it.second }
    }

    private suspend fun fetchHeadToHeadFallback(
        sportPath: String,
        leagueSlug: String?,
        homeTeamId: String,
        awayTeamId: String,
        currentEventProviderId: String?
    ): List<HeadToHeadMatch> = coroutineScope {
        val currentYear = LocalDate.now(ZoneOffset.UTC).year
        val basePath = if (sportPath == "soccer") {
            "$BASE_URL/soccer/all/teams/$homeTeamId/schedule"
        } else if (!leagueSlug.isNullOrBlank()) {
            "$BASE_URL/$sportPath/$leagueSlug/teams/$homeTeamId/schedule"
        } else {
            return@coroutineScope emptyList()
        }

        val candidateUrls = buildList {
            add(basePath)
            add("$basePath?season=$currentYear")
            add("$basePath?season=${currentYear - 1}")
            add("$basePath?season=${currentYear - 2}")
            add("$basePath?season=${currentYear - 3}")
            if (sportPath == "soccer" && !leagueSlug.isNullOrBlank() && leagueSlug != "all") {
                add("$BASE_URL/soccer/$leagueSlug/teams/$homeTeamId/schedule?season=${currentYear - 1}")
                add("$BASE_URL/soccer/$leagueSlug/teams/$homeTeamId/schedule?season=${currentYear - 2}")
            }
        }.distinct()

        val roots = candidateUrls.map { url ->
            async(Dispatchers.IO) {
                requestSemaphore.withPermit { executeJsonRequest(url) }.getOrNull()
            }
        }.awaitAll().filterNotNull()

        val now = Instant.now()
        val byEventId = LinkedHashMap<String, Pair<Long, HeadToHeadMatch>>()

        for (root in roots) {
            val eventsArr = root["events"]?.asArrayOrNull().orEmpty().mapNotNull { it.asObjectOrNull() }
            for (evObj in eventsArr) {
                val evId = evObj.stringOrNull("id") ?: continue
                if (evId == currentEventProviderId || evId in byEventId) continue

                val comp = evObj["competitions"]?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull() ?: continue
                val statusType = comp["status"]?.asObjectOrNull()?.get("type")?.asObjectOrNull()
                val isCompleted = statusType?.get("completed")?.jsonPrimitive?.booleanOrNull == true ||
                    statusType?.stringOrNull("state").equals("post", ignoreCase = true)
                if (!isCompleted) continue

                val competitors = comp["competitors"]?.asArrayOrNull().orEmpty().mapNotNull { it.asObjectOrNull() }
                if (competitors.size < 2) continue

                val compIds = competitors.mapNotNull {
                    it["team"]?.asObjectOrNull()?.stringOrNull("id") ?: it.stringOrNull("id")
                }.toSet()
                if (homeTeamId !in compIds || awayTeamId !in compIds) continue

                val instant = parseIsoInstant(evObj.stringOrNull("date") ?: comp.stringOrNull("date"))
                if (instant != null && instant.isAfter(now)) continue

                val homeComp = competitors.firstOrNull {
                    it.stringOrNull("homeAway").equals("home", ignoreCase = true)
                } ?: competitors[0]
                val awayComp = competitors.firstOrNull { it != homeComp } ?: competitors[1]

                val homeScore = extractScoreString(homeComp)?.takeIf { it.toIntOrNull() != null } ?: continue
                val awayScore = extractScoreString(awayComp)?.takeIf { it.toIntOrNull() != null } ?: continue

                val hTeamObj = homeComp["team"]?.asObjectOrNull()
                val aTeamObj = awayComp["team"]?.asObjectOrNull()
                val hId = hTeamObj?.stringOrNull("id") ?: homeComp.stringOrNull("id")
                val aId = aTeamObj?.stringOrNull("id") ?: awayComp.stringOrNull("id")
                val hName = hTeamObj?.stringOrNull("displayName") ?: hTeamObj?.stringOrNull("shortDisplayName") ?: continue
                val hShort = hTeamObj?.stringOrNull("shortDisplayName") ?: hTeamObj?.stringOrNull("abbreviation") ?: hName
                val hLogo = hTeamObj?.stringOrNull("logo")
                    ?: hTeamObj?.get("logos")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
                val aName = aTeamObj?.stringOrNull("displayName") ?: aTeamObj?.stringOrNull("shortDisplayName") ?: continue
                val aShort = aTeamObj?.stringOrNull("shortDisplayName") ?: aTeamObj?.stringOrNull("abbreviation") ?: aName
                val aLogo = aTeamObj?.stringOrNull("logo")
                    ?: aTeamObj?.get("logos")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")

                val rawCompName = evObj["league"]?.asObjectOrNull()?.stringOrNull("name")
                    ?: evObj["seasonType"]?.asObjectOrNull()?.stringOrNull("name")
                val compName = rawCompName?.let {
                    normalizeLeagueDisplayName(it, evObj["league"]?.asObjectOrNull()?.stringOrNull("slug"))
                }

                byEventId[evId] = (instant?.epochSecond ?: Long.MIN_VALUE) to HeadToHeadMatch(
                    id = evId,
                    homeTeamId = hId,
                    homeTeamName = hName,
                    homeTeamShortName = hShort,
                    homeTeamLogoUrl = hLogo,
                    awayTeamId = aId,
                    awayTeamName = aName,
                    awayTeamShortName = aShort,
                    awayTeamLogoUrl = aLogo,
                    homeScore = homeScore,
                    awayScore = awayScore,
                    competitionName = compName,
                    dateLabel = instant?.let { H2H_DATE_FORMATTER.format(it.atZone(ZoneOffset.UTC)) }
                )
            }
        }

        byEventId.values
            .sortedByDescending { it.first }
            .take(5)
            .map { it.second }
    }

    private suspend fun fetchTeamRecentFiveFallback(
        sportPath: String,
        leagueSlug: String?,
        team: TeamInfo,
        fallbackLetters: List<String>
    ): TeamFormSummary? {
        val candidateUrls = buildList {
            if (sportPath == "soccer") {
                add("$BASE_URL/soccer/all/teams/${team.id}/schedule")
                if (!leagueSlug.isNullOrBlank() && leagueSlug != "all") {
                    add("$BASE_URL/soccer/$leagueSlug/teams/${team.id}/schedule")
                }
            } else if (!leagueSlug.isNullOrBlank()) {
                add("$BASE_URL/$sportPath/$leagueSlug/teams/${team.id}/schedule")
            }
        }
        if (candidateUrls.isEmpty()) return null

        val completedById = LinkedHashMap<String, Pair<Instant, RecentFormMatch>>()
        for (url in candidateUrls) {
            val root = requestSemaphore.withPermit { executeJsonRequest(url) }.getOrNull() ?: continue
            val eventsArr = root["events"]?.asArrayOrNull().orEmpty().mapNotNull { it.asObjectOrNull() }
            for (evObj in eventsArr) {
                val evId = evObj.stringOrNull("id") ?: continue
                if (evId in completedById) continue
                val comp = evObj["competitions"]?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull() ?: continue
                val statusType = comp["status"]?.asObjectOrNull()?.get("type")?.asObjectOrNull()
                val isCompleted = statusType?.get("completed")?.jsonPrimitive?.booleanOrNull == true ||
                    statusType?.stringOrNull("state").equals("post", ignoreCase = true)
                if (!isCompleted) continue

                val instant = parseIsoInstant(evObj.stringOrNull("date")) ?: continue
                val competitors = comp["competitors"]?.asArrayOrNull().orEmpty().mapNotNull { it.asObjectOrNull() }
                if (competitors.size < 2) continue

                val selfObj = competitors.firstOrNull {
                    it["team"]?.asObjectOrNull()?.stringOrNull("id") == team.id || it.stringOrNull("id") == team.id
                } ?: continue
                val oppComp = competitors.firstOrNull { it != selfObj } ?: continue
                val oppTeam = oppComp["team"]?.asObjectOrNull()

                val selfScoreStr = extractScoreString(selfObj)
                val oppScoreStr = extractScoreString(oppComp)
                val selfScoreInt = selfScoreStr?.toIntOrNull()
                val oppScoreInt = oppScoreStr?.toIntOrNull()

                val winnerFlag = selfObj["winner"]?.jsonPrimitive?.booleanOrNull
                val result = when {
                    winnerFlag == true -> "W"
                    selfScoreInt != null && oppScoreInt != null -> when {
                        selfScoreInt > oppScoreInt -> "W"
                        selfScoreInt < oppScoreInt -> "L"
                        else -> "D"
                    }
                    winnerFlag == false -> "L"
                    else -> continue
                }

                val isHome = selfObj.stringOrNull("homeAway").equals("home", ignoreCase = true)
                val scoreText = if (isHome) {
                    "${selfScoreStr ?: "-"} - ${oppScoreStr ?: "-"}"
                } else {
                    "${oppScoreStr ?: "-"} - ${selfScoreStr ?: "-"}"
                }
                val oppName = oppTeam?.stringOrNull("displayName") ?: oppTeam?.stringOrNull("shortDisplayName") ?: "Opponent"
                val oppShort = oppTeam?.stringOrNull("shortDisplayName") ?: oppTeam?.stringOrNull("abbreviation") ?: oppName
                val oppLogo = oppTeam?.stringOrNull("logo")
                    ?: oppTeam?.get("logos")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
                val rawCompName = evObj["league"]?.asObjectOrNull()?.stringOrNull("name")
                    ?: evObj["seasonType"]?.asObjectOrNull()?.stringOrNull("name")
                    ?: root["team"]?.asObjectOrNull()?.stringOrNull("standingSummary")
                val compName = rawCompName?.let {
                    normalizeLeagueDisplayName(it, evObj["league"]?.asObjectOrNull()?.stringOrNull("slug"))
                }

                completedById[evId] = instant to RecentFormMatch(
                    result = result,
                    opponentName = oppName,
                    opponentShortName = oppShort,
                    opponentLogoUrl = oppLogo,
                    score = scoreText,
                    competitionName = compName,
                    dateLabel = FORM_DATE_FORMATTER.format(instant.atZone(ZoneOffset.UTC)),
                    isHome = isHome
                )
            }
            if (completedById.size >= 5) break
        }

        val lastFive = completedById.values.sortedByDescending { it.first }.take(5).map { it.second }
        if (lastFive.isEmpty()) return null
        return TeamFormSummary(
            teamId = team.id,
            teamName = team.shortName.ifBlank { team.name },
            teamLogoUrl = team.logoUrl,
            recentMatches = lastFive,
            fallbackFormLetters = fallbackLetters
        )
    }

    private fun parseFormLetters(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.uppercase(Locale.US)
            .filter { it == 'W' || it == 'D' || it == 'L' || it == 'T' }
            .map { if (it == 'T') "D" else it.toString() }
            .takeLast(5)
    }

    private fun extractStatMap(teamBox: JsonObject): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        teamBox["statistics"]?.asArrayOrNull()?.forEach { el ->
            val stat = el.asObjectOrNull() ?: return@forEach
            val name = stat.stringOrNull("name")?.lowercase(Locale.US)
            val label = stat.stringOrNull("label")?.lowercase(Locale.US)
            val abbr = stat.stringOrNull("abbreviation")?.lowercase(Locale.US)
            val display = stat.stringOrNull("displayValue")
                ?: stat.stringOrNull("value")?.removeSuffix(".0")
                ?: return@forEach
            if (!name.isNullOrBlank()) map[name] = display
            if (!label.isNullOrBlank()) map.putIfAbsent(label, display)
            if (!abbr.isNullOrBlank()) map.putIfAbsent(abbr, display)
        }
        return map
    }

    private fun buildStatComparisons(
        homeMap: Map<String, String>,
        awayMap: Map<String, String>,
        homeBox: JsonObject? = null,
        awayBox: JsonObject? = null
    ): List<MatchStatItem> {
        if (homeMap.isEmpty() && awayMap.isEmpty()) return emptyList()

        val spec: List<Pair<String, List<String>>> = listOf(
            "Possession" to listOf("possessionpct", "possession", "possession %"),
            "Expected Goals (xG)" to listOf("expectedgoals", "xg"),
            "Total Shots" to listOf("totalshots", "shots", "shotssummary"),
            "Shots on Target" to listOf("shotsontarget", "ontarget", "shotsongoal", "on goal", "shots on target"),
            "Shots off Target" to listOf("shotsofftarget", "offtarget", "shots off target"),
            "Blocked Shots" to listOf("blockedshots", "blocked shots"),
            "Corners" to listOf("woncorners", "corners", "cornerkicks", "corner kicks"),
            "Pass Accuracy %" to listOf("passpct", "passaccuracy", "accuratepasses%"),
            "Accurate Passes" to listOf("accuratepasses", "completedpasses"),
            "Total Passes" to listOf("totalpasses", "passes"),
            "Saves" to listOf("saves", "goalkeepersaves"),
            "Tackles" to listOf("effectivetackles", "totaltackles", "tackles"),
            "Interceptions" to listOf("interceptions"),
            "Clearances" to listOf("effectiveclearance", "clearances"),
            "Fouls" to listOf("foulscommitted", "fouls"),
            "Offsides" to listOf("offsides"),
            "Yellow Cards" to listOf("yellowcards", "yellow cards"),
            "Red Cards" to listOf("redcards", "red cards")
        )

        val items = ArrayList<MatchStatItem>(spec.size)
        for ((displayLabel, keys) in spec) {
            val hVal = keys.firstNotNullOfOrNull { homeMap[it] }
            val aVal = keys.firstNotNullOfOrNull { awayMap[it] }
            if (hVal == null && aVal == null) continue
            val isPct = displayLabel == "Possession" || displayLabel.endsWith("%")
            val hStr = if (isPct && hVal != null && !hVal.endsWith("%")) "$hVal%" else (hVal ?: "0")
            val aStr = if (isPct && aVal != null && !aVal.endsWith("%")) "$aVal%" else (aVal ?: "0")
            val hNum = parseNumericStat(hVal)
            val aNum = parseNumericStat(aVal)
            val total = hNum + aNum
            val frac = if (total > 0f) (hNum / total).coerceIn(0.05f, 0.95f) else 0.5f
            items.add(
                MatchStatItem(
                    label = displayLabel,
                    homeValue = hStr,
                    awayValue = aStr,
                    homeFraction = frac
                )
            )
        }

        // Fallback: if ESPN used unmapped stat names, surface up to 10 raw paired stats directly
        if (items.isEmpty() && homeBox != null) {
            val rawHomeStats = homeBox["statistics"]?.asArrayOrNull().orEmpty().mapNotNull { it.asObjectOrNull() }
            for (stat in rawHomeStats.take(10)) {
                val key = stat.stringOrNull("name")?.lowercase(Locale.US) ?: continue
                val label = stat.stringOrNull("label") ?: stat.stringOrNull("abbreviation") ?: continue
                val hStr = stat.stringOrNull("displayValue") ?: stat.stringOrNull("value")?.removeSuffix(".0") ?: continue
                val aStr = awayMap[key] ?: awayMap[label.lowercase(Locale.US)] ?: "0"
                val hNum = parseNumericStat(hStr)
                val aNum = parseNumericStat(aStr)
                val total = hNum + aNum
                val frac = if (total > 0f) (hNum / total).coerceIn(0.05f, 0.95f) else 0.5f
                items.add(MatchStatItem(label = label, homeValue = hStr, awayValue = aStr, homeFraction = frac))
            }
        }

        return items
    }

    private fun parseNumericStat(raw: String?): Float {
        if (raw.isNullOrBlank()) return 0f
        val cleaned = raw.replace("%", "").trim()
        return cleaned.toFloatOrNull()
            ?: cleaned.substringBefore("-").substringBefore("/").trim().toFloatOrNull()
            ?: 0f
    }

    private fun parseSummaryKeyEvents(root: JsonObject, homeTeamId: String?): List<MatchHighlightEvent> {
        val keyEvents = root["keyEvents"]?.asArrayOrNull().orEmpty()
        if (keyEvents.isEmpty()) return emptyList()

        val result = ArrayList<MatchHighlightEvent>()
        for (el in keyEvents) {
            val ev = el.asObjectOrNull() ?: continue
            val typeObj = ev["type"]?.asObjectOrNull()
            val typeText = (typeObj?.stringOrNull("text") ?: typeObj?.stringOrNull("type") ?: "").lowercase(Locale.US)
            val scoringPlay = ev["scoringPlay"]?.jsonPrimitive?.booleanOrNull == true
            val isRed = ev["redCard"]?.jsonPrimitive?.booleanOrNull == true ||
                typeText.contains("red card") ||
                typeText.contains("second yellow")
            val isYellow = ev["yellowCard"]?.jsonPrimitive?.booleanOrNull == true ||
                typeText.contains("yellow card")
            val isPenalty = ev["penaltyKick"]?.jsonPrimitive?.booleanOrNull == true ||
                typeText.contains("penalty")
            val isOwnGoal = ev["ownGoal"]?.jsonPrimitive?.booleanOrNull == true ||
                typeText.contains("own goal")
            val isSubstitution = ev["substitution"]?.jsonPrimitive?.booleanOrNull == true ||
                typeText.contains("substitution") ||
                typeText == "sub"
            val isNonScoringGoalPhrase = typeText.contains("goal kick") ||
                typeText.contains("missed") ||
                typeText.contains("saved") ||
                typeText.contains("disallowed") ||
                typeText.contains("no goal") ||
                typeText.contains("offside") ||
                typeText.contains("attempt")
            val isConfirmedGoal = scoringPlay ||
                (!isNonScoringGoalPhrase && (typeText == "goal" || typeText.startsWith("goal -") || typeText.contains("penalty - scored")))

            val eventType = when {
                isOwnGoal && (scoringPlay || !isNonScoringGoalPhrase) -> MatchEventType.OWN_GOAL
                isConfirmedGoal && isPenalty -> MatchEventType.PENALTY
                isConfirmedGoal -> MatchEventType.GOAL
                isRed -> MatchEventType.RED_CARD
                isYellow -> MatchEventType.YELLOW_CARD
                isSubstitution -> MatchEventType.SUBSTITUTION
                else -> continue
            }

            val clockObj = ev["clock"]?.asObjectOrNull()
            val minute = clockObj?.stringOrNull("displayValue")
                ?.takeIf { it.isNotBlank() }
                ?: clockObj?.stringOrNull("value")?.substringBefore(".")?.takeIf { it.isNotBlank() }?.let { "${it}'" }
                ?: continue
            val teamId = ev["team"]?.asObjectOrNull()?.stringOrNull("id")
            val isHome = homeTeamId != null && teamId == homeTeamId

            val participantsAthletes = ev["participants"]?.asArrayOrNull()
                .orEmpty()
                .mapNotNull { it.asObjectOrNull()?.get("athlete")?.asObjectOrNull() }
                .ifEmpty {
                    ev["athletesInvolved"]?.asArrayOrNull()
                        .orEmpty()
                        .mapNotNull { it.asObjectOrNull() }
                }

            var playerName: String? = participantsAthletes.getOrNull(0)?.let { athlete ->
                athlete.stringOrNull("shortName")
                    ?: athlete.stringOrNull("displayName")
                    ?: athlete.stringOrNull("fullName")
            }
            var secondaryPlayerName: String? = null

            if (eventType == MatchEventType.SUBSTITUTION) {
                secondaryPlayerName = participantsAthletes.getOrNull(1)?.let { athlete ->
                    athlete.stringOrNull("shortName")
                        ?: athlete.stringOrNull("displayName")
                        ?: athlete.stringOrNull("fullName")
                }
                if (playerName.isNullOrBlank() || secondaryPlayerName.isNullOrBlank()) {
                    val rawText = ev.stringOrNull("text") ?: ev.stringOrNull("shortText")
                    if (!rawText.isNullOrBlank()) {
                        val match = SUB_REPLACES_REGEX.find(rawText)
                        if (match != null) {
                            if (playerName.isNullOrBlank()) {
                                playerName = match.groupValues[1].trim()
                            }
                            if (secondaryPlayerName.isNullOrBlank()) {
                                secondaryPlayerName = match.groupValues[2].trim()
                            }
                        }
                    }
                }
            }

            val finalPlayerName = playerName
                ?.takeIf { it.isNotBlank() }
                ?: ev.stringOrNull("shortText")
                ?: ev.stringOrNull("text")
                ?: continue

            result.add(
                MatchHighlightEvent(
                    minute = minute,
                    teamId = teamId,
                    isHome = isHome,
                    playerName = finalPlayerName,
                    type = eventType,
                    secondaryPlayerName = secondaryPlayerName?.takeIf { it.isNotBlank() && it != finalPlayerName }
                )
            )
        }
        return result
    }

    internal suspend fun executeJsonRequest(url: String): Result<JsonObject> {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            .build()

        val bodyResult = suspendCancellableCoroutine<Result<String>> { cont ->
            val call = httpClient.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) {
                        cont.resume(Result.failure(e))
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    val parsed = runCatching {
                        response.use { resp ->
                            if (!resp.isSuccessful) {
                                throw IOException("Provider returned HTTP ${resp.code}")
                            }
                            resp.body?.string()
                                ?: throw IOException("Empty response body from sports provider")
                        }
                    }
                    if (cont.isActive) {
                        cont.resume(parsed)
                    }
                }
            })
        }

        return bodyResult.mapCatching { body ->
            withContext(Dispatchers.Default) {
                json.parseToJsonElement(body).jsonObject
            }
        }
    }

    internal fun parseTeamEvent(
        obj: JsonObject,
        sportType: SportType,
        leagueName: String,
        sportPath: String,
        leagueSlug: String
    ): SportEvent? {
        val id = obj.stringOrNull("id") ?: return null
        val startInstant = parseIsoInstant(obj.stringOrNull("date")) ?: return null
        val competitions = obj["competitions"]?.asArrayOrNull().orEmpty()
        val comp = competitions.firstOrNull()?.asObjectOrNull() ?: return null

        val statusObj = comp["status"]?.asObjectOrNull() ?: obj["status"]?.asObjectOrNull()
        val (status, statusDetail, clock) = parseStatus(statusObj)

        val competitors = comp["competitors"]?.asArrayOrNull().orEmpty()
            .mapNotNull { it.asObjectOrNull() }
        if (competitors.size < 2) return null

        val homeObj = competitors.firstOrNull { it.stringOrNull("homeAway") == "home" }
            ?: competitors[0]
        val awayObj = competitors.firstOrNull { it.stringOrNull("homeAway") == "away" }
            ?: competitors[1]

        val homeTeamId = homeObj["team"]?.asObjectOrNull()?.stringOrNull("id") ?: homeObj.stringOrNull("id")
        val highlights = parseCompetitionDetails(comp, homeTeamId)
        val homeReds = highlights.count { it.type == MatchEventType.RED_CARD && it.isHome }
        val awayReds = highlights.count { it.type == MatchEventType.RED_CARD && !it.isHome }

        val showScore = status == EventStatus.LIVE || status == EventStatus.FINISHED
        val homeTeam = parseTeam(homeObj, showScore = showScore, redCardCount = homeReds)
        val awayTeam = parseTeam(awayObj, showScore = showScore, redCardCount = awayReds)

        val venue = comp["venue"]?.asObjectOrNull()?.stringOrNull("fullName")
        val broadcasts = parseBroadcastChannels(comp)
        val title = obj.stringOrNull("shortName")
            ?: "${homeTeam.shortName} vs ${awayTeam.shortName}"
        val roundLabel = extractRoundLabel(obj, comp)

        return SportEvent(
            id = "${sportType.name.lowercase()}_$id",
            sportType = sportType,
            competitionName = leagueName,
            title = title,
            startTimeUtc = startInstant,
            status = status,
            statusDetail = statusDetail,
            clockDisplay = clock,
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            venue = venue,
            broadcastChannels = broadcasts,
            highlights = highlights,
            sportPath = sportPath,
            leagueSlug = leagueSlug,
            providerEventId = id,
            roundLabel = roundLabel
        )
    }

    private fun extractRoundLabel(obj: JsonObject, comp: JsonObject): String? {
        val weekObj = obj["week"]?.asObjectOrNull()
        val weekText = weekObj?.stringOrNull("text")
        if (!weekText.isNullOrBlank()) return weekText
        val weekNum = weekObj?.get("number")?.jsonPrimitive?.contentOrNull?.toIntOrNull()
        if (weekNum != null && weekNum > 0) return "Matchweek $weekNum"

        val noteHeadline = comp["notes"]?.asArrayOrNull()
            ?.firstOrNull()?.asObjectOrNull()
            ?.stringOrNull("headline")
            ?.trim()
        if (!noteHeadline.isNullOrBlank() && noteHeadline.length <= 42) {
            return noteHeadline
        }
        val seasonTypeName = obj["season"]?.asObjectOrNull()
            ?.get("type")?.asObjectOrNull()
            ?.stringOrNull("name")
            ?.takeIf { !it.equals("Regular Season", ignoreCase = true) }
        return seasonTypeName
    }

    private fun parseCompetitionDetails(comp: JsonObject?, homeTeamId: String?): List<MatchHighlightEvent> {
        val details = comp?.get("details")?.asArrayOrNull().orEmpty()
        if (details.isEmpty()) return emptyList()

        val result = ArrayList<MatchHighlightEvent>()
        for (el in details) {
            val detail = el.asObjectOrNull() ?: continue
            val scoringPlay = detail["scoringPlay"]?.jsonPrimitive?.booleanOrNull == true
            val redCard = detail["redCard"]?.jsonPrimitive?.booleanOrNull == true
            val penalty = detail["penaltyKick"]?.jsonPrimitive?.booleanOrNull == true
            val ownGoal = detail["ownGoal"]?.jsonPrimitive?.booleanOrNull == true

            val eventType = when {
                ownGoal -> MatchEventType.OWN_GOAL
                scoringPlay && penalty -> MatchEventType.PENALTY
                scoringPlay -> MatchEventType.GOAL
                redCard -> MatchEventType.RED_CARD
                else -> continue
            }

            val minute = detail["clock"]?.asObjectOrNull()?.stringOrNull("displayValue")
                ?: continue
            val teamId = detail["team"]?.asObjectOrNull()?.stringOrNull("id")
            val isHome = homeTeamId != null && teamId == homeTeamId

            val athlete = detail["athletesInvolved"]?.asArrayOrNull()
                ?.firstOrNull()?.asObjectOrNull()
            val playerName = athlete?.stringOrNull("shortName")
                ?: athlete?.stringOrNull("displayName")
                ?: athlete?.stringOrNull("fullName")
                ?: if (eventType == MatchEventType.RED_CARD) "Red Card" else "Goal"

            result.add(
                MatchHighlightEvent(
                    minute = minute,
                    teamId = teamId,
                    isHome = isHome,
                    playerName = playerName,
                    type = eventType
                )
            )
        }
        return result
    }

    private fun parseLinescores(compObj: JsonObject?): List<String> {
        val arr = compObj?.get("linescores")?.asArrayOrNull().orEmpty()
        return arr.mapNotNull { el ->
            val obj = el.asObjectOrNull() ?: return@mapNotNull null
            obj.stringOrNull("displayValue")
                ?: obj["value"]?.jsonPrimitive?.contentOrNull?.substringBefore(".")
        }
    }

    private fun parseTeam(
        compObj: JsonObject,
        showScore: Boolean,
        redCardCount: Int = 0
    ): TeamInfo {
        val teamObj = compObj["team"]?.asObjectOrNull()
        val id = teamObj?.stringOrNull("id") ?: compObj.stringOrNull("id") ?: ""
        val displayName = teamObj?.stringOrNull("displayName")
            ?: teamObj?.stringOrNull("name")
            ?: "TBD"
        val shortName = teamObj?.stringOrNull("shortDisplayName")
            ?: teamObj?.stringOrNull("abbreviation")
            ?: displayName
        val logo = teamObj?.stringOrNull("logo")
            ?: teamObj?.get("logos")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()
                ?.stringOrNull("href")
        val rawScore = if (showScore) compObj.stringOrNull("score") else null
        val lines = if (showScore) parseLinescores(compObj) else emptyList()
        return TeamInfo(
            id = id,
            name = displayName,
            shortName = shortName,
            logoUrl = logo?.takeIf { it.startsWith("http") },
            score = rawScore,
            redCardCount = redCardCount,
            linescores = lines
        )
    }

    private fun parseBroadcastChannels(comp: JsonObject): List<String> {
        val names = LinkedHashSet<String>()

        // 1) competition.broadcast (single string, e.g. "ESPN")
        comp.stringOrNull("broadcast")?.split(",")?.forEach { token ->
            token.trim().takeIf { it.isNotEmpty() }?.let { names.add(it) }
        }

        // 2) competition.broadcasts[].names[]
        comp["broadcasts"]?.asArrayOrNull()?.forEach { el ->
            val bObj = el.asObjectOrNull() ?: return@forEach
            bObj["names"]?.asArrayOrNull()?.forEach { nameEl ->
                runCatching { nameEl.jsonPrimitive.contentOrNull?.trim() }
                    .getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { names.add(it) }
            }
        }

        // 3) competition.geoBroadcasts[].media.shortName
        comp["geoBroadcasts"]?.asArrayOrNull()?.forEach { el ->
            val gbObj = el.asObjectOrNull() ?: return@forEach
            val shortName = gbObj["media"]?.asObjectOrNull()?.stringOrNull("shortName")
            if (!shortName.isNullOrBlank()) {
                names.add(shortName.trim())
            }
        }

        return names.toList()
    }

    private fun parseStatus(statusObj: JsonObject?): Triple<EventStatus, String, String?> {
        if (statusObj == null) return Triple(EventStatus.UNKNOWN, "Unknown", null)
        val typeObj = statusObj["type"]?.asObjectOrNull()
        val state = typeObj?.stringOrNull("state")?.lowercase()
        val typeName = typeObj?.stringOrNull("name")?.uppercase().orEmpty()
        val completed = typeObj?.get("completed")?.jsonPrimitive?.booleanOrNull ?: false
        val shortDetail = typeObj?.stringOrNull("shortDetail")
            ?: typeObj?.stringOrNull("detail")
            ?: typeObj?.stringOrNull("description")
            ?: ""
        val displayClock = statusObj.stringOrNull("displayClock")
            ?.takeIf { it.isNotBlank() && it != "0:00" && it != "0'" }

        val mapped = when {
            typeName.contains("POSTPONED") -> EventStatus.POSTPONED
            typeName.contains("CANCELED") || typeName.contains("CANCELLED") -> EventStatus.CANCELLED
            typeName.contains("ABANDONED") -> EventStatus.CANCELLED
            completed || state == "post" || typeName.contains("FINAL") || typeName.contains("FULL_TIME") ->
                EventStatus.FINISHED
            state == "in" || typeName.contains("IN_PROGRESS") || typeName.contains("HALFTIME") ||
                typeName.contains("END_PERIOD") || typeName.contains("FIRST_HALF") ||
                typeName.contains("SECOND_HALF") || typeName.contains("OVERTIME") ->
                EventStatus.LIVE
            state == "pre" || typeName.contains("SCHEDULED") || typeName.contains("PRE_FIGHT") ->
                EventStatus.UPCOMING
            else -> EventStatus.UNKNOWN
        }

        return Triple(mapped, shortDetail, displayClock)
    }

    internal fun parseIsoInstant(raw: String?): Instant? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        return runCatching { Instant.parse(trimmed) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(trimmed).toInstant() }.getOrNull()
            ?: runCatching {
                // ESPN frequently returns "yyyy-MM-dd'T'HH:mmZ" without seconds
                if (trimmed.length == 17 && trimmed.endsWith("Z")) {
                    Instant.parse("${trimmed.dropLast(1)}:00Z")
                } else null
            }.getOrNull()
    }

    private fun JsonElement.asObjectOrNull(): JsonObject? = this as? JsonObject
    private fun JsonElement.asArrayOrNull(): JsonArray? = this as? JsonArray
    private fun JsonObject.stringOrNull(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } }.getOrNull()

    companion object {
        internal const val BASE_URL = "https://site.api.espn.com/apis/site/v2/sports"
        internal const val STANDINGS_BASE_URL = "https://site.api.espn.com/apis/v2/sports"
        internal const val CORE_LEAGUES_URL = "https://sports.core.api.espn.com/v2/sports/soccer/leagues"
        private val CORE_LEAGUE_REF_REGEX = Regex("/leagues/([^/?#]+)", RegexOption.IGNORE_CASE)
        private val UID_LEAGUE_REGEX = Regex("~l:(\\d+)")
        private val LEAGUE_HREF_SLUG_REGEXES = listOf(
            Regex("/soccer/league/_/name/([a-z0-9._-]+)", RegexOption.IGNORE_CASE),
            Regex("/soccer/[^/]+/_/league/([a-z0-9._-]+)", RegexOption.IGNORE_CASE),
            Regex("/leagues?/([a-z0-9._-]+)", RegexOption.IGNORE_CASE),
            Regex("[?&]league=([a-z0-9._-]+)", RegexOption.IGNORE_CASE)
        )
        private val IGNORED_HREF_SLUGS = setOf("all", "name", "_", "soccer", "football", "scoreboard", "schedule", "fixtures", "table", "standings")
        private val FORM_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
        private val H2H_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
        private val SCORE_PAIR_REGEX = Regex("(\\d+)\\s*[-:]\\s*(\\d+)")
        private val SUB_REPLACES_REGEX = Regex(
            pattern = "(?:Substitution[^.]*\\.\\s*)?(.+?)\\s+replaces\\s+(.+?)(?:\\s+because|\\s+due|\\.|$)",
            option = RegexOption.IGNORE_CASE
        )

        private val UPPERCASE_ACRONYMS = setOf(
            "uefa", "fifa", "mls", "efl", "fa", "caf", "afc", "concacaf", "conmebol", "nwsl", "wsl", "dfb", "knvb", "usl", "mx"
        )

        private val GENERIC_STAGE_NAMES = setOf(
            "league phase", "league stage", "group phase", "group stage", "groups",
            "regular season", "season", "knockout stage", "knockout phase", "knockout round",
            "knockout", "playoffs", "play offs", "playoff", "play off",
            "qualifying", "qualification", "qualifiers", "preliminary", "preliminary round",
            "opening round", "main round", "final", "finals", "final round",
            "quarterfinal", "quarterfinals", "quarter final", "quarter finals",
            "semifinal", "semifinals", "semi final", "semi finals",
            "championship round", "relegation round", "placement", "classification",
            "apertura", "clausura", "torneo apertura", "torneo clausura",
            "first round", "second round", "third round", "fourth round", "fifth round",
            "1st round", "2nd round", "3rd round", "4th round", "5th round",
            "matchday", "all soccer", "soccer", "football"
        )

        private val GENERIC_STAGE_PATTERNS = listOf(
            Regex("^(group|pool)\\s+[a-z0-9]+$"),
            Regex("^round\\s+of\\s+\\d+$"),
            Regex("^round\\s+\\d+$"),
            Regex("^matchday\\s+\\d+$"),
            Regex("^week\\s+\\d+$"),
            Regex("^stage\\s+\\d+$"),
            Regex("^phase\\s+\\d+$"),
            Regex("^(league|group|knockout|qualifying|preliminary)\\s+(phase|stage|round|play\\s*offs?)$"),
            Regex("^\\d+(st|nd|rd|th)\\s+(round|qualifying\\s+round|phase|stage)$")
        )

        // Official ESPN numeric soccer league IDs (`s:600~l:{id}`) -> (Display Name, ESPN Slug)
        internal val KNOWN_SOCCER_LEAGUES_BY_ID: Map<String, Pair<String, String>> = mapOf(
            "2" to ("UEFA Champions League" to "uefa.champions"),
            "775" to ("UEFA Champions League" to "uefa.champions"),
            "2310" to ("UEFA Europa League" to "uefa.europa"),
            "20296" to ("UEFA Conference League" to "uefa.europa.conf"),
            "22886" to ("UEFA Conference League" to "uefa.europa.conf"),
            "1387" to ("UEFA Women's Champions League" to "uefa.wchampions"),
            "2313" to ("UEFA Nations League" to "uefa.nations"),
            "19206" to ("UEFA Nations League" to "uefa.nations"),
            "1937" to ("UEFA Super Cup" to "uefa.super_cup"),
            "23" to ("Premier League" to "eng.1"),
            "24" to ("EFL Championship" to "eng.2"),
            "3914" to ("EFL Championship" to "eng.2"),
            "25" to ("EFL League One" to "eng.3"),
            "26" to ("EFL League Two" to "eng.4"),
            "27" to ("National League" to "eng.5"),
            "40" to ("FA Cup" to "eng.fa"),
            "41" to ("EFL Cup" to "eng.league_cup"),
            "42" to ("EFL Trophy" to "eng.trophy"),
            "2325" to ("Women's Super League" to "eng.w.1"),
            "15" to ("La Liga" to "esp.1"),
            "96" to ("La Liga 2" to "esp.2"),
            "80" to ("Copa del Rey" to "esp.copa_del_rey"),
            "2161" to ("Supercopa de España" to "esp.super_cup"),
            "12" to ("Serie A" to "ita.1"),
            "105" to ("Serie B" to "ita.2"),
            "2192" to ("Coppa Italia" to "ita.coppa_italia"),
            "10" to ("Bundesliga" to "ger.1"),
            "3318" to ("2. Bundesliga" to "ger.2"),
            "2061" to ("DFB-Pokal" to "ger.dfb_pokal"),
            "9" to ("Ligue 1" to "fra.1"),
            "97" to ("Ligue 2" to "fra.2"),
            "182" to ("Coupe de France" to "fra.coupe_de_france"),
            "11" to ("Eredivisie" to "ned.1"),
            "170" to ("KNVB Beker" to "ned.cup"),
            "14" to ("Primeira Liga" to "por.1"),
            "18" to ("Süper Lig" to "tur.1"),
            "45" to ("Scottish Premiership" to "sco.1"),
            "6" to ("Belgian Pro League" to "bel.1"),
            "2488" to ("Saudi Pro League" to "ksa.1"),
            "19" to ("MLS" to "usa.1"),
            "2323" to ("NWSL (Women)" to "usa.nwsl"),
            "19032" to ("Leagues Cup" to "concacaf.leagues.cup"),
            "22" to ("Liga MX" to "mex.1"),
            "85" to ("Brasileirão" to "bra.1"),
            "339" to ("Copa do Brasil" to "bra.copa_do_brazil"),
            "1" to ("Liga Profesional" to "arg.1"),
            "13" to ("Copa Libertadores" to "conmebol.libertadores"),
            "193" to ("Copa Sudamericana" to "conmebol.sudamericana"),
            "542" to ("CONCACAF Champions Cup" to "concacaf.champions"),
            "1927" to ("AFC Champions League" to "afc.champions"),
            "1865" to ("CAF Champions League" to "caf.champions"),
            "1044" to ("Africa Cup of Nations" to "caf.nations"),
            "4" to ("FIFA World Cup" to "fifa.world"),
            "53" to ("International Friendly" to "fifa.friendly"),
            "1908" to ("FIFA Club World Cup" to "fifa.cwc"),
            "74" to ("UEFA European Championship" to "uefa.euro"),
            "83" to ("Copa América" to "conmebol.america"),
            "68" to ("Swiss Super League" to "sui.1"),
            "5" to ("Austrian Bundesliga" to "aut.1"),
            "7" to ("Danish Superliga" to "den.1"),
            "16" to ("Swedish Allsvenskan" to "swe.1"),
            "17" to ("Norwegian Eliteserien" to "nor.1"),
            "8" to ("Greek Super League" to "gre.1"),
            "106" to ("Russian Premier League" to "rus.1"),
            "1308" to ("A-League Men" to "aus.1"),
            "119" to ("J1 League" to "jpn.1")
        )

        private val KNOWN_LEAGUE_ID_BY_SLUG: Map<String, String> =
            KNOWN_SOCCER_LEAGUES_BY_ID.entries.associate { (id, pair) ->
                pair.second.lowercase(Locale.US) to id
            }

        private val KNOWN_SOCCER_LEAGUES_BY_SLUG: Map<String, String> =
            KNOWN_SOCCER_LEAGUES_BY_ID.values.associate { (name, slug) -> slug.lowercase(Locale.US) to name } +
                mapOf(
                    "uefa.champions_qual" to "UEFA Champions League",
                    "uefa.europa_qual" to "UEFA Europa League",
                    "uefa.europa.league" to "UEFA Europa League",
                    "uefa.europa.conf_qual" to "UEFA Conference League",
                    "uefa.wchampions" to "UEFA Women's Champions League",
                    "uefa.youth" to "UEFA Youth League",
                    "fifa.friendly.w" to "International Friendly (Women)",
                    "club.friendly" to "Club Friendly",
                    "fifa.worldq.uefa" to "FIFA World Cup Qualifying - UEFA",
                    "fifa.worldq.conmebol" to "FIFA World Cup Qualifying - CONMEBOL",
                    "fifa.worldq.concacaf" to "FIFA World Cup Qualifying - CONCACAF",
                    "fifa.worldq.caf" to "FIFA World Cup Qualifying - CAF",
                    "fifa.worldq.afc" to "FIFA World Cup Qualifying - AFC",
                    "fifa.worldq.ofc" to "FIFA World Cup Qualifying - OFC",
                    "fifa.wwc" to "FIFA Women's World Cup",
                    "concacaf.gold" to "CONCACAF Gold Cup",
                    "concacaf.nations.league" to "CONCACAF Nations League",
                    "caf.confed" to "CAF Confederation Cup",
                    "afc.cup" to "AFC Champions League Two",
                    "esp.w.1" to "Liga F (Women)",
                    "fra.w.1" to "Première Ligue (Women)",
                    "ger.w.1" to "Frauen-Bundesliga (Women)",
                    "ita.w.1" to "Serie A Femminile (Women)",
                    "ned.w.1" to "Eredivisie Vrouwen (Women)",
                    "mex.w.1" to "Liga MX Femenil (Women)",
                    "aus.w.1" to "A-League Women",
                    "eng.charity" to "FA Community Shield",
                    "sco.cis" to "Scottish League Cup",
                    "sco.tennents" to "Scottish Cup",
                    "por.taca.portugal" to "Taça de Portugal",
                    "arg.copa" to "Copa Argentina",
                    "arg.2" to "Primera Nacional",
                    "ned.2" to "Eerste Divisie",
                    "uefa.euroq" to "EURO Qualifiers",
                    "caf.nations_qual" to "AFCON Qualifiers",
                    "col.1" to "Categoría Primera A",
                    "chi.1" to "Primera División de Chile",
                    "uru.1" to "Primera División de Uruguay",
                    "ecu.1" to "LigaPro Ecuador",
                    "per.1" to "Liga 1 Peru",
                    "egy.1" to "Egyptian Premier League",
                    "rsa.1" to "Premier Soccer League"
                )

        private fun espnLogo(espnNumericId: String?): String? =
            espnNumericId?.let { "https://a.espncdn.com/i/leaguelogos/soccer/500/$it.png" }

        private fun officialEntry(
            name: String,
            slug: String,
            countrySection: String,
            isCup: Boolean = false
        ): LeagueDirectoryItem {
            val espnId = KNOWN_LEAGUE_ID_BY_SLUG[slug.lowercase(Locale.US)]
            return LeagueDirectoryItem(
                id = slug,
                name = name,
                slug = slug,
                region = countrySection,
                countrySection = countrySection,
                logoUrl = espnLogo(espnId),
                isCup = isCup
            )
        }

        // Full free ESPN-supported football competition directory (Leagues & Knockout Cups Worldwide)
        internal val OFFICIAL_LEAGUE_DIRECTORY: List<LeagueDirectoryItem> = listOf(
            // England
            officialEntry("Premier League", "eng.1", "England"),
            officialEntry("Championship", "eng.2", "England"),
            officialEntry("EFL League One", "eng.3", "England"),
            officialEntry("EFL League Two", "eng.4", "England"),
            officialEntry("FA Cup", "eng.fa", "England", isCup = true),
            officialEntry("EFL Cup (Carabao Cup)", "eng.league_cup", "England", isCup = true),
            officialEntry("EFL Trophy", "eng.trophy", "England", isCup = true),
            officialEntry("FA Community Shield", "eng.charity", "England", isCup = true),
            officialEntry("Women's Super League", "eng.w.1", "England"),
            // Spain
            officialEntry("La Liga", "esp.1", "Spain"),
            officialEntry("Segunda División", "esp.2", "Spain"),
            officialEntry("Copa del Rey", "esp.copa_del_rey", "Spain", isCup = true),
            officialEntry("Supercopa de España", "esp.super_cup", "Spain", isCup = true),
            officialEntry("Liga F (Women)", "esp.w.1", "Spain"),
            // Germany
            officialEntry("Bundesliga", "ger.1", "Germany"),
            officialEntry("2. Bundesliga", "ger.2", "Germany"),
            officialEntry("DFB-Pokal", "ger.dfb_pokal", "Germany", isCup = true),
            officialEntry("Frauen-Bundesliga (Women)", "ger.w.1", "Germany"),
            // Italy
            officialEntry("Serie A", "ita.1", "Italy"),
            officialEntry("Serie B", "ita.2", "Italy"),
            officialEntry("Coppa Italia", "ita.coppa_italia", "Italy", isCup = true),
            officialEntry("Serie A Femminile (Women)", "ita.w.1", "Italy"),
            // France
            officialEntry("Ligue 1", "fra.1", "France"),
            officialEntry("Ligue 2", "fra.2", "France"),
            officialEntry("Coupe de France", "fra.coupe_de_france", "France", isCup = true),
            officialEntry("Première Ligue (Women)", "fra.w.1", "France"),
            // Saudi Arabia
            officialEntry("Saudi Pro League", "ksa.1", "Saudi Arabia"),
            // Portugal
            officialEntry("Primeira Liga", "por.1", "Portugal"),
            officialEntry("Taça de Portugal", "por.taca.portugal", "Portugal", isCup = true),
            // Netherlands
            officialEntry("Eredivisie", "ned.1", "Netherlands"),
            officialEntry("Eerste Divisie", "ned.2", "Netherlands"),
            officialEntry("KNVB Cup", "ned.cup", "Netherlands", isCup = true),
            // Belgium
            officialEntry("Belgian Pro League", "bel.1", "Belgium"),
            // Turkey
            officialEntry("Süper Lig", "tur.1", "Turkey"),
            // Scotland
            officialEntry("Scottish Premiership", "sco.1", "Scotland"),
            officialEntry("Scottish Cup", "sco.tennents", "Scotland", isCup = true),
            officialEntry("Scottish League Cup", "sco.cis", "Scotland", isCup = true),
            // Brazil
            officialEntry("Brasileirão Série A", "bra.1", "Brazil"),
            officialEntry("Copa do Brasil", "bra.copa_do_brazil", "Brazil", isCup = true),
            // Argentina
            officialEntry("Primera División", "arg.1", "Argentina"),
            officialEntry("Primera Nacional", "arg.2", "Argentina"),
            officialEntry("Copa Argentina", "arg.copa", "Argentina", isCup = true),
            // USA & Canada
            officialEntry("Major League Soccer (MLS)", "usa.1", "USA & Canada"),
            officialEntry("NWSL", "usa.nwsl", "USA & Canada"),
            // Mexico
            officialEntry("Liga MX", "mex.1", "Mexico"),
            officialEntry("Liga MX Femenil", "mex.w.1", "Mexico"),
            // South America
            officialEntry("Categoría Primera A", "col.1", "Colombia"),
            officialEntry("Primera División de Chile", "chi.1", "Chile"),
            officialEntry("Primera División de Uruguay", "uru.1", "Uruguay"),
            officialEntry("LigaPro Ecuador", "ecu.1", "Ecuador"),
            officialEntry("Liga 1 Peru", "per.1", "Peru"),
            // Asia & Oceania
            officialEntry("J1 League", "jpn.1", "Japan"),
            officialEntry("K League 1", "kor.1", "South Korea"),
            officialEntry("A-League Men", "aus.1", "Australia"),
            // Africa
            officialEntry("Egyptian Premier League", "egy.1", "Egypt"),
            officialEntry("Premier Soccer League", "rsa.1", "South Africa"),
            officialEntry("Ethiopian Premier League", "eth.1", "Ethiopia"),
            // International Competitions & Cups
            officialEntry("UEFA Champions League", "uefa.champions", "International Competitions", isCup = true),
            officialEntry("UEFA Europa League", "uefa.europa", "International Competitions", isCup = true),
            officialEntry("UEFA Conference League", "uefa.europa.conf", "International Competitions", isCup = true),
            officialEntry("UEFA Women's Champions League", "uefa.wchampions", "International Competitions", isCup = true),
            officialEntry("UEFA Nations League", "uefa.nations", "International Competitions", isCup = true),
            officialEntry("UEFA European Championship (EURO)", "uefa.euro", "International Competitions", isCup = true),
            officialEntry("EURO Qualifiers", "uefa.euroq", "International Competitions", isCup = true),
            officialEntry("FIFA World Cup", "fifa.world", "International Competitions", isCup = true),
            officialEntry("FIFA Club World Cup", "fifa.cwc", "International Competitions", isCup = true),
            officialEntry("Copa América", "conmebol.america", "International Competitions", isCup = true),
            officialEntry("Copa Libertadores", "conmebol.libertadores", "International Competitions", isCup = true),
            officialEntry("Copa Sudamericana", "conmebol.sudamericana", "International Competitions", isCup = true),
            officialEntry("Africa Cup of Nations (AFCON)", "caf.nations", "International Competitions", isCup = true),
            officialEntry("AFCON Qualifiers", "caf.nations_qual", "International Competitions", isCup = true),
            officialEntry("CAF Champions League", "caf.champions", "International Competitions", isCup = true),
            officialEntry("CAF Confederation Cup", "caf.confed", "International Competitions", isCup = true),
            officialEntry("AFC Champions League Elite", "afc.champions", "International Competitions", isCup = true),
            officialEntry("AFC Champions League Two", "afc.cup", "International Competitions", isCup = true),
            officialEntry("CONCACAF Champions Cup", "concacaf.champions", "International Competitions", isCup = true),
            officialEntry("CONCACAF Gold Cup", "concacaf.gold", "International Competitions", isCup = true),
            officialEntry("CONCACAF Nations League", "concacaf.nations.league", "International Competitions", isCup = true)
        )

        private val SOCCER_NAME_TO_SLUG: List<Pair<String, String>> = listOf(
            "women's champions league" to "uefa.wchampions",
            "womens champions league" to "uefa.wchampions",
            "caf champions" to "caf.champions",
            "afc champions" to "afc.champions",
            "concacaf champions" to "concacaf.champions",
            "uefa champions" to "uefa.champions",
            "champions league" to "uefa.champions",
            "europa league" to "uefa.europa",
            "conference league" to "uefa.europa.conf",
            "concacaf nations" to "concacaf.nations.league",
            "nations league" to "uefa.nations",
            "women's super league" to "eng.w.1",
            "egyptian premier" to "egy.1",
            "russian premier" to "rus.1",
            "premier league" to "eng.1",
            "english league championship" to "eng.2",
            "efl championship" to "eng.2",
            "league one" to "eng.3",
            "league two" to "eng.4",
            "fa cup" to "eng.fa",
            "efl cup" to "eng.league_cup",
            "carabao cup" to "eng.league_cup",
            "laliga 2" to "esp.2",
            "laliga" to "esp.1",
            "la liga" to "esp.1",
            "copa del rey" to "esp.copa_del_rey",
            "italian serie a" to "ita.1",
            "coppa italia" to "ita.coppa_italia",
            "2. bundesliga" to "ger.2",
            "bundesliga" to "ger.1",
            "dfb-pokal" to "ger.dfb_pokal",
            "dfb pokal" to "ger.dfb_pokal",
            "ligue 1" to "fra.1",
            "coupe de france" to "fra.coupe_de_france",
            "eredivisie" to "ned.1",
            "primeira liga" to "por.1",
            "portuguese liga" to "por.1",
            "süper lig" to "tur.1",
            "super lig" to "tur.1",
            "turkish super" to "tur.1",
            "scottish premiership" to "sco.1",
            "belgian pro" to "bel.1",
            "saudi pro" to "ksa.1",
            "saudi professional" to "ksa.1",
            "major league soccer" to "usa.1",
            "mls" to "usa.1",
            "nwsl" to "usa.nwsl",
            "liga mx" to "mex.1",
            "brasileir" to "bra.1",
            "brazilian serie a" to "bra.1",
            "serie a" to "ita.1",
            "liga profesional" to "arg.1",
            "libertadores" to "conmebol.libertadores",
            "sudamericana" to "conmebol.sudamericana",
            "concacaf champions" to "concacaf.champions",
            "caf champions" to "caf.champions",
            "afc champions" to "afc.champions",
            "africa cup" to "caf.nations",
            "club world cup" to "fifa.cwc",
            "world cup" to "fifa.world",
            "women's international friendly" to "fifa.friendly.w",
            "womens international friendly" to "fifa.friendly.w",
            "club friendly" to "club.friendly",
            "international friendly" to "fifa.friendly",
            "fifa friendly" to "fifa.friendly",
            "friendly" to "fifa.friendly"
        )

        private val WOMEN_LEAGUE_NAME_TOKENS = listOf(
            "women", "woman", "nwsl", "wsl", "liga f", "première ligue", "premiere ligue",
            "frauen", "femenil", "femenina", "femminile", "féminine", "feminine",
            "feminino", "femenino", "vrouwen", "dames", "damallsvenskan", "kvinner",
            "shebelieves", "we league"
        )

        internal fun normalizeLeagueDisplayName(rawName: String, leagueSlug: String? = null): String {
            val trimmed = rawName.trim()
            val slugLower = leagueSlug?.trim()?.lowercase(Locale.US).orEmpty()
            // Prefer canonical known display name by slug when available
            val base = KNOWN_SOCCER_LEAGUES_BY_SLUG[slugLower] ?: trimmed
            if (base.isBlank()) return "Football"

            val lower = base.lowercase(Locale.US)
            if (lower.contains("women") || lower.contains("woman")) {
                return base
            }
            val isWomenBySlug = slugLower.contains(".w.") ||
                slugLower.endsWith(".w") ||
                slugLower.contains("wchampions") ||
                slugLower.contains("wwc") ||
                slugLower.contains("nwsl") ||
                slugLower.contains("wsl") ||
                slugLower.contains("shebelieves") ||
                slugLower.contains(".women") ||
                slugLower.contains("women.")
            val isWomenByName = WOMEN_LEAGUE_NAME_TOKENS.any { token ->
                if (token == "wsl" || token == "nwsl" || token == "liga f") {
                    Regex("\\b${Regex.escape(token)}\\b").containsMatchIn(lower)
                } else {
                    lower.contains(token)
                }
            }
            return if (isWomenBySlug || isWomenByName) "$base (Women)" else base
        }

        internal fun resolveSoccerSlugByName(competitionName: String?): String? {
            if (competitionName.isNullOrBlank()) return null
            val norm = competitionName.trim().lowercase(Locale.US)
            return SOCCER_NAME_TO_SLUG.firstOrNull { (token, _) -> norm.contains(token) }?.second
        }
    }
}

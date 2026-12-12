package com.example.data.sports.providers

import android.content.Context
import com.example.data.sports.EventStatus
import com.example.data.sports.LeaguePriority
import com.example.data.sports.SportEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.text.Normalizer
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray
import org.json.JSONObject

data class LiveSoccerTvFixture(
    val matchUrl: String,
    val homeName: String,
    val awayName: String,
    val inlineChannels: List<String> = emptyList()
)

/**
 * Fetches live & scheduled football TV broadcast coverage from LiveSoccerTV (`livesoccertv.com`).
 *
 * Strategy:
 * 1. Tries fast OkHttp first; if Cloudflare / bot protection blocks plain HTTP (HTTP 403 or
 *    challenge interstitial), automatically switches to an on-device headless Android WebView
 *    ([LiveSoccerTvWebViewFetcher]) which runs real Chromium JS and persists the `cf_clearance`
 *    session cookie across schedule and match pages.
 * 2. Resolves schedules using the match's UTC date (plus local date fallback) so GMT+3 late-night
 *    fixtures never miss LiveSoccerTV's daily schedule index.
 * 3. Never caches empty match channel lists so transient blocks/timeouts recover automatically.
 *
 * All network/parse failures degrade silently to empty results so the core match feed never breaks.
 */
class LiveSoccerTvClient(
    private val httpClient: OkHttpClient,
    context: Context? = null,
    private val pageFetcher: LiveSoccerTvPageFetcher? = context?.let { LiveSoccerTvWebViewFetcher(it) },
    private val verificationManager: CloudflareVerificationManager? = null
) {
    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    private val diskCacheFile: File? = context?.filesDir?.let { File(it, "livesoccertv_channels_cache.json") }
    private val legacyDiskCacheFile: File? = context?.cacheDir?.let { File(it, "livesoccertv_channels_cache.json") }
    private val diskCacheLoaded = AtomicBoolean(false)

    private val scheduleCache = ConcurrentHashMap<String, Pair<Long, List<LiveSoccerTvFixture>>>()
    private val matchChannelsCache = ConcurrentHashMap<String, Pair<Long, List<String>>>()
    private val requestSemaphore = Semaphore(MAX_CONCURRENT_MATCH_REQUESTS)

    @Volatile
    private var okHttpBlockedUntilMs: Long = 0L

    private fun ensureDiskCacheLoaded() {
        if (!diskCacheLoaded.compareAndSet(false, true)) return
        val file = when {
            diskCacheFile?.exists() == true -> diskCacheFile
            legacyDiskCacheFile?.exists() == true -> legacyDiskCacheFile
            else -> return
        }
        runCatching {
            val nowMs = System.currentTimeMillis()
            val root = JSONObject(file.readText())
            val keys = root.keys()
            while (keys.hasNext()) {
                val url = keys.next()
                val obj = root.optJSONObject(url) ?: continue
                val ts = obj.optLong("ts", 0L)
                if (ts <= 0L || nowMs - ts >= MATCH_CHANNELS_CACHE_TTL_MS) continue
                val arr = obj.optJSONArray("channels") ?: continue
                val list = ArrayList<String>(arr.length())
                for (i in 0 until arr.length()) {
                    val ch = arr.optString(i, "").trim()
                    if (ch.isNotEmpty()) list.add(ch)
                }
                if (list.isNotEmpty()) {
                    matchChannelsCache.putIfAbsent(url, ts to list)
                }
            }
        }
    }

    private fun persistMatchChannelsCache() {
        val file = diskCacheFile ?: return
        runCatching {
            val nowMs = System.currentTimeMillis()
            val root = JSONObject()
            for ((url, entry) in matchChannelsCache) {
                val (ts, channels) = entry
                if (channels.isEmpty() || nowMs - ts >= MATCH_CHANNELS_CACHE_TTL_MS) continue
                val obj = JSONObject()
                obj.put("ts", ts)
                obj.put("channels", JSONArray(channels))
                root.put(url, obj)
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString())
                tmp.delete()
            }
        }
    }

    suspend fun fetchDailySchedule(
        date: LocalDate,
        forceRefresh: Boolean = false,
        allowWebViewFallback: Boolean = true,
        reportChallengeOnBlock: Boolean = true
    ): List<LiveSoccerTvFixture> = withContext(Dispatchers.IO) {
        val dateKey = date.format(dateFormatter)
        val nowMs = System.currentTimeMillis()
        if (!forceRefresh) {
            scheduleCache[dateKey]?.let { (fetchedAt, cached) ->
                if (cached.isNotEmpty() && nowMs - fetchedAt < SCHEDULE_CACHE_TTL_MS) {
                    return@withContext cached
                }
            }
        }

        val primaryUrl = "$BASE_URL/schedules/$dateKey/"
        var fixtures = fetchAndParseScheduleUrl(
            url = primaryUrl,
            allowWebViewFallback = allowWebViewFallback,
            reportChallengeOnBlock = reportChallengeOnBlock
        )
        if (fixtures.isEmpty() && date == LocalDate.now(ZoneOffset.UTC)) {
            fixtures = fetchAndParseScheduleUrl(
                url = "$BASE_URL/schedules/",
                allowWebViewFallback = allowWebViewFallback,
                reportChallengeOnBlock = reportChallengeOnBlock
            )
        }

        if (fixtures.isNotEmpty()) {
            scheduleCache[dateKey] = nowMs to fixtures
            return@withContext fixtures
        }
        scheduleCache[dateKey]?.second.orEmpty()
    }

    private sealed interface OkHttpFetchResult {
        data class Success(val html: String) : OkHttpFetchResult
        data class Blocked(val statusCode: Int, val html: String? = null) : OkHttpFetchResult
        data object NetworkError : OkHttpFetchResult
    }

    private suspend fun fetchAndParseScheduleUrl(
        url: String,
        allowWebViewFallback: Boolean,
        reportChallengeOnBlock: Boolean
    ): List<LiveSoccerTvFixture> {
        val nowMs = System.currentTimeMillis()
        var okHttpBlocked = false
        val tryOkHttp = pageFetcher == null || !allowWebViewFallback || nowMs >= okHttpBlockedUntilMs
        if (tryOkHttp) {
            when (val httpResult = fetchHtmlViaOkHttp(url)) {
                is OkHttpFetchResult.Success -> {
                    val parsed = parseScheduleHtml(httpResult.html)
                    if (parsed.isNotEmpty()) {
                        verificationManager?.reportAccessConfirmedSilently()
                        return parsed
                    }
                    okHttpBlocked = true
                }
                is OkHttpFetchResult.Blocked -> {
                    okHttpBlocked = true
                }
                OkHttpFetchResult.NetworkError -> Unit
            }
            if (okHttpBlocked && pageFetcher != null) {
                okHttpBlockedUntilMs = nowMs + OKHTTP_BLOCK_COOLDOWN_MS
            }
        }

        if (!allowWebViewFallback) {
            if (okHttpBlocked && reportChallengeOnBlock) {
                verificationManager?.reportChallengeDetected(url = url, requireChannels = false, autoOpenSheet = false)
            }
            return emptyList()
        }

        return when (val outcome = pageFetcher?.fetchRenderedPage(url = url, requireChannels = false)) {
            is LiveSoccerTvFetchOutcome.Loaded -> {
                if (looksLikeCloudflareChallenge(outcome.html)) {
                    verificationManager?.reportChallengeDetected(url = url, requireChannels = false)
                    emptyList()
                } else {
                    verificationManager?.reportAccessConfirmedSilently()
                    parseScheduleHtml(outcome.html)
                }
            }
            is LiveSoccerTvFetchOutcome.ChallengeDetected -> {
                verificationManager?.reportChallengeDetected(url = outcome.url, requireChannels = false)
                emptyList()
            }
            is LiveSoccerTvFetchOutcome.Failed -> emptyList()
            else -> emptyList()
        }
    }

    suspend fun fetchMatchBroadcastChannels(
        matchUrl: String,
        forceRefresh: Boolean = false,
        allowWebViewFallback: Boolean = true,
        reportChallengeOnBlock: Boolean = true
    ): List<String> = withContext(Dispatchers.IO) {
        ensureDiskCacheLoaded()
        val normalizedUrl = normalizeMatchUrl(matchUrl)
        val nowMs = System.currentTimeMillis()
        if (!forceRefresh) {
            matchChannelsCache[normalizedUrl]?.let { (fetchedAt, cached) ->
                if (cached.isNotEmpty() && nowMs - fetchedAt < MATCH_CHANNELS_CACHE_TTL_MS) {
                    return@withContext cached
                }
            }
        }

        val channels = fetchAndParseMatchUrl(
            normalizedUrl = normalizedUrl,
            allowWebViewFallback = allowWebViewFallback,
            reportChallengeOnBlock = reportChallengeOnBlock
        )
        if (channels.isNotEmpty()) {
            matchChannelsCache[normalizedUrl] = nowMs to channels
            persistMatchChannelsCache()
            return@withContext channels
        }
        matchChannelsCache[normalizedUrl]?.second.orEmpty()
    }

    private suspend fun fetchAndParseMatchUrl(
        normalizedUrl: String,
        allowWebViewFallback: Boolean,
        reportChallengeOnBlock: Boolean
    ): List<String> {
        val nowMs = System.currentTimeMillis()
        var okHttpBlocked = false
        val tryOkHttp = pageFetcher == null || !allowWebViewFallback || nowMs >= okHttpBlockedUntilMs
        if (tryOkHttp) {
            val httpResult = requestSemaphore.withPermit {
                fetchHtmlViaOkHttp(normalizedUrl)
            }
            when (httpResult) {
                is OkHttpFetchResult.Success -> {
                    val parsed = parseMatchPageChannelsHtml(httpResult.html)
                    if (parsed.isNotEmpty()) {
                        verificationManager?.reportAccessConfirmedSilently()
                        return parsed
                    }
                    okHttpBlocked = true
                }
                is OkHttpFetchResult.Blocked -> {
                    okHttpBlocked = true
                }
                OkHttpFetchResult.NetworkError -> Unit
            }
            if (okHttpBlocked && pageFetcher != null) {
                okHttpBlockedUntilMs = nowMs + OKHTTP_BLOCK_COOLDOWN_MS
            }
        }

        if (!allowWebViewFallback) {
            if (okHttpBlocked && reportChallengeOnBlock) {
                verificationManager?.reportChallengeDetected(
                    url = normalizedUrl,
                    requireChannels = true,
                    autoOpenSheet = false
                )
            }
            return emptyList()
        }

        return when (val outcome = pageFetcher?.fetchRenderedPage(url = normalizedUrl, requireChannels = true)) {
            is LiveSoccerTvFetchOutcome.Loaded -> {
                if (looksLikeCloudflareChallenge(outcome.html)) {
                    verificationManager?.reportChallengeDetected(url = normalizedUrl, requireChannels = true)
                    emptyList()
                } else {
                    verificationManager?.reportAccessConfirmedSilently()
                    parseMatchPageChannelsHtml(outcome.html)
                }
            }
            is LiveSoccerTvFetchOutcome.ChallengeDetected -> {
                verificationManager?.reportChallengeDetected(url = outcome.url, requireChannels = true)
                emptyList()
            }
            is LiveSoccerTvFetchOutcome.Failed -> emptyList()
            else -> emptyList()
        }
    }

    /**
     * Validates and ingests HTML extracted from the user-assisted visible WebView session.
     * Returns true ONLY if the page is no longer a Cloudflare challenge AND actually belongs to
     * LiveSoccerTV (extracting any available schedule or channel content).
     */
    fun ingestVerifiedHtml(
        url: String,
        html: String,
        requireChannels: Boolean
    ): Boolean {
        if (!CloudflareVerificationManager.isAllowedTargetUrl(url)) return false
        if (html.length <= 200 || looksLikeCloudflareChallenge(html)) return false

        val nowMs = System.currentTimeMillis()
        // Prefer the verified WebView CookieManager session for subsequent requests
        okHttpBlockedUntilMs = nowMs + OKHTTP_BLOCK_COOLDOWN_MS

        if (requireChannels || url.contains("/match/", ignoreCase = true)) {
            val channels = parseMatchPageChannelsHtml(html)
            if (channels.isNotEmpty()) {
                matchChannelsCache[normalizeMatchUrl(url)] = nowMs to channels
                persistMatchChannelsCache()
                return true
            }
        }

        val fixtures = parseScheduleHtml(html)
        if (fixtures.isNotEmpty()) {
            val dateKey = extractDateFromScheduleUrl(url)
                ?: LocalDate.now(ZoneOffset.UTC).format(dateFormatter)
            scheduleCache[dateKey] = nowMs to fixtures
            return true
        }

        // If the visible WebView finished loading a real non-challenge LiveSoccerTV page
        // (for instance a quiet schedule window or homepage), still treat access as restored
        // so the dialog closes and background sync continues with the verified cookies.
        val lower = html.take(32_768).lowercase(Locale.US)
        val hasLiveSoccerTvDom = lower.contains("livesoccertv") ||
            lower.contains("/schedules/") ||
            lower.contains("/match/") ||
            lower.contains("/competitions/")
        return hasLiveSoccerTvDom
    }

    private fun extractDateFromScheduleUrl(url: String): String? {
        val match = Regex("""/schedules/(\d{4}-\d{2}-\d{2})""").find(url)
        return match?.groupValues?.getOrNull(1)
    }

    /**
     * Resolves LiveSoccerTV international TV channels for a batch of [events] on [date].
     * Prioritizes:
     * 1. LIVE matches (favorite teams & pinned/top leagues first),
     * 2. Favorite-team or pinned/top-league matches kicking off within 2.5 hours,
     * 3. Other upcoming matches kicking off within 2.5 hours,
     * 4. Deferred far-future matches (still resolved on-demand when user opens the match).
     */
    suspend fun fetchCoverageForEvents(
        events: List<SportEvent>,
        date: LocalDate,
        maxDetailFetches: Int = MAX_DETAIL_FETCHES_PER_SYNC,
        forceRefresh: Boolean = false,
        prioritizedLeagues: Set<String> = emptySet(),
        favoriteTeams: Set<String> = emptySet(),
        nowEpochMs: Long = System.currentTimeMillis(),
        allowWebViewFallback: Boolean = true,
        reportChallengeOnBlock: Boolean = true,
        onInlineChannelsReady: (Map<String, List<String>>) -> Unit = {}
    ): Map<String, List<String>> = coroutineScope {
        val activeEvents = events.filter {
            it.status != EventStatus.FINISHED &&
                it.status != EventStatus.CANCELLED &&
                it.homeTeam != null &&
                it.awayTeam != null
        }
        if (activeEvents.isEmpty()) return@coroutineScope emptyMap()
        withContext(Dispatchers.IO) { ensureDiskCacheLoaded() }

        // Collect unique UTC dates represented by these events (plus requested date) so EAT GMT+3
        // fixtures after 00:00 EAT (21:00 UTC previous day) match LiveSoccerTV's UTC schedule index.
        val candidateDates = LinkedHashSet<LocalDate>()
        activeEvents.forEach { ev ->
            candidateDates.add(ev.startTimeUtc.atZone(ZoneOffset.UTC).toLocalDate())
        }
        candidateDates.add(date)

        val fixturesByUrl = LinkedHashMap<String, LiveSoccerTvFixture>()
        for (targetDate in candidateDates.take(2)) {
            val dayFixtures = fetchDailySchedule(
                date = targetDate,
                forceRefresh = forceRefresh,
                allowWebViewFallback = allowWebViewFallback,
                reportChallengeOnBlock = reportChallengeOnBlock
            )
            for (fix in dayFixtures) {
                fixturesByUrl.putIfAbsent(fix.matchUrl, fix)
            }
        }
        val fixtures = fixturesByUrl.values.toList()
        if (fixtures.isEmpty()) return@coroutineScope emptyMap()

        val matchedPairs = ArrayList<Pair<SportEvent, LiveSoccerTvFixture>>()
        val result = ConcurrentHashMap<String, List<String>>()

        for (event in activeEvents) {
            val fixture = findBestFixtureMatch(event, fixtures) ?: continue
            matchedPairs.add(event to fixture)

            // Seed with cached detail channels or inline schedule channels right away
            val cachedDetail = matchChannelsCache[normalizeMatchUrl(fixture.matchUrl)]?.second.orEmpty()
            val seed = (cachedDetail + fixture.inlineChannels).distinct()
            if (seed.isNotEmpty()) {
                result[event.id] = seed
            }
        }

        if (result.isNotEmpty()) {
            onInlineChannelsReady(HashMap(result))
        }

        val usingSequentialWebView = allowWebViewFallback &&
            pageFetcher != null &&
            System.currentTimeMillis() < okHttpBlockedUntilMs
        val effectiveLimit = if (usingSequentialWebView) {
            minOf(maxDetailFetches, MAX_WEBVIEW_BATCH_FETCHES)
        } else {
            maxDetailFetches
        }

        val nearKickoffCutoffMs = nowEpochMs + NEAR_KICKOFF_WINDOW_MS
        val pinnedLower = prioritizedLeagues.mapTo(HashSet()) { it.trim().lowercase(Locale.US) }
        val favTeamsLower = favoriteTeams.mapTo(HashSet()) { it.trim().lowercase(Locale.US) }

        fun isFavoriteOrTop(ev: SportEvent): Boolean {
            val compLower = ev.competitionName.trim().lowercase(Locale.US)
            val isPinnedOrTop = compLower in pinnedLower || LeaguePriority.isTopLeague(ev.competitionName)
            val hasFavTeam = favTeamsLower.isNotEmpty() && listOfNotNull(
                ev.homeTeam?.name,
                ev.homeTeam?.shortName,
                ev.awayTeam?.name,
                ev.awayTeam?.shortName
            ).any { it.trim().lowercase(Locale.US) in favTeamsLower }
            return isPinnedOrTop || hasFavTeam
        }

        fun priorityBucket(ev: SportEvent): Int {
            val favOrTop = isFavoriteOrTop(ev)
            val nearKickoff = ev.startTimeUtc.toEpochMilli() <= nearKickoffCutoffMs
            return when {
                ev.status == EventStatus.LIVE && favOrTop -> 0
                ev.status == EventStatus.LIVE -> 1
                favOrTop && nearKickoff -> 2
                nearKickoff -> 3
                favOrTop -> 4
                else -> 5
            }
        }

        // Skip far-future (>2.5h) non-favorite matches during heavy sequential WebView syncs
        // to avoid burning battery/time upfront; on-demand lookup still resolves any match tapped.
        val filteredPairs = if (usingSequentialWebView) {
            matchedPairs.filter { (ev, _) -> priorityBucket(ev) <= 4 }
        } else {
            matchedPairs
        }

        val prioritized = filteredPairs
            .sortedWith(
                compareBy<Pair<SportEvent, LiveSoccerTvFixture>> { (ev, _) -> priorityBucket(ev) }
                    .thenBy { (ev, _) -> LeaguePriority.rankOf(ev.competitionName) }
                    .thenBy { (ev, _) -> ev.startTimeUtc }
            )
            .take(effectiveLimit)

        if (usingSequentialWebView) {
            // Sequential emission so UI updates progressively as each match page finishes
            for ((event, fixture) in prioritized) {
                val pageChannels = fetchMatchBroadcastChannels(
                    matchUrl = fixture.matchUrl,
                    forceRefresh = forceRefresh,
                    allowWebViewFallback = allowWebViewFallback,
                    reportChallengeOnBlock = reportChallengeOnBlock
                )
                val merged = (pageChannels + fixture.inlineChannels).distinct()
                if (merged.isNotEmpty()) {
                    result[event.id] = merged
                    onInlineChannelsReady(mapOf(event.id to merged))
                }
            }
        } else {
            prioritized.map { (event, fixture) ->
                async(Dispatchers.IO) {
                    val pageChannels = fetchMatchBroadcastChannels(
                        matchUrl = fixture.matchUrl,
                        forceRefresh = forceRefresh,
                        allowWebViewFallback = allowWebViewFallback,
                        reportChallengeOnBlock = reportChallengeOnBlock
                    )
                    val merged = (pageChannels + fixture.inlineChannels).distinct()
                    if (merged.isNotEmpty()) {
                        result[event.id] = merged
                        onInlineChannelsReady(mapOf(event.id to merged))
                    }
                }
            }.awaitAll()
        }

        withContext(Dispatchers.IO) { persistMatchChannelsCache() }
        HashMap(result)
    }

    /**
     * On-demand lookup for a single match (for example when the user opens a match outside the
     * initial batch cap in MatchPlayerScreen). Checks the match's UTC date first, then [date]
     * and UTC-1 day if needed.
     */
    suspend fun fetchCoverageForSingleEvent(
        event: SportEvent,
        date: LocalDate,
        allowWebViewFallback: Boolean = true,
        reportChallengeOnBlock: Boolean = true
    ): List<String> = withContext(Dispatchers.IO) {
        if (event.status == EventStatus.FINISHED || event.homeTeam == null || event.awayTeam == null) {
            return@withContext emptyList()
        }
        val utcDate = event.startTimeUtc.atZone(ZoneOffset.UTC).toLocalDate()
        val datesToTry = listOf(utcDate, date, utcDate.minusDays(1)).distinct()

        var matchedFixture: LiveSoccerTvFixture? = null
        for (candidateDate in datesToTry) {
            val fixtures = fetchDailySchedule(
                date = candidateDate,
                forceRefresh = false,
                allowWebViewFallback = allowWebViewFallback,
                reportChallengeOnBlock = reportChallengeOnBlock
            )
            val found = findBestFixtureMatch(event, fixtures)
            if (found != null) {
                matchedFixture = found
                break
            }
        }

        val fixture = matchedFixture ?: return@withContext emptyList()
        val pageChannels = fetchMatchBroadcastChannels(
            matchUrl = fixture.matchUrl,
            forceRefresh = false,
            allowWebViewFallback = allowWebViewFallback,
            reportChallengeOnBlock = reportChallengeOnBlock
        )
        (pageChannels + fixture.inlineChannels).distinct()
    }

    fun clearCache() {
        scheduleCache.clear()
        matchChannelsCache.clear()
        okHttpBlockedUntilMs = 0L
        runCatching { diskCacheFile?.delete() }
    }

    private fun fetchHtmlViaOkHttp(url: String): OkHttpFetchResult {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Referer", "$BASE_URL/")
            .build()

        return runCatching {
            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                val body = response.body?.string()
                val cfMitigated = response.header("cf-mitigated")?.equals("challenge", ignoreCase = true) == true
                val hasCfRay = !response.header("cf-ray").isNullOrBlank()
                when {
                    cfMitigated || code == 403 || code == 429 || code == 503 -> {
                        OkHttpFetchResult.Blocked(statusCode = code, html = body)
                    }
                    !response.isSuccessful -> {
                        if (hasCfRay || (!body.isNullOrBlank() && looksLikeCloudflareChallenge(body))) {
                            OkHttpFetchResult.Blocked(statusCode = code, html = body)
                        } else {
                            OkHttpFetchResult.NetworkError
                        }
                    }
                    body.isNullOrBlank() -> OkHttpFetchResult.NetworkError
                    looksLikeCloudflareChallenge(body) -> OkHttpFetchResult.Blocked(statusCode = code, html = body)
                    else -> OkHttpFetchResult.Success(body)
                }
            }
        }.getOrElse { OkHttpFetchResult.NetworkError }
    }

    companion object {
        private const val BASE_URL = "https://www.livesoccertv.com"
        private const val SCHEDULE_CACHE_TTL_MS = 24L * 60L * 60L * 1000L       // 24 hours (once per day)
        private const val MATCH_CHANNELS_CACHE_TTL_MS = 24L * 60L * 60L * 1000L // 24 hours (once per day)
        private const val OKHTTP_BLOCK_COOLDOWN_MS = 30 * 60 * 1000L            // 30 min
        private const val NEAR_KICKOFF_WINDOW_MS = 150 * 60 * 1000L             // 2.5 hours
        private const val MAX_CONCURRENT_MATCH_REQUESTS = 4
        private const val MAX_DETAIL_FETCHES_PER_SYNC = 45
        private const val MAX_WEBVIEW_BATCH_FETCHES = 12

        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val trRegex = Regex("""<tr\b[^>]*>(.*?)</tr>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val tdRegex = Regex("""<td\b[^>]*>(.*?)</td>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val matchAnchorRegex = Regex(
            """<a\b[^>]*href=["']((?:https?://(?:www\.)?livesoccertv\.com)?/match/[^"'#?]+)["'][^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val titleAttrRegex = Regex("""title=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val channelAnchorRegex = Regex(
            """<a\b[^>]*href=["'](?:https?://(?:www\.)?livesoccertv\.com)?/channels?/[^"'#?]+["'][^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val bChannelSpanRegex = Regex(
            """<(?:span|div|td)\b[^>]*class=["'][^"']*\bb_channel\b[^"']*["'][^>]*>(.*?)</(?:span|div|td)>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val intlTableRegex = Regex(
            """<table\b[^>]*id=["'](?:wc_table|intl|intl_channels|channels_table)[^"']*["'][^>]*>(.*?)</table>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val anchorOrSpanTextRegex = Regex(
            """<(?:a|span)\b[^>]*>(.*?)</(?:a|span)>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val htmlTagRegex = Regex("""<[^>]+>""")
        private val whitespaceRegex = Regex("""\s+""")
        private val nonAlphaNumRegex = Regex("""[^a-z0-9\s]""")
        private val combiningMarksRegex = Regex("""\p{InCombiningDiacriticalMarks}+""")
        private val vsSplitRegex = Regex("""\s+(?:vs\.?|v\.?)\s+""", RegexOption.IGNORE_CASE)
        private val dashSplitRegex = Regex("""\s+[–—-]\s+""")

        private val nonVideoChannelKeywords = listOf(
            "radio", "audio", "siriusxm", "talksport", "live text", "live blog",
            "bet365", "1xbet", "betway", "unibet", "bwin", "william hill", "paddy power"
        )

        fun looksLikeCloudflareChallenge(html: String): Boolean {
            if (html.length < 120) return true
            val head = html.take(8192).lowercase(Locale.US)
            // If actual LiveSoccerTV fixture/channel markup is already present, it is not a challenge
            if (html.contains("/match/", ignoreCase = true) ||
                html.contains("/channels/", ignoreCase = true) ||
                html.contains("b_channel", ignoreCase = true) ||
                html.contains("id=\"wc_table\"", ignoreCase = true)
            ) {
                return false
            }
            return head.contains("<title>just a moment") ||
                head.contains("just a moment...</title>") ||
                head.contains("attention required! | cloudflare") ||
                head.contains("cf-browser-verification") ||
                head.contains("challenge-platform") ||
                head.contains("cf-turnstile") ||
                head.contains("__cf_chl") ||
                head.contains("challenges.cloudflare.com") ||
                head.contains("verify you are human") ||
                head.contains("performing security verification") ||
                head.contains("checking your browser before accessing") ||
                head.contains("enable javascript and cookies to continue") ||
                head.contains("sorry, you have been blocked") ||
                head.contains("error 1020") ||
                (head.contains("access denied") && head.contains("cloudflare"))
        }

        private val clubNoiseTokens = setOf(
            "fc", "cf", "sc", "ac", "afc", "cfc", "cd", "rc", "rcd", "sv", "as", "ss", "ssc",
            "fk", "nk", "sk", "bk", "ud", "sd", "rb", "vfl", "vfb", "tsv", "fsv", "bsc", "bv",
            "club", "deportivo", "calcio", "if", "ik", "ogc", "osc", "aj", "us", "ca", "ec",
            "de", "la", "el", "los", "las", "del", "da", "do", "al", "st", "saint"
        )

        // Canonical football club synonym groups for reliable cross-site matching (ESPN <-> LiveSoccerTV)
        private val teamAliases: Map<String, String> = mapOf(
            "man city" to "manchester city",
            "man utd" to "manchester united",
            "man united" to "manchester united",
            "spurs" to "tottenham hotspur",
            "tottenham" to "tottenham hotspur",
            "wolves" to "wolverhampton wanderers",
            "wolverhampton" to "wolverhampton wanderers",
            "nottm forest" to "nottingham forest",
            "nott m forest" to "nottingham forest",
            "brighton" to "brighton and hove albion",
            "brighton hove albion" to "brighton and hove albion",
            "west ham" to "west ham united",
            "newcastle" to "newcastle united",
            "leicester" to "leicester city",
            "ipswich" to "ipswich town",
            "sheffield utd" to "sheffield united",
            "leeds" to "leeds united",
            "bournemouth" to "afc bournemouth",
            "psg" to "paris saint germain",
            "paris sg" to "paris saint germain",
            "inter" to "inter milan",
            "internazionale" to "inter milan",
            "fc internazionale milano" to "inter milan",
            "ac milan" to "milan",
            "atletico" to "atletico madrid",
            "atletico de madrid" to "atletico madrid",
            "athletic club" to "athletic bilbao",
            "athletic" to "athletic bilbao",
            "real sociedad" to "real sociedad",
            "betis" to "real betis",
            "celta" to "celta vigo",
            "barca" to "barcelona",
            "fc barcelona" to "barcelona",
            "bayern" to "bayern munich",
            "bayern munchen" to "bayern munich",
            "fc bayern munchen" to "bayern munich",
            "dortmund" to "borussia dortmund",
            "bvb" to "borussia dortmund",
            "gladbach" to "borussia monchengladbach",
            "m gladbach" to "borussia monchengladbach",
            "leverkusen" to "bayer leverkusen",
            "bayer 04 leverkusen" to "bayer leverkusen",
            "leipzig" to "rb leipzig",
            "frankfurt" to "eintracht frankfurt",
            "sporting cp" to "sporting lisbon",
            "sporting" to "sporting lisbon",
            "porto" to "fc porto",
            "benfica" to "sl benfica",
            "ajax" to "afc ajax",
            "psv" to "psv eindhoven",
            "feyenoord" to "feyenoord rotterdam",
            "galatasaray" to "galatasaray sk",
            "fenerbahce" to "fenerbahce sk",
            "besiktas" to "besiktas jk",
            "olympiakos" to "olympiacos",
            "crvena zvezda" to "red star belgrade",
            "qarabag" to "qarabag fk",
            "kobenhavn" to "fc copenhagen",
            "copenhagen" to "fc copenhagen"
        )

        /**
         * Parses a LiveSoccerTV schedule HTML document into a list of [LiveSoccerTvFixture] items.
         * Supports both `<tr>` table-based rows (with inline channels) and direct `/match/` anchor scanning.
         */
        fun parseScheduleHtml(html: String): List<LiveSoccerTvFixture> {
            val byUrl = LinkedHashMap<String, LiveSoccerTvFixture>()

            // Pass 1: Row-by-row parsing preserves inline channels listed on the schedule row itself
            trRegex.findAll(html).forEach { rowMatch ->
                val rowHtml = rowMatch.groupValues[1]
                val anchorMatch = matchAnchorRegex.find(rowHtml) ?: return@forEach
                val rawHref = anchorMatch.groupValues[1]
                val matchUrl = normalizeMatchUrl(rawHref)
                val fullTag = anchorMatch.value
                val innerText = cleanHtmlText(anchorMatch.groupValues[2])
                val titleAttr = titleAttrRegex.find(fullTag)?.groupValues?.getOrNull(1)?.let(::decodeHtmlEntities)

                val (home, away) = extractTeams(innerText, titleAttr, rawHref) ?: return@forEach
                val inlineChannels = extractChannelsFromFragment(rowHtml)

                val existing = byUrl[matchUrl]
                byUrl[matchUrl] = if (existing != null) {
                    existing.copy(inlineChannels = (existing.inlineChannels + inlineChannels).distinct())
                } else {
                    LiveSoccerTvFixture(
                        matchUrl = matchUrl,
                        homeName = home,
                        awayName = away,
                        inlineChannels = inlineChannels
                    )
                }
            }

            // Pass 2: Catch any `/match/` links rendered outside `<tr>` blocks (e.g. mobile card layouts)
            matchAnchorRegex.findAll(html).forEach { anchorMatch ->
                val rawHref = anchorMatch.groupValues[1]
                val matchUrl = normalizeMatchUrl(rawHref)
                if (matchUrl in byUrl) return@forEach
                val fullTag = anchorMatch.value
                val innerText = cleanHtmlText(anchorMatch.groupValues[2])
                val titleAttr = titleAttrRegex.find(fullTag)?.groupValues?.getOrNull(1)?.let(::decodeHtmlEntities)
                val (home, away) = extractTeams(innerText, titleAttr, rawHref) ?: return@forEach
                byUrl[matchUrl] = LiveSoccerTvFixture(
                    matchUrl = matchUrl,
                    homeName = home,
                    awayName = away,
                    inlineChannels = emptyList()
                )
            }

            return byUrl.values.toList()
        }

        /**
         * Parses a LiveSoccerTV match page HTML document and extracts all international TV & streaming
         * broadcast channel names, excluding audio-only radio and betting listings.
         */
        fun parseMatchPageChannelsHtml(html: String): List<String> {
            return extractChannelsFromFragment(html)
        }

        /**
         * Finds the best-matching [LiveSoccerTvFixture] for an ESPN [SportEvent].
         * Requires BOTH teams to pass similarity matching so unrelated fixtures never collide.
         */
        fun findBestFixtureMatch(
            event: SportEvent,
            fixtures: List<LiveSoccerTvFixture>
        ): LiveSoccerTvFixture? {
            val home = event.homeTeam ?: return null
            val away = event.awayTeam ?: return null
            if (fixtures.isEmpty()) return null

            val eventHomeCandidates = teamVariants(home.name, home.shortName)
            val eventAwayCandidates = teamVariants(away.name, away.shortName)

            var bestFixture: LiveSoccerTvFixture? = null
            var bestScore = 0

            for (fixture in fixtures) {
                val fixHome = teamVariants(fixture.homeName, null)
                val fixAway = teamVariants(fixture.awayName, null)

                val directHome = teamSimilarity(eventHomeCandidates, fixHome)
                val directAway = teamSimilarity(eventAwayCandidates, fixAway)
                val directScore = if (directHome >= MIN_TEAM_SCORE && directAway >= MIN_TEAM_SCORE) {
                    directHome + directAway + 10 // slight bonus for same home/away orientation
                } else {
                    0
                }

                val swappedHome = teamSimilarity(eventHomeCandidates, fixAway)
                val swappedAway = teamSimilarity(eventAwayCandidates, fixHome)
                val swappedScore = if (swappedHome >= MIN_TEAM_SCORE && swappedAway >= MIN_TEAM_SCORE) {
                    swappedHome + swappedAway
                } else {
                    0
                }

                val total = maxOf(directScore, swappedScore)
                if (total > bestScore) {
                    bestScore = total
                    bestFixture = fixture
                }
            }

            return bestFixture
        }

        private const val MIN_TEAM_SCORE = 60

        private fun extractChannelsFromFragment(html: String): List<String> {
            val channels = LinkedHashSet<String>()

            channelAnchorRegex.findAll(html).forEach { match ->
                val rawName = cleanHtmlText(match.groupValues[1])
                cleanChannelLabel(rawName)?.let { channels.add(it) }
            }

            bChannelSpanRegex.findAll(html).forEach { match ->
                val rawName = cleanHtmlText(match.groupValues[1])
                rawName.split(",").forEach { part ->
                    cleanChannelLabel(part)?.let { channels.add(it) }
                }
            }

            // Also scan international coverage tables (#wc_table, #intl, #intl_channels, #channels_table)
            // in case rendered rows list channels in plain <a>/<span> tags without /channels/ hrefs.
            intlTableRegex.findAll(html).forEach { tableMatch ->
                val tableBody = tableMatch.groupValues[1]
                trRegex.findAll(tableBody).forEach { rowMatch ->
                    val cells = tdRegex.findAll(rowMatch.groupValues[1]).map { it.groupValues[1] }.toList()
                    val channelCell = cells.getOrNull(1) ?: return@forEach
                    var foundStructured = false
                    anchorOrSpanTextRegex.findAll(channelCell).forEach { itemMatch ->
                        val rawName = cleanHtmlText(itemMatch.groupValues[1])
                        if (rawName.isNotEmpty()) {
                            foundStructured = true
                            rawName.split(",").forEach { part ->
                                cleanChannelLabel(part)?.let { channels.add(it) }
                            }
                        }
                    }
                    if (!foundStructured) {
                        cleanHtmlText(channelCell).split(",").forEach { part ->
                            cleanChannelLabel(part)?.let { channels.add(it) }
                        }
                    }
                }
            }

            return channels.toList()
        }

        private fun cleanChannelLabel(raw: String): String? {
            val cleaned = raw
                .replace(Regex("""\s*\((?:replay|delayed|geo-restricted|app|web|ott)\)\s*""", RegexOption.IGNORE_CASE), " ")
                .replace(whitespaceRegex, " ")
                .trim()
            if (cleaned.length < 2 || cleaned.length > 64) return null
            val lower = cleaned.lowercase()
            if (nonVideoChannelKeywords.any { lower.contains(it) }) return null
            // Ignore navigation/footer text accidentally matched under /channels/
            if (lower in setOf("channels", "all channels", "tv channels", "more", "view all", "schedule", "live")) {
                return null
            }
            return cleaned
        }

        private fun extractTeams(
            innerText: String,
            titleAttr: String?,
            rawHref: String
        ): Pair<String, String>? {
            // 1) Try visible anchor text (e.g. "Arsenal vs Chelsea")
            splitMatchTitle(innerText)?.let { return it }
            // 2) Try anchor title attribute
            titleAttr?.let { splitMatchTitle(it) }?.let { return it }
            // 3) Fallback to URL slug (e.g. /match/502145/arsenal-vs-chelsea/)
            val slug = rawHref.trimEnd('/').substringAfterLast('/').trim()
            val vsIdx = slug.indexOf("-vs-", ignoreCase = true)
            if (vsIdx > 0 && vsIdx + 4 < slug.length) {
                val home = slug.substring(0, vsIdx).replace('-', ' ').trim()
                val away = slug.substring(vsIdx + 4).replace('-', ' ').trim()
                if (home.length >= 2 && away.length >= 2) {
                    return home to away
                }
            }
            return null
        }

        private fun splitMatchTitle(raw: String): Pair<String, String>? {
            val cleaned = raw.trim()
            if (cleaned.length < 5) return null
            val byVs = vsSplitRegex.split(cleaned, limit = 2)
            if (byVs.size == 2) {
                val h = byVs[0].trim()
                val a = byVs[1].trim()
                if (h.length >= 2 && a.length >= 2) return h to a
            }
            val byDash = dashSplitRegex.split(cleaned, limit = 2)
            if (byDash.size == 2) {
                val h = byDash[0].trim()
                val a = byDash[1].trim()
                if (h.length >= 2 && a.length >= 2) return h to a
            }
            return null
        }

        private fun normalizeMatchUrl(rawHref: String): String {
            val trimmed = rawHref.trim()
            return when {
                trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
                trimmed.startsWith("/") -> "$BASE_URL$trimmed"
                else -> "$BASE_URL/$trimmed"
            }
        }

        private fun cleanHtmlText(fragment: String): String {
            val noTags = htmlTagRegex.replace(fragment, " ")
            return decodeHtmlEntities(noTags).replace(whitespaceRegex, " ").trim()
        }

        private fun decodeHtmlEntities(raw: String): String = raw
            .replace("&amp;", "&")
            .replace("&#038;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#039;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&ndash;", "-")
            .replace("&mdash;", "-")
            .replace("&lt;", "<")
            .replace("&gt;", ">")

        private fun normalizeTeam(raw: String): String {
            val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
            val ascii = combiningMarksRegex.replace(decomposed, "")
            return ascii
                .lowercase()
                .replace("&", " and ")
                .replace(nonAlphaNumRegex, " ")
                .replace(whitespaceRegex, " ")
                .trim()
        }

        private fun teamVariants(name: String, shortName: String?): List<String> {
            val out = LinkedHashSet<String>()
            fun addAllForms(raw: String) {
                val norm = normalizeTeam(raw)
                if (norm.length < 2) return
                out.add(norm)
                teamAliases[norm]?.let { out.add(it) }
                val stripped = norm.split(' ')
                    .filter { it.isNotEmpty() && it !in clubNoiseTokens }
                    .joinToString(" ")
                if (stripped.length >= 3) {
                    out.add(stripped)
                    teamAliases[stripped]?.let { out.add(it) }
                }
            }
            addAllForms(name)
            if (!shortName.isNullOrBlank()) {
                addAllForms(shortName)
            }
            return out.toList()
        }

        private fun teamSimilarity(aVariants: List<String>, bVariants: List<String>): Int {
            var best = 0
            for (a in aVariants) {
                for (b in bVariants) {
                    if (a == b) return 100
                    if (a.length >= 4 && b.length >= 4) {
                        if (isWholeWordContained(a, b) || isWholeWordContained(b, a)) {
                            best = maxOf(best, 85)
                            continue
                        }
                    }
                    val aTokens = a.split(' ').filter { it.length >= 3 && it !in clubNoiseTokens }.toSet()
                    val bTokens = b.split(' ').filter { it.length >= 3 && it !in clubNoiseTokens }.toSet()
                    if (aTokens.isNotEmpty() && bTokens.isNotEmpty()) {
                        val common = aTokens.intersect(bTokens)
                        if (common.isNotEmpty()) {
                            val ratio = (2.0 * common.size) / (aTokens.size + bTokens.size)
                            val score = when {
                                common.size == minOf(aTokens.size, bTokens.size) && common.any { it.length >= 4 } -> 80
                                ratio >= 0.66 -> 72
                                common.any { it.length >= 5 } && (aTokens.size == 1 || bTokens.size == 1) -> 65
                                else -> 0
                            }
                            best = maxOf(best, score)
                        }
                    }
                }
            }
            return best
        }

        private fun isWholeWordContained(haystack: String, needle: String): Boolean {
            if (needle.length > haystack.length) return false
            var idx = haystack.indexOf(needle)
            while (idx != -1) {
                val leftOk = idx == 0 || haystack[idx - 1] == ' '
                val end = idx + needle.length
                val rightOk = end == haystack.length || haystack[end] == ' '
                if (leftOk && rightOk) return true
                idx = haystack.indexOf(needle, idx + 1)
            }
            return false
        }
    }
}

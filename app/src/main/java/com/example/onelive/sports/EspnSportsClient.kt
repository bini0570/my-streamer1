package com.example.onelive.sports

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class EspnSportsClient(
    context: Context,
    private val httpClient: OkHttpClient
) {
    private val cacheDir = File(context.applicationContext.cacheDir, "onelive_cache").apply { mkdirs() }
    private val leagueCacheFile = File(cacheDir, "world_leagues.json")
    private val esDateFmt = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)

    private val priorityLeagues = listOf(
        "eng.1" to "Premier League",
        "uefa.champions" to "UEFA Champions League",
        "esp.1" to "La Liga",
        "ita.1" to "Serie A",
        "ger.1" to "Bundesliga",
        "fra.1" to "Ligue 1",
        "uefa.europa" to "UEFA Europa League",
        "usa.1" to "MLS"
    )

    suspend fun fetchMatchesFeed(): MatchesFeed = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val todayDate = LocalDate.now(zone)
        val yesterdayDate = todayDate.minusDays(1)
        val tomorrowDate = todayDate.plusDays(1)

        coroutineScope {
            val todayDef = async { fetchDayEndpoints(todayDate) }
            val tomorrowDef = async { fetchDayEndpoints(tomorrowDate) }
            val yesterdayDef = async { fetchDayEndpoints(yesterdayDate) }
            val nbaDef = async { fetchScoreboard("basketball/nba", todayDate, "NBA") }

            val todayRaw = (todayDef.await() + nbaDef.await()).distinctBy { it.id }
            val tomorrowRaw = tomorrowDef.await().distinctBy { it.id }
            val yesterdayRaw = yesterdayDef.await().distinctBy { it.id }

            val allLive = (todayRaw + yesterdayRaw)
                .distinctBy { it.id }
                .filter { it.status == MatchStatus.LIVE }
                .sortedWith(compareBy<LiveMatch> { leagueWeight(it.leagueName) }.thenBy { it.startEpochMs })

            val sortedToday = todayRaw.sortedWith(
                compareBy<LiveMatch> {
                    when (it.status) {
                        MatchStatus.LIVE -> 0
                        MatchStatus.UPCOMING -> 1
                        MatchStatus.FINISHED -> 2
                    }
                }.thenBy { leagueWeight(it.leagueName) }.thenBy { it.startEpochMs }
            )

            val sortedTomorrow = tomorrowRaw.sortedWith(
                compareBy<LiveMatch> { leagueWeight(it.leagueName) }.thenBy { it.startEpochMs }
            )
            val sortedYesterday = yesterdayRaw.sortedWith(
                compareBy<LiveMatch> { leagueWeight(it.leagueName) }.thenByDescending { it.startEpochMs }
            )

            val failedAll = sortedToday.isEmpty() && sortedTomorrow.isEmpty() && sortedYesterday.isEmpty()
            MatchesFeed(
                liveNow = allLive,
                today = sortedToday,
                tomorrow = sortedTomorrow,
                yesterday = sortedYesterday,
                isLoading = false,
                error = if (failedAll) "Could not reach live sports feed" else null,
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    private suspend fun fetchDayEndpoints(date: LocalDate): List<LiveMatch> = coroutineScope {
        val paths = listOf(
            "soccer/all" to null,
            "soccer/eng.1" to "Premier League",
            "soccer/esp.1" to "La Liga",
            "soccer/ita.1" to "Serie A",
            "soccer/ger.1" to "Bundesliga",
            "soccer/fra.1" to "Ligue 1",
            "soccer/uefa.champions" to "UEFA Champions League",
            "soccer/uefa.europa" to "UEFA Europa League"
        )
        paths.map { (path, label) ->
            async { fetchScoreboard(path, date, label) }
        }.awaitAll().flatten()
    }

    private fun fetchScoreboard(sportPath: String, date: LocalDate, fallbackLeagueName: String?): List<LiveMatch> {
        val dateStr = date.format(esDateFmt)
        val slug = sportPath.substringAfter('/')
        val url = "https://site.api.espn.com/apis/site/v2/sports/$sportPath/scoreboard?dates=$dateStr&limit=250"
        val body = getText(url) ?: return emptyList()
        return parseScoreboardJson(body, slug, fallbackLeagueName)
    }

    internal fun parseScoreboardJson(
        rawJson: String,
        slugFallback: String,
        fallbackLeagueName: String?
    ): List<LiveMatch> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val defaultLeagueName = root.optJSONArray("leagues")
            ?.optJSONObject(0)
            ?.optString("name")
            ?.takeIf { it.isNotBlank() }
            ?: fallbackLeagueName
            ?: "Football"

        val events = root.optJSONArray("events") ?: return emptyList()
        val out = ArrayList<LiveMatch>(events.length())
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val id = ev.optString("id").ifBlank { continue }
            val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val competitors = comp.optJSONArray("competitors") ?: continue
            if (competitors.length() < 2) continue

            var homeObj = competitors.optJSONObject(0)
            var awayObj = competitors.optJSONObject(1)
            for (c in 0 until competitors.length()) {
                val item = competitors.optJSONObject(c) ?: continue
                when (item.optString("homeAway")) {
                    "home" -> homeObj = item
                    "away" -> awayObj = item
                }
            }
            if (homeObj == null || awayObj == null) continue

            val statusType = comp.optJSONObject("status")?.optJSONObject("type")
                ?: ev.optJSONObject("status")?.optJSONObject("type")
            val stateStr = statusType?.optString("state").orEmpty().lowercase(Locale.US)
            val status = when (stateStr) {
                "in" -> MatchStatus.LIVE
                "post" -> MatchStatus.FINISHED
                else -> MatchStatus.UPCOMING
            }
            val clock = statusType?.optString("shortDetail")
                ?.takeIf { it.isNotBlank() }
                ?: statusType?.optString("detail").orEmpty()

            val startMs = runCatching {
                Instant.parse(ev.optString("date")).toEpochMilli()
            }.getOrDefault(0L)

            val leagueName = comp.optJSONObject("league")?.optString("name")?.takeIf { it.isNotBlank() }
                ?: ev.optString("leagueName").takeIf { it.isNotBlank() }
                ?: defaultLeagueName

            val leagueSlug = comp.optJSONObject("league")?.optString("slug")
                ?.takeIf { it.isNotBlank() }
                ?: slugFallback

            out += LiveMatch(
                id = id,
                leagueSlug = leagueSlug,
                leagueName = leagueName,
                status = status,
                statusClock = clock,
                startEpochMs = startMs,
                home = parseTeam(homeObj, status != MatchStatus.UPCOMING),
                away = parseTeam(awayObj, status != MatchStatus.UPCOMING),
                broadcastNames = extractBroadcasts(comp),
                venue = comp.optJSONObject("venue")?.optString("fullName")?.takeIf { it.isNotBlank() }
            )
        }
        return out
    }

    suspend fun fetchMatchSummary(match: LiveMatch): MatchCenterData? = withContext(Dispatchers.IO) {
        val sportPath = if (match.leagueSlug.equals("nba", ignoreCase = true)) {
            "basketball/nba"
        } else {
            val slug = match.leagueSlug.takeIf { it.isNotBlank() && it != "all" } ?: "eng.1"
            "soccer/$slug"
        }
        val url = "https://site.api.espn.com/apis/site/v2/sports/$sportPath/summary?event=${match.id}"
        val raw = getText(url) ?: return@withContext null
        parseMatchSummaryJson(raw, match)
    }

    internal fun parseMatchSummaryJson(rawJson: String, match: LiveMatch): MatchCenterData? {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val headerComp = root.optJSONObject("header")?.optJSONArray("competitions")?.optJSONObject(0)

        val stadium = root.optJSONObject("gameInfo")?.optJSONObject("venue")?.optString("fullName")
            ?.takeIf { it.isNotBlank() }
            ?: match.venue

        val broadcasts = LinkedHashSet<String>(match.broadcastNames)
        root.optJSONArray("broadcasts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                item.optJSONObject("media")?.optString("shortName")?.takeIf { it.isNotBlank() }?.let(broadcasts::add)
                item.optString("name").takeIf { it.isNotBlank() }?.let(broadcasts::add)
            }
        }

        // Parse Team Statistics from verified boxscore.teams[*].statistics
        val stats = ArrayList<MatchStatRow>()
        val boxTeams = root.optJSONObject("boxscore")?.optJSONArray("teams")
        if (boxTeams != null && boxTeams.length() >= 2) {
            val teamA = boxTeams.optJSONObject(0)
            val teamB = boxTeams.optJSONObject(1)
            val aHome = teamA?.optString("homeAway") == "home"
            val homeStatsArr = (if (aHome) teamA else teamB)?.optJSONArray("statistics")
            val awayStatsArr = (if (aHome) teamB else teamA)?.optJSONArray("statistics")
            if (homeStatsArr != null && awayStatsArr != null) {
                val wanted = listOf(
                    "possessionPct" to "Possession %",
                    "totalShots" to "Total Shots",
                    "shotsOnTarget" to "Shots on Target",
                    "wonCorners" to "Corners",
                    "foulsCommitted" to "Fouls",
                    "offsides" to "Offsides",
                    "saves" to "Saves",
                    "yellowCards" to "Yellow Cards",
                    "redCards" to "Red Cards"
                )
                val homeMap = HashMap<String, Pair<String, Double>>()
                val awayMap = HashMap<String, Pair<String, Double>>()
                for (i in 0 until homeStatsArr.length()) {
                    val s = homeStatsArr.optJSONObject(i) ?: continue
                    val k = s.optString("name")
                    val dv = s.optString("displayValue", "0")
                    val num = dv.replace("%", "").toDoubleOrNull() ?: 0.0
                    homeMap[k] = dv to num
                }
                for (i in 0 until awayStatsArr.length()) {
                    val s = awayStatsArr.optJSONObject(i) ?: continue
                    val k = s.optString("name")
                    val dv = s.optString("displayValue", "0")
                    val num = dv.replace("%", "").toDoubleOrNull() ?: 0.0
                    awayMap[k] = dv to num
                }
                for ((key, label) in wanted) {
                    val h = homeMap[key] ?: continue
                    val a = awayMap[key] ?: continue
                    val sum = h.second + a.second
                    val ratio = if (sum > 0.0) (h.second / sum).toFloat() else 0.5f
                    stats += MatchStatRow(label, h.first, a.first, ratio)
                }
            }
        }

        // Parse Key Events from verified header.competitions[0].details
        val events = ArrayList<MatchEventDetail>()
        val details = headerComp?.optJSONArray("details")
        if (details != null) {
            for (i in 0 until details.length()) {
                val d = details.optJSONObject(i) ?: continue
                val clock = d.optJSONObject("clock")?.optString("displayValue").orEmpty()
                val isHome = d.optJSONObject("team")?.optString("id") == match.home.id
                val isGoal = d.optBoolean("scoringPlay", false)
                val isRed = d.optBoolean("redCard", false)
                val penalty = d.optBoolean("penaltyKick", false)
                val ownGoal = d.optBoolean("ownGoal", false)
                val player = d.optJSONArray("participants")?.optJSONObject(0)
                    ?.optJSONObject("athlete")?.optString("displayName")
                    ?.takeIf { it.isNotBlank() }
                    ?: "Event"
                val tag = when {
                    ownGoal -> " (OG)"
                    penalty -> " (P)"
                    isRed -> " · Red Card"
                    isGoal -> " · Goal"
                    else -> ""
                }
                events += MatchEventDetail(
                    clock = clock.ifBlank { "-" },
                    title = "$player$tag",
                    isHome = isHome,
                    isGoal = isGoal,
                    isRedCard = isRed
                )
            }
        }

        // Parse Rosters from verified rosters[*].roster
        val homeLineup = ArrayList<LineupPlayer>()
        val awayLineup = ArrayList<LineupPlayer>()
        val rosters = root.optJSONArray("rosters")
        if (rosters != null) {
            for (r in 0 until rosters.length()) {
                val side = rosters.optJSONObject(r) ?: continue
                val isHome = side.optString("homeAway").equals("home", ignoreCase = true)
                val players = side.optJSONArray("roster") ?: continue
                val target = if (isHome) homeLineup else awayLineup
                for (p in 0 until players.length()) {
                    val pl = players.optJSONObject(p) ?: continue
                    val name = pl.optJSONObject("athlete")?.optString("displayName")
                        ?.takeIf { it.isNotBlank() } ?: continue
                    target += LineupPlayer(
                        name = name,
                        jersey = pl.optString("jersey", "-"),
                        position = pl.optJSONObject("position")?.optString("abbreviation").orEmpty(),
                        starter = pl.optBoolean("starter", false),
                        subbedIn = pl.optBoolean("subbedIn", false),
                        subbedOut = pl.optBoolean("subbedOut", false)
                    )
                }
            }
        }

        return MatchCenterData(
            matchId = match.id,
            stadium = stadium,
            broadcasts = broadcasts.toList(),
            stats = stats,
            events = events,
            homeLineup = homeLineup.sortedByDescending { it.starter },
            awayLineup = awayLineup.sortedByDescending { it.starter }
        )
    }

    private fun parseTeam(obj: JSONObject, showScore: Boolean): TeamSide {
        val team = obj.optJSONObject("team") ?: JSONObject()
        val name = team.optString("shortDisplayName")
            .takeIf { it.isNotBlank() }
            ?: team.optString("displayName").ifBlank { team.optString("name", "Team") }
        val shortName = team.optString("abbreviation").ifBlank { name.take(3).uppercase(Locale.US) }
        val score = if (showScore) obj.optString("score").ifBlank { "0" } else ""
        val logo = team.optString("logo").takeIf { it.isNotBlank() }
            ?: team.optJSONArray("logos")?.optJSONObject(0)?.optString("href")?.takeIf { it.isNotBlank() }
        return TeamSide(
            id = team.optString("id", name),
            name = name,
            shortName = shortName,
            score = score,
            logoUrl = logo
        )
    }

    private fun extractBroadcasts(comp: JSONObject): List<String> {
        val list = LinkedHashSet<String>()
        val broadcasts = comp.optJSONArray("broadcasts") ?: return emptyList()
        for (i in 0 until broadcasts.length()) {
            val b = broadcasts.optJSONObject(i) ?: continue
            val names = b.optJSONArray("names")
            if (names != null) {
                for (j in 0 until names.length()) {
                    names.optString(j).trim().takeIf { it.isNotEmpty() }?.let(list::add)
                }
            }
            b.optString("name").trim().takeIf { it.isNotEmpty() }?.let(list::add)
            b.optJSONObject("media")?.optString("shortName")?.trim()?.takeIf { it.isNotEmpty() }?.let(list::add)
        }
        return list.toList()
    }

    suspend fun fetchWorldLeagues(): List<LeagueItem> = withContext(Dispatchers.IO) {
        val cacheFresh = leagueCacheFile.exists() &&
            (System.currentTimeMillis() - leagueCacheFile.lastModified() < 24 * 3600 * 1000L)

        val raw = if (cacheFresh) {
            runCatching { leagueCacheFile.readText() }.getOrNull()
        } else {
            val fetched = getText("https://site.api.espn.com/apis/site/v2/sports/soccer/leagues?limit=200")
            if (fetched != null) {
                runCatching { leagueCacheFile.writeText(fetched) }
                fetched
            } else if (leagueCacheFile.exists()) {
                runCatching { leagueCacheFile.readText() }.getOrNull()
            } else {
                null
            }
        }

        val parsed = if (raw != null) parseLeaguesJson(raw) else emptyList()
        val combined = if (parsed.isNotEmpty()) parsed else {
            priorityLeagues.map { (slug, name) ->
                LeagueItem(
                    slug = slug,
                    name = name,
                    country = countryForSlug(slug),
                    region = regionForSlug(slug),
                    logoUrl = "https://a.espncdn.com/i/leaguelogos/soccer/500/${slugCode(slug)}.png"
                )
            }
        }
        combined.sortedWith(compareBy<LeagueItem> { leagueWeight(it.name) }.thenBy { it.name })
    }

    private fun parseLeaguesJson(raw: String): List<LeagueItem> {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        val sportsArr = root.optJSONArray("sports") ?: JSONArray()
        val leaguesArr = if (sportsArr.length() > 0) {
            sportsArr.optJSONObject(0)?.optJSONArray("leagues") ?: JSONArray()
        } else {
            root.optJSONArray("leagues") ?: JSONArray()
        }

        val list = ArrayList<LeagueItem>(leaguesArr.length())
        for (i in 0 until leaguesArr.length()) {
            val item = leaguesArr.optJSONObject(i) ?: continue
            val slug = item.optString("slug").takeIf { it.isNotBlank() } ?: continue
            val name = item.optString("name").takeIf { it.isNotBlank() } ?: continue
            val logo = item.optJSONArray("logos")?.optJSONObject(0)?.optString("href")?.takeIf { it.isNotBlank() }
            list += LeagueItem(
                slug = slug,
                name = name,
                country = countryForSlug(slug),
                region = regionForSlug(slug),
                logoUrl = logo
            )
        }
        return list.distinctBy { it.slug }
    }

    suspend fun fetchStandings(leagueSlug: String): List<StandingRow> = withContext(Dispatchers.IO) {
        val url = "https://site.api.espn.com/apis/v2/sports/soccer/$leagueSlug/standings"
        val raw = getText(url) ?: return@withContext emptyList()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return@withContext emptyList()
        val children = root.optJSONArray("children")
        val standingsNode = children?.optJSONObject(0)?.optJSONObject("standings")
            ?: root.optJSONObject("standings")
            ?: return@withContext emptyList()
        val entries = standingsNode.optJSONArray("entries") ?: return@withContext emptyList()

        val rows = ArrayList<StandingRow>(entries.length())
        for (i in 0 until entries.length()) {
            val e = entries.optJSONObject(i) ?: continue
            val team = e.optJSONObject("team") ?: continue
            val stats = e.optJSONArray("stats") ?: JSONArray()
            var gp = 0
            var w = 0
            var d = 0
            var l = 0
            var gd = 0
            var pts = 0
            var rank = i + 1
            for (s in 0 until stats.length()) {
                val st = stats.optJSONObject(s) ?: continue
                when (st.optString("name")) {
                    "gamesPlayed" -> gp = st.optDouble("value", 0.0).toInt()
                    "wins" -> w = st.optDouble("value", 0.0).toInt()
                    "ties" -> d = st.optDouble("value", 0.0).toInt()
                    "losses" -> l = st.optDouble("value", 0.0).toInt()
                    "pointDifferential" -> gd = st.optDouble("value", 0.0).toInt()
                    "points" -> pts = st.optDouble("value", 0.0).toInt()
                    "rank" -> rank = st.optDouble("value", rank.toDouble()).toInt()
                }
            }
            rows += StandingRow(
                rank = rank,
                teamName = team.optString("shortDisplayName").ifBlank { team.optString("displayName", "Team") },
                teamLogoUrl = team.optJSONArray("logos")?.optJSONObject(0)?.optString("href")?.takeIf { it.isNotBlank() },
                played = gp,
                wins = w,
                draws = d,
                losses = l,
                goalDiff = gd,
                points = pts
            )
        }
        rows.sortedBy { it.rank }
    }

    private fun getText(url: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "OneLive/1.0 (Android)")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        }.getOrNull()
    }

    private fun leagueWeight(name: String): Int {
        val lower = name.lowercase(Locale.US)
        return when {
            lower.contains("champions league") && lower.contains("uefa") -> 0
            lower == "premier league" || lower.contains("english premier") -> 1
            lower.contains("la liga") || lower == "laliga" -> 2
            lower == "serie a" || lower.contains("italian serie a") -> 3
            lower.contains("bundesliga") -> 4
            lower.contains("ligue 1") -> 5
            lower.contains("europa league") -> 6
            lower == "nba" -> 7
            lower.contains("mls") -> 8
            else -> 50
        }
    }

    private fun countryForSlug(slug: String): String {
        val code = slug.substringBefore('.').lowercase(Locale.US)
        return when (code) {
            "eng" -> "England"
            "esp" -> "Spain"
            "ita" -> "Italy"
            "ger" -> "Germany"
            "fra" -> "France"
            "por" -> "Portugal"
            "ned" -> "Netherlands"
            "usa" -> "USA"
            "mex" -> "Mexico"
            "bra" -> "Brazil"
            "arg" -> "Argentina"
            "ksa" -> "Saudi Arabia"
            "uefa", "fifa", "conmebol", "concacaf", "caf", "afc" -> "International"
            else -> code.uppercase(Locale.US)
        }
    }

    private fun regionForSlug(slug: String): String {
        val code = slug.substringBefore('.').lowercase(Locale.US)
        return when (code) {
            "uefa", "eng", "esp", "ita", "ger", "fra", "por", "ned", "sco", "tur", "bel" -> "Europe"
            "usa", "mex", "bra", "arg", "conmebol", "concacaf" -> "Americas"
            "caf", "ksa", "egy", "mar" -> "Africa & MENA"
            "afc", "jpn", "kor", "aus" -> "Asia & Oceania"
            else -> "World"
        }
    }

    private fun slugCode(slug: String): String = when (slug) {
        "eng.1" -> "23"
        "esp.1" -> "15"
        "ita.1" -> "12"
        "ger.1" -> "10"
        "fra.1" -> "9"
        "uefa.champions" -> "2"
        else -> "1"
    }
}

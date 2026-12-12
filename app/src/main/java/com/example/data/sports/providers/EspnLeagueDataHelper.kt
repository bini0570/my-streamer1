package com.example.data.sports.providers

import com.example.data.sports.EventStatus
import com.example.data.sports.LeagueDetailsData
import com.example.data.sports.LeaguePlayerBio
import com.example.data.sports.LeagueSeasons
import com.example.data.sports.LeagueStatCategory
import com.example.data.sports.LeagueStatLeaderRow
import com.example.data.sports.LeagueTeamSummary
import com.example.data.sports.PlayerProfileData
import com.example.data.sports.SportEvent
import com.example.data.sports.SportType
import com.example.data.sports.SquadPositionGroup
import com.example.data.sports.StandingRow
import com.example.data.sports.StandingsGroup
import com.example.data.sports.TeamInfo
import com.example.data.sports.TeamProfileData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object EspnLeagueDataHelper {

    private val ESPN_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE

    suspend fun fetchLeagueDetails(
        client: EspnScoreboardClient,
        leagueSlug: String,
        competitionName: String,
        logoUrl: String?,
        regionLabel: String,
        isCup: Boolean,
        seasonLabel: String,
        todayEat: LocalDate
    ): Result<LeagueDetailsData> = withContext(Dispatchers.IO) {
        val cleanSlug = leagueSlug.trim().lowercase(Locale.US)
        val seasonYear = LeagueSeasons.toEspnYear(seasonLabel)
        val isCurrentSeason = seasonLabel == LeagueSeasons.defaultSeason

        coroutineScope {
            val standingsDeferred = async {
                client.fetchLeagueStandings(cleanSlug, seasonYear).getOrNull().orEmpty()
            }
            val matchesDeferred = async {
                fetchLeagueMatches(client, cleanSlug, competitionName, seasonYear, isCurrentSeason, todayEat)
            }
            val teamsDeferred = async {
                fetchLeagueTeamsRaw(client, cleanSlug, competitionName, seasonYear, isCurrentSeason)
            }
            val leadersDeferred = async {
                fetchLeagueStatLeadersRaw(client, cleanSlug, seasonYear)
            }

            val standings = standingsDeferred.await()
            val (matches, stageLabel, dynamicLogoUrl) = matchesDeferred.await()
            val rawTeams = teamsDeferred.await()
            val rawLeaders = leadersDeferred.await()

            val standingRowByTeamId = standings.flatMap { it.rows }.associateBy { it.teamId }
            val mergedTeams = if (!isCurrentSeason && standings.isNotEmpty()) {
                // For historical seasons, strictly derive participating clubs from that season's standings
                // (enriched with venue/shortName from rawTeams when present) so promoted/relegated clubs never mix.
                val rawById = rawTeams.associateBy { it.id }
                standings.flatMap { it.rows }.distinctBy { it.teamId }.map { stRow ->
                    val raw = rawById[stRow.teamId]
                    LeagueTeamSummary(
                        id = stRow.teamId,
                        name = stRow.teamName,
                        shortName = stRow.teamShortName,
                        logoUrl = stRow.teamLogoUrl ?: raw?.logoUrl,
                        leagueSlug = cleanSlug,
                        competitionName = competitionName,
                        rank = stRow.rank,
                        recordSummary = "${stRow.played}P · ${stRow.wins}W-${stRow.draws ?: "0"}D-${stRow.losses}L · ${stRow.points} pts",
                        venue = raw?.venue
                    )
                }.sortedWith(compareBy<LeagueTeamSummary>({ it.rank ?: Int.MAX_VALUE }, { it.name }))
            } else if (rawTeams.isNotEmpty()) {
                rawTeams.map { team ->
                    val stRow = standingRowByTeamId[team.id]
                    if (stRow != null) {
                        team.copy(
                            rank = stRow.rank,
                            recordSummary = "${stRow.played}P · ${stRow.wins}W-${stRow.draws ?: "0"}D-${stRow.losses}L · ${stRow.points} pts",
                            logoUrl = team.logoUrl ?: stRow.teamLogoUrl
                        )
                    } else team
                }.sortedWith(compareBy<LeagueTeamSummary>({ it.rank ?: Int.MAX_VALUE }, { it.name }))
            } else {
                standings.flatMap { it.rows }.distinctBy { it.teamId }.map { stRow ->
                    LeagueTeamSummary(
                        id = stRow.teamId,
                        name = stRow.teamName,
                        shortName = stRow.teamShortName,
                        logoUrl = stRow.teamLogoUrl,
                        leagueSlug = cleanSlug,
                        competitionName = competitionName,
                        rank = stRow.rank,
                        recordSummary = "${stRow.played}P · ${stRow.wins}W-${stRow.draws ?: "0"}D-${stRow.losses}L · ${stRow.points} pts"
                    )
                }
            }

            val allLeaders = LinkedHashMap<LeagueStatCategory, List<LeagueStatLeaderRow>>(rawLeaders)
            buildTeamStatLeaders(standings).forEach { (cat, rows) ->
                if (rows.isNotEmpty()) {
                    allLeaders[cat] = rows
                }
            }

            if (standings.isEmpty() && matches.isEmpty() && mergedTeams.isEmpty()) {
                return@coroutineScope Result.failure(IllegalStateException("Unable to load $competitionName data."))
            }

            Result.success(
                LeagueDetailsData(
                    leagueSlug = cleanSlug,
                    competitionName = competitionName,
                    logoUrl = logoUrl ?: dynamicLogoUrl,
                    regionLabel = regionLabel,
                    seasonLabel = seasonLabel,
                    currentStageLabel = stageLabel ?: if (isCup) "Tournament" else seasonLabel,
                    standingsGroups = standings,
                    matches = matches,
                    teams = mergedTeams,
                    playerLeaders = allLeaders,
                    isCup = isCup
                )
            )
        }
    }

    private suspend fun fetchLeagueMatches(
        client: EspnScoreboardClient,
        cleanSlug: String,
        competitionName: String,
        seasonYear: Int,
        isCurrentSeason: Boolean,
        todayEat: LocalDate
    ): Triple<List<SportEvent>, String?, String?> = coroutineScope {
        val responses: List<JsonObject> = if (isCurrentSeason) {
            val baseUrl = "${EspnScoreboardClient.BASE_URL}/soccer/$cleanSlug/scoreboard?limit=150"
            val baseRoot = client.requestSemaphore.withPermit { client.executeJsonRequest(baseUrl) }.getOrNull()
            val dateTokens = extractWeeklyAndRecentMatchDates(baseRoot, todayEat)
            val dayResponses = dateTokens.map { dateToken ->
                async {
                    val url = "${EspnScoreboardClient.BASE_URL}/soccer/$cleanSlug/scoreboard?dates=$dateToken&limit=100"
                    client.requestSemaphore.withPermit { client.executeJsonRequest(url) }.getOrNull()
                }
            }.mapNotNull { it.await() }
            buildList {
                if (baseRoot != null) add(baseRoot)
                addAll(dayResponses)
            }
        } else {
            // Historical season: query strict season date windows so current-season fixtures NEVER mix in
            val historicalRanges = listOf(
                "${seasonYear}0801-${seasonYear}1130",
                "${seasonYear}1201-${seasonYear + 1}0315",
                "${seasonYear + 1}0316-${seasonYear + 1}0630"
            )
            historicalRanges.map { range ->
                async {
                    val url = "${EspnScoreboardClient.BASE_URL}/soccer/$cleanSlug/scoreboard?dates=$range&limit=250"
                    client.requestSemaphore.withPermit { client.executeJsonRequest(url) }.getOrNull()
                }
            }.mapNotNull { it.await() }
        }

        val merged = LinkedHashMap<String, SportEvent>()
        var stageLabel: String? = null
        var dynamicLogoUrl: String? = null
        responses.forEach { root ->
            val leagueObj = root["leagues"]?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()
            if (dynamicLogoUrl == null) {
                dynamicLogoUrl = leagueObj?.get("logos")?.asArrayOrNull()
                    ?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
            }
            if (stageLabel == null) {
                val seasonObj = leagueObj?.get("season")?.asObjectOrNull() ?: root["season"]?.asObjectOrNull()
                val weekObj = root["week"]?.asObjectOrNull()
                stageLabel = weekObj?.stringOrNull("text")
                    ?: seasonObj?.get("type")?.asObjectOrNull()?.stringOrNull("name")
                    ?: seasonObj?.stringOrNull("displayName")
            }
            val events = root["events"]?.asArrayOrNull().orEmpty()
            for (el in events) {
                val obj = el.asObjectOrNull() ?: continue
                val parsed = client.parseTeamEvent(
                    obj = obj,
                    sportType = SportType.FOOTBALL,
                    leagueName = competitionName,
                    sportPath = "soccer",
                    leagueSlug = cleanSlug
                ) ?: continue
                merged[parsed.id] = parsed
            }
        }
        Triple(merged.values.sortedBy { it.startTimeUtc }, stageLabel, dynamicLogoUrl)
    }

    internal fun extractWeeklyAndRecentMatchDates(
        baseRoot: JsonObject?,
        todayEat: LocalDate
    ): List<String> {
        val calendarDates = baseRoot
            ?.get("leagues")?.asArrayOrNull()
            ?.firstOrNull()?.asObjectOrNull()
            ?.get("calendar")?.asArrayOrNull()
            ?.mapNotNull { el ->
                val raw = runCatching { el.jsonPrimitive.contentOrNull }.getOrNull() ?: return@mapNotNull null
                if (raw.length >= 10) {
                    runCatching { LocalDate.parse(raw.substring(0, 10)) }.getOrNull()
                } else null
            }
            ?.distinct()
            ?.sorted()
            .orEmpty()

        if (calendarDates.isNotEmpty()) {
            val pastStart = todayEat.minusDays(21)
            val pastDates = calendarDates
                .filter { it.isBefore(todayEat) && !it.isBefore(pastStart) }
                .takeLast(8)

            val weekEnd = todayEat.plusDays(8)
            var upcomingDates = calendarDates
                .filter { !it.isBefore(todayEat) && !it.isAfter(weekEnd) }

            if (upcomingDates.isEmpty()) {
                val nextMatchday = calendarDates.firstOrNull { it.isAfter(todayEat) }
                if (nextMatchday != null) {
                    val clusterEnd = nextMatchday.plusDays(6)
                    upcomingDates = calendarDates
                        .filter { !it.isBefore(nextMatchday) && !it.isAfter(clusterEnd) }
                        .take(7)
                }
            }

            return (pastDates + upcomingDates)
                .distinct()
                .map { it.format(ESPN_DATE_FORMATTER) }
        }

        // Cup / tournament fallback where ESPN uses stage list instead of daily calendar
        val tokens = ArrayList<String>(15)
        for (offset in -7L..7L) {
            tokens.add(todayEat.plusDays(offset).format(ESPN_DATE_FORMATTER))
        }
        return tokens
    }

    private suspend fun fetchLeagueTeamsRaw(
        client: EspnScoreboardClient,
        cleanSlug: String,
        competitionName: String,
        seasonYear: Int,
        isCurrentSeason: Boolean
    ): List<LeagueTeamSummary> {
        val url = if (isCurrentSeason) {
            "${EspnScoreboardClient.BASE_URL}/soccer/$cleanSlug/teams?limit=100"
        } else {
            "${EspnScoreboardClient.BASE_URL}/soccer/$cleanSlug/teams?season=$seasonYear&limit=100"
        }
        val root = client.requestSemaphore.withPermit { client.executeJsonRequest(url) }.getOrNull() ?: return emptyList()
        val teamsNode = root["sports"]?.asArrayOrNull()
            ?.firstOrNull()?.asObjectOrNull()
            ?.get("leagues")?.asArrayOrNull()
            ?.firstOrNull()?.asObjectOrNull()
            ?.get("teams")?.asArrayOrNull()
            ?: root["teams"]?.asArrayOrNull()
            ?: return emptyList()

        return teamsNode.mapNotNull { el ->
            val wrapper = el.asObjectOrNull() ?: return@mapNotNull null
            val teamObj = wrapper["team"]?.asObjectOrNull() ?: wrapper
            val id = teamObj.stringOrNull("id") ?: return@mapNotNull null
            val name = teamObj.stringOrNull("displayName") ?: teamObj.stringOrNull("name") ?: return@mapNotNull null
            val shortName = teamObj.stringOrNull("shortDisplayName")
                ?: teamObj.stringOrNull("abbreviation")
                ?: name
            val logo = teamObj.stringOrNull("logo")
                ?: teamObj["logos"]?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
            val venue = teamObj["venue"]?.asObjectOrNull()?.stringOrNull("fullName")
            LeagueTeamSummary(
                id = id,
                name = name,
                shortName = shortName,
                logoUrl = logo,
                leagueSlug = cleanSlug,
                competitionName = competitionName,
                venue = venue
            )
        }
    }

    private suspend fun fetchLeagueStatLeadersRaw(
        client: EspnScoreboardClient,
        cleanSlug: String,
        seasonYear: Int
    ): Map<LeagueStatCategory, List<LeagueStatLeaderRow>> {
        val candidateUrls = listOf(
            "${EspnScoreboardClient.BASE_URL}/soccer/$cleanSlug/leaders?season=$seasonYear",
            "${EspnScoreboardClient.STANDINGS_BASE_URL}/soccer/$cleanSlug/statistics?season=$seasonYear",
            "https://site.web.api.espn.com/apis/common/v3/sports/soccer/$cleanSlug/leaderboard?season=$seasonYear"
        )
        val parsed = LinkedHashMap<LeagueStatCategory, List<LeagueStatLeaderRow>>()
        for (url in candidateUrls) {
            val root = client.requestSemaphore.withPermit { client.executeJsonRequest(url) }.getOrNull() ?: continue
            parseLeadersPayload(root, parsed)
            if (parsed.containsKey(LeagueStatCategory.TOP_SCORERS) &&
                parsed.containsKey(LeagueStatCategory.TOP_ASSISTS)
            ) {
                break
            }
        }
        return parsed
    }

    private fun parseLeadersPayload(
        root: JsonObject,
        out: MutableMap<LeagueStatCategory, List<LeagueStatLeaderRow>>
    ) {
        val categories = ArrayList<JsonObject>()
        root["leaders"]?.asObjectOrNull()?.get("categories")?.asArrayOrNull()?.forEach {
            it.asObjectOrNull()?.let(categories::add)
        }
        root["leaders"]?.asArrayOrNull()?.forEach {
            it.asObjectOrNull()?.let(categories::add)
        }
        root["stats"]?.asObjectOrNull()?.get("categories")?.asArrayOrNull()?.forEach {
            it.asObjectOrNull()?.let(categories::add)
        }
        root["categories"]?.asArrayOrNull()?.forEach {
            it.asObjectOrNull()?.let(categories::add)
        }

        for (catObj in categories) {
            val rawName = (catObj.stringOrNull("displayName")
                ?: catObj.stringOrNull("name")
                ?: catObj.stringOrNull("shortDisplayName")
                ?: "").lowercase(Locale.US)
            val category = when {
                rawName.contains("goal") && !rawName.contains("against") && !rawName.contains("conced") ->
                    LeagueStatCategory.TOP_SCORERS
                rawName.contains("assist") -> LeagueStatCategory.TOP_ASSISTS
                rawName.contains("appearance") || rawName.contains("matches played") || rawName.contains("games played") ->
                    LeagueStatCategory.MOST_APPEARANCES
                rawName.contains("clean sheet") || rawName.contains("shutout") ->
                    LeagueStatCategory.MOST_CLEAN_SHEETS
                rawName.contains("yellow") -> LeagueStatCategory.MOST_YELLOW_CARDS
                rawName.contains("red") -> LeagueStatCategory.MOST_RED_CARDS
                else -> null
            } ?: continue

            if (out[category]?.isNotEmpty() == true) continue

            val entries = catObj["leaders"]?.asArrayOrNull()
                ?: catObj["athletes"]?.asArrayOrNull()
                ?: continue

            val rows = entries.mapIndexedNotNull { idx, el ->
                val item = el.asObjectOrNull() ?: return@mapIndexedNotNull null
                val athlete = item["athlete"]?.asObjectOrNull() ?: item
                val pId = athlete.stringOrNull("id") ?: return@mapIndexedNotNull null
                val pName = athlete.stringOrNull("displayName")
                    ?: athlete.stringOrNull("fullName")
                    ?: athlete.stringOrNull("shortName")
                    ?: return@mapIndexedNotNull null
                val photoUrl = athlete["headshot"]?.asObjectOrNull()?.stringOrNull("href")
                    ?: "https://a.espncdn.com/i/headshots/soccer/players/full/$pId.png"
                val teamObj = item["team"]?.asObjectOrNull()
                    ?: athlete["team"]?.asObjectOrNull()
                val teamId = teamObj?.stringOrNull("id")
                val teamName = teamObj?.stringOrNull("shortDisplayName")
                    ?: teamObj?.stringOrNull("displayName")
                    ?: teamObj?.stringOrNull("name")
                    ?: ""
                val teamLogo = teamObj?.stringOrNull("logo")
                    ?: teamObj?.get("logos")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
                val value = item.stringOrNull("displayValue")
                    ?: item["value"]?.jsonPrimitive?.contentOrNull?.removeSuffix(".0")
                    ?: return@mapIndexedNotNull null
                val pos = athlete["position"]?.asObjectOrNull()?.stringOrNull("abbreviation")
                val subtitle = listOfNotNull(
                    teamName.takeIf { it.isNotBlank() },
                    pos?.takeIf { it.isNotBlank() }
                ).joinToString(" · ").ifBlank { category.shortTitle }

                LeagueStatLeaderRow(
                    rank = idx + 1,
                    id = pId,
                    name = pName,
                    subtitle = subtitle,
                    teamId = teamId,
                    teamName = teamName,
                    teamLogoUrl = teamLogo,
                    photoUrl = photoUrl,
                    value = value,
                    isTeam = false
                )
            }.take(15)

            if (rows.isNotEmpty()) {
                out[category] = rows
            }
        }
    }

    private fun buildTeamStatLeaders(
        standings: List<StandingsGroup>
    ): Map<LeagueStatCategory, List<LeagueStatLeaderRow>> {
        val rows = standings.flatMap { it.rows }.distinctBy { it.teamId }
        if (rows.isEmpty()) return emptyMap()

        val teamGoals = rows
            .mapNotNull { row ->
                val gf = row.goalsFor?.toIntOrNull() ?: return@mapNotNull null
                val played = row.played.toIntOrNull()?.coerceAtLeast(1) ?: 1
                row to (gf to played)
            }
            .sortedByDescending { it.second.first }
            .mapIndexed { idx, (row, pair) ->
                val avg = String.format(Locale.US, "%.1f", pair.first.toDouble() / pair.second)
                LeagueStatLeaderRow(
                    rank = idx + 1,
                    id = row.teamId,
                    name = row.teamName,
                    subtitle = "$avg goals per match · ${pair.second} played",
                    teamId = row.teamId,
                    teamName = row.teamShortName,
                    teamLogoUrl = row.teamLogoUrl,
                    value = "${pair.first}",
                    isTeam = true
                )
            }

        val defensive = rows
            .mapNotNull { row ->
                val ga = row.goalsAgainst?.toIntOrNull() ?: return@mapNotNull null
                val played = row.played.toIntOrNull()?.coerceAtLeast(1) ?: 1
                row to (ga to played)
            }
            .sortedBy { it.second.first }
            .mapIndexed { idx, (row, pair) ->
                val avg = String.format(Locale.US, "%.1f", pair.first.toDouble() / pair.second)
                LeagueStatLeaderRow(
                    rank = idx + 1,
                    id = row.teamId,
                    name = row.teamName,
                    subtitle = "$avg conceded/match · ${pair.second} played",
                    teamId = row.teamId,
                    teamName = row.teamShortName,
                    teamLogoUrl = row.teamLogoUrl,
                    value = "${pair.first}",
                    isTeam = true
                )
            }

        val mostWins = rows
            .mapNotNull { row ->
                val wins = row.wins.toIntOrNull() ?: return@mapNotNull null
                val played = row.played.toIntOrNull()?.coerceAtLeast(1) ?: 1
                row to (wins to played)
            }
            .sortedWith(compareByDescending<Pair<StandingRow, Pair<Int, Int>>> { it.second.first }.thenBy { it.first.rank })
            .mapIndexed { idx, (row, pair) ->
                val pct = ((pair.first * 100.0) / pair.second).toInt()
                LeagueStatLeaderRow(
                    rank = idx + 1,
                    id = row.teamId,
                    name = row.teamName,
                    subtitle = "$pct% win rate · ${pair.second} played",
                    teamId = row.teamId,
                    teamName = row.teamShortName,
                    teamLogoUrl = row.teamLogoUrl,
                    value = "${pair.first}",
                    isTeam = true
                )
            }

        val map = LinkedHashMap<LeagueStatCategory, List<LeagueStatLeaderRow>>()
        if (teamGoals.isNotEmpty()) map[LeagueStatCategory.TEAM_GOALS] = teamGoals
        if (defensive.isNotEmpty()) map[LeagueStatCategory.DEFENSIVE_STATS] = defensive
        if (mostWins.isNotEmpty()) map[LeagueStatCategory.MOST_WINS] = mostWins
        return map
    }

    suspend fun fetchTeamProfile(
        client: EspnScoreboardClient,
        leagueSlug: String,
        teamId: String,
        competitionName: String,
        seasonLabel: String
    ): Result<TeamProfileData> = withContext(Dispatchers.IO) {
        val cleanSlug = leagueSlug.trim().lowercase(Locale.US)
        val seasonYear = LeagueSeasons.toEspnYear(seasonLabel)

        coroutineScope {
            val teamInfoDeferred = async {
                val url = "${EspnScoreboardClient.BASE_URL}/soccer/$cleanSlug/teams/$teamId"
                client.requestSemaphore.withPermit { client.executeJsonRequest(url) }.getOrNull()
            }
            val rosterDeferred = async {
                val url = "${EspnScoreboardClient.BASE_URL}/soccer/$cleanSlug/teams/$teamId/roster?season=$seasonYear"
                val primary = client.requestSemaphore.withPermit { client.executeJsonRequest(url) }.getOrNull()
                val hasAthletes = primary?.get("athletes")?.asArrayOrNull()?.isNotEmpty() == true
                if (hasAthletes) primary
                else client.requestSemaphore.withPermit {
                    client.executeJsonRequest("${EspnScoreboardClient.BASE_URL}/soccer/$cleanSlug/teams/$teamId/roster")
                }.getOrNull()
            }
            val scheduleDeferred = async {
                val url = "${EspnScoreboardClient.BASE_URL}/soccer/$cleanSlug/teams/$teamId/schedule?season=$seasonYear"
                val primary = client.requestSemaphore.withPermit { client.executeJsonRequest(url) }.getOrNull()
                val hasEvents = primary?.get("events")?.asArrayOrNull()?.isNotEmpty() == true
                if (hasEvents) primary
                else client.requestSemaphore.withPermit {
                    client.executeJsonRequest("${EspnScoreboardClient.BASE_URL}/soccer/$cleanSlug/teams/$teamId/schedule")
                }.getOrNull()
            }

            val teamRoot = teamInfoDeferred.await()
            val rosterRoot = rosterDeferred.await()
            val scheduleRoot = scheduleDeferred.await()

            val teamObj = teamRoot?.get("team")?.asObjectOrNull() ?: rosterRoot?.get("team")?.asObjectOrNull()
            val teamName = teamObj?.stringOrNull("displayName")
                ?: teamObj?.stringOrNull("name")
                ?: scheduleRoot?.get("team")?.asObjectOrNull()?.stringOrNull("displayName")
                ?: return@coroutineScope Result.failure(IllegalStateException("Unable to load club profile."))
            val shortName = teamObj?.stringOrNull("shortDisplayName")
                ?: teamObj?.stringOrNull("abbreviation")
                ?: teamName
            val logoUrl = teamObj?.stringOrNull("logo")
                ?: teamObj?.get("logos")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
            val stadium = teamObj?.get("franchise")?.asObjectOrNull()?.get("venue")?.asObjectOrNull()?.stringOrNull("fullName")
                ?: teamObj?.get("venue")?.asObjectOrNull()?.stringOrNull("fullName")
            val standingSummary = teamObj?.stringOrNull("standingSummary")
            val recordSummary = teamObj?.get("record")?.asObjectOrNull()
                ?.get("items")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()
                ?.stringOrNull("summary")
            val countryName = teamObj?.stringOrNull("location")
            val coach = rosterRoot?.get("coach")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.let { c ->
                val first = c.stringOrNull("firstName")
                val last = c.stringOrNull("lastName")
                c.stringOrNull("displayName") ?: listOfNotNull(first, last).joinToString(" ").takeIf { it.isNotBlank() }
            }

            val squad = parseRosterAthletes(
                rosterRoot = rosterRoot,
                teamId = teamId,
                teamName = teamName,
                teamLogoUrl = logoUrl
            )
            val schedule = parseTeamSchedule(
                client = client,
                scheduleRoot = scheduleRoot,
                fallbackCompetition = competitionName,
                leagueSlug = cleanSlug
            )

            val finishedMatches = schedule.filter { it.status == EventStatus.FINISHED }.takeLast(5)
            val formLetters = finishedMatches.mapNotNull { ev ->
                val isHome = ev.homeTeam?.id == teamId
                val h = ev.homeTeam?.score?.toIntOrNull() ?: return@mapNotNull null
                val a = ev.awayTeam?.score?.toIntOrNull() ?: return@mapNotNull null
                val self = if (isHome) h else a
                val opp = if (isHome) a else h
                when {
                    self > opp -> "W"
                    self < opp -> "L"
                    else -> "D"
                }
            }

            val teamStats = buildList {
                standingSummary?.let { add("Standing" to it) }
                recordSummary?.let { add("Record" to it) }
                val played = schedule.count { it.status == EventStatus.FINISHED }
                if (played > 0) add("Matches Played" to "$played")
                val scored = schedule.filter { it.status == EventStatus.FINISHED }.sumOf { ev ->
                    val isHome = ev.homeTeam?.id == teamId
                    (if (isHome) ev.homeTeam?.score else ev.awayTeam?.score)?.toIntOrNull() ?: 0
                }
                val conceded = schedule.filter { it.status == EventStatus.FINISHED }.sumOf { ev ->
                    val isHome = ev.homeTeam?.id == teamId
                    (if (isHome) ev.awayTeam?.score else ev.homeTeam?.score)?.toIntOrNull() ?: 0
                }
                if (played > 0) {
                    add("Goals Scored" to "$scored")
                    add("Goals Conceded" to "$conceded")
                    add("Goal Difference" to if (scored - conceded > 0) "+${scored - conceded}" else "${scored - conceded}")
                }
                if (squad.isNotEmpty()) add("Squad Size" to "${squad.size}")
            }

            Result.success(
                TeamProfileData(
                    teamId = teamId,
                    leagueSlug = cleanSlug,
                    teamName = teamName,
                    shortName = shortName,
                    logoUrl = logoUrl,
                    competitionName = competitionName,
                    countryName = countryName,
                    stadium = stadium,
                    coach = coach,
                    standingSummary = standingSummary,
                    recordSummary = recordSummary,
                    seasonLabel = seasonLabel,
                    formLetters = formLetters,
                    schedule = schedule,
                    squad = squad,
                    teamStats = teamStats
                )
            )
        }
    }

    private fun parseRosterAthletes(
        rosterRoot: JsonObject?,
        teamId: String,
        teamName: String,
        teamLogoUrl: String?
    ): List<LeaguePlayerBio> {
        val athletesArr = rosterRoot?.get("athletes")?.asArrayOrNull() ?: return emptyList()
        val parsed = ArrayList<LeaguePlayerBio>()

        fun parseSingleAthlete(obj: JsonObject, groupHint: String? = null): LeaguePlayerBio? {
            val id = obj.stringOrNull("id") ?: return null
            val fullName = obj.stringOrNull("fullName")
                ?: obj.stringOrNull("displayName")
                ?: return null
            val shortName = obj.stringOrNull("shortName")
                ?: obj.stringOrNull("lastName")
                ?: fullName
            val photoUrl = obj["headshot"]?.asObjectOrNull()?.stringOrNull("href")
                ?: "https://a.espncdn.com/i/headshots/soccer/players/full/$id.png"
            val age = obj["age"]?.jsonPrimitive?.intOrNull
            val nationality = obj["birthPlace"]?.asObjectOrNull()?.stringOrNull("country")
                ?: obj.stringOrNull("citizenship")
                ?: obj["flag"]?.asObjectOrNull()?.stringOrNull("alt")
            val posObj = obj["position"]?.asObjectOrNull()
            val posAbbr = posObj?.stringOrNull("abbreviation").orEmpty()
            val posName = posObj?.stringOrNull("displayName")
                ?: posObj?.stringOrNull("name")
                ?: groupHint
                ?: ""
            val group = resolvePositionGroup(posName, posAbbr, groupHint)
            val specificPos = posAbbr.ifBlank { posName.ifBlank { group.shortLabel } }
            val jersey = obj.stringOrNull("jersey")
            val heightDisplay = obj.stringOrNull("displayHeight")
            val weightDisplay = obj.stringOrNull("displayWeight")

            val statMap = extractFlatStatMap(obj["statistics"] ?: obj["stats"])

            return LeaguePlayerBio(
                id = id,
                name = fullName,
                shortName = shortName,
                photoUrl = photoUrl,
                age = age,
                nationality = nationality,
                positionGroup = group,
                specificPosition = specificPos,
                clubId = teamId,
                clubName = teamName,
                clubLogoUrl = teamLogoUrl,
                jersey = jersey,
                heightDisplay = heightDisplay,
                weightDisplay = weightDisplay,
                appearances = statMap["appearances"]?.toIntOrNull(),
                starts = statMap["starts"]?.toIntOrNull() ?: statMap["gamesstarted"]?.toIntOrNull(),
                minutes = statMap["minutes"]?.toIntOrNull(),
                goals = statMap["totalgoals"]?.toIntOrNull() ?: statMap["goals"]?.toIntOrNull(),
                assists = statMap["goalassists"]?.toIntOrNull() ?: statMap["assists"]?.toIntOrNull(),
                yellowCards = statMap["yellowcards"]?.toIntOrNull(),
                redCards = statMap["redcards"]?.toIntOrNull(),
                cleanSheets = statMap["cleansheets"]?.toIntOrNull()
            )
        }

        for (el in athletesArr) {
            val obj = el.asObjectOrNull() ?: continue
            val items = obj["items"]?.asArrayOrNull()
            if (items != null) {
                val groupName = obj.stringOrNull("position")
                items.forEach { itemEl ->
                    itemEl.asObjectOrNull()?.let { athleteObj ->
                        parseSingleAthlete(athleteObj, groupName)?.let(parsed::add)
                    }
                }
            } else {
                parseSingleAthlete(obj)?.let(parsed::add)
            }
        }
        return parsed.distinctBy { it.id }
    }

    private fun parseTeamSchedule(
        client: EspnScoreboardClient,
        scheduleRoot: JsonObject?,
        fallbackCompetition: String,
        leagueSlug: String
    ): List<SportEvent> {
        val eventsArr = scheduleRoot?.get("events")?.asArrayOrNull() ?: return emptyList()
        return eventsArr.mapNotNull { el ->
            val obj = el.asObjectOrNull() ?: return@mapNotNull null
            val compName = obj["league"]?.asObjectOrNull()?.stringOrNull("name")
                ?: obj["season"]?.asObjectOrNull()?.stringOrNull("displayName")?.takeIf { !it.matches(Regex("^\\d{4}.*")) }
                ?: fallbackCompetition
            client.parseTeamEvent(
                obj = obj,
                sportType = SportType.FOOTBALL,
                leagueName = compName,
                sportPath = "soccer",
                leagueSlug = leagueSlug
            )
        }.sortedBy { it.startTimeUtc }
    }

    suspend fun fetchPlayerProfile(
        client: EspnScoreboardClient,
        leagueSlug: String,
        playerId: String,
        seasonLabel: String,
        fallbackBio: LeaguePlayerBio? = null
    ): Result<PlayerProfileData> = withContext(Dispatchers.IO) {
        val cleanSlug = leagueSlug.trim().lowercase(Locale.US).ifBlank { "eng.1" }
        val seasonYear = LeagueSeasons.toEspnYear(seasonLabel)

        coroutineScope {
            val bioDeferred = async {
                val url = "https://site.web.api.espn.com/apis/common/v3/sports/soccer/athletes/$playerId"
                client.requestSemaphore.withPermit { client.executeJsonRequest(url) }.getOrNull()
            }
            val overviewDeferred = async {
                val url = "https://site.web.api.espn.com/apis/common/v3/sports/soccer/athletes/$playerId/overview?season=$seasonYear"
                client.requestSemaphore.withPermit { client.executeJsonRequest(url) }.getOrNull()
            }

            val bioRoot = bioDeferred.await()
            val overviewRoot = overviewDeferred.await()

            val athleteObj = bioRoot?.get("athlete")?.asObjectOrNull() ?: bioRoot
            val teamObj = athleteObj?.get("team")?.asObjectOrNull()

            val name = athleteObj?.stringOrNull("displayName")
                ?: athleteObj?.stringOrNull("fullName")
                ?: fallbackBio?.name
                ?: return@coroutineScope Result.failure(IllegalStateException("Unable to load player profile."))

            val shortName = athleteObj?.stringOrNull("shortName")
                ?: fallbackBio?.shortName
                ?: name
            val photoUrl = athleteObj?.get("headshot")?.asObjectOrNull()?.stringOrNull("href")
                ?: fallbackBio?.photoUrl
                ?: "https://a.espncdn.com/i/headshots/soccer/players/full/$playerId.png"
            val age = athleteObj?.get("age")?.jsonPrimitive?.intOrNull ?: fallbackBio?.age
            val nationality = athleteObj?.get("birthPlace")?.asObjectOrNull()?.stringOrNull("country")
                ?: athleteObj?.stringOrNull("citizenship")
                ?: athleteObj?.get("flag")?.asObjectOrNull()?.stringOrNull("alt")
                ?: fallbackBio?.nationality
            val posObj = athleteObj?.get("position")?.asObjectOrNull()
            val posAbbr = posObj?.stringOrNull("abbreviation").orEmpty()
            val posDisplay = posObj?.stringOrNull("displayName") ?: posObj?.stringOrNull("name").orEmpty()
            val positionGroup = if (posAbbr.isNotBlank() || posDisplay.isNotBlank()) {
                resolvePositionGroup(posDisplay, posAbbr, null)
            } else {
                fallbackBio?.positionGroup ?: SquadPositionGroup.MIDFIELDER
            }
            val specificPos = posAbbr.ifBlank { posDisplay.ifBlank { fallbackBio?.specificPosition ?: positionGroup.shortLabel } }
            val clubId = teamObj?.stringOrNull("id") ?: fallbackBio?.clubId
            val clubName = teamObj?.stringOrNull("displayName") ?: teamObj?.stringOrNull("name") ?: fallbackBio?.clubName
            val clubLogoUrl = teamObj?.get("logos")?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()?.stringOrNull("href")
                ?: fallbackBio?.clubLogoUrl
            val jersey = athleteObj?.stringOrNull("jersey") ?: fallbackBio?.jersey
            val heightDisplay = athleteObj?.stringOrNull("displayHeight") ?: fallbackBio?.heightDisplay
            val weightDisplay = athleteObj?.stringOrNull("displayWeight") ?: fallbackBio?.weightDisplay

            val metricsMap = LinkedHashMap<String, String>()
            val statMap = LinkedHashMap<String, String>()
            overviewRoot?.get("statistics")?.asObjectOrNull()?.let { statsObj ->
                val names = statsObj["names"]?.asArrayOrNull()?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val displayNames = statsObj["displayNames"]?.asArrayOrNull()?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val splits = statsObj["splits"]?.asArrayOrNull().orEmpty().mapNotNull { it.asObjectOrNull() }
                val targetSplit = splits.firstOrNull { split ->
                    val label = split.stringOrNull("displayName").orEmpty()
                    label.contains("$seasonYear")
                } ?: splits.firstOrNull()
                val values = targetSplit?.get("stats")?.asArrayOrNull()?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                values.forEachIndexed { idx, v ->
                    val key = names.getOrNull(idx)?.lowercase(Locale.US)
                    val label = displayNames.getOrNull(idx) ?: names.getOrNull(idx)
                    if (!key.isNullOrBlank()) statMap[key] = v
                    if (!label.isNullOrBlank()) metricsMap[label] = v
                }
            }

            if (statMap.isEmpty()) {
                athleteObj?.get("statsSummary")?.asObjectOrNull()?.get("statistics")?.asArrayOrNull()?.forEach { el ->
                    val sObj = el.asObjectOrNull() ?: return@forEach
                    val nameKey = sObj.stringOrNull("name")?.lowercase(Locale.US)
                    val label = sObj.stringOrNull("displayName") ?: sObj.stringOrNull("shortDisplayName")
                    val valStr = sObj.stringOrNull("displayValue") ?: sObj["value"]?.jsonPrimitive?.contentOrNull?.removeSuffix(".0")
                    if (!nameKey.isNullOrBlank() && !valStr.isNullOrBlank()) statMap[nameKey] = valStr
                    if (!label.isNullOrBlank() && !valStr.isNullOrBlank()) metricsMap[label] = valStr
                }
            }

            val bio = LeaguePlayerBio(
                id = playerId,
                name = name,
                shortName = shortName,
                photoUrl = photoUrl,
                age = age,
                nationality = nationality,
                positionGroup = positionGroup,
                specificPosition = specificPos,
                clubId = clubId,
                clubName = clubName,
                clubLogoUrl = clubLogoUrl,
                jersey = jersey,
                heightDisplay = heightDisplay,
                weightDisplay = weightDisplay,
                appearances = statMap["appearances"]?.toIntOrNull() ?: fallbackBio?.appearances,
                starts = (statMap["starts"] ?: statMap["gamesstarted"])?.toIntOrNull() ?: fallbackBio?.starts,
                minutes = statMap["minutes"]?.toIntOrNull() ?: fallbackBio?.minutes,
                goals = (statMap["totalgoals"] ?: statMap["goals"])?.toIntOrNull() ?: fallbackBio?.goals,
                assists = (statMap["goalassists"] ?: statMap["assists"])?.toIntOrNull() ?: fallbackBio?.assists,
                yellowCards = statMap["yellowcards"]?.toIntOrNull() ?: fallbackBio?.yellowCards,
                redCards = statMap["redcards"]?.toIntOrNull() ?: fallbackBio?.redCards,
                cleanSheets = statMap["cleansheets"]?.toIntOrNull() ?: fallbackBio?.cleanSheets
            )

            // Fetch club schedule so the user can open real matches from this player's profile
            val recentMatches = if (!clubId.isNullOrBlank()) {
                val schedUrl = "${EspnScoreboardClient.BASE_URL}/soccer/$cleanSlug/teams/$clubId/schedule?season=$seasonYear"
                val schedRoot = client.requestSemaphore.withPermit { client.executeJsonRequest(schedUrl) }.getOrNull()
                parseTeamSchedule(client, schedRoot, cleanSlug, cleanSlug).takeLast(6).reversed()
            } else emptyList()

            Result.success(
                PlayerProfileData(
                    playerId = playerId,
                    leagueSlug = cleanSlug,
                    seasonLabel = seasonLabel,
                    bio = bio,
                    seasonMetrics = metricsMap.entries.map { it.key to it.value },
                    recentMatches = recentMatches
                )
            )
        }
    }

    private fun resolvePositionGroup(posName: String, posAbbr: String, groupHint: String?): SquadPositionGroup {
        val combined = "$posName $posAbbr ${groupHint.orEmpty()}".lowercase(Locale.US)
        return when {
            combined.contains("goalkeeper") || posAbbr.equals("G", true) || posAbbr.equals("GK", true) ->
                SquadPositionGroup.GOALKEEPER
            combined.contains("defender") || posAbbr in setOf("D", "CB", "LB", "RB", "LCB", "RCB", "LWB", "RWB", "CD", "CD-L", "CD-R") ->
                SquadPositionGroup.DEFENDER
            combined.contains("forward") || combined.contains("striker") || combined.contains("winger") ||
                posAbbr in setOf("F", "ST", "CF", "LW", "RW", "LF", "RF", "SS") ->
                SquadPositionGroup.FORWARD
            else -> SquadPositionGroup.MIDFIELDER
        }
    }

    private fun extractFlatStatMap(element: JsonElement?): Map<String, String> {
        val out = HashMap<String, String>()
        when (element) {
            is JsonArray -> element.forEach { el ->
                val obj = el.asObjectOrNull() ?: return@forEach
                val key = obj.stringOrNull("name")?.lowercase(Locale.US)
                val valStr = obj.stringOrNull("displayValue") ?: obj["value"]?.jsonPrimitive?.contentOrNull?.removeSuffix(".0")
                if (!key.isNullOrBlank() && !valStr.isNullOrBlank()) out[key] = valStr
                obj["stats"]?.asArrayOrNull()?.let { nested ->
                    out.putAll(extractFlatStatMap(nested))
                }
            }
            is JsonObject -> {
                element["splits"]?.asObjectOrNull()?.get("categories")?.asArrayOrNull()?.let { cats ->
                    out.putAll(extractFlatStatMap(cats))
                }
                element["categories"]?.asArrayOrNull()?.let { cats ->
                    out.putAll(extractFlatStatMap(cats))
                }
                element["stats"]?.asArrayOrNull()?.let { stats ->
                    out.putAll(extractFlatStatMap(stats))
                }
            }
            else -> Unit
        }
        return out
    }

    private fun JsonElement.asObjectOrNull(): JsonObject? = this as? JsonObject
    private fun JsonElement.asArrayOrNull(): JsonArray? = this as? JsonArray
    private fun JsonObject.stringOrNull(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } }.getOrNull()
}

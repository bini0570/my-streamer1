package com.example.data.sports

import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
enum class SportType(val displayName: String) {
    FOOTBALL("Football")
}

@Serializable
enum class EventStatus {
    LIVE,
    UPCOMING,
    FINISHED,
    CANCELLED,
    POSTPONED,
    UNKNOWN
}

@Serializable
enum class MatchEventType {
    GOAL,
    PENALTY,
    OWN_GOAL,
    RED_CARD,
    YELLOW_CARD,
    SUBSTITUTION
}

@Serializable
data class MatchHighlightEvent(
    val minute: String,
    val teamId: String? = null,
    val isHome: Boolean,
    val playerName: String,
    val type: MatchEventType,
    val secondaryPlayerName: String? = null
)

@Serializable
data class TeamInfo(
    val id: String,
    val name: String,
    val shortName: String,
    val logoUrl: String? = null,
    val score: String? = null,
    val redCardCount: Int = 0,
    val linescores: List<String> = emptyList()
)

data class MatchStatItem(
    val label: String,
    val homeValue: String,
    val awayValue: String,
    val homeFraction: Float
)

data class LineupPlayer(
    val name: String,
    val jersey: String? = null,
    val position: String? = null,
    val isStarter: Boolean = true,
    val subbedIn: Boolean = false,
    val subbedOut: Boolean = false,
    val formationPlace: Int? = null,
    val rating: Double? = null
)

data class TeamLineup(
    val teamId: String,
    val teamName: String,
    val teamLogoUrl: String? = null,
    val formation: String? = null,
    val starters: List<LineupPlayer> = emptyList(),
    val substitutes: List<LineupPlayer> = emptyList()
)

data class StandingRow(
    val rank: Int,
    val teamId: String,
    val teamName: String,
    val teamShortName: String,
    val teamLogoUrl: String? = null,
    val played: String,
    val wins: String,
    val draws: String? = null,
    val losses: String,
    val goalDiff: String? = null,
    val points: String,
    val noteColorHex: String? = null,
    val goalsFor: String? = null,
    val goalsAgainst: String? = null,
    val form: List<String> = emptyList(),
    val noteDescription: String? = null
)

data class StandingsGroup(
    val groupName: String,
    val rows: List<StandingRow> = emptyList()
)

@Serializable
data class LeagueDirectoryItem(
    val id: String,
    val name: String,
    val slug: String,
    val region: String,
    val countrySection: String = region,
    val logoUrl: String? = null,
    val isCup: Boolean = false
) {
    val competitionTypeLabel: String
        get() = when {
            countrySection == "International Competitions" -> "International Cup"
            isCup -> "Cup"
            else -> "League"
        }

    val countryFlag: String
        get() = countryFlagFor(countrySection)

    companion object {
        fun inferCountrySection(slug: String, competitionName: String): String {
            val prefix = slug.trim().substringBefore('.').lowercase(java.util.Locale.US)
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
                "chn" -> "China"
                "ind" -> "India"
                "gre" -> "Greece"
                "rus" -> "Russia"
                "sui" -> "Switzerland"
                "aut" -> "Austria"
                "den" -> "Denmark"
                "swe" -> "Sweden"
                "nor" -> "Norway"
                "uefa", "fifa", "caf", "afc", "conmebol", "concacaf", "club" -> "International Competitions"
                else -> if (competitionName.contains("UEFA", ignoreCase = true) ||
                    competitionName.contains("FIFA", ignoreCase = true) ||
                    competitionName.contains("CAF", ignoreCase = true) ||
                    competitionName.contains("AFC", ignoreCase = true) ||
                    competitionName.contains("CONCACAF", ignoreCase = true) ||
                    competitionName.contains("CONMEBOL", ignoreCase = true)
                ) "International Competitions" else "World Football"
            }
        }

        fun countryFlagFor(countrySection: String): String = when (countrySection.trim()) {
            "England" -> "\uD83C\uDFF4\uDB40\uDC67\uDB40\uDC62\uDB40\uDC65\uDB40\uDC6E\uDB40\uDC67\uDB40\uDC7F"
            "Spain" -> "\uD83C\uDDEA\uD83C\uDDF8"
            "Germany" -> "\uD83C\uDDE9\uD83C\uDDEA"
            "Italy" -> "\uD83C\uDDEE\uD83C\uDDF9"
            "France" -> "\uD83C\uDDEB\uD83C\uDDF7"
            "Saudi Arabia" -> "\uD83C\uDDF8\uD83C\uDDE6"
            "Portugal" -> "\uD83C\uDDF5\uD83C\uDDF9"
            "Netherlands" -> "\uD83C\uDDF3\uD83C\uDDF1"
            "Belgium" -> "\uD83C\uDDE7\uD83C\uDDEA"
            "Turkey" -> "\uD83C\uDDF9\uD83C\uDDF7"
            "Scotland" -> "\uD83C\uDFF4\uDB40\uDC67\uDB40\uDC62\uDB40\uDC73\uDB40\uDC63\uDB40\uDC74\uDB40\uDC7F"
            "Brazil" -> "\uD83C\uDDE7\uD83C\uDDF7"
            "Argentina" -> "\uD83C\uDDE6\uD83C\uDDF7"
            "USA & Canada" -> "\uD83C\uDDFA\uD83C\uDDF8"
            "Mexico" -> "\uD83C\uDDF2\uD83C\uDDFD"
            "Japan" -> "\uD83C\uDDEF\uD83C\uDDF5"
            "South Korea" -> "\uD83C\uDDF0\uD83C\uDDF7"
            "Egypt" -> "\uD83C\uDDEA\uD83C\uDDEC"
            "South Africa" -> "\uD83C\uDDFF\uD83C\uDDE6"
            "Ethiopia" -> "\uD83C\uDDEA\uD83C\uDDF9"
            "Colombia" -> "\uD83C\uDDE8\uD83C\uDDF4"
            "Chile" -> "\uD83C\uDDE8\uD83C\uDDF1"
            "Uruguay" -> "\uD83C\uDDFA\uD83C\uDDFE"
            "Ecuador" -> "\uD83C\uDDEA\uD83C\uDDE8"
            "Peru" -> "\uD83C\uDDF5\uD83C\uDDEA"
            "Australia" -> "\uD83C\uDDE6\uD83C\uDDFA"
            "China" -> "\uD83C\uDDE8\uD83C\uDDF3"
            "India" -> "\uD83C\uDDEE\uD83C\uDDF3"
            "Greece" -> "\uD83C\uDDEC\uD83C\uDDF7"
            "Russia" -> "\uD83C\uDDF7\uD83C\uDDFA"
            "Switzerland" -> "\uD83C\uDDE8\uD83C\uDDED"
            "Austria" -> "\uD83C\uDDE6\uD83C\uDDF9"
            "Denmark" -> "\uD83C\uDDE9\uD83C\uDDF0"
            "Sweden" -> "\uD83C\uDDF8\uD83C\uDDEA"
            "Norway" -> "\uD83C\uDDF3\uD83C\uDDF4"
            "International Competitions", "World Football" -> "\uD83C\uDF0D"
            else -> "\u26BD"
        }
    }
}

@Serializable
data class CachedLeagueDirectory(
    val fetchedAtEpochMs: Long,
    val items: List<LeagueDirectoryItem>
)

enum class LeagueStatCategory(
    val title: String,
    val shortTitle: String,
    val isTeamStat: Boolean = false
) {
    TOP_SCORERS("Top Scorers", "Scorers"),
    TOP_ASSISTS("Top Assists", "Assists"),
    MOST_CLEAN_SHEETS("Clean Sheets", "Clean Sheets"),
    TEAM_GOALS("Most Goals Scored", "Team Goals", isTeamStat = true),
    DEFENSIVE_STATS("Best Defense", "Best Defense", isTeamStat = true),
    MOST_WINS("Most Wins", "Most Wins", isTeamStat = true),
    MOST_APPEARANCES("Appearances", "Appearances"),
    MOST_YELLOW_CARDS("Yellow Cards", "Yellow Cards"),
    MOST_RED_CARDS("Red Cards", "Red Cards")
}

enum class SquadPositionGroup(val displayTitle: String, val shortLabel: String) {
    GOALKEEPER("Goalkeepers", "GK"),
    DEFENDER("Defenders", "DEF"),
    MIDFIELDER("Midfielders", "MID"),
    FORWARD("Forwards", "FWD")
}

data class LeagueTeamSummary(
    val id: String,
    val name: String,
    val shortName: String,
    val logoUrl: String?,
    val leagueSlug: String,
    val competitionName: String,
    val rank: Int? = null,
    val recordSummary: String? = null,
    val venue: String? = null
)

data class LeaguePlayerBio(
    val id: String,
    val name: String,
    val shortName: String,
    val photoUrl: String? = null,
    val age: Int? = null,
    val nationality: String? = null,
    val positionGroup: SquadPositionGroup = SquadPositionGroup.MIDFIELDER,
    val specificPosition: String = "",
    val clubId: String? = null,
    val clubName: String? = null,
    val clubLogoUrl: String? = null,
    val jersey: String? = null,
    val heightDisplay: String? = null,
    val weightDisplay: String? = null,
    val appearances: Int? = null,
    val starts: Int? = null,
    val minutes: Int? = null,
    val goals: Int? = null,
    val assists: Int? = null,
    val yellowCards: Int? = null,
    val redCards: Int? = null,
    val cleanSheets: Int? = null,
    val seasonMetrics: List<Pair<String, String>> = emptyList()
)

data class LeagueStatLeaderRow(
    val rank: Int,
    val id: String,
    val name: String,
    val subtitle: String,
    val teamId: String? = null,
    val teamName: String = "",
    val teamLogoUrl: String? = null,
    val photoUrl: String? = null,
    val value: String,
    val isTeam: Boolean = false
)

data class LeagueDetailsData(
    val leagueSlug: String,
    val competitionName: String,
    val logoUrl: String?,
    val regionLabel: String,
    val seasonLabel: String,
    val currentStageLabel: String,
    val standingsGroups: List<StandingsGroup> = emptyList(),
    val matches: List<SportEvent> = emptyList(),
    val teams: List<LeagueTeamSummary> = emptyList(),
    val playerLeaders: Map<LeagueStatCategory, List<LeagueStatLeaderRow>> = emptyMap(),
    val isCup: Boolean = false
)

data class TeamProfileData(
    val teamId: String,
    val leagueSlug: String,
    val teamName: String,
    val shortName: String,
    val logoUrl: String?,
    val competitionName: String,
    val countryName: String? = null,
    val foundedYear: String? = null,
    val stadium: String? = null,
    val coach: String? = null,
    val standingSummary: String? = null,
    val recordSummary: String? = null,
    val seasonLabel: String,
    val formLetters: List<String> = emptyList(),
    val schedule: List<SportEvent> = emptyList(),
    val squad: List<LeaguePlayerBio> = emptyList(),
    val teamStats: List<Pair<String, String>> = emptyList()
)

data class PlayerProfileData(
    val playerId: String,
    val leagueSlug: String,
    val seasonLabel: String,
    val bio: LeaguePlayerBio,
    val seasonMetrics: List<Pair<String, String>> = emptyList(),
    val recentMatches: List<SportEvent> = emptyList()
)

object LeagueSeasons {
    fun seasonsForDate(today: java.time.LocalDate): List<String> {
        // European/global football seasons start around August (month >= 8)
        val startYear = if (today.monthValue >= 8) today.year else today.year - 1
        return (0 until 4).map { offset ->
            val y = startYear - offset
            val nextTwoDigits = (y + 1) % 100
            "$y/${nextTwoDigits.toString().padStart(2, '0')}"
        }
    }

    val available: List<String>
        get() = seasonsForDate(java.time.LocalDate.now(java.time.ZoneId.of("Africa/Addis_Ababa")))

    val defaultSeason: String
        get() = available.first()

    fun toEspnYear(seasonLabel: String): Int {
        val prefix = seasonLabel.substringBefore('/').trim().toIntOrNull()
        return prefix ?: defaultSeason.substringBefore('/').toInt()
    }
}

data class RecentFormMatch(
    val result: String, // "W", "D", "L"
    val opponentName: String,
    val opponentShortName: String,
    val opponentLogoUrl: String? = null,
    val score: String,
    val competitionName: String? = null,
    val dateLabel: String? = null,
    val isHome: Boolean = true
)

data class TeamFormSummary(
    val teamId: String,
    val teamName: String,
    val teamLogoUrl: String? = null,
    val recentMatches: List<RecentFormMatch> = emptyList(),
    val fallbackFormLetters: List<String> = emptyList()
)

data class HeadToHeadMatch(
    val id: String,
    val homeTeamId: String? = null,
    val homeTeamName: String,
    val homeTeamShortName: String,
    val homeTeamLogoUrl: String? = null,
    val awayTeamId: String? = null,
    val awayTeamName: String,
    val awayTeamShortName: String,
    val awayTeamLogoUrl: String? = null,
    val homeScore: String,
    val awayScore: String,
    val competitionName: String? = null,
    val dateLabel: String? = null
)

data class MatchSummaryDetails(
    val eventId: String,
    val stats: List<MatchStatItem> = emptyList(),
    val timeline: List<MatchHighlightEvent> = emptyList(),
    val homeLinescores: List<String> = emptyList(),
    val awayLinescores: List<String> = emptyList(),
    val homeLineup: TeamLineup? = null,
    val awayLineup: TeamLineup? = null,
    val standingsGroups: List<StandingsGroup> = emptyList(),
    val homeForm: TeamFormSummary? = null,
    val awayForm: TeamFormSummary? = null,
    val headToHead: List<HeadToHeadMatch> = emptyList(),
    val venue: String? = null,
    val attendance: String? = null,
    val liveStatus: EventStatus? = null,
    val liveStatusDetail: String? = null,
    val liveClockDisplay: String? = null,
    val liveHomeScore: String? = null,
    val liveAwayScore: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

@Serializable
data class CachedSportEvent(
    val id: String,
    val sportType: SportType = SportType.FOOTBALL,
    val competitionName: String,
    val title: String,
    val startTimeUtcIso: String,
    val status: EventStatus,
    val statusDetail: String,
    val clockDisplay: String? = null,
    val homeTeam: TeamInfo? = null,
    val awayTeam: TeamInfo? = null,
    val venue: String? = null,
    val broadcastChannels: List<String> = emptyList(),
    val highlights: List<MatchHighlightEvent> = emptyList(),
    val sportPath: String? = null,
    val leagueSlug: String? = null,
    val providerEventId: String? = null,
    val roundLabel: String? = null
) {
    fun toDomain(isStale: Boolean = false): SportEvent? {
        val instant = runCatching { Instant.parse(startTimeUtcIso) }.getOrNull() ?: return null
        return SportEvent(
            id = id,
            sportType = sportType,
            competitionName = competitionName,
            title = title,
            startTimeUtc = instant,
            status = status,
            statusDetail = statusDetail,
            clockDisplay = clockDisplay,
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            venue = venue,
            broadcastChannels = broadcastChannels,
            highlights = highlights,
            sportPath = sportPath,
            leagueSlug = leagueSlug,
            providerEventId = providerEventId,
            roundLabel = roundLabel,
            isStaleCache = isStale
        )
    }
}

data class SportEvent(
    val id: String,
    val sportType: SportType = SportType.FOOTBALL,
    val competitionName: String,
    val title: String,
    val startTimeUtc: Instant,
    val status: EventStatus,
    val statusDetail: String,
    val clockDisplay: String? = null,
    val homeTeam: TeamInfo? = null,
    val awayTeam: TeamInfo? = null,
    val venue: String? = null,
    val broadcastChannels: List<String> = emptyList(),
    val highlights: List<MatchHighlightEvent> = emptyList(),
    val sportPath: String? = null,
    val leagueSlug: String? = null,
    val providerEventId: String? = null,
    val roundLabel: String? = null,
    val isStaleCache: Boolean = false
) {
    val isConfirmedLive: Boolean
        get() = status == EventStatus.LIVE && !isStaleCache

    fun toCached(): CachedSportEvent = CachedSportEvent(
        id = id,
        sportType = sportType,
        competitionName = competitionName,
        title = title,
        startTimeUtcIso = startTimeUtc.toString(),
        status = status,
        statusDetail = statusDetail,
        clockDisplay = clockDisplay,
        homeTeam = homeTeam,
        awayTeam = awayTeam,
        venue = venue,
        broadcastChannels = broadcastChannels,
        highlights = highlights,
        sportPath = sportPath,
        leagueSlug = leagueSlug,
        providerEventId = providerEventId,
        roundLabel = roundLabel
    )
}

@Serializable
data class SportsDiskCache(
    val ethiopianDateIso: String,
    val fetchedAtEpochMs: Long,
    val events: List<CachedSportEvent>
)

data class SportsFeedSnapshot(
    val ethiopianDateIso: String,
    val fetchedAtEpochMs: Long?,
    val yesterdayGames: List<SportEvent> = emptyList(),
    val liveNow: List<SportEvent>,
    val upcomingToday: List<SportEvent>,
    val incomingGames: List<SportEvent> = emptyList(),
    val finishedToday: List<SportEvent> = emptyList(),
    val isStale: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val unavailableSports: Set<SportType> = emptySet()
) {
    val totalVisibleCount: Int
        get() = yesterdayGames.size + liveNow.size + upcomingToday.size + incomingGames.size + finishedToday.size
}

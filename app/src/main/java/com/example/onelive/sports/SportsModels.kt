package com.example.onelive.sports

enum class MatchStatus { LIVE, UPCOMING, FINISHED }

enum class MatchDayTab(val label: String) {
    YESTERDAY("Yesterday"),
    TODAY("Today"),
    LIVE("Live"),
    TOMORROW("Tomorrow")
}

data class TeamSide(
    val id: String,
    val name: String,
    val shortName: String,
    val score: String,
    val logoUrl: String?
)

data class LiveMatch(
    val id: String,
    val leagueSlug: String,
    val leagueName: String,
    val status: MatchStatus,
    val statusClock: String,
    val startEpochMs: Long,
    val home: TeamSide,
    val away: TeamSide,
    val broadcastNames: List<String> = emptyList(),
    val venue: String? = null
)

data class LeagueItem(
    val slug: String,
    val name: String,
    val country: String,
    val region: String,
    val logoUrl: String?
)

data class StandingRow(
    val rank: Int,
    val teamName: String,
    val teamLogoUrl: String?,
    val played: Int,
    val wins: Int,
    val draws: Int,
    val losses: Int,
    val goalDiff: Int,
    val points: Int
)

data class MatchStatRow(
    val label: String,
    val homeValue: String,
    val awayValue: String,
    val homeRatio: Float
)

data class MatchEventDetail(
    val clock: String,
    val title: String,
    val isHome: Boolean,
    val isGoal: Boolean,
    val isRedCard: Boolean
)

data class LineupPlayer(
    val name: String,
    val jersey: String,
    val position: String,
    val starter: Boolean,
    val subbedIn: Boolean,
    val subbedOut: Boolean
)

data class MatchCenterData(
    val matchId: String,
    val stadium: String?,
    val broadcasts: List<String>,
    val stats: List<MatchStatRow>,
    val events: List<MatchEventDetail>,
    val homeLineup: List<LineupPlayer>,
    val awayLineup: List<LineupPlayer>
)

data class MatchesFeed(
    val liveNow: List<LiveMatch> = emptyList(),
    val today: List<LiveMatch> = emptyList(),
    val tomorrow: List<LiveMatch> = emptyList(),
    val yesterday: List<LiveMatch> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val updatedAtMs: Long = 0L
)

package com.example.onelive.sports

enum class MatchStatus { LIVE, UPCOMING, FINISHED }

enum class MatchDayTab(val label: String) {
    LIVE("Live"),
    TODAY("Today"),
    TOMORROW("Tomorrow"),
    YESTERDAY("Yesterday")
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
    val goalDiff: Int,
    val points: Int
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

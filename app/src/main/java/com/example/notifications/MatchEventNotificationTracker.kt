package com.example.notifications

import android.content.Context
import com.example.R
import com.example.data.preferences.AppPreferences
import com.example.data.sports.EventStatus
import com.example.data.sports.SportEvent
import com.example.data.sports.SportsFeedSnapshot
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/**
 * Diffs live sports snapshots to emit user-configured Android notifications
 * without flooding on initial startup, and coordinates background live monitoring.
 */
class MatchEventNotificationTracker(
    private val context: Context,
    private val notificationManager: SportSkyNotificationManager
) {
    internal data class ObservedMatchState(
        val status: EventStatus,
        val homeScore: Int,
        val awayScore: Int
    )

    private var seededInitialSnapshot = false
    private val previousStates = ConcurrentHashMap<String, ObservedMatchState>()

    fun onForegroundResumed() {
        val backgroundStates = LiveMatchBackgroundMonitor.onForegroundResumed(context)
        if (backgroundStates.isNotEmpty()) {
            previousStates.putAll(backgroundStates)
            seededInitialSnapshot = true
        }
    }

    fun scheduleBackgroundWatchIfNeeded(
        snapshot: SportsFeedSnapshot,
        prefs: AppPreferences,
        zone: ZoneId
    ) {
        LiveMatchBackgroundMonitor.scheduleOnBackground(
            context = context,
            snapshot = snapshot,
            prefs = prefs,
            zone = zone
        )
    }

    fun onSnapshotUpdated(snapshot: SportsFeedSnapshot, prefs: AppPreferences) {
        if (snapshot.isStale || snapshot.fetchedAtEpochMs == null) return

        val allEvents = (snapshot.liveNow + snapshot.upcomingToday + snapshot.finishedToday)
            .distinctBy { it.id }

        if (!seededInitialSnapshot) {
            allEvents.forEach { ev ->
                previousStates[ev.id] = ObservedMatchState(
                    status = ev.status,
                    homeScore = ev.homeTeam?.score?.toIntOrNull() ?: 0,
                    awayScore = ev.awayTeam?.score?.toIntOrNull() ?: 0
                )
            }
            seededInitialSnapshot = true
            return
        }

        for (ev in allEvents) {
            val currentHome = ev.homeTeam?.score?.toIntOrNull() ?: 0
            val currentAway = ev.awayTeam?.score?.toIntOrNull() ?: 0
            val prev = previousStates[ev.id]

            if (prev != null && prefs.notificationsEnabled && isTrackedEvent(ev, prefs)) {
                evaluateAndNotifyTransition(
                    context = context,
                    notificationManager = notificationManager,
                    ev = ev,
                    prev = prev,
                    currentHome = currentHome,
                    currentAway = currentAway,
                    prefs = prefs
                )
            }

            previousStates[ev.id] = ObservedMatchState(
                status = ev.status,
                homeScore = currentHome,
                awayScore = currentAway
            )
        }
    }

    internal companion object {
        fun evaluateAndNotifyTransition(
            context: Context,
            notificationManager: SportSkyNotificationManager,
            ev: SportEvent,
            prev: ObservedMatchState,
            currentHome: Int,
            currentAway: Int,
            prefs: AppPreferences
        ) {
            val isKickoff = prev.status == EventStatus.UPCOMING && ev.status == EventStatus.LIVE
            val isGoal = ev.status == EventStatus.LIVE &&
                (currentHome > prev.homeScore || currentAway > prev.awayScore)
            val isFullTime = prev.status == EventStatus.LIVE && ev.status == EventStatus.FINISHED

            when {
                isGoal && prefs.notifyGoalAlerts -> {
                    val title = context.getString(R.string.notif_goal_title, ev.title)
                    val body = context.getString(
                        R.string.notif_goal_body,
                        ev.homeTeam?.shortName ?: "Home",
                        currentHome,
                        currentAway,
                        ev.awayTeam?.shortName ?: "Away"
                    )
                    notificationManager.notifyGoalAlert(ev.id, title, body, prefs)
                }
                isKickoff && shouldNotifyKickoff(ev, prefs) -> {
                    val title = context.getString(R.string.notif_live_now_title, ev.title)
                    val body = ev.competitionName.ifBlank {
                        context.getString(R.string.notif_live_now_body)
                    }
                    notificationManager.notifyMatchStarting(ev.id, title, body, prefs)
                }
                isFullTime && prefs.notifyMatchResults -> {
                    val title = context.getString(R.string.notif_ft_title, ev.title)
                    val body = context.getString(
                        R.string.notif_ft_body,
                        ev.homeTeam?.shortName ?: "Home",
                        currentHome,
                        currentAway,
                        ev.awayTeam?.shortName ?: "Away"
                    )
                    notificationManager.notifyMatchResult(ev.id, title, body, prefs)
                }
            }
        }

        fun isTrackedEvent(ev: SportEvent, prefs: AppPreferences): Boolean {
            if (ev.id in prefs.remindedEventIds) return true
            val isTrackedClub = prefs.notifyFavoriteTeams && (
                prefs.isFavoriteTeam(ev.homeTeam?.name) ||
                    prefs.isFavoriteTeam(ev.homeTeam?.shortName) ||
                    prefs.isFavoriteTeam(ev.awayTeam?.name) ||
                    prefs.isFavoriteTeam(ev.awayTeam?.shortName)
                )
            if (isTrackedClub) return true
            return prefs.notifyFavoriteLeagues && ev.competitionName in prefs.pinnedLeagues
        }

        fun shouldNotifyKickoff(ev: SportEvent, prefs: AppPreferences): Boolean {
            if (!prefs.notifyMatchStarting) return false
            return isTrackedEvent(ev, prefs)
        }
    }
}

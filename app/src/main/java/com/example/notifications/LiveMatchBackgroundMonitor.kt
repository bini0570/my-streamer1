package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.network.isDeviceOnline
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.sports.EventStatus
import com.example.data.sports.SportEvent
import com.example.data.sports.SportType
import com.example.data.sports.SportsDateFilter
import com.example.data.sports.SportsFeedSnapshot
import com.example.data.sports.providers.EspnScoreboardClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.time.ZoneId
import java.util.concurrent.TimeUnit

@Serializable
data class BackgroundTrackedEvent(
    val eventId: String,
    val title: String,
    val competitionName: String,
    val leagueSlug: String,
    val startTimeEpochMs: Long,
    val status: EventStatus,
    val homeScore: Int,
    val awayScore: Int
)

@Serializable
data class BackgroundWatchState(
    val zoneId: String = ZoneId.systemDefault().id,
    val updatedAtEpochMs: Long = 0L,
    val entries: Map<String, BackgroundTrackedEvent> = emptyMap()
)

/**
 * Low-power background score watcher for tracked/followed/reminded live matches when the UI
 * is backgrounded or closed.
 *
 * - Only runs while at least 1 tracked match is LIVE or starting within 45 minutes.
 * - Fetches only the relevant ESPN league scoreboards (no LiveSoccerTV or image fetches).
 * - Syncs observed scores back into [MatchEventNotificationTracker] when returning to foreground
 *   so duplicate goal/FT notifications are never fired.
 */
object LiveMatchBackgroundMonitor {

    private const val ACTION_POLL_LIVE_SCORES = "com.example.action.POLL_BACKGROUND_LIVE_SCORES"
    private const val WATCH_FILENAME = "live_watch_state.json"
    private const val LIVE_POLL_INTERVAL_MS = 90_000L
    private const val NEAR_KICKOFF_WINDOW_MS = 45L * 60L * 1000L
    private const val UPCOMING_MAX_SLEEP_MS = 15L * 60L * 1000L
    private const val MAX_MATCH_AGE_MS = (3L * 60L + 30L) * 60L * 1000L // 3.5 hours

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun scheduleOnBackground(
        context: Context,
        snapshot: SportsFeedSnapshot,
        prefs: AppPreferences,
        zone: ZoneId,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val appContext = context.applicationContext
        if (!prefs.notificationsEnabled ||
            (!prefs.notifyGoalAlerts && !prefs.notifyMatchStarting && !prefs.notifyMatchResults) ||
            !SportSkyNotificationManager(appContext).canPostNotifications()
        ) {
            cancelAndClear(appContext)
            return
        }

        val candidates = (snapshot.liveNow + snapshot.upcomingToday).distinctBy { it.id }
        val watchEntries = buildWatchEntries(candidates, prefs, nowMs)
        if (watchEntries.isEmpty()) {
            cancelAndClear(appContext)
            return
        }

        writeWatchState(
            appContext,
            BackgroundWatchState(
                zoneId = zone.id,
                updatedAtEpochMs = nowMs,
                entries = watchEntries
            )
        )
        scheduleNextAlarm(appContext, watchEntries.values, nowMs)
    }

    internal fun onForegroundResumed(context: Context): Map<String, MatchEventNotificationTracker.ObservedMatchState> {
        val appContext = context.applicationContext
        cancelAlarm(appContext)
        val state = readWatchState(appContext) ?: return emptyMap()
        if (state.entries.isEmpty()) return emptyMap()
        return state.entries.mapValues { (_, entry) ->
            MatchEventNotificationTracker.ObservedMatchState(
                status = entry.status,
                homeScore = entry.homeScore,
                awayScore = entry.awayScore
            )
        }
    }

    internal fun buildWatchEntries(
        candidates: List<SportEvent>,
        prefs: AppPreferences,
        nowMs: Long
    ): Map<String, BackgroundTrackedEvent> {
        val out = LinkedHashMap<String, BackgroundTrackedEvent>()
        for (ev in candidates) {
            if (!MatchEventNotificationTracker.isTrackedEvent(ev, prefs)) continue
            val kickoffMs = ev.startTimeUtc.toEpochMilli()
            val isLive = ev.status == EventStatus.LIVE
            val isNearKickoff = ev.status == EventStatus.UPCOMING &&
                kickoffMs <= nowMs + NEAR_KICKOFF_WINDOW_MS &&
                kickoffMs >= nowMs - MAX_MATCH_AGE_MS
            if (!isLive && !isNearKickoff) continue

            val slug = ev.leagueSlug?.trim()?.takeIf { it.isNotEmpty() }
                ?: EspnScoreboardClient.resolveSoccerSlugByName(ev.competitionName)
                ?: "all"

            out[ev.id] = BackgroundTrackedEvent(
                eventId = ev.id,
                title = ev.title,
                competitionName = ev.competitionName,
                leagueSlug = slug,
                startTimeEpochMs = kickoffMs,
                status = ev.status,
                homeScore = ev.homeTeam?.score?.toIntOrNull() ?: 0,
                awayScore = ev.awayTeam?.score?.toIntOrNull() ?: 0
            )
        }
        return out
    }

    internal fun computeNextAlarmTriggerMs(
        entries: Collection<BackgroundTrackedEvent>,
        nowMs: Long
    ): Long? {
        if (entries.isEmpty()) return null
        val anyLive = entries.any { it.status == EventStatus.LIVE }
        if (anyLive) return nowMs + LIVE_POLL_INTERVAL_MS

        val earliestUpcoming = entries
            .filter { it.status == EventStatus.UPCOMING }
            .minOfOrNull { it.startTimeEpochMs }
            ?: return null

        val wakeAtKickoff = earliestUpcoming - 60_000L
        return wakeAtKickoff.coerceIn(nowMs + 45_000L, nowMs + UPCOMING_MAX_SLEEP_MS)
    }

    private fun scheduleNextAlarm(
        context: Context,
        entries: Collection<BackgroundTrackedEvent>,
        nowMs: Long
    ) {
        val triggerMs = computeNextAlarmTriggerMs(entries, nowMs) ?: run {
            cancelAlarm(context)
            return
        }
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context)
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pendingIntent)
        }
    }

    private fun cancelAndClear(context: Context) {
        cancelAlarm(context)
        runCatching { File(context.filesDir, WATCH_FILENAME).delete() }
    }

    private fun cancelAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context)
        runCatching {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, LiveScoreBackgroundReceiver::class.java).apply {
            action = ACTION_POLL_LIVE_SCORES
        }
        return PendingIntent.getBroadcast(
            context,
            90_421,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun readWatchState(context: Context): BackgroundWatchState? {
        return runCatching {
            val file = File(context.filesDir, WATCH_FILENAME)
            if (!file.exists()) return@runCatching null
            json.decodeFromString<BackgroundWatchState>(file.readText())
        }.getOrNull()
    }

    internal fun writeWatchState(context: Context, state: BackgroundWatchState) {
        runCatching {
            val file = File(context.filesDir, WATCH_FILENAME)
            val tmp = File(context.filesDir, "$WATCH_FILENAME.tmp")
            val encoded = json.encodeToString(state)
            tmp.writeText(encoded)
            if (!tmp.renameTo(file)) {
                file.writeText(encoded)
                tmp.delete()
            }
        }
    }
}

class LiveScoreBackgroundReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val state = LiveMatchBackgroundMonitor.readWatchState(appContext) ?: return@launch
                if (state.entries.isEmpty()) return@launch

                val prefs = AppPreferencesRepository(appContext).preferences.first()
                val notificationManager = SportSkyNotificationManager(appContext)
                if (!prefs.notificationsEnabled || !notificationManager.canPostNotifications()) {
                    return@launch
                }

                val nowMs = System.currentTimeMillis()
                val activeTracked = state.entries.filterValues { entry ->
                    nowMs - entry.startTimeEpochMs <= 4L * 60L * 60L * 1000L
                }
                if (activeTracked.isEmpty()) {
                    LiveMatchBackgroundMonitor.scheduleOnBackground(
                        appContext,
                        SportsFeedSnapshot(ethiopianDateIso = "", fetchedAtEpochMs = null, liveNow = emptyList(), upcomingToday = emptyList()),
                        prefs,
                        ZoneId.systemDefault()
                    )
                    return@launch
                }

                if (!isDeviceOnline(appContext)) {
                    LiveMatchBackgroundMonitor.writeWatchState(appContext, state.copy(updatedAtEpochMs = nowMs))
                    val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                    LiveMatchBackgroundMonitor.computeNextAlarmTriggerMs(activeTracked.values, nowMs)?.let { nextMs ->
                        val pi = PendingIntent.getBroadcast(
                            appContext,
                            90_421,
                            Intent(appContext, LiveScoreBackgroundReceiver::class.java).apply {
                                action = "com.example.action.POLL_BACKGROUND_LIVE_SCORES"
                            },
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        runCatching { alarmManager?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMs, pi) }
                    }
                    return@launch
                }

                val zone = runCatching { ZoneId.of(state.zoneId) }.getOrDefault(ZoneId.systemDefault())
                val today = SportsDateFilter.todayInZone(zone)
                val quickDates = SportsDateFilter.espnQuickTodayDateParams(today).reversed()

                val httpClient = OkHttpClient.Builder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(12, TimeUnit.SECONDS)
                    .build()
                val espnClient = EspnScoreboardClient(httpClient)

                val distinctSlugs = activeTracked.values.map { it.leagueSlug }.distinct()
                val needsGlobalFallback = distinctSlugs.any { it == "all" || it.isBlank() }
                val fetchedById = LinkedHashMap<String, SportEvent>()

                coroutineScope {
                    val slugCalls = distinctSlugs
                        .filter { it != "all" && it.isNotBlank() }
                        .take(5)
                        .map { slug ->
                            async {
                                espnClient.fetchTeamSportScoreboard(
                                    sportPath = "soccer",
                                    leagueSlug = slug,
                                    fallbackLeagueName = slug,
                                    sportType = SportType.FOOTBALL,
                                    todayEat = today,
                                    dateTokensOverride = quickDates
                                ).getOrNull().orEmpty()
                            }
                        }
                    val globalCall = if (needsGlobalFallback) {
                        async {
                            espnClient.fetchAllSoccerScoreboard(
                                todayEat = today,
                                dateTokensOverride = quickDates
                            ).getOrNull().orEmpty()
                        }
                    } else null

                    slugCalls.awaitAll().flatten().forEach { fetchedById[it.id] = it }
                    globalCall?.await()?.forEach { fetchedById.putIfAbsent(it.id, it) }
                }

                val nextEntries = LinkedHashMap<String, BackgroundTrackedEvent>(activeTracked)
                for ((eventId, prevEntry) in activeTracked) {
                    val fresh = fetchedById[eventId] ?: continue
                    val curHome = fresh.homeTeam?.score?.toIntOrNull() ?: 0
                    val curAway = fresh.awayTeam?.score?.toIntOrNull() ?: 0

                    MatchEventNotificationTracker.evaluateAndNotifyTransition(
                        context = appContext,
                        notificationManager = notificationManager,
                        ev = fresh,
                        prev = MatchEventNotificationTracker.ObservedMatchState(
                            status = prevEntry.status,
                            homeScore = prevEntry.homeScore,
                            awayScore = prevEntry.awayScore
                        ),
                        currentHome = curHome,
                        currentAway = curAway,
                        prefs = prefs
                    )

                    if (fresh.status == EventStatus.FINISHED || fresh.status == EventStatus.CANCELLED) {
                        nextEntries.remove(eventId)
                    } else {
                        nextEntries[eventId] = prevEntry.copy(
                            status = fresh.status,
                            homeScore = curHome,
                            awayScore = curAway
                        )
                    }
                }

                val snapshotLike = SportsFeedSnapshot(
                    ethiopianDateIso = today.toString(),
                    fetchedAtEpochMs = nowMs,
                    liveNow = nextEntries.values
                        .filter { it.status == EventStatus.LIVE }
                        .mapNotNull { fetchedById[it.eventId] ?: it.toMinimalSportEvent() },
                    upcomingToday = nextEntries.values
                        .filter { it.status == EventStatus.UPCOMING }
                        .mapNotNull { fetchedById[it.eventId] ?: it.toMinimalSportEvent() }
                )
                LiveMatchBackgroundMonitor.scheduleOnBackground(
                    context = appContext,
                    snapshot = snapshotLike,
                    prefs = prefs,
                    zone = zone,
                    nowMs = nowMs
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}

private fun BackgroundTrackedEvent.toMinimalSportEvent(): SportEvent {
    val parts = title.split(" vs ", ignoreCase = true)
    val homeName = parts.getOrNull(0)?.trim().orEmpty().ifEmpty { homeScore.toString() }
    val awayName = parts.getOrNull(1)?.trim().orEmpty().ifEmpty { awayScore.toString() }
    return SportEvent(
        id = eventId,
        sportType = SportType.FOOTBALL,
        competitionName = competitionName,
        leagueSlug = leagueSlug,
        title = title,
        startTimeUtc = java.time.Instant.ofEpochMilli(startTimeEpochMs),
        status = status,
        statusDetail = "",
        homeTeam = com.example.data.sports.TeamInfo("h", homeName, homeName, null, homeScore.toString()),
        awayTeam = com.example.data.sports.TeamInfo("a", awayName, awayName, null, awayScore.toString())
    )
}

package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.R
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.sports.SportEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class KickoffReminderScheduler(private val context: Context) {

    fun scheduleReminder(event: SportEvent, leadMinutes: Long = DEFAULT_LEAD_MINUTES) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val nowMs = System.currentTimeMillis()
        val kickoffMs = event.startTimeUtc.toEpochMilli()
        if (kickoffMs <= nowMs) return

        val idealTriggerMs = kickoffMs - leadMinutes * 60_000L
        val triggerMs = if (idealTriggerMs <= nowMs) {
            minOf(kickoffMs - 30_000L, nowMs + 2_000L).coerceAtLeast(nowMs + 1_000L)
        } else {
            idealTriggerMs
        }

        val pendingIntent = buildReminderPendingIntent(
            context = context,
            eventId = event.id,
            matchTitle = event.title,
            leagueName = event.competitionName
        )

        // Uses inexact setAndAllowWhileIdle so no SCHEDULE_EXACT_ALARM permission is required.
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pendingIntent)
        }
    }

    fun cancelReminder(eventId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildReminderPendingIntent(
            context = context,
            eventId = eventId,
            matchTitle = "",
            leagueName = ""
        )
        runCatching {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    companion object {
        const val DEFAULT_LEAD_MINUTES = 10L
        const val EXTRA_REMINDER_EVENT_ID = "extra_reminder_event_id"
        const val EXTRA_REMINDER_TITLE = "extra_reminder_title"
        const val EXTRA_REMINDER_LEAGUE = "extra_reminder_league"

        fun buildReminderPendingIntent(
            context: Context,
            eventId: String,
            matchTitle: String,
            leagueName: String
        ): PendingIntent {
            val intent = Intent(context, KickoffReminderReceiver::class.java).apply {
                action = "com.example.action.KICKOFF_REMINDER_$eventId"
                putExtra(EXTRA_REMINDER_EVENT_ID, eventId)
                putExtra(EXTRA_REMINDER_TITLE, matchTitle)
                putExtra(EXTRA_REMINDER_LEAGUE, leagueName)
            }
            return PendingIntent.getBroadcast(
                context,
                eventId.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}

class KickoffReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val eventId = intent.getStringExtra(KickoffReminderScheduler.EXTRA_REMINDER_EVENT_ID)
            ?.takeIf { it.isNotBlank() } ?: return
        val matchTitle = intent.getStringExtra(KickoffReminderScheduler.EXTRA_REMINDER_TITLE)
            ?.takeIf { it.isNotBlank() } ?: context.getString(R.string.app_name)
        val leagueName = intent.getStringExtra(KickoffReminderScheduler.EXTRA_REMINDER_LEAGUE).orEmpty()

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefsRepo = AppPreferencesRepository(context.applicationContext)
                val prefs = prefsRepo.preferences.first()
                if (prefs.isMatchStartingActive()) {
                    val body = if (leagueName.isNotBlank()) {
                        context.getString(R.string.notif_kickoff_soon_league_body, leagueName)
                    } else {
                        context.getString(R.string.notif_kickoff_soon_body)
                    }
                    SportSkyNotificationManager(context.applicationContext).notifyKickoffReminder(
                        eventId = eventId,
                        title = context.getString(R.string.notif_kickoff_soon_title, matchTitle),
                        body = body,
                        prefs = prefs
                    )
                }
                prefsRepo.removeRemindedEvents(setOf(eventId))
            } finally {
                pendingResult.finish()
            }
        }
    }
}

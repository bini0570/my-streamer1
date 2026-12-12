package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.preferences.AppPreferences

class SportSkyNotificationManager(private val context: Context) {

    fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val matchChannel = NotificationChannel(
            CHANNEL_MATCH_ALERTS,
            context.getString(R.string.notif_channel_matches),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_matches_desc)
            enableVibration(true)
        }

        val goalChannel = NotificationChannel(
            CHANNEL_GOAL_ALERTS,
            context.getString(R.string.notif_channel_goals),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_goals_desc)
            enableVibration(true)
        }

        nm.createNotificationChannels(listOf(matchChannel, goalChannel))
    }

    fun notifyKickoffReminder(
        eventId: String,
        title: String,
        body: String,
        prefs: AppPreferences
    ) {
        if (!prefs.isMatchStartingActive() || !canPostNotifications()) return
        ensureChannels()
        val silent = !prefs.matchNotificationSoundEnabled
        postNotification(
            channelId = CHANNEL_MATCH_ALERTS,
            notificationId = ("reminder_$eventId").hashCode(),
            title = title,
            body = body,
            silent = silent,
            vibrate = prefs.notificationVibrationEnabled,
            contentIntent = buildMatchPendingIntent(eventId)
        )
    }

    fun notifyMatchStarting(
        eventId: String,
        title: String,
        body: String,
        prefs: AppPreferences
    ) {
        if (!prefs.notificationsEnabled || !canPostNotifications()) return
        ensureChannels()
        val silent = !prefs.matchNotificationSoundEnabled
        postNotification(
            channelId = CHANNEL_MATCH_ALERTS,
            notificationId = ("kickoff_$eventId").hashCode(),
            title = title,
            body = body,
            silent = silent,
            vibrate = prefs.notificationVibrationEnabled,
            contentIntent = buildMatchPendingIntent(eventId)
        )
    }

    fun notifyGoalAlert(
        eventId: String,
        title: String,
        body: String,
        prefs: AppPreferences
    ) {
        if (!prefs.isGoalAlertsActive() || !canPostNotifications()) return
        ensureChannels()
        val silent = !prefs.goalAlertSoundEnabled
        postNotification(
            channelId = CHANNEL_GOAL_ALERTS,
            notificationId = ("goal_$eventId").hashCode(),
            title = title,
            body = body,
            silent = silent,
            vibrate = prefs.notificationVibrationEnabled,
            contentIntent = buildMatchPendingIntent(eventId)
        )
    }

    fun notifyMatchResult(
        eventId: String,
        title: String,
        body: String,
        prefs: AppPreferences
    ) {
        if (!prefs.isMatchResultsActive() || !canPostNotifications()) return
        ensureChannels()
        val silent = !prefs.matchNotificationSoundEnabled
        postNotification(
            channelId = CHANNEL_MATCH_ALERTS,
            notificationId = ("ft_$eventId").hashCode(),
            title = title,
            body = body,
            silent = silent,
            vibrate = prefs.notificationVibrationEnabled,
            contentIntent = buildMatchPendingIntent(eventId)
        )
    }

    private fun postNotification(
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        silent: Boolean,
        vibrate: Boolean,
        contentIntent: PendingIntent
    ) {
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_sportsky)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSilent(silent)

        if (!silent && vibrate) {
            builder.setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
        } else if (!silent) {
            builder.setDefaults(NotificationCompat.DEFAULT_SOUND)
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    private fun buildMatchPendingIntent(eventId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_EVENT_ID, eventId)
        }
        return PendingIntent.getActivity(
            context,
            eventId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CHANNEL_MATCH_ALERTS = "sportsky_match_alerts"
        const val CHANNEL_GOAL_ALERTS = "sportsky_goal_alerts"
        const val EXTRA_EVENT_ID = "extra_event_id"
    }
}

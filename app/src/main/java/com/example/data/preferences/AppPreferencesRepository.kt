package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sportSkyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sportsky_preferences"
)

enum class AspectRatioMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom");

    fun next(): AspectRatioMode = when (this) {
        FIT -> FILL
        FILL -> ZOOM
        ZOOM -> FIT
    }
}

enum class TimezoneMode(val label: String) {
    DEVICE("Device Local"),
    ADDIS_ABABA("Addis Ababa (EAT)")
}

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

data class AppPreferences(
    val dataSaverEnabled: Boolean = true,
    val autoLandscapeFullscreen: Boolean = true,
    val playerGesturesEnabled: Boolean = true,
    val defaultAspectRatio: AspectRatioMode = AspectRatioMode.FIT,
    val sportsRefreshSeconds: Int = 45,
    val timezoneMode: TimezoneMode = TimezoneMode.DEVICE,
    val showFinishedMatches: Boolean = true,
    val pinnedLeagues: Set<String> = emptySet(),
    val recentlyViewedLeagues: List<String> = emptyList(),
    val lastSelectedChannelId: String? = null,
    val customEpgUrl: String? = null,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    // Notifications: master switch + independent category controls
    val notificationsEnabled: Boolean = true,
    val notifyMatchStarting: Boolean = true,
    val notifyGoalAlerts: Boolean = true,
    val notifyMatchResults: Boolean = true,
    val notifyFavoriteTeams: Boolean = true,
    val notifyFavoriteLeagues: Boolean = true,
    // Sound & vibration controls
    val soundEnabled: Boolean = true,
    val matchNotificationSoundEnabled: Boolean = true,
    val goalAlertSoundEnabled: Boolean = true,
    val notificationVibrationEnabled: Boolean = true,
    // Followed clubs, kickoff reminders, and remembered preferred streams
    val favoriteTeams: Set<String> = emptySet(),
    val remindedEventIds: Set<String> = emptySet(),
    val preferredChannelUrls: List<String> = emptyList()
) {
    fun isMatchStartingActive(): Boolean = notificationsEnabled && notifyMatchStarting
    fun isGoalAlertsActive(): Boolean = notificationsEnabled && notifyGoalAlerts
    fun isMatchResultsActive(): Boolean = notificationsEnabled && notifyMatchResults
    fun isFavoriteTeamsActive(): Boolean = notificationsEnabled && notifyFavoriteTeams
    fun isFavoriteLeaguesActive(): Boolean = notificationsEnabled && notifyFavoriteLeagues

    fun isFavoriteTeam(teamName: String?): Boolean {
        val clean = teamName?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        return favoriteTeams.any { it.equals(clean, ignoreCase = true) }
    }
}

class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val DATA_SAVER = booleanPreferencesKey("data_saver_enabled")
        val AUTO_LANDSCAPE = booleanPreferencesKey("auto_landscape_fullscreen")
        val PLAYER_GESTURES = booleanPreferencesKey("player_gestures_enabled")
        val DEFAULT_ASPECT_RATIO = stringPreferencesKey("default_aspect_ratio")
        val SPORTS_REFRESH_SECONDS = intPreferencesKey("sports_refresh_seconds")
        val TIMEZONE_MODE = stringPreferencesKey("timezone_mode")
        val SHOW_FINISHED_MATCHES = booleanPreferencesKey("show_finished_matches")
        val PINNED_LEAGUES = stringSetPreferencesKey("pinned_leagues")
        val RECENTLY_VIEWED_LEAGUES = stringPreferencesKey("recently_viewed_leagues_ordered")
        val LAST_CHANNEL_ID = stringPreferencesKey("last_selected_channel_id")
        val CUSTOM_EPG_URL = stringPreferencesKey("custom_epg_url")
        val THEME_MODE = stringPreferencesKey("theme_mode")

        // Notifications
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val NOTIFY_MATCH_STARTING = booleanPreferencesKey("notify_match_starting")
        val NOTIFY_GOAL_ALERTS = booleanPreferencesKey("notify_goal_alerts")
        val NOTIFY_MATCH_RESULTS = booleanPreferencesKey("notify_match_results")
        val NOTIFY_FAVORITE_TEAMS = booleanPreferencesKey("notify_favorite_teams")
        val NOTIFY_FAVORITE_LEAGUES = booleanPreferencesKey("notify_favorite_leagues")

        // Sound & vibration
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val MATCH_NOTIFICATION_SOUND = booleanPreferencesKey("match_notification_sound_enabled")
        val GOAL_ALERT_SOUND = booleanPreferencesKey("goal_alert_sound_enabled")
        val NOTIFICATION_VIBRATION = booleanPreferencesKey("notification_vibration_enabled")

        // Favorites, reminders, and preferred channels
        val FAVORITE_TEAMS = stringSetPreferencesKey("favorite_teams")
        val REMINDED_EVENT_IDS = stringSetPreferencesKey("reminded_event_ids")
        val PREFERRED_CHANNEL_URLS = stringPreferencesKey("preferred_channel_urls_ordered")
    }

    val preferences: Flow<AppPreferences> = context.sportSkyDataStore.data.map { prefs ->
        val aspectRatio = prefs[Keys.DEFAULT_ASPECT_RATIO]
            ?.let { raw -> AspectRatioMode.entries.firstOrNull { it.name == raw } }
            ?: AspectRatioMode.FIT

        val tzMode = prefs[Keys.TIMEZONE_MODE]
            ?.let { raw -> TimezoneMode.entries.firstOrNull { it.name == raw } }
            ?: TimezoneMode.DEVICE

        val themeMode = prefs[Keys.THEME_MODE]
            ?.let { raw -> ThemeMode.entries.firstOrNull { it.name == raw } }
            ?: ThemeMode.LIGHT

        val recentSlugs = prefs[Keys.RECENTLY_VIEWED_LEAGUES]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.distinct()
            ?.take(MAX_RECENT_LEAGUES)
            ?: emptyList()

        AppPreferences(
            dataSaverEnabled = prefs[Keys.DATA_SAVER] ?: true,
            autoLandscapeFullscreen = prefs[Keys.AUTO_LANDSCAPE] ?: true,
            playerGesturesEnabled = prefs[Keys.PLAYER_GESTURES] ?: true,
            defaultAspectRatio = aspectRatio,
            sportsRefreshSeconds = (prefs[Keys.SPORTS_REFRESH_SECONDS] ?: 45).coerceIn(30, 60),
            timezoneMode = tzMode,
            showFinishedMatches = prefs[Keys.SHOW_FINISHED_MATCHES] ?: true,
            pinnedLeagues = prefs[Keys.PINNED_LEAGUES] ?: emptySet(),
            recentlyViewedLeagues = recentSlugs,
            lastSelectedChannelId = prefs[Keys.LAST_CHANNEL_ID],
            customEpgUrl = prefs[Keys.CUSTOM_EPG_URL]?.takeIf { it.isNotBlank() },
            themeMode = themeMode,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            notifyMatchStarting = prefs[Keys.NOTIFY_MATCH_STARTING] ?: true,
            notifyGoalAlerts = prefs[Keys.NOTIFY_GOAL_ALERTS] ?: true,
            notifyMatchResults = prefs[Keys.NOTIFY_MATCH_RESULTS] ?: true,
            notifyFavoriteTeams = prefs[Keys.NOTIFY_FAVORITE_TEAMS] ?: true,
            notifyFavoriteLeagues = prefs[Keys.NOTIFY_FAVORITE_LEAGUES] ?: true,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            matchNotificationSoundEnabled = prefs[Keys.MATCH_NOTIFICATION_SOUND] ?: true,
            goalAlertSoundEnabled = prefs[Keys.GOAL_ALERT_SOUND] ?: true,
            notificationVibrationEnabled = prefs[Keys.NOTIFICATION_VIBRATION] ?: true,
            favoriteTeams = prefs[Keys.FAVORITE_TEAMS] ?: emptySet(),
            remindedEventIds = prefs[Keys.REMINDED_EVENT_IDS] ?: emptySet(),
            preferredChannelUrls = prefs[Keys.PREFERRED_CHANNEL_URLS]
                ?.split("\n")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.distinct()
                ?.take(MAX_PREFERRED_CHANNELS)
                ?: emptyList()
        )
    }

    suspend fun setDataSaverEnabled(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.DATA_SAVER] = enabled }
    }

    suspend fun setAutoLandscapeFullscreen(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.AUTO_LANDSCAPE] = enabled }
    }

    suspend fun setPlayerGesturesEnabled(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.PLAYER_GESTURES] = enabled }
    }

    suspend fun setDefaultAspectRatio(mode: AspectRatioMode) {
        context.sportSkyDataStore.edit { it[Keys.DEFAULT_ASPECT_RATIO] = mode.name }
    }

    suspend fun setSportsRefreshSeconds(seconds: Int) {
        context.sportSkyDataStore.edit {
            it[Keys.SPORTS_REFRESH_SECONDS] = seconds.coerceIn(30, 60)
        }
    }

    suspend fun setTimezoneMode(mode: TimezoneMode) {
        context.sportSkyDataStore.edit { it[Keys.TIMEZONE_MODE] = mode.name }
    }

    suspend fun setShowFinishedMatches(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.SHOW_FINISHED_MATCHES] = enabled }
    }

    suspend fun togglePinnedLeague(leagueName: String) {
        context.sportSkyDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_LEAGUES] ?: emptySet()
            prefs[Keys.PINNED_LEAGUES] = if (leagueName in current) {
                current - leagueName
            } else {
                current + leagueName
            }
        }
    }

    suspend fun replacePinnedLeagues(leagues: Set<String>) {
        context.sportSkyDataStore.edit { prefs ->
            prefs[Keys.PINNED_LEAGUES] = leagues
        }
    }

    suspend fun recordRecentlyViewedLeague(leagueSlug: String) {
        val clean = leagueSlug.trim().lowercase()
        if (clean.isEmpty()) return
        context.sportSkyDataStore.edit { prefs ->
            val existing = prefs[Keys.RECENTLY_VIEWED_LEAGUES]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && !it.equals(clean, ignoreCase = true) }
                ?: emptyList()
            val updated = (listOf(clean) + existing).take(MAX_RECENT_LEAGUES)
            prefs[Keys.RECENTLY_VIEWED_LEAGUES] = updated.joinToString(",")
        }
    }

    suspend fun setLastSelectedChannelId(channelId: String?) {
        context.sportSkyDataStore.edit { prefs ->
            if (channelId == null) prefs.remove(Keys.LAST_CHANNEL_ID)
            else prefs[Keys.LAST_CHANNEL_ID] = channelId
        }
    }

    suspend fun setCustomEpgUrl(url: String?) {
        context.sportSkyDataStore.edit { prefs ->
            val cleaned = url?.trim()?.takeIf { it.isNotEmpty() }
            if (cleaned == null) prefs.remove(Keys.CUSTOM_EPG_URL)
            else prefs[Keys.CUSTOM_EPG_URL] = cleaned
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.sportSkyDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setNotifyMatchStarting(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.NOTIFY_MATCH_STARTING] = enabled }
    }

    suspend fun setNotifyGoalAlerts(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.NOTIFY_GOAL_ALERTS] = enabled }
    }

    suspend fun setNotifyMatchResults(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.NOTIFY_MATCH_RESULTS] = enabled }
    }

    suspend fun setNotifyFavoriteTeams(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.NOTIFY_FAVORITE_TEAMS] = enabled }
    }

    suspend fun setNotifyFavoriteLeagues(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.NOTIFY_FAVORITE_LEAGUES] = enabled }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setMatchNotificationSoundEnabled(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.MATCH_NOTIFICATION_SOUND] = enabled }
    }

    suspend fun setGoalAlertSoundEnabled(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.GOAL_ALERT_SOUND] = enabled }
    }

    suspend fun setNotificationVibrationEnabled(enabled: Boolean) {
        context.sportSkyDataStore.edit { it[Keys.NOTIFICATION_VIBRATION] = enabled }
    }

    suspend fun toggleFavoriteTeam(teamName: String) {
        val clean = teamName.trim()
        if (clean.isEmpty()) return
        context.sportSkyDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_TEAMS] ?: emptySet()
            val existingMatch = current.firstOrNull { it.equals(clean, ignoreCase = true) }
            prefs[Keys.FAVORITE_TEAMS] = if (existingMatch != null) {
                current - existingMatch
            } else {
                current + clean
            }
        }
    }

    suspend fun toggleRemindedEvent(eventId: String): Boolean {
        val clean = eventId.trim()
        if (clean.isEmpty()) return false
        var isNowReminded = false
        context.sportSkyDataStore.edit { prefs ->
            val current = prefs[Keys.REMINDED_EVENT_IDS] ?: emptySet()
            if (clean in current) {
                prefs[Keys.REMINDED_EVENT_IDS] = current - clean
                isNowReminded = false
            } else {
                prefs[Keys.REMINDED_EVENT_IDS] = current + clean
                isNowReminded = true
            }
        }
        return isNowReminded
    }

    suspend fun removeRemindedEvents(eventIds: Set<String>) {
        if (eventIds.isEmpty()) return
        context.sportSkyDataStore.edit { prefs ->
            val current = prefs[Keys.REMINDED_EVENT_IDS] ?: emptySet()
            val updated = current - eventIds
            if (updated != current) {
                prefs[Keys.REMINDED_EVENT_IDS] = updated
            }
        }
    }

    suspend fun recordPreferredChannelUrl(streamUrl: String) {
        val clean = streamUrl.trim()
        if (clean.isEmpty()) return
        context.sportSkyDataStore.edit { prefs ->
            val existing = prefs[Keys.PREFERRED_CHANNEL_URLS]
                ?.split("\n")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && it != clean }
                ?: emptyList()
            val updated = (listOf(clean) + existing).take(MAX_PREFERRED_CHANNELS)
            prefs[Keys.PREFERRED_CHANNEL_URLS] = updated.joinToString("\n")
        }
    }

    companion object {
        private const val MAX_RECENT_LEAGUES = 8
        private const val MAX_PREFERRED_CHANNELS = 40
    }
}

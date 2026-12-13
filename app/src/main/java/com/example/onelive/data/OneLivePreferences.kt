package com.example.onelive.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class PreferredEngine { AUTO, EXO, VLC }

data class OneLivePreferences(
    val preferredEngine: PreferredEngine = PreferredEngine.AUTO,
    val dataSaverEnabled: Boolean = false,
    val showBuiltInPlaylist: Boolean = true,
    val hideWebFeeds: Boolean = true,
    val pinnedLeagues: Set<String> = emptySet(),
    val remindedMatchIds: Set<String> = emptySet()
)

private val Context.oneLiveDataStore: DataStore<Preferences> by preferencesDataStore(name = "onelive_prefs")

class OneLivePreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.oneLiveDataStore

    private object Keys {
        val ENGINE = stringPreferencesKey("preferred_engine")
        val DATA_SAVER = booleanPreferencesKey("data_saver")
        val SHOW_BUILT_IN = booleanPreferencesKey("show_built_in_m3u")
        val HIDE_WEB_FEEDS = booleanPreferencesKey("hide_web_feeds")
        val PINNED_LEAGUES = stringSetPreferencesKey("pinned_leagues")
        val REMINDED_MATCHES = stringSetPreferencesKey("reminded_matches")
    }

    val preferences: Flow<OneLivePreferences> = dataStore.data.map { prefs ->
        OneLivePreferences(
            preferredEngine = prefs[Keys.ENGINE]?.let { name ->
                PreferredEngine.entries.firstOrNull { it.name == name }
            } ?: PreferredEngine.AUTO,
            dataSaverEnabled = prefs[Keys.DATA_SAVER] ?: false,
            showBuiltInPlaylist = prefs[Keys.SHOW_BUILT_IN] ?: true,
            hideWebFeeds = prefs[Keys.HIDE_WEB_FEEDS] ?: true,
            pinnedLeagues = prefs[Keys.PINNED_LEAGUES] ?: emptySet(),
            remindedMatchIds = prefs[Keys.REMINDED_MATCHES] ?: emptySet()
        )
    }

    suspend fun setPreferredEngine(engine: PreferredEngine) {
        dataStore.edit { it[Keys.ENGINE] = engine.name }
    }

    suspend fun setDataSaver(enabled: Boolean) {
        dataStore.edit { it[Keys.DATA_SAVER] = enabled }
    }

    suspend fun setShowBuiltInPlaylist(show: Boolean) {
        dataStore.edit { it[Keys.SHOW_BUILT_IN] = show }
    }

    suspend fun setHideWebFeeds(hide: Boolean) {
        dataStore.edit { it[Keys.HIDE_WEB_FEEDS] = hide }
    }

    suspend fun togglePinnedLeague(leagueName: String) {
        dataStore.edit { prefs ->
            val current = (prefs[Keys.PINNED_LEAGUES] ?: emptySet()).toMutableSet()
            if (!current.add(leagueName)) current.remove(leagueName)
            prefs[Keys.PINNED_LEAGUES] = current
        }
    }

    suspend fun toggleMatchReminder(eventId: String) {
        dataStore.edit { prefs ->
            val current = (prefs[Keys.REMINDED_MATCHES] ?: emptySet()).toMutableSet()
            if (!current.add(eventId)) current.remove(eventId)
            prefs[Keys.REMINDED_MATCHES] = current
        }
    }
}

package com.example.onelive.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.onelive.data.ChannelEntity
import com.example.onelive.data.OneLiveDatabase
import com.example.onelive.data.OneLivePreferences
import com.example.onelive.data.OneLivePreferencesRepository
import com.example.onelive.data.PlaylistEntity
import com.example.onelive.data.PlaylistImportResult
import com.example.onelive.data.PlaylistRepository
import com.example.onelive.data.PreferredEngine
import com.example.onelive.sports.EspnSportsClient
import com.example.onelive.sports.LeagueItem
import com.example.onelive.sports.LiveMatch
import com.example.onelive.sports.MatchesFeed
import com.example.onelive.sports.SmartChannelMatcher
import com.example.onelive.sports.StandingRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

sealed interface PlaylistImportUiState {
    data object Idle : PlaylistImportUiState
    data object Loading : PlaylistImportUiState
    data class Success(val message: String) : PlaylistImportUiState
    data class Error(val message: String) : PlaylistImportUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class OneLiveViewModel(application: Application) : AndroidViewModel(application) {

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val database = OneLiveDatabase.getInstance(application)
    private val playlistRepo = PlaylistRepository(application, database, httpClient)
    private val prefsRepo = OneLivePreferencesRepository(application)
    private val sportsClient = EspnSportsClient(application, httpClient)

    val preferences: StateFlow<OneLivePreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, OneLivePreferences())

    val playlists: StateFlow<List<PlaylistEntity>> = playlistRepo.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val channels: StateFlow<List<ChannelEntity>> = preferences
        .map { it.showBuiltInPlaylist }
        .flatMapLatest { includeBuiltIn -> playlistRepo.observeChannels(includeBuiltIn) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _matchesFeed = MutableStateFlow(MatchesFeed(isLoading = true))
    val matchesFeed: StateFlow<MatchesFeed> = _matchesFeed.asStateFlow()

    private val _worldLeagues = MutableStateFlow<List<LeagueItem>>(emptyList())
    val worldLeagues: StateFlow<List<LeagueItem>> = _worldLeagues.asStateFlow()

    private val _standingsRows = MutableStateFlow<List<StandingRow>>(emptyList())
    val standingsRows: StateFlow<List<StandingRow>> = _standingsRows.asStateFlow()

    private val _isLoadingStandings = MutableStateFlow(false)
    val isLoadingStandings: StateFlow<Boolean> = _isLoadingStandings.asStateFlow()

    private val _importState = MutableStateFlow<PlaylistImportUiState>(PlaylistImportUiState.Idle)
    val importState: StateFlow<PlaylistImportUiState> = _importState.asStateFlow()

    val matchedChannelsByMatchId: StateFlow<Map<String, List<ChannelEntity>>> =
        combine(_matchesFeed, channels) { feed, chList ->
            val relevant = (feed.liveNow + feed.today + feed.tomorrow).distinctBy { it.id }
            SmartChannelMatcher.matchAll(relevant, chList)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val matchLabelsByChannelId: StateFlow<Map<String, String>> =
        combine(_matchesFeed, matchedChannelsByMatchId) { feed, matchedMap ->
            val byId = (feed.liveNow + feed.today).associateBy { it.id }
            val labels = HashMap<String, String>()
            for ((matchId, chList) in matchedMap) {
                val m = byId[matchId] ?: continue
                val prefix = if (m.status == com.example.onelive.sports.MatchStatus.LIVE) "LIVE · " else ""
                val title = "$prefix${m.home.shortName} vs ${m.away.shortName}"
                for (ch in chList) {
                    labels.putIfAbsent(ch.id, title)
                }
            }
            labels
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    init {
        viewModelScope.launch {
            playlistRepo.ensureBuiltInPlaylistLoaded()
        }
        viewModelScope.launch {
            _worldLeagues.value = sportsClient.fetchWorldLeagues()
        }
        refreshSports()
    }

    fun refreshSports() {
        viewModelScope.launch {
            _matchesFeed.value = _matchesFeed.value.copy(isLoading = true, error = null)
            _matchesFeed.value = sportsClient.fetchMatchesFeed()
        }
    }

    fun toggleChannelFavorite(channel: ChannelEntity) {
        viewModelScope.launch {
            playlistRepo.toggleFavorite(channel.id, !channel.isFavorite)
        }
    }

    fun setChannelOffline(channelId: String, offline: Boolean) {
        viewModelScope.launch {
            playlistRepo.markOffline(channelId, offline)
        }
    }

    fun importPlaylistUrl(url: String) {
        viewModelScope.launch {
            _importState.value = PlaylistImportUiState.Loading
            _importState.value = when (val res = playlistRepo.importPlaylistUrl(url)) {
                is PlaylistImportResult.Success ->
                    PlaylistImportUiState.Success("Saved ${res.channelCount} channels (${res.playlistName})")
                is PlaylistImportResult.Error ->
                    PlaylistImportUiState.Error(res.message)
            }
        }
    }

    fun removeCustomPlaylist(playlistId: String) {
        viewModelScope.launch {
            playlistRepo.removePlaylist(playlistId)
        }
    }

    fun setPreferredEngine(engine: PreferredEngine) {
        viewModelScope.launch { prefsRepo.setPreferredEngine(engine) }
    }

    fun setDataSaver(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDataSaver(enabled) }
    }

    fun setShowBuiltInPlaylist(show: Boolean) {
        viewModelScope.launch { prefsRepo.setShowBuiltInPlaylist(show) }
    }

    fun setAutoPlayNext(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoPlayNext(enabled) }
    }

    fun togglePinnedLeague(name: String) {
        viewModelScope.launch { prefsRepo.togglePinnedLeague(name) }
    }

    fun toggleMatchReminder(eventId: String) {
        viewModelScope.launch { prefsRepo.toggleMatchReminder(eventId) }
    }

    fun loadStandings(leagueSlug: String) {
        viewModelScope.launch {
            _isLoadingStandings.value = true
            _standingsRows.value = sportsClient.fetchStandings(leagueSlug)
            _isLoadingStandings.value = false
        }
    }
}

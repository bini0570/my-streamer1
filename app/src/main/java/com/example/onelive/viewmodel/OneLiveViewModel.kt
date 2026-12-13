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
import com.example.onelive.safety.CrashShield
import com.example.onelive.sports.EspnSportsClient
import com.example.onelive.sports.LeagueItem
import com.example.onelive.sports.LiveMatch
import com.example.onelive.sports.MatchCenterData
import com.example.onelive.sports.MatchStatus
import com.example.onelive.sports.MatchesFeed
import com.example.onelive.sports.SmartChannelMatcher
import com.example.onelive.sports.StandingRow
import com.example.onelive.tvguide.MultiSourceTvGuideStore
import com.example.onelive.tvguide.SavedGuideEntry
import com.example.onelive.tvguide.TvGuideUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
        .connectTimeout(14, TimeUnit.SECONDS)
        .readTimeout(24, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val database = OneLiveDatabase.getInstance(application)
    private val playlistRepo = PlaylistRepository(application, database, httpClient)
    private val prefsRepo = OneLivePreferencesRepository(application)
    private val sportsClient = EspnSportsClient(application, httpClient)
    private val tvGuideStore = MultiSourceTvGuideStore(application, httpClient)

    val preferences: StateFlow<OneLivePreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, OneLivePreferences())

    val playlists: StateFlow<List<PlaylistEntity>> = playlistRepo.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val channels: StateFlow<List<ChannelEntity>> = preferences
        .map { it.showBuiltInPlaylist to it.hideWebFeeds }
        .distinctUntilChanged()
        .flatMapLatest { (includeBuiltIn, hideWebFeeds) ->
            playlistRepo.observeChannels(includeBuiltIn, hideWebFeeds)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val guideByKey: StateFlow<Map<String, SavedGuideEntry>> = tvGuideStore.guideByKey
    val tvGuideUiState: StateFlow<TvGuideUiState> = tvGuideStore.uiState

    private val _matchesFeed = MutableStateFlow(MatchesFeed(isLoading = true))
    val matchesFeed: StateFlow<MatchesFeed> = _matchesFeed.asStateFlow()

    private val _worldLeagues = MutableStateFlow<List<LeagueItem>>(emptyList())
    val worldLeagues: StateFlow<List<LeagueItem>> = _worldLeagues.asStateFlow()

    private val _standingsRows = MutableStateFlow<List<StandingRow>>(emptyList())
    val standingsRows: StateFlow<List<StandingRow>> = _standingsRows.asStateFlow()

    private val _isLoadingStandings = MutableStateFlow(false)
    val isLoadingStandings: StateFlow<Boolean> = _isLoadingStandings.asStateFlow()

    private val _selectedMatch = MutableStateFlow<LiveMatch?>(null)
    val selectedMatch: StateFlow<LiveMatch?> = _selectedMatch.asStateFlow()

    private val _matchCenterData = MutableStateFlow<MatchCenterData?>(null)
    val matchCenterData: StateFlow<MatchCenterData?> = _matchCenterData.asStateFlow()

    private val _isLoadingMatchCenter = MutableStateFlow(false)
    val isLoadingMatchCenter: StateFlow<Boolean> = _isLoadingMatchCenter.asStateFlow()

    private val _importState = MutableStateFlow<PlaylistImportUiState>(PlaylistImportUiState.Idle)
    val importState: StateFlow<PlaylistImportUiState> = _importState.asStateFlow()

    val matchedChannelsByMatchId: StateFlow<Map<String, List<ChannelEntity>>> =
        combine(_matchesFeed, channels, guideByKey) { feed, chList, guideMap ->
            val relevant = (feed.liveNow + feed.today + feed.tomorrow).distinctBy { it.id }
            SmartChannelMatcher.matchAll(relevant, chList, guideMap)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val matchLabelsByChannelId: StateFlow<Map<String, String>> =
        combine(_matchesFeed, matchedChannelsByMatchId) { feed, matchedMap ->
            val byId = (feed.liveNow + feed.today).associateBy { it.id }
            val labels = HashMap<String, String>()
            for ((matchId, chList) in matchedMap) {
                val m = byId[matchId] ?: continue
                val prefix = if (m.status == MatchStatus.LIVE) "LIVE · " else ""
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
        viewModelScope.launch(CrashShield.safeCoroutineHandler) {
            playlistRepo.ensureBuiltInPlaylistLoaded()
        }
        viewModelScope.launch(CrashShield.safeCoroutineHandler) {
            tvGuideStore.ensureDailyGuideSynced()
        }
        viewModelScope.launch(CrashShield.safeCoroutineHandler) {
            val leagues = sportsClient.fetchWorldLeagues()
            _worldLeagues.value = leagues
            leagues.firstOrNull()?.let { loadStandings(it.slug) }
        }
        refreshSports()
    }

    fun refreshSports() {
        viewModelScope.launch(CrashShield.safeCoroutineHandler) {
            _matchesFeed.value = _matchesFeed.value.copy(isLoading = true, error = null)
            _matchesFeed.value = sportsClient.fetchMatchesFeed()
        }
    }

    fun syncGlobalTvGuides(checkOnlyIncremental: Boolean = false) {
        viewModelScope.launch(CrashShield.safeCoroutineHandler) {
            tvGuideStore.syncAllSites(applyImmediately = !checkOnlyIncremental)
        }
    }

    fun applyPendingTvGuideUpdate() {
        viewModelScope.launch(CrashShield.safeCoroutineHandler) {
            tvGuideStore.applyPendingDiff()
        }
    }

    fun clearGuideAndImageCache() {
        viewModelScope.launch(Dispatchers.IO + CrashShield.safeCoroutineHandler) {
            runCatching { getApplication<Application>().cacheDir.deleteRecursively() }
            tvGuideStore.clearGuideCache()
            CrashShield.clearSavedCrash(getApplication())
        }
    }

    fun openMatchCenter(match: LiveMatch) {
        _selectedMatch.value = match
        _matchCenterData.value = null
        _isLoadingMatchCenter.value = true
        viewModelScope.launch(CrashShield.safeCoroutineHandler) {
            _matchCenterData.value = sportsClient.fetchMatchSummary(match)
            _isLoadingMatchCenter.value = false
        }
    }

    fun closeMatchCenter() {
        _selectedMatch.value = null
        _matchCenterData.value = null
    }

    fun toggleChannelFavorite(channel: ChannelEntity) {
        viewModelScope.launch(CrashShield.safeCoroutineHandler) {
            playlistRepo.toggleFavorite(channel.id, !channel.isFavorite)
        }
    }

    fun setChannelOffline(channelId: String, offline: Boolean) {
        viewModelScope.launch(CrashShield.safeCoroutineHandler) {
            playlistRepo.markOffline(channelId, offline)
        }
    }

    fun importPlaylistUrl(url: String) {
        viewModelScope.launch(CrashShield.safeCoroutineHandler) {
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
        viewModelScope.launch(CrashShield.safeCoroutineHandler) {
            playlistRepo.removePlaylist(playlistId)
        }
    }

    fun setPreferredEngine(engine: PreferredEngine) {
        viewModelScope.launch(CrashShield.safeCoroutineHandler) { prefsRepo.setPreferredEngine(engine) }
    }

    fun setDataSaver(enabled: Boolean) {
        viewModelScope.launch(CrashShield.safeCoroutineHandler) { prefsRepo.setDataSaver(enabled) }
    }

    fun setShowBuiltInPlaylist(show: Boolean) {
        viewModelScope.launch(CrashShield.safeCoroutineHandler) { prefsRepo.setShowBuiltInPlaylist(show) }
    }

    fun setHideWebFeeds(hide: Boolean) {
        viewModelScope.launch(CrashShield.safeCoroutineHandler) { prefsRepo.setHideWebFeeds(hide) }
    }

    fun togglePinnedLeague(name: String) {
        viewModelScope.launch(CrashShield.safeCoroutineHandler) { prefsRepo.togglePinnedLeague(name) }
    }

    fun toggleMatchReminder(eventId: String) {
        viewModelScope.launch(CrashShield.safeCoroutineHandler) { prefsRepo.toggleMatchReminder(eventId) }
    }

    fun loadStandings(leagueSlug: String) {
        viewModelScope.launch(CrashShield.safeCoroutineHandler) {
            _isLoadingStandings.value = true
            _standingsRows.value = sportsClient.fetchStandings(leagueSlug)
            _isLoadingStandings.value = false
        }
    }
}

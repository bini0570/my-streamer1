package com.example.onelive.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.onelive.player.MiniPlayerSession
import com.example.onelive.player.OneLivePlayerEngine
import com.example.onelive.player.OneLivePlayerScreen
import com.example.onelive.ui.components.PersistentMiniPlayer
import com.example.onelive.ui.screens.LeaguesDeckScreen
import com.example.onelive.ui.screens.LiveTvDeckScreen
import com.example.onelive.ui.screens.MatchesDeckScreen
import com.example.onelive.ui.screens.SettingsDeckScreen
import com.example.onelive.ui.theme.CobaltPrimary
import com.example.onelive.ui.theme.DeckBorder
import com.example.onelive.ui.theme.DeckSurface
import com.example.onelive.ui.theme.TextMuted
import com.example.onelive.ui.theme.deckBorder
import com.example.onelive.ui.theme.oneLiveDeckBackdrop
import com.example.onelive.viewmodel.OneLiveViewModel
import kotlinx.serialization.Serializable

@Serializable data object TvRoute
@Serializable data object MatchesRoute
@Serializable data object LeaguesRoute
@Serializable data object SettingsRoute
@Serializable data class PlayerRoute(
    val channelId: String,
    val matchId: String? = null,
    val subtitle: String? = null
)

internal enum class OneLiveTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    TV("Live TV", Icons.Filled.LiveTv, Icons.Outlined.LiveTv, "nav_tv"),
    MATCHES("Matches", Icons.Filled.SportsSoccer, Icons.Outlined.SportsSoccer, "nav_matches"),
    LEAGUES("Leagues", Icons.Filled.EmojiEvents, Icons.Outlined.EmojiEvents, "nav_leagues"),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

@Composable
fun OneLiveApp(
    viewModel: OneLiveViewModel,
    isInPipMode: Boolean,
    onEnterPip: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination

    val preferences by viewModel.preferences.collectAsState()
    val channels by viewModel.channels.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val matchesFeed by viewModel.matchesFeed.collectAsState()
    val worldLeagues by viewModel.worldLeagues.collectAsState()
    val standingsRows by viewModel.standingsRows.collectAsState()
    val isLoadingStandings by viewModel.isLoadingStandings.collectAsState()
    val importState by viewModel.importState.collectAsState()
    val matchedChannelsByMatchId by viewModel.matchedChannelsByMatchId.collectAsState()
    val matchLabelsByChannelId by viewModel.matchLabelsByChannelId.collectAsState()

    val appContext = LocalContext.current.applicationContext
    val sharedPlayer = remember(appContext) {
        OneLivePlayerEngine(
            context = appContext,
            httpClient = viewModel.httpClient,
            onChannelOffline = viewModel::setChannelOffline
        )
    }
    DisposableEffect(sharedPlayer) {
        onDispose { sharedPlayer.release() }
    }

    val playerState by sharedPlayer.state.collectAsState()
    val activeEngine by sharedPlayer.activeEngine.collectAsState()
    var miniSession by remember { mutableStateOf<MiniPlayerSession?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }

    val isPlayerRoute = destination?.hasRoute<PlayerRoute>() == true
    val showDock = !isPlayerRoute && !isInPipMode && !isFullscreen

    val activeTab = when {
        destination?.hasRoute<MatchesRoute>() == true -> OneLiveTab.MATCHES
        destination?.hasRoute<LeaguesRoute>() == true -> OneLiveTab.LEAGUES
        destination?.hasRoute<SettingsRoute>() == true -> OneLiveTab.SETTINGS
        else -> OneLiveTab.TV
    }

    val onSelectTab: (OneLiveTab) -> Unit = { tab ->
        val route: Any = when (tab) {
            OneLiveTab.TV -> TvRoute
            OneLiveTab.MATCHES -> MatchesRoute
            OneLiveTab.LEAGUES -> LeaguesRoute
            OneLiveTab.SETTINGS -> SettingsRoute
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .oneLiveDeckBackdrop()
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showDock) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val activeMini = miniSession?.takeIf { sharedPlayer.hasActiveSession() }
                        if (activeMini != null) {
                            PersistentMiniPlayer(
                                session = activeMini,
                                playerState = playerState,
                                activeEngine = activeEngine,
                                onExpand = {
                                    navController.navigate(
                                        PlayerRoute(
                                            channelId = activeMini.channelId,
                                            matchId = activeMini.matchId,
                                            subtitle = activeMini.subtitle
                                        )
                                    )
                                },
                                onTogglePlayPause = { sharedPlayer.togglePlayPause() },
                                onClose = {
                                    sharedPlayer.stopPlayback()
                                    miniSession = null
                                }
                            )
                        }
                        OneLiveBottomDock(
                            activeTab = activeTab,
                            onSelectTab = onSelectTab
                        )
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = TvRoute,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                composable<TvRoute> {
                    LiveTvDeckScreen(
                        channels = channels,
                        matchLabelsByChannelId = matchLabelsByChannelId,
                        onChannelClick = { ch ->
                            navController.navigate(PlayerRoute(channelId = ch.id))
                        },
                        onToggleFavorite = viewModel::toggleChannelFavorite
                    )
                }

                composable<MatchesRoute> {
                    MatchesDeckScreen(
                        feed = matchesFeed,
                        matchedChannelsByMatchId = matchedChannelsByMatchId,
                        remindedMatchIds = preferences.remindedMatchIds,
                        onRefresh = viewModel::refreshSports,
                        onWatchChannel = { match, ch ->
                            navController.navigate(
                                PlayerRoute(
                                    channelId = ch.id,
                                    matchId = match.id,
                                    subtitle = "${match.home.name} vs ${match.away.name}"
                                )
                            )
                        },
                        onToggleReminder = viewModel::toggleMatchReminder
                    )
                }

                composable<LeaguesRoute> {
                    LeaguesDeckScreen(
                        leagues = worldLeagues,
                        pinnedLeagues = preferences.pinnedLeagues,
                        standingsRows = standingsRows,
                        isLoadingStandings = isLoadingStandings,
                        onTogglePin = viewModel::togglePinnedLeague,
                        onSelectLeagueForStandings = { lg -> viewModel.loadStandings(lg.slug) }
                    )
                }

                composable<SettingsRoute> {
                    SettingsDeckScreen(
                        preferences = preferences,
                        playlists = playlists,
                        totalChannels = channels.size,
                        liveMatchCount = matchesFeed.liveNow.size,
                        importState = importState,
                        onSelectEngine = viewModel::setPreferredEngine,
                        onToggleDataSaver = viewModel::setDataSaver,
                        onToggleShowBuiltIn = viewModel::setShowBuiltInPlaylist,
                        onImportPlaylistUrl = viewModel::importPlaylistUrl,
                        onRemovePlaylist = viewModel::removeCustomPlaylist
                    )
                }

                composable<PlayerRoute> { entry ->
                    val args = entry.toRoute<PlayerRoute>()
                    OneLivePlayerScreen(
                        initialChannelId = args.channelId,
                        matchTitleSubtitle = args.subtitle,
                        matchId = args.matchId,
                        channels = channels,
                        preferredEngine = preferences.preferredEngine,
                        dataSaverEnabled = preferences.dataSaverEnabled,
                        isInPipMode = isInPipMode,
                        playerEngine = sharedPlayer,
                        onToggleFavorite = viewModel::toggleChannelFavorite,
                        onSessionUpdated = { miniSession = it },
                        onEnterPip = onEnterPip,
                        onFullscreenChanged = { isFullscreen = it },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}

@Composable
private fun OneLiveBottomDock(
    activeTab: OneLiveTab,
    onSelectTab: (OneLiveTab) -> Unit
) {
    Surface(
        color = DeckSurface,
        shape = RoundedCornerShape(22.dp),
        border = deckBorder(DeckBorder, 1.dp),
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("onelive_bottom_dock")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            OneLiveTab.entries.forEach { tab ->
                val selected = activeTab == tab
                val tint = if (selected) Color.White else TextMuted
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) CobaltPrimary else Color.Transparent)
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onSelectTab(tab) }
                        )
                        .padding(vertical = 7.dp)
                        .testTag(tab.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label,
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = tint
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

package com.example.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.data.network.ObserveNetworkRestored
import com.example.data.sports.SportsDateFilter
import com.example.player.ChannelStreamPlayerScreen
import com.example.player.LocalIsInPipMode
import com.example.player.MatchPlayerScreen
import com.example.player.MiniPlayerSession
import com.example.player.PersistentMiniPlayerBar
import com.example.player.PlayerManager
import com.example.ui.channels.ChannelsBrowserScreen
import com.example.ui.components.CloudflareChallengeBanner
import com.example.ui.components.CloudflareVerificationDialog
import com.example.ui.components.GlobalSearchSheet
import com.example.ui.components.LocalHasFixedTopBanner
import com.example.ui.components.PulsingLiveDot
import com.example.ui.components.TvGuideUpdateBanner
import com.example.ui.leagues.LeagueDetailsScreen
import com.example.ui.leagues.LeaguesScreen
import com.example.ui.leagues.PlayerProfileScreen
import com.example.ui.leagues.TeamProfileScreen
import com.example.ui.live.LiveScreen
import com.example.ui.settings.AboutSettingsScreen
import com.example.ui.settings.NotificationsSettingsScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SoundSettingsScreen
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.BroadcastCyanText
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastNavBar
import com.example.ui.theme.BroadcastObsidian
import com.example.ui.theme.BroadcastOnAccent
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.LuxuryGold
import com.example.ui.theme.RussoOneFamily
import com.example.ui.theme.arenaBackdrop
import com.example.ui.theme.glassSpecularBorder
import com.example.viewmodel.SportSkyViewModel
import com.example.viewmodel.TeamProfileUiState
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient

@Serializable data object LiveRoute
@Serializable data object LeaguesRoute
@Serializable data object SettingsRoute

@Serializable data class LeagueDetailRoute(
    val leagueSlug: String,
    val leagueName: String
)

@Serializable data class TeamProfileRoute(
    val leagueSlug: String,
    val teamId: String,
    val teamName: String
)

@Serializable data class PlayerProfileRoute(
    val leagueSlug: String,
    val playerId: String
)

@Serializable data object SettingsNotificationsRoute
@Serializable data object SettingsSoundRoute
@Serializable data object SettingsAboutRoute

@Serializable data class MatchPlayerRoute(
    val eventId: String,
    val initialChannelId: String? = null
)

@Serializable data object ChannelsRoute
@Serializable data class ChannelPlayerRoute(
    val channelId: String
)

internal enum class TopNavTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME(
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_tab_home"
    ),
    LEAGUES(
        labelRes = R.string.nav_leagues,
        selectedIcon = Icons.Filled.EmojiEvents,
        unselectedIcon = Icons.Outlined.EmojiEvents,
        testTag = "nav_tab_leagues"
    ),
    TV(
        labelRes = R.string.nav_tv,
        selectedIcon = Icons.Filled.LiveTv,
        unselectedIcon = Icons.Outlined.LiveTv,
        testTag = "nav_tab_tv"
    ),
    SETTINGS(
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings"
    )
}

@Composable
fun SportSkyApp(
    viewModel: SportSkyViewModel,
    httpClient: OkHttpClient,
    navController: NavHostController = rememberNavController(),
    pendingLaunchEventId: String? = null,
    onConsumePendingLaunchEvent: () -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val isInPip = LocalIsInPipMode.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val topSportsSnapshot by viewModel.sportsSnapshot.collectAsStateWithLifecycle()
    val allLeagueDirectory by viewModel.allLeagueDirectory.collectAsStateWithLifecycle()
    val cloudflareState by viewModel.cloudflareVerificationState.collectAsStateWithLifecycle()
    val tvGuideUpdateState by viewModel.tvGuideUpdateState.collectAsStateWithLifecycle()
    val activeChannels by viewModel.activeChannels.collectAsStateWithLifecycle()
    val globalMatchedChannels by viewModel.matchedChannelsByEventId.collectAsStateWithLifecycle()

    val appContext = LocalContext.current.applicationContext
    val sharedPlayerManager = remember(appContext, httpClient) {
        PlayerManager(
            context = appContext,
            httpClient = httpClient,
            onStreamReady = viewModel::onChannelReady,
            onStreamFailed = viewModel::onChannelFailed
        )
    }
    DisposableEffect(sharedPlayerManager) {
        onDispose { sharedPlayerManager.release() }
    }
    val miniPlaybackState by sharedPlayerManager.playbackState.collectAsStateWithLifecycle()
    val miniActiveEngine by sharedPlayerManager.activeEngine.collectAsStateWithLifecycle()
    var miniPlayerSession by remember { mutableStateOf<MiniPlayerSession?>(null) }
    var showGlobalSearch by remember { mutableStateOf(false) }

    var isPlayerFullscreen by remember { mutableStateOf(false) }

    val isLeaguesSection = destination?.hasRoute<LeaguesRoute>() == true ||
        destination?.hasRoute<LeagueDetailRoute>() == true ||
        destination?.hasRoute<TeamProfileRoute>() == true ||
        destination?.hasRoute<PlayerProfileRoute>() == true
    val isChannelsSection = destination?.hasRoute<ChannelsRoute>() == true ||
        destination?.hasRoute<ChannelPlayerRoute>() == true
    val isSettingsSection = destination?.hasRoute<SettingsRoute>() == true ||
        destination?.hasRoute<SettingsNotificationsRoute>() == true ||
        destination?.hasRoute<SettingsSoundRoute>() == true ||
        destination?.hasRoute<SettingsAboutRoute>() == true
    val isPlayerDestination = destination?.hasRoute<MatchPlayerRoute>() == true ||
        destination?.hasRoute<ChannelPlayerRoute>() == true
    val isFullscreenOrPip = isInPip || (isPlayerDestination && isPlayerFullscreen)

    val activeTab = when {
        isLeaguesSection -> TopNavTab.LEAGUES
        isChannelsSection -> TopNavTab.TV
        isSettingsSection -> TopNavTab.SETTINGS
        else -> TopNavTab.HOME
    }

    LaunchedEffect(pendingLaunchEventId) {
        val eventId = pendingLaunchEventId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        navController.navigate(MatchPlayerRoute(eventId))
        onConsumePendingLaunchEvent()
    }

    // Guarantee fullscreen flag resets if the user navigates away from the player
    LaunchedEffect(isPlayerDestination) {
        if (!isPlayerDestination) {
            isPlayerFullscreen = false
        }
    }

    // Auto-refresh live matches and EPG whenever internet returns
    ObserveNetworkRestored {
        viewModel.manualRefreshSports()
    }

    // Refresh live matches on foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    viewModel.startLivePolling()
                }
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopLivePolling()
        }
    }

    // Edge-to-edge Pitch Black architecture: Zero Fixed Top Bar (Hero & Studio headers melt under status bar);
    // Floating Glass Bottom Dock + Persistent Mini-Player stay docked across non-fullscreen views.
    val showTopBanner = false
    val showTopLevelNav = !isFullscreenOrPip

    val navigateToTopTab: (TopNavTab) -> Unit = { tab ->
        val route: Any = when (tab) {
            TopNavTab.HOME -> LiveRoute
            TopNavTab.LEAGUES -> LeaguesRoute
            TopNavTab.TV -> ChannelsRoute
            TopNavTab.SETTINGS -> SettingsRoute
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .arenaBackdrop()
    ) {
        val useNavigationRail = maxWidth >= 840.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (showTopLevelNav && useNavigationRail) {
                SportSkyNavigationRail(
                    activeTab = activeTab,
                    onSelectTab = navigateToTopTab
                )
            }

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    if (showTopBanner) {
                        SportSkyTopBanner(
                            liveCount = if (topSportsSnapshot.isStale) 0 else topSportsSnapshot.liveNow.size
                        )
                    }
                },
                bottomBar = {
                    if (showTopLevelNav) {
                        val activeMini = miniPlayerSession?.takeIf {
                            !isPlayerDestination && sharedPlayerManager.hasActiveSession()
                        }
                        if (activeMini != null || !useNavigationRail) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (activeMini != null) {
                                    PersistentMiniPlayerBar(
                                        session = activeMini,
                                        playbackState = miniPlaybackState,
                                        activeEngine = miniActiveEngine,
                                        onExpand = {
                                            if (activeMini.eventId != null) {
                                                navController.navigate(
                                                    MatchPlayerRoute(
                                                        eventId = activeMini.eventId,
                                                        initialChannelId = activeMini.channelId
                                                    )
                                                )
                                            } else {
                                                navController.navigate(
                                                    ChannelPlayerRoute(activeMini.channelId)
                                                )
                                            }
                                        },
                                        onTogglePlayPause = { sharedPlayerManager.togglePlayPause() },
                                        onClose = {
                                            sharedPlayerManager.stopPlayback()
                                            miniPlayerSession = null
                                        },
                                        modifier = Modifier
                                            .padding(bottom = 6.dp)
                                            .then(
                                                if (useNavigationRail) {
                                                    Modifier
                                                        .navigationBarsPadding()
                                                        .padding(bottom = 10.dp)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                    )
                                }
                                if (!useNavigationRail) {
                                    SportSkyBottomBar(
                                        activeTab = activeTab,
                                        onSelectTab = navigateToTopTab
                                    )
                                }
                            }
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) { innerPadding ->
                val needsBottomNavInsets = !isInPip && !isPlayerFullscreen &&
                    (!showTopLevelNav || useNavigationRail)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .then(
                            if (needsBottomNavInsets) Modifier.navigationBarsPadding() else Modifier
                        )
                ) {
                    AnimatedVisibility(
                        visible = !isFullscreenOrPip && cloudflareState.shouldShowBanner,
                        enter = expandVertically(tween(180, easing = M3EmphasizedDecelerate)) + fadeIn(tween(160)),
                        exit = shrinkVertically(tween(150, easing = M3StandardEasing)) + fadeOut(tween(120))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (!showTopBanner) Modifier.statusBarsPadding() else Modifier),
                            contentAlignment = Alignment.Center
                        ) {
                            CloudflareChallengeBanner(
                                state = cloudflareState,
                                onVerifyClick = viewModel::openCloudflareVerification,
                                onDismissClick = viewModel::dismissCloudflareBanner
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = !isFullscreenOrPip && tvGuideUpdateState.shouldShowBanner,
                        enter = expandVertically(tween(180, easing = M3EmphasizedDecelerate)) + fadeIn(tween(160)),
                        exit = shrinkVertically(tween(150, easing = M3StandardEasing)) + fadeOut(tween(120))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (!showTopBanner && !cloudflareState.shouldShowBanner) {
                                        Modifier.statusBarsPadding()
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            TvGuideUpdateBanner(
                                state = tvGuideUpdateState,
                                onUpdateClick = viewModel::applyTvGuideUpdate,
                                onDismissClick = viewModel::dismissTvGuideUpdateBanner
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        CompositionLocalProvider(LocalHasFixedTopBanner provides showTopBanner) {
                            NavHost(
                                navController = navController,
                                startDestination = LiveRoute,
                                enterTransition = {
                                    fadeIn(tween(150, easing = M3StandardEasing)) +
                                        scaleIn(tween(170, easing = M3StandardEasing), initialScale = 0.985f)
                                },
                                exitTransition = {
                                    fadeOut(tween(110, easing = M3StandardEasing))
                                },
                                popEnterTransition = {
                                    fadeIn(tween(140, easing = M3StandardEasing)) +
                                        scaleIn(tween(160, easing = M3StandardEasing), initialScale = 0.99f)
                                },
                                popExitTransition = {
                                    fadeOut(tween(100, easing = M3StandardEasing)) +
                                        scaleOut(tween(110, easing = M3StandardEasing), targetScale = 0.985f)
                                },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                composable<LiveRoute>(
                                    enterTransition = { fadeIn(tween(110, easing = M3StandardEasing)) },
                                    exitTransition = { fadeOut(tween(90, easing = M3StandardEasing)) }
                                ) {
                                    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
                                    val matchedChannelsByEventId by viewModel.matchedChannelsByEventId.collectAsStateWithLifecycle()

                                    LiveScreen(
                                        snapshot = topSportsSnapshot,
                                        preferences = preferences,
                                        matchedChannelsByEventId = matchedChannelsByEventId,
                                        leagueDirectory = allLeagueDirectory,
                                        onTogglePinLeague = viewModel::togglePinnedLeague,
                                        onManualRefresh = viewModel::manualRefreshSports,
                                        onMatchClick = { event ->
                                            navController.navigate(MatchPlayerRoute(event.id))
                                        },
                                        onWatchMatchChannel = { event, ch ->
                                            navController.navigate(MatchPlayerRoute(event.id, ch.id))
                                        },
                                        onToggleMatchReminder = viewModel::toggleMatchReminder,
                                        onOpenGlobalSearch = { showGlobalSearch = true },
                                        onWatchChannel = { ch ->
                                            navController.navigate(ChannelPlayerRoute(ch.id))
                                        }
                                    )
                                }

                                composable<LeaguesRoute>(
                                    enterTransition = { fadeIn(tween(110, easing = M3StandardEasing)) },
                                    exitTransition = { fadeOut(tween(90, easing = M3StandardEasing)) }
                                ) {
                                    val preferences by viewModel.preferences.collectAsStateWithLifecycle()

                                    LeaguesScreen(
                                        directory = allLeagueDirectory,
                                        snapshot = topSportsSnapshot,
                                        favoriteLeagues = preferences.pinnedLeagues,
                                        onLeagueClick = { item ->
                                            navController.navigate(
                                                LeagueDetailRoute(
                                                    leagueSlug = item.slug,
                                                    leagueName = item.name
                                                )
                                            )
                                        },
                                        onToggleFavoriteLeague = { item ->
                                            viewModel.togglePinnedLeague(item.name)
                                        },
                                        onRefresh = viewModel::manualRefreshSports,
                                        onOpenGlobalSearch = { showGlobalSearch = true }
                                    )
                                }

                                composable<LeagueDetailRoute> { entry ->
                                    val args = entry.toRoute<LeagueDetailRoute>()
                                    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
                                    val uiState by viewModel.leagueDetailsState.collectAsStateWithLifecycle()
                                    val isRefreshingLeague by viewModel.isRefreshingLeagueDetails.collectAsStateWithLifecycle()
                                    val activeZone = remember(preferences.timezoneMode) {
                                        SportsDateFilter.resolveZone(preferences.timezoneMode)
                                    }
                                    val directoryEntry = remember(args.leagueSlug, allLeagueDirectory) {
                                        allLeagueDirectory.firstOrNull {
                                            it.slug.equals(args.leagueSlug, ignoreCase = true)
                                        }
                                    }
                                    val favKey = directoryEntry?.name ?: args.leagueName
                                    val isFavorite = favKey in preferences.pinnedLeagues ||
                                        args.leagueSlug in preferences.pinnedLeagues

                                    LaunchedEffect(args.leagueSlug) {
                                        viewModel.loadLeagueDetails(
                                            leagueSlug = args.leagueSlug,
                                            leagueNameFallback = args.leagueName,
                                            forceRefresh = false
                                        )
                                    }

                                    LeagueDetailsScreen(
                                        leagueNameFallback = args.leagueName,
                                        leagueSlug = args.leagueSlug,
                                        directoryEntry = directoryEntry,
                                        uiState = uiState,
                                        isRefreshing = isRefreshingLeague,
                                        isFavorite = isFavorite,
                                        activeZone = activeZone,
                                        onBack = { navController.popBackStack() },
                                        onRefresh = {
                                            viewModel.loadLeagueDetails(
                                                leagueSlug = args.leagueSlug,
                                                leagueNameFallback = args.leagueName,
                                                forceRefresh = true
                                            )
                                        },
                                        onToggleFavorite = {
                                            viewModel.togglePinnedLeague(favKey)
                                        },
                                        onMatchClick = { event ->
                                            navController.navigate(MatchPlayerRoute(event.id))
                                        },
                                        onTeamClick = { teamId, teamName ->
                                            navController.navigate(
                                                TeamProfileRoute(
                                                    leagueSlug = args.leagueSlug,
                                                    teamId = teamId,
                                                    teamName = teamName
                                                )
                                            )
                                        }
                                    )
                                }

                                composable<TeamProfileRoute> { entry ->
                                    val args = entry.toRoute<TeamProfileRoute>()
                                    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
                                    val selectedSeason by viewModel.selectedLeagueSeason.collectAsStateWithLifecycle()
                                    val uiState by viewModel.teamProfileState.collectAsStateWithLifecycle()
                                    val activeZone = remember(preferences.timezoneMode) {
                                        SportsDateFilter.resolveZone(preferences.timezoneMode)
                                    }

                                    LaunchedEffect(args.leagueSlug, args.teamId, selectedSeason) {
                                        viewModel.loadTeamProfile(
                                            leagueSlug = args.leagueSlug,
                                            teamId = args.teamId,
                                            teamNameFallback = args.teamName,
                                            seasonLabel = selectedSeason,
                                            forceRefresh = false
                                        )
                                    }

                                    val loadedTeamName = (uiState as? TeamProfileUiState.Success)?.data?.teamName
                                    val isFavoriteTeam = remember(preferences.favoriteTeams, loadedTeamName, args.teamName) {
                                        preferences.isFavoriteTeam(loadedTeamName ?: args.teamName)
                                    }

                                    TeamProfileScreen(
                                        teamNameFallback = args.teamName,
                                        uiState = uiState,
                                        activeZone = activeZone,
                                        isFavoriteTeam = isFavoriteTeam,
                                        onToggleFavoriteTeam = viewModel::toggleFavoriteTeam,
                                        onBack = { navController.popBackStack() },
                                        onRefresh = {
                                            viewModel.loadTeamProfile(
                                                leagueSlug = args.leagueSlug,
                                                teamId = args.teamId,
                                                teamNameFallback = args.teamName,
                                                seasonLabel = selectedSeason,
                                                forceRefresh = true
                                            )
                                        },
                                        onPlayerClick = { bio ->
                                            viewModel.rememberPlayerBio(bio)
                                            navController.navigate(
                                                PlayerProfileRoute(
                                                    leagueSlug = args.leagueSlug,
                                                    playerId = bio.id
                                                )
                                            )
                                        },
                                        onMatchClick = { event ->
                                            navController.navigate(MatchPlayerRoute(event.id))
                                        }
                                    )
                                }

                                composable<PlayerProfileRoute> { entry ->
                                    val args = entry.toRoute<PlayerProfileRoute>()
                                    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
                                    val selectedSeason by viewModel.selectedLeagueSeason.collectAsStateWithLifecycle()
                                    val uiState by viewModel.playerProfileState.collectAsStateWithLifecycle()
                                    val activeZone = remember(preferences.timezoneMode) {
                                        SportsDateFilter.resolveZone(preferences.timezoneMode)
                                    }

                                    LaunchedEffect(args.leagueSlug, args.playerId, selectedSeason) {
                                        viewModel.loadPlayerProfile(
                                            leagueSlug = args.leagueSlug,
                                            playerId = args.playerId,
                                            seasonLabel = selectedSeason,
                                            forceRefresh = false
                                        )
                                    }

                                    PlayerProfileScreen(
                                        uiState = uiState,
                                        activeZone = activeZone,
                                        onBack = { navController.popBackStack() },
                                        onRefresh = {
                                            viewModel.loadPlayerProfile(
                                                leagueSlug = args.leagueSlug,
                                                playerId = args.playerId,
                                                seasonLabel = selectedSeason,
                                                forceRefresh = true
                                            )
                                        },
                                        onClubClick = { teamId, clubName ->
                                            navController.navigate(
                                                TeamProfileRoute(
                                                    leagueSlug = args.leagueSlug,
                                                    teamId = teamId,
                                                    teamName = clubName
                                                )
                                            )
                                        },
                                        onMatchClick = { event ->
                                            navController.navigate(MatchPlayerRoute(event.id))
                                        }
                                    )
                                }

                                composable<SettingsRoute>(
                                    enterTransition = { fadeIn(tween(110, easing = M3StandardEasing)) },
                                    exitTransition = { fadeOut(tween(90, easing = M3StandardEasing)) }
                                ) {
                                    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
                                    val customPlaylists by viewModel.customPlaylists.collectAsStateWithLifecycle()
                                    val customPlaylistLoadState by viewModel.customPlaylistLoadState.collectAsStateWithLifecycle()
                                    SettingsScreen(
                                        preferences = preferences,
                                        onOpenNotifications = { navController.navigate(SettingsNotificationsRoute) },
                                        onOpenSound = { navController.navigate(SettingsSoundRoute) },
                                        onOpenAbout = { navController.navigate(SettingsAboutRoute) },
                                        onToggleDataSaver = viewModel::setDataSaverEnabled,
                                        customPlaylists = customPlaylists,
                                        customPlaylistLoadState = customPlaylistLoadState,
                                        onLoadCustomPlaylistUrl = viewModel::loadCustomPlaylistUrl,
                                        onRemoveCustomPlaylist = viewModel::removeCustomPlaylist,
                                        tvGuideUpdateState = tvGuideUpdateState,
                                        onCheckTvGuideUpdates = viewModel::checkTvGuideForUpdates,
                                        onApplyTvGuideUpdate = viewModel::applyTvGuideUpdate,
                                        totalChannelCount = activeChannels.size,
                                        totalLeagueCount = allLeagueDirectory.size
                                    )
                                }

                                composable<SettingsNotificationsRoute> {
                                    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
                                    NotificationsSettingsScreen(
                                        preferences = preferences,
                                        onToggleAll = viewModel::setNotificationsEnabled,
                                        onToggleMatchStarting = viewModel::setNotifyMatchStarting,
                                        onToggleGoalAlerts = viewModel::setNotifyGoalAlerts,
                                        onToggleMatchResults = viewModel::setNotifyMatchResults,
                                        onToggleFavoriteTeams = viewModel::setNotifyFavoriteTeams,
                                        onToggleFavoriteLeagues = viewModel::setNotifyFavoriteLeagues,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable<SettingsSoundRoute> {
                                    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
                                    SoundSettingsScreen(
                                        preferences = preferences,
                                        onToggleAppSounds = viewModel::setSoundEnabled,
                                        onToggleMatchSound = viewModel::setMatchNotificationSoundEnabled,
                                        onToggleGoalSound = viewModel::setGoalAlertSoundEnabled,
                                        onToggleVibration = viewModel::setNotificationVibrationEnabled,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable<SettingsAboutRoute> {
                                    AboutSettingsScreen(
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                // Instant fade transition for match player (zero padding shift -> zero jump or flicker)
                                composable<MatchPlayerRoute>(
                                    enterTransition = { fadeIn(tween(90)) },
                                    exitTransition = { fadeOut(tween(80)) },
                                    popEnterTransition = { fadeIn(tween(90)) },
                                    popExitTransition = { fadeOut(tween(80)) }
                                ) { entry ->
                                    val args = entry.toRoute<MatchPlayerRoute>()
                                    val activeChannels by viewModel.activeChannels.collectAsStateWithLifecycle()
                                    val epgIndex by viewModel.epgIndex.collectAsStateWithLifecycle()
                                    val matchedChannelsByEventId by viewModel.matchedChannelsByEventId.collectAsStateWithLifecycle()
                                    val fetchingTvEventIds by viewModel.liveSoccerTvFetchingEventIds.collectAsStateWithLifecycle()
                                    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
                                    val extraLeagueEvents by viewModel.extraLeagueEvents.collectAsStateWithLifecycle()
                                    val fixtureList = remember(topSportsSnapshot, extraLeagueEvents) {
                                        (topSportsSnapshot.liveNow +
                                            topSportsSnapshot.upcomingToday +
                                            topSportsSnapshot.finishedToday +
                                            topSportsSnapshot.incomingGames +
                                            topSportsSnapshot.yesterdayGames +
                                            extraLeagueEvents).distinctBy { it.id }
                                    }
                                    MatchPlayerScreen(
                                        initialEventId = args.eventId,
                                        initialChannelId = args.initialChannelId,
                                        matches = fixtureList,
                                        allChannels = activeChannels,
                                        epgIndex = epgIndex,
                                        matchedChannelsByEventId = matchedChannelsByEventId,
                                        fetchingTvEventIds = fetchingTvEventIds,
                                        preferences = preferences,
                                        httpClient = httpClient,
                                        onBack = { navController.popBackStack() },
                                        onChannelReady = viewModel::onChannelReady,
                                        onChannelFailed = viewModel::onChannelFailed,
                                        onChannelSelected = viewModel::onChannelSelected,
                                        onToggleFavoriteTeam = viewModel::toggleFavoriteTeam,
                                        onToggleMatchReminder = viewModel::toggleMatchReminder,
                                        onFetchMatchSummary = viewModel::fetchMatchSummary,
                                        onEnsureTvCoverage = viewModel::ensureLiveSoccerTvCoverageForMatch,
                                        onFullscreenChanged = { isPlayerFullscreen = it },
                                        playerManagerOverride = sharedPlayerManager,
                                        onMiniPlayerSessionUpdate = { miniPlayerSession = it }
                                    )
                                }

                                composable<ChannelsRoute>(
                                    enterTransition = { fadeIn(tween(110, easing = M3StandardEasing)) },
                                    exitTransition = { fadeOut(tween(90, easing = M3StandardEasing)) }
                                ) {
                                    val todayStreamingSummary by viewModel.todayStreamingSummary.collectAsStateWithLifecycle()
                                    val tvChannels by viewModel.orderedTvChannels.collectAsStateWithLifecycle()
                                    val channelBrandIndex by viewModel.channelBrandIndex.collectAsStateWithLifecycle()
                                    ChannelsBrowserScreen(
                                        channels = tvChannels,
                                        epgIndex = viewModel.epgIndex.collectAsStateWithLifecycle().value,
                                        onChannelClick = { ch ->
                                            navController.navigate(ChannelPlayerRoute(ch.id))
                                        },
                                        onToggleFavoriteChannel = { ch ->
                                            viewModel.toggleFavoriteChannel(ch.id, !ch.isFavorite)
                                        },
                                        onBack = null,
                                        hasPlaylistChannels = tvChannels.isNotEmpty(),
                                        isLoadingMatches = topSportsSnapshot.isLoading,
                                        matchLabelsByChannelId = todayStreamingSummary.matchLabelsByChannelId,
                                        precomputedBrandIndex = channelBrandIndex,
                                        onOpenGlobalSearch = { showGlobalSearch = true }
                                    )
                                }

                                composable<ChannelPlayerRoute>(
                                    enterTransition = { fadeIn(tween(90)) },
                                    exitTransition = { fadeOut(tween(80)) },
                                    popEnterTransition = { fadeIn(tween(90)) },
                                    popExitTransition = { fadeOut(tween(80)) }
                                ) { entry ->
                                    val args = entry.toRoute<ChannelPlayerRoute>()
                                    val playerChannels by viewModel.orderedTvChannels.collectAsStateWithLifecycle()
                                    val epgIndex by viewModel.epgIndex.collectAsStateWithLifecycle()
                                    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
                                    ChannelStreamPlayerScreen(
                                        initialChannelId = args.channelId,
                                        allChannels = playerChannels,
                                        epgIndex = epgIndex,
                                        preferences = preferences,
                                        httpClient = httpClient,
                                        onBack = { navController.popBackStack() },
                                        onChannelReady = viewModel::onChannelReady,
                                        onChannelSelected = viewModel::onChannelSelected,
                                        onChannelFailed = viewModel::onChannelFailed,
                                        onToggleFavoriteChannel = { ch ->
                                            viewModel.toggleFavoriteChannel(ch.id, !ch.isFavorite)
                                        },
                                        onFullscreenChanged = { isPlayerFullscreen = it },
                                        playerManagerOverride = sharedPlayerManager,
                                        onMiniPlayerSessionUpdate = { miniPlayerSession = it }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showGlobalSearch && !isFullscreenOrPip) {
            val allSearchMatches = remember(topSportsSnapshot) {
                (topSportsSnapshot.liveNow +
                    topSportsSnapshot.upcomingToday +
                    topSportsSnapshot.finishedToday +
                    topSportsSnapshot.incomingGames +
                    topSportsSnapshot.yesterdayGames).distinctBy { it.id }
            }
            GlobalSearchSheet(
                matches = allSearchMatches,
                channels = activeChannels,
                leagues = allLeagueDirectory,
                matchedChannelsByEventId = globalMatchedChannels,
                onDismiss = { showGlobalSearch = false },
                onMatchClick = { ev ->
                    showGlobalSearch = false
                    navController.navigate(MatchPlayerRoute(ev.id))
                },
                onChannelClick = { ch ->
                    showGlobalSearch = false
                    navController.navigate(ChannelPlayerRoute(ch.id))
                },
                onLeagueClick = { item ->
                    showGlobalSearch = false
                    navController.navigate(
                        LeagueDetailRoute(
                            leagueSlug = item.slug,
                            leagueName = item.name
                        )
                    )
                }
            )
        }

        if (cloudflareState.isSheetVisible && !isFullscreenOrPip) {
            CloudflareVerificationDialog(
                state = cloudflareState,
                onDismiss = viewModel::dismissCloudflareVerification,
                onRetry = viewModel::retryCloudflareVerification,
                onBlockedError = viewModel::reportCloudflareBlockedError,
                onConfirmAccess = viewModel::confirmCloudflareVerification
            )
        }
    }
}

@Composable
internal fun SportSkyBottomBar(
    activeTab: TopNavTab,
    onSelectTab: (TopNavTab) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = BroadcastObsidian.copy(alpha = 0.94f),
            shape = RoundedCornerShape(30.dp),
            border = glassSpecularBorder(accentColor = LuxuryGold.copy(alpha = 0.35f), width = 0.95.dp),
            shadowElevation = 14.dp,
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxWidth()
                .testTag("sportsky_bottom_nav")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TopNavTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    val label = stringResource(tab.labelRes)
                    val tint by animateColorAsState(
                        targetValue = if (selected) BroadcastOnAccent else BroadcastTextTertiary,
                        animationSpec = tween(160),
                        label = "dock_tint_${tab.name}"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .then(
                                if (selected) {
                                    Modifier.background(
                                        Brush.linearGradient(
                                            colors = listOf(BroadcastEmerald, BroadcastBrightEmerald)
                                        )
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .selectable(
                                selected = selected,
                                role = Role.Tab,
                                onClick = { onSelectTab(tab) }
                            )
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag(tab.testTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = label,
                                tint = tint,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                    letterSpacing = if (selected) 0.2.sp else 0.sp,
                                    color = tint
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SportSkyNavigationRail(
    activeTab: TopNavTab,
    onSelectTab: (TopNavTab) -> Unit
) {
    Row(modifier = Modifier.fillMaxHeight()) {
        NavigationRail(
            containerColor = BroadcastNavBar,
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("sportsky_nav_rail")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TopNavTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    val label = stringResource(tab.labelRes)
                    NavigationRailItem(
                        selected = selected,
                        onClick = { onSelectTab(tab) },
                        icon = {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = label
                            )
                        },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = BroadcastCyanText,
                            selectedTextColor = BroadcastCyanText,
                            unselectedIconColor = BroadcastTextTertiary,
                            unselectedTextColor = BroadcastTextTertiary,
                            indicatorColor = BroadcastDeepEmerald
                        ),
                        modifier = Modifier.testTag(tab.testTag)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(0.75.dp)
                .padding(vertical = 8.dp)
                .background(BroadcastHairline)
        )
    }
}

/**
 * Apex Broadcast Studio Editorial Top Header Bar.
 */
@Composable
internal fun SportSkyTopBanner(liveCount: Int = 0) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(BroadcastNavBar, BroadcastNavBar.copy(alpha = 0.94f))
                )
            )
            .statusBarsPadding()
            .testTag("sportsky_top_banner")
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .height(54.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(11.dp),
                    border = BorderStroke(1.dp, BroadcastCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(BroadcastEmerald, BroadcastCyan)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SportsSoccer,
                            contentDescription = null,
                            tint = BroadcastOnAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "BINI ",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = RussoOneFamily,
                                fontSize = 16.5.sp,
                                letterSpacing = 0.6.sp,
                                color = BroadcastTextPrimary
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = "STREAM",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = RussoOneFamily,
                                fontSize = 16.5.sp,
                                letterSpacing = 0.6.sp,
                                color = BroadcastCyan
                            ),
                            maxLines = 1
                        )
                    }
                    Text(
                        text = "BROADCAST STUDIO",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            color = BroadcastTextTertiary
                        ),
                        maxLines = 1
                    )
                }
            }

            Surface(
                color = if (liveCount > 0) BroadcastCoral.copy(alpha = 0.16f) else BroadcastElevated,
                shape = CircleShape,
                border = BorderStroke(
                    0.85.dp,
                    if (liveCount > 0) BroadcastCoral.copy(alpha = 0.55f) else BroadcastCyan.copy(alpha = 0.35f)
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                ) {
                    if (liveCount > 0) {
                        PulsingLiveDot(size = 6.dp, color = BroadcastCoral)
                    } else {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(BroadcastCyan)
                        )
                    }
                    Text(
                        text = if (liveCount > 0) "$liveCount ON AIR" else stringResource(R.string.banner_live_football).uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                            letterSpacing = 0.8.sp,
                            color = if (liveCount > 0) BroadcastCoral else BroadcastCyanText
                        ),
                        maxLines = 1
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            BroadcastEmerald.copy(alpha = 0.65f),
                            BroadcastCyan.copy(alpha = 0.85f),
                            BroadcastEmerald.copy(alpha = 0.45f),
                            Color.Transparent
                        )
                    )
                )
        )
    }
}

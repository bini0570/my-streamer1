package com.example.onelive.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.onelive.player.OneLivePlayerEngine
import com.example.onelive.player.OneLiveVideoStage
import com.example.onelive.sports.SmartChannelMatcher
import com.example.onelive.ui.components.LivePulseDot
import com.example.onelive.ui.components.OneLiveIntroOverlay
import com.example.onelive.ui.screens.ChannelsSplitScreen
import com.example.onelive.ui.screens.LeaguesTableScreen
import com.example.onelive.ui.screens.MatchCenterScreen
import com.example.onelive.ui.screens.MatchesEditorialScreen
import com.example.onelive.ui.screens.SettingsListScreen
import com.example.onelive.ui.theme.CharcoalPanel
import com.example.onelive.ui.theme.HairlineGray
import com.example.onelive.ui.theme.InkMuted
import com.example.onelive.ui.theme.InkPrimary
import com.example.onelive.ui.theme.InkSecondary
import com.example.onelive.ui.theme.PaperWhite
import com.example.onelive.ui.theme.PearlCanvas
import com.example.onelive.ui.theme.VermilionRed
import com.example.onelive.ui.theme.VermilionSoft
import com.example.onelive.viewmodel.OneLiveViewModel
import kotlinx.coroutines.launch

internal enum class OneLiveSection(
    val title: String,
    val icon: ImageVector,
    val testTag: String
) {
    TV("Live TV", Icons.Filled.LiveTv, "section_tv"),
    SPORTS("Sports", Icons.Filled.SportsSoccer, "section_sports"),
    TABLES("Tables", Icons.Filled.EmojiEvents, "section_tables"),
    SETTINGS("Settings", Icons.Filled.Settings, "section_settings")
}

@Composable
fun OneLiveApp(
    viewModel: OneLiveViewModel,
    isInPipMode: Boolean,
    onEnterPip: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var showIntro by rememberSaveable { mutableStateOf(true) }
    var currentSection by rememberSaveable { mutableStateOf(OneLiveSection.TV) }
    var isFullscreen by remember { mutableStateOf(false) }

    val preferences by viewModel.preferences.collectAsState()
    val channels by viewModel.channels.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val matchesFeed by viewModel.matchesFeed.collectAsState()
    val worldLeagues by viewModel.worldLeagues.collectAsState()
    val standingsRows by viewModel.standingsRows.collectAsState()
    val isLoadingStandings by viewModel.isLoadingStandings.collectAsState()
    val selectedMatch by viewModel.selectedMatch.collectAsState()
    val matchCenterData by viewModel.matchCenterData.collectAsState()
    val isLoadingMatchCenter by viewModel.isLoadingMatchCenter.collectAsState()
    val importState by viewModel.importState.collectAsState()
    val guideByKey by viewModel.guideByKey.collectAsState()
    val tvGuideUiState by viewModel.tvGuideUiState.collectAsState()
    val matchedChannelsByMatchId by viewModel.matchedChannelsByMatchId.collectAsState()
    val matchLabelsByChannelId by viewModel.matchLabelsByChannelId.collectAsState()

    val lifecycleOwner = LocalLifecycleOwner.current
    val appContext = LocalContext.current.applicationContext
    val sharedPlayer = remember(appContext) {
        OneLivePlayerEngine(
            context = appContext,
            httpClient = viewModel.httpClient,
            onChannelOffline = viewModel::setChannelOffline
        )
    }
    DisposableEffect(sharedPlayer, lifecycleOwner, isInPipMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !isInPipMode) {
                sharedPlayer.pauseIfPlaying()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    DisposableEffect(sharedPlayer) {
        onDispose { sharedPlayer.release() }
    }

    val activeChannel by sharedPlayer.activeChannel.collectAsState()

    BackHandler(enabled = drawerState.isOpen || isFullscreen || selectedMatch != null || currentSection != OneLiveSection.TV) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            isFullscreen -> isFullscreen = false
            selectedMatch != null -> viewModel.closeMatchCenter()
            currentSection != OneLiveSection.TV -> currentSection = OneLiveSection.TV
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !showIntro && !isFullscreen && !isInPipMode,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = PaperWhite,
                drawerContentColor = InkPrimary,
                modifier = Modifier.width(276.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CharcoalPanel)
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LivePulseDot(size = 8.dp, color = VermilionRed)
                        Text(
                            text = "OneLive",
                            style = MaterialTheme.typography.headlineSmall.copy(color = Color.White, fontWeight = FontWeight.ExtraBold)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${channels.size} streams · ${matchesFeed.liveNow.size} live matches",
                        style = MaterialTheme.typography.bodySmall.copy(color = Color.White.copy(alpha = 0.72f))
                    )
                }

                Spacer(Modifier.height(8.dp))

                OneLiveSection.entries.forEach { sec ->
                    val selected = currentSection == sec && selectedMatch == null
                    val badge = when (sec) {
                        OneLiveSection.TV -> "${channels.size}"
                        OneLiveSection.SPORTS -> if (matchesFeed.liveNow.isNotEmpty()) "${matchesFeed.liveNow.size} LIVE" else "${matchesFeed.today.size}"
                        else -> null
                    }
                    NavigationDrawerItem(
                        label = {
                            Text(sec.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium))
                        },
                        icon = { Icon(sec.icon, contentDescription = null) },
                        badge = badge?.let { b ->
                            {
                                Text(
                                    text = b,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (sec == OneLiveSection.SPORTS && matchesFeed.liveNow.isNotEmpty()) VermilionRed else InkSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        },
                        selected = selected,
                        onClick = {
                            viewModel.closeMatchCenter()
                            currentSection = sec
                            scope.launch { drawerState.close() }
                        },
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = VermilionSoft,
                            selectedIconColor = VermilionRed,
                            selectedTextColor = VermilionRed,
                            unselectedIconColor = InkSecondary,
                            unselectedTextColor = InkPrimary
                        ),
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                            .testTag("drawer_${sec.testTag}")
                    )
                }
            }
        }
    ) {
        if (isFullscreen || isInPipMode) {
            // Fullscreen / PiP Video Theater (same player instance, 0ms reload)
            OneLiveVideoStage(
                playerEngine = sharedPlayer,
                channels = channels,
                isFullscreen = isFullscreen,
                isInPipMode = isInPipMode,
                onToggleFullscreen = { isFullscreen = it },
                onSelectChannel = { ch ->
                    sharedPlayer.playChannel(
                        channel = ch,
                        subtitle = matchLabelsByChannelId[ch.id],
                        preferredEngine = preferences.preferredEngine,
                        dataSaver = preferences.dataSaverEnabled
                    )
                },
                onToggleFavorite = viewModel::toggleChannelFavorite,
                onEnterPip = onEnterPip,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PearlCanvas)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Editorial Top Header + Underline Section Tabs (Zero Bottom Nav Bar)
                OneLiveTopHeader(
                    currentSection = currentSection,
                    liveMatchCount = matchesFeed.liveNow.size,
                    inMatchCenter = selectedMatch != null,
                    onOpenMenu = { scope.launch { drawerState.open() } },
                    onSelectSection = { sec ->
                        viewModel.closeMatchCenter()
                        currentSection = sec
                    }
                )

                // Docked Inline Top Video Stage whenever a stream is playing
                if (activeChannel != null) {
                    OneLiveVideoStage(
                        playerEngine = sharedPlayer,
                        channels = channels,
                        isFullscreen = false,
                        isInPipMode = false,
                        onToggleFullscreen = { isFullscreen = it },
                        onSelectChannel = { ch ->
                            sharedPlayer.playChannel(
                                channel = ch,
                                subtitle = matchLabelsByChannelId[ch.id],
                                preferredEngine = preferences.preferredEngine,
                                dataSaver = preferences.dataSaverEnabled
                            )
                        },
                        onToggleFavorite = viewModel::toggleChannelFavorite,
                        onEnterPip = onEnterPip
                    )
                }

                // Workspace below the Top Video Theater
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val activeMatch = selectedMatch
                    if (activeMatch != null) {
                        MatchCenterScreen(
                            match = activeMatch,
                            data = matchCenterData,
                            isLoading = isLoadingMatchCenter,
                            matchedChannels = matchedChannelsByMatchId[activeMatch.id].orEmpty(),
                            globalGuideEntry = SmartChannelMatcher.resolveGuideForMatch(activeMatch, guideByKey),
                            onBack = viewModel::closeMatchCenter,
                            onPlayChannel = { ch ->
                                sharedPlayer.playChannel(
                                    channel = ch,
                                    subtitle = "${activeMatch.home.shortName} vs ${activeMatch.away.shortName}",
                                    preferredEngine = preferences.preferredEngine,
                                    dataSaver = preferences.dataSaverEnabled
                                )
                            }
                        )
                    } else {
                        when (currentSection) {
                            OneLiveSection.TV -> ChannelsSplitScreen(
                                channels = channels,
                                activeChannelId = activeChannel?.id,
                                matchLabelsByChannelId = matchLabelsByChannelId,
                                onChannelClick = { ch ->
                                    sharedPlayer.playChannel(
                                        channel = ch,
                                        subtitle = matchLabelsByChannelId[ch.id],
                                        preferredEngine = preferences.preferredEngine,
                                        dataSaver = preferences.dataSaverEnabled
                                    )
                                },
                                onToggleFavorite = viewModel::toggleChannelFavorite
                            )

                            OneLiveSection.SPORTS -> MatchesEditorialScreen(
                                feed = matchesFeed,
                                matchedChannelsByMatchId = matchedChannelsByMatchId,
                                remindedMatchIds = preferences.remindedMatchIds,
                                guideUiState = tvGuideUiState,
                                onRefresh = viewModel::refreshSports,
                                onMatchClick = viewModel::openMatchCenter,
                                onWatchChannel = { match, ch ->
                                    sharedPlayer.playChannel(
                                        channel = ch,
                                        subtitle = "${match.home.shortName} vs ${match.away.shortName}",
                                        preferredEngine = preferences.preferredEngine,
                                        dataSaver = preferences.dataSaverEnabled
                                    )
                                },
                                onToggleReminder = viewModel::toggleMatchReminder,
                                onSyncTvGuide = { viewModel.syncGlobalTvGuides(checkOnlyIncremental = true) },
                                onApplyGuideUpdate = viewModel::applyPendingTvGuideUpdate
                            )

                            OneLiveSection.TABLES -> LeaguesTableScreen(
                                leagues = worldLeagues,
                                standingsRows = standingsRows,
                                isLoadingStandings = isLoadingStandings,
                                onSelectLeague = { lg -> viewModel.loadStandings(lg.slug) }
                            )

                            OneLiveSection.SETTINGS -> SettingsListScreen(
                                preferences = preferences,
                                playlists = playlists,
                                importState = importState,
                                tvGuideUiState = tvGuideUiState,
                                onSelectEngine = viewModel::setPreferredEngine,
                                onToggleDataSaver = viewModel::setDataSaver,
                                onToggleShowBuiltIn = viewModel::setShowBuiltInPlaylist,
                                onToggleHideWebFeeds = viewModel::setHideWebFeeds,
                                onImportPlaylistUrl = viewModel::importPlaylistUrl,
                                onRemovePlaylist = viewModel::removeCustomPlaylist,
                                onCheckGuideUpdates = { viewModel.syncGlobalTvGuides(checkOnlyIncremental = true) },
                                onApplyGuideUpdate = viewModel::applyPendingTvGuideUpdate,
                                onClearCaches = viewModel::clearGuideAndImageCache
                            )
                        }
                    }
                }
            }
        }
    }

    AnimatedVisibility(
        visible = showIntro && !isInPipMode,
        exit = fadeOut(animationSpec = tween(320)),
        modifier = Modifier.fillMaxSize()
    ) {
        OneLiveIntroOverlay(
            onFinished = { showIntro = false }
        )
    }
    }
}

@Composable
private fun OneLiveTopHeader(
    currentSection: OneLiveSection,
    liveMatchCount: Int,
    inMatchCenter: Boolean,
    onOpenMenu: () -> Unit,
    onSelectSection: (OneLiveSection) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PaperWhite)
            .testTag("onelive_top_header")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenMenu,
                modifier = Modifier
                    .size(38.dp)
                    .testTag("menu_drawer_btn")
            ) {
                Icon(Icons.Filled.Menu, contentDescription = "Menu", tint = InkPrimary)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "OneLive",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp,
                        color = InkPrimary
                    )
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(VermilionRed, CircleShape)
                )
            }

            Spacer(Modifier.weight(1f))

            if (liveMatchCount > 0) {
                Surface(
                    onClick = { onSelectSection(OneLiveSection.SPORTS) },
                    color = VermilionSoft,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        LivePulseDot(size = 5.dp, color = VermilionRed)
                        Text(
                            text = "$liveMatchCount LIVE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = VermilionRed,
                                fontWeight = FontWeight.ExtraBold
                            )
                        )
                    }
                }
            }

            IconButton(
                onClick = { onSelectSection(OneLiveSection.SETTINGS) },
                modifier = Modifier
                    .size(36.dp)
                    .testTag("header_settings_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Settings",
                    tint = if (currentSection == OneLiveSection.SETTINGS) VermilionRed else InkSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Top Navigation Strip (Live TV · Sports · Tables)
        val topTabs = listOf(OneLiveSection.TV, OneLiveSection.SPORTS, OneLiveSection.TABLES)
        Row(modifier = Modifier.fillMaxWidth()) {
            topTabs.forEach { tab ->
                val selected = !inMatchCenter && currentSection == tab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectSection(tab) }
                        .padding(top = 6.dp)
                        .testTag(tab.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = tab.title,
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = if (selected) VermilionRed else InkSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    )
                    Spacer(Modifier.height(7.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(if (selected) VermilionRed else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(color = HairlineGray, thickness = 0.85.dp)
    }
}

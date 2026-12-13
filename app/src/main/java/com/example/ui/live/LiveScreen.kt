package com.example.ui.live

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.cache.PermanentIconRequests
import com.example.data.local.entities.ChannelEntity
import com.example.data.preferences.AppPreferences
import com.example.data.sports.EventStatus
import com.example.data.sports.LeagueDirectoryItem
import com.example.data.sports.LeaguePriority
import com.example.data.sports.SportEvent
import com.example.data.sports.SportType
import com.example.data.sports.SportsDateFilter
import com.example.data.sports.SportsFeedSnapshot
import com.example.navigation.M3StandardEasing
import com.example.ui.components.ChannelLogoBox
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MatchCardShimmerSkeleton
import com.example.ui.components.MatchChannelPickerSheet
import com.example.ui.components.ProvideSharedLivePulse
import com.example.ui.components.PulsingLiveDot
import com.example.ui.components.TeamCrestImage
import com.example.ui.components.fotMobLeagueItems
import com.example.ui.theme.BroadcastAmber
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
import com.example.ui.theme.HeroPlumStart
import com.example.ui.theme.RussoOneFamily
import com.example.ui.theme.StudioSectionHeader
import com.example.ui.theme.glassSpecularBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class LiveFeedTab(val label: String, val testTag: String) {
    YESTERDAY("Yesterday", "tab_yesterday"),
    TODAY("Today", "tab_upcoming_today"),
    LIVE_NOW("Live", "tab_live_now"),
    TOMORROW("Tomorrow", "tab_tomorrow")
}

private data class QuickTvSpotlightItem(
    val channel: ChannelEntity,
    val event: SportEvent
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(
    snapshot: SportsFeedSnapshot,
    preferences: AppPreferences,
    matchedChannelsByEventId: Map<String, List<ChannelEntity>>,
    leagueDirectory: List<LeagueDirectoryItem> = emptyList(),
    onTogglePinLeague: (String) -> Unit,
    onManualRefresh: () -> Unit,
    onMatchClick: (SportEvent) -> Unit,
    onWatchMatchChannel: (SportEvent, ChannelEntity) -> Unit,
    modifier: Modifier = Modifier,
    onToggleMatchReminder: ((SportEvent) -> Unit)? = null,
    onOpenGlobalSearch: (() -> Unit)? = null,
    onWatchChannel: ((ChannelEntity) -> Unit)? = null
) {
    var pickerEvent by remember { mutableStateOf<SportEvent?>(null) }
    var showLeagueFilterSheet by remember { mutableStateOf(false) }
    var selectedLeagueChip by rememberSaveable { mutableStateOf("All") }
    var onTvOnly by rememberSaveable { mutableStateOf(false) }
    var collapsedLeagues by remember { mutableStateOf(emptySet<String>()) }
    var isPullRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(isPullRefreshing, snapshot.isLoading, snapshot.fetchedAtEpochMs) {
        if (isPullRefreshing && !snapshot.isLoading) {
            delay(250L)
            isPullRefreshing = false
        }
    }

    val pagerState = rememberPagerState(
        initialPage = LiveFeedTab.TODAY.ordinal,
        pageCount = { LiveFeedTab.entries.size }
    )
    val coroutineScope = rememberCoroutineScope()
    val activeFeedTab = LiveFeedTab.entries[pagerState.currentPage]

    val activeZone = remember(preferences.timezoneMode) {
        SportsDateFilter.resolveZone(preferences.timezoneMode)
    }
    val pinnedLeagues = preferences.pinnedLeagues
    val favoriteTeams = preferences.favoriteTeams
    val remindedIds = preferences.remindedEventIds

    val activeCompetitionNames = remember(
        snapshot.liveNow.size,
        snapshot.upcomingToday.size,
        snapshot.finishedToday.size,
        snapshot.incomingGames.size,
        snapshot.ethiopianDateIso
    ) {
        (snapshot.liveNow + snapshot.upcomingToday + snapshot.finishedToday + snapshot.incomingGames)
            .map { it.competitionName.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sortedWith(
                compareBy<String> { if (it in pinnedLeagues) 0 else 1 }
                    .thenBy { LeaguePriority.rankOf(it) }
                    .thenBy { it }
            )
    }

    fun matchesFilter(event: SportEvent): Boolean {
        if (onTvOnly && matchedChannelsByEventId[event.id].isNullOrEmpty()) return false
        return selectedLeagueChip == "All" ||
            event.competitionName.equals(selectedLeagueChip, ignoreCase = true)
    }

    val visibleYesterday = remember(snapshot.yesterdayGames, selectedLeagueChip, onTvOnly, matchedChannelsByEventId) {
        snapshot.yesterdayGames.filter(::matchesFilter)
    }
    val visibleLive = remember(snapshot.liveNow, selectedLeagueChip, onTvOnly, matchedChannelsByEventId) {
        snapshot.liveNow.filter(::matchesFilter)
    }
    val visibleUpcoming = remember(snapshot.upcomingToday, selectedLeagueChip, onTvOnly, matchedChannelsByEventId) {
        snapshot.upcomingToday.filter(::matchesFilter)
    }
    val visibleFinishedToday = remember(snapshot.finishedToday, selectedLeagueChip, onTvOnly, matchedChannelsByEventId) {
        snapshot.finishedToday.filter(::matchesFilter)
    }
    val visibleTomorrow = remember(snapshot.incomingGames, selectedLeagueChip, onTvOnly, matchedChannelsByEventId) {
        snapshot.incomingGames.filter(::matchesFilter)
    }
    val unifiedTodayEvents = remember(visibleLive, visibleUpcoming, visibleFinishedToday) {
        (visibleLive + visibleUpcoming + visibleFinishedToday).distinctBy { it.id }
    }

    // Featured top 5 hero matches for the DAZN edge-to-edge swipeable Hero Stage
    val heroFeaturedEvents = remember(snapshot.liveNow, snapshot.upcomingToday, matchedChannelsByEventId, pinnedLeagues) {
        val candidates = (snapshot.liveNow + snapshot.upcomingToday).distinctBy { it.id }
        candidates.sortedWith(
            compareBy<SportEvent> { if (it.isConfirmedLive) 0 else 1 }
                .thenByDescending { !matchedChannelsByEventId[it.id].isNullOrEmpty() }
                .thenBy { if (it.competitionName in pinnedLeagues) 0 else 1 }
                .thenBy { LeaguePriority.rankOf(it.competitionName) }
                .thenBy { it.startTimeUtc }
        ).take(5)
    }

    // Live TV Quick-Tune Rail right inside Home for active live games with matched channels
    val quickTvItems = remember(snapshot.liveNow, matchedChannelsByEventId) {
        val seenChannelIds = HashSet<String>()
        buildList {
            for (ev in snapshot.liveNow) {
                for (ch in matchedChannelsByEventId[ev.id].orEmpty()) {
                    if (seenChannelIds.add(ch.id)) {
                        add(QuickTvSpotlightItem(channel = ch, event = ev))
                    }
                    if (size >= 12) return@buildList
                }
            }
        }
    }

    val appContext = LocalContext.current.applicationContext
    val topCrestUrls = remember(visibleLive, visibleUpcoming) {
        buildList {
            visibleLive.forEach { ev ->
                ev.homeTeam?.logoUrl?.takeIf { it.isNotBlank() }?.let(::add)
                ev.awayTeam?.logoUrl?.takeIf { it.isNotBlank() }?.let(::add)
            }
            visibleUpcoming.take(14).forEach { ev ->
                ev.homeTeam?.logoUrl?.takeIf { it.isNotBlank() }?.let(::add)
                ev.awayTeam?.logoUrl?.takeIf { it.isNotBlank() }?.let(::add)
            }
        }.distinct().take(28)
    }
    LaunchedEffect(topCrestUrls) {
        if (topCrestUrls.isEmpty()) return@LaunchedEffect
        PermanentIconRequests.prefetchPermanentIcons(
            context = appContext,
            urls = topCrestUrls,
            sizePx = 72,
            maxToEnqueue = 28
        )
    }

    val scrollToTab: (LiveFeedTab) -> Unit = { target ->
        coroutineScope.launch {
            pagerState.animateScrollToPage(
                page = target.ordinal,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    ProvideSharedLivePulse(
        enabled = !snapshot.isStale && visibleLive.isNotEmpty(),
        snapshotFetchedAtMs = snapshot.fetchedAtEpochMs
    ) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Transparent),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ============================================================
            // FLOATING TRANSPARENT OVERLAY BAR (ZERO HEAVY TOP BAR WALL)
            // ============================================================
            Row(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("arena_top_overlay"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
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
                            tint = BroadcastObsidian,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "BINI ",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = RussoOneFamily,
                                fontSize = 15.5.sp,
                                letterSpacing = 0.5.sp,
                                color = BroadcastTextPrimary
                            )
                        )
                        Text(
                            text = "STREAM",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = RussoOneFamily,
                                fontSize = 15.5.sp,
                                letterSpacing = 0.5.sp,
                                color = BroadcastCyan
                            )
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val liveCount = if (snapshot.isStale) 0 else snapshot.liveNow.size
                    Surface(
                        onClick = { scrollToTab(LiveFeedTab.LIVE_NOW) },
                        color = if (liveCount > 0) BroadcastCoral.copy(alpha = 0.18f) else BroadcastSurface,
                        shape = CircleShape,
                        border = BorderStroke(
                            0.75.dp,
                            if (liveCount > 0) BroadcastCoral.copy(alpha = 0.55f) else BroadcastHairline
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            if (liveCount > 0) {
                                PulsingLiveDot(size = 5.5.dp, color = BroadcastCoral)
                            }
                            Text(
                                text = if (liveCount > 0) "$liveCount LIVE" else "VIP",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum",
                                    color = if (liveCount > 0) BroadcastCoral else BroadcastCyanText
                                )
                            )
                        }
                    }

                    if (onOpenGlobalSearch != null) {
                        Surface(
                            onClick = onOpenGlobalSearch,
                            color = BroadcastSurface,
                            shape = CircleShape,
                            border = glassSpecularBorder(width = 0.85.dp),
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("global_search_trigger")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = "Global Search",
                                    tint = BroadcastCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // ============================================================
            // DATE TIMELINE + LEAGUE PICKER SHEET TRIGGER + TV SWITCH
            // ============================================================
            Row(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StableDateSegmentedBar(
                    selectedTab = activeFeedTab,
                    counts = listOf(
                        visibleYesterday.size,
                        unifiedTodayEvents.size,
                        visibleLive.size,
                        visibleTomorrow.size
                    ),
                    hasLiveMatches = !snapshot.isStale && visibleLive.isNotEmpty(),
                    onSelectTab = scrollToTab,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    onClick = { showLeagueFilterSheet = true },
                    color = if (selectedLeagueChip != "All") BroadcastDeepEmerald else BroadcastSurface,
                    shape = CircleShape,
                    border = BorderStroke(
                        0.75.dp,
                        if (selectedLeagueChip != "All") BroadcastEmerald else BroadcastHairline
                    ),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("home_league_filter_trigger")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FilterList,
                            contentDescription = "Filter by league",
                            tint = if (selectedLeagueChip != "All") BroadcastBrightEmerald else BroadcastTextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        if (selectedLeagueChip != "All") {
                            Text(
                                text = selectedLeagueChip.take(10),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = BroadcastBrightEmerald
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }

                Surface(
                    onClick = { onTvOnly = !onTvOnly },
                    color = if (onTvOnly) BroadcastEmerald else BroadcastSurface,
                    shape = CircleShape,
                    border = BorderStroke(
                        0.75.dp,
                        if (onTvOnly) BroadcastEmerald else BroadcastHairline
                    ),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("live_on_tv_filter")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LiveTv,
                            contentDescription = "TV Ready Only",
                            tint = if (onTvOnly) BroadcastOnAccent else BroadcastCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "TV",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = if (onTvOnly) BroadcastOnAccent else BroadcastTextPrimary
                            )
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .height(2.5.dp)
            ) {
                AnimatedVisibility(
                    visible = snapshot.isLoading && snapshot.fetchedAtEpochMs != null,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(220))
                ) {
                    LinearProgressIndicator(
                        color = BroadcastEmerald,
                        trackColor = Color.Transparent,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // ============================================================
            // SWIPEABLE CINEMA FEED (HERO PAGER + TV RAIL + MATCHES)
            // ============================================================
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 0,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("live_date_pager")
            ) { pageIndex ->
                val currentTab = LiveFeedTab.entries[pageIndex]
                val tabEvents = when (currentTab) {
                    LiveFeedTab.YESTERDAY -> visibleYesterday
                    LiveFeedTab.TODAY -> unifiedTodayEvents
                    LiveFeedTab.LIVE_NOW -> visibleLive
                    LiveFeedTab.TOMORROW -> visibleTomorrow
                }
                val tabMatchedMap = if (currentTab == LiveFeedTab.YESTERDAY) emptyMap() else matchedChannelsByEventId
                val tabLeagues by produceState(
                    initialValue = if (tabEvents.size <= 100) {
                        groupEventsByLeague(tabEvents, tabMatchedMap, pinnedLeagues, favoriteTeams)
                    } else {
                        emptyList()
                    },
                    key1 = tabEvents,
                    key2 = tabMatchedMap,
                    key3 = Triple(currentTab, pinnedLeagues, favoriteTeams)
                ) {
                    value = if (tabEvents.size <= 100) {
                        groupEventsByLeague(tabEvents, tabMatchedMap, pinnedLeagues, favoriteTeams)
                    } else {
                        withContext(Dispatchers.Default) {
                            groupEventsByLeague(tabEvents, tabMatchedMap, pinnedLeagues, favoriteTeams)
                        }
                    }
                }

                PullToRefreshBox(
                    isRefreshing = isPullRefreshing,
                    onRefresh = {
                        isPullRefreshing = true
                        onManualRefresh()
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("live_matches_list"),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
                        verticalArrangement = Arrangement.Top,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val toggleCollapse: (String) -> Unit = { leagueName ->
                            collapsedLeagues = if (leagueName in collapsedLeagues) {
                                collapsedLeagues - leagueName
                            } else {
                                collapsedLeagues + leagueName
                            }
                        }
                        val handleWatchClick: (SportEvent, List<ChannelEntity>) -> Unit = { ev, chs ->
                            if (ev.isConfirmedLive) {
                                when {
                                    chs.size == 1 -> onWatchMatchChannel(ev, chs.first())
                                    chs.size > 1 -> pickerEvent = ev
                                    else -> onMatchClick(ev)
                                }
                            }
                        }
                        val cardModifier = Modifier
                            .widthIn(max = 720.dp)
                            .padding(horizontal = 16.dp)

                        // Offline / error banner
                        if (snapshot.errorMessage != null && snapshot.totalVisibleCount == 0 && !snapshot.isLoading) {
                            item(key = "offline_banner") {
                                Surface(
                                    color = BroadcastSurface,
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(0.75.dp, BroadcastHairline),
                                    modifier = cardModifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.WifiOff,
                                            contentDescription = null,
                                            tint = BroadcastAmber,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = snapshot.errorMessage,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = BroadcastTextSecondary
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            onClick = onManualRefresh,
                                            color = BroadcastDeepEmerald,
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = "Retry",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    color = BroadcastEmerald,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 1. Edge-to-Edge Swipeable Hero Stage (DAZN VIP Spotlight)
                        if (currentTab == LiveFeedTab.TODAY &&
                            heroFeaturedEvents.isNotEmpty() &&
                            selectedLeagueChip == "All" &&
                            !onTvOnly &&
                            !(snapshot.isLoading && snapshot.fetchedAtEpochMs == null)
                        ) {
                            item(key = "home_hero_stage", contentType = "hero_stage") {
                                ArenaHeroPagerStage(
                                    featured = heroFeaturedEvents,
                                    matchedChannelsByEventId = matchedChannelsByEventId,
                                    activeZone = activeZone,
                                    remindedEventIds = remindedIds,
                                    onMatchClick = onMatchClick,
                                    onWatchClick = handleWatchClick,
                                    onToggleReminder = onToggleMatchReminder,
                                    modifier = Modifier
                                        .widthIn(max = 720.dp)
                                        .fillMaxWidth()
                                        .padding(bottom = 14.dp)
                                )
                            }
                        }

                        // 2. Cinema Rail: Live TV Channels Right Now
                        if (currentTab == LiveFeedTab.TODAY &&
                            quickTvItems.isNotEmpty() &&
                            selectedLeagueChip == "All" &&
                            !(snapshot.isLoading && snapshot.fetchedAtEpochMs == null)
                        ) {
                            item(key = "home_live_tv_rail", contentType = "home_live_tv_rail") {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .widthIn(max = 720.dp)
                                        .fillMaxWidth()
                                        .padding(bottom = 14.dp)
                                ) {
                                    StudioSectionHeader(
                                        title = "Live TV Right Now",
                                        badge = "${quickTvItems.size} ON AIR",
                                        accentColor = BroadcastCyan,
                                        modifier = Modifier.padding(horizontal = 18.dp)
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(quickTvItems, key = { "qtv_${it.channel.id}_${it.event.id}" }) { entry ->
                                            HomeQuickTvCard(
                                                channel = entry.channel,
                                                matchTitle = entry.event.title,
                                                onClick = {
                                                    if (onWatchChannel != null) onWatchChannel(entry.channel)
                                                    else onWatchMatchChannel(entry.event, entry.channel)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Matches section header
                        item(key = "matches_header", contentType = "matches_header") {
                            Row(
                                modifier = cardModifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                StudioSectionHeader(
                                    title = if (selectedLeagueChip == "All") {
                                        stringResource(R.string.live_title)
                                    } else {
                                        selectedLeagueChip
                                    },
                                    badge = if (tabEvents.isNotEmpty()) "${tabEvents.size}" else null,
                                    accentColor = if (currentTab == LiveFeedTab.LIVE_NOW) BroadcastCoral else BroadcastEmerald,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selectedLeagueChip != "All") {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Reset",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = BroadcastCyanText
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { selectedLeagueChip = "All" }
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        if (snapshot.isLoading && snapshot.fetchedAtEpochMs == null) {
                            items(3, key = { "shimmer_$it" }) {
                                MatchCardShimmerSkeleton(
                                    modifier = cardModifier.padding(vertical = 6.dp)
                                )
                            }
                        } else if (tabLeagues.isEmpty()) {
                            item(key = "empty_${currentTab.name}") {
                                EmptyStatePanel(
                                    icon = Icons.Filled.SportsScore,
                                    title = when (currentTab) {
                                        LiveFeedTab.YESTERDAY -> "No games yesterday"
                                        LiveFeedTab.TODAY -> "No games today"
                                        LiveFeedTab.LIVE_NOW -> "No live games right now"
                                        LiveFeedTab.TOMORROW -> "No games tomorrow"
                                    },
                                    actionLabel = when {
                                        selectedLeagueChip != "All" -> "All leagues"
                                        currentTab != LiveFeedTab.TODAY && unifiedTodayEvents.isNotEmpty() -> "View Today"
                                        else -> "Refresh"
                                    },
                                    onAction = when {
                                        selectedLeagueChip != "All" -> ({ selectedLeagueChip = "All" })
                                        currentTab != LiveFeedTab.TODAY && unifiedTodayEvents.isNotEmpty() -> ({ scrollToTab(LiveFeedTab.TODAY) })
                                        else -> onManualRefresh
                                    },
                                    modifier = cardModifier.padding(vertical = 8.dp)
                                )
                            }
                        } else {
                            tabLeagues.forEach { (league, rows) ->
                                fotMobLeagueItems(
                                    sectionPrefix = "${currentTab.name.lowercase()}_top",
                                    competitionName = league,
                                    sportType = SportType.FOOTBALL,
                                    events = rows,
                                    zoneId = activeZone,
                                    showDateInBadge = false,
                                    showWatchColumn = currentTab != LiveFeedTab.YESTERDAY,
                                    favoriteTeams = favoriteTeams,
                                    remindedEventIds = remindedIds,
                                    isPinned = league in pinnedLeagues,
                                    isCollapsed = league in collapsedLeagues,
                                    onToggleCollapse = { toggleCollapse(league) },
                                    onTogglePin = { onTogglePinLeague(league) },
                                    onToggleReminder = onToggleMatchReminder,
                                    onMatchClick = onMatchClick,
                                    onWatchClick = handleWatchClick,
                                    itemModifier = cardModifier
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLeagueFilterSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showLeagueFilterSheet = false },
            sheetState = sheetState,
            containerColor = BroadcastSurface,
            contentColor = BroadcastTextPrimary,
            modifier = Modifier.testTag("home_league_picker_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Filter Competition",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = BroadcastTextPrimary
                    ),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                val allNames = listOf("All") + activeCompetitionNames
                allNames.take(18).forEach { name ->
                    val selected = selectedLeagueChip.equals(name, ignoreCase = true)
                    Surface(
                        onClick = {
                            selectedLeagueChip = name
                            showLeagueFilterSheet = false
                        },
                        color = if (selected) BroadcastDeepEmerald else BroadcastElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            0.75.dp,
                            if (selected) BroadcastEmerald else BroadcastHairline
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (name == "All") "All Competitions" else name,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) BroadcastBrightEmerald else BroadcastTextPrimary
                            ),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                        )
                    }
                }
            }
        }
    }

    val activeEvent = pickerEvent
    if (activeEvent != null) {
        MatchChannelPickerSheet(
            event = activeEvent,
            matchedChannels = matchedChannelsByEventId[activeEvent.id].orEmpty(),
            activeZone = activeZone,
            onDismiss = { pickerEvent = null },
            onMatchClick = onMatchClick,
            onWatchMatchChannel = onWatchMatchChannel
        )
    }
}

@Composable
private fun ArenaHeroPagerStage(
    featured: List<SportEvent>,
    matchedChannelsByEventId: Map<String, List<ChannelEntity>>,
    activeZone: java.time.ZoneId,
    remindedEventIds: Set<String>,
    onMatchClick: (SportEvent) -> Unit,
    onWatchClick: (SportEvent, List<ChannelEntity>) -> Unit,
    onToggleReminder: ((SportEvent) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val heroPager = rememberPagerState(pageCount = { featured.size })
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HorizontalPager(
            state = heroPager,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("arena_hero_pager")
        ) { idx ->
            val ev = featured[idx]
            val chs = matchedChannelsByEventId[ev.id].orEmpty()
            val home = ev.homeTeam
            val away = ev.awayTeam
            val isLive = ev.isConfirmedLive
            val isReminded = ev.id in remindedEventIds
            val minuteOrTime = if (isLive) {
                ev.statusDetail.ifBlank { ev.clockDisplay ?: "LIVE" }
            } else {
                SportsDateFilter.formatTime(ev.startTimeUtc, activeZone, includeZoneSuffix = false)
            }

            Surface(
                onClick = { onMatchClick(ev) },
                color = BroadcastSurface,
                shape = RoundedCornerShape(24.dp),
                border = glassSpecularBorder(
                    accentColor = if (isLive) BroadcastCoral else BroadcastCyan,
                    width = 1.dp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("arena_hero_card_${ev.id}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    if (isLive) BroadcastCoral.copy(alpha = 0.22f) else HeroPlumStart,
                                    BroadcastSurface
                                )
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = ev.competitionName.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.9.sp,
                                color = BroadcastCyanText
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!isLive && onToggleReminder != null) {
                                IconButton(
                                    onClick = { onToggleReminder(ev) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isReminded) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
                                        contentDescription = "Reminder",
                                        tint = if (isReminded) BroadcastAmber else BroadcastTextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Surface(
                                color = if (isLive) BroadcastCoral.copy(alpha = 0.2f) else BroadcastElevated,
                                shape = CircleShape,
                                border = BorderStroke(
                                    0.75.dp,
                                    if (isLive) BroadcastCoral.copy(alpha = 0.6f) else BroadcastHairline
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                ) {
                                    if (isLive) {
                                        PulsingLiveDot(size = 5.5.dp, color = BroadcastCoral)
                                    }
                                    Text(
                                        text = minuteOrTime,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFeatureSettings = "tnum",
                                            color = if (isLive) BroadcastCoral else BroadcastTextPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }

                    if (home != null && away != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(BroadcastElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TeamCrestImage(
                                        logoUrl = home.logoUrl,
                                        fallbackName = home.shortName,
                                        size = 40.dp
                                    )
                                }
                                Text(
                                    text = home.shortName.ifBlank { home.name },
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = BroadcastTextPrimary
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                if (isLive && home.score != null && away.score != null) {
                                    Text(
                                        text = "${home.score} : ${away.score}",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFeatureSettings = "tnum",
                                            color = BroadcastTextPrimary
                                        )
                                    )
                                } else {
                                    Text(
                                        text = "VS",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 1.4.sp,
                                            color = BroadcastCyan
                                        )
                                    )
                                    Text(
                                        text = SportsDateFilter.formatCompactDate(
                                            ev.startTimeUtc.atZone(activeZone).toLocalDate()
                                        ).uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = BroadcastTextTertiary
                                        )
                                    )
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(BroadcastElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TeamCrestImage(
                                        logoUrl = away.logoUrl,
                                        fallbackName = away.shortName,
                                        size = 40.dp
                                    )
                                }
                                Text(
                                    text = away.shortName.ifBlank { away.name },
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = BroadcastTextPrimary
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isLive && chs.isNotEmpty()) {
                            Button(
                                onClick = { onWatchClick(ev, chs) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BroadcastEmerald,
                                    contentColor = BroadcastOnAccent
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Watch Live · ${chs.first().name}",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Surface(
                                color = BroadcastElevated,
                                shape = CircleShape,
                                border = BorderStroke(0.75.dp, BroadcastHairline),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (chs.isNotEmpty()) {
                                        "${chs.size} TV channels lined up · Tap for Match Center"
                                    } else {
                                        "Tap for Stats, Standings & Lineups"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (chs.isNotEmpty()) BroadcastCyanText else BroadcastTextSecondary,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (featured.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(featured.size) { index ->
                    val active = heroPager.currentPage == index
                    Box(
                        modifier = Modifier
                            .width(if (active) 18.dp else 6.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(if (active) BroadcastCyan else BroadcastHairline)
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeQuickTvCard(
    channel: ChannelEntity,
    matchTitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = BroadcastSurface,
        shape = RoundedCornerShape(16.dp),
        border = glassSpecularBorder(accentColor = BroadcastCyan.copy(alpha = 0.7f), width = 0.8.dp),
        modifier = Modifier
            .width(156.dp)
            .testTag("home_quick_tv_${channel.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                ChannelLogoBox(
                    logoUrl = channel.logoUrl,
                    channelName = channel.name,
                    size = 34.dp,
                    cornerRadius = 9.dp
                )
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(BroadcastEmerald),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Watch",
                        tint = BroadcastOnAccent,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = BroadcastTextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = matchTitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        color = BroadcastCyanText
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StableDateSegmentedBar(
    selectedTab: LiveFeedTab,
    counts: List<Int>,
    hasLiveMatches: Boolean,
    onSelectTab: (LiveFeedTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .testTag("date_split_tabs")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
        ) {
            val tabCount = LiveFeedTab.entries.size
            val segmentWidth = maxWidth / tabCount
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * selectedTab.ordinal,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "date_tab_indicator_offset"
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiveFeedTab.entries.forEachIndexed { index, tab ->
                    val selected = selectedTab == tab
                    val count = counts.getOrElse(index) { 0 }
                    val isLiveDot = tab == LiveFeedTab.LIVE_NOW && hasLiveMatches
                    val labelColor by animateColorAsState(
                        targetValue = if (selected) BroadcastTextPrimary else BroadcastTextTertiary,
                        animationSpec = tween(160, easing = M3StandardEasing),
                        label = "date_tab_label_${tab.name}"
                    )

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelectTab(tab) }
                            )
                            .testTag(tab.testTag),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isLiveDot) {
                            PulsingLiveDot(size = 4.5.dp, color = BroadcastCoral)
                            Spacer(modifier = Modifier.width(3.dp))
                        }
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = labelColor
                            ),
                            maxLines = 1
                        )
                        if (count > 0) {
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "$count",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                    color = if (selected) BroadcastCyanText else BroadcastTextTertiary
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(BroadcastHairline.copy(alpha = 0.5f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = indicatorOffset + (segmentWidth * 0.16f))
                    .width(segmentWidth * 0.68f)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(BroadcastEmerald, BroadcastCyan)
                        )
                    )
            )
        }
    }
}

private fun eventHasFavoriteClub(event: SportEvent, favoriteTeams: Set<String>): Boolean {
    if (favoriteTeams.isEmpty()) return false
    val home = event.homeTeam
    val away = event.awayTeam
    return (home != null && favoriteTeams.any {
        it.equals(home.name, ignoreCase = true) || it.equals(home.shortName, ignoreCase = true)
    }) || (away != null && favoriteTeams.any {
        it.equals(away.name, ignoreCase = true) || it.equals(away.shortName, ignoreCase = true)
    })
}

private fun groupEventsByLeague(
    events: List<SportEvent>,
    matchedByEventId: Map<String, List<ChannelEntity>>,
    pinnedLeagues: Set<String>,
    favoriteTeams: Set<String> = emptySet()
): List<Pair<String, List<Pair<SportEvent, List<ChannelEntity>>>>> {
    if (events.isEmpty()) return emptyList()
    val grouped = LinkedHashMap<String, MutableList<Pair<SportEvent, List<ChannelEntity>>>>()
    for (event in events) {
        val league = event.competitionName.ifBlank { "Football" }
        val matched = matchedByEventId[event.id].orEmpty()
        grouped.getOrPut(league) { ArrayList() }.add(event to matched)
    }

    return grouped.entries
        .map { (league, list) ->
            val sortedRows = list.sortedWith(
                compareBy<Pair<SportEvent, List<ChannelEntity>>> { it.first.startTimeUtc }
                    .thenBy { it.first.id }
            )
            league to sortedRows
        }
        .sortedWith(
            compareBy<Pair<String, List<Pair<SportEvent, List<ChannelEntity>>>>> { (league, rows) ->
                when {
                    league in pinnedLeagues -> 0
                    favoriteTeams.isNotEmpty() && rows.any { eventHasFavoriteClub(it.first, favoriteTeams) } -> 1
                    else -> 2
                }
            }
                .thenBy { (league, _) -> LeaguePriority.rankOf(league) }
                .thenBy { (league, _) -> league }
        )
}

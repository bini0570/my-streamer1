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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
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
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LocalHasFixedTopBanner
import com.example.ui.components.MatchCardShimmerSkeleton
import com.example.ui.components.MatchChannelPickerSheet
import com.example.ui.components.ProvideSharedLivePulse
import com.example.ui.components.PulsingLiveDot
import com.example.ui.components.TeamCrestImage
import com.example.ui.components.fotMobLeagueItems
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.BroadcastCyanText
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastNavBar
import com.example.ui.theme.BroadcastOnAccent
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.LocalBroadcastPalette
import com.example.ui.theme.StudioSectionHeader
import com.example.ui.theme.UpdateSuccessGreen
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

private data class LeagueChipOption(
    val name: String,
    val logoUrl: String?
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
    modifier: Modifier = Modifier
) {
    var pickerEvent by remember { mutableStateOf<SportEvent?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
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
    val q = searchQuery.trim()
    val queryTokens = remember(q) {
        q.split(Regex("\\s+")).filter { it.isNotBlank() }
    }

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
    }
    val leagueFilterChips = remember(activeCompetitionNames, pinnedLeagues, leagueDirectory) {
        val logoByName = leagueDirectory.associate { it.name.lowercase() to it.logoUrl }
        val activeNames = activeCompetitionNames
            .sortedWith(
                compareBy<String> { if (it in pinnedLeagues) 0 else 1 }
                    .thenBy { LeaguePriority.rankOf(it) }
                    .thenBy { it }
            )
        val liveDirectoryFallbacks = leagueDirectory
            .asSequence()
            .map { it.name }
            .sortedWith(compareBy<String> { LeaguePriority.rankOf(it) }.thenBy { it })
            .take(12)
            .toList()
        val ordered = (activeNames + liveDirectoryFallbacks)
            .distinct()
            .take(12)
        listOf(LeagueChipOption("All", null)) + ordered.map { name ->
            LeagueChipOption(name = name, logoUrl = logoByName[name.lowercase()])
        }
    }

    fun matchesFilter(event: SportEvent): Boolean {
        if (onTvOnly && matchedChannelsByEventId[event.id].isNullOrEmpty()) return false
        val matchesLeague = selectedLeagueChip == "All" ||
            event.competitionName.equals(selectedLeagueChip, ignoreCase = true)
        if (!matchesLeague) return false
        if (q.isEmpty()) return true
        val searchableParts = buildList {
            add(event.title)
            add(event.competitionName)
            event.homeTeam?.let {
                add(it.name)
                add(it.shortName)
            }
            event.awayTeam?.let {
                add(it.name)
                add(it.shortName)
            }
        }
        return searchableParts.any { it.contains(q, ignoreCase = true) } ||
            (queryTokens.size > 1 && queryTokens.all { token ->
                searchableParts.any { it.contains(token, ignoreCase = true) }
            })
    }

    val visibleYesterday = remember(snapshot.yesterdayGames, q, selectedLeagueChip, onTvOnly, matchedChannelsByEventId) {
        snapshot.yesterdayGames.filter(::matchesFilter)
    }
    val visibleLive = remember(snapshot.liveNow, q, selectedLeagueChip, onTvOnly, matchedChannelsByEventId) {
        snapshot.liveNow.filter(::matchesFilter)
    }
    val visibleUpcoming = remember(snapshot.upcomingToday, q, selectedLeagueChip, onTvOnly, matchedChannelsByEventId) {
        snapshot.upcomingToday.filter(::matchesFilter)
    }
    val visibleFinishedToday = remember(snapshot.finishedToday, q, selectedLeagueChip, onTvOnly, matchedChannelsByEventId) {
        snapshot.finishedToday.filter(::matchesFilter)
    }
    val visibleTomorrow = remember(snapshot.incomingGames, q, selectedLeagueChip, onTvOnly, matchedChannelsByEventId) {
        snapshot.incomingGames.filter(::matchesFilter)
    }

    val unifiedTodayEvents = remember(visibleLive, visibleUpcoming, visibleFinishedToday) {
        (visibleLive + visibleUpcoming + visibleFinishedToday).distinctBy { it.id }
    }

    val palette = LocalBroadcastPalette.current
    val hasFixedBanner = LocalHasFixedTopBanner.current
    val appContext = LocalContext.current.applicationContext

    // Prefetch top visible team crests into Coil memory/disk cache for zero pop-in while scrolling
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .then(if (!hasFixedBanner) Modifier.statusBarsPadding() else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ============================================================
        // UNIFIED STUDIO COMMAND DECK (SEARCH + ON-TV BROADCAST SWITCH)
        // ============================================================
        Surface(
            color = BroadcastSurface,
            shape = RoundedCornerShape(18.dp),
            border = glassSpecularBorder(
                accentColor = if (searchQuery.isNotEmpty() || onTvOnly) BroadcastCyan else null,
                width = 0.85.dp
            ),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .height(46.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.cd_search_matches),
                    tint = if (searchQuery.isNotEmpty()) BroadcastCyan else BroadcastTextTertiary,
                    modifier = Modifier.size(18.dp)
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.live_search_hint),
                            color = BroadcastTextTertiary,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.5.sp,
                            color = BroadcastTextPrimary
                        ),
                        cursorBrush = SolidColor(BroadcastCyan),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("live_clear_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_clear_search),
                            tint = BroadcastTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Surface(
                    onClick = { onTvOnly = !onTvOnly },
                    color = if (onTvOnly) BroadcastEmerald else BroadcastElevated,
                    shape = CircleShape,
                    border = BorderStroke(
                        0.75.dp,
                        if (onTvOnly) BroadcastCyan.copy(alpha = 0.7f) else BroadcastHairline
                    ),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("live_on_tv_filter")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 11.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LiveTv,
                            contentDescription = null,
                            tint = if (onTvOnly) BroadcastOnAccent else BroadcastCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "TV",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = if (onTvOnly) BroadcastOnAccent else BroadcastTextPrimary
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // ============================================================
        // HORIZONTAL LEAGUE FILTER CHIPS
        // ============================================================
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
        ) {
            items(leagueFilterChips, key = { "lchip_${it.name}" }) { chip ->
                val selected = selectedLeagueChip.equals(chip.name, ignoreCase = true)
                LeagueFilterChipPill(
                    label = chip.name,
                    logoUrl = chip.logoUrl,
                    selected = selected,
                    onClick = {
                        selectedLeagueChip = if (selected && chip.name != "All") "All" else chip.name
                    }
                )
            }
        }

        // ============================================================
        // FIXED, ZERO-SHAKE DATE SELECTOR (SYNCED WITH HORIZONTAL SWIPE)
        // ============================================================
        val tabCounts = listOf(
            visibleYesterday.size,
            unifiedTodayEvents.size,
            visibleLive.size,
            visibleTomorrow.size
        )
        StableDateSegmentedBar(
            selectedTab = activeFeedTab,
            counts = tabCounts,
            hasLiveMatches = !snapshot.isStale && visibleLive.isNotEmpty(),
            onSelectTab = scrollToTab,
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        )

        // Subtle background refresh progress bar — never clears existing visible matches
        Box(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .height(2.5.dp)
        ) {
            androidx.compose.animation.AnimatedVisibility(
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
        // SWIPEABLE MATCH FEED (HORIZONTAL PAGER — ZERO LAYOUT JUMP)
        // ============================================================
        ProvideSharedLivePulse(
            enabled = !snapshot.isStale && visibleLive.isNotEmpty(),
            snapshotFetchedAtMs = snapshot.fetchedAtEpochMs
        ) {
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
                    contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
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
                    .widthIn(max = 680.dp)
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

                // Horizontal Live Broadcast Spotlight Carousel on Today tab when live matches exist
                if (currentTab == LiveFeedTab.TODAY &&
                    visibleLive.isNotEmpty() &&
                    q.isEmpty() &&
                    selectedLeagueChip == "All" &&
                    !(snapshot.isLoading && snapshot.fetchedAtEpochMs == null)
                ) {
                    item(key = "today_live_carousel", contentType = "live_carousel") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudioSectionHeader(
                                title = "On Air Now",
                                badge = "${visibleLive.size} LIVE",
                                accentColor = BroadcastCoral,
                                modifier = cardModifier.padding(horizontal = 2.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(visibleLive.take(10), key = { "carousel_${it.id}" }) { ev ->
                                    val chs = tabMatchedMap[ev.id].orEmpty()
                                    LiveBroadcastCarouselCard(
                                        event = ev,
                                        matchedChannelCount = chs.size,
                                        onCardClick = { onMatchClick(ev) },
                                        onWatchStreamClick = { handleWatchClick(ev, chs) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Editorial studio section header
                item(key = "matches_header", contentType = "matches_header") {
                    Row(
                        modifier = cardModifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 6.dp),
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
                            accentColor = if (currentTab == LiveFeedTab.LIVE_NOW) BroadcastCoral else BroadcastCyan,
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

                // Initial shimmer skeleton loading state
                if (snapshot.isLoading && snapshot.fetchedAtEpochMs == null) {
                    items(3, key = { "shimmer_$it" }) {
                        MatchCardShimmerSkeleton(
                            modifier = cardModifier.padding(vertical = 6.dp)
                        )
                    }
                } else {
                    when (currentTab) {
                        LiveFeedTab.YESTERDAY -> {
                            if (tabLeagues.isEmpty()) {
                                item(key = "empty_yesterday") {
                                    EmptyStatePanel(
                                        icon = Icons.Filled.SportsScore,
                                        title = if (q.isNotEmpty()) {
                                            "No yesterday matches matching \"$q\""
                                        } else {
                                            "No games yesterday"
                                        },
                                        actionLabel = when {
                                            q.isNotEmpty() -> "Clear search"
                                            selectedLeagueChip != "All" -> "All leagues"
                                            unifiedTodayEvents.isNotEmpty() -> "View Today"
                                            else -> null
                                        },
                                        onAction = when {
                                            q.isNotEmpty() -> ({ searchQuery = "" })
                                            selectedLeagueChip != "All" -> ({ selectedLeagueChip = "All" })
                                            unifiedTodayEvents.isNotEmpty() -> ({ scrollToTab(LiveFeedTab.TODAY) })
                                            else -> null
                                        },
                                        modifier = cardModifier.padding(vertical = 8.dp)
                                    )
                                }
                            } else {
                                tabLeagues.forEach { (league, rows) ->
                                    fotMobLeagueItems(
                                        sectionPrefix = "yest_top",
                                        competitionName = league,
                                        sportType = SportType.FOOTBALL,
                                        events = rows,
                                        zoneId = activeZone,
                                        showDateInBadge = false,
                                        showWatchColumn = false,
                                        isPinned = league in pinnedLeagues,
                                        isCollapsed = league in collapsedLeagues,
                                        onToggleCollapse = { toggleCollapse(league) },
                                        onTogglePin = { onTogglePinLeague(league) },
                                        onMatchClick = onMatchClick,
                                        onWatchClick = handleWatchClick,
                                        itemModifier = cardModifier
                                    )
                                }
                            }
                        }

                        LiveFeedTab.TODAY -> {
                            if (tabLeagues.isEmpty()) {
                                item(key = "empty_today") {
                                    EmptyStatePanel(
                                        icon = Icons.Filled.SportsScore,
                                        title = if (q.isNotEmpty()) {
                                            "No matches matching \"$q\""
                                        } else {
                                            "No games today"
                                        },
                                        actionLabel = when {
                                            q.isNotEmpty() -> "Clear search"
                                            selectedLeagueChip != "All" -> "All leagues"
                                            visibleTomorrow.isNotEmpty() -> "View Tomorrow"
                                            visibleYesterday.isNotEmpty() -> "View Yesterday"
                                            else -> "Refresh"
                                        },
                                        onAction = when {
                                            q.isNotEmpty() -> ({ searchQuery = "" })
                                            selectedLeagueChip != "All" -> ({ selectedLeagueChip = "All" })
                                            visibleTomorrow.isNotEmpty() -> ({ scrollToTab(LiveFeedTab.TOMORROW) })
                                            visibleYesterday.isNotEmpty() -> ({ scrollToTab(LiveFeedTab.YESTERDAY) })
                                            else -> onManualRefresh
                                        },
                                        modifier = cardModifier.padding(vertical = 8.dp)
                                    )
                                }
                            } else {
                                tabLeagues.forEach { (league, rows) ->
                                    fotMobLeagueItems(
                                        sectionPrefix = "today_top",
                                        competitionName = league,
                                        sportType = SportType.FOOTBALL,
                                        events = rows,
                                        zoneId = activeZone,
                                        showDateInBadge = false,
                                        favoriteTeams = favoriteTeams,
                                        isPinned = league in pinnedLeagues,
                                        isCollapsed = league in collapsedLeagues,
                                        onToggleCollapse = { toggleCollapse(league) },
                                        onTogglePin = { onTogglePinLeague(league) },
                                        onMatchClick = onMatchClick,
                                        onWatchClick = handleWatchClick,
                                        itemModifier = cardModifier
                                    )
                                }
                            }
                        }

                        LiveFeedTab.LIVE_NOW -> {
                            if (tabLeagues.isEmpty()) {
                                item(key = "empty_live") {
                                    EmptyStatePanel(
                                        icon = Icons.Filled.SportsScore,
                                        title = if (q.isNotEmpty()) {
                                            "No live matches matching \"$q\""
                                        } else {
                                            "No live games right now"
                                        },
                                        actionLabel = when {
                                            q.isNotEmpty() -> "Clear search"
                                            selectedLeagueChip != "All" -> "All leagues"
                                            unifiedTodayEvents.isNotEmpty() -> "View Today"
                                            else -> null
                                        },
                                        onAction = when {
                                            q.isNotEmpty() -> ({ searchQuery = "" })
                                            selectedLeagueChip != "All" -> ({ selectedLeagueChip = "All" })
                                            unifiedTodayEvents.isNotEmpty() -> ({ scrollToTab(LiveFeedTab.TODAY) })
                                            else -> null
                                        },
                                        modifier = cardModifier.padding(vertical = 8.dp)
                                    )
                                }
                            } else {
                                tabLeagues.forEach { (league, rows) ->
                                    fotMobLeagueItems(
                                        sectionPrefix = "live",
                                        competitionName = league,
                                        sportType = SportType.FOOTBALL,
                                        events = rows,
                                        zoneId = activeZone,
                                        showDateInBadge = false,
                                        isPinned = league in pinnedLeagues,
                                        isCollapsed = league in collapsedLeagues,
                                        onToggleCollapse = { toggleCollapse(league) },
                                        onTogglePin = { onTogglePinLeague(league) },
                                        onMatchClick = onMatchClick,
                                        onWatchClick = handleWatchClick,
                                        itemModifier = cardModifier
                                    )
                                }
                            }
                        }

                        LiveFeedTab.TOMORROW -> {
                            if (tabLeagues.isEmpty()) {
                                item(key = "empty_tomorrow") {
                                    EmptyStatePanel(
                                        icon = Icons.Filled.SportsScore,
                                        title = if (q.isNotEmpty()) {
                                            "No tomorrow matches matching \"$q\""
                                        } else {
                                            "No games tomorrow"
                                        },
                                        actionLabel = when {
                                            q.isNotEmpty() -> "Clear search"
                                            selectedLeagueChip != "All" -> "All leagues"
                                            unifiedTodayEvents.isNotEmpty() -> "View Today"
                                            else -> null
                                        },
                                        onAction = when {
                                            q.isNotEmpty() -> ({ searchQuery = "" })
                                            selectedLeagueChip != "All" -> ({ selectedLeagueChip = "All" })
                                            unifiedTodayEvents.isNotEmpty() -> ({ scrollToTab(LiveFeedTab.TODAY) })
                                            else -> null
                                        },
                                        modifier = cardModifier.padding(vertical = 8.dp)
                                    )
                                }
                            } else {
                                tabLeagues.forEach { (league, rows) ->
                                    fotMobLeagueItems(
                                        sectionPrefix = "tmrw_top",
                                        competitionName = league,
                                        sportType = SportType.FOOTBALL,
                                        events = rows,
                                        zoneId = activeZone,
                                        showDateInBadge = false,
                                        favoriteTeams = favoriteTeams,
                                        isPinned = league in pinnedLeagues,
                                        isCollapsed = league in collapsedLeagues,
                                        onToggleCollapse = { toggleCollapse(league) },
                                        onTogglePin = { onTogglePinLeague(league) },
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

/**
 * Fixed segmented date selector with a smooth sliding indicator pill.
 * Mounted outside the scrollable match feed and pager so switching dates
 * never shakes, resizes, or shifts the layout.
 */
@Composable
private fun LiveBroadcastCarouselCard(
    event: SportEvent,
    matchedChannelCount: Int,
    onCardClick: () -> Unit,
    onWatchStreamClick: () -> Unit
) {
    val home = event.homeTeam
    val away = event.awayTeam
    val minuteLabel = event.statusDetail.ifBlank { event.clockDisplay ?: "LIVE" }

    Surface(
        onClick = onCardClick,
        color = BroadcastSurface,
        shape = RoundedCornerShape(20.dp),
        border = glassSpecularBorder(accentColor = BroadcastCoral, width = 0.9.dp),
        modifier = Modifier
            .width(256.dp)
            .testTag("live_carousel_card_${event.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            BroadcastCoral.copy(alpha = 0.14f),
                            BroadcastSurface
                        )
                    )
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = event.competitionName.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.7.sp,
                        color = BroadcastTextSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(BroadcastCoral.copy(alpha = 0.18f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    PulsingLiveDot(size = 5.dp, color = BroadcastCoral)
                    Text(
                        text = minuteLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                            color = BroadcastCoral
                        ),
                        maxLines = 1
                    )
                }
            }

            if (home != null && away != null) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TeamCrestImage(
                            logoUrl = home.logoUrl,
                            fallbackName = home.shortName,
                            size = 20.dp
                        )
                        Text(
                            text = home.shortName.ifBlank { home.name },
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = BroadcastTextPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = home.score ?: "-",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum",
                                color = BroadcastCyanText
                            )
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TeamCrestImage(
                            logoUrl = away.logoUrl,
                            fallbackName = away.shortName,
                            size = 20.dp
                        )
                        Text(
                            text = away.shortName.ifBlank { away.name },
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = BroadcastTextPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = away.score ?: "-",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum",
                                color = BroadcastCyanText
                            )
                        )
                    }
                }
            } else {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = BroadcastTextPrimary
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (matchedChannelCount > 0) {
                Surface(
                    onClick = onWatchStreamClick,
                    color = BroadcastDeepEmerald,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.75.dp, BroadcastCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = BroadcastCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (matchedChannelCount == 1) "1 Live Stream Ready" else "$matchedChannelCount Live Streams Ready",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum",
                                color = BroadcastCyanText
                            ),
                            maxLines = 1
                        )
                    }
                }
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
            .fillMaxWidth()
            .testTag("date_split_tabs")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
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
                            PulsingLiveDot(
                                size = 5.dp,
                                color = BroadcastCoral
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = labelColor
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (count > 0) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "$count",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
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

            // Sleek architectural glowing cyan underline slider
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(BroadcastHairline.copy(alpha = 0.55f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = indicatorOffset + (segmentWidth * 0.16f))
                    .width(segmentWidth * 0.68f)
                    .height(3.dp)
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

@Composable
private fun LeagueFilterChipPill(
    label: String,
    logoUrl: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val contentColor by animateColorAsState(
        targetValue = if (selected) BroadcastOnAccent else BroadcastTextSecondary,
        animationSpec = tween(160),
        label = "chip_fg_$label"
    )

    Surface(
        onClick = onClick,
        color = Color.Transparent,
        shape = CircleShape,
        border = BorderStroke(
            width = 0.8.dp,
            color = if (selected) BroadcastCyan.copy(alpha = 0.85f) else BroadcastHairline
        ),
        modifier = Modifier.height(36.dp)
    ) {
        Row(
            modifier = Modifier
                .then(
                    if (selected) {
                        Modifier.background(
                            Brush.horizontalGradient(
                                colors = listOf(BroadcastEmerald, BroadcastCyan.copy(alpha = 0.85f))
                            )
                        )
                    } else {
                        Modifier.background(BroadcastSurface)
                    }
                )
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color.White else BroadcastElevated),
                contentAlignment = Alignment.Center
            ) {
                if (!logoUrl.isNullOrBlank()) {
                    val req = remember(logoUrl) {
                        PermanentIconRequests.buildPermanentIconRequest(
                            context = context,
                            url = logoUrl,
                            sizePx = 56
                        )
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(14.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.SportsSoccer,
                        contentDescription = null,
                        tint = if (selected) BroadcastEmerald else BroadcastCyan,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = contentColor
                ),
                maxLines = 1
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
            // Stable chronological order so kicked-off matches remain in their original position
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

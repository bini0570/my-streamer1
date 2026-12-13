package com.example.ui.channels

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.cache.PermanentIconRequests
import com.example.data.epg.EpgIndex
import com.example.data.local.entities.ChannelEntity
import com.example.ui.components.ChannelLogoBox
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LocalHasFixedTopBanner
import com.example.ui.components.PulsingLiveDot
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastBannerTop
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
import com.example.ui.theme.LocalBroadcastPalette
import com.example.ui.theme.LuxuryGold
import com.example.ui.theme.LuxuryGoldContainer
import com.example.ui.theme.LuxuryGoldText
import com.example.ui.theme.StudioSectionHeader
import com.example.ui.theme.UpdateSuccessGreen
import com.example.ui.theme.glassSpecularBorder

private const val CHIP_ALL = "__ALL__"
private const val CHIP_TODAY_GAMES = "__TODAY_GAMES__"
private const val CHIP_FAVORITES = "__FAVORITES__"

@Composable
fun ChannelsBrowserScreen(
    channels: List<ChannelEntity>,
    epgIndex: EpgIndex,
    onChannelClick: (ChannelEntity) -> Unit,
    onToggleFavoriteChannel: (ChannelEntity) -> Unit,
    onBack: (() -> Unit)? = null,
    hasPlaylistChannels: Boolean = channels.isNotEmpty(),
    isLoadingMatches: Boolean = false,
    matchLabelsByChannelId: Map<String, String> = emptyMap(),
    precomputedBrandIndex: TvBrandIndex? = null,
    onOpenGlobalSearch: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedChip by rememberSaveable { mutableStateOf(CHIP_ALL) }
    val palette = LocalBroadcastPalette.current
    val hasFixedBanner = LocalHasFixedTopBanner.current

    val brandIndex by produceState(
        initialValue = precomputedBrandIndex ?: if (channels.size <= 150) {
            TvBrandClassifier.buildBrandIndex(channels)
        } else {
            TvBrandIndex(emptyList(), emptyMap())
        },
        key1 = channels,
        key2 = precomputedBrandIndex
    ) {
        value = precomputedBrandIndex ?: if (channels.size <= 150) {
            TvBrandClassifier.buildBrandIndex(channels)
        } else {
            withContext(Dispatchers.Default) {
                TvBrandClassifier.buildBrandIndex(channels)
            }
        }
    }

    val brandCategories = brandIndex.categories

    val hasMixedPlaylistAndMatches = remember(channels, matchLabelsByChannelId) {
        matchLabelsByChannelId.isNotEmpty() && channels.any { it.id !in matchLabelsByChannelId }
    }

    LaunchedEffect(brandCategories, hasMixedPlaylistAndMatches) {
        if (selectedChip != CHIP_ALL &&
            selectedChip != CHIP_FAVORITES &&
            !(selectedChip == CHIP_TODAY_GAMES && hasMixedPlaylistAndMatches) &&
            brandCategories.none { it.name.equals(selectedChip, ignoreCase = true) }
        ) {
            selectedChip = CHIP_ALL
        }
    }

    val favoritesCount = remember(channels) {
        channels.count { it.isFavorite }
    }

    val filteredChannels by produceState(
        initialValue = if (channels.size <= 150) {
            filterAndSortChannels(channels, searchQuery, selectedChip, matchLabelsByChannelId, brandIndex)
        } else {
            channels
        },
        key1 = channels,
        key2 = Triple(searchQuery, selectedChip, matchLabelsByChannelId),
        key3 = brandIndex
    ) {
        value = if (channels.size <= 150) {
            filterAndSortChannels(channels, searchQuery, selectedChip, matchLabelsByChannelId, brandIndex)
        } else {
            withContext(Dispatchers.Default) {
                filterAndSortChannels(channels, searchQuery, selectedChip, matchLabelsByChannelId, brandIndex)
            }
        }
    }

    val appContext = LocalContext.current.applicationContext
    val visibleChannelLogos = remember(filteredChannels) {
        filteredChannels.asSequence()
            .mapNotNull { it.logoUrl?.trim()?.takeIf { url -> url.isNotEmpty() } }
            .distinct()
            .take(36)
            .toList()
    }
    LaunchedEffect(visibleChannelLogos) {
        if (visibleChannelLogos.isNotEmpty()) {
            PermanentIconRequests.prefetchPermanentIcons(
                context = appContext,
                urls = visibleChannelLogos,
                sizePx = 96,
                maxToEnqueue = 36
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(if (!hasFixedBanner) Modifier.statusBarsPadding() else Modifier)
            .testTag("channels_browser_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header bar (only show elevated bar when opened as a standalone route with back button;
        // on the main Live TV tab keep a unified canvas right below the app top banner)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onBack != null) {
                        Modifier.background(Brush.verticalGradient(listOf(BroadcastBannerTop, BroadcastObsidian)))
                    } else {
                        Modifier
                    }
                )
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .padding(
                        horizontal = if (onBack != null) 8.dp else 16.dp,
                        vertical = if (onBack != null) 6.dp else 8.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("channels_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = BroadcastTextPrimary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "BROADCAST STUDIO",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.4.sp,
                            color = LuxuryGoldText
                        ),
                        maxLines = 1
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.channels_title),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = BroadcastTextPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            color = BroadcastElevated,
                            shape = CircleShape,
                            border = BorderStroke(0.75.dp, BroadcastHairline)
                        ) {
                            Text(
                                text = stringResource(R.string.channels_subtitle_count, filteredChannels.size),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = BroadcastTextSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (onOpenGlobalSearch != null) {
                    Surface(
                        onClick = onOpenGlobalSearch,
                        color = BroadcastSurface,
                        shape = CircleShape,
                        border = glassSpecularBorder(accentColor = LuxuryGold.copy(alpha = 0.45f), width = 0.85.dp),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("global_search_trigger")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = stringResource(R.string.cd_search),
                                tint = BroadcastTextPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
            if (onBack != null) {
                HorizontalDivider(color = BroadcastHairline, thickness = 0.75.dp)
            }
        }

        // Keep inline search input only when GlobalSearchSheet is not provided (e.g., standalone tests/preview)
        if (onOpenGlobalSearch == null) {
            Surface(
                color = BroadcastSurface,
                shape = RoundedCornerShape(18.dp),
                border = glassSpecularBorder(
                    accentColor = if (searchQuery.isNotEmpty()) BroadcastCyan else null,
                    width = 0.85.dp
                ),
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(46.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = if (searchQuery.isNotEmpty()) BroadcastCyan else BroadcastTextTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.channels_search_hint),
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
                                .testTag("channels_search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("channels_clear_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                                tint = BroadcastTextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Curated Scope Selector + Sports Network Brand Strip
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
        ) {
            if (hasMixedPlaylistAndMatches) {
                item(key = "chip_today_games") {
                    ChannelFilterChip(
                        label = stringResource(R.string.channels_filter_today_games),
                        selected = selectedChip == CHIP_TODAY_GAMES,
                        leadingStar = false,
                        accentGold = true,
                        onClick = {
                            selectedChip = if (selectedChip == CHIP_TODAY_GAMES) CHIP_ALL else CHIP_TODAY_GAMES
                        },
                        testTag = "channels_chip_today_games"
                    )
                }
            }
            item(key = "chip_favorites") {
                val favLabel = if (favoritesCount > 0) {
                    stringResource(R.string.channels_filter_favorites_count, favoritesCount)
                } else {
                    stringResource(R.string.channels_filter_favorites)
                }
                ChannelFilterChip(
                    label = favLabel,
                    selected = selectedChip == CHIP_FAVORITES,
                    leadingStar = true,
                    accentGold = true,
                    onClick = {
                        selectedChip = if (selectedChip == CHIP_FAVORITES) CHIP_ALL else CHIP_FAVORITES
                    },
                    testTag = "channels_chip_favorites"
                )
            }
            item(key = "chip_all") {
                ChannelFilterChip(
                    label = stringResource(R.string.channels_filter_all),
                    selected = selectedChip == CHIP_ALL,
                    leadingStar = false,
                    onClick = { selectedChip = CHIP_ALL },
                    testTag = "channels_chip_all"
                )
            }
            items(brandCategories, key = { "brand_${it.name}" }) { brand ->
                val isSelected = selectedChip.equals(brand.name, ignoreCase = true)
                ChannelFilterChip(
                    label = "${brand.name} · ${brand.count}",
                    selected = isSelected,
                    leadingStar = false,
                    onClick = {
                        selectedChip = if (isSelected) CHIP_ALL else brand.name
                    },
                    testTag = "channels_chip_brand_${brand.name}"
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        if (filteredChannels.isEmpty()) {
            Box(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                EmptyStatePanel(
                    icon = Icons.Filled.LiveTv,
                    title = when {
                        !hasPlaylistChannels -> stringResource(R.string.channels_empty_playlist_title)
                        selectedChip == CHIP_FAVORITES -> stringResource(R.string.channels_empty_favorites_title)
                        channels.isEmpty() && isLoadingMatches -> stringResource(R.string.channels_loading_today_title)
                        channels.isEmpty() -> stringResource(R.string.channels_empty_today_title)
                        else -> stringResource(R.string.channels_empty_search_title)
                    },
                    description = when {
                        !hasPlaylistChannels -> stringResource(R.string.channels_empty_playlist_desc)
                        selectedChip == CHIP_FAVORITES -> stringResource(R.string.channels_empty_favorites_desc)
                        channels.isEmpty() && isLoadingMatches -> stringResource(R.string.channels_loading_today_desc)
                        channels.isEmpty() -> stringResource(R.string.channels_empty_today_desc)
                        else -> stringResource(R.string.channels_empty_search_desc)
                    },
                    actionLabel = if (searchQuery.isNotEmpty() || selectedChip != CHIP_ALL) {
                        stringResource(R.string.channels_reset_filters)
                    } else null,
                    onAction = if (searchQuery.isNotEmpty() || selectedChip != CHIP_ALL) {
                        {
                            searchQuery = ""
                            selectedChip = CHIP_ALL
                        }
                    } else null
                )
            }
        } else {
            val spotlightGameChannels = remember(filteredChannels, matchLabelsByChannelId, selectedChip, searchQuery) {
                if (selectedChip != CHIP_ALL || searchQuery.isNotBlank() || matchLabelsByChannelId.size < 2) {
                    emptyList()
                } else {
                    filteredChannels.filter { matchLabelsByChannelId.containsKey(it.id) }.take(10)
                }
            }
            BoxWithConstraints(
                modifier = Modifier
                    .widthIn(max = 780.dp)
                    .fillMaxSize()
            ) {
                val columns = if (maxWidth >= 600.dp) 3 else 2
                val channelRows = remember(filteredChannels, columns) {
                    filteredChannels.chunked(columns)
                }
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 128.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .testTag("channels_list")
                ) {
                    if (spotlightGameChannels.isNotEmpty()) {
                        item(key = "channels_live_games_rail", contentType = "live_tv_cinema_pager") {
                            val pagerState = rememberPagerState(pageCount = { spotlightGameChannels.size })
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(bottom = 6.dp)
                            ) {
                                StudioSectionHeader(
                                    title = "Featured On Air · Cinema Feeds",
                                    badge = "${spotlightGameChannels.size}",
                                    accentColor = LuxuryGold
                                )
                                HorizontalPager(
                                    state = pagerState,
                                    pageSpacing = 12.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tv_cinema_pager")
                                ) { page ->
                                    val ch = spotlightGameChannels[page]
                                    val gameTitle = matchLabelsByChannelId[ch.id].orEmpty()
                                    Surface(
                                        onClick = { onChannelClick(ch) },
                                        color = BroadcastSurface,
                                        shape = RoundedCornerShape(22.dp),
                                        border = glassSpecularBorder(accentColor = LuxuryGold, width = 1.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("tv_spotlight_${ch.id}")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    Brush.linearGradient(
                                                        colors = listOf(
                                                            BroadcastDeepEmerald.copy(alpha = 0.85f),
                                                            BroadcastNavBar,
                                                            LuxuryGoldContainer.copy(alpha = 0.55f)
                                                        )
                                                    )
                                                )
                                                .padding(16.dp)
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(BroadcastCoral.copy(alpha = 0.18f))
                                                            .padding(horizontal = 9.dp, vertical = 4.dp)
                                                    ) {
                                                        PulsingLiveDot(size = 6.dp, color = BroadcastCoral)
                                                        Text(
                                                            text = "ON AIR NOW",
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                letterSpacing = 0.8.sp,
                                                                color = BroadcastCoral
                                                            )
                                                        )
                                                    }
                                                    Surface(
                                                        color = LuxuryGold,
                                                        shape = CircleShape
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Filled.PlayArrow,
                                                                contentDescription = null,
                                                                tint = BroadcastObsidian,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                            Text(
                                                                text = "WATCH",
                                                                style = MaterialTheme.typography.labelSmall.copy(
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.ExtraBold,
                                                                    color = BroadcastObsidian
                                                                )
                                                            )
                                                        }
                                                    }
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    ChannelLogoBox(
                                                        logoUrl = ch.logoUrl,
                                                        channelName = ch.name,
                                                        size = 54.dp,
                                                        cornerRadius = 14.dp,
                                                        isOffline = ch.isOffline
                                                    )
                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Text(
                                                            text = ch.name,
                                                            style = MaterialTheme.typography.titleMedium.copy(
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = BroadcastTextPrimary
                                                            ),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = gameTitle,
                                                            style = MaterialTheme.typography.bodySmall.copy(
                                                                color = BroadcastCyanText,
                                                                fontWeight = FontWeight.SemiBold
                                                            ),
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (spotlightGameChannels.size > 1) {
                                    Row(
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        repeat(spotlightGameChannels.size.coerceAtMost(8)) { idx ->
                                            val active = pagerState.currentPage == idx
                                            Box(
                                                modifier = Modifier
                                                    .padding(horizontal = 3.dp)
                                                    .size(width = if (active) 18.dp else 6.dp, height = 5.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (active) LuxuryGold else BroadcastHairline
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "channels_grid_header") {
                        StudioSectionHeader(
                            title = "Channel Studio Grid",
                            badge = "${filteredChannels.size}",
                            accentColor = BroadcastCyan,
                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                        )
                    }

                    items(
                        items = channelRows,
                        key = { row -> "ch_grid_${row.first().id}" }
                    ) { rowChannels ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            for (ch in rowChannels) {
                                val nowProgramme = remember(ch.id, epgIndex) {
                                    epgIndex.currentProgrammeForChannel(ch.tvgId, ch.name)?.title
                                }
                                ChannelStudioGridTile(
                                    channel = ch,
                                    nowPlayingTitle = nowProgramme,
                                    matchLabel = matchLabelsByChannelId[ch.id],
                                    onClick = { onChannelClick(ch) },
                                    onToggleFavorite = { onToggleFavoriteChannel(ch) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(columns - rowChannels.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelFilterChip(
    label: String,
    selected: Boolean,
    leadingStar: Boolean,
    accentGold: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val activeInk = if (accentGold) BroadcastObsidian else BroadcastOnAccent
    val activeAccent = if (accentGold) LuxuryGold else BroadcastCyan
    val textColor by animateColorAsState(
        targetValue = if (selected) activeInk else BroadcastTextSecondary,
        animationSpec = tween(160),
        label = "ch_chip_fg"
    )

    Surface(
        onClick = onClick,
        color = Color.Transparent,
        shape = CircleShape,
        border = BorderStroke(
            width = 0.85.dp,
            color = if (selected) activeAccent else BroadcastHairline
        ),
        modifier = Modifier
            .height(36.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .then(
                    if (selected) {
                        Modifier.background(
                            Brush.horizontalGradient(
                                colors = if (accentGold) {
                                    listOf(LuxuryGold, LuxuryGoldText)
                                } else {
                                    listOf(BroadcastEmerald, BroadcastBrightEmerald)
                                }
                            )
                        )
                    } else {
                        Modifier.background(BroadcastSurface)
                    }
                )
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (leadingStar) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = if (selected) activeInk else LuxuryGold,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = textColor,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ChannelStudioGridTile(
    channel: ChannelEntity,
    nowPlayingTitle: String?,
    matchLabel: String?,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLiveMatch = matchLabel?.startsWith("LIVE · ") == true
    val accent = when {
        isLiveMatch -> BroadcastCyan
        channel.isFavorite -> BroadcastAmber
        else -> null
    }
    val subtitle = buildString {
        if (!matchLabel.isNullOrBlank()) {
            append(matchLabel)
        } else if (!nowPlayingTitle.isNullOrBlank()) {
            append(nowPlayingTitle)
        } else if (channel.groupTitle.isNotBlank()) {
            append(channel.groupTitle)
        } else {
            append("Live Stream")
        }
    }

    Surface(
        color = BroadcastSurface,
        shape = RoundedCornerShape(18.dp),
        border = glassSpecularBorder(accentColor = accent, width = 0.85.dp),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("channel_row_${channel.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 16:10 Recessed Studio Monitor Preview Bay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.62f)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(BroadcastNavBar, BroadcastObsidian)
                        )
                    )
                    .padding(8.dp)
            ) {
                ChannelLogoBox(
                    logoUrl = channel.logoUrl,
                    channelName = channel.name,
                    size = 50.dp,
                    cornerRadius = 12.dp,
                    isOffline = channel.isOffline,
                    modifier = Modifier.align(Alignment.Center)
                )

                // Top-left Signal / Match status badge
                if (isLiveMatch) {
                    Surface(
                        color = BroadcastCoral.copy(alpha = 0.18f),
                        shape = CircleShape,
                        border = BorderStroke(0.6.dp, BroadcastCoral.copy(alpha = 0.55f)),
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            PulsingLiveDot(size = 4.5.dp, color = BroadcastCoral)
                            Text(
                                text = "LIVE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.5.sp,
                                    color = BroadcastCoral
                                )
                            )
                        }
                    }
                } else if (channel.groupTitle.isNotBlank()) {
                    Surface(
                        color = BroadcastElevated.copy(alpha = 0.9f),
                        shape = CircleShape,
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Text(
                            text = channel.groupTitle.take(10),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = BroadcastTextSecondary
                            ),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                // Top-right Favorite Star toggle
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(30.dp)
                        .testTag("channel_star_${channel.id}")
                ) {
                    Icon(
                        imageVector = if (channel.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = if (channel.isFavorite) {
                            stringResource(R.string.cd_unfavorite_channel)
                        } else {
                            stringResource(R.string.cd_favorite_channel)
                        },
                        tint = if (channel.isFavorite) BroadcastAmber else BroadcastTextTertiary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // Bottom Console Info Deck
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BroadcastTextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            color = if (isLiveMatch) BroadcastCyanText else BroadcastTextSecondary,
                            fontWeight = if (isLiveMatch) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    color = Color.Transparent,
                    shape = CircleShape,
                    border = BorderStroke(0.75.dp, BroadcastCyan.copy(alpha = 0.55f)),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(BroadcastEmerald, BroadcastCyan.copy(alpha = 0.85f))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.match_watch_action),
                            tint = BroadcastOnAccent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun filterAndSortChannels(
    channels: List<ChannelEntity>,
    searchQuery: String,
    selectedChip: String,
    matchLabelsByChannelId: Map<String, String>,
    brandIndex: TvBrandIndex
): List<ChannelEntity> {
    val q = searchQuery.trim()
    return channels.asSequence()
        .filter { ch ->
            when (selectedChip) {
                CHIP_ALL -> true
                CHIP_TODAY_GAMES -> matchLabelsByChannelId.containsKey(ch.id)
                CHIP_FAVORITES -> ch.isFavorite
                else -> brandIndex.brandFor(ch).equals(selectedChip, ignoreCase = true)
            }
        }
        .filter { ch ->
            if (q.isEmpty()) true
            else ch.name.contains(q, ignoreCase = true) ||
                brandIndex.brandFor(ch).contains(q, ignoreCase = true) ||
                ch.groupTitle.contains(q, ignoreCase = true) ||
                (matchLabelsByChannelId[ch.id]?.contains(q, ignoreCase = true) == true)
        }
        .sortedWith(
            compareByDescending<ChannelEntity> { it.isFavorite }
                .thenBy { it.isOffline }
                .thenByDescending { matchLabelsByChannelId.containsKey(it.id) }
                .thenBy { it.sortOrder }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )
        .toList()
}

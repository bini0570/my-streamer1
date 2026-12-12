package com.example.ui.leagues

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.sports.EventStatus
import com.example.data.sports.LeagueDirectoryItem
import com.example.data.sports.LeaguePriority
import com.example.data.sports.SportEvent
import com.example.data.sports.SportsFeedSnapshot
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PulsingLiveDot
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
import com.example.ui.theme.BroadcastOnAccent
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.LocalBroadcastPalette
import com.example.ui.theme.PremiumGlassCard
import com.example.ui.theme.StudioSectionHeader
import com.example.ui.theme.glassSpecularBorder
import kotlinx.coroutines.delay
import java.util.Locale

private enum class LeaguesDayFilter(val labelRes: Int, val tag: String) {
    ALL(R.string.leagues_filter_all, "leagues_filter_all"),
    TODAY(R.string.leagues_filter_today, "leagues_filter_today"),
    TOMORROW(R.string.leagues_filter_tomorrow, "leagues_filter_tomorrow")
}

private data class DayCompetitionSummary(
    val item: LeagueDirectoryItem,
    val gameCount: Int,
    val hasLive: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaguesScreen(
    directory: List<LeagueDirectoryItem>,
    snapshot: SportsFeedSnapshot,
    favoriteLeagues: Set<String>,
    onLeagueClick: (LeagueDirectoryItem) -> Unit,
    onToggleFavoriteLeague: (LeagueDirectoryItem) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(LeaguesDayFilter.ALL) }
    var isPullRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(isPullRefreshing, snapshot.isLoading, snapshot.fetchedAtEpochMs) {
        if (isPullRefreshing && !snapshot.isLoading) {
            delay(250L)
            isPullRefreshing = false
        }
    }

    val isFav: (LeagueDirectoryItem) -> Boolean = remember(favoriteLeagues) {
        { item -> item.name in favoriteLeagues || item.slug in favoriteLeagues }
    }

    val directoryBySlug = remember(directory) {
        directory.associateBy { it.slug.lowercase(Locale.US) }
    }
    val directoryByName = remember(directory) {
        directory.associateBy { it.name.lowercase(Locale.US) }
    }

    fun buildDaySummaries(events: List<SportEvent>): List<DayCompetitionSummary> {
        if (events.isEmpty()) return emptyList()
        val distinctEvents = events.distinctBy { it.id }
        val grouped = LinkedHashMap<String, MutableList<SportEvent>>()
        for (ev in distinctEvents) {
            val compName = ev.competitionName.trim().ifBlank { "Football" }
            val slugKey = ev.leagueSlug?.trim()?.lowercase(Locale.US)
                ?.takeIf { it.isNotBlank() && it != "all" }
                ?: compName.lowercase(Locale.US)
            grouped.getOrPut(slugKey) { ArrayList() }.add(ev)
        }
        return grouped.values.map { list ->
            val first = list.first()
            val slugLower = first.leagueSlug?.trim()?.lowercase(Locale.US)
            val compName = first.competitionName.trim().ifBlank { "Football" }
            val matched = (slugLower?.let { directoryBySlug[it] })
                ?: directoryByName[compName.lowercase(Locale.US)]
                ?: run {
                    val cleanSlug = slugLower?.takeIf { it.isNotBlank() && it != "all" }
                        ?: compName.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), ".")
                    LeagueDirectoryItem(
                        id = cleanSlug,
                        name = compName,
                        slug = cleanSlug,
                        region = "World Football",
                        countrySection = "World Football",
                        logoUrl = null,
                        isCup = isLikelyCupSlugOrName(cleanSlug, compName)
                    )
                }
            DayCompetitionSummary(
                item = matched,
                gameCount = list.size,
                hasLive = list.any { it.status == EventStatus.LIVE }
            )
        }.sortedWith(
            compareBy<DayCompetitionSummary> { if (it.hasLive) 0 else 1 }
                .thenBy { if (isFav(it.item)) 0 else 1 }
                .thenBy { LeaguePriority.rankOf(it.item.name) }
                .thenByDescending { it.gameCount }
                .thenBy { it.item.name }
        )
    }

    val todayEvents = remember(snapshot.liveNow, snapshot.upcomingToday, snapshot.finishedToday) {
        snapshot.liveNow + snapshot.upcomingToday + snapshot.finishedToday
    }
    val todayCompetitions = remember(todayEvents, directoryBySlug, directoryByName, favoriteLeagues) {
        buildDaySummaries(todayEvents)
    }
    val tomorrowCompetitions = remember(snapshot.incomingGames, directoryBySlug, directoryByName, favoriteLeagues) {
        buildDaySummaries(snapshot.incomingGames)
    }

    val trimmedQuery = searchQuery.trim()
    fun matchesSearch(item: LeagueDirectoryItem): Boolean {
        if (trimmedQuery.isEmpty()) return true
        return item.name.contains(trimmedQuery, ignoreCase = true) ||
            item.countrySection.contains(trimmedQuery, ignoreCase = true) ||
            item.region.contains(trimmedQuery, ignoreCase = true) ||
            item.competitionTypeLabel.contains(trimmedQuery, ignoreCase = true)
    }

    val filteredAll = remember(directory, trimmedQuery) {
        directory.filter(::matchesSearch)
    }
    val filteredToday = remember(todayCompetitions, trimmedQuery) {
        todayCompetitions.filter { matchesSearch(it.item) }
    }
    val filteredTomorrow = remember(tomorrowCompetitions, trimmedQuery) {
        tomorrowCompetitions.filter { matchesSearch(it.item) }
    }

    val favoriteItems = remember(directory, favoriteLeagues) {
        directory.filter { it.name in favoriteLeagues || it.slug in favoriteLeagues }
    }

    val groupedByCountry = remember(filteredAll) {
        filteredAll.groupBy { it.countrySection }.entries.toList()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("leagues_discovery_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = stringResource(R.string.leagues_search_hint),
                    color = BroadcastTextTertiary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.leagues_search_cd),
                    tint = BroadcastBrightEmerald,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.testTag("leagues_clear_search")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_clear_search),
                            tint = BroadcastTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = BroadcastSurface,
                unfocusedContainerColor = BroadcastSurface,
                focusedBorderColor = BroadcastCyan,
                unfocusedBorderColor = BroadcastHairline,
                focusedTextColor = BroadcastTextPrimary,
                unfocusedTextColor = BroadcastTextPrimary,
                cursorColor = BroadcastCyan
            ),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("leagues_search_input")
        )

        // 3-Option Top Filter Row: All · Today · Tomorrow
        LeaguesDayFilterBar(
            selectedFilter = selectedFilter,
            todayHasLive = todayCompetitions.any { it.hasLive },
            todayCount = todayCompetitions.size,
            tomorrowCount = tomorrowCompetitions.size,
            onSelectFilter = { selectedFilter = it },
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp)
        )

        // Main discovery list with working pull-to-refresh
        PullToRefreshBox(
            isRefreshing = isPullRefreshing,
            onRefresh = {
                isPullRefreshing = true
                onRefresh()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("leagues_list")
            ) {
                when (selectedFilter) {
                    LeaguesDayFilter.TODAY -> {
                        if (filteredToday.isEmpty()) {
                            item(key = "empty_today_leagues") {
                                EmptyStatePanel(
                                    icon = Icons.Filled.EmojiEvents,
                                    title = stringResource(R.string.leagues_empty_today_title),
                                    description = stringResource(R.string.leagues_empty_today_desc),
                                    actionLabel = if (trimmedQuery.isNotEmpty()) {
                                        stringResource(R.string.leagues_reset_filters)
                                    } else {
                                        stringResource(R.string.leagues_filter_all)
                                    },
                                    onAction = {
                                        searchQuery = ""
                                        selectedFilter = LeaguesDayFilter.ALL
                                    },
                                    modifier = Modifier.widthIn(max = 680.dp)
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = filteredToday,
                                key = { _, summary -> "today_league_${summary.item.slug}" },
                                contentType = { _, _ -> "league_directory_row" }
                            ) { idx, summary ->
                                val shape = when {
                                    filteredToday.size == 1 -> RoundedCornerShape(18.dp)
                                    idx == 0 -> RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
                                    idx == filteredToday.lastIndex -> RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp)
                                    else -> RectangleShape
                                }
                                Surface(
                                    color = BroadcastSurface,
                                    shape = shape,
                                    modifier = Modifier
                                        .widthIn(max = 680.dp)
                                        .fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        LeagueDirectoryRow(
                                            item = summary.item,
                                            isFavorite = isFav(summary.item),
                                            gameCount = summary.gameCount,
                                            hasLiveGames = summary.hasLive,
                                            onClick = { onLeagueClick(summary.item) },
                                            onToggleFavorite = { onToggleFavoriteLeague(summary.item) }
                                        )
                                        if (idx < filteredToday.lastIndex) {
                                            HorizontalDivider(
                                                color = BroadcastHairline,
                                                thickness = 0.5.dp,
                                                modifier = Modifier.padding(horizontal = 14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    LeaguesDayFilter.TOMORROW -> {
                        if (filteredTomorrow.isEmpty()) {
                            item(key = "empty_tomorrow_leagues") {
                                EmptyStatePanel(
                                    icon = Icons.Filled.EmojiEvents,
                                    title = stringResource(R.string.leagues_empty_tomorrow_title),
                                    description = stringResource(R.string.leagues_empty_tomorrow_desc),
                                    actionLabel = if (trimmedQuery.isNotEmpty()) {
                                        stringResource(R.string.leagues_reset_filters)
                                    } else {
                                        stringResource(R.string.leagues_filter_all)
                                    },
                                    onAction = {
                                        searchQuery = ""
                                        selectedFilter = LeaguesDayFilter.ALL
                                    },
                                    modifier = Modifier.widthIn(max = 680.dp)
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = filteredTomorrow,
                                key = { _, summary -> "tomorrow_league_${summary.item.slug}" },
                                contentType = { _, _ -> "league_directory_row" }
                            ) { idx, summary ->
                                val shape = when {
                                    filteredTomorrow.size == 1 -> RoundedCornerShape(18.dp)
                                    idx == 0 -> RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
                                    idx == filteredTomorrow.lastIndex -> RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp)
                                    else -> RectangleShape
                                }
                                Surface(
                                    color = BroadcastSurface,
                                    shape = shape,
                                    modifier = Modifier
                                        .widthIn(max = 680.dp)
                                        .fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        LeagueDirectoryRow(
                                            item = summary.item,
                                            isFavorite = isFav(summary.item),
                                            gameCount = summary.gameCount,
                                            hasLiveGames = false,
                                            onClick = { onLeagueClick(summary.item) },
                                            onToggleFavorite = { onToggleFavoriteLeague(summary.item) }
                                        )
                                        if (idx < filteredTomorrow.lastIndex) {
                                            HorizontalDivider(
                                                color = BroadcastHairline,
                                                thickness = 0.5.dp,
                                                modifier = Modifier.padding(horizontal = 14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    LeaguesDayFilter.ALL -> {
                        // Favorite leagues section (no Recent section, no season labels)
                        if (trimmedQuery.isEmpty() && favoriteItems.isNotEmpty()) {
                            item(key = "section_favorites") {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .widthIn(max = 680.dp)
                                        .fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = null,
                                            tint = BroadcastAmber,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.leagues_favorites_title),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = BroadcastTextPrimary
                                            )
                                        )
                                    }
                                    PremiumGlassCard(
                                        accentColor = BroadcastAmber.copy(alpha = 0.30f),
                                        modifier = Modifier.testTag("leagues_favorites_card")
                                    ) {
                                        favoriteItems.forEachIndexed { idx, item ->
                                            LeagueDirectoryRow(
                                                item = item,
                                                isFavorite = true,
                                                onClick = { onLeagueClick(item) },
                                                onToggleFavorite = { onToggleFavoriteLeague(item) }
                                            )
                                            if (idx < favoriteItems.lastIndex) {
                                                HorizontalDivider(
                                                    color = BroadcastHairline,
                                                    thickness = 0.5.dp,
                                                    modifier = Modifier.padding(horizontal = 14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (groupedByCountry.isEmpty()) {
                            item(key = "empty_leagues") {
                                EmptyStatePanel(
                                    icon = Icons.Filled.EmojiEvents,
                                    title = stringResource(R.string.leagues_empty_title),
                                    description = stringResource(R.string.leagues_empty_desc),
                                    actionLabel = stringResource(R.string.leagues_reset_filters),
                                    onAction = { searchQuery = "" },
                                    modifier = Modifier.widthIn(max = 680.dp)
                                )
                            }
                        } else {
                            items(groupedByCountry, key = { (country, _) -> "country_$country" }) { (country, items) ->
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .widthIn(max = 680.dp)
                                        .fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = LeagueDirectoryItem.countryFlagFor(country),
                                                fontSize = 18.sp
                                            )
                                            Text(
                                                text = country,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = BroadcastTextPrimary
                                                )
                                            )
                                        }
                                        Text(
                                            text = "${items.size}",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = BroadcastTextTertiary,
                                                fontFeatureSettings = "tnum"
                                            )
                                        )
                                    }
                                    PremiumGlassCard {
                                        items.forEachIndexed { idx, league ->
                                            LeagueDirectoryRow(
                                                item = league,
                                                isFavorite = isFav(league),
                                                onClick = { onLeagueClick(league) },
                                                onToggleFavorite = { onToggleFavoriteLeague(league) }
                                            )
                                            if (idx < items.lastIndex) {
                                                HorizontalDivider(
                                                    color = BroadcastHairline,
                                                    thickness = 0.5.dp,
                                                    modifier = Modifier.padding(horizontal = 14.dp)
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
    }
}

@Composable
private fun LeaguesDayFilterBar(
    selectedFilter: LeaguesDayFilter,
    todayHasLive: Boolean,
    todayCount: Int,
    tomorrowCount: Int,
    onSelectFilter: (LeaguesDayFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val filters = LeaguesDayFilter.entries

    Surface(
        color = BroadcastNavBar,
        shape = CircleShape,
        border = glassSpecularBorder(width = 0.85.dp),
        modifier = modifier
            .height(44.dp)
            .testTag("leagues_day_filter_bar")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            val segmentWidth = maxWidth / filters.size
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * selectedFilter.ordinal,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "leagues_filter_indicator"
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(BroadcastEmerald, BroadcastCyan.copy(alpha = 0.88f))
                        )
                    )
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                filters.forEach { filter ->
                    val selected = filter == selectedFilter
                    val textColor by animateColorAsState(
                        targetValue = if (selected) BroadcastOnAccent else BroadcastTextSecondary,
                        animationSpec = tween(160),
                        label = "leagues_filter_text_${filter.name}"
                    )
                    val count = when (filter) {
                        LeaguesDayFilter.ALL -> 0
                        LeaguesDayFilter.TODAY -> todayCount
                        LeaguesDayFilter.TOMORROW -> tomorrowCount
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelectFilter(filter) }
                            )
                            .testTag(filter.tag),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(filter.labelRes),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = textColor
                            ),
                            maxLines = 1
                        )
                        if (count > 0) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "$count",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum",
                                    color = if (selected) BroadcastOnAccent.copy(alpha = 0.88f) else BroadcastTextTertiary
                                ),
                                maxLines = 1
                            )
                        }
                        if (filter == LeaguesDayFilter.TODAY && todayHasLive) {
                            Spacer(modifier = Modifier.width(4.dp))
                            PulsingLiveDot(
                                size = 5.5.dp,
                                color = if (selected) BroadcastOnAccent else BroadcastCoral
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LeagueDirectoryRow(
    item: LeagueDirectoryItem,
    isFavorite: Boolean,
    gameCount: Int? = null,
    hasLiveGames: Boolean = false,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 6.dp, top = 11.dp, bottom = 11.dp)
            .testTag("league_row_${item.slug}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(BroadcastElevated),
            contentAlignment = Alignment.Center
        ) {
            LeagueLogoBadge(
                logoUrl = item.logoUrl,
                leagueName = item.name,
                size = 36.dp
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = BroadcastTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${item.countryFlag} ${item.countrySection}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BroadcastTextSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    color = BroadcastDeepEmerald,
                    shape = CircleShape,
                    border = BorderStroke(0.6.dp, BroadcastCyan.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = item.competitionTypeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BroadcastCyanText
                        ),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Game count + red live dot immediately after the count when live matches exist
        if (gameCount != null && gameCount > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .padding(end = 2.dp)
                    .testTag("league_game_count_${item.slug}")
            ) {
                Text(
                    text = if (gameCount == 1) "1 game" else "$gameCount games",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                        color = BroadcastTextPrimary
                    ),
                    maxLines = 1
                )
                if (hasLiveGames) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(BroadcastCoral)
                            .testTag("league_live_dot_${item.slug}")
                    )
                }
            }
        }

        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("league_fav_${item.slug}")
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = if (isFavorite) {
                    stringResource(R.string.cd_remove_favorite_league)
                } else {
                    stringResource(R.string.cd_add_favorite_league)
                },
                tint = if (isFavorite) BroadcastAmber else BroadcastTextTertiary,
                modifier = Modifier.size(20.dp)
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = BroadcastTextTertiary,
            modifier = Modifier
                .padding(end = 4.dp)
                .size(20.dp)
        )
    }
}

internal fun isLikelyCupSlugOrName(slug: String, name: String): Boolean {
    val lower = "$slug $name".lowercase(Locale.US)
    return lower.contains("cup") ||
        lower.contains("copa") ||
        lower.contains("pokal") ||
        lower.contains("coppa") ||
        lower.contains("coupe") ||
        lower.contains("trophy") ||
        lower.contains("shield") ||
        lower.contains("taca") ||
        lower.contains("taça") ||
        lower.contains("champions") ||
        lower.contains("europa") ||
        lower.contains("conference") ||
        lower.contains("libertadores") ||
        lower.contains("sudamericana") ||
        lower.contains("nations") ||
        lower.contains("euro") ||
        lower.contains("world")
}

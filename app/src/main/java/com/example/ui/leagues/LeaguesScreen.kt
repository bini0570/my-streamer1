package com.example.ui.leagues

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.example.ui.components.LocalHasFixedTopBanner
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

private enum class ConfederationHub(val label: String, val badge: String) {
    ALL("All Regions", "ALL"),
    WORLD("World & FIFA", "FIFA"),
    EUROPE("Europe · UEFA", "UEFA"),
    AMERICAS("Americas", "CONMEBOL / CONCACAF"),
    AFRICA_MENA("Africa & Middle East", "CAF / MENA"),
    ASIA_OCEANIA("Asia & Oceania", "AFC / OFC")
}

private fun classifyConfederation(countrySection: String, region: String): ConfederationHub {
    val combined = "$countrySection $region".lowercase(Locale.US)
    return when {
        combined.contains("world") || combined.contains("fifa") || combined.contains("international") ||
            combined.contains("club") || combined.contains("friendl") -> ConfederationHub.WORLD
        combined.contains("england") || combined.contains("uk") || combined.contains("spain") ||
            combined.contains("italy") || combined.contains("germany") || combined.contains("france") ||
            combined.contains("portugal") || combined.contains("netherlands") || combined.contains("belgium") ||
            combined.contains("scotland") || combined.contains("turkey") || combined.contains("greece") ||
            combined.contains("switzerland") || combined.contains("austria") || combined.contains("denmark") ||
            combined.contains("norway") || combined.contains("sweden") || combined.contains("poland") ||
            combined.contains("europe") || combined.contains("uefa") || combined.contains("croatia") ||
            combined.contains("czech") || combined.contains("russia") || combined.contains("ukraine") ||
            combined.contains("romania") || combined.contains("serbia") || combined.contains("ireland") ||
            combined.contains("wales") || combined.contains("finland") || combined.contains("hungary") ->
            ConfederationHub.EUROPE
        combined.contains("usa") || combined.contains("united states") || combined.contains("america") ||
            combined.contains("mexico") || combined.contains("canada") || combined.contains("brazil") ||
            combined.contains("argentina") || combined.contains("colombia") || combined.contains("chile") ||
            combined.contains("uruguay") || combined.contains("peru") || combined.contains("ecuador") ||
            combined.contains("paraguay") || combined.contains("costa rica") || combined.contains("concacaf") ||
            combined.contains("conmebol") -> ConfederationHub.AMERICAS
        combined.contains("africa") || combined.contains("caf") || combined.contains("saudi") ||
            combined.contains("egypt") || combined.contains("morocco") || combined.contains("algeria") ||
            combined.contains("tunisia") || combined.contains("nigeria") || combined.contains("south africa") ||
            combined.contains("ethiopia") || combined.contains("kenya") || combined.contains("ghana") ||
            combined.contains("qatar") || combined.contains("uae") || combined.contains("emirates") ||
            combined.contains("israel") || combined.contains("iran") || combined.contains("arab") ->
            ConfederationHub.AFRICA_MENA
        combined.contains("asia") || combined.contains("afc") || combined.contains("japan") ||
            combined.contains("korea") || combined.contains("china") || combined.contains("australia") ||
            combined.contains("india") || combined.contains("thailand") || combined.contains("indonesia") ||
            combined.contains("new zealand") || combined.contains("oceania") ->
            ConfederationHub.ASIA_OCEANIA
        else -> ConfederationHub.EUROPE
    }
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
    onOpenGlobalSearch: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(LeaguesDayFilter.ALL) }
    var selectedHub by rememberSaveable { mutableStateOf(ConfederationHub.ALL) }
    var isPullRefreshing by remember { mutableStateOf(false) }
    val hasFixedBanner = LocalHasFixedTopBanner.current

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

    val internationalCups = remember(filteredAll) {
        filteredAll.filter { item ->
            item.isCup && (
                classifyConfederation(item.countrySection, item.region) == ConfederationHub.WORLD ||
                    item.name.contains("Champions", ignoreCase = true) ||
                    item.name.contains("Europa", ignoreCase = true) ||
                    item.name.contains("Libertadores", ignoreCase = true) ||
                    item.name.contains("AFCON", ignoreCase = true) ||
                    item.name.contains("World", ignoreCase = true)
                )
        }.take(16)
    }

    val groupedByCountry = remember(filteredAll, selectedHub) {
        filteredAll
            .groupBy { it.countrySection }
            .entries
            .filter { (country, list) ->
                selectedHub == ConfederationHub.ALL ||
                    classifyConfederation(country, list.firstOrNull()?.region.orEmpty()) == selectedHub
            }
            .toList()
    }

    val groupedByHub = remember(groupedByCountry) {
        groupedByCountry.groupBy { (country, list) ->
            classifyConfederation(country, list.firstOrNull()?.region.orEmpty())
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(if (!hasFixedBanner) Modifier.statusBarsPadding() else Modifier)
            .testTag("leagues_discovery_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Floating Studio Header (Edge-to-Edge)
        Row(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "WORLD COMPETITIONS",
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
                        text = stringResource(R.string.nav_leagues),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = BroadcastTextPrimary
                        ),
                        maxLines = 1
                    )
                    Surface(
                        color = BroadcastElevated,
                        shape = CircleShape,
                        border = BorderStroke(0.75.dp, BroadcastHairline)
                    ) {
                        Text(
                            text = "${directory.size}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = BroadcastTextSecondary,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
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
                            contentDescription = stringResource(R.string.leagues_search_cd),
                            tint = BroadcastTextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // Inline search fallback only when standalone without GlobalSearchSheet
        if (onOpenGlobalSearch == null) {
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
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("leagues_search_input")
            )
        }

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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 128.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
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
                            val todayRows = filteredToday.chunked(2)
                            items(
                                items = todayRows,
                                key = { row -> "today_grid_${row.first().item.slug}" }
                            ) { pair ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .widthIn(max = 680.dp)
                                        .fillMaxWidth()
                                ) {
                                    for (summary in pair) {
                                        LeagueDayGridCard(
                                            item = summary.item,
                                            isFavorite = isFav(summary.item),
                                            gameCount = summary.gameCount,
                                            hasLiveGames = summary.hasLive,
                                            onClick = { onLeagueClick(summary.item) },
                                            onToggleFavorite = { onToggleFavoriteLeague(summary.item) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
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
                            val tomorrowRows = filteredTomorrow.chunked(2)
                            items(
                                items = tomorrowRows,
                                key = { row -> "tomorrow_grid_${row.first().item.slug}" }
                            ) { pair ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .widthIn(max = 680.dp)
                                        .fillMaxWidth()
                                ) {
                                    for (summary in pair) {
                                        LeagueDayGridCard(
                                            item = summary.item,
                                            isFavorite = isFav(summary.item),
                                            gameCount = summary.gameCount,
                                            hasLiveGames = false,
                                            onClick = { onLeagueClick(summary.item) },
                                            onToggleFavorite = { onToggleFavoriteLeague(summary.item) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    LeaguesDayFilter.ALL -> {
                        // Horizontal Favorite Trophy Showcase
                        if (trimmedQuery.isEmpty() && favoriteItems.isNotEmpty()) {
                            item(key = "section_favorites") {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .widthIn(max = 680.dp)
                                        .fillMaxWidth()
                                ) {
                                    StudioSectionHeader(
                                        title = stringResource(R.string.leagues_favorites_title),
                                        badge = "${favoriteItems.size}",
                                        accentColor = BroadcastAmber
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("leagues_favorites_card")
                                    ) {
                                        items(favoriteItems, key = { "fav_card_${it.slug}" }) { item ->
                                            FavoriteLeagueShowcaseCard(
                                                item = item,
                                                onClick = { onLeagueClick(item) },
                                                onToggleFavorite = { onToggleFavoriteLeague(item) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Horizontal International Cups Carousel
                        if (trimmedQuery.isEmpty() && internationalCups.isNotEmpty()) {
                            item(key = "section_international_cups") {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .widthIn(max = 680.dp)
                                        .fillMaxWidth()
                                ) {
                                    StudioSectionHeader(
                                        title = "Major Cups & Tournaments",
                                        badge = "${internationalCups.size}",
                                        accentColor = LuxuryGold
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("leagues_cups_carousel")
                                    ) {
                                        items(internationalCups, key = { "cup_card_${it.slug}" }) { cup ->
                                            FavoriteLeagueShowcaseCard(
                                                item = cup,
                                                onClick = { onLeagueClick(cup) },
                                                onToggleFavorite = { onToggleFavoriteLeague(cup) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // World Confederation Hub Selector Strip
                        item(key = "confederation_hub_strip") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .widthIn(max = 680.dp)
                                    .fillMaxWidth()
                                    .testTag("confederation_filter_strip")
                            ) {
                                items(ConfederationHub.entries, key = { "hub_chip_${it.name}" }) { hub ->
                                    val selected = selectedHub == hub
                                    Surface(
                                        onClick = { selectedHub = hub },
                                        color = if (selected) LuxuryGold else BroadcastSurface,
                                        shape = CircleShape,
                                        border = BorderStroke(
                                            0.85.dp,
                                            if (selected) LuxuryGold else BroadcastHairline
                                        ),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("hub_chip_${hub.name.lowercase()}")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 12.dp)
                                        ) {
                                            Text(
                                                text = hub.label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                    color = if (selected) BroadcastObsidian else BroadcastTextSecondary
                                                ),
                                                maxLines = 1
                                            )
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
                                    onAction = {
                                        searchQuery = ""
                                        selectedHub = ConfederationHub.ALL
                                    },
                                    modifier = Modifier.widthIn(max = 680.dp)
                                )
                            }
                        } else {
                            val hubOrder = listOf(
                                ConfederationHub.WORLD,
                                ConfederationHub.EUROPE,
                                ConfederationHub.AMERICAS,
                                ConfederationHub.AFRICA_MENA,
                                ConfederationHub.ASIA_OCEANIA
                            )
                            var globalCountryIndex = 0
                            for (hub in hubOrder) {
                                val hubCountries = groupedByHub[hub].orEmpty()
                                if (hubCountries.isEmpty()) continue
                                item(key = "hub_hdr_${hub.name}") {
                                    StudioSectionHeader(
                                        title = hub.label,
                                        badge = "${hubCountries.sumOf { it.second.size }}",
                                        accentColor = if (hub == ConfederationHub.WORLD || hub == ConfederationHub.EUROPE) {
                                            LuxuryGold
                                        } else {
                                            BroadcastBrightEmerald
                                        },
                                        modifier = Modifier
                                            .widthIn(max = 680.dp)
                                            .padding(top = 6.dp)
                                    )
                                }
                                val startIdx = globalCountryIndex
                                items(hubCountries, key = { (country, _) -> "country_$country" }) { (country, items) ->
                                    var manualExpanded by rememberSaveable(country) { mutableStateOf<Boolean?>(null) }
                                    val defaultExpanded = (startIdx == 0 && hubCountries.indexOfFirst { it.first == country } < 2)
                                    val isExpanded = if (trimmedQuery.isNotEmpty() || selectedHub != ConfederationHub.ALL) {
                                        true
                                    } else {
                                        manualExpanded ?: defaultExpanded
                                    }
                                    ExpandableCountryFolderCard(
                                        country = country,
                                        leagues = items,
                                        isExpanded = isExpanded,
                                        onToggleExpand = { manualExpanded = !isExpanded },
                                        isFav = isFav,
                                        onLeagueClick = onLeagueClick,
                                        onToggleFavoriteLeague = onToggleFavoriteLeague,
                                        modifier = Modifier.widthIn(max = 680.dp)
                                    )
                                }
                                globalCountryIndex += hubCountries.size
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteLeagueShowcaseCard(
    item: LeagueDirectoryItem,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = BroadcastSurface,
        shape = RoundedCornerShape(18.dp),
        border = glassSpecularBorder(accentColor = BroadcastAmber, width = 0.85.dp),
        modifier = Modifier
            .width(148.dp)
            .testTag("league_row_${item.slug}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(BroadcastAmber.copy(alpha = 0.14f), BroadcastSurface)
                    )
                )
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(14.dp))
                        .background(BroadcastElevated),
                    contentAlignment = Alignment.Center
                ) {
                    LeagueLogoBadge(
                        logoUrl = item.logoUrl,
                        leagueName = item.name,
                        size = 34.dp
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(28.dp)
                        .testTag("league_fav_${item.slug}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = stringResource(R.string.cd_remove_favorite_league),
                        tint = BroadcastAmber,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = item.name,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = BroadcastTextPrimary
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${item.countryFlag} ${item.competitionTypeLabel}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    color = BroadcastTextSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LeagueDayGridCard(
    item: LeagueDirectoryItem,
    isFavorite: Boolean,
    gameCount: Int,
    hasLiveGames: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = BroadcastSurface,
        shape = RoundedCornerShape(18.dp),
        border = glassSpecularBorder(
            accentColor = if (hasLiveGames) BroadcastCoral else if (isFavorite) BroadcastAmber else BroadcastCyan.copy(alpha = 0.45f),
            width = 0.85.dp
        ),
        modifier = modifier.testTag("league_row_${item.slug}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BroadcastElevated),
                    contentAlignment = Alignment.Center
                ) {
                    LeagueLogoBadge(
                        logoUrl = item.logoUrl,
                        leagueName = item.name,
                        size = 30.dp
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .size(32.dp)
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
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = BroadcastTextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.countryFlag} ${item.countrySection}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        color = BroadcastTextSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.testTag("league_game_count_${item.slug}")
            ) {
                if (hasLiveGames) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(BroadcastCoral)
                            .testTag("league_live_dot_${item.slug}")
                    )
                }
                Text(
                    text = if (gameCount == 1) "1 game" else "$gameCount games",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                        color = if (hasLiveGames) BroadcastCoral else BroadcastCyanText
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ExpandableCountryFolderCard(
    country: String,
    leagues: List<LeagueDirectoryItem>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    isFav: (LeagueDirectoryItem) -> Boolean,
    onLeagueClick: (LeagueDirectoryItem) -> Unit,
    onToggleFavoriteLeague: (LeagueDirectoryItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 0f else -180f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "country_folder_chevron"
    )
    PremiumGlassCard(
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = LeagueDirectoryItem.countryFlagFor(country),
                    fontSize = 20.sp
                )
                Text(
                    text = country,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = BroadcastTextPrimary
                    )
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = BroadcastElevated,
                    shape = CircleShape,
                    border = BorderStroke(0.6.dp, BroadcastHairline)
                ) {
                    Text(
                        text = "${leagues.size}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = BroadcastCyanText,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ExpandLess,
                    contentDescription = if (isExpanded) "Collapse $country" else "Expand $country",
                    tint = BroadcastTextTertiary,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(tween(180)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = BroadcastHairline, thickness = 0.5.dp)
                leagues.forEachIndexed { idx, league ->
                    LeagueDirectoryRow(
                        item = league,
                        isFavorite = isFav(league),
                        onClick = { onLeagueClick(league) },
                        onToggleFavorite = { onToggleFavoriteLeague(league) }
                    )
                    if (idx < leagues.lastIndex) {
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("leagues_day_filter_bar")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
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

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                filters.forEach { filter ->
                    val selected = filter == selectedFilter
                    val textColor by animateColorAsState(
                        targetValue = if (selected) BroadcastTextPrimary else BroadcastTextTertiary,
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
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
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
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                    color = if (selected) BroadcastCyanText else BroadcastTextTertiary
                                ),
                                maxLines = 1
                            )
                        }
                        if (filter == LeaguesDayFilter.TODAY && todayHasLive) {
                            Spacer(modifier = Modifier.width(4.dp))
                            PulsingLiveDot(
                                size = 5.5.dp,
                                color = BroadcastCoral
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

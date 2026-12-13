package com.example.onelive.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.onelive.data.ChannelEntity
import com.example.onelive.sports.LiveMatch
import com.example.onelive.sports.MatchDayTab
import com.example.onelive.sports.MatchStatus
import com.example.onelive.sports.MatchesFeed
import com.example.onelive.ui.components.ChannelLogo
import com.example.onelive.ui.components.LivePulseDot
import com.example.onelive.ui.components.TeamCrest
import com.example.onelive.ui.theme.CobaltPrimary
import com.example.onelive.ui.theme.CobaltSoftBg
import com.example.onelive.ui.theme.DeckBorder
import com.example.onelive.ui.theme.DeckElevated
import com.example.onelive.ui.theme.DeckSurface
import com.example.onelive.ui.theme.LiveCrimson
import com.example.onelive.ui.theme.SignalEmerald
import com.example.onelive.ui.theme.StarAmber
import com.example.onelive.ui.theme.TextMuted
import com.example.onelive.ui.theme.TextPrimary
import com.example.onelive.ui.theme.TextSecondary
import com.example.onelive.ui.theme.deckBorder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchesDeckScreen(
    feed: MatchesFeed,
    matchedChannelsByMatchId: Map<String, List<ChannelEntity>>,
    remindedMatchIds: Set<String>,
    onRefresh: () -> Unit,
    onWatchChannel: (LiveMatch, ChannelEntity) -> Unit,
    onToggleReminder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableStateOf(MatchDayTab.TODAY) }
    var selectedLeague by rememberSaveable { mutableStateOf("All") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var pickerMatch by remember { mutableStateOf<LiveMatch?>(null) }

    val baseList = when (selectedTab) {
        MatchDayTab.LIVE -> feed.liveNow
        MatchDayTab.TODAY -> feed.today
        MatchDayTab.TOMORROW -> feed.tomorrow
        MatchDayTab.YESTERDAY -> feed.yesterday
    }

    val leaguesInTab = remember(baseList) {
        listOf("All") + baseList.map { it.leagueName }.distinct()
    }

    val visibleMatches = remember(baseList, selectedLeague, searchQuery) {
        val q = searchQuery.trim()
        baseList.filter { m ->
            val leagueOk = selectedLeague == "All" || m.leagueName == selectedLeague
            val queryOk = q.isEmpty() ||
                m.home.name.contains(q, ignoreCase = true) ||
                m.away.name.contains(q, ignoreCase = true) ||
                m.leagueName.contains(q, ignoreCase = true)
            leagueOk && queryOk
        }
    }

    val groupedByLeague = remember(visibleMatches) {
        visibleMatches.groupBy { it.leagueName }.entries.toList()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("matches_deck_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Live Matches",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "${feed.liveNow.size} live · ${feed.today.size} today",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            IconButton(onClick = onRefresh) {
                if (feed.isLoading) {
                    CircularProgressIndicator(color = SignalEmerald, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = TextPrimary)
                }
            }
        }

        // Day Selector Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MatchDayTab.entries.forEach { tab ->
                val selected = selectedTab == tab
                val label = if (tab == MatchDayTab.LIVE && feed.liveNow.isNotEmpty()) {
                    "Live (${feed.liveNow.size})"
                } else {
                    tab.label
                }
                Surface(
                    onClick = {
                        selectedTab = tab
                        selectedLeague = "All"
                    },
                    color = when {
                        selected && tab == MatchDayTab.LIVE -> LiveCrimson
                        selected -> CobaltPrimary
                        else -> DeckSurface
                    },
                    shape = CircleShape,
                    border = BorderStroke(
                        0.85.dp,
                        when {
                            selected && tab == MatchDayTab.LIVE -> LiveCrimson
                            selected -> CobaltPrimary
                            else -> DeckBorder
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .testTag("matches_tab_${tab.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (selected) Color.White else TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Search input
        Surface(
            color = DeckSurface,
            shape = RoundedCornerShape(14.dp),
            border = deckBorder(if (searchQuery.isNotEmpty()) CobaltPrimary else null),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(42.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(17.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.matches_search_hint),
                            style = MaterialTheme.typography.bodySmall.copy(color = TextMuted),
                            maxLines = 1
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        cursorBrush = SolidColor(CobaltPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("matches_search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear", tint = TextSecondary, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }

        // League Pills
        if (leaguesInTab.size > 2) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(leaguesInTab, key = { "lg_$it" }) { league ->
                    val active = selectedLeague == league
                    Surface(
                        onClick = { selectedLeague = league },
                        color = if (active) SignalEmerald else DeckSurface,
                        shape = CircleShape,
                        border = BorderStroke(0.75.dp, if (active) SignalEmerald else DeckBorder)
                    ) {
                        Text(
                            text = league,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (active) Color(0xFF041A0E) else TextSecondary,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            ),
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        } else {
            Spacer(Modifier.height(8.dp))
        }

        PullToRefreshBox(
            isRefreshing = feed.isLoading,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f)
        ) {
            if (groupedByLeague.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.SportsSoccer, contentDescription = null, tint = TextMuted, modifier = Modifier.size(42.dp))
                        Text(
                            text = if (feed.isLoading) "Loading fixtures…" else "No matches in this tab",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("matches_list")
                ) {
                    groupedByLeague.forEach { (leagueName, matches) ->
                        item("hdr_${selectedTab.name}_$leagueName") {
                            Text(
                                text = "$leagueName (${matches.size})",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = TextSecondary,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            )
                        }
                        items(matches, key = { "${selectedTab.name}_${it.id}" }) { match ->
                            val tvChannels = matchedChannelsByMatchId[match.id].orEmpty()
                            val reminded = match.id in remindedMatchIds
                            MatchDeckCard(
                                match = match,
                                tvChannels = tvChannels,
                                isReminded = reminded,
                                onCardClick = {
                                    when {
                                        tvChannels.size == 1 -> onWatchChannel(match, tvChannels.first())
                                        tvChannels.size > 1 -> pickerMatch = match
                                    }
                                },
                                onSelectChannel = { ch -> onWatchChannel(match, ch) },
                                onToggleReminder = { onToggleReminder(match.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    val activePicker = pickerMatch
    if (activePicker != null) {
        val options = matchedChannelsByMatchId[activePicker.id].orEmpty()
        ModalBottomSheet(
            onDismissRequest = { pickerMatch = null },
            containerColor = DeckSurface,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${activePicker.home.name} vs ${activePicker.away.name}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text("Select live stream channel", style = MaterialTheme.typography.bodySmall)
                options.forEach { ch ->
                    Surface(
                        onClick = {
                            pickerMatch = null
                            onWatchChannel(activePicker, ch)
                        },
                        color = DeckElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = deckBorder(CobaltPrimary.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ChannelLogo(logoUrl = ch.logoUrl, name = ch.name, size = 34.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ch.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                Text(ch.brandTag, style = MaterialTheme.typography.bodySmall)
                            }
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Watch", tint = SignalEmerald)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun MatchDeckCard(
    match: LiveMatch,
    tvChannels: List<ChannelEntity>,
    isReminded: Boolean,
    onCardClick: () -> Unit,
    onSelectChannel: (ChannelEntity) -> Unit,
    onToggleReminder: () -> Unit
) {
    val isLive = match.status == MatchStatus.LIVE
    val isUpcoming = match.status == MatchStatus.UPCOMING
    val localTime = remember(match.startEpochMs) {
        if (match.startEpochMs > 0L) {
            Instant.ofEpochMilli(match.startEpochMs).atZone(ZoneId.systemDefault()).format(TIME_FMT)
        } else {
            match.statusClock.ifBlank { "--:--" }
        }
    }

    Surface(
        color = DeckSurface,
        shape = RoundedCornerShape(16.dp),
        border = deckBorder(if (isLive) LiveCrimson.copy(alpha = 0.5f) else null),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = tvChannels.isNotEmpty(), onClick = onCardClick)
            .testTag("match_card_${match.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Status / Time Badge
                Surface(
                    color = if (isLive) LiveCrimson.copy(alpha = 0.16f) else DeckElevated,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.width(56.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
                    ) {
                        if (isLive) {
                            LivePulseDot(size = 5.dp, color = LiveCrimson)
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = if (isLive) match.statusClock.ifBlank { "LIVE" } else if (isUpcoming) localTime else "FT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isLive) LiveCrimson else TextSecondary,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            maxLines = 1
                        )
                    }
                }

                // Teams & Score
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    TeamScoreRow(teamName = match.home.name, logoUrl = match.home.logoUrl, score = match.home.score)
                    TeamScoreRow(teamName = match.away.name, logoUrl = match.away.logoUrl, score = match.away.score)
                }

                // Watch or Reminder Control
                if (tvChannels.isNotEmpty()) {
                    Surface(
                        onClick = onCardClick,
                        color = if (isLive) SignalEmerald else CobaltSoftBg,
                        shape = CircleShape,
                        modifier = Modifier.testTag("match_watch_${match.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Watch",
                                tint = if (isLive) Color(0xFF041A0E) else Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Watch",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isLive) Color(0xFF041A0E) else Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            )
                        }
                    }
                } else if (isUpcoming) {
                    IconButton(
                        onClick = onToggleReminder,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("match_bell_${match.id}")
                    ) {
                        Icon(
                            imageVector = if (isReminded) Icons.Filled.Notifications else Icons.Outlined.NotificationsNone,
                            contentDescription = "Reminder",
                            tint = if (isReminded) StarAmber else TextMuted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Direct Matched TV Channels Strip
            if (tvChannels.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(tvChannels.take(4), key = { "mch_${match.id}_${it.id}" }) { ch ->
                        Surface(
                            onClick = { onSelectChannel(ch) },
                            color = DeckElevated,
                            shape = CircleShape,
                            border = BorderStroke(0.7.dp, DeckBorder)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                ChannelLogo(logoUrl = ch.logoUrl, name = ch.name, size = 16.dp, cornerRadius = 4.dp)
                                Text(
                                    text = ch.name,
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextPrimary),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamScoreRow(
    teamName: String,
    logoUrl: String?,
    score: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        TeamCrest(logoUrl = logoUrl, teamName = teamName, size = 20.dp)
        Text(
            text = teamName,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (score.isNotBlank()) {
            Text(
                text = score,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.End,
                modifier = Modifier.width(24.dp)
            )
        }
    }
}

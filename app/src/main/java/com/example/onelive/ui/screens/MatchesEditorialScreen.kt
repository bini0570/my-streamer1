package com.example.onelive.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.onelive.tvguide.TvGuideUiState
import com.example.onelive.ui.components.LivePulseDot
import com.example.onelive.ui.components.TeamCrest
import com.example.onelive.ui.theme.AmberGold
import com.example.onelive.ui.theme.EmeraldLive
import com.example.onelive.ui.theme.EmeraldSoft
import com.example.onelive.ui.theme.HairlineGray
import com.example.onelive.ui.theme.InkMuted
import com.example.onelive.ui.theme.InkPrimary
import com.example.onelive.ui.theme.InkSecondary
import com.example.onelive.ui.theme.PaperWhite
import com.example.onelive.ui.theme.PearlCanvas
import com.example.onelive.ui.theme.SoftSlateRail
import com.example.onelive.ui.theme.VermilionRed
import com.example.onelive.ui.theme.VermilionSoft
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val DAY_LABEL_FMT = DateTimeFormatter.ofPattern("EEE dd", Locale.US)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchesEditorialScreen(
    feed: MatchesFeed,
    matchedChannelsByMatchId: Map<String, List<ChannelEntity>>,
    remindedMatchIds: Set<String>,
    guideUiState: TvGuideUiState = TvGuideUiState(),
    onRefresh: () -> Unit,
    onMatchClick: (LiveMatch) -> Unit,
    onWatchChannel: (LiveMatch, ChannelEntity) -> Unit,
    onToggleReminder: (String) -> Unit,
    onSyncTvGuide: (() -> Unit)? = null,
    onApplyGuideUpdate: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableStateOf(MatchDayTab.TODAY) }
    var selectedLeague by rememberSaveable { mutableStateOf("All") }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val baseList = when (selectedTab) {
        MatchDayTab.YESTERDAY -> feed.yesterday
        MatchDayTab.TODAY -> feed.today
        MatchDayTab.LIVE -> feed.liveNow
        MatchDayTab.TOMORROW -> feed.tomorrow
    }

    val leagues = remember(baseList) { listOf("All") + baseList.map { it.leagueName }.distinct() }

    val filtered = remember(baseList, selectedLeague, searchQuery) {
        val q = searchQuery.trim()
        baseList.filter { m ->
            (selectedLeague == "All" || m.leagueName == selectedLeague) &&
                (q.isEmpty() || m.home.name.contains(q, true) || m.away.name.contains(q, true) || m.leagueName.contains(q, true))
        }
    }

    val grouped = remember(filtered) { filtered.groupBy { it.leagueName }.entries.toList() }
    val todayDate = remember { LocalDate.now() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PearlCanvas)
            .testTag("matches_editorial_screen")
    ) {
        // Horizontal Editorial Calendar Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PaperWhite)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MatchDayTab.entries.forEach { tab ->
                val selected = selectedTab == tab
                val topCaption = when (tab) {
                    MatchDayTab.YESTERDAY -> todayDate.minusDays(1).format(DAY_LABEL_FMT)
                    MatchDayTab.TODAY -> "TODAY"
                    MatchDayTab.LIVE -> "ON AIR"
                    MatchDayTab.TOMORROW -> todayDate.plusDays(1).format(DAY_LABEL_FMT)
                }
                val bottomCount = when (tab) {
                    MatchDayTab.LIVE -> "${feed.liveNow.size} live"
                    MatchDayTab.TODAY -> "${feed.today.size} games"
                    MatchDayTab.TOMORROW -> "${feed.tomorrow.size}"
                    MatchDayTab.YESTERDAY -> "${feed.yesterday.size}"
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            selectedTab = tab
                            selectedLeague = "All"
                        }
                        .padding(top = 8.dp)
                        .testTag("matches_tab_${tab.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = topCaption,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = when {
                                selected && tab == MatchDayTab.LIVE -> VermilionRed
                                selected -> InkPrimary
                                else -> InkSecondary
                            },
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = bottomCount,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (tab == MatchDayTab.LIVE && feed.liveNow.isNotEmpty()) VermilionRed else InkMuted
                        ),
                        maxLines = 1
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(2.5.dp)
                            .background(if (selected) VermilionRed else Color.Transparent)
                    )
                }
            }
            IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
                if (feed.isLoading) {
                    CircularProgressIndicator(color = VermilionRed, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = InkSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }
        HorizontalDivider(color = HairlineGray, thickness = 0.8.dp)

        // Flat Hairline Search Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PaperWhite)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = InkMuted, modifier = Modifier.size(17.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = stringResource(R.string.matches_search_hint),
                        style = MaterialTheme.typography.bodySmall.copy(color = InkMuted),
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    cursorBrush = SolidColor(VermilionRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("matches_search_input")
                )
            }
            if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear", tint = InkSecondary, modifier = Modifier.size(15.dp))
                }
            }
        }
        HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)

        // Subtle 6-Site Global TV Guide Status / Incremental Update Bar
        if (guideUiState.savedMatchCount > 0 || guideUiState.isSyncing || guideUiState.pendingDiff?.hasChanges == true) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SoftSlateRail)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val info = when {
                    guideUiState.isSyncing -> "Syncing LiveSoccerTV + 5 global TV guides…"
                    guideUiState.pendingDiff?.hasChanges == true ->
                        "TV Guide update ready (+${guideUiState.pendingDiff.addedMatches} new)"
                    else ->
                        "6-Site TV Guide: ${guideUiState.savedMatchCount} matches cached"
                }
                Text(
                    text = info,
                    style = MaterialTheme.typography.labelSmall.copy(color = InkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (guideUiState.pendingDiff?.hasChanges == true && onApplyGuideUpdate != null) {
                    Text(
                        text = "Apply",
                        style = MaterialTheme.typography.labelSmall.copy(color = EmeraldLive, fontWeight = FontWeight.Bold),
                        modifier = Modifier
                            .clickable(onClick = onApplyGuideUpdate)
                            .padding(start = 8.dp)
                    )
                } else if (!guideUiState.isSyncing && onSyncTvGuide != null) {
                    Text(
                        text = "Check Updates",
                        style = MaterialTheme.typography.labelSmall.copy(color = VermilionRed, fontWeight = FontWeight.Bold),
                        modifier = Modifier
                            .clickable(onClick = onSyncTvGuide)
                            .padding(start = 8.dp)
                    )
                }
            }
            HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)
        }

        // League Strip
        if (leagues.size > 2) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PearlCanvas)
            ) {
                items(leagues, key = { it }) { lg ->
                    val active = selectedLeague == lg
                    Text(
                        text = lg,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (active) VermilionRed else InkSecondary,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                        ),
                        modifier = Modifier
                            .clickable { selectedLeague = lg }
                            .padding(vertical = 2.dp)
                    )
                }
            }
            HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)
        }

        PullToRefreshBox(
            isRefreshing = feed.isLoading,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f)
        ) {
            if (grouped.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.SportsSoccer, contentDescription = null, tint = InkMuted, modifier = Modifier.size(38.dp))
                        Text(
                            text = if (feed.isLoading) "Loading fixtures…" else "No fixtures in this tab",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("matches_list")
                ) {
                    grouped.forEach { (leagueName, rows) ->
                        item("hdr_${selectedTab.name}_$leagueName") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SoftSlateRail)
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = leagueName.uppercase(Locale.US),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = InkSecondary,
                                        letterSpacing = 0.8.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = "${rows.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = InkMuted)
                                )
                            }
                        }

                        items(rows, key = { "${selectedTab.name}_${it.id}" }) { match ->
                            val channels = matchedChannelsByMatchId[match.id].orEmpty()
                            HorizontalVersusRow(
                                match = match,
                                tvChannels = channels,
                                isReminded = match.id in remindedMatchIds,
                                onRowClick = { onMatchClick(match) },
                                onWatchChannel = { ch -> onWatchChannel(match, ch) },
                                onToggleReminder = { onToggleReminder(match.id) }
                            )
                            HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HorizontalVersusRow(
    match: LiveMatch,
    tvChannels: List<ChannelEntity>,
    isReminded: Boolean,
    onRowClick: () -> Unit,
    onWatchChannel: (ChannelEntity) -> Unit,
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PaperWhite)
            .clickable(onClick = onRowClick)
            .padding(horizontal = 12.dp, vertical = 11.dp)
            .testTag("match_row_${match.id}"),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Horizontal Duel Line: [Home Name + Crest]  [Score/Clock]  [Crest + Away Name]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Home Team (Right-Aligned toward Center Score)
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = match.home.name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = InkPrimary
                    ),
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(6.dp))
                TeamCrest(match.home.logoUrl, match.home.name, size = 22.dp)
            }

            // Center Score / Time Column
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(74.dp)
                    .padding(horizontal = 4.dp)
            ) {
                if (isUpcoming) {
                    Text(
                        text = localTime,
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = InkPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    if (tvChannels.isEmpty()) {
                        IconButton(
                            onClick = onToggleReminder,
                            modifier = Modifier
                                .size(22.dp)
                                .testTag("match_bell_${match.id}")
                        ) {
                            Icon(
                                imageVector = if (isReminded) Icons.Filled.Notifications else Icons.Outlined.NotificationsNone,
                                contentDescription = "Reminder",
                                tint = if (isReminded) AmberGold else InkMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        color = if (isLive) VermilionSoft else SoftSlateRail,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "${match.home.score} - ${match.away.score}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (isLive) VermilionRed else InkPrimary,
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        if (isLive) LivePulseDot(size = 4.5.dp, color = VermilionRed)
                        Text(
                            text = if (isLive) match.statusClock.ifBlank { "LIVE" } else "FT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                color = if (isLive) VermilionRed else InkMuted,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }

            // Away Team (Left-Aligned away from Center Score)
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                TeamCrest(match.away.logoUrl, match.away.name, size = 22.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = match.away.name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = InkPrimary
                    ),
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }

        // Direct Playable TV Tags
        if (tvChannels.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(tvChannels.take(3), key = { "mtag_${match.id}_${it.id}" }) { ch ->
                    Surface(
                        onClick = { onWatchChannel(ch) },
                        color = if (isLive) EmeraldSoft else SoftSlateRail,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.testTag("match_watch_${match.id}_${ch.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = if (isLive) EmeraldLive else InkSecondary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = ch.name,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isLive) EmeraldLive else InkPrimary,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

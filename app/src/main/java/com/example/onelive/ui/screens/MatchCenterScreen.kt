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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.onelive.data.ChannelEntity
import com.example.onelive.sports.LiveMatch
import com.example.onelive.sports.MatchCenterData
import com.example.onelive.sports.MatchStatus
import com.example.onelive.tvguide.SavedGuideEntry
import com.example.onelive.ui.components.ChannelLogo
import com.example.onelive.ui.components.LivePulseDot
import com.example.onelive.ui.components.TeamCrest
import com.example.onelive.ui.theme.CharcoalPanel
import com.example.onelive.ui.theme.EmeraldLive
import com.example.onelive.ui.theme.HairlineGray
import com.example.onelive.ui.theme.InkMuted
import com.example.onelive.ui.theme.InkPrimary
import com.example.onelive.ui.theme.InkSecondary
import com.example.onelive.ui.theme.PaperWhite
import com.example.onelive.ui.theme.PearlCanvas
import com.example.onelive.ui.theme.SoftSlateRail
import com.example.onelive.ui.theme.VermilionRed

private enum class CenterTab(val label: String) {
    WATCH("Watch TV"),
    STATS("Stats"),
    EVENTS("Timeline"),
    LINEUPS("Lineups")
}

@Composable
fun MatchCenterScreen(
    match: LiveMatch,
    data: MatchCenterData?,
    isLoading: Boolean,
    matchedChannels: List<ChannelEntity>,
    globalGuideEntry: SavedGuideEntry? = null,
    onBack: () -> Unit,
    onPlayChannel: (ChannelEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable(match.id) { mutableStateOf(CenterTab.WATCH) }
    val isLive = match.status == MatchStatus.LIVE

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PearlCanvas)
            .testTag("match_center_screen")
    ) {
        // Bold Charcoal Match Duel Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(CharcoalPanel)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Text(
                    text = match.leagueName.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White.copy(alpha = 0.75f),
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                if (isLive) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        LivePulseDot(size = 5.5.dp, color = VermilionRed)
                        Text(
                            text = match.statusClock.ifBlank { "LIVE" },
                            style = MaterialTheme.typography.labelSmall.copy(color = VermilionRed, fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 3-Column Duel Banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    TeamCrest(match.home.logoUrl, match.home.name, size = 44.dp)
                    Text(
                        text = match.home.name,
                        style = MaterialTheme.typography.labelLarge.copy(color = Color.White),
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(90.dp)
                ) {
                    Text(
                        text = if (match.status == MatchStatus.UPCOMING) {
                            match.statusClock.ifBlank { "VS" }
                        } else {
                            "${match.home.score} : ${match.away.score}"
                        },
                        style = MaterialTheme.typography.headlineSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold
                        )
                    )
                    val venueText = data?.stadium ?: match.venue
                    if (!venueText.isNullOrBlank()) {
                        Text(
                            text = venueText,
                            style = MaterialTheme.typography.labelSmall.copy(color = Color.White.copy(alpha = 0.65f)),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    TeamCrest(match.away.logoUrl, match.away.name, size = 44.dp)
                    Text(
                        text = match.away.name,
                        style = MaterialTheme.typography.labelLarge.copy(color = Color.White),
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        // Underline Tab Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PaperWhite)
        ) {
            CenterTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { activeTab = tab }
                        .padding(top = 11.dp)
                        .testTag("mc_tab_${tab.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (selected) VermilionRed else InkSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    )
                    Spacer(Modifier.height(9.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(if (selected) VermilionRed else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(color = HairlineGray, thickness = 0.8.dp)

        // Content Body
        LazyColumn(
            contentPadding = PaddingValues(bottom = 28.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(PaperWhite)
        ) {
            when (activeTab) {
                CenterTab.WATCH -> {
                    val broadcasts = (
                        globalGuideEntry?.channels.orEmpty() +
                            data?.broadcasts.orEmpty() +
                            match.broadcastNames
                        ).distinct()
                    if (broadcasts.isNotEmpty()) {
                        item("official_tv") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SoftSlateRail)
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "Global TV Channels: ${broadcasts.joinToString(" · ")}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = InkPrimary, fontWeight = FontWeight.SemiBold)
                                )
                                val sources = globalGuideEntry?.sources.orEmpty()
                                if (sources.isNotEmpty()) {
                                    Text(
                                        text = "Verified via: ${sources.joinToString(", ")}",
                                        style = MaterialTheme.typography.labelSmall.copy(color = InkSecondary, fontSize = 10.sp)
                                    )
                                }
                            }
                        }
                    }

                    if (matchedChannels.isEmpty()) {
                        item("no_matched_channels") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No direct channel matched in your current M3U list. Check Live TV tab to pick any channel manually.",
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        items(matchedChannels, key = { it.id }) { ch ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPlayChannel(ch) }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ChannelLogo(ch.logoUrl, ch.name, size = 36.dp, cornerRadius = 6.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ch.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                    Text(ch.brandTag, style = MaterialTheme.typography.labelSmall.copy(color = InkMuted))
                                }
                                Surface(color = VermilionRed, shape = RoundedCornerShape(6.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                        Text("Play", style = MaterialTheme.typography.labelSmall.copy(color = Color.White, fontWeight = FontWeight.Bold))
                                    }
                                }
                            }
                            HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)
                        }
                    }
                }

                CenterTab.STATS -> {
                    val stats = data?.stats.orEmpty()
                    if (isLoading) {
                        item("loading_stats") { LoadingBox() }
                    } else if (stats.isEmpty()) {
                        item("empty_stats") { EmptyDetailBox("Match stats appear once kickoff begins.") }
                    } else {
                        items(stats, key = { it.label }) { st ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(st.homeValue, style = MaterialTheme.typography.labelLarge.copy(color = VermilionRed))
                                    Text(st.label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                                    Text(st.awayValue, style = MaterialTheme.typography.labelLarge.copy(color = InkPrimary))
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(SoftSlateRail)
                                ) {
                                    val homeW = st.homeRatio.coerceIn(0.05f, 0.95f)
                                    Box(
                                        modifier = Modifier
                                            .weight(homeW)
                                            .height(6.dp)
                                            .background(VermilionRed)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight((1f - homeW).coerceAtLeast(0.05f))
                                            .height(6.dp)
                                            .background(InkPrimary.copy(alpha = 0.78f))
                                    )
                                }
                            }
                            HorizontalDivider(color = HairlineGray, thickness = 0.5.dp)
                        }
                    }
                }

                CenterTab.EVENTS -> {
                    val evs = data?.events.orEmpty()
                    if (isLoading) {
                        item("loading_ev") { LoadingBox() }
                    } else if (evs.isEmpty()) {
                        item("empty_ev") { EmptyDetailBox("No key match events recorded yet.") }
                    } else {
                        items(evs.size, key = { "ev_$it" }) { idx ->
                            val e = evs[idx]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (e.isHome) e.title else "",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = if (e.isGoal) EmeraldLive else InkPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = if (e.isRedCard) VermilionRed else SoftSlateRail,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Text(
                                        text = e.clock,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (e.isRedCard) Color.White else InkPrimary,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = if (!e.isHome) e.title else "",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = if (e.isGoal) EmeraldLive else InkPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            HorizontalDivider(color = HairlineGray, thickness = 0.5.dp)
                        }
                    }
                }

                CenterTab.LINEUPS -> {
                    val home = data?.homeLineup.orEmpty()
                    val away = data?.awayLineup.orEmpty()
                    if (isLoading) {
                        item("loading_lu") { LoadingBox() }
                    } else if (home.isEmpty() && away.isEmpty()) {
                        item("empty_lu") { EmptyDetailBox("Lineups are usually released ~60 minutes before kickoff.") }
                    } else {
                        val maxLen = maxOf(home.size, away.size)
                        item("lu_hdr") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SoftSlateRail)
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(match.home.shortName, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                Text(match.away.shortName, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                        items(maxLen, key = { "lu_$it" }) { idx ->
                            val hp = home.getOrNull(idx)
                            val ap = away.getOrNull(idx)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    if (hp != null) {
                                        Text(
                                            text = "${hp.jersey} ${hp.name} (${hp.position})",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = if (hp.starter) InkPrimary else InkMuted,
                                                fontWeight = if (hp.starter) FontWeight.SemiBold else FontWeight.Normal
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                                    if (ap != null) {
                                        Text(
                                            text = "${ap.name} ${ap.jersey}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = if (ap.starter) InkPrimary else InkMuted,
                                                fontWeight = if (ap.starter) FontWeight.SemiBold else FontWeight.Normal
                                            ),
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = HairlineGray, thickness = 0.5.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingBox() {
    Box(modifier = Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = VermilionRed, strokeWidth = 2.5.dp)
    }
}

@Composable
private fun EmptyDetailBox(text: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Filled.SportsSoccer, contentDescription = null, tint = InkMuted, modifier = Modifier.size(34.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

package com.example.onelive.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.onelive.sports.LeagueItem
import com.example.onelive.sports.StandingRow
import com.example.onelive.ui.components.TeamCrest
import com.example.onelive.ui.theme.CobaltPrimary
import com.example.onelive.ui.theme.DeckBorder
import com.example.onelive.ui.theme.DeckElevated
import com.example.onelive.ui.theme.DeckSurface
import com.example.onelive.ui.theme.SignalEmerald
import com.example.onelive.ui.theme.StarAmber
import com.example.onelive.ui.theme.TextMuted
import com.example.onelive.ui.theme.TextPrimary
import com.example.onelive.ui.theme.TextSecondary
import com.example.onelive.ui.theme.deckBorder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaguesDeckScreen(
    leagues: List<LeagueItem>,
    pinnedLeagues: Set<String>,
    standingsRows: List<StandingRow>,
    isLoadingStandings: Boolean,
    onTogglePin: (String) -> Unit,
    onSelectLeagueForStandings: (LeagueItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeSheetLeague by remember { mutableStateOf<LeagueItem?>(null) }

    val filtered = remember(leagues, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) leagues
        else leagues.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.country.contains(q, ignoreCase = true) ||
                it.region.contains(q, ignoreCase = true)
        }
    }

    val favorites = remember(leagues, pinnedLeagues) {
        leagues.filter { it.name in pinnedLeagues || it.slug in pinnedLeagues }
    }

    val groupedByRegion = remember(filtered) {
        filtered.groupBy { it.region }.entries.toList()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("leagues_deck_screen")
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                text = "Leagues & Standings",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "${leagues.size} world competitions",
                style = MaterialTheme.typography.bodySmall
            )
        }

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
                            text = stringResource(R.string.leagues_search_hint),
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
                            .testTag("leagues_search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear", tint = TextSecondary, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (favorites.isNotEmpty() && searchQuery.isEmpty()) {
                item("pinned_leagues_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "PINNED LEAGUES",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = StarAmber,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(favorites, key = { "fav_lg_${it.slug}" }) { lg ->
                                Surface(
                                    onClick = {
                                        activeSheetLeague = lg
                                        onSelectLeagueForStandings(lg)
                                    },
                                    color = DeckSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = deckBorder(StarAmber, 0.85.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        LeagueCrest(lg.logoUrl, lg.name, 24.dp)
                                        Text(lg.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            groupedByRegion.forEach { (region, items) ->
                item("region_hdr_$region") {
                    Text(
                        text = "$region (${items.size})",
                        style = MaterialTheme.typography.labelMedium.copy(color = TextSecondary, fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(items, key = { it.slug }) { league ->
                    val pinned = league.name in pinnedLeagues || league.slug in pinnedLeagues
                    Surface(
                        color = DeckSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = deckBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                activeSheetLeague = league
                                onSelectLeagueForStandings(league)
                            }
                            .testTag("league_row_${league.slug}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            LeagueCrest(league.logoUrl, league.name, 34.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = league.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = league.country,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1
                                )
                            }
                            IconButton(
                                onClick = { onTogglePin(league.name) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (pinned) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                    contentDescription = "Pin league",
                                    tint = if (pinned) StarAmber else TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val sheetLeague = activeSheetLeague
    if (sheetLeague != null) {
        ModalBottomSheet(
            onDismissRequest = { activeSheetLeague = null },
            containerColor = DeckSurface,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LeagueCrest(sheetLeague.logoUrl, sheetLeague.name, 36.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(sheetLeague.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text("Table Standings", style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { activeSheetLeague = null }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }
                Spacer(Modifier.height(10.dp))
                when {
                    isLoadingStandings -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = SignalEmerald)
                        }
                    }
                    standingsRows.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Standings table not available for this tournament.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    else -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("#", style = MaterialTheme.typography.labelSmall.copy(color = TextMuted), modifier = Modifier.width(26.dp))
                            Text("Team", style = MaterialTheme.typography.labelSmall.copy(color = TextMuted), modifier = Modifier.weight(1f))
                            Text("P", style = MaterialTheme.typography.labelSmall.copy(color = TextMuted), modifier = Modifier.width(30.dp))
                            Text("GD", style = MaterialTheme.typography.labelSmall.copy(color = TextMuted), modifier = Modifier.width(34.dp))
                            Text("PTS", style = MaterialTheme.typography.labelSmall.copy(color = SignalEmerald, fontWeight = FontWeight.Bold), modifier = Modifier.width(34.dp))
                        }
                        HorizontalDivider(color = DeckBorder)
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(standingsRows, key = { "${it.rank}_${it.teamName}" }) { row ->
                                Surface(
                                    color = DeckElevated,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${row.rank}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(26.dp))
                                        TeamCrest(row.teamLogoUrl, row.teamName, 20.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = row.teamName,
                                            style = MaterialTheme.typography.bodySmall.copy(color = TextPrimary, fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text("${row.played}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(30.dp))
                                        Text("${row.goalDiff}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(34.dp))
                                        Text("${row.points}", style = MaterialTheme.typography.labelLarge.copy(color = SignalEmerald), modifier = Modifier.width(34.dp))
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
private fun LeagueCrest(logoUrl: String?, name: String, size: androidx.compose.ui.unit.Dp) {
    if (!logoUrl.isNullOrBlank()) {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(logoUrl).crossfade(true).build(),
            contentDescription = name,
            contentScale = ContentScale.Fit,
            error = {
                Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = StarAmber, modifier = Modifier.size(size))
            },
            modifier = Modifier.size(size)
        )
    } else {
        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = StarAmber, modifier = Modifier.size(size))
    }
}

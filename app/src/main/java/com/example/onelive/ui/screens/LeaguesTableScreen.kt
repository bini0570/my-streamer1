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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.onelive.sports.LeagueItem
import com.example.onelive.sports.StandingRow
import com.example.onelive.ui.components.TeamCrest
import com.example.onelive.ui.theme.AmberGold
import com.example.onelive.ui.theme.EmeraldLive
import com.example.onelive.ui.theme.HairlineGray
import com.example.onelive.ui.theme.InkMuted
import com.example.onelive.ui.theme.InkPrimary
import com.example.onelive.ui.theme.InkSecondary
import com.example.onelive.ui.theme.PaperWhite
import com.example.onelive.ui.theme.PearlCanvas
import com.example.onelive.ui.theme.SoftSlateRail
import com.example.onelive.ui.theme.VermilionRed

@Composable
fun LeaguesTableScreen(
    leagues: List<LeagueItem>,
    standingsRows: List<StandingRow>,
    isLoadingStandings: Boolean,
    onSelectLeague: (LeagueItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedSlug by rememberSaveable { mutableStateOf(leagues.firstOrNull()?.slug ?: "eng.1") }

    val filtered = remember(leagues, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) leagues
        else leagues.filter { it.name.contains(q, true) || it.country.contains(q, true) }
    }

    val activeLeague = remember(leagues, selectedSlug) {
        leagues.firstOrNull { it.slug == selectedSlug } ?: leagues.firstOrNull()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PearlCanvas)
            .testTag("leagues_table_screen")
    ) {
        // Search Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PaperWhite)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = InkMuted, modifier = Modifier.size(17.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = stringResource(R.string.leagues_search_hint),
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
                        .testTag("leagues_search_input")
                )
            }
            if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear", tint = InkSecondary, modifier = Modifier.size(15.dp))
                }
            }
        }
        HorizontalDivider(color = HairlineGray, thickness = 0.65.dp)

        // Circular Story Circles for Quick League Switching
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(PaperWhite)
        ) {
            items(filtered.take(35), key = { it.slug }) { item ->
                val selected = item.slug == activeLeague?.slug
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .width(68.dp)
                        .clickable {
                            selectedSlug = item.slug
                            onSelectLeague(item)
                        }
                        .testTag("league_story_${item.slug}")
                ) {
                    Surface(
                        color = SoftSlateRail,
                        shape = CircleShape,
                        border = BorderStroke(
                            width = if (selected) 2.dp else 0.75.dp,
                            color = if (selected) VermilionRed else HairlineGray
                        ),
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                            if (!item.logoUrl.isNullOrBlank()) {
                                SubcomposeAsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current).data(item.logoUrl).crossfade(true).build(),
                                    contentDescription = item.name,
                                    contentScale = ContentScale.Fit,
                                    error = {
                                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = AmberGold)
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = AmberGold)
                            }
                        }
                    }
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (selected) VermilionRed else InkPrimary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        HorizontalDivider(color = HairlineGray, thickness = 0.8.dp)

        // Broadcast Standings Table
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PaperWhite)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SoftSlateRail)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("#", style = MaterialTheme.typography.labelSmall.copy(color = InkSecondary), modifier = Modifier.width(24.dp))
                Text(
                    text = activeLeague?.name ?: "Standings",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text("P", style = MaterialTheme.typography.labelSmall.copy(color = InkSecondary), modifier = Modifier.width(26.dp), textAlign = TextAlign.Center)
                Text("W-D-L", style = MaterialTheme.typography.labelSmall.copy(color = InkSecondary), modifier = Modifier.width(56.dp), textAlign = TextAlign.Center)
                Text("GD", style = MaterialTheme.typography.labelSmall.copy(color = InkSecondary), modifier = Modifier.width(30.dp), textAlign = TextAlign.Center)
                Text("PTS", style = MaterialTheme.typography.labelSmall.copy(color = VermilionRed, fontWeight = FontWeight.Bold), modifier = Modifier.width(32.dp), textAlign = TextAlign.End)
            }
            HorizontalDivider(color = HairlineGray, thickness = 0.8.dp)

            when {
                isLoadingStandings -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = VermilionRed, strokeWidth = 2.5.dp)
                    }
                }
                standingsRows.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Standings table is not published for this competition.",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                else -> {
                    val totalTeams = standingsRows.size
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        items(standingsRows, key = { "${it.rank}_${it.teamName}" }) { row ->
                            val zoneColor = when {
                                row.rank <= 4 -> EmeraldLive
                                row.rank == 5 -> AmberGold
                                totalTeams >= 14 && row.rank > totalTeams - 3 -> VermilionRed
                                else -> Color.Transparent
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 9.dp)
                                    .padding(end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(22.dp)
                                        .background(zoneColor)
                                )
                                Spacer(Modifier.width(9.dp))
                                Text("${row.rank}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(22.dp))
                                TeamCrest(row.teamLogoUrl, row.teamName, size = 20.dp)
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = row.teamName,
                                    style = MaterialTheme.typography.bodySmall.copy(color = InkPrimary, fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text("${row.played}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(26.dp), textAlign = TextAlign.Center)
                                Text("${row.wins}-${row.draws}-${row.losses}", style = MaterialTheme.typography.labelSmall.copy(color = InkSecondary), modifier = Modifier.width(56.dp), textAlign = TextAlign.Center)
                                Text("${row.goalDiff}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(30.dp), textAlign = TextAlign.Center)
                                Text("${row.points}", style = MaterialTheme.typography.labelLarge.copy(color = InkPrimary, fontWeight = FontWeight.Bold), modifier = Modifier.width(32.dp), textAlign = TextAlign.End)
                            }
                            HorizontalDivider(color = HairlineGray, thickness = 0.5.dp)
                        }
                    }
                }
            }
        }
    }
}

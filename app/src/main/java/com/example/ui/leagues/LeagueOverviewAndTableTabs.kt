package com.example.ui.leagues

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.sports.LeagueDetailsData
import com.example.data.sports.StandingRow
import com.example.data.sports.StandingsGroup
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.TeamCrestImage
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.PremiumGlassCard

@Composable
fun LeagueTableTab(
    data: LeagueDetailsData,
    onTeamClick: (String, String) -> Unit
) {
    if (data.standingsGroups.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyStatePanel(
                icon = Icons.Filled.Leaderboard,
                title = stringResource(R.string.league_table_empty_title),
                description = stringResource(R.string.league_table_empty_desc)
            )
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("league_table_content")
    ) {
        items(data.standingsGroups, key = { it.groupName }) { group ->
            StandingsGroupCard(
                group = group,
                showHeader = data.standingsGroups.size > 1,
                onTeamClick = onTeamClick
            )
        }
    }
}

@Composable
private fun StandingsGroupCard(
    group: StandingsGroup,
    showHeader: Boolean,
    onTeamClick: (String, String) -> Unit
) {
    val hScroll = rememberScrollState()
    val zoneLegend = remember(group.rows) {
        group.rows.mapNotNull { row ->
            val desc = row.noteDescription?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val color = parseStandingZoneColor(row.noteColorHex, desc) ?: return@mapNotNull null
            desc to color
        }.distinctBy { it.first }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showHeader) {
            LeagueSectionLabel(title = group.groupName)
        }

        PremiumGlassCard(modifier = Modifier.testTag("standings_table_card")) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(hScroll)
            ) {
                // Header Row — all 10 required columns: #, Club, P, W, D, L, GF, GA, GD, PTS
                Row(
                    modifier = Modifier
                        .background(BroadcastElevated)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.width(6.dp))
                    TableHeaderCell("#", 26.dp, TextAlign.Center)
                    TableHeaderCell("Club", 154.dp, TextAlign.Start)
                    TableHeaderCell("P", 32.dp, TextAlign.Center)
                    TableHeaderCell("W", 32.dp, TextAlign.Center)
                    TableHeaderCell("D", 32.dp, TextAlign.Center)
                    TableHeaderCell("L", 32.dp, TextAlign.Center)
                    TableHeaderCell("GF", 34.dp, TextAlign.Center)
                    TableHeaderCell("GA", 34.dp, TextAlign.Center)
                    TableHeaderCell("GD", 38.dp, TextAlign.Center)
                    TableHeaderCell("PTS", 40.dp, TextAlign.Center, highlight = true)
                }

                HorizontalDivider(color = BroadcastHairline, thickness = 0.75.dp)

                group.rows.forEachIndexed { idx, row ->
                    StandingTableRow(
                        row = row,
                        onClick = { onTeamClick(row.teamId, row.teamName) }
                    )
                    if (idx < group.rows.lastIndex) {
                        HorizontalDivider(color = BroadcastHairline.copy(alpha = 0.65f), thickness = 0.5.dp)
                    }
                }
            }

            // Qualification & Relegation zone legend
            if (zoneLegend.isNotEmpty()) {
                HorizontalDivider(color = BroadcastHairline, thickness = 0.75.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    zoneLegend.forEach { (desc, color) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = BroadcastTextSecondary
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TableHeaderCell(
    text: String,
    width: Dp,
    align: TextAlign,
    highlight: Boolean = false
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            color = if (highlight) BroadcastBrightEmerald else BroadcastTextTertiary
        ),
        textAlign = align,
        maxLines = 1,
        modifier = Modifier.width(width)
    )
}

@Composable
private fun StandingTableRow(
    row: StandingRow,
    onClick: () -> Unit
) {
    val zoneColor = parseStandingZoneColor(row.noteColorHex, row.noteDescription)
    Row(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("standing_row_${row.teamId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(zoneColor ?: Color.Transparent)
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = "${row.rank}",
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                color = BroadcastTextSecondary,
                fontFeatureSettings = "tnum"
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.width(26.dp)
        )
        Row(
            modifier = Modifier
                .width(154.dp)
                .padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TeamCrestImage(
                logoUrl = row.teamLogoUrl,
                fallbackName = row.teamName,
                size = 20.dp
            )
            Text(
                text = row.teamShortName.ifBlank { row.teamName },
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = BroadcastTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TableStatCell(row.played, 32.dp)
        TableStatCell(row.wins, 32.dp)
        TableStatCell(row.draws ?: "0", 32.dp)
        TableStatCell(row.losses, 32.dp)
        TableStatCell(row.goalsFor ?: "-", 34.dp)
        TableStatCell(row.goalsAgainst ?: "-", 34.dp)
        TableStatCell(row.goalDiff ?: "-", 38.dp)
        Text(
            text = row.points,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = FontWeight.Bold,
                color = BroadcastBrightEmerald,
                fontFeatureSettings = "tnum"
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.width(40.dp)
        )
    }
}

@Composable
private fun TableStatCell(value: String, width: Dp) {
    Text(
        text = value,
        style = MaterialTheme.typography.bodySmall.copy(
            color = BroadcastTextSecondary,
            fontFeatureSettings = "tnum"
        ),
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.width(width)
    )
}

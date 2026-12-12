package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.sports.StandingRow
import com.example.data.sports.StandingsGroup
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastSurface
import androidx.compose.ui.graphics.Brush
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.PremiumGlassCard
import com.example.ui.theme.glassHeaderBrush

@Composable
fun StandingsGroupCard(
    group: StandingsGroup,
    highlightTeamIds: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    PremiumGlassCard(
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            StandingsPanelHeader(title = group.groupName)

            // Column headers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "#",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum",
                        color = BroadcastTextTertiary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(24.dp)
                )
                Text(
                    text = "Team",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BroadcastTextTertiary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 6.dp)
                )
                StandingHeaderCell("P", widthDp = 28)
                StandingHeaderCell("W", widthDp = 26)
                StandingHeaderCell("GD", widthDp = 34)
                StandingHeaderCell("PTS", widthDp = 36, isAccent = true)
            }
            HorizontalDivider(color = BroadcastHairline, thickness = 0.5.dp)

            group.rows.forEachIndexed { rowIdx, row ->
                if (rowIdx > 0) {
                    HorizontalDivider(
                        color = BroadcastHairline,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
                val isPlayingTeam = row.teamId.isNotBlank() && row.teamId in highlightTeamIds
                StandingTableRow(
                    row = row,
                    isHighlighted = isPlayingTeam
                )
            }
        }
    }
}

@Composable
private fun StandingsPanelHeader(title: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(glassHeaderBrush())
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(15.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.verticalGradient(listOf(BroadcastBrightEmerald, BroadcastEmerald))
                    )
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = BroadcastTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        HorizontalDivider(color = BroadcastHairline.copy(alpha = 0.7f), thickness = 0.5.dp)
    }
}

@Composable
private fun StandingHeaderCell(label: String, widthDp: Int, isAccent: Boolean = false) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
            color = if (isAccent) BroadcastBrightEmerald else BroadcastTextTertiary
        ),
        textAlign = TextAlign.Center,
        modifier = Modifier.width(widthDp.dp)
    )
}

@Composable
private fun StandingTableRow(
    row: StandingRow,
    isHighlighted: Boolean
) {
    val zoneColor = remember(row.noteColorHex) { parseStandingsNoteColor(row.noteColorHex) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isHighlighted) BroadcastDeepEmerald.copy(alpha = 0.65f) else Color.Transparent)
            .padding(end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(22.dp)
                .background(
                    color = zoneColor ?: if (isHighlighted) BroadcastEmerald else Color.Transparent,
                    shape = RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp)
                )
        )
        Spacer(modifier = Modifier.width(11.dp))
        Text(
            text = "${row.rank}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFeatureSettings = "tnum",
                fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium,
                color = if (isHighlighted) BroadcastBrightEmerald else BroadcastTextSecondary
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.width(24.dp)
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TeamCrestImage(
                logoUrl = row.teamLogoUrl,
                fallbackName = row.teamShortName,
                size = 20.dp
            )
            Text(
                text = row.teamShortName,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium,
                    color = if (isHighlighted) BroadcastTextPrimary else BroadcastTextPrimary.copy(alpha = 0.9f)
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        StandingValueCell(row.played, widthDp = 28)
        StandingValueCell(row.wins, widthDp = 26)
        StandingValueCell(row.goalDiff ?: "0", widthDp = 34)
        StandingValueCell(row.points, widthDp = 36, isBold = true, isHighlighted = isHighlighted)
    }
}

@Composable
private fun StandingValueCell(
    value: String,
    widthDp: Int,
    isBold: Boolean = false,
    isHighlighted: Boolean = false
) {
    Text(
        text = value,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.sp,
            fontFeatureSettings = "tnum",
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            color = when {
                isHighlighted && isBold -> BroadcastBrightEmerald
                isBold -> BroadcastTextPrimary
                else -> BroadcastTextSecondary
            }
        ),
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.width(widthDp.dp)
    )
}

private fun parseStandingsNoteColor(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    val cleaned = hex.trim().removePrefix("#")
    return runCatching {
        val colorInt = android.graphics.Color.parseColor("#$cleaned")
        Color(colorInt)
    }.getOrNull()
}

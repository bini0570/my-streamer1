package com.example.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.sports.LineupPlayer
import com.example.data.sports.MatchSummaryDetails
import com.example.data.sports.SportEvent
import com.example.data.sports.TeamLineup
import com.example.ui.components.StandingsGroupCard
import com.example.ui.components.TeamCrestImage
import com.example.ui.theme.BroadcastAwayAccent
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.PremiumGlassCard
import com.example.ui.theme.glassHeaderBrush

/**
 * Standings tab content inside MatchPlayerScreen.
 */
@Composable
fun MatchStandingsContent(
    event: SportEvent,
    summary: MatchSummaryDetails?,
    isLoading: Boolean,
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier
) {
    val groups = summary?.standingsGroups.orEmpty()
    val homeId = event.homeTeam?.id
    val awayId = event.awayTeam?.id

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("match_standings_list"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isLoading && groups.isEmpty()) {
            item(key = "standings_loading") {
                SectionLoadingCard(label = "Loading standings…")
            }
            return@LazyColumn
        }

        if (groups.isEmpty()) {
            item(key = "standings_empty") {
                SectionEmptyCard(
                    icon = Icons.Filled.Leaderboard,
                    title = "Standings unavailable"
                )
            }
            return@LazyColumn
        }

        groups.forEachIndexed { idx, group ->
            item(key = "standings_group_${idx}_${group.groupName}") {
                StandingsGroupCard(
                    group = group,
                    highlightTeamIds = setOfNotNull(homeId, awayId)
                )
            }
        }
    }
}

/**
 * Lineups tab content inside MatchPlayerScreen:
 * Shows BOTH teams on one full football pitch, followed immediately by side-by-side
 * Home (left) and Away (right) substitutes.
 */
@Composable
fun MatchLineupsContent(
    event: SportEvent,
    summary: MatchSummaryDetails?,
    isLoading: Boolean,
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier
) {
    val homeLineup = summary?.homeLineup
    val awayLineup = summary?.awayLineup
    val hasAnyLineup = homeLineup != null || awayLineup != null

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("match_lineups_list"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isLoading && !hasAnyLineup) {
            item(key = "lineups_loading") {
                SectionLoadingCard(label = "Loading lineups…")
            }
            return@LazyColumn
        }

        if (!hasAnyLineup) {
            item(key = "lineups_empty") {
                SectionEmptyCard(
                    icon = Icons.Filled.Groups,
                    title = "Lineups not available yet"
                )
            }
            return@LazyColumn
        }

        if (homeLineup != null && awayLineup != null) {
            if (homeLineup.starters.isNotEmpty() || awayLineup.starters.isNotEmpty()) {
                item(key = "lineup_full_pitch") {
                    FullFieldDualTeamLineupBoard(
                        homeTeam = homeLineup,
                        awayTeam = awayLineup
                    )
                }
            }

            if (homeLineup.substitutes.isNotEmpty() || awayLineup.substitutes.isNotEmpty()) {
                item(key = "lineup_dual_subs") {
                    DualTeamSubstitutesCard(
                        homeTeam = homeLineup,
                        awayTeam = awayLineup
                    )
                }
            }
        } else {
            val singleTeam = homeLineup ?: awayLineup!!
            val isHome = homeLineup != null
            if (singleTeam.starters.isNotEmpty()) {
                item(key = "lineup_board_${singleTeam.teamId}") {
                    FootballPitchLineupBoard(
                        team = singleTeam,
                        isHomeTeam = isHome
                    )
                }
            }
            if (singleTeam.substitutes.isNotEmpty()) {
                item(key = "lineup_subs_${singleTeam.teamId}") {
                    LineupListCard(
                        title = "${singleTeam.teamName} · Substitutes",
                        players = singleTeam.substitutes
                    )
                }
            }
        }
    }
}

/**
 * Side-by-side two-column Substitutes card directly below the full pitch:
 * Home substitutes on the left, Away substitutes on the right.
 */
@Composable
private fun DualTeamSubstitutesCard(
    homeTeam: TeamLineup,
    awayTeam: TeamLineup
) {
    val homeSubs = homeTeam.substitutes
    val awaySubs = awayTeam.substitutes
    val rowCount = maxOf(homeSubs.size, awaySubs.size)

    PremiumGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lineup_dual_subs_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DetailPanelHeader(title = "Substitutes")

            // Left (Home) / Right (Away) team sub-header strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .background(BroadcastElevated.copy(alpha = 0.55f)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(BroadcastEmerald)
                    )
                    TeamCrestImage(
                        logoUrl = homeTeam.teamLogoUrl,
                        fallbackName = homeTeam.teamName,
                        size = 18.dp
                    )
                    Text(
                        text = homeTeam.teamName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BroadcastTextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Box(
                    modifier = Modifier
                        .width(0.75.dp)
                        .fillMaxHeight()
                        .background(BroadcastHairline)
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(BroadcastAwayAccent)
                    )
                    TeamCrestImage(
                        logoUrl = awayTeam.teamLogoUrl,
                        fallbackName = awayTeam.teamName,
                        size = 18.dp
                    )
                    Text(
                        text = awayTeam.teamName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BroadcastTextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            HorizontalDivider(color = BroadcastHairline, thickness = 0.5.dp)

            for (idx in 0 until rowCount) {
                if (idx > 0) {
                    HorizontalDivider(
                        color = BroadcastHairline.copy(alpha = 0.7f),
                        thickness = 0.5.dp
                    )
                }
                val homePlayer = homeSubs.getOrNull(idx)
                val awayPlayer = awaySubs.getOrNull(idx)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (homePlayer != null) {
                            DualSubPlayerCell(
                                player = homePlayer,
                                accentColor = BroadcastEmerald
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(0.75.dp)
                            .fillMaxHeight()
                            .background(BroadcastHairline.copy(alpha = 0.7f))
                    )

                    Box(modifier = Modifier.weight(1f)) {
                        if (awayPlayer != null) {
                            DualSubPlayerCell(
                                player = awayPlayer,
                                accentColor = BroadcastAwayAccent
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DualSubPlayerCell(
    player: LineupPlayer,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.14f))
                .border(0.75.dp, accentColor.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = player.jersey?.takeIf { it.isNotBlank() } ?: "•",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                    color = BroadcastTextPrimary
                ),
                maxLines = 1
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = player.name,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = BroadcastTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            player.position?.takeIf { it.isNotBlank() }?.let { pos ->
                Text(
                    text = pos,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        color = BroadcastTextTertiary
                    ),
                    maxLines = 1
                )
            }
        }

        if (player.subbedIn) {
            Icon(
                imageVector = Icons.Filled.ArrowUpward,
                contentDescription = "Subbed in",
                tint = BroadcastBrightEmerald,
                modifier = Modifier.size(13.dp)
            )
        }
        if (player.subbedOut) {
            Icon(
                imageVector = Icons.Filled.ArrowDownward,
                contentDescription = "Subbed out",
                tint = BroadcastCoral,
                modifier = Modifier.size(13.dp)
            )
        }
        player.rating?.let { ratingVal ->
            PlayerRatingChip(rating = ratingVal, compact = true)
        }
    }
}

@Composable
private fun LineupListCard(
    title: String,
    players: List<LineupPlayer>
) {
    PremiumGlassCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DetailPanelHeader(title = title)
            players.forEachIndexed { idx, player ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = BroadcastHairline,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(BroadcastElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = player.jersey ?: "•",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                                color = BroadcastTextPrimary
                            ),
                            maxLines = 1
                        )
                    }
                    Text(
                        text = player.name,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Medium,
                            color = BroadcastTextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (player.subbedIn) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = "Subbed in",
                            tint = BroadcastBrightEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (player.subbedOut) {
                        Icon(
                            imageVector = Icons.Filled.ArrowDownward,
                            contentDescription = "Subbed out",
                            tint = BroadcastCoral,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    player.rating?.let { ratingVal ->
                        PlayerRatingChip(rating = ratingVal)
                    }
                    player.position?.takeIf { it.isNotBlank() }?.let { pos ->
                        Box(
                            modifier = Modifier
                                .background(BroadcastElevated, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = pos,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontFeatureSettings = "tnum",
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
private fun DetailPanelHeader(
    title: String
) {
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
private fun SectionLoadingCard(label: String) {
    PremiumGlassCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(
                color = BroadcastBrightEmerald,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(color = BroadcastTextSecondary)
            )
        }
    }
}

@Composable
private fun SectionEmptyCard(
    icon: ImageVector,
    title: String
) {
    PremiumGlassCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(BroadcastElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = BroadcastBrightEmerald,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = BroadcastTextPrimary
                ),
                textAlign = TextAlign.Center
            )
        }
    }
}

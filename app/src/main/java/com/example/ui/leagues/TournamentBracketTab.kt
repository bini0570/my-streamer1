package com.example.ui.leagues

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.sports.EventStatus
import com.example.data.sports.LeagueDetailsData
import com.example.data.sports.SportEvent
import com.example.data.sports.SportsDateFilter
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PulsingLiveDot
import com.example.ui.components.TeamCrestImage
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastOnAccent
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val BRACKET_CARD_WIDTH = 216.dp
private val BRACKET_CONNECTOR_WIDTH = 34.dp
private val BRACKET_CARD_HEIGHT = 104.dp
private val BRACKET_BASE_SLOT_HEIGHT = 124.dp
private val CHAMPION_CARD_WIDTH = 168.dp

private data class BracketTeam(
    val id: String,
    val name: String,
    val shortName: String,
    val logoUrl: String?
)

private enum class WinnerSide { TOP, BOTTOM }

private data class BracketTie(
    val id: String,
    val roundIndex: Int,
    val slotIndex: Int,
    val topTeam: BracketTeam?,
    val bottomTeam: BracketTeam?,
    val topScore: String?,
    val bottomScore: String?,
    val status: EventStatus,
    val statusBadge: String,
    val legSummary: String?,
    val realWinner: WinnerSide?,
    val effectiveWinner: WinnerSide?,
    val isUserProjected: Boolean,
    val primaryEvent: SportEvent?
) {
    val advancingTeam: BracketTeam?
        get() = when (effectiveWinner) {
            WinnerSide.TOP -> topTeam
            WinnerSide.BOTTOM -> bottomTeam
            null -> null
        }
}

private data class BracketRoundColumn(
    val roundIndex: Int,
    val title: String,
    val shortTitle: String,
    val ties: List<BracketTie>
)

private data class TournamentBracketModel(
    val rounds: List<BracketRoundColumn>,
    val champion: BracketTeam?,
    val championIsProjected: Boolean
)

@Composable
fun TournamentBracketTab(
    data: LeagueDetailsData,
    activeZone: ZoneId,
    onMatchClick: (SportEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    var userPicks by remember(data.leagueSlug) { mutableStateOf<Map<String, WinnerSide>>(emptyMap()) }

    val baseRounds = remember(data.matches, activeZone) {
        buildBaseKnockoutRounds(data.matches, activeZone)
    }

    if (baseRounds.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyStatePanel(
                icon = Icons.Filled.AccountTree,
                title = stringResource(R.string.league_bracket_empty_title),
                description = stringResource(R.string.league_bracket_empty_desc)
            )
        }
        return
    }

    val bracket = remember(baseRounds, userPicks) {
        propagateBracketWinners(baseRounds, userPicks)
    }

    val hScrollState = rememberScrollState()
    val vScrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    var activeJumpIndex by remember(data.leagueSlug) { mutableStateOf(0) }

    val baseSlotCount = bracket.rounds.firstOrNull()?.ties?.size ?: 1
    val totalBracketHeight: Dp = BRACKET_BASE_SLOT_HEIGHT * baseSlotCount

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("tournament_bracket_content")
    ) {
        // Round quick-jump chips + Reset Picks button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(bracket.rounds, key = { idx, col -> "jump_${idx}_${col.shortTitle}" }) { idx, col ->
                    val selected = activeJumpIndex == idx
                    Surface(
                        color = if (selected) BroadcastEmerald else BroadcastSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            0.85.dp,
                            if (selected) BroadcastEmerald else BroadcastHairline
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                activeJumpIndex = idx
                                val targetPx = with(density) {
                                    ((BRACKET_CARD_WIDTH + BRACKET_CONNECTOR_WIDTH) * idx).toPx().toInt()
                                }
                                coroutineScope.launch {
                                    hScrollState.animateScrollTo(targetPx)
                                }
                            }
                            .testTag("bracket_round_chip_$idx")
                    ) {
                        Text(
                            text = col.shortTitle,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (selected) BroadcastOnAccent else BroadcastTextSecondary
                            ),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            if (userPicks.isNotEmpty()) {
                Surface(
                    color = BroadcastDeepEmerald,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.75.dp, BroadcastEmerald.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .padding(end = 16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { userPicks = emptyMap() }
                        .testTag("bracket_reset_picks")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.league_bracket_reset),
                            tint = BroadcastBrightEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.league_bracket_reset),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = BroadcastBrightEmerald
                            )
                        )
                    }
                }
            }
        }

        // Subtle interactive instruction hint
        Text(
            text = stringResource(R.string.league_bracket_hint),
            style = MaterialTheme.typography.labelSmall.copy(
                color = BroadcastTextTertiary,
                fontSize = 11.sp
            ),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Scrollable Bracket Canvas (vertical + horizontal)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(vScrollState)
        ) {
            Column(
                modifier = Modifier
                    .horizontalScroll(hScrollState)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                // Round Column Headers
                Row(verticalAlignment = Alignment.CenterVertically) {
                    bracket.rounds.forEachIndexed { rIdx, round ->
                        Box(
                            modifier = Modifier.width(BRACKET_CARD_WIDTH),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = BroadcastElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.6.dp, BroadcastHairline)
                            ) {
                                Text(
                                    text = round.title,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = BroadcastTextPrimary,
                                        letterSpacing = 0.3.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                        if (rIdx < bracket.rounds.lastIndex) {
                            Spacer(modifier = Modifier.width(BRACKET_CONNECTOR_WIDTH))
                        }
                    }
                    // Connector + Champion header
                    Spacer(modifier = Modifier.width(BRACKET_CONNECTOR_WIDTH))
                    Box(
                        modifier = Modifier.width(CHAMPION_CARD_WIDTH),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = BroadcastDeepEmerald,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.75.dp, BroadcastEmerald.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = stringResource(R.string.league_bracket_champion),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = BroadcastBrightEmerald,
                                    letterSpacing = 0.4.sp
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Connected Bracket Body
                Row(
                    modifier = Modifier.height(totalBracketHeight),
                    verticalAlignment = Alignment.Top
                ) {
                    bracket.rounds.forEachIndexed { rIdx, round ->
                        val multiplier = 1 shl rIdx
                        val cellHeight = BRACKET_BASE_SLOT_HEIGHT * multiplier

                        // Match cards column
                        Column(
                            modifier = Modifier
                                .width(BRACKET_CARD_WIDTH)
                                .fillMaxHeight()
                        ) {
                            round.ties.forEach { tie ->
                                Box(
                                    modifier = Modifier
                                        .width(BRACKET_CARD_WIDTH)
                                        .height(cellHeight),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BracketMatchCard(
                                        tie = tie,
                                        onSelectWinner = { side ->
                                            if (tie.realWinner == null) {
                                                val team = if (side == WinnerSide.TOP) tie.topTeam else tie.bottomTeam
                                                if (team != null) {
                                                    userPicks = userPicks.toMutableMap().apply {
                                                        if (this[tie.id] == side) remove(tie.id) else put(tie.id, side)
                                                    }
                                                }
                                            }
                                        },
                                        onOpenMatch = {
                                            tie.primaryEvent?.let(onMatchClick)
                                        }
                                    )
                                }
                            }
                        }

                        // Connector lines to next round
                        if (rIdx < bracket.rounds.lastIndex) {
                            BracketConnectorColumn(
                                ties = round.ties,
                                cellHeight = cellHeight,
                                totalHeight = totalBracketHeight
                            )
                        }
                    }

                    // Final -> Champion connector
                    val finalTie = bracket.rounds.lastOrNull()?.ties?.firstOrNull()
                    FinalToChampionConnector(
                        hasChampion = bracket.champion != null,
                        totalHeight = totalBracketHeight
                    )

                    // Champion Trophy Card centered vertically
                    Box(
                        modifier = Modifier
                            .width(CHAMPION_CARD_WIDTH)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        ChampionCard(
                            champion = bracket.champion,
                            isProjected = bracket.championIsProjected,
                            hasFinalLive = finalTie?.status == EventStatus.LIVE
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun BracketConnectorColumn(
    ties: List<BracketTie>,
    cellHeight: Dp,
    totalHeight: Dp
) {
    val activeColor = BroadcastEmerald
    val idleColor = BroadcastHairline

    Canvas(
        modifier = Modifier
            .width(BRACKET_CONNECTOR_WIDTH)
            .height(totalHeight)
    ) {
        val cellPx = cellHeight.toPx()
        val midX = size.width * 0.5f
        val activeStroke = Stroke(
            width = 2.2.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        val idleStroke = Stroke(
            width = 1.4.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        var idx = 0
        while (idx < ties.size) {
            val topTie = ties[idx]
            val bottomTie = ties.getOrNull(idx + 1)
            val yTop = (idx + 0.5f) * cellPx

            if (bottomTie == null) {
                val hasAdv = topTie.advancingTeam != null
                drawLine(
                    color = if (hasAdv) activeColor else idleColor,
                    start = Offset(0f, yTop),
                    end = Offset(size.width, yTop),
                    strokeWidth = if (hasAdv) activeStroke.width else idleStroke.width,
                    cap = StrokeCap.Round
                )
                break
            }

            val yBottom = (idx + 1.5f) * cellPx
            val yMid = (yTop + yBottom) * 0.5f
            val topAdvances = topTie.advancingTeam != null
            val bottomAdvances = bottomTie.advancingTeam != null

            // Top branch
            val topPath = Path().apply {
                moveTo(0f, yTop)
                lineTo(midX, yTop)
                lineTo(midX, yMid)
            }
            drawPath(
                path = topPath,
                color = if (topAdvances) activeColor else idleColor,
                style = if (topAdvances) activeStroke else idleStroke
            )

            // Bottom branch
            val bottomPath = Path().apply {
                moveTo(0f, yBottom)
                lineTo(midX, yBottom)
                lineTo(midX, yMid)
            }
            drawPath(
                path = bottomPath,
                color = if (bottomAdvances) activeColor else idleColor,
                style = if (bottomAdvances) activeStroke else idleStroke
            )

            // Outgoing stem into next round match
            val anyAdvances = topAdvances || bottomAdvances
            drawLine(
                color = if (anyAdvances) activeColor else idleColor,
                start = Offset(midX, yMid),
                end = Offset(size.width, yMid),
                strokeWidth = if (anyAdvances) activeStroke.width else idleStroke.width,
                cap = StrokeCap.Round
            )

            idx += 2
        }
    }
}

@Composable
private fun FinalToChampionConnector(
    hasChampion: Boolean,
    totalHeight: Dp
) {
    val lineColor = if (hasChampion) BroadcastEmerald else BroadcastHairline
    Canvas(
        modifier = Modifier
            .width(BRACKET_CONNECTOR_WIDTH)
            .height(totalHeight)
    ) {
        val centerY = size.height * 0.5f
        drawLine(
            color = lineColor,
            start = Offset(0f, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = if (hasChampion) 2.4.dp.toPx() else 1.4.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun BracketMatchCard(
    tie: BracketTie,
    onSelectWinner: (WinnerSide) -> Unit,
    onOpenMatch: () -> Unit
) {
    val isLive = tie.status == EventStatus.LIVE
    val borderColor = when {
        isLive -> BroadcastCoral.copy(alpha = 0.85f)
        tie.effectiveWinner != null -> BroadcastEmerald.copy(alpha = 0.65f)
        else -> BroadcastHairline
    }

    Surface(
        color = BroadcastSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (isLive) 1.25.dp else 0.85.dp, borderColor),
        shadowElevation = 2.dp,
        modifier = Modifier
            .width(BRACKET_CARD_WIDTH)
            .height(BRACKET_CARD_HEIGHT)
            .testTag("bracket_tie_${tie.id}")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Card meta bar (tap to open real match details)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BroadcastElevated.copy(alpha = 0.65f))
                    .then(
                        if (tie.primaryEvent != null) Modifier.clickable(onClick = onOpenMatch)
                        else Modifier
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isLive) {
                        PulsingLiveDot(size = 5.dp, color = BroadcastCoral)
                    }
                    Text(
                        text = tie.statusBadge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isLive) BroadcastCoral else BroadcastTextSecondary,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!tie.legSummary.isNullOrBlank()) {
                    Text(
                        text = tie.legSummary,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            color = BroadcastTextTertiary,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1
                    )
                } else if (tie.isUserProjected) {
                    Text(
                        text = "PICK",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = BroadcastBrightEmerald
                        )
                    )
                }
            }

            HorizontalDivider(color = BroadcastHairline, thickness = 0.5.dp)

            // Top Team Row
            BracketTeamRow(
                team = tie.topTeam,
                score = tie.topScore,
                isWinner = tie.effectiveWinner == WinnerSide.TOP,
                isLoser = tie.effectiveWinner == WinnerSide.BOTTOM,
                canPick = tie.realWinner == null && tie.topTeam != null,
                onClick = {
                    if (tie.realWinner == null && tie.topTeam != null) {
                        onSelectWinner(WinnerSide.TOP)
                    } else if (tie.primaryEvent != null) {
                        onOpenMatch()
                    }
                },
                modifier = Modifier.weight(1f)
            )

            HorizontalDivider(
                color = BroadcastHairline.copy(alpha = 0.65f),
                thickness = 0.5.dp,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            // Bottom Team Row
            BracketTeamRow(
                team = tie.bottomTeam,
                score = tie.bottomScore,
                isWinner = tie.effectiveWinner == WinnerSide.BOTTOM,
                isLoser = tie.effectiveWinner == WinnerSide.TOP,
                canPick = tie.realWinner == null && tie.bottomTeam != null,
                onClick = {
                    if (tie.realWinner == null && tie.bottomTeam != null) {
                        onSelectWinner(WinnerSide.BOTTOM)
                    } else if (tie.primaryEvent != null) {
                        onOpenMatch()
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BracketTeamRow(
    team: BracketTeam?,
    score: String?,
    isWinner: Boolean,
    isLoser: Boolean,
    canPick: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rowBg = if (isWinner) BroadcastDeepEmerald.copy(alpha = 0.85f) else Color.Transparent
    val nameColor = when {
        team == null -> BroadcastTextTertiary
        isWinner -> BroadcastTextPrimary
        isLoser -> BroadcastTextSecondary
        else -> BroadcastTextPrimary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(enabled = team != null, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (team != null) {
            TeamCrestImage(
                logoUrl = team.logoUrl,
                fallbackName = team.name,
                size = 20.dp
            )
        } else {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(BroadcastElevated),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "?",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        color = BroadcastTextTertiary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        Text(
            text = team?.shortName?.ifBlank { team.name } ?: "TBD",
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (isWinner) FontWeight.Bold else FontWeight.Medium,
                color = nameColor,
                fontSize = 12.5.sp
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (isWinner) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "Winner",
                tint = BroadcastBrightEmerald,
                modifier = Modifier.size(14.dp)
            )
        }

        if (!score.isNullOrBlank()) {
            // Rule #4: Large, clear, high-contrast scores (never green)
            Text(
                text = score,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isLoser) BroadcastTextSecondary else BroadcastTextPrimary,
                    fontSize = 14.sp,
                    fontFeatureSettings = "tnum"
                ),
                textAlign = TextAlign.End,
                modifier = Modifier.width(24.dp)
            )
        } else if (canPick && !isWinner) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(BroadcastHairline)
            )
        }
    }
}

@Composable
private fun ChampionCard(
    champion: BracketTeam?,
    isProjected: Boolean,
    hasFinalLive: Boolean
) {
    Surface(
        color = if (champion != null) BroadcastDeepEmerald else BroadcastSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (champion != null) 1.4.dp else 0.85.dp,
            color = when {
                hasFinalLive -> BroadcastCoral.copy(alpha = 0.8f)
                champion != null -> BroadcastEmerald
                else -> BroadcastHairline
            }
        ),
        shadowElevation = if (champion != null) 4.dp else 1.dp,
        modifier = Modifier
            .width(CHAMPION_CARD_WIDTH)
            .testTag("bracket_champion_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = if (champion != null) BroadcastEmerald else BroadcastElevated,
                shape = CircleShape,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.EmojiEvents,
                        contentDescription = stringResource(R.string.league_bracket_champion),
                        tint = if (champion != null) BroadcastOnAccent else BroadcastAmber,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (champion != null) {
                TeamCrestImage(
                    logoUrl = champion.logoUrl,
                    fallbackName = champion.name,
                    size = 42.dp
                )
                Text(
                    text = champion.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = BroadcastTextPrimary
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isProjected) {
                        stringResource(R.string.league_bracket_projected_winner)
                    } else {
                        stringResource(R.string.league_bracket_winner)
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BroadcastBrightEmerald,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    textAlign = TextAlign.Center
                )
            } else {
                Text(
                    text = "TBD",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = BroadcastTextTertiary
                    )
                )
                Text(
                    text = stringResource(R.string.league_bracket_awaiting_final),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BroadcastTextTertiary
                    ),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private enum class KnockoutStage(val rank: Int, val title: String, val shortTitle: String, val targetTies: Int) {
    ROUND_OF_16(0, "Round of 16", "R16", 8),
    QUARTER_FINALS(1, "Quarter-Finals", "QF", 4),
    SEMI_FINALS(2, "Semi-Finals", "SF", 2),
    FINAL(3, "Final", "Final", 1)
}

private data class RawTieData(
    val topTeam: BracketTeam,
    val bottomTeam: BracketTeam,
    val topScore: String?,
    val bottomScore: String?,
    val status: EventStatus,
    val statusBadge: String,
    val legSummary: String?,
    val winner: WinnerSide?,
    val primaryEvent: SportEvent
)

private fun buildBaseKnockoutRounds(
    matches: List<SportEvent>,
    activeZone: ZoneId
): List<BracketRoundColumn> {
    if (matches.isEmpty()) return emptyList()

    val sorted = matches
        .filter { ev ->
            val round = ev.roundLabel?.lowercase(Locale.US).orEmpty()
            !round.contains("third") && !round.contains("3rd")
        }
        .sortedBy { it.startTimeUtc }

    if (sorted.isEmpty()) return emptyList()

    // Try classifying matches by explicit knockout round label first
    val byStage = LinkedHashMap<KnockoutStage, MutableList<SportEvent>>()
    for (ev in sorted) {
        val stage = classifyKnockoutStage(ev.roundLabel)
        if (stage != null) {
            byStage.getOrPut(stage) { ArrayList() }.add(ev)
        }
    }

    val stageTiesMap: Map<KnockoutStage, List<RawTieData>> = if (byStage.isNotEmpty()) {
        byStage.mapValues { (_, list) -> mergeTwoLeggedTies(list, activeZone) }
    } else {
        // Fallback: group chronologically into clusters & map the most recent knockout rounds
        val clusters = ArrayList<MutableList<SportEvent>>()
        for (ev in sorted) {
            val evDate = ev.startTimeUtc.atZone(activeZone).toLocalDate()
            val last = clusters.lastOrNull()
            if (last == null) {
                clusters.add(mutableListOf(ev))
            } else {
                val anchorDate = last.last().startTimeUtc.atZone(activeZone).toLocalDate()
                if (ChronoUnit.DAYS.between(anchorDate, evDate) <= 5L) {
                    last.add(ev)
                } else {
                    clusters.add(mutableListOf(ev))
                }
            }
        }
        val mergedClusters = clusters.map { mergeTwoLeggedTies(it, activeZone) }.filter { it.isNotEmpty() }
        if (mergedClusters.isEmpty()) return emptyList()

        // Take up to the last 4 knockout rounds
        val recentClusters = mergedClusters.takeLast(4)
        val firstSize = recentClusters.first().size
        val startStage = when {
            firstSize > 4 -> KnockoutStage.ROUND_OF_16
            firstSize > 2 -> KnockoutStage.QUARTER_FINALS
            firstSize > 1 -> KnockoutStage.SEMI_FINALS
            else -> KnockoutStage.FINAL
        }
        val mapped = LinkedHashMap<KnockoutStage, List<RawTieData>>()
        recentClusters.forEachIndexed { idx, ties ->
            val stageRank = (startStage.rank + idx).coerceAtMost(KnockoutStage.FINAL.rank)
            val stage = KnockoutStage.entries.first { it.rank == stageRank }
            val existing = mapped[stage].orEmpty()
            mapped[stage] = (existing + ties).take(stage.targetTies)
        }
        mapped
    }

    if (stageTiesMap.isEmpty()) return emptyList()

    val earliestStage = stageTiesMap.keys.minBy { it.rank }
    val activeStages = KnockoutStage.entries.filter { it.rank >= earliestStage.rank }

    return activeStages.mapIndexed { rIdx, stage ->
        val rawTies = stageTiesMap[stage].orEmpty().take(stage.targetTies)
        val slots = (0 until stage.targetTies).map { slotIdx ->
            val raw = rawTies.getOrNull(slotIdx)
            val id = "${stage.name}_$slotIdx"
            if (raw != null) {
                BracketTie(
                    id = id,
                    roundIndex = rIdx,
                    slotIndex = slotIdx,
                    topTeam = raw.topTeam,
                    bottomTeam = raw.bottomTeam,
                    topScore = raw.topScore,
                    bottomScore = raw.bottomScore,
                    status = raw.status,
                    statusBadge = raw.statusBadge,
                    legSummary = raw.legSummary,
                    realWinner = raw.winner,
                    effectiveWinner = raw.winner,
                    isUserProjected = false,
                    primaryEvent = raw.primaryEvent
                )
            } else {
                BracketTie(
                    id = id,
                    roundIndex = rIdx,
                    slotIndex = slotIdx,
                    topTeam = null,
                    bottomTeam = null,
                    topScore = null,
                    bottomScore = null,
                    status = EventStatus.UPCOMING,
                    statusBadge = stage.shortTitle,
                    legSummary = null,
                    realWinner = null,
                    effectiveWinner = null,
                    isUserProjected = false,
                    primaryEvent = null
                )
            }
        }
        BracketRoundColumn(
            roundIndex = rIdx,
            title = stage.title,
            shortTitle = stage.shortTitle,
            ties = slots
        )
    }
}

private fun classifyKnockoutStage(roundLabel: String?): KnockoutStage? {
    val lower = roundLabel?.trim()?.lowercase(Locale.US).orEmpty()
    if (lower.isBlank()) return null
    return when {
        lower.contains("quarter") || lower == "qf" || lower.contains("1/4") -> KnockoutStage.QUARTER_FINALS
        lower.contains("semi") || lower == "sf" || lower.contains("1/2") -> KnockoutStage.SEMI_FINALS
        lower.contains("round of 16") || lower.contains("last 16") || lower.contains("eighth") || lower.contains("1/8") -> KnockoutStage.ROUND_OF_16
        lower == "final" || lower.endsWith(" final") || lower.contains("championship") -> KnockoutStage.FINAL
        else -> null
    }
}

private fun mergeTwoLeggedTies(
    events: List<SportEvent>,
    activeZone: ZoneId
): List<RawTieData> {
    val groupedByPair = LinkedHashMap<String, MutableList<SportEvent>>()
    for (ev in events) {
        val h = ev.homeTeam?.id?.takeIf { it.isNotBlank() } ?: ev.homeTeam?.name?.lowercase(Locale.US) ?: "h_${ev.id}"
        val a = ev.awayTeam?.id?.takeIf { it.isNotBlank() } ?: ev.awayTeam?.name?.lowercase(Locale.US) ?: "a_${ev.id}"
        val pairKey = if (h <= a) "${h}__${a}" else "${a}__${h}"
        groupedByPair.getOrPut(pairKey) { ArrayList() }.add(ev)
    }

    val dateFmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)

    return groupedByPair.values.mapNotNull { pairEvents ->
        val ordered = pairEvents.sortedBy { it.startTimeUtc }
        val first = ordered.firstOrNull() ?: return@mapNotNull null
        val last = ordered.last()

        val teamA = first.homeTeam?.let {
            BracketTeam(
                id = it.id.ifBlank { it.name },
                name = it.name,
                shortName = it.shortName.ifBlank { it.name },
                logoUrl = it.logoUrl
            )
        } ?: return@mapNotNull null
        val teamB = first.awayTeam?.let {
            BracketTeam(
                id = it.id.ifBlank { it.name },
                name = it.name,
                shortName = it.shortName.ifBlank { it.name },
                logoUrl = it.logoUrl
            )
        } ?: return@mapNotNull null

        if (ordered.size == 1) {
            val status = first.status
            val homeGoals = first.homeTeam.score?.trim()?.toIntOrNull()
            val awayGoals = first.awayTeam.score?.trim()?.toIntOrNull()
            val winner = if (status == EventStatus.FINISHED && homeGoals != null && awayGoals != null) {
                when {
                    homeGoals > awayGoals -> WinnerSide.TOP
                    awayGoals > homeGoals -> WinnerSide.BOTTOM
                    else -> null
                }
            } else {
                null
            }
            val badge = when (status) {
                EventStatus.LIVE -> first.clockDisplay ?: first.statusDetail.ifBlank { "LIVE" }
                EventStatus.FINISHED -> first.statusDetail.ifBlank { "FT" }
                else -> {
                    val dt = first.startTimeUtc.atZone(activeZone)
                    "${dt.format(dateFmt)} · ${SportsDateFilter.formatTime(first.startTimeUtc, activeZone, false)}"
                }
            }
            RawTieData(
                topTeam = teamA,
                bottomTeam = teamB,
                topScore = if (status == EventStatus.LIVE || status == EventStatus.FINISHED) first.homeTeam.score else null,
                bottomScore = if (status == EventStatus.LIVE || status == EventStatus.FINISHED) first.awayTeam.score else null,
                status = status,
                statusBadge = badge,
                legSummary = null,
                winner = winner,
                primaryEvent = first
            )
        } else {
            // Two-legged aggregate calculation
            var aggA = 0
            var aggB = 0
            var anyScored = false
            val legParts = ArrayList<String>(ordered.size)
            for (leg in ordered) {
                val legHomeIsA = (leg.homeTeam?.id?.isNotBlank() == true && leg.homeTeam.id == teamA.id) ||
                    leg.homeTeam?.name.equals(teamA.name, ignoreCase = true)
                val hScore = leg.homeTeam?.score?.trim()?.toIntOrNull()
                val aScore = leg.awayTeam?.score?.trim()?.toIntOrNull()
                if (hScore != null && aScore != null && (leg.status == EventStatus.FINISHED || leg.status == EventStatus.LIVE)) {
                    anyScored = true
                    if (legHomeIsA) {
                        aggA += hScore
                        aggB += aScore
                        legParts.add("$hScore-$aScore")
                    } else {
                        aggA += aScore
                        aggB += hScore
                        legParts.add("$aScore-$hScore")
                    }
                }
            }
            val anyLive = ordered.any { it.status == EventStatus.LIVE }
            val allFinished = ordered.all { it.status == EventStatus.FINISHED }
            val status = when {
                anyLive -> EventStatus.LIVE
                allFinished -> EventStatus.FINISHED
                else -> EventStatus.UPCOMING
            }
            val winner = if (allFinished && anyScored) {
                when {
                    aggA > aggB -> WinnerSide.TOP
                    aggB > aggA -> WinnerSide.BOTTOM
                    else -> null
                }
            } else {
                null
            }
            val liveLeg = ordered.firstOrNull { it.status == EventStatus.LIVE }
            val badge = when {
                liveLeg != null -> liveLeg.clockDisplay ?: "LIVE · AGG"
                allFinished -> "AGG"
                else -> "${last.startTimeUtc.atZone(activeZone).format(dateFmt)} · 2 Legs"
            }
            RawTieData(
                topTeam = teamA,
                bottomTeam = teamB,
                topScore = if (anyScored) "$aggA" else null,
                bottomScore = if (anyScored) "$aggB" else null,
                status = status,
                statusBadge = badge,
                legSummary = legParts.takeIf { it.isNotEmpty() }?.joinToString(" / "),
                winner = winner,
                primaryEvent = liveLeg ?: last
            )
        }
    }
}

private fun propagateBracketWinners(
    baseRounds: List<BracketRoundColumn>,
    userPicks: Map<String, WinnerSide>
): TournamentBracketModel {
    val resolvedRounds = ArrayList<BracketRoundColumn>(baseRounds.size)

    for (rIdx in baseRounds.indices) {
        val baseCol = baseRounds[rIdx]
        val prevTies = resolvedRounds.getOrNull(rIdx - 1)?.ties

        val resolvedTies = baseCol.ties.mapIndexed { slotIdx, baseTie ->
            val feederTop = prevTies?.getOrNull(slotIdx * 2)?.advancingTeam
            val feederBottom = prevTies?.getOrNull(slotIdx * 2 + 1)?.advancingTeam

            // Use real team if already scheduled, otherwise auto-advance winner from previous round
            val topTeam = baseTie.topTeam ?: feederTop
            val bottomTeam = baseTie.bottomTeam ?: feederBottom

            val pick = userPicks[baseTie.id]?.takeIf { side ->
                (side == WinnerSide.TOP && topTeam != null) ||
                    (side == WinnerSide.BOTTOM && bottomTeam != null)
            }
            val effectiveWinner = baseTie.realWinner ?: pick
            val isProjected = baseTie.realWinner == null && pick != null

            baseTie.copy(
                topTeam = topTeam,
                bottomTeam = bottomTeam,
                effectiveWinner = effectiveWinner,
                isUserProjected = isProjected
            )
        }

        resolvedRounds.add(baseCol.copy(ties = resolvedTies))
    }

    val finalTie = resolvedRounds.lastOrNull()?.ties?.firstOrNull()
    return TournamentBracketModel(
        rounds = resolvedRounds,
        champion = finalTie?.advancingTeam,
        championIsProjected = finalTie?.isUserProjected == true
    )
}

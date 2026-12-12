package com.example.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.sports.LineupPlayer
import com.example.data.sports.TeamLineup
import com.example.ui.components.TeamCrestImage
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastAwayAccent
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastObsidian
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.PremiumGlassCard
import com.example.ui.theme.glassHeaderBrush
import java.util.Locale

private val PitchTurfDark = Color(0xFF1B2414)
private val PitchTurfBand = Color(0xFF232F1A)
private val RatingEliteBlue = Color(0xFF636B2F)
private val RatingGoodGreen = Color(0xFF88915C)
private val RatingMidAmber = Color(0xFFC58B1E)

/**
 * Displays BOTH teams' Starting XIs simultaneously on one full vertical football pitch:
 * - Top half: Home team (GK near top goal -> Defense -> Midfield -> Attack near halfway line)
 * - Bottom half: Away team (Attack near halfway line -> Midfield -> Defense -> GK near bottom goal)
 */
@Composable
fun FullFieldDualTeamLineupBoard(
    homeTeam: TeamLineup,
    awayTeam: TeamLineup,
    modifier: Modifier = Modifier
) {
    // Top half (Home attacks downward): GK at top, forwards near halfway line,
    // mirrored left-to-right so Home RB faces Away LW directly across the halfway line.
    val homeRows = remember(homeTeam.formation, homeTeam.starters) {
        buildFootballFormationRows(homeTeam.formation, homeTeam.starters)
            .reversed()
            .map { it.reversed() }
    }
    // Bottom half (Away attacks upward): forwards near halfway line, GK at bottom.
    val awayRows = remember(awayTeam.formation, awayTeam.starters) {
        buildFootballFormationRows(awayTeam.formation, awayTeam.starters)
    }

    PremiumGlassCard(
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lineup_full_pitch_board")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LineupBoardHeader(
                team = homeTeam,
                subtitle = "Home · Starting XI",
                accentColor = BroadcastEmerald
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(696.dp)
                    .drawBehind {
                        // Alternating mowed turf bands across the full pitch
                        drawRect(color = PitchTurfDark)
                        val stripeCount = 12
                        val stripeH = size.height / stripeCount
                        for (i in 0 until stripeCount) {
                            if (i % 2 == 1) {
                                drawRect(
                                    color = PitchTurfBand,
                                    topLeft = Offset(0f, i * stripeH),
                                    size = Size(size.width, stripeH)
                                )
                            }
                        }

                        // Crisp white full-pitch markings
                        val lineColor = Color.White.copy(alpha = 0.24f)
                        val stroke = Stroke(width = 1.2.dp.toPx())
                        val marginX = 10.dp.toPx()
                        val marginY = 10.dp.toPx()
                        val pitchW = size.width - marginX * 2f
                        val pitchH = size.height - marginY * 2f

                        // Outer touchlines & goal lines
                        drawRoundRect(
                            color = lineColor,
                            topLeft = Offset(marginX, marginY),
                            size = Size(pitchW, pitchH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                            style = stroke
                        )

                        // Halfway line & center circle
                        val midY = marginY + pitchH / 2f
                        val centerX = size.width / 2f
                        drawLine(
                            color = lineColor,
                            start = Offset(marginX, midY),
                            end = Offset(marginX + pitchW, midY),
                            strokeWidth = stroke.width
                        )
                        val centerRadius = (pitchW * 0.145f).coerceAtMost(44.dp.toPx())
                        drawCircle(
                            color = lineColor,
                            radius = centerRadius,
                            center = Offset(centerX, midY),
                            style = stroke
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 2.5.dp.toPx(),
                            center = Offset(centerX, midY)
                        )

                        // Top & bottom penalty areas
                        val penBoxW = pitchW * 0.56f
                        val penBoxH = pitchH * 0.125f
                        val goalBoxW = pitchW * 0.26f
                        val goalBoxH = pitchH * 0.048f

                        // Top penalty box (Home goal)
                        drawRect(
                            color = lineColor,
                            topLeft = Offset(centerX - penBoxW / 2f, marginY),
                            size = Size(penBoxW, penBoxH),
                            style = stroke
                        )
                        drawRect(
                            color = lineColor,
                            topLeft = Offset(centerX - goalBoxW / 2f, marginY),
                            size = Size(goalBoxW, goalBoxH),
                            style = stroke
                        )
                        drawArc(
                            color = lineColor,
                            startAngle = 25f,
                            sweepAngle = 130f,
                            useCenter = false,
                            topLeft = Offset(centerX - 30.dp.toPx(), marginY + penBoxH - 22.dp.toPx()),
                            size = Size(60.dp.toPx(), 34.dp.toPx()),
                            style = stroke
                        )

                        // Bottom penalty box (Away goal)
                        drawRect(
                            color = lineColor,
                            topLeft = Offset(centerX - penBoxW / 2f, marginY + pitchH - penBoxH),
                            size = Size(penBoxW, penBoxH),
                            style = stroke
                        )
                        drawRect(
                            color = lineColor,
                            topLeft = Offset(centerX - goalBoxW / 2f, marginY + pitchH - goalBoxH),
                            size = Size(goalBoxW, goalBoxH),
                            style = stroke
                        )
                        drawArc(
                            color = lineColor,
                            startAngle = 205f,
                            sweepAngle = 130f,
                            useCenter = false,
                            topLeft = Offset(centerX - 30.dp.toPx(), marginY + pitchH - penBoxH - 12.dp.toPx()),
                            size = Size(60.dp.toPx(), 34.dp.toPx()),
                            style = stroke
                        )

                        // Corner arcs
                        val cornerD = 14.dp.toPx()
                        drawArc(lineColor, 0f, 90f, false, Offset(marginX - cornerD / 2f, marginY - cornerD / 2f), Size(cornerD, cornerD), style = stroke)
                        drawArc(lineColor, 90f, 90f, false, Offset(marginX + pitchW - cornerD / 2f, marginY - cornerD / 2f), Size(cornerD, cornerD), style = stroke)
                        drawArc(lineColor, 270f, 90f, false, Offset(marginX - cornerD / 2f, marginY + pitchH - cornerD / 2f), Size(cornerD, cornerD), style = stroke)
                        drawArc(lineColor, 180f, 90f, false, Offset(marginX + pitchW - cornerD / 2f, marginY + pitchH - cornerD / 2f), Size(cornerD, cornerD), style = stroke)
                    }
                    .padding(horizontal = 6.dp, vertical = 14.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // TOP HALF — HOME TEAM (GK at top -> Forwards near center)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        homeRows.forEachIndexed { rowIdx, rowPlayers ->
                            val isGkRow = rowIdx == 0 &&
                                rowPlayers.size == 1 &&
                                (isGoalkeeper(rowPlayers.first()) || rowPlayers.first().formationPlace == 1)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                rowPlayers.forEach { player ->
                                    PitchPlayerNode(
                                        player = player,
                                        badgeColor = if (isGkRow || isGoalkeeper(player)) BroadcastAmber else BroadcastEmerald,
                                        compact = rowPlayers.size >= 4,
                                        dualPitch = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // BOTTOM HALF — AWAY TEAM (Forwards near center -> GK at bottom)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        awayRows.forEachIndexed { rowIdx, rowPlayers ->
                            val isGkRow = rowIdx == awayRows.lastIndex &&
                                rowPlayers.size == 1 &&
                                (isGoalkeeper(rowPlayers.first()) || rowPlayers.first().formationPlace == 1)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                rowPlayers.forEach { player ->
                                    PitchPlayerNode(
                                        player = player,
                                        badgeColor = if (isGkRow || isGoalkeeper(player)) BroadcastAmber else BroadcastAwayAccent,
                                        compact = rowPlayers.size >= 4,
                                        dualPitch = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LineupBoardHeader(
                team = awayTeam,
                subtitle = "Away · Starting XI",
                accentColor = BroadcastAwayAccent
            )
        }
    }
}

/**
 * Displays a single football team's Starting XI positioned in their true tactical formation structure
 * on a line-drawn pitch board (fallback when only one team's lineup is published).
 */
@Composable
fun FootballPitchLineupBoard(
    team: TeamLineup,
    isHomeTeam: Boolean,
    modifier: Modifier = Modifier
) {
    val rows = remember(team.formation, team.starters) {
        buildFootballFormationRows(team.formation, team.starters)
    }
    val jerseyColor = if (isHomeTeam) BroadcastEmerald else BroadcastAwayAccent

    PremiumGlassCard(
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lineup_pitch_board")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LineupBoardHeader(
                team = team,
                subtitle = "Starting XI"
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(432.dp)
                    .drawBehind {
                        // Alternating mowed turf bands
                        drawRect(color = PitchTurfDark)
                        val stripeCount = 8
                        val stripeH = size.height / stripeCount
                        for (i in 0 until stripeCount) {
                            if (i % 2 == 1) {
                                drawRect(
                                    color = PitchTurfBand,
                                    topLeft = Offset(0f, i * stripeH),
                                    size = Size(size.width, stripeH)
                                )
                            }
                        }

                        // Crisp white tactical pitch markings
                        val lineColor = Color.White.copy(alpha = 0.22f)
                        val stroke = Stroke(width = 1.2.dp.toPx())
                        val marginX = 12.dp.toPx()
                        val marginY = 12.dp.toPx()
                        val pitchW = size.width - marginX * 2f
                        val pitchH = size.height - marginY * 2f

                        // Outer touchline & goal lines
                        drawRoundRect(
                            color = lineColor,
                            topLeft = Offset(marginX, marginY),
                            size = Size(pitchW, pitchH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                            style = stroke
                        )

                        // Halfway line & center circle
                        val midY = marginY + pitchH / 2f
                        val centerX = size.width / 2f
                        drawLine(
                            color = lineColor,
                            start = Offset(marginX, midY),
                            end = Offset(marginX + pitchW, midY),
                            strokeWidth = stroke.width
                        )
                        val centerRadius = (pitchW * 0.14f).coerceAtMost(42.dp.toPx())
                        drawCircle(
                            color = lineColor,
                            radius = centerRadius,
                            center = Offset(centerX, midY),
                            style = stroke
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 2.5.dp.toPx(),
                            center = Offset(centerX, midY)
                        )

                        // Top & bottom penalty boxes
                        val penBoxW = pitchW * 0.56f
                        val penBoxH = pitchH * 0.155f
                        val goalBoxW = pitchW * 0.26f
                        val goalBoxH = pitchH * 0.058f

                        // Top box (attacking goal)
                        drawRect(
                            color = lineColor,
                            topLeft = Offset(centerX - penBoxW / 2f, marginY),
                            size = Size(penBoxW, penBoxH),
                            style = stroke
                        )
                        drawRect(
                            color = lineColor,
                            topLeft = Offset(centerX - goalBoxW / 2f, marginY),
                            size = Size(goalBoxW, goalBoxH),
                            style = stroke
                        )
                        drawArc(
                            color = lineColor,
                            startAngle = 25f,
                            sweepAngle = 130f,
                            useCenter = false,
                            topLeft = Offset(centerX - 30.dp.toPx(), marginY + penBoxH - 22.dp.toPx()),
                            size = Size(60.dp.toPx(), 34.dp.toPx()),
                            style = stroke
                        )

                        // Bottom box (defending goal / goalkeeper)
                        drawRect(
                            color = lineColor,
                            topLeft = Offset(centerX - penBoxW / 2f, marginY + pitchH - penBoxH),
                            size = Size(penBoxW, penBoxH),
                            style = stroke
                        )
                        drawRect(
                            color = lineColor,
                            topLeft = Offset(centerX - goalBoxW / 2f, marginY + pitchH - goalBoxH),
                            size = Size(goalBoxW, goalBoxH),
                            style = stroke
                        )
                        drawArc(
                            color = lineColor,
                            startAngle = 205f,
                            sweepAngle = 130f,
                            useCenter = false,
                            topLeft = Offset(centerX - 30.dp.toPx(), marginY + pitchH - penBoxH - 12.dp.toPx()),
                            size = Size(60.dp.toPx(), 34.dp.toPx()),
                            style = stroke
                        )

                        // Corner arcs
                        val cornerD = 14.dp.toPx()
                        drawArc(lineColor, 0f, 90f, false, Offset(marginX - cornerD / 2f, marginY - cornerD / 2f), Size(cornerD, cornerD), style = stroke)
                        drawArc(lineColor, 90f, 90f, false, Offset(marginX + pitchW - cornerD / 2f, marginY - cornerD / 2f), Size(cornerD, cornerD), style = stroke)
                        drawArc(lineColor, 270f, 90f, false, Offset(marginX - cornerD / 2f, marginY + pitchH - cornerD / 2f), Size(cornerD, cornerD), style = stroke)
                        drawArc(lineColor, 180f, 90f, false, Offset(marginX + pitchW - cornerD / 2f, marginY + pitchH - cornerD / 2f), Size(cornerD, cornerD), style = stroke)
                    }
                    .padding(horizontal = 8.dp, vertical = 18.dp)
            ) {
                // Attacking direction subtle pill
                Text(
                    text = "ATK ↑",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.40f)
                    ),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 8.dp)
                )

                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    rows.forEachIndexed { rowIdx, rowPlayers ->
                        val isGkRow = rowIdx == rows.lastIndex &&
                            rowPlayers.size == 1 &&
                            (isGoalkeeper(rowPlayers.first()) || rowPlayers.first().formationPlace == 1)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            rowPlayers.forEach { player ->
                                PitchPlayerNode(
                                    player = player,
                                    badgeColor = if (isGkRow || isGoalkeeper(player)) BroadcastAmber else jerseyColor,
                                    compact = rowPlayers.size >= 5,
                                    modifier = Modifier.weight(1f)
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
private fun LineupBoardHeader(
    team: TeamLineup,
    subtitle: String,
    accentColor: Color = BroadcastEmerald
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(glassHeaderBrush(accentColor = accentColor))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        TeamCrestImage(
            logoUrl = team.teamLogoUrl,
            fallbackName = team.teamName,
            size = 20.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = team.teamName,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BroadcastTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    color = BroadcastTextTertiary
                ),
                maxLines = 1
            )
        }
        team.formation?.takeIf { it.isNotBlank() }?.let { form ->
            val pillBg = if (accentColor == BroadcastEmerald) {
                BroadcastDeepEmerald
            } else {
                accentColor.copy(alpha = 0.16f)
            }
            val pillText = if (accentColor == BroadcastEmerald) {
                BroadcastBrightEmerald
            } else {
                accentColor
            }
            Box(
                modifier = Modifier
                    .background(pillBg, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = form,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                        color = pillText
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PitchPlayerNode(
    player: LineupPlayer,
    badgeColor: Color,
    compact: Boolean,
    dualPitch: Boolean = false,
    modifier: Modifier = Modifier
) {
    val displayName = remember(player.name) { compactPlayerLabel(player.name) }
    val circleSize = when {
        dualPitch && compact -> 27.dp
        dualPitch -> 30.dp
        compact -> 32.dp
        else -> 36.dp
    }
    val badgeText = player.jersey?.takeIf { it.isNotBlank() }
        ?: player.position?.takeIf { it.isNotBlank() }
        ?: "•"

    Column(
        modifier = modifier.padding(horizontal = if (dualPitch) 1.dp else 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (dualPitch) 2.dp else 3.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(circleSize)
                    .clip(CircleShape)
                    .background(badgeColor)
                    .border(
                        width = 1.5.dp,
                        color = Color.White.copy(alpha = 0.85f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = if (compact) 11.sp else 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                        color = if (badgeColor == BroadcastAmber) BroadcastObsidian else Color.White
                    ),
                    maxLines = 1
                )
            }

            // Out-of-10 numeric match rating badge (number only, e.g. "7.8") at top-right of card
            player.rating?.let { ratingVal ->
                PlayerRatingChip(
                    rating = ratingVal,
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 12.dp, y = (-5).dp)
                )
            }

            // Subbed-out badge at top-left so it never overlaps the rating number
            if (player.subbedOut) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = (-4).dp, y = (-3).dp)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(BroadcastObsidian)
                        .border(1.dp, BroadcastCoral, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowDownward,
                        contentDescription = "Subbed out",
                        tint = BroadcastCoral,
                        modifier = Modifier.size(9.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .widthIn(max = when {
                    dualPitch && compact -> 64.dp
                    dualPitch -> 76.dp
                    compact -> 68.dp
                    else -> 84.dp
                })
                .background(BroadcastObsidian.copy(alpha = 0.82f), RoundedCornerShape(5.dp))
                .padding(horizontal = if (dualPitch) 4.dp else 5.dp, vertical = if (dualPitch) 1.5.dp else 2.dp)
        ) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (dualPitch) 9.sp else if (compact) 9.5.sp else 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BroadcastTextPrimary
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Crisp numeric match rating chip (out of 10, number only — e.g. "7.8").
 */
@Composable
fun PlayerRatingChip(
    rating: Double,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        rating >= 8.0 -> RatingEliteBlue
        rating >= 7.0 -> RatingGoodGreen
        rating >= 6.0 -> RatingMidAmber
        else -> BroadcastCoral
    }
    val formatted = remember(rating) {
        String.format(Locale.US, "%.1f", rating)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(0.75.dp, BroadcastObsidian.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
            .padding(
                horizontal = if (compact) 4.dp else 6.dp,
                vertical = if (compact) 1.dp else 2.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = formatted,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (compact) 8.5.sp else 10.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
                color = Color.White
            ),
            maxLines = 1
        )
    }
}

/**
 * Arranges a football team's Starting XI into accurate tactical pitch rows ordered top-to-bottom:
 * Forwards -> Attacking Midfield -> Midfield -> Defensive Midfield -> Defense -> Goalkeeper,
 * with every row strictly ordered Left -> Right using true tactical coordinates rather than
 * ESPN's classic jersey-slot `formationPlace` numbers (where e.g. fp=4 is CM, fp=6 is CD-L).
 */
internal fun buildFootballFormationRows(
    formation: String?,
    starters: List<LineupPlayer>
): List<List<LineupPlayer>> {
    if (starters.isEmpty()) return emptyList()

    val gk = starters.firstOrNull { isGoalkeeper(it) }
        ?: starters.firstOrNull { it.formationPlace == 1 }
        ?: starters.first()

    val outfieldRaw = starters.filter { it !== gk }
    if (outfieldRaw.isEmpty()) return listOf(listOf(gk))

    val hasPositionHints = outfieldRaw.any { !it.position.isNullOrBlank() }

    // Order outfield strictly by tactical depth (Defense 0 -> Wing-backs 1 -> DM 2 -> MID 3 -> AM 4 -> FWD 5)
    val outfieldByDepth = if (hasPositionHints) {
        outfieldRaw.withIndex()
            .sortedWith(
                compareBy<IndexedValue<LineupPlayer>> { tacticalDepth(it.value.position) }
                    .thenBy { it.value.formationPlace ?: Int.MAX_VALUE }
                    .thenBy { it.index }
            )
            .map { it.value }
    } else {
        outfieldRaw.sortedBy { it.formationPlace ?: Int.MAX_VALUE }
    }

    val parsedLines = parseFormationCounts(formation)
    val defenseToAttackRows: List<List<LineupPlayer>> =
        if (parsedLines.isNotEmpty() && parsedLines.sum() == outfieldByDepth.size) {
            val lines = ArrayList<List<LineupPlayer>>(parsedLines.size)
            var cursor = 0
            for (count in parsedLines) {
                val slice = outfieldByDepth.subList(cursor, cursor + count)
                lines.add(sortRowLeftToRight(slice))
                cursor += count
            }
            lines
        } else {
            inferRowsByPosition(outfieldByDepth, hasPositionHints)
        }

    // Reverse outfield rows so Attack sits at Top and Goalkeeper sits at Bottom
    return defenseToAttackRows.reversed() + listOf(listOf(gk))
}

private fun parseFormationCounts(formation: String?): List<Int> {
    if (formation.isNullOrBlank()) return emptyList()
    return formation.split('-', '.', ' ')
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it > 0 }
}

private fun inferRowsByPosition(
    outfield: List<LineupPlayer>,
    hasPositionHints: Boolean
): List<List<LineupPlayer>> {
    if (hasPositionHints) {
        val defenders = ArrayList<LineupPlayer>()
        val defMids = ArrayList<LineupPlayer>()
        val mids = ArrayList<LineupPlayer>()
        val attMids = ArrayList<LineupPlayer>()
        val forwards = ArrayList<LineupPlayer>()

        for (p in outfield) {
            when (tacticalDepth(p.position)) {
                0, 1 -> defenders.add(p)
                2 -> defMids.add(p)
                3 -> mids.add(p)
                4 -> attMids.add(p)
                else -> forwards.add(p)
            }
        }

        val grouped = listOf(defenders, defMids, mids, attMids, forwards)
            .filter { it.isNotEmpty() }
            .map { sortRowLeftToRight(it) }

        if (grouped.isNotEmpty()) {
            return grouped
        }
    }

    // Fallback balanced split (4-3-3 style) when positions are omitted
    val n = outfield.size
    if (n == 10) {
        return listOf(
            outfield.subList(0, 4),
            outfield.subList(4, 7),
            outfield.subList(7, 10)
        )
    }
    return outfield.chunked(4.coerceAtLeast((n + 2) / 3))
}

/**
 * Classifies an outfield football position into tactical vertical depth:
 * 0 = Defenders (CB/CD/LB/RB), 1 = Wing-backs (LWB/RWB), 2 = Defensive Midfielders (DM/CDM),
 * 3 = Central & Wide Midfielders (CM/LM/RM), 4 = Attacking Midfielders (AM/CAM),
 * 5 = Wingers / Wide Forwards / Second Strikers (LF/RF/LW/RW/SS),
 * 6 = Central Forwards / Strikers (F/FW/CF/ST).
 */
internal fun tacticalDepth(pos: String?): Int {
    val p = pos.orEmpty().trim().uppercase(Locale.US)
    if (p.isEmpty()) return 3
    return when {
        // Defensive Midfielders (check BEFORE generic D / M)
        p == "DM" || p == "CDM" || p.startsWith("DM-") || p.startsWith("CDM-") ||
            p == "LDM" || p == "RDM" -> 2
        // Attacking Midfielders (check BEFORE generic M)
        p == "AM" || p == "CAM" || p.startsWith("AM-") || p.startsWith("CAM-") ||
            p == "LAM" || p == "RAM" -> 4
        // Wing-backs (sit between back-3 CBs and midfield so 3-4-3 puts them in mid & 5-3-2 in def)
        p == "LWB" || p == "RWB" || p.startsWith("WB-") -> 1
        // Full-backs & Center-backs
        p == "D" || p == "CB" || p == "CD" || p == "LB" || p == "RB" ||
            p == "LCB" || p == "RCB" || p == "SW" ||
            p.startsWith("CD-") || p.startsWith("CB-") || p.startsWith("D-") ||
            p.endsWith("B") -> 0
        // Wingers / Wide Forwards / Second Strikers (below lone CF in 4-2-3-1, grouped with CF in 4-3-3)
        p == "LF" || p == "RF" || p == "LW" || p == "RW" || p == "SS" ||
            p.startsWith("W-") -> 5
        // Central Forwards & Strikers
        p == "F" || p == "FW" || p == "CF" || p == "ST" ||
            p.startsWith("F-") || p.startsWith("CF-") || p.startsWith("ST-") -> 6
        // Midfielders
        p == "M" || p == "CM" || p == "LM" || p == "RM" ||
            p == "LCM" || p == "RCM" || p.startsWith("CM-") || p.startsWith("M-") ||
            p.contains("M") -> 3
        p.contains("D") -> 0
        p.contains("W") -> 5
        p.contains("F") || p.contains("S") -> 6
        else -> 3
    }
}

/**
 * Classifies a football position into a 5-lane horizontal coordinate (Left -> Right):
 * -2 = Far Left (LB, LWB, LM, LF, LW)
 * -1 = Center-Left (CD-L, LCB, DM-L, CM-L, AM-L, F-L)
 *  0 = Center (CD, CB, DM, CM, AM, F, CF, ST)
 * +1 = Center-Right (CD-R, RCB, DM-R, CM-R, AM-R, F-R)
 * +2 = Far Right (RB, RWB, RM, RF, RW)
 */
internal fun tacticalLateral(pos: String?): Int {
    val p = pos.orEmpty().trim().uppercase(Locale.US)
    if (p.isEmpty()) return 0
    return when {
        p == "LB" || p == "LWB" || p == "LM" || p == "LF" || p == "LW" ||
            p == "WB-L" || p == "D-L" || p == "M-L" || p == "W-L" -> -2
        p == "CD-L" || p == "CB-L" || p == "LCB" ||
            p == "DM-L" || p == "CDM-L" || p == "LDM" ||
            p == "CM-L" || p == "LCM" ||
            p == "AM-L" || p == "CAM-L" || p == "LAM" ||
            p == "CF-L" || p == "ST-L" || p == "F-L" -> -1
        p == "CD-R" || p == "CB-R" || p == "RCB" ||
            p == "DM-R" || p == "CDM-R" || p == "RDM" ||
            p == "CM-R" || p == "RCM" ||
            p == "AM-R" || p == "CAM-R" || p == "RAM" ||
            p == "CF-R" || p == "ST-R" || p == "F-R" -> 1
        p == "RB" || p == "RWB" || p == "RM" || p == "RF" || p == "RW" ||
            p == "WB-R" || p == "D-R" || p == "M-R" || p == "W-R" -> 2
        p.endsWith("-L") -> -1
        p.endsWith("-R") -> 1
        p.startsWith("L") -> -2
        p.startsWith("R") -> 2
        else -> 0
    }
}

private fun sortRowLeftToRight(players: List<LineupPlayer>): List<LineupPlayer> {
    if (players.size <= 1) return players
    val hasLateralHints = players.any { tacticalLateral(it.position) != 0 }
    if (!hasLateralHints) return players
    return players.withIndex()
        .sortedWith(
            compareBy<IndexedValue<LineupPlayer>> { tacticalLateral(it.value.position) }
                .thenBy { it.index }
        )
        .map { it.value }
}

private fun isGoalkeeper(player: LineupPlayer): Boolean {
    val pos = player.position.orEmpty().trim().uppercase(Locale.US)
    return pos == "G" || pos == "GK"
}

private fun compactPlayerLabel(fullName: String): String {
    val trimmed = fullName.trim()
    if (trimmed.length <= 11) return trimmed
    val parts = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
    if (parts.size <= 1) return trimmed
    val last = parts.last()
    val secondLast = parts[parts.lastIndex - 1]
    val surname = if (secondLast.lowercase() in setOf("de", "da", "do", "van", "von", "di", "el", "al")) {
        "$secondLast $last"
    } else {
        last
    }
    return if (surname.length <= 13) surname else last
}

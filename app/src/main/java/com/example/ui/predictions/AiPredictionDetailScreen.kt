package com.example.ui.predictions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.predictions.AiPredictionEvaluator
import com.example.data.predictions.AiPredictionRepository
import com.example.data.predictions.MatchPrediction
import com.example.data.predictions.PredictionCategoryOutcome
import com.example.data.predictions.PredictionMarketEvaluation
import com.example.data.predictions.StoredFormEntry
import com.example.data.predictions.StoredH2HMatch
import com.example.data.sports.EventStatus
import com.example.ui.components.TeamCrestImage
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastAwayAccent
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.BroadcastCyanText
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.HeroPlumEnd
import com.example.ui.theme.HeroPlumStart
import com.example.ui.theme.UpdateSuccessGreen
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DETAIL_DATETIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)

@Composable
fun AiPredictionDetailScreen(
    prediction: MatchPrediction?,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ai_prediction_detail_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("ai_pred_detail_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = BroadcastTextPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = prediction?.competitionName ?: stringResource(R.string.ai_pred_detail_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = BroadcastTextPrimary,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (prediction != null) {
                    Text(
                        text = stringResource(R.string.ai_pred_detail_subtitle),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = BroadcastTextSecondary
                        ),
                        maxLines = 1
                    )
                }
            }
        }

        if (prediction == null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.ai_pred_detail_not_found),
                    style = MaterialTheme.typography.bodyMedium.copy(color = BroadcastTextSecondary),
                    textAlign = TextAlign.Center
                )
            }
            return
        }

        val evaluation = remember(prediction) { AiPredictionEvaluator.evaluate(prediction) }
        val kickoffText = remember(prediction.kickoffUtc) {
            prediction.kickoffUtc.atZone(AiPredictionRepository.EAT_ZONE).format(DETAIL_DATETIME_FORMATTER) + " EAT"
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("ai_pred_detail_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Broadcast Hero Card: Predicted Score vs Actual Result + AI Confidence
            item(key = "hero_scoreboard") {
                PredictionHeroCard(
                    prediction = prediction,
                    kickoffText = kickoffText,
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                )
            }

            // 2. Match Winner (1X2) + Win/Draw/Away Probabilities
            item(key = "match_winner_section") {
                MatchWinnerProbabilityCard(
                    prediction = prediction,
                    evaluation = evaluation.matchWinner,
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                )
            }

            // 3. Predicted Exact Score Comparison Card
            item(key = "exact_score_section") {
                ExactScoreCard(
                    prediction = prediction,
                    evaluation = evaluation.exactScore,
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                )
            }

            // 4. Goals & BTTS Markets (all 6 required markets with BOTH outcomes & exact percentages)
            item(key = "markets_section") {
                PredictionMarketsCard(
                    markets = evaluation.goalAndBttsCategories,
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                )
            }

            // 5. Recent Team Form (real ESPN data or unavailable)
            item(key = "recent_form_section") {
                RecentFormCard(
                    homeTeamName = prediction.homeTeamName,
                    homeTeamLogoUrl = prediction.homeTeamLogoUrl,
                    homeForm = prediction.homeForm,
                    awayTeamName = prediction.awayTeamName,
                    awayTeamLogoUrl = prediction.awayTeamLogoUrl,
                    awayForm = prediction.awayForm,
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                )
            }

            // 6. Head-to-Head Statistics (real ESPN H2H or unavailable)
            item(key = "h2h_section") {
                HeadToHeadCard(
                    homeTeamName = prediction.homeTeamName,
                    awayTeamName = prediction.awayTeamName,
                    matches = prediction.headToHead,
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun PredictionHeroCard(
    prediction: MatchPrediction,
    kickoffText: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = BorderStroke(0.75.dp, BroadcastEmerald.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(HeroPlumStart, HeroPlumEnd)
                    )
                )
                .padding(18.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = BroadcastAmber,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = kickoffText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White.copy(alpha = 0.85f),
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }

                    Surface(
                        color = BroadcastCyan.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(0.75.dp, BroadcastCyan.copy(alpha = 0.72f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = com.example.ui.theme.DarkBroadcastEmerald,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.ai_pred_confidence_badge,
                                    prediction.confidencePercent
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }

                // Matchup crests + AI Predicted Score
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TeamCrestImage(
                            logoUrl = prediction.homeTeamLogoUrl,
                            fallbackName = prediction.homeTeamName,
                            size = 46.dp
                        )
                        Text(
                            text = prediction.homeTeamName,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ai_pred_predicted_label),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = com.example.ui.theme.DarkBroadcastEmerald,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                fontSize = 10.sp
                            )
                        )
                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = prediction.predictedScoreDisplay,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TeamCrestImage(
                            logoUrl = prediction.awayTeamLogoUrl,
                            fallbackName = prediction.awayTeamName,
                            size = 46.dp
                        )
                        Text(
                            text = prediction.awayTeamName,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Clearly separated Actual Result bar when match is live or finished
                if (prediction.actualScoreDisplay != null &&
                    (prediction.actualStatus == EventStatus.FINISHED || prediction.actualStatus == EventStatus.LIVE)
                ) {
                    val statusTag = if (prediction.actualStatus == EventStatus.FINISHED) {
                        stringResource(R.string.ai_pred_actual_ft)
                    } else {
                        prediction.actualStatusDetail.ifBlank { "LIVE" }
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            0.75.dp,
                            if (prediction.actualStatus == EventStatus.LIVE) BroadcastCoral else Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.ai_pred_actual_result_label, statusTag),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = Color.White.copy(alpha = 0.82f),
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = prediction.actualScoreDisplay!!,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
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
private fun MatchWinnerProbabilityCard(
    prediction: MatchPrediction,
    evaluation: PredictionMarketEvaluation,
    modifier: Modifier = Modifier
) {
    Surface(
        color = BroadcastSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.75.dp, BroadcastHairline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.ai_pred_winner_title),
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = BroadcastTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = stringResource(R.string.ai_pred_ai_pick_format, evaluation.pickedLabel),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = BroadcastEmerald,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
                OutcomeStatusBadge(outcome = evaluation.outcome)
            }

            // Proportional 3-way probability bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(BroadcastElevated),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(prediction.homeWinProb.coerceAtLeast(1).toFloat())
                        .fillMaxHeight()
                        .background(BroadcastEmerald)
                )
                Box(
                    modifier = Modifier
                        .weight(prediction.drawProb.coerceAtLeast(1).toFloat())
                        .fillMaxHeight()
                        .background(BroadcastAmber)
                )
                Box(
                    modifier = Modifier
                        .weight(prediction.awayWinProb.coerceAtLeast(1).toFloat())
                        .fillMaxHeight()
                        .background(BroadcastAwayAccent)
                )
            }

            // 3 probability tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                evaluation.options.forEachIndexed { idx, opt ->
                    val accentColor = when (idx) {
                        0 -> BroadcastEmerald
                        1 -> BroadcastAmber
                        else -> BroadcastAwayAccent
                    }
                    Surface(
                        color = if (opt.isPicked) accentColor.copy(alpha = 0.14f) else BroadcastElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            width = if (opt.isPicked) 1.25.dp else 0.75.dp,
                            color = if (opt.isPicked) accentColor else BroadcastHairline
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = BroadcastTextSecondary,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${opt.percent}%",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = if (opt.isPicked) accentColor else BroadcastTextPrimary,
                                    fontWeight = FontWeight.ExtraBold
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
private fun ExactScoreCard(
    prediction: MatchPrediction,
    evaluation: PredictionMarketEvaluation,
    modifier: Modifier = Modifier
) {
    Surface(
        color = BroadcastSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.75.dp, BroadcastHairline),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.ai_pred_exact_score_title),
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = BroadcastTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = if (prediction.isFinishedWithScore) {
                        "Predicted ${prediction.predictedScoreDisplay} · Actual ${prediction.actualScoreDisplay}"
                    } else {
                        "Predicted ${prediction.predictedScoreDisplay} · ${prediction.confidencePercent}% AI confidence"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = BroadcastTextSecondary
                    )
                )
            }
            OutcomeStatusBadge(outcome = evaluation.outcome)
        }
    }
}

@Composable
private fun PredictionMarketsCard(
    markets: List<PredictionMarketEvaluation>,
    modifier: Modifier = Modifier
) {
    Surface(
        color = BroadcastSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.75.dp, BroadcastHairline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.ai_pred_markets_title),
                style = MaterialTheme.typography.titleSmall.copy(
                    color = BroadcastTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            )

            markets.forEachIndexed { index, market ->
                if (index > 0) {
                    HorizontalDivider(color = BroadcastHairline, thickness = 0.75.dp)
                }
                MarketCategoryRow(market = market)
            }
        }
    }
}

@Composable
private fun MarketCategoryRow(market: PredictionMarketEvaluation) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = market.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = BroadcastTextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            )
            OutcomeStatusBadge(outcome = market.outcome)
        }

        // Display EVERY possible outcome and its exact percentage
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            market.options.forEach { option ->
                val activeBg = if (option.isPicked) BroadcastDeepEmerald else BroadcastElevated
                val activeBorder = if (option.isPicked) BroadcastEmerald else BroadcastHairline
                val pctColor = if (option.isPicked) BroadcastEmerald else BroadcastTextPrimary

                Surface(
                    color = activeBg,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(if (option.isPicked) 1.dp else 0.75.dp, activeBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (option.isPicked) BroadcastEmerald else BroadcastTextSecondary,
                                fontWeight = if (option.isPicked) FontWeight.Bold else FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${option.percent}%",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = pctColor,
                                fontWeight = FontWeight.ExtraBold
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentFormCard(
    homeTeamName: String,
    homeTeamLogoUrl: String?,
    homeForm: List<StoredFormEntry>,
    awayTeamName: String,
    awayTeamLogoUrl: String?,
    awayForm: List<StoredFormEntry>,
    modifier: Modifier = Modifier
) {
    Surface(
        color = BroadcastSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.75.dp, BroadcastHairline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.ai_pred_recent_form_title),
                style = MaterialTheme.typography.titleSmall.copy(
                    color = BroadcastTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            )

            TeamFormRow(
                teamName = homeTeamName,
                logoUrl = homeTeamLogoUrl,
                entries = homeForm
            )
            HorizontalDivider(color = BroadcastHairline, thickness = 0.75.dp)
            TeamFormRow(
                teamName = awayTeamName,
                logoUrl = awayTeamLogoUrl,
                entries = awayForm
            )
        }
    }
}

@Composable
private fun TeamFormRow(
    teamName: String,
    logoUrl: String?,
    entries: List<StoredFormEntry>
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                TeamCrestImage(logoUrl = logoUrl, fallbackName = teamName, size = 22.dp)
                Text(
                    text = teamName,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = BroadcastTextPrimary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.ai_pred_data_unavailable),
                    style = MaterialTheme.typography.labelSmall.copy(color = BroadcastTextTertiary)
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    entries.take(5).forEach { entry ->
                        val letter = entry.result.uppercase(Locale.US).take(1)
                        val pillColor = when (letter) {
                            "W" -> UpdateSuccessGreen
                            "D" -> BroadcastAmber
                            else -> BroadcastCoral
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(pillColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = pillColor,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            )
                        }
                    }
                }
            }
        }

        val detailed = entries.filter { it.opponent.isNotBlank() && it.score.isNotBlank() }.take(3)
        if (detailed.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                detailed.forEach { m ->
                    Surface(
                        color = BroadcastElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "${m.score} vs ${m.opponent}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = BroadcastTextSecondary,
                                fontSize = 10.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeadToHeadCard(
    homeTeamName: String,
    awayTeamName: String,
    matches: List<StoredH2HMatch>,
    modifier: Modifier = Modifier
) {
    Surface(
        color = BroadcastSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.75.dp, BroadcastHairline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.ai_pred_h2h_title),
                style = MaterialTheme.typography.titleSmall.copy(
                    color = BroadcastTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            )

            if (matches.isEmpty()) {
                Text(
                    text = stringResource(R.string.ai_pred_h2h_empty),
                    style = MaterialTheme.typography.bodySmall.copy(color = BroadcastTextSecondary)
                )
            } else {
                // Compute real W/D/L tally from real H2H meetings
                val tally = remember(matches, homeTeamName, awayTeamName) {
                    var homeWins = 0
                    var draws = 0
                    var awayWins = 0
                    matches.forEach { m ->
                        val hs = m.homeScore.toIntOrNull()
                        val asScore = m.awayScore.toIntOrNull()
                        if (hs != null && asScore != null) {
                            when {
                                hs == asScore -> draws++
                                (hs > asScore && m.homeTeam.equals(homeTeamName, ignoreCase = true)) ||
                                    (asScore > hs && m.awayTeam.equals(homeTeamName, ignoreCase = true)) -> homeWins++
                                else -> awayWins++
                            }
                        }
                    }
                    Triple(homeWins, draws, awayWins)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    H2HStatTile(label = homeTeamName, value = tally.first.toString(), accent = BroadcastEmerald, modifier = Modifier.weight(1f))
                    H2HStatTile(label = "Draws", value = tally.second.toString(), accent = BroadcastAmber, modifier = Modifier.weight(1f))
                    H2HStatTile(label = awayTeamName, value = tally.third.toString(), accent = BroadcastAwayAccent, modifier = Modifier.weight(1f))
                }

                matches.take(5).forEach { m ->
                    Surface(
                        color = BroadcastElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = m.homeTeam,
                                style = MaterialTheme.typography.labelMedium.copy(color = BroadcastTextPrimary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${m.homeScore} – ${m.awayScore}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = BroadcastEmerald,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                            Text(
                                text = m.awayTeam,
                                style = MaterialTheme.typography.labelMedium.copy(color = BroadcastTextPrimary),
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun H2HStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = BroadcastElevated,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = accent,
                    fontWeight = FontWeight.ExtraBold
                )
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(color = BroadcastTextSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OutcomeStatusBadge(outcome: PredictionCategoryOutcome) {
    val (bg, fg, label) = when (outcome) {
        PredictionCategoryOutcome.CORRECT -> Triple(
            UpdateSuccessGreen.copy(alpha = 0.14f),
            UpdateSuccessGreen,
            stringResource(R.string.ai_pred_outcome_correct)
        )
        PredictionCategoryOutcome.INCORRECT -> Triple(
            BroadcastCoral.copy(alpha = 0.14f),
            BroadcastCoral,
            stringResource(R.string.ai_pred_outcome_incorrect)
        )
        PredictionCategoryOutcome.PENDING -> Triple(
            BroadcastElevated,
            BroadcastTextSecondary,
            stringResource(R.string.ai_pred_outcome_pending)
        )
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            when (outcome) {
                PredictionCategoryOutcome.CORRECT -> Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = label,
                    tint = fg,
                    modifier = Modifier.size(13.dp)
                )
                PredictionCategoryOutcome.INCORRECT -> Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = label,
                    tint = fg,
                    modifier = Modifier.size(13.dp)
                )
                PredictionCategoryOutcome.PENDING -> Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(BroadcastAmber)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = fg,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

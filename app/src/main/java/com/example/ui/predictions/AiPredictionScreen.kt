package com.example.ui.predictions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.data.predictions.AiPredictionsTab
import com.example.data.predictions.AiPredictionsUiState
import com.example.data.predictions.MatchPrediction
import com.example.data.predictions.PredictionCategoryOutcome
import com.example.data.sports.EventStatus
import com.example.ui.components.PulsingLiveDot
import com.example.ui.components.TeamCrestImage
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.BroadcastCyanContainer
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
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

private val EAT_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", Locale.US)

@Composable
fun AiPredictionScreen(
    todayPredictions: List<MatchPrediction>,
    yesterdayPredictions: List<MatchPrediction>,
    uiState: AiPredictionsUiState,
    onRetryError: () -> Unit,
    onViewDetails: (MatchPrediction) -> Unit
) {
    val scope = rememberCoroutineScope()
    val tabs = remember { listOf(AiPredictionsTab.YESTERDAY, AiPredictionsTab.TODAY) }
    // Default selected tab is Today (index 1)
    val pagerState = rememberPagerState(
        initialPage = 1,
        pageCount = { tabs.size }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ai_prediction_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Fixed top header & 2-tab switcher (never shakes or shifts height)
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AiPredictionSubHeader(
                matchCount = if (pagerState.currentPage == 1) todayPredictions.size else yesterdayPredictions.size
            )

            AiPredictionTabBar(
                selectedIndex = pagerState.currentPage,
                yesterdayCount = yesterdayPredictions.size,
                todayCount = todayPredictions.size,
                onSelectIndex = { targetIdx ->
                    if (targetIdx != pagerState.currentPage) {
                        scope.launch {
                            pagerState.animateScrollToPage(
                                page = targetIdx,
                                animationSpec = tween(durationMillis = 240)
                            )
                        }
                    }
                }
            )
        }

        // Smooth HorizontalPager between Yesterday (0) and Today (1)
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { page ->
            when (tabs[page]) {
                AiPredictionsTab.YESTERDAY -> {
                    YesterdayPredictionsPane(
                        predictions = yesterdayPredictions,
                        errorMessage = uiState.yesterdayErrorMessage,
                        onRetryError = onRetryError,
                        onViewDetails = onViewDetails
                    )
                }
                AiPredictionsTab.TODAY -> {
                    TodayPredictionsPane(
                        predictions = todayPredictions,
                        isLoading = uiState.isGeneratingToday,
                        errorMessage = uiState.todayErrorMessage,
                        onRetryError = onRetryError,
                        onViewDetails = onViewDetails
                    )
                }
            }
        }
    }
}

@Composable
private fun AiPredictionSubHeader(
    matchCount: Int
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = BroadcastCyanContainer,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(0.75.dp, BroadcastCyan.copy(alpha = 0.35f))
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = BroadcastCyanText,
                    modifier = Modifier
                        .padding(7.dp)
                        .size(18.dp)
                )
            }
            Text(
                text = stringResource(R.string.ai_pred_title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = BroadcastTextPrimary
                ),
                maxLines = 1
            )
        }

        if (matchCount > 0) {
            Surface(
                color = BroadcastElevated,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(0.75.dp, BroadcastHairline)
            ) {
                Text(
                    text = stringResource(R.string.ai_pred_matches_count, matchCount),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BroadcastTextPrimary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun AiPredictionTabBar(
    selectedIndex: Int,
    yesterdayCount: Int,
    todayCount: Int,
    onSelectIndex: (Int) -> Unit
) {
    val labels = listOf(
        stringResource(R.string.ai_pred_tab_yesterday),
        stringResource(R.string.ai_pred_tab_today)
    )
    val counts = listOf(yesterdayCount, todayCount)
    val tags = listOf("ai_pred_tab_yesterday", "ai_pred_tab_today")

    Surface(
        color = BroadcastElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(0.75.dp, BroadcastHairline),
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            val segmentWidth = maxWidth / 2
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * selectedIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "ai_pred_tab_indicator"
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(BroadcastSurface)
            )

            Row(modifier = Modifier.fillMaxSize()) {
                labels.forEachIndexed { idx, label ->
                    val selected = idx == selectedIndex
                    val textColor by animateColorAsState(
                        targetValue = if (selected) BroadcastEmerald else BroadcastTextSecondary,
                        animationSpec = tween(160),
                        label = "ai_pred_tab_text_$idx"
                    )
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onSelectIndex(idx) }
                            )
                            .testTag(tags[idx]),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = textColor,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                            if (counts[idx] > 0) {
                                Surface(
                                    color = if (selected) BroadcastDeepEmerald else BroadcastHairline.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = counts[idx].toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (selected) BroadcastEmerald else BroadcastTextSecondary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.5.sp
                                        ),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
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
private fun TodayPredictionsPane(
    predictions: List<MatchPrediction>,
    isLoading: Boolean,
    errorMessage: String?,
    onRetryError: () -> Unit,
    onViewDetails: (MatchPrediction) -> Unit
) {
    when {
        predictions.isEmpty() && isLoading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ai_pred_loading"),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = BroadcastEmerald,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        predictions.isEmpty() && !errorMessage.isNullOrBlank() -> {
            PredictionErrorState(
                message = errorMessage,
                onRetry = onRetryError
            )
        }
        predictions.isEmpty() -> {
            PredictionEmptyState(
                icon = Icons.Outlined.Schedule,
                title = stringResource(R.string.ai_pred_today_empty_title),
                subtitle = stringResource(R.string.ai_pred_today_empty_desc)
            )
        }
        else -> {
            val grouped = remember(predictions) {
                predictions.groupBy { it.competitionName }.entries.toList()
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ai_pred_today_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                grouped.forEach { (competitionName, matches) ->
                    item(key = "today_header_$competitionName") {
                        CompetitionSectionHeader(
                            competitionName = competitionName,
                            count = matches.size,
                            modifier = Modifier
                                .widthIn(max = 680.dp)
                                .fillMaxWidth()
                        )
                    }
                    items(
                        items = matches,
                        key = { it.id }
                    ) { prediction ->
                        PredictionMatchCard(
                            prediction = prediction,
                            showResultIndicators = false,
                            onViewDetails = { onViewDetails(prediction) },
                            modifier = Modifier
                                .widthIn(max = 680.dp)
                                .fillMaxWidth()
                                .animateItem()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YesterdayPredictionsPane(
    predictions: List<MatchPrediction>,
    errorMessage: String?,
    onRetryError: () -> Unit,
    onViewDetails: (MatchPrediction) -> Unit
) {
    if (predictions.isEmpty()) {
        PredictionEmptyState(
            icon = Icons.Outlined.History,
            title = stringResource(R.string.ai_pred_yesterday_empty_title),
            subtitle = stringResource(R.string.ai_pred_yesterday_empty_desc)
        )
        return
    }

    val grouped = remember(predictions) {
        predictions.groupBy { it.competitionName }.entries.toList()
    }
    val summaryStats = remember(predictions) {
        var finishedMatches = 0
        var winnerCorrect = 0
        var totalCategoryCorrect = 0
        var totalCategoryGraded = 0
        predictions.forEach { p ->
            if (p.isFinishedWithScore) {
                finishedMatches++
                val eval = AiPredictionEvaluator.evaluate(p)
                if (eval.matchWinner.outcome == PredictionCategoryOutcome.CORRECT) winnerCorrect++
                totalCategoryCorrect += eval.correctCount
                totalCategoryGraded += eval.gradedCount
            }
        }
        YesterdayAccuracySummary(
            totalMatches = predictions.size,
            finishedMatches = finishedMatches,
            winnerCorrect = winnerCorrect,
            categoryCorrect = totalCategoryCorrect,
            categoryGraded = totalCategoryGraded
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ai_pred_yesterday_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "yesterday_accuracy_card") {
            YesterdaySummaryBanner(
                stats = summaryStats,
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
            )
        }

        if (!errorMessage.isNullOrBlank()) {
            item(key = "yesterday_sync_notice") {
                Surface(
                    color = BroadcastSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.75.dp, BroadcastCoral.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall.copy(color = BroadcastTextSecondary),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onRetryError,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 36.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.player_retry),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }

        grouped.forEach { (competitionName, matches) ->
            item(key = "yesterday_header_$competitionName") {
                CompetitionSectionHeader(
                    competitionName = competitionName,
                    count = matches.size,
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                )
            }
            items(
                items = matches,
                key = { it.id }
            ) { prediction ->
                PredictionMatchCard(
                    prediction = prediction,
                    showResultIndicators = true,
                    onViewDetails = { onViewDetails(prediction) },
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .animateItem()
                )
            }
        }
    }
}

private data class YesterdayAccuracySummary(
    val totalMatches: Int,
    val finishedMatches: Int,
    val winnerCorrect: Int,
    val categoryCorrect: Int,
    val categoryGraded: Int
)

@Composable
private fun YesterdaySummaryBanner(
    stats: YesterdayAccuracySummary,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(0.75.dp, BroadcastEmerald.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(HeroPlumStart, HeroPlumEnd)
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.ai_pred_yesterday_results_title),
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = if (stats.finishedMatches > 0) {
                            stringResource(
                                R.string.ai_pred_yesterday_graded_sub,
                                stats.finishedMatches,
                                stats.totalMatches
                            )
                        } else {
                            stringResource(R.string.ai_pred_yesterday_waiting_sub)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    )
                }

                if (stats.categoryGraded > 0) {
                    val rate = (stats.categoryCorrect * 100) / stats.categoryGraded
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "$rate%",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = UpdateSuccessGreen,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            )
                            Text(
                                text = "${stats.categoryCorrect}/${stats.categoryGraded} picks",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color.White.copy(alpha = 0.82f),
                                    fontSize = 10.sp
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
private fun CompetitionSectionHeader(
    competitionName: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.EmojiEvents,
            contentDescription = null,
            tint = BroadcastEmerald,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = competitionName,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                color = BroadcastTextPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall.copy(
                color = BroadcastTextTertiary,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

@Composable
private fun PredictionMatchCard(
    prediction: MatchPrediction,
    showResultIndicators: Boolean,
    onViewDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    val evaluation = remember(prediction) { AiPredictionEvaluator.evaluate(prediction) }
    val kickoffLabel = remember(prediction.kickoffUtc) {
        prediction.kickoffUtc.atZone(AiPredictionRepository.EAT_ZONE).format(EAT_TIME_FORMATTER) + " EAT"
    }

    Surface(
        color = BroadcastSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.75.dp, BroadcastHairline),
        shadowElevation = 1.dp,
        modifier = modifier
            .clickable(onClick = onViewDetails)
            .testTag("prediction_card_${prediction.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top metadata row: kickoff time & prediction status badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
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
                        text = kickoffLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = BroadcastTextSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }

                PredictionStatusPill(prediction = prediction)
            }

            // Center matchup row: Home Crest + Name | AI Predicted Score | Away Name + Crest
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Home team
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TeamCrestImage(
                        logoUrl = prediction.homeTeamLogoUrl,
                        fallbackName = prediction.homeTeamName,
                        size = 34.dp
                    )
                    Text(
                        text = prediction.homeTeamName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = BroadcastTextPrimary
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Predicted score center column (clearly labeled AI Prediction)
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ai_pred_predicted_label),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = BroadcastCyanText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 0.6.sp
                        )
                    )
                    Surface(
                        color = BroadcastElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.75.dp, BroadcastHairline)
                    ) {
                        Text(
                            text = prediction.predictedScoreDisplay,
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = BroadcastTextPrimary,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp
                            ),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                        )
                    }
                    // Show actual result cleanly underneath whenever live or finished
                    if (prediction.actualScoreDisplay != null &&
                        (prediction.actualStatus == EventStatus.LIVE || prediction.actualStatus == EventStatus.FINISHED)
                    ) {
                        val actualPrefix = if (prediction.actualStatus == EventStatus.FINISHED) "FT" else "LIVE"
                        Text(
                            text = "$actualPrefix ${prediction.actualScoreDisplay}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (prediction.actualStatus == EventStatus.LIVE) BroadcastCoral else BroadcastTextSecondary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    } else {
                        Text(
                            text = "${prediction.confidencePercent}% conf",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = BroadcastTextTertiary,
                                fontSize = 10.5.sp
                            )
                        )
                    }
                }

                // Away team
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TeamCrestImage(
                        logoUrl = prediction.awayTeamLogoUrl,
                        fallbackName = prediction.awayTeamName,
                        size = 34.dp
                    )
                    Text(
                        text = prediction.awayTeamName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = BroadcastTextPrimary
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Yesterday (or finished today) quick-glance independent outcome chips
            if (showResultIndicators || prediction.isFinishedWithScore) {
                HorizontalDivider(color = BroadcastHairline, thickness = 0.75.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuickOutcomeChip(
                        label = "Winner",
                        outcome = evaluation.matchWinner.outcome,
                        modifier = Modifier.weight(1f)
                    )
                    QuickOutcomeChip(
                        label = "Score",
                        outcome = evaluation.exactScore.outcome,
                        modifier = Modifier.weight(1f)
                    )
                    QuickOutcomeChip(
                        label = "BTTS",
                        outcome = evaluation.btts.outcome,
                        modifier = Modifier.weight(1f)
                    )
                    QuickOutcomeChip(
                        label = "O2.5",
                        outcome = evaluation.over25.outcome,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // View Details CTA row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${evaluation.matchWinner.pickedLabel} · ${maxOf(prediction.homeWinProb, prediction.drawProb, prediction.awayWinProb)}%",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = BroadcastTextSecondary,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = BroadcastElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.75.dp, BroadcastHairline),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onViewDetails)
                        .testTag("prediction_details_btn_${prediction.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ai_pred_view_details),
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = BroadcastEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = BroadcastEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PredictionStatusPill(prediction: MatchPrediction) {
    when (prediction.actualStatus) {
        EventStatus.LIVE -> {
            Surface(
                color = BroadcastCoral.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(0.75.dp, BroadcastCoral.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    PulsingLiveDot(size = 6.dp, color = BroadcastCoral)
                    Text(
                        text = prediction.actualStatusDetail.ifBlank { "LIVE" },
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = BroadcastCoral,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp
                        )
                    )
                }
            }
        }
        EventStatus.FINISHED -> {
            Surface(
                color = UpdateSuccessGreen.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = stringResource(R.string.ai_pred_status_graded),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = UpdateSuccessGreen,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        EventStatus.POSTPONED, EventStatus.CANCELLED -> {
            Surface(
                color = BroadcastAmber.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = prediction.actualStatus.name.lowercase(Locale.US)
                        .replaceFirstChar { it.titlecase(Locale.US) },
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BroadcastAmber,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        EventStatus.UPCOMING, EventStatus.UNKNOWN -> {
            Surface(
                color = BroadcastCyanContainer,
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = stringResource(R.string.ai_pred_status_locked),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BroadcastCyanText,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
internal fun QuickOutcomeChip(
    label: String,
    outcome: PredictionCategoryOutcome,
    modifier: Modifier = Modifier
) {
    val bgColor = when (outcome) {
        PredictionCategoryOutcome.CORRECT -> UpdateSuccessGreen.copy(alpha = 0.14f)
        PredictionCategoryOutcome.INCORRECT -> BroadcastCoral.copy(alpha = 0.14f)
        PredictionCategoryOutcome.PENDING -> BroadcastElevated
    }
    val fgColor = when (outcome) {
        PredictionCategoryOutcome.CORRECT -> UpdateSuccessGreen
        PredictionCategoryOutcome.INCORRECT -> BroadcastCoral
        PredictionCategoryOutcome.PENDING -> BroadcastTextSecondary
    }
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
        ) {
            when (outcome) {
                PredictionCategoryOutcome.CORRECT -> Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Correct",
                    tint = fgColor,
                    modifier = Modifier.size(12.dp)
                )
                PredictionCategoryOutcome.INCORRECT -> Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Incorrect",
                    tint = fgColor,
                    modifier = Modifier.size(12.dp)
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
                    color = fgColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PredictionEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = BroadcastSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(0.75.dp, BroadcastHairline),
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = BroadcastElevated,
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = BroadcastEmerald,
                        modifier = Modifier
                            .padding(14.dp)
                            .size(28.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = BroadcastTextPrimary,
                        fontWeight = FontWeight.Bold
                    ),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = BroadcastTextSecondary
                    ),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun PredictionErrorState(
    message: String,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = BroadcastSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(0.75.dp, BroadcastCoral.copy(alpha = 0.4f)),
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.ai_pred_error_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = BroadcastTextPrimary,
                        fontWeight = FontWeight.Bold
                    ),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = BroadcastTextSecondary
                    ),
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BroadcastEmerald,
                        contentColor = com.example.ui.theme.BroadcastOnAccent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ai_pred_retry_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.player_retry),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

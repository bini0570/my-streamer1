package com.example.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.sports.EventStatus
import com.example.data.sports.MatchEventType
import com.example.data.sports.MatchHighlightEvent
import com.example.data.sports.MatchStatItem
import com.example.data.sports.MatchSummaryDetails
import com.example.data.sports.SportEvent
import com.example.data.sports.SportsDateFilter
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.example.ui.components.PulsingLiveDot
import com.example.ui.components.TeamCrestImage
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastAwayAccent
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastHighlight
import com.example.ui.theme.BroadcastNavBar
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.LocalBroadcastPalette
import com.example.ui.theme.OdometerScoreText
import com.example.ui.theme.PremiumGlassCard
import com.example.ui.theme.StatBarTrack
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.glassHeaderBrush
import com.example.ui.theme.glassSpecularBorder
import com.example.ui.theme.tactilePressScale
import java.time.ZoneId

/**
 * Broadcast live scoreboard header pinned right below the video frame in MatchPlayerScreen.
 */
@Composable
fun MatchLiveScoreboardBar(
    event: SportEvent,
    zoneId: ZoneId,
    summary: MatchSummaryDetails? = null,
    modifier: Modifier = Modifier
) {
    val home = event.homeTeam
    val away = event.awayTeam
    val effectiveStatus = summary?.liveStatus ?: event.status
    val isLive = effectiveStatus == EventStatus.LIVE ||
        (summary?.liveStatus == null && event.isConfirmedLive)
    val isFinished = effectiveStatus == EventStatus.FINISHED
    val homeScore = summary?.liveHomeScore ?: home?.score
    val awayScore = summary?.liveAwayScore ?: away?.score
    val effectiveDetail = summary?.liveStatusDetail?.takeIf { it.isNotBlank() } ?: event.statusDetail
    val effectiveClock = summary?.liveClockDisplay?.takeIf { it.isNotBlank() } ?: event.clockDisplay

    val isDark = LocalBroadcastPalette.current.isDark
    val topGradientColor = if (isLive) {
        BroadcastCoral.copy(alpha = if (isDark) 0.16f else 0.10f)
    } else {
        BroadcastEmerald.copy(alpha = if (isDark) 0.14f else 0.08f)
    }

    Surface(
        color = BroadcastSurface,
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(topGradientColor, BroadcastSurface)
                    )
                )
        ) {
            if (home != null && away != null) {
                val statusLabel = when {
                    isLive -> effectiveDetail.ifBlank { effectiveClock ?: "LIVE" }
                    isFinished -> effectiveDetail.ifBlank { "FT" }
                    else -> SportsDateFilter.zoneShortLabel(zoneId)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Top meta row: competition label + live clock pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = event.competitionName,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BroadcastTextSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (isLive) BroadcastCoral.copy(alpha = if (isDark) 0.20f else 0.12f)
                                    else BroadcastElevated
                                )
                                .border(
                                    width = 0.75.dp,
                                    color = if (isLive) {
                                        BroadcastCoral.copy(alpha = 0.55f)
                                    } else {
                                        BroadcastHairline
                                    },
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            if (isLive) {
                                PulsingLiveDot(size = 5.dp, color = BroadcastCoral)
                            }
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                    color = if (isLive) BroadcastCoral else BroadcastTextSecondary
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    // Main scoreboard matchup row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Home side
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End
                        ) {
                            if (home.redCardCount > 0) {
                                RedCardMiniBadge(count = home.redCardCount)
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Text(
                                text = home.shortName.ifBlank { home.name },
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BroadcastTextPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TeamCrestImage(
                                logoUrl = home.logoUrl,
                                fallbackName = home.shortName,
                                size = 30.dp
                            )
                        }

                        // Center telemetry scoreboard box with neon specular rim & odometer flip
                        Surface(
                            color = BroadcastNavBar,
                            shape = RoundedCornerShape(16.dp),
                            border = glassSpecularBorder(
                                accentColor = if (isLive) BroadcastCoral else BroadcastCyan,
                                width = 1.1.dp
                            ),
                            modifier = Modifier
                                .padding(horizontal = 10.dp)
                                .widthIn(min = 88.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if ((isLive || isFinished) && homeScore != null && awayScore != null) {
                                    OdometerScoreText(
                                        score = "$homeScore : $awayScore",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontSize = 21.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.6.sp,
                                            fontFeatureSettings = "tnum",
                                            color = if (isLive) BroadcastCyan else BroadcastTextPrimary
                                        )
                                    )
                                } else {
                                    Text(
                                        text = SportsDateFilter.formatTime(event.startTimeUtc, zoneId, false),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                            color = BroadcastTextPrimary
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Away side
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Start
                        ) {
                            TeamCrestImage(
                                logoUrl = away.logoUrl,
                                fallbackName = away.shortName,
                                size = 30.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = away.shortName.ifBlank { away.name },
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BroadcastTextPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (away.redCardCount > 0) {
                                Spacer(modifier = Modifier.width(5.dp))
                                RedCardMiniBadge(count = away.redCardCount)
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = BroadcastTextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isLive) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(BroadcastDeepEmerald)
                                .border(
                                    width = 0.75.dp,
                                    color = BroadcastEmerald.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            PulsingLiveDot(size = 5.dp)
                            Text(
                                text = "LIVE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                    color = BroadcastBrightEmerald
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
private fun RedCardMiniBadge(count: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count.coerceAtMost(3)) {
            Box(
                modifier = Modifier
                    .size(width = 7.dp, height = 10.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(BroadcastCoral)
                    .border(0.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(1.5.dp))
            )
        }
    }
}

/**
 * Unified scrollable Match Center Stats section: shows Match Timeline first,
 * followed directly below by Match Stats in a single continuous scroll view.
 */
@Composable
fun MatchStatsAndTimelineContent(
    event: SportEvent,
    summary: MatchSummaryDetails?,
    isLoading: Boolean,
    onRefreshSummary: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier
) {
    val effectiveStatus = summary?.liveStatus ?: event.status
    val hasMatchStarted = effectiveStatus == EventStatus.LIVE || effectiveStatus == EventStatus.FINISHED
    val timeline = remember(hasMatchStarted, summary?.timeline, event.highlights) {
        if (hasMatchStarted) {
            summary?.timeline?.takeIf { it.isNotEmpty() } ?: event.highlights
        } else {
            emptyList()
        }
    }
    val stats = if (hasMatchStarted) summary?.stats.orEmpty() else emptyList()
    val venue = summary?.venue ?: event.venue
    val errorMsg = summary?.errorMessage
    val isLive = effectiveStatus == EventStatus.LIVE

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("match_stats_and_timeline_list"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasMatchStarted) {
            item(key = "pre_match_empty") {
                StatsEmptyNoticeCard(
                    title = "Timeline & Match Stats appear once kickoff begins"
                )
            }
        } else if (!isLoading && timeline.isEmpty() && stats.isEmpty() && !errorMsg.isNullOrBlank()) {
            item(key = "stats_timeline_error") {
                StatsEmptyOrErrorCard(
                    emptyTitle = "No timeline or stats yet",
                    errorMsg = errorMsg,
                    onRetry = onRefreshSummary
                )
            }
        } else {
            // 1. MATCH TIMELINE FIRST
            if (isLoading && timeline.isEmpty()) {
                item(key = "timeline_loading_shimmer") {
                    MatchStatsShimmerCard(title = "Match Timeline")
                }
            } else if (timeline.isNotEmpty()) {
                item(key = "key_events_timeline") {
                    PremiumGlassCard(
                        accentColor = if (isLive) BroadcastCoral else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("match_timeline_section")
                            .animateContentSize(
                                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp)
                        ) {
                            PanelHeaderRow(
                                title = "Match Timeline",
                                isLive = isLive
                            )
                            timeline.forEachIndexed { idx, ev ->
                                TimelineEventRow(
                                    event = ev,
                                    isFirst = idx == 0,
                                    isLast = idx == timeline.lastIndex
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "timeline_empty") {
                    StatsEmptyNoticeCard(
                        title = "No timeline events yet"
                    )
                }
            }

            // 2. MATCH STATS DIRECTLY BELOW TIMELINE
            if (isLoading && stats.isEmpty()) {
                item(key = "stats_loading_shimmer") {
                    MatchStatsShimmerCard(title = "Match Stats")
                }
            } else if (stats.isNotEmpty()) {
                item(key = "team_stats_card") {
                    PremiumGlassCard(
                        accentColor = if (isLive) BroadcastCoral else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("match_stats_section")
                            .animateContentSize(
                                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp)
                        ) {
                            PanelHeaderRow(
                                title = "Match Stats",
                                isLive = isLive
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                stats.forEach { stat ->
                                    StatComparisonBar(item = stat)
                                }
                            }
                        }
                    }
                }
            } else {
                item(key = "stats_empty") {
                    StatsEmptyOrErrorCard(
                        emptyTitle = "No match stats yet",
                        errorMsg = errorMsg,
                        onRetry = onRefreshSummary
                    )
                }
            }
        }

        if (!venue.isNullOrBlank()) {
            item(key = "stats_venue_footer") {
                VenueFooterCard(venue = venue, attendance = summary?.attendance)
            }
        }
    }
}

@Composable
private fun StatsEmptyNoticeCard(
    title: String
) {
    PremiumGlassCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 26.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = BroadcastTextPrimary
                ),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun StatsEmptyOrErrorCard(
    emptyTitle: String,
    errorMsg: String?,
    onRetry: () -> Unit
) {
    PremiumGlassCard(
        accentColor = if (!errorMsg.isNullOrBlank()) BroadcastCoral else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (!errorMsg.isNullOrBlank()) "Unable to load stats" else emptyTitle,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = if (!errorMsg.isNullOrBlank()) BroadcastCoral else BroadcastTextPrimary
                ),
                textAlign = TextAlign.Center
            )
            if (!errorMsg.isNullOrBlank()) {
                Text(
                    text = errorMsg,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = BroadcastTextSecondary
                    ),
                    textAlign = TextAlign.Center
                )
            }
            if (!errorMsg.isNullOrBlank()) {
                val interactionSource = remember { MutableInteractionSource() }
                Surface(
                    onClick = onRetry,
                    interactionSource = interactionSource,
                    color = BroadcastDeepEmerald,
                    shape = RoundedCornerShape(12.dp),
                    border = glassSpecularBorder(accentColor = BroadcastEmerald),
                    modifier = Modifier
                        .tactilePressScale(interactionSource)
                        .testTag("stats_retry_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Retry loading stats",
                            tint = BroadcastBrightEmerald,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Retry",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = BroadcastBrightEmerald
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VenueFooterCard(
    venue: String,
    attendance: String?
) {
    PremiumGlassCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.LocationOn,
                contentDescription = null,
                tint = BroadcastBrightEmerald,
                modifier = Modifier.size(16.dp)
            )
            val infoText = buildString {
                append(venue)
                attendance?.let { append(" · Att: $it") }
            }
            Text(
                text = infoText,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = BroadcastTextSecondary,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PanelHeaderRow(
    title: String,
    isLive: Boolean = false
) {
    val isDark = LocalBroadcastPalette.current.isDark
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(glassHeaderBrush(accentColor = if (isLive) BroadcastCoral else null))
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .height(15.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = if (isLive) {
                                    listOf(BroadcastCoral, BroadcastEmerald)
                                } else {
                                    listOf(BroadcastBrightEmerald, BroadcastEmerald)
                                }
                            )
                        )
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = BroadcastTextPrimary
                    )
                )
            }
            if (isLive) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(BroadcastCoral.copy(alpha = if (isDark) 0.22f else 0.12f))
                        .border(
                            width = 0.75.dp,
                            color = BroadcastCoral.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    PulsingLiveDot(size = 5.dp, color = BroadcastCoral)
                    Text(
                        text = "LIVE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                            color = BroadcastCoral,
                            letterSpacing = 0.6.sp
                        )
                    )
                }
            }
        }
        HorizontalDivider(color = BroadcastHairline.copy(alpha = 0.7f), thickness = 0.5.dp)
    }
}

@Composable
private fun MatchStatsShimmerCard(title: String = "Match Stats") {
    val transition = rememberInfiniteTransition(label = "stats_shimmer")
    val shimmerX by transition.animateFloat(
        initialValue = -320f,
        targetValue = 920f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "stats_shimmer_x"
    )
    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            BroadcastElevated,
            BroadcastHighlight.copy(alpha = 0.85f),
            BroadcastElevated
        ),
        start = Offset(shimmerX, 0f),
        end = Offset(shimmerX + 280f, 90f)
    )

    PremiumGlassCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp)
        ) {
            PanelHeaderRow(title = title, isLive = false)
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                repeat(5) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(shimmerBrush)
                            )
                            Box(
                                modifier = Modifier
                                    .width(96.dp)
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(shimmerBrush)
                            )
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(shimmerBrush)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmerBrush)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineEventRow(
    event: MatchHighlightEvent,
    isFirst: Boolean,
    isLast: Boolean
) {
    val labelSuffix = when (event.type) {
        MatchEventType.PENALTY -> " (P)"
        MatchEventType.OWN_GOAL -> " (OG)"
        else -> ""
    }
    val isGoalEvent = event.type == MatchEventType.GOAL ||
        event.type == MatchEventType.PENALTY ||
        event.type == MatchEventType.OWN_GOAL
    val rowTint = when (event.type) {
        MatchEventType.GOAL, MatchEventType.PENALTY -> BroadcastDeepEmerald.copy(alpha = 0.28f)
        MatchEventType.OWN_GOAL, MatchEventType.RED_CARD -> BroadcastCoral.copy(alpha = 0.10f)
        MatchEventType.YELLOW_CARD, MatchEventType.SUBSTITUTION -> Color.Transparent
    }
    val minuteBg = when (event.type) {
        MatchEventType.GOAL, MatchEventType.PENALTY -> BroadcastDeepEmerald
        MatchEventType.OWN_GOAL, MatchEventType.RED_CARD -> Color(0xFF2B1818)
        MatchEventType.YELLOW_CARD, MatchEventType.SUBSTITUTION -> BroadcastElevated
    }
    val minuteBorder = when (event.type) {
        MatchEventType.GOAL, MatchEventType.PENALTY -> BroadcastEmerald.copy(alpha = 0.6f)
        MatchEventType.OWN_GOAL, MatchEventType.RED_CARD -> BroadcastCoral.copy(alpha = 0.5f)
        MatchEventType.YELLOW_CARD, MatchEventType.SUBSTITUTION -> BroadcastHairline
    }
    val minuteColor = when (event.type) {
        MatchEventType.GOAL, MatchEventType.PENALTY -> BroadcastBrightEmerald
        MatchEventType.OWN_GOAL, MatchEventType.RED_CARD -> BroadcastCoral
        MatchEventType.YELLOW_CARD, MatchEventType.SUBSTITUTION -> BroadcastTextSecondary
    }

    val spineColor = BroadcastHighlight

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowTint)
            .drawBehind {
                val centerX = size.width / 2f
                val strokePx = 1.5.dp.toPx()
                if (!isFirst) {
                    drawLine(
                        color = spineColor,
                        start = Offset(centerX, 0f),
                        end = Offset(centerX, size.height / 2f),
                        strokeWidth = strokePx
                    )
                }
                if (!isLast) {
                    drawLine(
                        color = spineColor,
                        start = Offset(centerX, size.height / 2f),
                        end = Offset(centerX, size.height),
                        strokeWidth = strokePx
                    )
                }
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Home side
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd
        ) {
            if (event.isHome) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    TimelineEventTextColumn(
                        event = event,
                        labelSuffix = labelSuffix,
                        isGoalEvent = isGoalEvent,
                        alignEnd = true,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    EventTypeIcon(type = event.type)
                }
            }
        }

        // Minute center badge sitting on the vertical spine
        Box(
            modifier = Modifier
                .padding(horizontal = 10.dp)
                .widthIn(min = 38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(minuteBg)
                .border(0.75.dp, minuteBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 7.dp, vertical = 2.5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = event.minute,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                    color = minuteColor
                ),
                maxLines = 1
            )
        }

        // Away side
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (!event.isHome) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    EventTypeIcon(type = event.type)
                    TimelineEventTextColumn(
                        event = event,
                        labelSuffix = labelSuffix,
                        isGoalEvent = isGoalEvent,
                        alignEnd = false,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineEventTextColumn(
    event: MatchHighlightEvent,
    labelSuffix: String,
    isGoalEvent: Boolean,
    alignEnd: Boolean,
    modifier: Modifier = Modifier
) {
    val textAlign = if (alignEnd) TextAlign.End else TextAlign.Start
    if (event.type == MatchEventType.SUBSTITUTION) {
        Column(
            modifier = modifier,
            horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = event.playerName,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = BroadcastBrightEmerald,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = textAlign
            )
            event.secondaryPlayerName?.takeIf { it.isNotBlank() }?.let { outName ->
                Text(
                    text = outName,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        color = BroadcastTextSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = textAlign
                )
            }
        }
    } else {
        Text(
            text = "${event.playerName}$labelSuffix",
            style = MaterialTheme.typography.bodySmall.copy(
                color = BroadcastTextPrimary,
                fontWeight = if (isGoalEvent) FontWeight.SemiBold else FontWeight.Medium
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            modifier = modifier
        )
    }
}

@Composable
private fun EventTypeIcon(type: MatchEventType) {
    when (type) {
        MatchEventType.GOAL, MatchEventType.PENALTY, MatchEventType.OWN_GOAL -> {
            Icon(
                imageVector = Icons.Filled.SportsSoccer,
                contentDescription = "Goal",
                tint = if (type == MatchEventType.OWN_GOAL) BroadcastCoral else BroadcastBrightEmerald,
                modifier = Modifier.size(15.dp)
            )
        }
        MatchEventType.RED_CARD -> {
            Box(
                modifier = Modifier
                    .size(width = 9.dp, height = 13.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(BroadcastCoral)
                    .border(0.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(2.dp))
            )
        }
        MatchEventType.YELLOW_CARD -> {
            Box(
                modifier = Modifier
                    .size(width = 9.dp, height = 13.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(BroadcastAmber)
                    .border(0.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(2.dp))
            )
        }
        MatchEventType.SUBSTITUTION -> {
            Icon(
                imageVector = Icons.Filled.SwapVert,
                contentDescription = "Substitution",
                tint = BroadcastBrightEmerald,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun StatComparisonBar(item: MatchStatItem) {
    val homeLeads = item.homeFraction > 0.501f
    val awayLeads = item.homeFraction < 0.499f
    val targetHome = item.homeFraction.coerceIn(0.05f, 0.95f)
    var revealed by remember(item.label) { mutableStateOf(false) }
    LaunchedEffect(item.label) {
        revealed = true
    }
    val animatedHome by animateFloatAsState(
        targetValue = if (revealed) targetHome else 0.5f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "stat_bar_${item.label}"
    )
    val animatedAway = (1f - animatedHome).coerceIn(0.05f, 0.95f)
    val homeBarColor = if (homeLeads) BroadcastEmerald else BroadcastAwayAccent
    val awayBarColor = if (awayLeads) BroadcastEmerald else BroadcastAwayAccent

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = item.homeValue,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                    color = if (homeLeads) BroadcastEmerald else BroadcastTextPrimary
                ),
                maxLines = 1,
                modifier = Modifier.widthIn(min = 42.dp)
            )

            Text(
                text = item.label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.5.sp,
                    color = BroadcastTextSecondary,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            )

            Text(
                text = item.awayValue,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                    color = if (awayLeads) BroadcastEmerald else BroadcastTextPrimary
                ),
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.widthIn(min = 42.dp)
            )
        }

        // Center-outward dual comparison track: leading bar highlighted in Magenta-Pink, trailing in Royal Plum
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp))
                    .background(StatBarTrack),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedHome.coerceIn(0.06f, 1f))
                        .height(6.dp)
                        .clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp))
                        .background(homeBarColor)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                    .background(StatBarTrack),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedAway.coerceIn(0.06f, 1f))
                        .height(6.dp)
                        .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                        .background(awayBarColor)
                )
            }
        }
    }
}

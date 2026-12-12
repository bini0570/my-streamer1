package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.cache.PermanentIconRequests
import com.example.data.local.entities.ChannelEntity
import com.example.data.sports.EventStatus
import com.example.data.sports.SportEvent
import com.example.data.sports.SportType
import com.example.data.sports.SportsDateFilter
import com.example.ui.theme.BannerChampagneGold
import com.example.ui.theme.BannerCopperGold
import com.example.ui.theme.BannerIvoryText
import com.example.ui.theme.BroadcastOnAccent
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.BroadcastCyanText
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastErrorTint
import com.example.ui.theme.BroadcastGlassTop
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastHighlight
import com.example.ui.theme.BroadcastNavBar
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.FootballRedCard
import com.example.ui.theme.LocalBroadcastPalette
import com.example.ui.theme.OdometerScoreText
import com.example.ui.theme.PremiumGlassCard
import com.example.ui.theme.RussoOneFamily
import com.example.ui.theme.UpdateSuccessGreen
import com.example.ui.theme.glassSpecularBorder
import kotlinx.coroutines.delay
import java.time.ZoneId

val LocalHasFixedTopBanner = staticCompositionLocalOf { false }

@Composable
fun SportSkyBrandMark(
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
    ) {
        Text(
            text = "Bini",
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                color = BroadcastTextPrimary
            ),
            maxLines = 1
        )
        Icon(
            imageVector = Icons.Filled.SportsSoccer,
            contentDescription = null,
            tint = BroadcastEmerald,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "Bini Stream",
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                color = BroadcastEmerald
            ),
            maxLines = 1
        )
    }
}

val LocalSharedLivePulseProgress = staticCompositionLocalOf<State<Float>?> { null }
val LocalLiveClockEpochMs = staticCompositionLocalOf { 0L }
val LocalLiveSnapshotFetchedAtMs = staticCompositionLocalOf<Long?> { null }

/**
 * Provides a single shared 0f..1f pulse progress for all descendant [PulsingLiveDot] indicators
 * and a shared 15-second live clock ticker for smooth on-device match minute progression.
 */
@Composable
fun ProvideSharedLivePulse(
    enabled: Boolean,
    snapshotFetchedAtMs: Long? = null,
    content: @Composable () -> Unit
) {
    if (!enabled) {
        CompositionLocalProvider(
            LocalSharedLivePulseProgress provides null,
            LocalLiveClockEpochMs provides 0L,
            LocalLiveSnapshotFetchedAtMs provides snapshotFetchedAtMs,
            content = content
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "shared_live_dot_pulse")
    val progressState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shared_live_dot_progress"
    )
    var clockEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(snapshotFetchedAtMs) {
        clockEpochMs = System.currentTimeMillis()
        while (true) {
            delay(15_000L)
            clockEpochMs = System.currentTimeMillis()
        }
    }
    CompositionLocalProvider(
        LocalSharedLivePulseProgress provides progressState,
        LocalLiveClockEpochMs provides clockEpochMs,
        LocalLiveSnapshotFetchedAtMs provides snapshotFetchedAtMs,
        content = content
    )
}

private val PLAIN_MINUTE_REGEX = Regex("""^(\d{1,3})'?$""")

/**
 * Smoothly advances plain regulation minutes (1..44 -> max 45', 46..89 -> max 90') between
 * 15s network polls without altering Half Time, Full Time, or stoppage-time labels like `45'+2'`.
 */
internal fun advanceLiveClockLabel(
    rawStatusDetail: String,
    clockDisplay: String?,
    elapsedMinutes: Int
): String {
    val raw = rawStatusDetail.replace("LIVE", "", ignoreCase = true).trim()
    val candidate = when {
        raw.isNotEmpty() && raw.length <= 7 -> raw
        !clockDisplay.isNullOrBlank() -> clockDisplay.take(7).trim()
        else -> "LIVE"
    }
    if (elapsedMinutes <= 0) return candidate
    val upper = candidate.uppercase(java.util.Locale.US)
    if (upper in setOf("HT", "FT", "PEN", "ET", "AET", "BREAK", "LIVE", "ABAN", "POST")) {
        return candidate
    }
    val match = PLAIN_MINUTE_REGEX.matchEntire(candidate) ?: return candidate
    val baseMinute = match.groupValues[1].toIntOrNull() ?: return candidate
    val advanced = when {
        baseMinute in 1..44 -> (baseMinute + elapsedMinutes).coerceAtMost(45)
        baseMinute in 46..89 -> (baseMinute + elapsedMinutes).coerceAtMost(90)
        else -> baseMinute
    }
    return "$advanced'"
}

@Composable
fun PulsingLiveDot(
    size: Dp = 7.dp,
    color: Color = BroadcastTextPrimary,
    modifier: Modifier = Modifier
) {
    val sharedProgress = LocalSharedLivePulseProgress.current
    val progressState: State<Float> = sharedProgress ?: run {
        val transition = rememberInfiniteTransition(label = "live_dot_pulse")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1350, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "live_dot_progress"
        )
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = progressState.value
                    val s = 1.0f + 1.15f * p
                    scaleX = s
                    scaleY = s
                    alpha = 0.65f * (1f - p)
                }
                .background(color, CircleShape)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(color, CircleShape)
        )
    }
}

@Composable
fun ChannelLogoBox(
    logoUrl: String?,
    channelName: String,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    cornerRadius: Dp = 10.dp,
    isOffline: Boolean = false
) {
    val context = LocalContext.current
    val initials = remember(channelName) {
        channelName.split(" ", "-", "_")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifEmpty { "TV" }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(BroadcastElevated)
            .alpha(if (isOffline) 0.4f else 1f),
        contentAlignment = Alignment.Center
    ) {
        if (!logoUrl.isNullOrBlank()) {
            val request = remember(logoUrl) {
                PermanentIconRequests.buildPermanentIconRequest(
                    context = context,
                    url = logoUrl,
                    sizePx = 96
                )
            }
            AsyncImage(
                model = request,
                contentDescription = channelName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp)
            )
        } else {
            MonogramPlaceholder(initials = initials)
        }
    }
}

@Composable
private fun MonogramPlaceholder(initials: String) {
    Text(
        text = initials,
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.Bold,
            color = BroadcastTextSecondary
        ),
        maxLines = 1
    )
}

/**
 * Clean floating team crest with zero background box or border.
 */
@Composable
fun TeamCrestImage(
    logoUrl: String?,
    fallbackName: String,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (!logoUrl.isNullOrBlank()) {
            val request = remember(logoUrl) {
                PermanentIconRequests.buildPermanentIconRequest(
                    context = context,
                    url = logoUrl,
                    sizePx = 72
                )
            }
            AsyncImage(
                model = request,
                contentDescription = fallbackName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val initial = remember(fallbackName) {
                fallbackName.trim().take(2).uppercase().ifEmpty { "•" }
            }
            CrestFallback(initial, size)
        }
    }
}

@Composable
private fun CrestFallback(initial: String, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(BroadcastElevated),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = BroadcastTextSecondary
            ),
            maxLines = 1
        )
    }
}

/**
 * Smooth OLED shimmer skeleton shown while live sports feeds load.
 */
@Composable
fun MatchCardShimmerSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translate by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            BroadcastElevated,
            BroadcastHighlight,
            BroadcastElevated
        ),
        start = Offset(translate, 0f),
        end = Offset(translate + 280f, 0f)
    )

    Surface(
        color = BroadcastSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.75.dp, BroadcastHairline.copy(alpha = 0.85f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BroadcastElevated)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(brush)
                )
                Box(
                    modifier = Modifier
                        .width(140.dp)
                        .height(13.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(brush)
                )
            }
            repeat(3) { idx ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = BroadcastHairline.copy(alpha = 0.75f),
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(brush)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(brush)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(brush)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(brush)
                    )
                }
            }
        }
    }
}

/**
 * Grouped competition card with collapsible header, pin toggle, uniform tabular match rows,
 * and frameless TV icon indicator.
 */
/**
 * Flattens a competition header and each of its match rows into individual [LazyColumn] items
 * while preserving the exact unified rounded card appearance and borders.
 */
fun LazyListScope.fotMobLeagueItems(
    sectionPrefix: String,
    competitionName: String,
    sportType: SportType,
    events: List<Pair<SportEvent, List<ChannelEntity>>>,
    zoneId: ZoneId = ZoneId.systemDefault(),
    showDateInBadge: Boolean = false,
    showWatchColumn: Boolean = true,
    favoriteTeams: Set<String> = emptySet(),
    isPinned: Boolean = false,
    isCollapsed: Boolean = false,
    onToggleCollapse: () -> Unit,
    onTogglePin: (() -> Unit)? = null,
    onMatchClick: (SportEvent) -> Unit,
    onWatchClick: (SportEvent, List<ChannelEntity>) -> Unit,
    itemModifier: Modifier = Modifier
) {
    val liveInLeague = events.count { it.first.isConfirmedLive }
    val showExpandedRows = !isCollapsed && events.isNotEmpty()

    item(
        key = "${sectionPrefix}_hdr_$competitionName",
        contentType = "league_header"
    ) {
        Surface(
            color = BroadcastGlassTop,
            shape = if (showExpandedRows) {
                RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            } else {
                RoundedCornerShape(18.dp)
            },
            border = glassSpecularBorder(
                accentColor = if (liveInLeague > 0) BroadcastCoral else if (isPinned) BroadcastCyan else null,
                width = 0.8.dp
            ),
            modifier = itemModifier
                .fillMaxWidth()
                .padding(bottom = if (showExpandedRows) 0.dp else 12.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                FotMobLeagueHeader(
                    competitionName = competitionName,
                    sportType = sportType,
                    eventCount = events.size,
                    liveInLeague = liveInLeague,
                    isPinned = isPinned,
                    isCollapsed = isCollapsed,
                    onToggleCollapse = onToggleCollapse,
                    onTogglePin = onTogglePin,
                    modifier = Modifier.fillMaxWidth()
                )
                if (showExpandedRows) {
                    HorizontalDivider(
                        color = BroadcastHairline.copy(alpha = 0.75f),
                        thickness = 0.5.dp
                    )
                }
            }
        }
    }

    if (showExpandedRows) {
        itemsIndexed(
            items = events,
            key = { _, pair -> "${sectionPrefix}_ev_${pair.first.id}" },
            contentType = { _, _ -> "match_row" }
        ) { index, (event, matchedChannels) ->
            val isLast = index == events.lastIndex
            Surface(
                color = BroadcastSurface,
                shape = if (isLast) {
                    RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)
                } else {
                    RectangleShape
                },
                border = BorderStroke(0.55.dp, BroadcastHairline.copy(alpha = 0.48f)),
                modifier = itemModifier
                    .fillMaxWidth()
                    .padding(bottom = if (isLast) 12.dp else 0.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (index > 0) {
                        HorizontalDivider(
                            color = BroadcastHairline.copy(alpha = 0.55f),
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }
                    FotMobTeamSportRow(
                        event = event,
                        matchedChannels = matchedChannels,
                        zoneId = zoneId,
                        showDateInBadge = showDateInBadge,
                        showWatchColumn = showWatchColumn,
                        favoriteTeams = favoriteTeams,
                        onClick = { onMatchClick(event) },
                        onWatchClick = { onWatchClick(event, matchedChannels) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FotMobLeagueHeader(
    competitionName: String,
    sportType: SportType,
    eventCount: Int,
    liveInLeague: Int,
    isPinned: Boolean,
    isCollapsed: Boolean,
    onToggleCollapse: () -> Unit,
    onTogglePin: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (isCollapsed) -180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "league_chevron_rot"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleCollapse)
            .padding(start = 12.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(
                    when {
                        liveInLeague > 0 -> BroadcastCoral
                        isPinned -> BroadcastCyan
                        else -> BroadcastEmerald
                    }
                )
        )
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (liveInLeague > 0 || isPinned) BroadcastDeepEmerald else BroadcastElevated)
                .border(
                    0.75.dp,
                    if (liveInLeague > 0) BroadcastCoral.copy(alpha = 0.4f)
                    else if (isPinned) BroadcastCyan.copy(alpha = 0.45f)
                    else BroadcastHairline,
                    RoundedCornerShape(9.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = sportIcon(sportType),
                contentDescription = null,
                tint = when {
                    liveInLeague > 0 -> BroadcastCoral
                    isPinned -> BroadcastCyan
                    else -> BroadcastBrightEmerald
                },
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = competitionName,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.1).sp,
                color = BroadcastTextPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (liveInLeague > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(BroadcastCoral.copy(alpha = 0.16f))
                    .border(0.75.dp, BroadcastCoral.copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                PulsingLiveDot(size = 5.dp, color = BroadcastCoral)
                Text(
                    text = "$liveInLeague LIVE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                        letterSpacing = 0.5.sp,
                        color = BroadcastCoral
                    ),
                    maxLines = 1
                )
            }
        } else {
            Surface(
                color = BroadcastElevated,
                shape = CircleShape,
                border = BorderStroke(0.6.dp, BroadcastHairline)
            ) {
                Text(
                    text = "$eventCount",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                        color = BroadcastTextSecondary
                    ),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        if (onTogglePin != null) {
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier
                    .size(34.dp)
                    .testTag("pin_league_$competitionName")
            ) {
                Icon(
                    imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (isPinned) "Unpin $competitionName" else "Pin $competitionName",
                    tint = if (isPinned) BroadcastCyan else BroadcastTextTertiary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        Icon(
            imageVector = Icons.Filled.ExpandLess,
            contentDescription = if (isCollapsed) "Expand $competitionName" else "Collapse $competitionName",
            tint = BroadcastTextTertiary,
            modifier = Modifier
                .padding(end = 4.dp)
                .size(18.dp)
                .graphicsLayer { rotationZ = chevronRotation }
        )
    }
}

@Composable
fun FotMobLeagueCard(
    competitionName: String,
    sportType: SportType,
    events: List<Pair<SportEvent, List<ChannelEntity>>>,
    zoneId: ZoneId = ZoneId.systemDefault(),
    showDateInBadge: Boolean = false,
    showWatchColumn: Boolean = true,
    favoriteTeams: Set<String> = emptySet(),
    isPinned: Boolean = false,
    onTogglePin: (() -> Unit)? = null,
    onMatchClick: (SportEvent) -> Unit,
    onWatchClick: (SportEvent, List<ChannelEntity>) -> Unit,
    modifier: Modifier = Modifier
) {
    var isCollapsed by remember(competitionName) { mutableStateOf(false) }
    val liveInLeague = remember(events) { events.count { it.first.isConfirmedLive } }

    Surface(
        color = BroadcastSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            FotMobLeagueHeader(
                competitionName = competitionName,
                sportType = sportType,
                eventCount = events.size,
                liveInLeague = liveInLeague,
                isPinned = isPinned,
                isCollapsed = isCollapsed,
                onToggleCollapse = { isCollapsed = !isCollapsed },
                onTogglePin = onTogglePin,
                modifier = Modifier.fillMaxWidth()
            )

            AnimatedVisibility(
                visible = !isCollapsed && events.isNotEmpty(),
                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(170)) + fadeOut(tween(130))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        color = BroadcastHairline.copy(alpha = 0.7f),
                        thickness = 0.5.dp
                    )
                    events.forEachIndexed { index, (event, matchedChannels) ->
                        if (index > 0) {
                            HorizontalDivider(
                                color = BroadcastHairline.copy(alpha = 0.55f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                        FotMobTeamSportRow(
                            event = event,
                            matchedChannels = matchedChannels,
                            zoneId = zoneId,
                            showDateInBadge = showDateInBadge,
                            showWatchColumn = showWatchColumn,
                            favoriteTeams = favoriteTeams,
                            onClick = { onMatchClick(event) },
                            onWatchClick = { onWatchClick(event, matchedChannels) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FotMobTeamSportRow(
    event: SportEvent,
    matchedChannels: List<ChannelEntity>,
    zoneId: ZoneId,
    showDateInBadge: Boolean,
    showWatchColumn: Boolean = true,
    favoriteTeams: Set<String> = emptySet(),
    onClick: () -> Unit,
    onWatchClick: () -> Unit
) {
    val kickoffClock = remember(event.startTimeUtc, zoneId) {
        SportsDateFilter.formatTime(event.startTimeUtc, zoneId, includeZoneSuffix = false)
    }
    val compactDate = remember(event.startTimeUtc, zoneId) {
        SportsDateFilter.formatCompactDate(event.startTimeUtc.atZone(zoneId).toLocalDate()).uppercase()
    }
    val home = event.homeTeam
    val away = event.awayTeam
    val isHomeFavorite = remember(favoriteTeams, home?.name, home?.shortName) {
        home != null && favoriteTeams.any {
            it.equals(home.name, ignoreCase = true) || it.equals(home.shortName, ignoreCase = true)
        }
    }
    val isAwayFavorite = remember(favoriteTeams, away?.name, away?.shortName) {
        away != null && favoriteTeams.any {
            it.equals(away.name, ignoreCase = true) || it.equals(away.shortName, ignoreCase = true)
        }
    }
    val isLive = event.isConfirmedLive
    val isFinished = event.status == EventStatus.FINISHED
    val isStaleLive = event.isStaleCache && event.status == EventStatus.LIVE
    val hasMatchedTv = matchedChannels.isNotEmpty()
    val hasLiveWatchTv = showWatchColumn && isLive && !isFinished && hasMatchedTv
    val hasUpcomingWatchTv = showWatchColumn && !isLive && !isFinished && hasMatchedTv

    val liveClockEpochMs = LocalLiveClockEpochMs.current
    val snapshotFetchedAtMs = LocalLiveSnapshotFetchedAtMs.current
    val elapsedLiveMinutes = remember(liveClockEpochMs, snapshotFetchedAtMs, isLive) {
        if (!isLive || isStaleLive || snapshotFetchedAtMs == null || liveClockEpochMs <= snapshotFetchedAtMs) {
            0
        } else {
            ((liveClockEpochMs - snapshotFetchedAtMs) / 60_000L).toInt().coerceIn(0, 10)
        }
    }
    val liveClockBadge = remember(event.statusDetail, event.clockDisplay, isLive, elapsedLiveMinutes) {
        if (!isLive) "" else advanceLiveClockLabel(event.statusDetail, event.clockDisplay, elapsedLiveMinutes)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 12.dp, top = 9.dp, bottom = 9.dp)
            .testTag("sport_event_${event.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val statusBarColor = when {
            isLive -> BroadcastCoral
            hasUpcomingWatchTv -> BroadcastCyan
            else -> BroadcastHairline.copy(alpha = 0.4f)
        }
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(statusBarColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        if (home != null && away != null) {
            // Home team name (right-aligned)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                if (isHomeFavorite) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = BroadcastAmber,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                }
                if (home.redCardCount > 0) {
                    RedCardBadge(count = home.redCardCount)
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = home.shortName.ifBlank { home.name },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = BroadcastTextPrimary
                    ),
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(BroadcastElevated),
                contentAlignment = Alignment.Center
            ) {
                TeamCrestImage(
                    logoUrl = home.logoUrl,
                    fallbackName = home.shortName,
                    size = 21.dp
                )
            }

            // Center Digital Scorebug Capsule
            val centerPrimaryStyle = MaterialTheme.typography.titleSmall.copy(
                fontSize = 14.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum",
                color = if (isStaleLive) BroadcastAmber else BroadcastTextPrimary
            )
            Column(
                modifier = Modifier
                    .width(74.dp)
                    .padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if ((isLive || isStaleLive || isFinished) && home.score != null && away.score != null) {
                    if (isLive) {
                        val scoreKey = "${home.score}:${away.score}"
                        val homeInt = home.score.toIntOrNull() ?: 0
                        val awayInt = away.score.toIntOrNull() ?: 0
                        var previousScore by remember(event.id) { mutableStateOf<String?>(null) }
                        var previousTotalGoals by remember(event.id) { mutableStateOf(homeInt + awayInt) }
                        val goalFlashAlpha = remember(event.id) { Animatable(0f) }
                        LaunchedEffect(event.id, scoreKey) {
                            val currentTotal = homeInt + awayInt
                            if (previousScore != null && previousScore != scoreKey && currentTotal > previousTotalGoals) {
                                goalFlashAlpha.snapTo(1f)
                                goalFlashAlpha.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(durationMillis = 6_000, easing = LinearEasing)
                                )
                            }
                            previousScore = scoreKey
                            previousTotalGoals = currentTotal
                        }
                        val isGoalFlashActive = goalFlashAlpha.value > 0.05f
                        val goalFlashColor = UpdateSuccessGreen
                        Surface(
                            color = BroadcastNavBar,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                0.85.dp,
                                if (isGoalFlashActive) goalFlashColor else BroadcastCoral.copy(alpha = 0.65f)
                            )
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .drawBehind {
                                        val a = goalFlashAlpha.value
                                        if (a > 0.01f) {
                                            drawRoundRect(
                                                color = goalFlashColor.copy(alpha = 0.30f * a),
                                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                                            )
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                OdometerScoreText(
                                    score = "${home.score} : ${away.score}",
                                    style = centerPrimaryStyle
                                )
                            }
                        }
                        when {
                            isGoalFlashActive -> {
                                Surface(
                                    color = UpdateSuccessGreen,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "GOAL!",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            lineHeight = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = BroadcastNavBar
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            else -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    PulsingLiveDot(size = 5.dp, color = BroadcastCoral)
                                    Text(
                                        text = liveClockBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFeatureSettings = "tnum",
                                            color = BroadcastCoral
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            color = BroadcastNavBar,
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(0.75.dp, BroadcastHairline),
                            modifier = Modifier.padding(horizontal = 2.dp)
                        ) {
                            Text(
                                text = "${home.score} : ${away.score}",
                                style = centerPrimaryStyle,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    when {
                        isLive -> Unit
                        isFinished -> {
                            val ftBadge = event.statusDetail.trim().takeIf { it.isNotBlank() && it.length <= 5 } ?: "FT"
                            Text(
                                text = ftBadge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                    color = BroadcastTextTertiary
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        isStaleLive -> {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(BroadcastAmber, CircleShape)
                            )
                        }
                    }
                } else {
                    Surface(
                        color = BroadcastElevated.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(0.65.dp, BroadcastHairline.copy(alpha = 0.8f))
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = kickoffClock,
                                style = centerPrimaryStyle.copy(fontSize = 13.sp, lineHeight = 15.sp),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = compactDate,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                    color = BroadcastTextTertiary
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(BroadcastElevated),
                contentAlignment = Alignment.Center
            ) {
                TeamCrestImage(
                    logoUrl = away.logoUrl,
                    fallbackName = away.shortName,
                    size = 21.dp
                )
            }

            // Away team name (left-aligned)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                Text(
                    text = away.shortName.ifBlank { away.name },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = BroadcastTextPrimary
                    ),
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (away.redCardCount > 0) {
                    Spacer(modifier = Modifier.width(4.dp))
                    RedCardBadge(count = away.redCardCount)
                }
                if (isAwayFavorite) {
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = BroadcastAmber,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }

            if (showWatchColumn) {
                Spacer(modifier = Modifier.width(6.dp))
                when {
                    hasLiveWatchTv -> WatchActionPill(
                        isLive = true,
                        onClick = onWatchClick,
                        testTag = "watch_button_${event.id}"
                    )
                    hasUpcomingWatchTv -> WatchActionPill(
                        isLive = false,
                        onClick = {},
                        testTag = "watch_upcoming_${event.id}"
                    )
                    else -> Spacer(
                        modifier = Modifier
                            .width(56.dp)
                            .height(28.dp)
                            .testTag("watch_spacer_${event.id}")
                    )
                }
            }
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = BroadcastTextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = kickoffClock,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold,
                    color = BroadcastTextPrimary
                ),
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            if (showWatchColumn) {
                when {
                    hasLiveWatchTv -> WatchActionPill(
                        isLive = true,
                        onClick = onWatchClick,
                        testTag = "watch_button_${event.id}"
                    )
                    hasUpcomingWatchTv -> WatchActionPill(
                        isLive = false,
                        onClick = {},
                        testTag = "watch_upcoming_${event.id}"
                    )
                    else -> Spacer(
                        modifier = Modifier
                            .width(56.dp)
                            .height(28.dp)
                            .testTag("watch_spacer_${event.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun RedCardBadge(count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        repeat(count.coerceAtMost(2)) {
            Box(
                modifier = Modifier
                    .size(width = 4.5.dp, height = 8.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(FootballRedCard)
            )
        }
    }
}

/**
 * Clean fixed-width "Watch" pill preserving identical right-side row geometry:
 * - Live + TV available: Active emerald clickable button.
 * - Not started + TV available: Muted grey unclickable pill.
 * - Finished or no TV available: Handled by an empty 56x28.dp Spacer.
 */
@Composable
private fun WatchActionPill(
    isLive: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val label = stringResource(R.string.match_watch_action)
    if (isLive) {
        Surface(
            onClick = onClick,
            color = Color.Transparent,
            shape = CircleShape,
            border = BorderStroke(0.75.dp, BroadcastCyan.copy(alpha = 0.65f)),
            modifier = Modifier
                .width(56.dp)
                .height(28.dp)
                .testTag(testTag)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(BroadcastEmerald, BroadcastCyan.copy(alpha = 0.9f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = BroadcastOnAccent
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    } else {
        Surface(
            color = BroadcastElevated,
            shape = CircleShape,
            border = BorderStroke(0.75.dp, BroadcastHairline),
            modifier = Modifier
                .width(56.dp)
                .height(28.dp)
                .semantics { disabled() }
                .pointerInput(Unit) {
                    detectTapGestures { /* Intentionally unclickable before kickoff */ }
                }
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BroadcastTextTertiary
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Suppress("UNUSED_PARAMETER")
fun sportIcon(sportType: SportType): ImageVector = Icons.Filled.SportsSoccer

@Composable
fun EmptyStatePanel(
    icon: ImageVector = Icons.Filled.LiveTv,
    title: String,
    description: String = "",
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalBroadcastPalette.current
    PremiumGlassCard(
        shape = RoundedCornerShape(22.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(BroadcastDeepEmerald.copy(alpha = if (palette.isDark) 0.72f else 0.9f))
                    .border(0.85.dp, BroadcastBrightEmerald.copy(alpha = 0.35f), CircleShape),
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
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = BroadcastTextPrimary
                ),
                textAlign = TextAlign.Center
            )
            if (description.isNotBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall.copy(color = BroadcastTextSecondary),
                    textAlign = TextAlign.Center
                )
            }
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BroadcastEmerald,
                        contentColor = BroadcastOnAccent
                    ),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Text(actionLabel, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchChannelPickerSheet(
    event: SportEvent,
    matchedChannels: List<ChannelEntity>,
    activeZone: ZoneId,
    onDismiss: () -> Unit,
    onMatchClick: (SportEvent) -> Unit,
    onWatchMatchChannel: (SportEvent, ChannelEntity) -> Unit
) {
    val isLiveEvent = event.isConfirmedLive
    val kickoffClock = remember(event.startTimeUtc, activeZone) {
        SportsDateFilter.formatTime(event.startTimeUtc, activeZone, includeZoneSuffix = false)
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetScope = rememberCoroutineScope()
    val dismissAndThen: (() -> Unit) -> Unit = { afterHide ->
        sheetScope.launch {
            sheetState.hide()
        }.invokeOnCompletion {
            if (!sheetState.isVisible) {
                onDismiss()
                afterHide()
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BroadcastSurface,
        contentColor = BroadcastTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = BroadcastTextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isLiveEvent) {
                            "${event.competitionName} · ${matchedChannels.size} live channel(s)"
                        } else {
                            "${event.competitionName} · ${matchedChannels.size} TV channel(s) · Kickoff $kickoffClock"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = BroadcastTextSecondary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    onClick = {
                        dismissAndThen { onMatchClick(event) }
                    },
                    color = BroadcastElevated,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "Match Center",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = BroadcastBrightEmerald,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            if (matchedChannels.isEmpty()) {
                Text(
                    text = "No matching TV channel in your active playlist.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = BroadcastTextSecondary
                    ),
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                if (!isLiveEvent) {
                    Text(
                        text = "Matched from your playlist. Live streaming unlocks at kickoff.",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = BroadcastTextTertiary
                        )
                    )
                }
                Surface(
                    color = BroadcastElevated,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        matchedChannels.forEachIndexed { idx, ch ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (isLiveEvent) {
                                            Modifier.clickable {
                                                dismissAndThen { onWatchMatchChannel(event, ch) }
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("picker_channel_${ch.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ChannelLogoBox(
                                    logoUrl = ch.logoUrl,
                                    channelName = ch.name,
                                    size = 40.dp,
                                    cornerRadius = 8.dp,
                                    isOffline = ch.isOffline
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ch.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Medium,
                                            color = BroadcastTextPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (ch.isOffline) "${ch.groupTitle} · Last stream failed" else ch.groupTitle,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = if (ch.isOffline) BroadcastErrorTint else BroadcastTextSecondary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isLiveEvent) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = "Play ${ch.name}",
                                        tint = BroadcastBrightEmerald,
                                        modifier = Modifier.size(22.dp)
                                    )
                                } else {
                                    Surface(
                                        color = BroadcastDeepEmerald,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = kickoffClock,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum",
                                                color = BroadcastBrightEmerald
                                            ),
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            if (idx < matchedChannels.lastIndex) {
                                HorizontalDivider(
                                    color = BroadcastHairline,
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


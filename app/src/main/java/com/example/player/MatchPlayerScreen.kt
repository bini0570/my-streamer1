package com.example.player

import android.Manifest
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.example.R
import com.example.data.epg.EpgIndex
import com.example.data.local.entities.ChannelEntity
import com.example.data.network.ObserveNetworkRestored
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AspectRatioMode
import com.example.data.sports.EventStatus
import com.example.data.sports.MatchSummaryDetails
import com.example.data.sports.SportEvent
import com.example.data.sports.SportsDateFilter
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.example.ui.components.ChannelLogoBox
import com.example.ui.components.LocalHasFixedTopBanner
import com.example.ui.components.PulsingLiveDot
import com.example.ui.components.TeamCrestImage
import com.example.ui.live.ChannelMatcher
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.BroadcastCyanText
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastHighlight
import com.example.ui.theme.BroadcastOnAccent
import com.example.ui.theme.BroadcastObsidian
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.HeroPlumEnd
import com.example.ui.theme.HeroPlumStart
import com.example.ui.theme.LocalBroadcastPalette
import com.example.ui.theme.arenaBackdrop
import com.example.ui.theme.glassSpecularBorder
import com.example.ui.theme.tactilePressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

private enum class MatchBottomTab(val label: String, val tag: String) {
    STATS("Stats", "match_tab_live_stats"),
    STANDINGS("Standings", "match_tab_standings"),
    LINEUPS("Lineups", "match_tab_lineups")
}

@OptIn(UnstableApi::class)
@Composable
fun MatchPlayerScreen(
    initialEventId: String,
    initialChannelId: String? = null,
    matches: List<SportEvent>,
    allChannels: List<ChannelEntity>,
    epgIndex: EpgIndex = EpgIndex.EMPTY,
    matchedChannelsByEventId: Map<String, List<ChannelEntity>>? = null,
    fetchingTvEventIds: Set<String> = emptySet(),
    preferences: AppPreferences,
    httpClient: OkHttpClient,
    onBack: () -> Unit,
    onChannelReady: (String) -> Unit,
    onChannelFailed: (String) -> Unit,
    onChannelSelected: (String) -> Unit = {},
    onToggleFavoriteTeam: ((String) -> Unit)? = null,
    onToggleMatchReminder: ((SportEvent) -> Unit)? = null,
    onFetchMatchSummary: (suspend (SportEvent, Boolean, ((MatchSummaryDetails) -> Unit)?) -> Result<MatchSummaryDetails>)? = null,
    onEnsureTvCoverage: ((SportEvent) -> Unit)? = null,
    onFullscreenChanged: (Boolean) -> Unit = {},
    playerManagerOverride: PlayerManager? = null,
    onMiniPlayerSessionUpdate: ((MiniPlayerSession?) -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findHostActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val isInPip = LocalIsInPipMode.current
    val enterPipAction = LocalEnterPipAction.current
    val setPipPlaybackActive = LocalSetPipPlaybackActive.current

    val activeZone = remember(preferences.timezoneMode) {
        SportsDateFilter.resolveZone(preferences.timezoneMode)
    }

    val selectedMatch = remember(matches, initialEventId) {
        matches.firstOrNull { it.id == initialEventId } ?: matches.firstOrNull()
    }

    var activeBottomTab by remember(selectedMatch?.id) {
        mutableStateOf(MatchBottomTab.STATS)
    }
    val statsListState = remember(selectedMatch?.id) { LazyListState() }
    val standingsListState = remember(selectedMatch?.id) { LazyListState() }
    val lineupsListState = remember(selectedMatch?.id) { LazyListState() }
    var matchSummary by remember(selectedMatch?.id) { mutableStateOf<MatchSummaryDetails?>(null) }
    var summaryLoading by remember(selectedMatch?.id) { mutableStateOf(false) }
    var summaryRefreshTick by remember(selectedMatch?.id) { mutableIntStateOf(0) }

    // TV playback is strictly allowed ONLY while the match is LIVE.
    // Upcoming matches show a live countdown; Finished matches unlink TV and show final score only.
    val effectiveStatus = matchSummary?.liveStatus ?: selectedMatch?.status ?: EventStatus.UNKNOWN
    val canStreamTv = effectiveStatus == EventStatus.LIVE

    val allMatchedChannelsForEvent = remember(selectedMatch?.id, effectiveStatus, matchedChannelsByEventId, allChannels, epgIndex) {
        val m = selectedMatch ?: return@remember emptyList()
        if (effectiveStatus == EventStatus.FINISHED) return@remember emptyList()
        val preMatched = matchedChannelsByEventId?.get(m.id)
        when {
            !preMatched.isNullOrEmpty() -> preMatched
            canStreamTv -> ChannelMatcher.findMatchingChannels(m, allChannels, epgIndex)
            else -> emptyList()
        }
    }

    val matchedChannels = remember(allMatchedChannelsForEvent, canStreamTv) {
        if (!canStreamTv) emptyList() else allMatchedChannelsForEvent
    }
    val isFetchingTvChannels = selectedMatch?.id != null && selectedMatch.id in fetchingTvEventIds

    LaunchedEffect(selectedMatch?.id) {
        selectedMatch?.let { onEnsureTvCoverage?.invoke(it) }
    }

    var activeChannelId by remember(selectedMatch?.id, initialChannelId) {
        mutableStateOf(
            initialChannelId?.takeIf { id -> matchedChannels.any { it.id == id } }
                ?: matchedChannels.firstOrNull()?.id
        )
    }
    LaunchedEffect(matchedChannels, initialChannelId) {
        val current = activeChannelId
        if (current == null || matchedChannels.none { it.id == current }) {
            activeChannelId = initialChannelId?.takeIf { id -> matchedChannels.any { it.id == id } }
                ?: matchedChannels.firstOrNull()?.id
        }
    }
    val activeChannel = remember(matchedChannels, activeChannelId, canStreamTv) {
        if (!canStreamTv) null
        else matchedChannels.firstOrNull { it.id == activeChannelId } ?: matchedChannels.firstOrNull()
    }
    var playbackStartedByUser by remember(selectedMatch?.id, initialChannelId) {
        mutableStateOf(initialChannelId != null)
    }

    var isLocked by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var sidebarVisible by remember { mutableStateOf(false) }
    var volumeBarVisible by remember { mutableStateOf(false) }
    var trackPickerTab by remember { mutableStateOf<TrackPickerTab?>(null) }

    LaunchedEffect(canStreamTv) {
        if (!canStreamTv) {
            isFullscreen = false
            sidebarVisible = false
            volumeBarVisible = false
            isLocked = false
            trackPickerTab = null
        }
    }

    LaunchedEffect(selectedMatch?.id, selectedMatch?.status, summaryRefreshTick) {
        val match = selectedMatch ?: return@LaunchedEffect
        val fetcher = onFetchMatchSummary ?: return@LaunchedEffect
        var isFirstFetch = true
        while (true) {
            val force = !isFirstFetch || summaryRefreshTick > 0
            if (isFirstFetch && matchSummary == null) {
                summaryLoading = true
            }
            fetcher(match, force) { partial ->
                launch(Dispatchers.Main.immediate) {
                    matchSummary = partial
                    summaryLoading = false
                }
            }
                .onSuccess { details ->
                    matchSummary = details
                }
                .onFailure { err ->
                    if (matchSummary == null) {
                        matchSummary = MatchSummaryDetails(
                            eventId = match.id,
                            timeline = match.highlights,
                            homeLinescores = match.homeTeam?.linescores.orEmpty(),
                            awayLinescores = match.awayTeam?.linescores.orEmpty(),
                            venue = match.venue,
                            errorMessage = err.message ?: "Unable to load live stats."
                        )
                    }
                }
            if (isFirstFetch) {
                summaryLoading = false
                isFirstFetch = false
            }

            // Continuously auto-update stats, timeline, score & lineups every 15s while live,
            // and check every 30s near kickoff so stats activate automatically once the game starts.
            val currentStatus = matchSummary?.liveStatus ?: match.status
            val nowMs = Instant.now().toEpochMilli()
            val kickoffMs = match.startTimeUtc.toEpochMilli()
            val nearKickoff = currentStatus == EventStatus.UPCOMING &&
                nowMs >= kickoffMs - 30L * 60L * 1000L &&
                nowMs <= kickoffMs + 3L * 60L * 60L * 1000L

            when {
                currentStatus == EventStatus.LIVE -> delay(15_000L)
                nearKickoff -> delay(30_000L)
                else -> break
            }
        }
    }
    var aspectRatioMode by remember(preferences.defaultAspectRatio) {
        mutableStateOf(preferences.defaultAspectRatio)
    }

    var gestureHudType by remember { mutableStateOf<GestureHudType?>(null) }
    var gestureHudValue by remember { mutableFloatStateOf(0f) }
    var viewportWidthPx by remember { mutableFloatStateOf(1f) }
    var viewportHeightPx by remember { mutableFloatStateOf(1f) }

    val maxVolume = remember(audioManager) {
        audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
    }
    var volumeFraction by remember(audioManager) {
        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVolume / 2)
        mutableFloatStateOf(cur.toFloat() / maxVolume.toFloat())
    }
    var previousNonZeroVolume by remember { mutableFloatStateOf(volumeFraction.coerceAtLeast(0.4f)) }

    val playerManager = remember(playerManagerOverride) {
        playerManagerOverride ?: PlayerManager(
            context = context,
            httpClient = httpClient,
            onStreamReady = onChannelReady,
            onStreamFailed = onChannelFailed
        )
    }
    val playbackState by playerManager.playbackState.collectAsStateWithLifecycle()
    val activeEngine by playerManager.activeEngine.collectAsStateWithLifecycle()
    val qualityOptions by playerManager.qualityOptions.collectAsStateWithLifecycle()
    val selectedQualityId by playerManager.selectedQualityId.collectAsStateWithLifecycle()
    val activeResolution by playerManager.activeResolution.collectAsStateWithLifecycle()
    val audioOptions by playerManager.audioOptions.collectAsStateWithLifecycle()
    val selectedAudioId by playerManager.selectedAudioId.collectAsStateWithLifecycle()

    val activeChannelIndex = remember(matchedChannels, activeChannel?.id) {
        matchedChannels.indexOfFirst { it.id == activeChannel?.id }.coerceAtLeast(0)
    }
    val triedChannelIds = remember(selectedMatch?.id) { mutableStateListOf<String>() }
    var autoRetryCount by remember(selectedMatch?.id) { mutableIntStateOf(0) }
    var isAutoSwitching by remember(selectedMatch?.id) { mutableStateOf(false) }

    LaunchedEffect(playbackState, activeChannel, canStreamTv, playbackStartedByUser, selectedMatch?.title) {
        val playing = canStreamTv &&
            playbackStartedByUser &&
            activeChannel != null &&
            playbackState is PlaybackUiState.Playing &&
            !(playbackState as PlaybackUiState.Playing).isPaused
        setPipPlaybackActive(playing)
        val ch = activeChannel
        val match = selectedMatch
        if (canStreamTv && playbackStartedByUser && ch != null &&
            (playbackState is PlaybackUiState.Playing || playbackState is PlaybackUiState.Loading || playbackState is PlaybackUiState.Buffering)
        ) {
            onMiniPlayerSessionUpdate?.invoke(
                MiniPlayerSession(
                    channelId = ch.id,
                    eventId = match?.id,
                    title = match?.title ?: ch.name,
                    subtitle = ch.name,
                    logoUrl = ch.logoUrl,
                    isLive = match?.isConfirmedLive ?: true
                )
            )
        }
    }
    DisposableEffect(Unit) {
        onDispose { setPipPlaybackActive(false) }
    }

    LaunchedEffect(preferences.soundEnabled) {
        playerManager.setVolume(if (preferences.soundEnabled) 1f else 0f)
    }

    // Load or stop stream only when match is live, TV playback has been started by user, and active channel is set
    LaunchedEffect(activeChannel?.id, canStreamTv, playbackStartedByUser) {
        autoRetryCount = 0
        isAutoSwitching = false
        val ch = if (canStreamTv && playbackStartedByUser) activeChannel else null
        if (ch != null) {
            if (ch.id !in triedChannelIds) {
                triedChannelIds.add(ch.id)
            }
            onChannelSelected(ch.id)
            playerManager.playChannel(ch, preferences.dataSaverEnabled)
            playerManager.setVolume(if (preferences.soundEnabled) 1f else 0f)
        } else {
            playerManager.stopPlayback()
        }
        controlsVisible = true
        interactionTick++
    }

    // Auto-recover: seamlessly jump to the healthiest untried backup channel or run a quick retry
    LaunchedEffect(playbackState, activeChannel?.id, matchedChannels.size) {
        when (val state = playbackState) {
            is PlaybackUiState.Playing -> {
                autoRetryCount = 0
            }
            is PlaybackUiState.Error -> {
                val nextUntried = playerManager.pickNextBackupChannel(matchedChannels, triedChannelIds)
                when (
                    val decision = decideAutoRecovery(
                        error = state,
                        autoRetryCount = autoRetryCount,
                        triedCount = triedChannelIds.size,
                        hasNextBackup = nextUntried != null
                    )
                ) {
                    is AutoRecoveryDecision.RetryCurrent -> {
                        delay(decision.delayMs)
                        autoRetryCount++
                        playerManager.retry(preferences.dataSaverEnabled)
                    }
                    is AutoRecoveryDecision.SwitchToBackup -> {
                        val target = nextUntried ?: return@LaunchedEffect
                        delay(decision.delayMs)
                        isAutoSwitching = true
                        activeChannelId = target.id
                    }
                    AutoRecoveryDecision.None -> Unit
                }
            }
            else -> Unit
        }
    }

    ObserveNetworkRestored {
        summaryRefreshTick++
        val err = playbackState as? PlaybackUiState.Error
        if (activeChannel != null && err != null &&
            (err.kind == PlaybackErrorKind.CONNECTION || err.kind == PlaybackErrorKind.OTHER)
        ) {
            autoRetryCount = 0
            playerManager.retry(preferences.dataSaverEnabled)
        }
    }

    // Auto-hide controls after 4s while playing
    LaunchedEffect(controlsVisible, interactionTick, playbackState, sidebarVisible, volumeBarVisible) {
        if (controlsVisible &&
            !sidebarVisible &&
            !volumeBarVisible &&
            playbackState is PlaybackUiState.Playing &&
            !(playbackState as PlaybackUiState.Playing).isPaused
        ) {
            delay(4000L)
            controlsVisible = false
        }
    }

    var hadEnteredFullscreen by remember { mutableStateOf(false) }

    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            onFullscreenChanged(false)
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (hadEnteredFullscreen) {
                activity?.let { act ->
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    setSystemBarsVisible(act, visible = true)
                }
            }
            if (playerManagerOverride == null) {
                playerManager.release()
            }
        }
    }

    LaunchedEffect(isFullscreen, isInPip, preferences.autoLandscapeFullscreen) {
        onFullscreenChanged(isFullscreen)
        if (!isFullscreen && !hadEnteredFullscreen) return@LaunchedEffect
        val act = activity ?: return@LaunchedEffect
        if (isInPip) return@LaunchedEffect
        if (isFullscreen) {
            hadEnteredFullscreen = true
        }
        setSystemBarsVisible(act, visible = !isFullscreen)
        act.requestedOrientation = if (isFullscreen && preferences.autoLandscapeFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(lifecycleOwner, isInPip, canStreamTv, playbackStartedByUser, preferences.dataSaverEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!isInPip) {
                        playerManager.stopForBackground()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (!isInPip && canStreamTv && playbackStartedByUser) {
                        playerManager.resumeFromBackground(preferences.dataSaverEnabled)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler {
        when {
            sidebarVisible -> sidebarVisible = false
            isLocked -> {
                controlsVisible = true
                interactionTick++
            }
            isFullscreen -> isFullscreen = false
            else -> onBack()
        }
    }

    val resizeMode = when (aspectRatioMode) {
        AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        AspectRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        AspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

    fun applyVolume(newFraction: Float) {
        val clamped = newFraction.coerceIn(0f, 1f)
        volumeFraction = clamped
        if (clamped > 0f) previousNonZeroVolume = clamped
        audioManager?.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            (clamped * maxVolume).toInt().coerceIn(0, maxVolume),
            0
        )
        interactionTick++
    }

    val hasFixedBanner = LocalHasFixedTopBanner.current
    val effectiveFullBleed = canStreamTv && playbackStartedByUser && (isFullscreen || isInPip)
    val isVideoStageActive = canStreamTv && activeChannel != null && (playbackStartedByUser || isInPip)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BroadcastObsidian)
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BroadcastObsidian)
    ) {
        if (isVideoStageActive) {
            if (!effectiveFullBleed && !hasFixedBanner) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .statusBarsPadding()
                )
            }
            // ============================================================
            // TOP 16:9 VIDEO STAGE — ACTIVE LIVE TV STREAMING
            // ============================================================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (effectiveFullBleed) Modifier.weight(1f)
                        else Modifier.aspectRatio(16f / 9f)
                    )
                    .background(Color.Black)
                    .clip(RoundedCornerShape(0.dp))
                    .onSizeChanged { size ->
                        viewportWidthPx = size.width.toFloat().coerceAtLeast(1f)
                        viewportHeightPx = size.height.toFloat().coerceAtLeast(1f)
                    }
                    .pointerInput(isLocked, sidebarVisible, canStreamTv, playbackStartedByUser) {
                        if (!canStreamTv || !playbackStartedByUser) return@pointerInput
                        detectTapGestures(
                            onTap = {
                                if (sidebarVisible) {
                                    sidebarVisible = false
                                } else {
                                    controlsVisible = !controlsVisible
                                    if (!controlsVisible) volumeBarVisible = false
                                    interactionTick++
                                }
                            },
                            onDoubleTap = {
                                if (!isLocked && !sidebarVisible && activeChannel != null) {
                                    playerManager.togglePlayPause()
                                    controlsVisible = true
                                    interactionTick++
                                }
                            }
                        )
                    }
                    .playerVerticalGestures(
                        enabled = canStreamTv && playbackStartedByUser && preferences.playerGesturesEnabled && !isLocked && !sidebarVisible && !isInPip && activeChannel != null,
                        viewportWidthProvider = { viewportWidthPx },
                        viewportHeightProvider = { viewportHeightPx },
                        activity = activity,
                        audioManager = audioManager,
                        onHudUpdate = { type, value ->
                            gestureHudType = type
                            gestureHudValue = value
                            if (type == GestureHudType.VOLUME) {
                                volumeFraction = value
                            }
                        }
                    )
                    .testTag("match_player_top_area")
            ) {
                DualEngineVideoSurface(
                    playerManager = playerManager,
                    resizeMode = resizeMode,
                    aspectRatioMode = aspectRatioMode,
                    modifier = Modifier.fillMaxSize()
                )

                if (!isInPip && playbackStartedByUser) {
                    PlayerGestureHud(
                        gestureHudType = gestureHudType,
                        gestureHudValue = gestureHudValue,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                if (!isInPip) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = playbackState is PlaybackUiState.Loading || playbackState is PlaybackUiState.Buffering,
                    enter = fadeIn(tween(150)) + scaleIn(tween(180), initialScale = 0.94f),
                    exit = fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.96f),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    CompactPlayerLoadingPill(
                        isBuffering = playbackState is PlaybackUiState.Buffering
                    )
                }

                val err = playbackState as? PlaybackUiState.Error
                androidx.compose.animation.AnimatedVisibility(
                    visible = err != null,
                    enter = fadeIn(tween(160)) + scaleIn(tween(190), initialScale = 0.92f),
                    exit = fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.95f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 16.dp)
                ) {
                    if (err != null) {
                        val nextUntried = playerManager.pickNextBackupChannel(matchedChannels, triedChannelIds)
                        val recoveryDecision = decideAutoRecovery(
                            error = err,
                            autoRetryCount = autoRetryCount,
                            triedCount = triedChannelIds.size,
                            hasNextBackup = nextUntried != null
                        )
                        val statusLabel = when (recoveryDecision) {
                            is AutoRecoveryDecision.RetryCurrent ->
                                "Retry ${recoveryDecision.attemptNumber}/${recoveryDecision.maxAttempts}"
                            is AutoRecoveryDecision.SwitchToBackup -> "Switching…"
                            AutoRecoveryDecision.None -> null
                        }
                        CompactPlayerErrorPill(
                            headline = err.headline,
                            statusLabel = statusLabel,
                            isAutoRecovering = recoveryDecision !is AutoRecoveryDecision.None,
                            canGoNext = matchedChannels.size > 1 && !isLocked,
                            onRetry = {
                                autoRetryCount = 0
                                playerManager.retry(preferences.dataSaverEnabled)
                                interactionTick++
                            },
                            onNext = {
                                isAutoSwitching = false
                                if (matchedChannels.isNotEmpty()) {
                                    val nextIdx = (activeChannelIndex + 1) % matchedChannels.size
                                    val nextCh = matchedChannels[nextIdx]
                                    activeChannelId = nextCh.id
                                    onChannelSelected(nextCh.id)
                                }
                                interactionTick++
                            },
                            retryTestTag = "match_player_retry_button",
                            nextTestTag = "match_player_next_button"
                        )
                    }
                }
            }

            // Compact Overlay Controls (hidden in PiP)
            androidx.compose.animation.AnimatedVisibility(
                visible = !isInPip && (controlsVisible || activeChannel == null) && !sidebarVisible,
                enter = fadeIn(tween(180, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(200, easing = FastOutSlowInEasing)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top bar (properly respects status bar in fullscreen)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)
                                )
                            )
                            .then(if (isFullscreen) Modifier.statusBarsPadding() else Modifier)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isLocked) {
                            IconButton(
                                onClick = {
                                    if (isFullscreen) isFullscreen = false else onBack()
                                },
                                modifier = Modifier.testTag("match_player_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = selectedMatch?.title ?: "Match TV",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                activeChannel?.let { ch ->
                                    Text(
                                        text = ch.name,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = Color.White.copy(alpha = 0.75f)
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                onClick = {
                                    playerManager.switchEngine(preferences.dataSaverEnabled)
                                    interactionTick++
                                },
                                color = if (activeEngine == PlaybackEngine.LIB_VLC) {
                                    BroadcastAmber.copy(alpha = 0.24f)
                                } else {
                                    BroadcastDeepEmerald.copy(alpha = 0.92f)
                                },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(
                                    0.75.dp,
                                    if (activeEngine == PlaybackEngine.LIB_VLC) BroadcastAmber else BroadcastBrightEmerald
                                ),
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .testTag("player_engine_toggle_button")
                            ) {
                                Text(
                                    text = if (activeEngine == PlaybackEngine.LIB_VLC) "VLC" else "EXO",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (activeEngine == PlaybackEngine.LIB_VLC) BroadcastAmber else BroadcastBrightEmerald
                                    ),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                            if (matchedChannels.size > 1) {
                                Surface(
                                    onClick = {
                                        val nextIdx = (activeChannelIndex + 1) % matchedChannels.size
                                        val nextCh = matchedChannels[nextIdx]
                                        activeChannelId = nextCh.id
                                        onChannelSelected(nextCh.id)
                                        interactionTick++
                                    },
                                    color = Color(0xFF242424).copy(alpha = 0.85f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .padding(end = 6.dp)
                                        .testTag("match_player_next_stream_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.SkipNext,
                                            contentDescription = stringResource(R.string.cd_next_channel),
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.player_next_stream),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                }
                            }
                            // Channel sidebar control
                            Surface(
                                onClick = {
                                    volumeBarVisible = false
                                    sidebarVisible = true
                                },
                                color = if (matchedChannels.isNotEmpty()) BroadcastDeepEmerald.copy(alpha = 0.92f)
                                else Color(0xFF242424).copy(alpha = 0.85f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("match_player_channels_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LiveTv,
                                        contentDescription = "Select channel",
                                        tint = if (matchedChannels.isNotEmpty()) BroadcastBrightEmerald
                                        else BroadcastTextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (matchedChannels.isNotEmpty()) "${matchedChannels.size}" else "0",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFeatureSettings = "tnum",
                                            color = if (matchedChannels.isNotEmpty()) BroadcastBrightEmerald
                                            else BroadcastTextSecondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(2.dp))
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        // Channel lock control
                        IconButton(
                            onClick = {
                                isLocked = !isLocked
                                if (isLocked) {
                                    sidebarVisible = false
                                    volumeBarVisible = false
                                }
                                interactionTick++
                            },
                            modifier = Modifier.testTag("match_player_lock_button")
                        ) {
                            Icon(
                                imageVector = if (isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                contentDescription = if (isLocked) "Unlock player controls" else "Lock channel",
                                tint = if (isLocked) BroadcastBrightEmerald else Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    // Center Play / Pause button
                    if (!isLocked && activeChannel != null && playbackState is PlaybackUiState.Playing) {
                        val isPaused = (playbackState as PlaybackUiState.Playing).isPaused
                        Surface(
                            onClick = {
                                playerManager.togglePlayPause()
                                interactionTick++
                            },
                            shape = CircleShape,
                            color = BroadcastEmerald,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(54.dp)
                                .testTag("match_player_play_pause")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                    contentDescription = stringResource(R.string.cd_play_pause),
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    // Bottom bar (properly respects navigation bar in fullscreen)
                    if (!isLocked && activeChannel != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                                    )
                                )
                                .then(if (isFullscreen) Modifier.navigationBarsPadding() else Modifier)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (volumeBarVisible) {
                                            if (volumeFraction > 0f) applyVolume(0f)
                                            else applyVolume(previousNonZeroVolume)
                                        } else {
                                            volumeBarVisible = true
                                            interactionTick++
                                        }
                                    },
                                    modifier = Modifier.testTag("match_player_volume_button")
                                ) {
                                    Icon(
                                        imageVector = if (volumeFraction <= 0.01f) {
                                            Icons.AutoMirrored.Filled.VolumeOff
                                        } else {
                                            Icons.AutoMirrored.Filled.VolumeUp
                                        },
                                        contentDescription = "Volume control",
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                AnimatedVisibility(visible = volumeBarVisible) {
                                    Slider(
                                        value = volumeFraction,
                                        onValueChange = { applyVolume(it) },
                                        colors = SliderDefaults.colors(
                                            thumbColor = BroadcastBrightEmerald,
                                            activeTrackColor = BroadcastEmerald,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                                        ),
                                        modifier = Modifier
                                            .width(110.dp)
                                            .height(28.dp)
                                            .testTag("match_player_volume_slider")
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                // Quality picker button
                                val qualityChipLabel = remember(selectedQualityId, qualityOptions, activeResolution) {
                                    val chosen = qualityOptions.firstOrNull { it.id == selectedQualityId }
                                    when {
                                        chosen?.capPreset != null -> chosen.capPreset.shortChipLabel
                                        chosen != null && !chosen.isAuto -> "${chosen.height}p"
                                        activeResolution != null -> activeResolution!!
                                        else -> "Auto"
                                    }
                                }
                                Surface(
                                    onClick = {
                                        trackPickerTab = TrackPickerTab.QUALITY
                                        interactionTick++
                                    },
                                    color = Color(0xFF242424).copy(alpha = 0.88f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("match_player_quality_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.HighQuality,
                                            contentDescription = stringResource(R.string.cd_quality),
                                            tint = if (selectedQualityId != PlayerManager.AUTO_QUALITY_ID) {
                                                BroadcastBrightEmerald
                                            } else {
                                                Color.White
                                            },
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = qualityChipLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFeatureSettings = "tnum",
                                                color = Color.White,
                                                fontSize = 10.sp
                                            )
                                        )
                                    }
                                }

                                // Audio track picker button
                                Surface(
                                    onClick = {
                                        trackPickerTab = TrackPickerTab.AUDIO
                                        interactionTick++
                                    },
                                    color = Color(0xFF242424).copy(alpha = 0.88f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("match_player_audio_button")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Audiotrack,
                                            contentDescription = "Select audio track",
                                            tint = if (selectedAudioId != PlayerManager.AUTO_AUDIO_ID) {
                                                BroadcastBrightEmerald
                                            } else {
                                                Color.White
                                            },
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }

                                // Aspect ratio button
                                Surface(
                                    onClick = {
                                        aspectRatioMode = aspectRatioMode.next()
                                        interactionTick++
                                    },
                                    color = Color(0xFF242424).copy(alpha = 0.88f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("match_player_aspect_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AspectRatio,
                                            contentDescription = stringResource(R.string.cd_aspect_ratio),
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = aspectRatioMode.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFeatureSettings = "tnum",
                                                color = Color.White,
                                                fontSize = 10.sp
                                            )
                                        )
                                    }
                                }

                                // PiP button
                                if (enterPipAction != null) {
                                    Surface(
                                        onClick = { enterPipAction() },
                                        color = Color(0xFF242424).copy(alpha = 0.88f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.testTag("match_player_pip_button")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.PictureInPictureAlt,
                                                contentDescription = "Picture in picture",
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }

                                // Fullscreen toggle button
                                Surface(
                                    onClick = {
                                        isFullscreen = !isFullscreen
                                        interactionTick++
                                    },
                                    color = Color(0xFF242424).copy(alpha = 0.88f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("match_player_fullscreen_button")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isFullscreen) {
                                                Icons.Filled.FullscreenExit
                                            } else {
                                                Icons.Filled.Fullscreen
                                            },
                                            contentDescription = stringResource(R.string.cd_fullscreen),
                                            tint = if (isFullscreen) BroadcastBrightEmerald else Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }
        } else {
            selectedMatch?.let { currentMatch ->
                val isHomeFav = preferences.isFavoriteTeam(currentMatch.homeTeam?.name) ||
                    preferences.isFavoriteTeam(currentMatch.homeTeam?.shortName)
                val isAwayFav = preferences.isFavoriteTeam(currentMatch.awayTeam?.name) ||
                    preferences.isFavoriteTeam(currentMatch.awayTeam?.shortName)
                val isReminded = currentMatch.id in preferences.remindedEventIds
                MatchDetailHeroHeader(
                    event = currentMatch,
                    effectiveStatus = effectiveStatus,
                    zoneId = activeZone,
                    summary = matchSummary,
                    activeChannel = activeChannel,
                    matchedChannelsCount = matchedChannels.size,
                    scheduledChannels = allMatchedChannelsForEvent,
                    isHomeFavorite = isHomeFav,
                    isAwayFavorite = isAwayFav,
                    isReminded = isReminded,
                    onToggleFavoriteTeam = onToggleFavoriteTeam,
                    onToggleReminder = onToggleMatchReminder?.let { toggle -> { toggle(currentMatch) } },
                    onBack = onBack,
                    onOpenChannels = {
                        volumeBarVisible = false
                        sidebarVisible = true
                    },
                    onPlayLiveTv = {
                        val preferredId = playerManager.pickFastestChannelId(matchedChannels, activeChannelId)
                        if (preferredId != null) {
                            activeChannelId = preferredId
                        }
                        playbackStartedByUser = true
                        controlsVisible = true
                        interactionTick++
                    }
                )
            }
        }

        if (!effectiveFullBleed) {
            // ============================================================
            // BOTTOM AREA — SCOREBOARD (DURING VIDEO) + CAPSULE TABS + CONTENT
            // ============================================================
            val isDark = LocalBroadcastPalette.current.isDark
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .arenaBackdrop()
                    .navigationBarsPadding()
            ) {
                // Show compact live scoreboard strip + inline quick-switch stream rail below the video
                if (isVideoStageActive) {
                    selectedMatch?.let { currentMatch ->
                        MatchLiveScoreboardBar(
                            event = currentMatch,
                            zoneId = activeZone,
                            summary = matchSummary
                        )
                        if (matchedChannels.size > 1) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("match_stream_switcher_rail")
                            ) {
                                items(matchedChannels, key = { "inline_ch_${it.id}" }) { ch ->
                                    val isSelected = activeChannel?.id == ch.id
                                    Surface(
                                        onClick = {
                                            isAutoSwitching = false
                                            activeChannelId = ch.id
                                            onChannelSelected(ch.id)
                                            interactionTick++
                                        },
                                        color = if (isSelected) BroadcastEmerald else BroadcastSurface,
                                        shape = CircleShape,
                                        border = BorderStroke(
                                            0.8.dp,
                                            if (isSelected) BroadcastCyan.copy(alpha = 0.8f) else BroadcastHairline
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            ChannelLogoBox(
                                                logoUrl = ch.logoUrl,
                                                channelName = ch.name,
                                                size = 18.dp,
                                                cornerRadius = 4.dp,
                                                isOffline = ch.isOffline
                                            )
                                            Text(
                                                text = ch.name,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                    color = if (isSelected) BroadcastOnAccent else BroadcastTextPrimary
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = BroadcastHairline.copy(alpha = 0.7f), thickness = 0.5.dp)
                    }
                }

                // Separated Rounded Capsule Pills: Stats | Standings | Lineups
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("match_center_split_tabs"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MatchBottomTab.entries.forEach { tab ->
                        val selected = activeBottomTab == tab
                        val interactionSource = remember { MutableInteractionSource() }
                        val tabBg by animateColorAsState(
                            targetValue = if (selected) BroadcastEmerald else BroadcastElevated,
                            animationSpec = tween(180),
                            label = "match_tab_bg_${tab.name}"
                        )
                        val tabTextColor by animateColorAsState(
                            targetValue = if (selected) Color.White else BroadcastTextSecondary,
                            animationSpec = tween(180),
                            label = "match_tab_text_${tab.name}"
                        )
                        Surface(
                            onClick = { activeBottomTab = tab },
                            interactionSource = interactionSource,
                            color = tabBg,
                            shape = RoundedCornerShape(14.dp),
                            border = if (selected) null else BorderStroke(0.75.dp, BroadcastHairline),
                            shadowElevation = if (selected && !isDark) 2.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .tactilePressScale(interactionSource)
                                .testTag(tab.tag)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                        color = tabTextColor
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                AnimatedContent(
                    targetState = activeBottomTab,
                    transitionSpec = {
                        val movingForward = targetState.ordinal >= initialState.ordinal
                        val slideOffset = { fullWidth: Int ->
                            if (movingForward) fullWidth / 10 else -fullWidth / 10
                        }
                        val exitOffset = { fullWidth: Int ->
                            if (movingForward) -fullWidth / 12 else fullWidth / 12
                        }
                        (slideInHorizontally(
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            initialOffsetX = slideOffset
                        ) + fadeIn(animationSpec = tween(180))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(180, easing = FastOutSlowInEasing),
                                targetOffsetX = exitOffset
                            ) + fadeOut(animationSpec = tween(140)))
                    },
                    label = "match_center_tab_content",
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { tab ->
                    val currentMatch = selectedMatch
                    if (currentMatch != null) {
                        when (tab) {
                            MatchBottomTab.STATS -> {
                                MatchStatsAndTimelineContent(
                                    event = currentMatch,
                                    summary = matchSummary,
                                    isLoading = summaryLoading,
                                    onRefreshSummary = { summaryRefreshTick++ },
                                    listState = statsListState,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            MatchBottomTab.STANDINGS -> {
                                MatchStandingsContent(
                                    event = currentMatch,
                                    summary = matchSummary,
                                    isLoading = summaryLoading,
                                    listState = standingsListState,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            MatchBottomTab.LINEUPS -> {
                                MatchLineupsContent(
                                    event = currentMatch,
                                    summary = matchSummary,
                                    isLoading = summaryLoading,
                                    listState = lineupsListState,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Root-level scrim + Channel Sidebar Drawer (works from both Hero Header & Video Player)
    if (sidebarVisible && !isInPip) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { sidebarVisible = false }
                )
        )
    }

    androidx.compose.animation.AnimatedVisibility(
        visible = sidebarVisible && !isInPip,
        enter = slideInHorizontally(
            initialOffsetX = { it },
            animationSpec = tween(220, easing = FastOutSlowInEasing)
        ) + fadeIn(tween(180)),
        exit = slideOutHorizontally(
            targetOffsetX = { it },
            animationSpec = tween(200, easing = FastOutSlowInEasing)
        ) + fadeOut(tween(150)),
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .fillMaxWidth(0.76f)
    ) {
        Surface(
            color = BroadcastSurface,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxSize()
                .testTag("match_channel_sidebar")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (!hasFixedBanner || effectiveFullBleed) {
                            Modifier
                                .statusBarsPadding()
                                .navigationBarsPadding()
                        } else {
                            Modifier
                        }
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Broadcast Channels (${matchedChannels.size})",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = BroadcastEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    IconButton(
                        onClick = { sidebarVisible = false }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close sidebar",
                            tint = BroadcastTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                HorizontalDivider(color = BroadcastHairline, thickness = 0.75.dp)

                if (matchedChannels.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isFetchingTvChannels) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = BroadcastEmerald,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Finding TV channels...",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = BroadcastTextSecondary
                                    ),
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            Text(
                                text = "No channels available",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = BroadcastTextSecondary
                                ),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(matchedChannels, key = { "sb_${it.id}" }) { ch ->
                            val isCurrent = ch.id == activeChannel?.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isCurrent) BroadcastDeepEmerald else BroadcastElevated)
                                    .clickable {
                                        activeChannelId = ch.id
                                        onChannelSelected(ch.id)
                                        playbackStartedByUser = true
                                        sidebarVisible = false
                                        interactionTick++
                                    }
                                    .padding(horizontal = 12.dp, vertical = 11.dp)
                                    .testTag("sidebar_channel_${ch.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ChannelLogoBox(
                                    logoUrl = ch.logoUrl,
                                    channelName = ch.name,
                                    size = 32.dp,
                                    cornerRadius = 8.dp,
                                    isOffline = ch.isOffline
                                )
                                Text(
                                    text = ch.name,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = if (isCurrent) BroadcastEmerald else BroadcastTextPrimary,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isCurrent) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = BroadcastEmerald,
                                        modifier = Modifier.size(18.dp)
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

    val pickerTab = trackPickerTab
    if (canStreamTv && pickerTab != null && !isInPip) {
        StreamTrackPickerSheet(
            initialTab = pickerTab,
            qualityOptions = qualityOptions,
            selectedQualityId = selectedQualityId,
            activeResolution = activeResolution,
            audioOptions = audioOptions,
            selectedAudioId = selectedAudioId,
            onSelectQuality = { playerManager.selectQuality(it) },
            onSelectAudio = { playerManager.selectAudioTrack(it) },
            onDismiss = { trackPickerTab = null }
        )
    }
}

/**
 * Editorial Royal Plum hero header + overlapping white rounded Match Summary card
 * matching the center mockup screen, with an optional "Watch Live TV" pill when feeds exist.
 */
@Composable
private fun MatchDetailHeroHeader(
    event: SportEvent,
    effectiveStatus: EventStatus,
    zoneId: ZoneId,
    summary: MatchSummaryDetails?,
    activeChannel: ChannelEntity?,
    matchedChannelsCount: Int,
    scheduledChannels: List<ChannelEntity>,
    isHomeFavorite: Boolean = false,
    isAwayFavorite: Boolean = false,
    isReminded: Boolean = false,
    onToggleFavoriteTeam: ((String) -> Unit)? = null,
    onToggleReminder: (() -> Unit)? = null,
    onBack: () -> Unit,
    onOpenChannels: () -> Unit,
    onPlayLiveTv: () -> Unit
) {
    val context = LocalContext.current
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onToggleReminder?.invoke()
        }
    }
    val triggerReminderToggle: () -> Unit = {
        val toggle = onToggleReminder
        if (toggle != null) {
            val needsPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            if (needsPerm && !isReminded) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                toggle()
            }
        }
    }
    val isDark = LocalBroadcastPalette.current.isDark
    val home = event.homeTeam
    val away = event.awayTeam
    val homeScore = summary?.liveHomeScore ?: home?.score ?: "0"
    val awayScore = summary?.liveAwayScore ?: away?.score ?: "0"
    val liveDetail = summary?.liveStatusDetail?.takeIf { it.isNotBlank() }
        ?: event.statusDetail.takeIf { it.isNotBlank() }
        ?: if (effectiveStatus == EventStatus.LIVE) "LIVE" else "FT"
    val venue = summary?.venue?.takeIf { it.isNotBlank() }
        ?: event.venue?.takeIf { it.isNotBlank() }
    val roundLabel = event.roundLabel?.takeIf { it.isNotBlank() }
    val kickoffTimeText = remember(event.startTimeUtc, zoneId) {
        SportsDateFilter.formatTime(event.startTimeUtc, zoneId)
    }
    val kickoffDateText = remember(event.startTimeUtc, zoneId) {
        val matchDate = event.startTimeUtc.atZone(zoneId).toLocalDate()
        val today = SportsDateFilter.todayInZone(zoneId)
        when (matchDate) {
            today -> "TODAY"
            today.plusDays(1) -> "TOMORROW"
            today.minusDays(1) -> "YESTERDAY"
            else -> SportsDateFilter.formatCompactDate(matchDate).uppercase(Locale.US)
        }
    }
    val stageTag = when {
        effectiveStatus == EventStatus.LIVE && activeChannel != null -> "live_tv_play_prompt_stage"
        effectiveStatus == EventStatus.FINISHED -> "finished_score_stage"
        else -> "upcoming_countdown_stage"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("match_player_top_area")
    ) {
        // Royal Plum Top Backdrop Band extending under the overlapping white match card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(HeroPlumStart, HeroPlumEnd)
                    ),
                    shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
                )
                .drawBehind {
                    val cx = size.width * 0.85f
                    val cy = size.height * 0.28f
                    drawCircle(
                        color = Color.White.copy(alpha = 0.055f),
                        radius = size.minDimension * 0.62f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 24.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.035f),
                        radius = size.minDimension * 0.92f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 16.dp.toPx())
                    )
                }
                .then(if (!LocalHasFixedTopBanner.current) Modifier.statusBarsPadding() else Modifier)
                .height(116.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("match_player_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = event.competitionName.ifBlank { "Match Center" },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                )
                if (effectiveStatus == EventStatus.LIVE && matchedChannelsCount > 0) {
                    Surface(
                        onClick = onOpenChannels,
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .height(36.dp)
                            .testTag("match_player_channels_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LiveTv,
                                contentDescription = "Select channel",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "$matchedChannelsCount",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }
            }
        }

        // Floating White Summary Card overlapping the Plum Banner
        Surface(
            color = BroadcastSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(0.75.dp, BroadcastHairline),
            shadowElevation = if (isDark) 0.dp else 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!LocalHasFixedTopBanner.current) Modifier.statusBarsPadding() else Modifier)
                .padding(top = 58.dp, start = 16.dp, end = 16.dp, bottom = 4.dp)
                .testTag(stageTag)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!venue.isNullOrBlank()) {
                    Text(
                        text = venue,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = BroadcastTextPrimary
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!roundLabel.isNullOrBlank()) {
                    Text(
                        text = roundLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = BroadcastTextSecondary
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = if (venue.isNullOrBlank()) 0.dp else 2.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (home != null && away != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            TeamCrestImage(
                                logoUrl = home.logoUrl,
                                fallbackName = home.shortName,
                                size = 54.dp
                            )
                            Text(
                                text = home.shortName.ifBlank { home.name },
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BroadcastTextPrimary
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Home",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        color = BroadcastTextTertiary
                                    )
                                )
                                if (onToggleFavoriteTeam != null) {
                                    val favTarget = home.name.ifBlank { home.shortName }
                                    Surface(
                                        onClick = { onToggleFavoriteTeam(favTarget) },
                                        color = if (isHomeFavorite) BroadcastAmber.copy(alpha = 0.16f) else Color.Transparent,
                                        shape = CircleShape,
                                        modifier = Modifier.testTag("fav_home_team_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isHomeFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                            contentDescription = stringResource(R.string.cd_favorite_club, favTarget),
                                            tint = if (isHomeFavorite) BroadcastAmber else BroadcastTextTertiary,
                                            modifier = Modifier.padding(4.dp).size(15.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            if (effectiveStatus == EventStatus.LIVE || effectiveStatus == EventStatus.FINISHED) {
                                Text(
                                    text = "$homeScore : $awayScore",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                        color = BroadcastTextPrimary
                                    ),
                                    maxLines = 1
                                )
                                Surface(
                                    color = Color.Transparent,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        width = 1.2.dp,
                                        color = if (effectiveStatus == EventStatus.LIVE) BroadcastEmerald else BroadcastHairline
                                    )
                                ) {
                                    Text(
                                        text = liveDetail.uppercase(Locale.US),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                            color = if (effectiveStatus == EventStatus.LIVE) BroadcastEmerald else BroadcastTextSecondary
                                        ),
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = kickoffTimeText,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                        color = BroadcastAmber
                                    ),
                                    maxLines = 1
                                )
                                Surface(
                                    color = BroadcastElevated,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = kickoffDateText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                            color = BroadcastTextSecondary
                                        ),
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            TeamCrestImage(
                                logoUrl = away.logoUrl,
                                fallbackName = away.shortName,
                                size = 54.dp
                            )
                            Text(
                                text = away.shortName.ifBlank { away.name },
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BroadcastTextPrimary
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Away",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        color = BroadcastTextTertiary
                                    )
                                )
                                if (onToggleFavoriteTeam != null) {
                                    val favTarget = away.name.ifBlank { away.shortName }
                                    Surface(
                                        onClick = { onToggleFavoriteTeam(favTarget) },
                                        color = if (isAwayFavorite) BroadcastAmber.copy(alpha = 0.16f) else Color.Transparent,
                                        shape = CircleShape,
                                        modifier = Modifier.testTag("fav_away_team_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isAwayFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                            contentDescription = stringResource(R.string.cd_favorite_club, favTarget),
                                            tint = if (isAwayFavorite) BroadcastAmber else BroadcastTextTertiary,
                                            modifier = Modifier.padding(4.dp).size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (effectiveStatus == EventStatus.LIVE && activeChannel != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val playInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onPlayLiveTv,
                            interactionSource = playInteraction,
                            color = BroadcastEmerald,
                            shape = RoundedCornerShape(22.dp),
                            shadowElevation = if (isDark) 0.dp else 3.dp,
                            modifier = Modifier
                                .height(44.dp)
                                .tactilePressScale(playInteraction)
                                .testTag("match_player_start_play_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PulsingLiveDot(size = 7.dp, color = Color.White)
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Watch Live TV",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Watch Live TV · ${activeChannel.name}",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else if (effectiveStatus == EventStatus.UPCOMING && (scheduledChannels.isNotEmpty() || onToggleReminder != null)) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (scheduledChannels.isNotEmpty()) {
                            val previewLabel = remember(scheduledChannels) {
                                val names = scheduledChannels.take(2).joinToString(" · ") { it.name }
                                val extra = if (scheduledChannels.size > 2) " +${scheduledChannels.size - 2}" else ""
                                "${scheduledChannels.size} TV: $names$extra"
                            }
                            Surface(
                                color = BroadcastElevated,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LiveTv,
                                        contentDescription = null,
                                        tint = BroadcastEmerald,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = previewLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = BroadcastTextSecondary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (onToggleReminder != null) {
                            Surface(
                                onClick = triggerReminderToggle,
                                color = if (isReminded) BroadcastDeepEmerald else BroadcastElevated,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    0.75.dp,
                                    if (isReminded) BroadcastEmerald else BroadcastHairline
                                ),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("match_reminder_toggle_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isReminded) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
                                        contentDescription = stringResource(R.string.cd_toggle_match_reminder),
                                        tint = if (isReminded) BroadcastEmerald else BroadcastTextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(
                                            if (isReminded) R.string.match_reminder_set else R.string.match_remind_me
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isReminded) BroadcastEmerald else BroadcastTextPrimary
                                        ),
                                        maxLines = 1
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


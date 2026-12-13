package com.example.player

import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.components.ChannelLogoBox
import com.example.ui.components.LocalHasFixedTopBanner
import com.example.ui.live.ChannelMatcher
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastObsidian
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.arenaBackdrop
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient

@OptIn(UnstableApi::class)
@Composable
fun ChannelStreamPlayerScreen(
    initialChannelId: String,
    allChannels: List<ChannelEntity>,
    epgIndex: EpgIndex,
    preferences: AppPreferences,
    httpClient: OkHttpClient,
    onBack: () -> Unit,
    onChannelReady: (String) -> Unit,
    onChannelSelected: (String) -> Unit,
    onChannelFailed: (String) -> Unit,
    onToggleFavoriteChannel: (ChannelEntity) -> Unit,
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
    val hasFixedBanner = LocalHasFixedTopBanner.current

    var activeChannelId by remember(initialChannelId) { mutableStateOf(initialChannelId) }
    val activeChannel = remember(allChannels, activeChannelId) {
        allChannels.firstOrNull { it.id == activeChannelId } ?: allChannels.firstOrNull()
    }

    val relatedQueue = remember(allChannels, activeChannel?.groupTitle) {
        val group = activeChannel?.groupTitle
        allChannels.sortedWith(
            compareByDescending<ChannelEntity> { !group.isNullOrBlank() && it.groupTitle.equals(group, ignoreCase = true) }
                .thenByDescending { it.isFavorite }
                .thenBy { it.isOffline }
                .thenBy { it.sortOrder }
        )
    }

    val activeIndex = remember(relatedQueue, activeChannel?.id) {
        relatedQueue.indexOfFirst { it.id == activeChannel?.id }.coerceAtLeast(0)
    }
    val activeNormalizedName = remember(activeChannel?.name) {
        activeChannel?.name?.let(ChannelMatcher::normalizeChannelName).orEmpty()
    }

    var isLocked by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var sidebarVisible by remember { mutableStateOf(false) }
    var volumeBarVisible by remember { mutableStateOf(false) }
    var trackPickerTab by remember { mutableStateOf<TrackPickerTab?>(null) }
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

    val triedChannelIds = remember { mutableStateListOf<String>() }
    var autoRetryCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(playbackState, activeChannel) {
        val playing = activeChannel != null &&
            playbackState is PlaybackUiState.Playing &&
            !(playbackState as PlaybackUiState.Playing).isPaused
        setPipPlaybackActive(playing)
        val ch = activeChannel
        if (ch != null && (playbackState is PlaybackUiState.Playing || playbackState is PlaybackUiState.Loading || playbackState is PlaybackUiState.Buffering)) {
            onMiniPlayerSessionUpdate?.invoke(
                MiniPlayerSession(
                    channelId = ch.id,
                    eventId = null,
                    title = ch.name,
                    subtitle = ch.groupTitle.ifBlank { "Live TV" },
                    logoUrl = ch.logoUrl,
                    isLive = true
                )
            )
        }
    }
    DisposableEffect(Unit) {
        onDispose { setPipPlaybackActive(false) }
    }

    LaunchedEffect(activeChannel?.id) {
        autoRetryCount = 0
        val ch = activeChannel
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

    LaunchedEffect(playbackState, activeChannel?.id, relatedQueue.size, activeNormalizedName) {
        when (val state = playbackState) {
            is PlaybackUiState.Playing -> autoRetryCount = 0
            is PlaybackUiState.Error -> {
                val sameNameAlternates = if (activeNormalizedName.isNotBlank()) {
                    relatedQueue.filter { candidate ->
                        ChannelMatcher.normalizeChannelName(candidate.name) == activeNormalizedName
                    }
                } else emptyList()
                val nextAlternate = playerManager.pickNextBackupChannel(sameNameAlternates, triedChannelIds)
                when (
                    val decision = decideAutoRecovery(
                        error = state,
                        autoRetryCount = autoRetryCount,
                        triedCount = triedChannelIds.size,
                        hasNextBackup = nextAlternate != null
                    )
                ) {
                    is AutoRecoveryDecision.RetryCurrent -> {
                        delay(decision.delayMs)
                        autoRetryCount++
                        playerManager.retry(preferences.dataSaverEnabled)
                    }
                    is AutoRecoveryDecision.SwitchToBackup -> {
                        val target = nextAlternate ?: return@LaunchedEffect
                        delay(decision.delayMs)
                        activeChannelId = target.id
                    }
                    AutoRecoveryDecision.None -> Unit
                }
            }
            else -> Unit
        }
    }

    ObserveNetworkRestored {
        val err = playbackState as? PlaybackUiState.Error
        if (activeChannel != null && err != null) {
            autoRetryCount = 0
            playerManager.retry(preferences.dataSaverEnabled)
        }
    }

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

    DisposableEffect(lifecycleOwner, isInPip, preferences.dataSaverEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!isInPip) playerManager.stopForBackground()
                }
                Lifecycle.Event.ON_START -> {
                    if (!isInPip) playerManager.resumeFromBackground(preferences.dataSaverEnabled)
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

    val resizeMode = when (aspectRatioMode) {
        AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        AspectRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        AspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }
    val effectiveFullBleed = isFullscreen || isInPip

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BroadcastObsidian)
            .testTag("channel_stream_player_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!effectiveFullBleed && !hasFixedBanner) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .statusBarsPadding()
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (effectiveFullBleed) Modifier.weight(1f)
                        else Modifier.aspectRatio(16f / 9f)
                    )
                    .background(Color.Black)
                    .onSizeChanged { size ->
                        viewportWidthPx = size.width.toFloat().coerceAtLeast(1f)
                        viewportHeightPx = size.height.toFloat().coerceAtLeast(1f)
                    }
                    .pointerInput(isLocked, sidebarVisible) {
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
                                if (!isLocked && !sidebarVisible) {
                                    playerManager.togglePlayPause()
                                    controlsVisible = true
                                    interactionTick++
                                }
                            }
                        )
                    }
                    .playerVerticalGestures(
                        enabled = preferences.playerGesturesEnabled && !isLocked && !sidebarVisible && !isInPip,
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
            ) {
                DualEngineVideoSurface(
                    playerManager = playerManager,
                    resizeMode = resizeMode,
                    aspectRatioMode = aspectRatioMode,
                    modifier = Modifier.fillMaxSize()
                )

                if (!isInPip) {
                    PlayerGestureHud(
                        gestureHudType = gestureHudType,
                        gestureHudValue = gestureHudValue,
                        modifier = Modifier.align(Alignment.Center)
                    )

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
                            val sameNameAlternates = if (activeNormalizedName.isNotBlank()) {
                                relatedQueue.filter { candidate ->
                                    ChannelMatcher.normalizeChannelName(candidate.name) == activeNormalizedName
                                }
                            } else emptyList()
                            val nextAlternate = playerManager.pickNextBackupChannel(sameNameAlternates, triedChannelIds)
                            val recoveryDecision = decideAutoRecovery(
                                error = err,
                                autoRetryCount = autoRetryCount,
                                triedCount = triedChannelIds.size,
                                hasNextBackup = nextAlternate != null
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
                                canGoNext = relatedQueue.size > 1 && !isLocked,
                                onRetry = {
                                    autoRetryCount = 0
                                    playerManager.retry(preferences.dataSaverEnabled)
                                    interactionTick++
                                },
                                onNext = {
                                    if (relatedQueue.isNotEmpty()) {
                                        val nextIdx = (activeIndex + 1) % relatedQueue.size
                                        activeChannelId = relatedQueue[nextIdx].id
                                    }
                                    interactionTick++
                                },
                                retryTestTag = "channel_player_retry_button",
                                nextTestTag = "channel_player_next_error_button"
                            )
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = !isInPip && controlsVisible && !sidebarVisible,
                    enter = fadeIn(tween(180, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(200, easing = FastOutSlowInEasing)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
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
                                    modifier = Modifier.testTag("channel_player_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back),
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeChannel?.name ?: stringResource(R.string.channels_title),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    activeChannel?.groupTitle?.takeIf { it.isNotBlank() }?.let { group ->
                                        Text(
                                            text = group,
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
                                if (relatedQueue.size > 1) {
                                    Surface(
                                        onClick = {
                                            val nextIdx = (activeIndex + 1) % relatedQueue.size
                                            activeChannelId = relatedQueue[nextIdx].id
                                            interactionTick++
                                        },
                                        color = Color(0xFF242424).copy(alpha = 0.85f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .testTag("channel_player_next_stream_button")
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
                                activeChannel?.let { ch ->
                                    IconButton(
                                        onClick = { onToggleFavoriteChannel(ch) },
                                        modifier = Modifier.testTag("channel_player_favorite_button")
                                    ) {
                                        Icon(
                                            imageVector = if (ch.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                            contentDescription = stringResource(R.string.cd_favorite_channel),
                                            tint = if (ch.isFavorite) BroadcastAmber else Color.White,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                Surface(
                                    onClick = {
                                        volumeBarVisible = false
                                        sidebarVisible = true
                                    },
                                    color = BroadcastDeepEmerald.copy(alpha = 0.92f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("channel_player_sidebar_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.LiveTv,
                                            contentDescription = stringResource(R.string.cd_channel_list),
                                            tint = BroadcastBrightEmerald,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "${relatedQueue.size}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFeatureSettings = "tnum",
                                                color = BroadcastBrightEmerald,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }

                            IconButton(
                                onClick = {
                                    isLocked = !isLocked
                                    if (isLocked) {
                                        sidebarVisible = false
                                        volumeBarVisible = false
                                    }
                                    interactionTick++
                                },
                                modifier = Modifier.testTag("channel_player_lock_button")
                            ) {
                                Icon(
                                    imageVector = if (isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                    contentDescription = if (isLocked) "Unlock controls" else "Lock controls",
                                    tint = if (isLocked) BroadcastBrightEmerald else Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        if (!isLocked && playbackState is PlaybackUiState.Playing) {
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

                        if (!isLocked) {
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
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (volumeFraction <= 0.01f) {
                                                Icons.AutoMirrored.Filled.VolumeOff
                                            } else {
                                                Icons.AutoMirrored.Filled.VolumeUp
                                            },
                                            contentDescription = "Volume",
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
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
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
                                        modifier = Modifier.testTag("channel_player_quality_button")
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
                                                } else Color.White,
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

                                    Surface(
                                        onClick = {
                                            trackPickerTab = TrackPickerTab.AUDIO
                                            interactionTick++
                                        },
                                        color = Color(0xFF242424).copy(alpha = 0.88f),
                                        shape = RoundedCornerShape(8.dp)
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
                                                } else Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = {
                                            aspectRatioMode = aspectRatioMode.next()
                                            interactionTick++
                                        },
                                        color = Color(0xFF242424).copy(alpha = 0.88f),
                                        shape = RoundedCornerShape(8.dp)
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

                                    if (enterPipAction != null) {
                                        Surface(
                                            onClick = { enterPipAction() },
                                            color = Color(0xFF242424).copy(alpha = 0.88f),
                                            shape = RoundedCornerShape(8.dp)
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

                                    Surface(
                                        onClick = {
                                            isFullscreen = !isFullscreen
                                            interactionTick++
                                        },
                                        color = Color(0xFF242424).copy(alpha = 0.88f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.testTag("channel_player_fullscreen_button")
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

            if (!effectiveFullBleed) {
                // Below video stage: current programme + quick channel switcher list
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .arenaBackdrop()
                        .navigationBarsPadding()
                ) {
                    activeChannel?.let { ch ->
                        val nowProgram = remember(ch.id, epgIndex) {
                            epgIndex.currentProgrammeForChannel(ch.tvgId, ch.name)
                        }
                        Surface(
                            color = BroadcastSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ChannelLogoBox(
                                    logoUrl = ch.logoUrl,
                                    channelName = ch.name,
                                    size = 42.dp,
                                    cornerRadius = 10.dp,
                                    isOffline = ch.isOffline
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ch.name,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = BroadcastTextPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = nowProgram?.title ?: ch.groupTitle.ifBlank { stringResource(R.string.channels_title) }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = BroadcastTextSecondary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleFavoriteChannel(ch) }
                                ) {
                                    Icon(
                                        imageVector = if (ch.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                        contentDescription = stringResource(R.string.cd_favorite_channel),
                                        tint = if (ch.isFavorite) BroadcastAmber else BroadcastTextTertiary
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = BroadcastHairline, thickness = 0.75.dp)
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(relatedQueue, key = { "rel_${it.id}" }) { ch ->
                            val isCurrent = ch.id == activeChannel?.id
                            Surface(
                                color = if (isCurrent) BroadcastDeepEmerald else BroadcastSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    0.75.dp,
                                    if (isCurrent) BroadcastEmerald else BroadcastHairline
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { activeChannelId = ch.id }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ChannelLogoBox(
                                        logoUrl = ch.logoUrl,
                                        channelName = ch.name,
                                        size = 34.dp,
                                        cornerRadius = 8.dp,
                                        isOffline = ch.isOffline
                                    )
                                    Text(
                                        text = ch.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isCurrent) BroadcastEmerald else BroadcastTextPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (ch.isFavorite) {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = null,
                                            tint = BroadcastAmber,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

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

        AnimatedVisibility(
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
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (!hasFixedBanner || effectiveFullBleed) {
                                Modifier.statusBarsPadding().navigationBarsPadding()
                            } else Modifier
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
                            text = "${stringResource(R.string.channels_title)} (${relatedQueue.size})",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = BroadcastEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        IconButton(onClick = { sidebarVisible = false }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_close),
                                tint = BroadcastTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = BroadcastHairline, thickness = 0.75.dp)
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(relatedQueue, key = { "csb_${it.id}" }) { ch ->
                            val isCurrent = ch.id == activeChannel?.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isCurrent) BroadcastDeepEmerald else BroadcastElevated)
                                    .clickable {
                                        activeChannelId = ch.id
                                        sidebarVisible = false
                                        interactionTick++
                                    }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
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

    val pickerTab = trackPickerTab
    if (pickerTab != null && !isInPip) {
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

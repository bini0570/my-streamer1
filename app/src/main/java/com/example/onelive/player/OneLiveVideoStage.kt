package com.example.onelive.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.WindowInsetsController
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.onelive.data.ChannelEntity
import com.example.onelive.ui.components.ChannelLogo
import com.example.onelive.ui.components.LivePulseDot
import com.example.onelive.ui.theme.AmberGold
import com.example.onelive.ui.theme.CharcoalPanel
import com.example.onelive.ui.theme.CharcoalStage
import com.example.onelive.ui.theme.EmeraldLive
import com.example.onelive.ui.theme.VermilionRed
import kotlinx.coroutines.delay
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * Single persistent top theater surface that transitions seamlessly between
 * docked 16:9 inline playback and edge-to-edge fullscreen without reloading video.
 */
@Composable
fun OneLiveVideoStage(
    playerEngine: OneLivePlayerEngine,
    channels: List<ChannelEntity>,
    isFullscreen: Boolean,
    isInPipMode: Boolean,
    onToggleFullscreen: (Boolean) -> Unit,
    onSelectChannel: (ChannelEntity) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    val activeChannel by playerEngine.activeChannel.collectAsState()
    val subtitle by playerEngine.activeSubtitle.collectAsState()
    val playerState by playerEngine.state.collectAsState()
    val activeEngine by playerEngine.activeEngine.collectAsState()
    val aspectMode by playerEngine.aspectMode.collectAsState()

    var showControls by remember { mutableStateOf(true) }
    var showRightZapper by remember { mutableStateOf(false) }
    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var gestureIsVolume by remember { mutableStateOf(true) }
    var brightnessLevel by remember { mutableFloatStateOf(0.55f) }

    LaunchedEffect(showControls, playerState, isFullscreen) {
        if (showControls && playerState is PlayerUiState.Playing && !showRightZapper) {
            delay(3_600L)
            showControls = false
        }
    }

    LaunchedEffect(gestureHudLabel) {
        if (gestureHudLabel != null) {
            delay(1_100L)
            gestureHudLabel = null
        }
    }

    DisposableEffect(isFullscreen) {
        if (activity != null) {
            activity.requestedOrientation = if (isFullscreen) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                activity.window.insetsController?.let { ctrl ->
                    if (isFullscreen) {
                        ctrl.hide(WindowInsetsCompat.Type.systemBars())
                        ctrl.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    } else {
                        ctrl.show(WindowInsetsCompat.Type.systemBars())
                    }
                }
            }
        }
        onDispose {
            if (isFullscreen) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    if (activeChannel == null) return

    Box(
        modifier = modifier
            .then(
                if (isFullscreen || isInPipMode) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .height(216.dp)
                }
            )
            .background(CharcoalStage)
            .pointerInput(isFullscreen, isInPipMode) {
                if (!isFullscreen || isInPipMode) return@pointerInput
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    val onRightSide = change.position.x > size.width * 0.5f
                    val delta = -dragAmount / 480f
                    if (onRightSide && audioManager != null) {
                        gestureIsVolume = true
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        val step = if (dragAmount < -18f) 1 else if (dragAmount > 18f) -1 else 0
                        if (step != 0) {
                            val next = (cur + step).coerceIn(0, maxVol)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                            val pct = (next * 100) / maxVol
                            gestureHudLabel = "$pct%"
                        }
                    } else if (activity != null) {
                        gestureIsVolume = false
                        brightnessLevel = (brightnessLevel + delta).coerceIn(0.05f, 1f)
                        val lp = activity.window.attributes
                        lp.screenBrightness = brightnessLevel
                        activity.window.attributes = lp
                        gestureHudLabel = "${(brightnessLevel * 100).toInt()}%"
                    }
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (!isInPipMode) showControls = !showControls
            }
            .testTag("onelive_video_stage")
    ) {
        // Persistent Media3 Texture Surface
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.view_exo_surface, null, false) as PlayerView).also {
                    it.player = playerEngine.exoPlayer
                }
            },
            update = { view ->
                view.visibility = if (activeEngine == VideoEngine.EXO) View.VISIBLE else View.GONE
                view.resizeMode = when (aspectMode) {
                    AspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    AspectMode.RATIO_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                }
                if (view.player !== playerEngine.exoPlayer) {
                    view.player = playerEngine.exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Persistent LibVLC Surface
        AndroidView(
            factory = { ctx ->
                VLCVideoLayout(ctx).also { playerEngine.attachVlcLayout(it) }
            },
            update = { layout ->
                playerEngine.attachVlcLayout(layout)
                layout.visibility = if (activeEngine == VideoEngine.VLC) View.VISIBLE else View.GONE
            },
            modifier = Modifier.fillMaxSize()
        )

        // Buffering or Error Indicator
        when (val st = playerState) {
            is PlayerUiState.Buffering -> {
                CircularProgressIndicator(
                    color = VermilionRed,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier
                        .size(34.dp)
                        .align(Alignment.Center)
                )
            }
            is PlayerUiState.Error -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 20.dp)
                ) {
                    Text(
                        text = st.message,
                        style = MaterialTheme.typography.bodySmall.copy(color = Color.White),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (st.isWebFeed) {
                            Button(
                                onClick = {
                                    activeChannel?.let { ch ->
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(ch.streamUrl))
                                            )
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = VermilionRed),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Open Web Feed", style = MaterialTheme.typography.labelMedium)
                            }
                        } else {
                            Button(
                                onClick = { playerEngine.retry() },
                                colors = ButtonDefaults.buttonColors(containerColor = VermilionRed),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retry", style = MaterialTheme.typography.labelMedium)
                            }
                            Button(
                                onClick = { playerEngine.switchEngine() },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (activeEngine == VideoEngine.EXO) "Try VLC" else "Try EXO",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
            else -> Unit
        }

        // Brightness / Volume Gesture Pill in Fullscreen
        val hudTxt = gestureHudLabel
        if (hudTxt != null) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = CircleShape,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = if (gestureIsVolume) Icons.Filled.VolumeUp else Icons.Filled.BrightnessHigh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(hudTxt, style = MaterialTheme.typography.labelLarge.copy(color = Color.White))
                }
            }
        }

        // Corner Minimal HUD (Clean & borderless, fades cleanly)
        AnimatedVisibility(
            visible = showControls && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            val ch = activeChannel
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.68f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.68f)
                            )
                        )
                    )
                    .then(if (isFullscreen) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                // Top Left: Channel Badge
                if (ch != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth(0.68f)
                    ) {
                        Surface(
                            color = VermilionRed,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                LivePulseDot(size = 5.dp, color = Color.White)
                                Text(
                                    text = "LIVE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                )
                            }
                        }
                        Column {
                            Text(
                                text = ch.name,
                                style = MaterialTheme.typography.labelLarge.copy(color = Color.White),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall.copy(color = Color.White.copy(alpha = 0.78f)),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Top Right: Engine Switch + Close
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Surface(
                        onClick = { playerEngine.switchEngine() },
                        color = if (activeEngine == VideoEngine.VLC) EmeraldLive else Color.White.copy(alpha = 0.18f),
                        shape = CircleShape,
                        modifier = Modifier.testTag("player_engine_toggle")
                    ) {
                        Text(
                            text = if (activeEngine == VideoEngine.VLC) "VLC" else "EXO",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }

                    if (ch != null) {
                        IconButton(onClick = { onToggleFavorite(ch) }, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = if (ch.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                contentDescription = "Favorite",
                                tint = if (ch.isFavorite) AmberGold else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            if (isFullscreen) {
                                onToggleFullscreen(false)
                            } else {
                                playerEngine.stopPlayback()
                            }
                        },
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("player_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Bottom Left: Play / Pause + Aspect
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.align(Alignment.BottomStart)
                ) {
                    val paused = (playerState as? PlayerUiState.Playing)?.isPaused == true
                    Surface(
                        onClick = { playerEngine.togglePlayPause() },
                        color = Color.White.copy(alpha = 0.20f),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("player_play_pause_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = "Play/Pause",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Surface(
                        onClick = { playerEngine.cycleAspectMode() },
                        color = Color.White.copy(alpha = 0.16f),
                        shape = CircleShape
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Icon(Icons.Filled.AspectRatio, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text(aspectMode.label, style = MaterialTheme.typography.labelSmall.copy(color = Color.White))
                        }
                    }
                }

                // Bottom Right: Channel Zapper (in fullscreen) + PiP + Fullscreen Toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.align(Alignment.BottomEnd)
                ) {
                    if (isFullscreen) {
                        Surface(
                            onClick = { showRightZapper = !showRightZapper },
                            color = Color.White.copy(alpha = 0.20f),
                            shape = CircleShape,
                            modifier = Modifier.testTag("player_zapper_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Text("Zapper", style = MaterialTheme.typography.labelSmall.copy(color = Color.White))
                            }
                        }
                    }
                    IconButton(onClick = onEnterPip, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { onToggleFullscreen(!isFullscreen) },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("player_fullscreen_btn")
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = "Fullscreen",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Right-Edge Slide-In Vertical Channel Zapper Drawer (Fullscreen)
        AnimatedVisibility(
            visible = isFullscreen && showRightZapper && !isInPipMode,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(260.dp)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CharcoalPanel.copy(alpha = 0.94f))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .testTag("right_zapper_drawer")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Quick Zapper",
                        style = MaterialTheme.typography.titleMedium.copy(color = Color.White)
                    )
                    IconButton(onClick = { showRightZapper = false }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
                    items(channels.take(150), key = { it.id }) { item ->
                        val active = item.id == activeChannel?.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (active) VermilionRed.copy(alpha = 0.25f) else Color.Transparent)
                                .clickable {
                                    onSelectChannel(item)
                                    showRightZapper = false
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ChannelLogo(logoUrl = item.logoUrl, name = item.name, size = 28.dp, cornerRadius = 6.dp)
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = Color.White,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                ),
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

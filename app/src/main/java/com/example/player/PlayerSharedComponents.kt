package com.example.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.view.LayoutInflater
import android.view.View
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.preferences.AspectRatioMode
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHighlight
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import org.videolan.libvlc.util.VLCVideoLayout

val LocalIsInPipMode = compositionLocalOf { false }
val LocalEnterPipAction = compositionLocalOf<(() -> Unit)?> { null }
val LocalSetPipPlaybackActive = compositionLocalOf<(Boolean) -> Unit> { {} }

enum class GestureHudType { VOLUME, BRIGHTNESS }

fun Modifier.playerVerticalGestures(
    enabled: Boolean,
    viewportWidthProvider: () -> Float,
    viewportHeightProvider: () -> Float,
    activity: Activity?,
    audioManager: AudioManager?,
    onHudUpdate: (GestureHudType?, Float) -> Unit
): Modifier = pointerInput(enabled, activity, audioManager) {
    if (!enabled) return@pointerInput
    var activeType: GestureHudType? = null
    var level = 0.5f
    detectVerticalDragGestures(
        onDragStart = { offset ->
            val width = viewportWidthProvider().coerceAtLeast(1f)
            val isLeft = offset.x < width / 2f
            activeType = if (isLeft) GestureHudType.BRIGHTNESS else GestureHudType.VOLUME
            level = if (isLeft) {
                val current = activity?.window?.attributes?.screenBrightness ?: -1f
                if (current in 0f..1f) current else 0.5f
            } else {
                val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    ?.coerceAtLeast(1) ?: 15
                val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 7
                curVol.toFloat() / maxVol.toFloat()
            }
            onHudUpdate(activeType, level)
        },
        onVerticalDrag = { _, dragAmount ->
            val height = viewportHeightProvider().coerceAtLeast(1f)
            val delta = -dragAmount / (height * 0.65f)
            level = (level + delta).coerceIn(0f, 1f)
            onHudUpdate(activeType, level)
            when (activeType) {
                GestureHudType.BRIGHTNESS -> {
                    activity?.window?.let { win ->
                        val lp = win.attributes
                        lp.screenBrightness = level.coerceIn(0.02f, 1f)
                        win.attributes = lp
                    }
                }
                GestureHudType.VOLUME -> {
                    audioManager?.let { am ->
                        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        val target = (level * maxVol).toInt().coerceIn(0, maxVol)
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                    }
                }
                null -> Unit
            }
        },
        onDragEnd = {
            onHudUpdate(null, level)
            activeType = null
        },
        onDragCancel = {
            onHudUpdate(null, level)
            activeType = null
        }
    )
}

@Composable
fun PlayerGestureHud(
    gestureHudType: GestureHudType?,
    gestureHudValue: Float,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = gestureHudType != null,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(180)),
        modifier = modifier
    ) {
        Surface(
            color = BroadcastSurface.copy(alpha = 0.92f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.width(172.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (gestureHudType == GestureHudType.BRIGHTNESS) {
                        Icons.Filled.Brightness6
                    } else {
                        Icons.AutoMirrored.Filled.VolumeUp
                    },
                    contentDescription = null,
                    tint = BroadcastBrightEmerald,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "${(gestureHudValue * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFeatureSettings = "tnum",
                        color = BroadcastTextPrimary
                    )
                )
                LinearProgressIndicator(
                    progress = { gestureHudValue },
                    color = BroadcastEmerald,
                    trackColor = BroadcastHighlight,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }
        }
    }
}

internal fun Context.findHostActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

internal fun setSystemBarsVisible(activity: Activity, visible: Boolean) {
    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
    controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (visible) {
        controller.show(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

/**
 * Dual-engine video surface hosting Media3 [PlayerView] (`exo_player_view`) and LibVLC's
 * [VLCVideoLayout] (`vlc_video_layout`) inside a single container so engine failover stays
 * seamless without recreating Android surface hierarchies.
 */
@OptIn(UnstableApi::class)
@Composable
fun DualEngineVideoSurface(
    playerManager: PlayerManager,
    resizeMode: Int,
    aspectRatioMode: AspectRatioMode,
    modifier: Modifier = Modifier
) {
    val activeEngine by playerManager.activeEngine.collectAsState()

    LaunchedEffect(aspectRatioMode) {
        playerManager.setAspectRatioMode(aspectRatioMode)
    }

    DisposableEffect(playerManager) {
        onDispose {
            playerManager.detachVlcViews()
        }
    }

    AndroidView(
        factory = { ctx ->
            LayoutInflater.from(ctx).inflate(R.layout.view_texture_player, null).apply {
                findViewById<PlayerView>(R.id.exo_player_view)?.apply {
                    player = playerManager.exoPlayer
                    useController = false
                    this.resizeMode = resizeMode
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    visibility = if (activeEngine == PlaybackEngine.EXO_PLAYER) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
                }
                findViewById<VLCVideoLayout>(R.id.vlc_video_layout)?.apply {
                    visibility = if (activeEngine == PlaybackEngine.LIB_VLC) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
                    playerManager.attachVideoViews(this)
                }
            }
        },
        update = { root ->
            val exoView = root.findViewById<PlayerView>(R.id.exo_player_view)
            val vlcLayout = root.findViewById<VLCVideoLayout>(R.id.vlc_video_layout)
            exoView?.apply {
                this.resizeMode = resizeMode
                visibility = if (activeEngine == PlaybackEngine.EXO_PLAYER) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
            }
            vlcLayout?.apply {
                visibility = if (activeEngine == PlaybackEngine.LIB_VLC) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
                playerManager.attachVideoViews(this)
            }
        },
        modifier = modifier
    )
}

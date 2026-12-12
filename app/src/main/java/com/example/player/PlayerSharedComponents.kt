package com.example.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHighlight
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary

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

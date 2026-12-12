package com.example.ui.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background

/**
 * Atmospheric Mossy Hollow backdrop with subtle olive top luminance
 * and gentle lower-right sage depth wash.
 */
fun Modifier.arenaBackdrop(): Modifier = composed {
    val base = LocalBroadcastPalette.current.obsidian
    this.drawBehind {
        drawRect(color = base)
    }
}

/**
 * Dual-edge specular glass border: crisp luminous top rim fading gracefully down the sides.
 */
@Composable
fun glassSpecularBorder(
    accentColor: Color? = null,
    width: Dp = 0.85.dp
): BorderStroke {
    val palette = LocalBroadcastPalette.current
    val topColor = accentColor?.copy(alpha = if (palette.isDark) 0.52f else 0.32f)
        ?: palette.specularTop
    val midColor = accentColor?.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
        ?: palette.hairline.copy(alpha = if (palette.isDark) 0.72f else 0.90f)
    val bottomColor = palette.specularBottom
    return BorderStroke(
        width = width,
        brush = Brush.verticalGradient(
            colors = listOf(topColor, midColor, bottomColor)
        )
    )
}

/**
 * Tactile vertical glass fill brush with subtle top-edge sheen.
 */
@Composable
fun glassSurfaceBrush(
    accentTint: Color? = null
): Brush {
    val palette = LocalBroadcastPalette.current
    val top = if (accentTint != null) {
        accentTint.copy(alpha = if (palette.isDark) 0.18f else 0.06f)
    } else {
        palette.glassTop
    }
    return Brush.verticalGradient(
        colors = listOf(top, palette.surface)
    )
}

/**
 * Premium tinted header wash for cards and accordions.
 */
@Composable
fun glassHeaderBrush(
    accentColor: Color? = null
): Brush {
    val palette = LocalBroadcastPalette.current
    val start = accentColor?.copy(alpha = if (palette.isDark) 0.22f else 0.09f)
        ?: palette.elevated
    val end = palette.elevated.copy(alpha = if (palette.isDark) 0.72f else 0.75f)
    return Brush.horizontalGradient(colors = listOf(start, end))
}

/**
 * Reusable surface card with specular rim, soft elevation, and optional accent tint.
 */
@Composable
fun PremiumGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    accentColor: Color? = null,
    borderWidth: Dp = 0.85.dp,
    tonalElevation: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalBroadcastPalette.current
    val shadowElev = if (palette.isDark) 0.dp else 2.dp
    Surface(
        color = palette.surface,
        shape = shape,
        border = glassSpecularBorder(accentColor = accentColor, width = borderWidth),
        shadowElevation = shadowElev,
        tonalElevation = tonalElevation,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(glassSurfaceBrush(accentTint = accentTint(accentColor))),
            content = content
        )
    }
}

private fun accentTint(accentColor: Color?): Color? = accentColor

/**
 * Tactile spring-physics press compression for buttons, pills, and interactive cards.
 */
fun Modifier.tactilePressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.965f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "tactile_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Slot-machine / odometer rolling score transition when a live match score updates.
 */
@Composable
fun OdometerScoreText(
    score: String,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = score,
        transitionSpec = {
            (slideInVertically(tween(240)) { -it / 2 } + fadeIn(tween(200))) togetherWith
                (slideOutVertically(tween(200)) { it / 2 } + fadeOut(tween(150)))
        },
        label = "odometer_score",
        modifier = modifier
    ) { target ->
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = target,
                style = style,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

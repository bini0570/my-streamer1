package com.example.onelive.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.onelive.ui.theme.CharcoalPanel
import com.example.onelive.ui.theme.CharcoalStage
import com.example.onelive.ui.theme.CobaltAccent
import com.example.onelive.ui.theme.EmeraldLive
import com.example.onelive.ui.theme.VermilionRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Short ~1.55s studio broadcast cold-start intro animation tailored to OneLive:
 * live broadcast radar waves, signal-play emblem, wordmark reveal, and progress sweep.
 */
@Composable
fun OneLiveIntroOverlay(
    onFinished: () -> Unit,
    durationMs: Long = 1550L,
    modifier: Modifier = Modifier
) {
    val emblemScale = remember { Animatable(0.55f) }
    val titleAlpha = remember { Animatable(0f) }
    val subtitleAlpha = remember { Animatable(0f) }
    val sweepProgress = remember { Animatable(0f) }

    val pulseTransition = rememberInfiniteTransition(label = "intro_signal")
    val rippleProgress by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple"
    )

    LaunchedEffect(Unit) {
        launch {
            emblemScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.58f, stiffness = 360f)
            )
        }
        launch {
            delay(180L)
            titleAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
        }
        launch {
            delay(360L)
            subtitleAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
        }
        launch {
            sweepProgress.animateTo(1f, tween((durationMs - 140L).coerceAtLeast(300L).toInt(), easing = LinearEasing))
        }
        delay(durationMs)
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(CharcoalPanel, CharcoalStage, Color(0xFF040507)),
                    radius = 1200f
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
            .testTag("onelive_intro_overlay")
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Animated Broadcast Signal Emblem + Radar Rings
            Box(
                modifier = Modifier.size(164.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val baseR = size.minDimension * 0.28f
                    val maxExpand = size.minDimension * 0.22f

                    // Outer expanding signal rings
                    val r1 = baseR + maxExpand * rippleProgress
                    drawCircle(
                        color = VermilionRed.copy(alpha = (1f - rippleProgress) * 0.55f),
                        radius = r1,
                        center = center,
                        style = Stroke(width = 3.dp.toPx())
                    )

                    val p2 = (rippleProgress + 0.5f) % 1f
                    val r2 = baseR + maxExpand * p2
                    drawCircle(
                        color = CobaltAccent.copy(alpha = (1f - p2) * 0.40f),
                        radius = r2,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                // Centered OneLive Broadcast Play Badge
                Canvas(
                    modifier = Modifier
                        .size(88.dp)
                        .scale(emblemScale.value)
                ) {
                    val strokeW = 4.dp.toPx()
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val ringRadius = size.minDimension / 2f - strokeW

                    drawCircle(
                        color = Color(0xFF141822),
                        radius = ringRadius,
                        center = center
                    )

                    // Open Broadcast Signal Arc
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(VermilionRed, CobaltAccent, EmeraldLive, VermilionRed)
                        ),
                        startAngle = -55f,
                        sweepAngle = 290f,
                        useCenter = false,
                        topLeft = Offset(strokeW, strokeW),
                        size = Size(ringRadius * 2f, ringRadius * 2f),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )

                    // Live Red Signal Beacon Dot (Top-Right of arc gap)
                    drawCircle(
                        color = VermilionRed,
                        radius = 5.5.dp.toPx(),
                        center = Offset(size.width * 0.80f, size.height * 0.22f)
                    )

                    // Stylized Signal-Play Triangle
                    val playPath = Path().apply {
                        moveTo(size.width * 0.41f, size.height * 0.32f)
                        lineTo(size.width * 0.69f, size.height * 0.50f)
                        lineTo(size.width * 0.41f, size.height * 0.68f)
                        close()
                    }
                    drawPath(
                        path = playPath,
                        brush = Brush.linearGradient(listOf(Color.White, EmeraldLive))
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Wordmark Reveal
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.alpha(titleAlpha.value)
            ) {
                Text(
                    text = "OneLive",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 31.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.6).sp,
                        color = Color.White
                    )
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(VermilionRed)
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = "LIVE TV · GLOBAL MATCHES · 6 TV GUIDES",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = Color.White.copy(alpha = 0.68f),
                    letterSpacing = 1.6.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                modifier = Modifier.alpha(subtitleAlpha.value)
            )
        }

        // Bottom Broadcast Signal Progress Sweep
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 44.dp, vertical = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(sweepProgress.value.coerceIn(0.02f, 1f))
                        .height(3.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(VermilionRed, CobaltAccent, EmeraldLive)
                            )
                        )
                )
            }
            Text(
                text = "Tap anywhere to enter",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = Color.White.copy(alpha = 0.42f)
                )
            )
        }
    }
}

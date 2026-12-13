package com.example.onelive.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

// OneLive Fast Studio IPTV Deck Palette
val DeckBackground = Color(0xFF090C10)
val DeckSurface = Color(0xFF12171E)
val DeckElevated = Color(0xFF1A212B)
val DeckCardTint = Color(0xFF151C25)
val DeckBorder = Color(0xFF263140)
val DeckBorderBright = Color(0xFF36465C)

val CobaltPrimary = Color(0xFF2979FF)
val CobaltGlow = Color(0xFF5393FF)
val CobaltSoftBg = Color(0xFF122342)

val SignalEmerald = Color(0xFF00E676)
val SignalEmeraldDeep = Color(0xFF0A2E1F)
val LiveCrimson = Color(0xFFFF3B5C)
val StarAmber = Color(0xFFFFB300)

val TextPrimary = Color(0xFFF3F6FA)
val TextSecondary = Color(0xFF9BA8B8)
val TextMuted = Color(0xFF667486)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

private val OneLiveColorScheme = darkColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = CobaltSoftBg,
    onPrimaryContainer = CobaltGlow,
    secondary = SignalEmerald,
    onSecondary = Color(0xFF03140B),
    secondaryContainer = SignalEmeraldDeep,
    onSecondaryContainer = SignalEmerald,
    tertiary = StarAmber,
    onTertiary = Color(0xFF1A1200),
    background = DeckBackground,
    onBackground = TextPrimary,
    surface = DeckSurface,
    onSurface = TextPrimary,
    surfaceVariant = DeckElevated,
    onSurfaceVariant = TextSecondary,
    outline = DeckBorder,
    error = LiveCrimson,
    onError = Color.White
)

private val OneLiveTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        color = TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        color = TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = TextPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = TextSecondary
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp
    )
)

private val OneLiveShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

fun deckBorder(accent: Color? = null, width: Dp = 1.dp): BorderStroke {
    return BorderStroke(
        width = width,
        color = accent?.copy(alpha = 0.55f) ?: DeckBorder
    )
}

fun Modifier.oneLiveDeckBackdrop(): Modifier = this.background(
    Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0D131C),
            DeckBackground,
            DeckBackground
        )
    )
)

@Composable
fun OneLiveTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OneLiveColorScheme,
        typography = OneLiveTypography,
        shapes = OneLiveShapes,
        content = content
    )
}

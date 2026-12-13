package com.example.onelive.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

data class OneLivePalette(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val rail: Color,
    val hairline: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val vermilionSoft: Color,
    val emeraldLive: Color,
    val emeraldSoft: Color
)

val LightOneLivePalette = OneLivePalette(
    isDark = false,
    canvas = Color(0xFFF6F7F9),
    surface = Color(0xFFFFFFFF),
    rail = Color(0xFFEDF0F5),
    hairline = Color(0xFFE2E6ED),
    inkPrimary = Color(0xFF111827),
    inkSecondary = Color(0xFF4B5563),
    inkMuted = Color(0xFF9CA3AF),
    vermilionSoft = Color(0xFFFFE4EA),
    emeraldLive = Color(0xFF059669),
    emeraldSoft = Color(0xFFD1FAE5)
)

val DarkOneLivePalette = OneLivePalette(
    isDark = true,
    canvas = Color(0xFF0A0C10),
    surface = Color(0xFF12151C),
    rail = Color(0xFF191E28),
    hairline = Color(0xFF252C38),
    inkPrimary = Color(0xFFF3F4F6),
    inkSecondary = Color(0xFFA1AAB8),
    inkMuted = Color(0xFF6B7280),
    vermilionSoft = Color(0xFF3A121C),
    emeraldLive = Color(0xFF10B981),
    emeraldSoft = Color(0xFF0C3124)
)

val LocalOneLivePalette = staticCompositionLocalOf { LightOneLivePalette }

// Theme-reactive semantic tokens (automatically follow Light, Dark, or System Default)
val PearlCanvas: Color @Composable @ReadOnlyComposable get() = LocalOneLivePalette.current.canvas
val PaperWhite: Color @Composable @ReadOnlyComposable get() = LocalOneLivePalette.current.surface
val SoftSlateRail: Color @Composable @ReadOnlyComposable get() = LocalOneLivePalette.current.rail
val HairlineGray: Color @Composable @ReadOnlyComposable get() = LocalOneLivePalette.current.hairline
val InkPrimary: Color @Composable @ReadOnlyComposable get() = LocalOneLivePalette.current.inkPrimary
val InkSecondary: Color @Composable @ReadOnlyComposable get() = LocalOneLivePalette.current.inkSecondary
val InkMuted: Color @Composable @ReadOnlyComposable get() = LocalOneLivePalette.current.inkMuted
val VermilionSoft: Color @Composable @ReadOnlyComposable get() = LocalOneLivePalette.current.vermilionSoft
val EmeraldLive: Color @Composable @ReadOnlyComposable get() = LocalOneLivePalette.current.emeraldLive
val EmeraldSoft: Color @Composable @ReadOnlyComposable get() = LocalOneLivePalette.current.emeraldSoft

// Fixed Broadcast Stage & Signal Accents
val CharcoalStage = Color(0xFF0A0B0E)
val CharcoalPanel = Color(0xFF151820)
val VermilionRed = Color(0xFFE11D48)
val CobaltAccent = Color(0xFF2563EB)
val AmberGold = Color(0xFFD97706)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

private fun buildTypography(p: OneLivePalette) = Typography(
    headlineSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        color = p.inkPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 23.sp,
        color = p.inkPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = p.inkPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        color = p.inkPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = p.inkSecondary
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 15.sp
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp
    )
)

private val EditorialShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp)
)

@Composable
fun OneLiveTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }
    val palette = if (useDark) DarkOneLivePalette else LightOneLivePalette
    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = VermilionRed,
            onPrimary = Color.White,
            primaryContainer = palette.vermilionSoft,
            onPrimaryContainer = VermilionRed,
            secondary = palette.emeraldLive,
            onSecondary = Color.White,
            secondaryContainer = palette.emeraldSoft,
            onSecondaryContainer = palette.emeraldLive,
            tertiary = CobaltAccent,
            onTertiary = Color.White,
            background = palette.canvas,
            onBackground = palette.inkPrimary,
            surface = palette.surface,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.rail,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline,
            error = VermilionRed,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = VermilionRed,
            onPrimary = Color.White,
            primaryContainer = palette.vermilionSoft,
            onPrimaryContainer = VermilionRed,
            secondary = palette.emeraldLive,
            onSecondary = Color.White,
            secondaryContainer = palette.emeraldSoft,
            onSecondaryContainer = palette.emeraldLive,
            tertiary = CobaltAccent,
            onTertiary = Color.White,
            background = palette.canvas,
            onBackground = palette.inkPrimary,
            surface = palette.surface,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.rail,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline,
            error = VermilionRed,
            onError = Color.White
        )
    }

    CompositionLocalProvider(LocalOneLivePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildTypography(palette),
            shapes = EditorialShapes,
            content = content
        )
    }
}

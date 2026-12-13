package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.preferences.ThemeMode

private val BroadcastDarkColorScheme = darkColorScheme(
    primary = DarkBroadcastEmerald,
    onPrimary = Color.White,
    primaryContainer = DarkBroadcastDeepEmerald,
    onPrimaryContainer = DarkBroadcastBrightEmerald,
    secondary = DarkBroadcastCyan,
    onSecondary = Color(0xFF040507),
    secondaryContainer = DarkBroadcastCyanContainer,
    onSecondaryContainer = DarkBroadcastCyanText,
    tertiary = DarkBroadcastAmber,
    onTertiary = Color(0xFF040507),
    background = DarkBroadcastObsidian,
    onBackground = DarkBroadcastTextPrimary,
    surface = DarkBroadcastSurface,
    onSurface = DarkBroadcastTextPrimary,
    surfaceVariant = DarkBroadcastElevated,
    onSurfaceVariant = DarkBroadcastTextSecondary,
    surfaceContainerLowest = DarkBroadcastObsidian,
    surfaceContainerLow = DarkBroadcastNavBar,
    surfaceContainer = DarkBroadcastSurface,
    surfaceContainerHigh = DarkBroadcastElevated,
    surfaceContainerHighest = DarkBroadcastHighlight,
    outline = DarkBroadcastHairline,
    outlineVariant = DarkBroadcastHairline,
    error = DarkBroadcastCoral,
    onError = Color.White
)

val SportSkyShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Suppress("UNUSED_PARAMETER")
@Composable
fun resolveDarkTheme(themeMode: ThemeMode = ThemeMode.DARK): Boolean = true

@Suppress("UNUSED_PARAMETER")
@Composable
fun SportSkyTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val palette = DarkBroadcastPalette
    val colorScheme = BroadcastDarkColorScheme

    CompositionLocalProvider(LocalBroadcastPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SportSkyTypography,
            shapes = SportSkyShapes,
            content = content
        )
    }
}

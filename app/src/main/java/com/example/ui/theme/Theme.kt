package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.preferences.ThemeMode

private val BroadcastLightColorScheme = lightColorScheme(
    primary = LightBroadcastEmerald,
    onPrimary = Color.White,
    primaryContainer = LightBroadcastDeepEmerald,
    onPrimaryContainer = LightBroadcastBrightEmerald,
    secondary = LightBroadcastCyan,
    onSecondary = Color.White,
    secondaryContainer = LightBroadcastCyanContainer,
    onSecondaryContainer = LightBroadcastCyanText,
    tertiary = LightBroadcastAmber,
    onTertiary = Color.White,
    background = LightBroadcastObsidian,
    onBackground = LightBroadcastTextPrimary,
    surface = LightBroadcastSurface,
    onSurface = LightBroadcastTextPrimary,
    surfaceVariant = LightBroadcastElevated,
    onSurfaceVariant = LightBroadcastTextSecondary,
    surfaceContainerLowest = LightBroadcastSurface,
    surfaceContainerLow = LightBroadcastObsidian,
    surfaceContainer = LightBroadcastElevated,
    surfaceContainerHigh = LightBroadcastHighlight,
    surfaceContainerHighest = LightBroadcastHairline,
    outline = LightBroadcastHairline,
    outlineVariant = LightBroadcastHairline,
    error = LightBroadcastCoral,
    onError = Color.White
)

val SportSkyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Suppress("UNUSED_PARAMETER")
@Composable
fun resolveDarkTheme(themeMode: ThemeMode = ThemeMode.LIGHT): Boolean = false

@Suppress("UNUSED_PARAMETER")
@Composable
fun SportSkyTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val palette = LightBroadcastPalette
    val colorScheme = BroadcastLightColorScheme

    CompositionLocalProvider(LocalBroadcastPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SportSkyTypography,
            shapes = SportSkyShapes,
            content = content
        )
    }
}

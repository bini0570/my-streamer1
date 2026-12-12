package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light fallback palette (kept clean with Cobalt Blue accents)
val LightBroadcastObsidian = Color(0xFFF1F5F9)
val LightBroadcastNavBar = Color(0xFFFFFFFF)
val LightBroadcastSurface = Color(0xFFFFFFFF)
val LightBroadcastElevated = Color(0xFFE2E8F0)
val LightBroadcastHighlight = Color(0xFFCBD5E1)
val LightBroadcastHairline = Color(0xFFCBD5E1)
val LightBroadcastEmerald = Color(0xFF2563EB)
val LightBroadcastBrightEmerald = Color(0xFF1D4ED8)
val LightBroadcastDeepEmerald = Color(0xFFDBEAFE)
val LightBroadcastOnAccent = Color(0xFFFFFFFF)
val LightBroadcastCyan = Color(0xFF0284C7)
val LightBroadcastCyanText = Color(0xFF0369A1)
val LightBroadcastCyanContainer = Color(0xFFE0F2FE)
val LightBroadcastAmber = Color(0xFFD97706)
val LightBroadcastCoral = Color(0xFFDC2626)
val LightBroadcastTextPrimary = Color(0xFF0F172A)
val LightBroadcastTextSecondary = Color(0xFF475569)
val LightBroadcastTextTertiary = Color(0xFF64748B)
val LightBroadcastBannerTop = Color(0xFFFFFFFF)
val LightBroadcastGlassTop = Color(0xFFFFFFFF)
val LightBroadcastSpecularTop = Color(0xCCFFFFFF)
val LightBroadcastSpecularBottom = Color(0x182563EB)
val LightBroadcastAwayAccent = Color(0xFF0EA5E9)

// Midnight Broadcast Dark Blue Palette — Deep Navy Floor × Slate Navy Card × Electric Blue Accent
val DarkBroadcastObsidian = Color(0xFF080D1A)         // Deep Midnight Navy Canvas
val DarkBroadcastNavBar = Color(0xFF0B1221)           // Deep Navy Navigation Dock
val DarkBroadcastSurface = Color(0xFF111A2E)          // Rich Slate Navy Card Surface
val DarkBroadcastElevated = Color(0xFF17223B)         // Recessed Navy Pill Track / Scoreboard Box
val DarkBroadcastHighlight = Color(0xFF1E2D4D)        // Lifted Navy Highlight
val DarkBroadcastHairline = Color(0xFF213152)         // Subtle Cool Navy Hairline
val DarkBroadcastEmerald = Color(0xFF3B82F6)          // Primary Accent: Electric Broadcast Blue
val DarkBroadcastBrightEmerald = Color(0xFF60A5FA)    // Luminous Sky-Blue Ink on Dark Cards
val DarkBroadcastDeepEmerald = Color(0xFF17284A)      // Deep Cobalt Accent Container
val DarkBroadcastOnAccent = Color(0xFFFFFFFF)         // Crisp White Ink on Solid Electric Blue
val DarkBroadcastCyan = Color(0xFF38BDF8)             // Secondary Accent: Electric Sky Cyan
val DarkBroadcastCyanText = Color(0xFF7DD3FC)         // High-Contrast Sky Ink on Dark Cards
val DarkBroadcastCyanContainer = Color(0xFF122845)    // Deep Sky Container
val DarkBroadcastAmber = Color(0xFFF59E0B)            // Warm Ochre Gold (Stars / Yellow Cards)
val DarkBroadcastCoral = Color(0xFFEF4444)            // Red strictly for LIVE indicators & Red Cards
val DarkBroadcastTextPrimary = Color(0xFFF8FAFC)      // High-Contrast Broadcast White
val DarkBroadcastTextSecondary = Color(0xFF94A3B8)    // Cool Slate Secondary Ink
val DarkBroadcastTextTertiary = Color(0xFF64748B)     // Muted Steel Tertiary Ink
val DarkBroadcastBannerTop = Color(0xFF0C1426)        // Deep Navy Header Surface
val DarkBroadcastGlassTop = Color(0xFF152038)         // Subtle Top Card Sheen on #111A2E
val DarkBroadcastSpecularTop = Color(0x2E60A5FA)      // Crisp Sky-Blue Rim
val DarkBroadcastSpecularBottom = Color(0x28040812)   // Deep Navy Shadow Rim
val DarkBroadcastAwayAccent = Color(0xFF38BDF8)       // Sky Cyan Secondary Stat Bar

// Midnight Broadcast Header & Hero Stage Colors
val HeroPlumStart = Color(0xFF0D1730)
val HeroPlumEnd = Color(0xFF142447)
val HeroPlumDeep = Color(0xFF080D1A)
val StatBarTrackLight = Color(0xFFE2E8F0)
val StatBarTrackDark = Color(0xFF1A2540)

@Immutable
data class BroadcastColorPalette(
    val obsidian: Color,
    val navBar: Color,
    val surface: Color,
    val elevated: Color,
    val highlight: Color,
    val hairline: Color,
    val emerald: Color,
    val brightEmerald: Color,
    val deepEmerald: Color,
    val onAccent: Color,
    val cyan: Color,
    val cyanText: Color,
    val cyanContainer: Color,
    val amber: Color,
    val coral: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val bannerTop: Color,
    val glassTop: Color,
    val specularTop: Color,
    val specularBottom: Color,
    val awayAccent: Color,
    val isDark: Boolean
)

val DarkBroadcastPalette = BroadcastColorPalette(
    obsidian = DarkBroadcastObsidian,
    navBar = DarkBroadcastNavBar,
    surface = DarkBroadcastSurface,
    elevated = DarkBroadcastElevated,
    highlight = DarkBroadcastHighlight,
    hairline = DarkBroadcastHairline,
    emerald = DarkBroadcastEmerald,
    brightEmerald = DarkBroadcastBrightEmerald,
    deepEmerald = DarkBroadcastDeepEmerald,
    onAccent = DarkBroadcastOnAccent,
    cyan = DarkBroadcastCyan,
    cyanText = DarkBroadcastCyanText,
    cyanContainer = DarkBroadcastCyanContainer,
    amber = DarkBroadcastAmber,
    coral = DarkBroadcastCoral,
    textPrimary = DarkBroadcastTextPrimary,
    textSecondary = DarkBroadcastTextSecondary,
    textTertiary = DarkBroadcastTextTertiary,
    bannerTop = DarkBroadcastBannerTop,
    glassTop = DarkBroadcastGlassTop,
    specularTop = DarkBroadcastSpecularTop,
    specularBottom = DarkBroadcastSpecularBottom,
    awayAccent = DarkBroadcastAwayAccent,
    isDark = true
)

val LightBroadcastPalette = BroadcastColorPalette(
    obsidian = LightBroadcastObsidian,
    navBar = LightBroadcastNavBar,
    surface = LightBroadcastSurface,
    elevated = LightBroadcastElevated,
    highlight = LightBroadcastHighlight,
    hairline = LightBroadcastHairline,
    emerald = LightBroadcastEmerald,
    brightEmerald = LightBroadcastBrightEmerald,
    deepEmerald = LightBroadcastDeepEmerald,
    onAccent = LightBroadcastOnAccent,
    cyan = LightBroadcastCyan,
    cyanText = LightBroadcastCyanText,
    cyanContainer = LightBroadcastCyanContainer,
    amber = LightBroadcastAmber,
    coral = LightBroadcastCoral,
    textPrimary = LightBroadcastTextPrimary,
    textSecondary = LightBroadcastTextSecondary,
    textTertiary = LightBroadcastTextTertiary,
    bannerTop = LightBroadcastBannerTop,
    glassTop = LightBroadcastGlassTop,
    specularTop = LightBroadcastSpecularTop,
    specularBottom = LightBroadcastSpecularBottom,
    awayAccent = LightBroadcastAwayAccent,
    isDark = false
)

val LocalBroadcastPalette = staticCompositionLocalOf { DarkBroadcastPalette }

val BroadcastObsidian: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.obsidian

val BroadcastNavBar: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.navBar

val BroadcastSurface: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.surface

val BroadcastElevated: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.elevated

val BroadcastHighlight: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.highlight

val BroadcastHairline: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.hairline

val BroadcastEmerald: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.emerald

val BroadcastBrightEmerald: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.brightEmerald

val BroadcastDeepEmerald: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.deepEmerald

val BroadcastOnAccent: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.onAccent

val BroadcastCyan: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.cyan

val BroadcastCyanText: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.cyanText

val BroadcastCyanContainer: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.cyanContainer

val BroadcastAmber: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.amber

val BroadcastCoral: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.coral

val BroadcastTextPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.textPrimary

val BroadcastTextSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.textSecondary

val BroadcastTextTertiary: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.textTertiary

val BroadcastBannerTop: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.bannerTop

val BroadcastGlassTop: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.glassTop

val BroadcastSpecularTop: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.specularTop

val BroadcastSpecularBottom: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.specularBottom

val BroadcastAwayAccent: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.awayAccent

// Theme-aware brand banner & broadcast status tokens
val BannerCopperGold: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.emerald

val BannerChampagneGold: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.cyanText

val BannerIvoryText: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.textPrimary

val BroadcastErrorTint: Color
    @Composable @ReadOnlyComposable get() = LocalBroadcastPalette.current.coral

val StatBarTrack: Color
    @Composable @ReadOnlyComposable get() = if (LocalBroadcastPalette.current.isDark) StatBarTrackDark else StatBarTrackLight

val FootballRedCard = Color(0xFFEF4444)
val ZoneChampionsLeague = Color(0xFF3B82F6)
val ZoneEuropaLeague = Color(0xFF38BDF8)
val ZoneConferenceLeague = Color(0xFFF59E0B)
val ZoneRelegation = Color(0xFFEF4444)
val UpdateSuccessGreen = Color(0xFF22C55E)

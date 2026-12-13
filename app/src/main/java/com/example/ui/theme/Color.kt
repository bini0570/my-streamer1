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

// 5-Star VIP DAZN Studio Palette — Obsidian Pitch Black × Championship Gold × Signal Emerald
val DarkBroadcastObsidian = Color(0xFF040507)         // Pitch Black VIP Canvas
val DarkBroadcastNavBar = Color(0xFF0B0D12)           // Translucent Obsidian Dock
val DarkBroadcastSurface = Color(0xFF11141B)          // Editorial Dark Charcoal-Obsidian Card
val DarkBroadcastElevated = Color(0xFF181C26)         // Recessed Telemetry Deck / Monitor Bay
val DarkBroadcastHighlight = Color(0xFF212736)        // Active Elevated Rim
val DarkBroadcastHairline = Color(0xFF282E3D)         // Subtle Editorial Rim Hairline
val DarkBroadcastEmerald = Color(0xFF00B871)          // Primary Brand Accent: VIP Signal Emerald
val DarkBroadcastBrightEmerald = Color(0xFF34E89E)    // Luminous Emerald Ink on Dark Cards
val DarkBroadcastDeepEmerald = Color(0xFF0A241A)      // Deep Luxury Emerald Container
val DarkBroadcastOnAccent = Color(0xFFFFFFFF)         // High-Contrast Crisp White on Primary Buttons
val DarkBroadcastCyan = Color(0xFFF5C451)             // Secondary VIP Accent: Championship Gold
val DarkBroadcastCyanText = Color(0xFFFFD97D)         // Warm Readable Champagne Gold Ink
val DarkBroadcastCyanContainer = Color(0xFF261E0B)    // Rich Dark Gold Container
val DarkBroadcastAmber = Color(0xFFF5C451)            // Championship Gold (Stars / Highlights)
val DarkBroadcastCoral = Color(0xFFFF3355)            // Broadcast Signal Crimson (LIVE / Red Cards)
val DarkBroadcastTextPrimary = Color(0xFFFAFAFC)      // Pure Warm VIP White
val DarkBroadcastTextSecondary = Color(0xFFA0A8BA)    // Sleek Satin Silver Ink
val DarkBroadcastTextTertiary = Color(0xFF687287)     // Muted Steel Tertiary Ink
val DarkBroadcastBannerTop = Color(0xFF121620)        // Top Hero Ambient Stage Glow
val DarkBroadcastGlassTop = Color(0xFF161B25)         // Specular Top Card Sheen
val DarkBroadcastSpecularTop = Color(0x40F5C451)      // Warm Gold Top Rim Highlight
val DarkBroadcastSpecularBottom = Color(0x38020305)   // Pitch Black Floor Edge
val DarkBroadcastAwayAccent = Color(0xFFF5C451)       // Away Stat Championship Gold Bar

// Hero Stadium Aura Gradients
val HeroPlumStart = Color(0xFF0D211A)
val HeroPlumEnd = Color(0xFF181C26)
val HeroPlumDeep = Color(0xFF040507)
val StatBarTrackLight = Color(0xFFE2E8F0)
val StatBarTrackDark = Color(0xFF1D2230)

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

val FootballRedCard = Color(0xFFFF3355)
val ZoneChampionsLeague = Color(0xFF00B871)
val ZoneEuropaLeague = Color(0xFFF5C451)
val ZoneConferenceLeague = Color(0xFF38BDF8)
val ZoneRelegation = Color(0xFFFF3355)
val UpdateSuccessGreen = Color(0xFF34E89E)
val LuxuryGold = Color(0xFFF5C451)
val LuxuryGoldText = Color(0xFFFFD97D)
val LuxuryGoldContainer = Color(0xFF261E0B)

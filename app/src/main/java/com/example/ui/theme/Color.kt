package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light Mossy Hollow Palette — Dimmed Warm Sage Canvas × Crisp White Cards × Olive Accent
val LightBroadcastObsidian = Color(0xFFE2E5D3)        // Softly Dimmed Mossy Light Canvas (#E2E5D3)
val LightBroadcastNavBar = Color(0xFFFFFFFF)          // Crisp White Bottom Chrome
val LightBroadcastSurface = Color(0xFFFFFFFF)         // Pure White Card Surface (#FFFFFF)
val LightBroadcastElevated = Color(0xFFD6DAC4)        // Recessed Sage-Stone Pill Track / Inactive Tab
val LightBroadcastHighlight = Color(0xFFCBD0B7)       // Subtle Olive-Sage Hover/Active Surface
val LightBroadcastHairline = Color(0xFFC4C9B0)        // Refined Warm Sage Hairline
val LightBroadcastEmerald = Color(0xFF636B2F)         // Primary Accent: Mossy Olive (#636B2F)
val LightBroadcastBrightEmerald = Color(0xFF4F5624)   // Deep Crisp Olive Ink on Light
val LightBroadcastDeepEmerald = Color(0xFFE9ECD9)     // Soft Olive-Sage Accent Container
val LightBroadcastOnAccent = Color(0xFFFFFFFF)        // High-Contrast Ink on Solid Olive Accent
val LightBroadcastCyan = Color(0xFF88915C)            // Secondary Accent: Muted Sage (Secondary info & highlights)
val LightBroadcastCyanText = Color(0xFF565E2E)        // High-Contrast Sage-Olive Ink on Light
val LightBroadcastCyanContainer = Color(0xFFEDF0DF)   // Soft Sage Container
val LightBroadcastAmber = Color(0xFFC58B1E)           // Refined Warm Ochre (Stars / Yellow Cards)
val LightBroadcastCoral = Color(0xFFDC2626)           // Red strictly for LIVE indicators & Red Cards
val LightBroadcastTextPrimary = Color(0xFF1A1D10)     // Deep Forest Ink (High-contrast scores & titles)
val LightBroadcastTextSecondary = Color(0xFF555B41)   // Olive-Slate Secondary Ink
val LightBroadcastTextTertiary = Color(0xFF81876A)    // Muted Sage Tertiary Ink
val LightBroadcastBannerTop = Color(0xFFFFFFFF)       // Clean White Header Surface
val LightBroadcastGlassTop = Color(0xFFFFFFFF)        // Pure Card Sheen
val LightBroadcastSpecularTop = Color(0xCCFFFFFF)     // Crisp Top Rim
val LightBroadcastSpecularBottom = Color(0x18636B2F)  // Soft Olive Shadow Rim
val LightBroadcastAwayAccent = Color(0xFF98A06E)      // Sage Secondary Stat Bar

// Dark Mossy Hollow Palette — Deep Moss Floor × Olive Card × Luminous Sage Accent
val DarkBroadcastObsidian = Color(0xFF171910)         // Mossy Hollow Dark Canvas (#171910)
val DarkBroadcastNavBar = Color(0xFF1D2014)           // Deep Moss Bottom Chrome
val DarkBroadcastSurface = Color(0xFF3D4127)          // Mossy Hollow Dark Card (#3D4127)
val DarkBroadcastElevated = Color(0xFF2B2E1C)         // Recessed Deep Olive Track
val DarkBroadcastHighlight = Color(0xFF4B5032)        // Lifted Olive Highlight
val DarkBroadcastHairline = Color(0xFF52573A)         // Subtle Sage-Olive Hairline
val DarkBroadcastEmerald = Color(0xFFBAC095)          // Primary Accent: Luminous Sage (#BAC095)
val DarkBroadcastBrightEmerald = Color(0xFFD5DAB8)    // Bright Pale Sage Ink on Dark Cards
val DarkBroadcastDeepEmerald = Color(0xFF292D1B)      // Deep Moss Accent Container
val DarkBroadcastOnAccent = Color(0xFF171910)         // High-Contrast Deep Moss Ink on #BAC095 Buttons
val DarkBroadcastCyan = Color(0xFF9AA174)             // Secondary Accent: Warm Sage (No Blue)
val DarkBroadcastCyanText = Color(0xFFC8CDA8)         // Crisp Sage Ink on Dark
val DarkBroadcastCyanContainer = Color(0xFF2F331F)    // Subtle Sage Container
val DarkBroadcastAmber = Color(0xFFE5B85B)            // Warm Ochre Gold (Stars / Yellow Cards)
val DarkBroadcastCoral = Color(0xFFEF4444)            // Red strictly for LIVE indicators & Red Cards
val DarkBroadcastTextPrimary = Color(0xFFF5F6EB)      // High-Contrast Warm Ivory (Crisp Match Scores)
val DarkBroadcastTextSecondary = Color(0xFFC7CCB0)    // Soft Sage Secondary Ink
val DarkBroadcastTextTertiary = Color(0xFF969C7C)     // Muted Moss Tertiary Ink
val DarkBroadcastBannerTop = Color(0xFF222516)        // Deep Moss Header Surface
val DarkBroadcastGlassTop = Color(0xFF43482C)         // Subtle Top Card Sheen on #3D4127
val DarkBroadcastSpecularTop = Color(0x2EBAC095)      // Subtle Sage Rim
val DarkBroadcastSpecularBottom = Color(0x20171910)   // Deep Moss Shadow Rim
val DarkBroadcastAwayAccent = Color(0xFF9AA174)       // Sage Secondary Stat Bar

// Mossy Hollow Editorial Header & Hero Stage Colors
val HeroPlumStart = Color(0xFF262918)
val HeroPlumEnd = Color(0xFF3D4127)
val HeroPlumDeep = Color(0xFF171910)
val StatBarTrackLight = Color(0xFFD6DAC4)
val StatBarTrackDark = Color(0xFF2A2E1B)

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

val LocalBroadcastPalette = staticCompositionLocalOf { LightBroadcastPalette }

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

val FootballRedCard = Color(0xFFDC2626)
val ZoneChampionsLeague = Color(0xFF636B2F)
val ZoneEuropaLeague = Color(0xFF8E9760)
val ZoneConferenceLeague = Color(0xFFC58B1E)
val ZoneRelegation = Color(0xFFDC2626)
val UpdateSuccessGreen = Color(0xFF7B873B)

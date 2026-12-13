package com.example.onelive.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

// OneLive Crisp Pearl-White Editorial + Vermilion Broadcast Palette
val PearlCanvas = Color(0xFFF6F7F9)
val PaperWhite = Color(0xFFFFFFFF)
val SoftSlateRail = Color(0xFFEDF0F5)
val HairlineGray = Color(0xFFE2E6ED)

val CharcoalStage = Color(0xFF0A0B0E)
val CharcoalPanel = Color(0xFF151820)

val VermilionRed = Color(0xFFE11D48)
val VermilionSoft = Color(0xFFFFE4EA)
val EmeraldLive = Color(0xFF059669)
val EmeraldSoft = Color(0xFFD1FAE5)
val CobaltAccent = Color(0xFF2563EB)
val AmberGold = Color(0xFFD97706)

val InkPrimary = Color(0xFF111827)
val InkSecondary = Color(0xFF4B5563)
val InkMuted = Color(0xFF9CA3AF)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

private val OneLiveLightScheme = lightColorScheme(
    primary = VermilionRed,
    onPrimary = Color.White,
    primaryContainer = VermilionSoft,
    onPrimaryContainer = VermilionRed,
    secondary = EmeraldLive,
    onSecondary = Color.White,
    secondaryContainer = EmeraldSoft,
    onSecondaryContainer = EmeraldLive,
    tertiary = CobaltAccent,
    onTertiary = Color.White,
    background = PearlCanvas,
    onBackground = InkPrimary,
    surface = PaperWhite,
    onSurface = InkPrimary,
    surfaceVariant = SoftSlateRail,
    onSurfaceVariant = InkSecondary,
    outline = HairlineGray,
    error = VermilionRed,
    onError = Color.White
)

private val EditorialTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        color = InkPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 23.sp,
        color = InkPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = InkPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        color = InkPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = InkSecondary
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
fun OneLiveTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OneLiveLightScheme,
        typography = EditorialTypography,
        shapes = EditorialShapes,
        content = content
    )
}

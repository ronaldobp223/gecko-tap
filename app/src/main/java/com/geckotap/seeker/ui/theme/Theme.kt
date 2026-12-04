package com.geckotap.seeker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object GeckoColors {
    val Obsidian = Color(0xFF090C10)
    val SurfaceCard = Color(0xFF11161F)
    val SurfaceElevated = Color(0xFF161D29)
    val BorderSubtle = Color(0xFF222E40)

    val SolanaMint = Color(0xFF14F195)
    val GeckoGreen = Color(0xFF8DC63F)
    val SolanaViolet = Color(0xFF9945FF)

    val Safe = Color(0xFF14F195)
    val Caution = Color(0xFFF59E0B)
    val Danger = Color(0xFFEF4444)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val GeckoDarkScheme = darkColorScheme(
    primary = GeckoColors.SolanaMint,
    onPrimary = GeckoColors.Obsidian,
    secondary = GeckoColors.SolanaViolet,
    onSecondary = Color.White,
    tertiary = GeckoColors.GeckoGreen,
    onTertiary = GeckoColors.Obsidian,
    background = GeckoColors.Obsidian,
    onBackground = GeckoColors.TextPrimary,
    surface = GeckoColors.SurfaceCard,
    onSurface = GeckoColors.TextPrimary,
    surfaceVariant = GeckoColors.SurfaceElevated,
    onSurfaceVariant = GeckoColors.TextSecondary,
    outline = GeckoColors.BorderSubtle,
    error = GeckoColors.Danger,
    onError = Color.White,
)

private val GeckoTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
    ),
)

@Composable
fun GeckoTapTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GeckoDarkScheme,
        typography = GeckoTypography,
        content = content,
    )
}

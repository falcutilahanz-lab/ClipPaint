package com.clippaint.studio.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class StudioPalette(
    val isLight: Boolean,
    val bgApp: Color,
    val bgPanel: Color,
    val bgElevated: Color,
    val bgHover: Color,
    val border: Color,
    val textMain: Color,
    val textMuted: Color,
    val accent: Color,
    val accentHover: Color,
    val accentSoft: Color,
    val danger: Color,
    val success: Color,
    val warning: Color,
    val refBlue: Color,
    val viewportBg: Color,
    val viewportDot: Color,
    val hudBg: Color,
    val footerBg: Color
)

val NightPalette = StudioPalette(
    isLight = false,
    bgApp = Color(0xFF0F1117),
    bgPanel = Color(0xFF161922),
    bgElevated = Color(0xFF1E222E),
    bgHover = Color(0xFF272C3B),
    border = Color(0xFF2B3142),
    textMain = Color(0xFFF1F5F9),
    textMuted = Color(0xFF94A3B8),
    accent = Color(0xFF6366F1),
    accentHover = Color(0xFF4F46E5),
    accentSoft = Color(0x296366F1),
    danger = Color(0xFFEF4444),
    success = Color(0xFF10B981),
    warning = Color(0xFFF59E0B),
    refBlue = Color(0xFF38BDF8),
    viewportBg = Color(0xFF0B0D13),
    viewportDot = Color(0xFF1F2433),
    hudBg = Color(0xEB161922),
    footerBg = Color(0xEB0F1117)
)

val LightPalette = StudioPalette(
    isLight = true,
    bgApp = Color(0xFFF1F5F9),
    bgPanel = Color(0xFFFFFFFF),
    bgElevated = Color(0xFFF8FAFC),
    bgHover = Color(0xFFE2E8F0),
    border = Color(0xFFCBD5E1),
    textMain = Color(0xFF0F172A),
    textMuted = Color(0xFF64748B),
    accent = Color(0xFF4F46E5),
    accentHover = Color(0xFF4338CA),
    accentSoft = Color(0x1F4F46E5),
    danger = Color(0xFFDC2626),
    success = Color(0xFF059669),
    warning = Color(0xFFD97706),
    refBlue = Color(0xFF0284C7),
    viewportBg = Color(0xFFE2E8F0),
    viewportDot = Color(0xFFCBD5E1),
    hudBg = Color(0xF0FFFFFF),
    footerBg = Color(0xF0F8FAFC)
)

val LocalStudioPalette = staticCompositionLocalOf { NightPalette }

private val DarkColors = darkColorScheme(
    primary = NightPalette.accent,
    onPrimary = Color.White,
    background = NightPalette.bgApp,
    onBackground = NightPalette.textMain,
    surface = NightPalette.bgPanel,
    onSurface = NightPalette.textMain,
    surfaceVariant = NightPalette.bgElevated,
    onSurfaceVariant = NightPalette.textMuted,
    outline = NightPalette.border,
    error = NightPalette.danger
)

private val LightColors = lightColorScheme(
    primary = LightPalette.accent,
    onPrimary = Color.White,
    background = LightPalette.bgApp,
    onBackground = LightPalette.textMain,
    surface = LightPalette.bgPanel,
    onSurface = LightPalette.textMain,
    surfaceVariant = LightPalette.bgElevated,
    onSurfaceVariant = LightPalette.textMuted,
    outline = LightPalette.border,
    error = LightPalette.danger
)

private val StudioTypography = Typography(
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun ClipPaintTheme(
    isLightTheme: Boolean,
    content: @Composable () -> Unit
) {
    val palette = if (isLightTheme) LightPalette else NightPalette
    CompositionLocalProvider(LocalStudioPalette provides palette) {
        MaterialTheme(
            colorScheme = if (isLightTheme) LightColors else DarkColors,
            typography = StudioTypography,
            content = content
        )
    }
}

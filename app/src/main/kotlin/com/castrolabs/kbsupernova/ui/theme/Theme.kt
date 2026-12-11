package com.castrolabs.kbsupernova.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

/**
 * Paleta "Supernova": grafito profundo con un único acento cálido (ámbar → naranja nova)
 * y foco blanco, muy legible a 3 metros de distancia.
 */
object KbColors {
    val Background = Color(0xFF0A0B0F)
    val BackgroundElevated = Color(0xFF101218)
    val Surface = Color(0xFF171A22)
    val SurfaceHigh = Color(0xFF222632)
    val Outline = Color(0x1FFFFFFF)

    /** Acento principal: naranja nova. */
    val Accent = Color(0xFFFF7A2F)
    val AccentLight = Color(0xFFFFB37A)
    /** Acento secundario: dorado. */
    val Accent2 = Color(0xFFFFC23D)
    val Accent2Light = Color(0xFFFFDF8A)
    /** Frío, para datos técnicos (calidad, país). */
    val Info = Color(0xFF5CC8FF)

    val Focus = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFFF5F6FA)
    val TextSecondary = Color(0xFFA9AFBF)
    val TextMuted = Color(0xFF6D7385)
    val Live = Color(0xFFFF2D55)
    val Success = Color(0xFF2FD39A)
    val Warning = Color(0xFFFFC23D)
    val Error = Color(0xFFFF6B6B)

    val AccentGradient = Brush.linearGradient(listOf(Accent2, Accent, Color(0xFFFF3D6E)))
    val BackdropGradient = Brush.verticalGradient(
        listOf(Color(0xFF16120F), Background, Background),
    )
}

private val KbColorScheme = darkColorScheme(
    primary = KbColors.Accent,
    onPrimary = Color.White,
    secondary = KbColors.Accent2,
    onSecondary = Color.White,
    background = KbColors.Background,
    onBackground = KbColors.TextPrimary,
    surface = KbColors.Surface,
    onSurface = KbColors.TextPrimary,
    surfaceVariant = KbColors.SurfaceHigh,
    onSurfaceVariant = KbColors.TextSecondary,
    border = KbColors.Focus,
    error = KbColors.Error,
)

private val Sans = FontFamily.SansSerif

private val KbTypography = Typography(
    displaySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Black, fontSize = 40.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 28.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontSize = 14.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontSize = 12.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 0.5.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.5.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.8.sp),
)

@Composable
fun KbTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalKbLayout provides currentKbLayout()) {
        MaterialTheme(colorScheme = KbColorScheme, typography = KbTypography, content = content)
    }
}

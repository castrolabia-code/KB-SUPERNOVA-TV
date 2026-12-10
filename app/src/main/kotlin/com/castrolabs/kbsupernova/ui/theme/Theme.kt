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

object KbColors {
    val Background = Color(0xFF06070D)
    val BackgroundElevated = Color(0xFF0C0F1A)
    val Surface = Color(0xFF131729)
    val SurfaceHigh = Color(0xFF1B2038)
    val ElectricBlue = Color(0xFF2F7BFF)
    val ElectricBlueLight = Color(0xFF6FA4FF)
    val Violet = Color(0xFF8B5CF6)
    val VioletLight = Color(0xFFB794FF)
    val TextPrimary = Color(0xFFF2F4FF)
    val TextSecondary = Color(0xFFA3ABC8)
    val TextMuted = Color(0xFF6C7494)
    val Live = Color(0xFFFF3B5C)
    val Success = Color(0xFF2BD99F)
    val Warning = Color(0xFFFFC24B)
    val Error = Color(0xFFFF6B6B)

    val AccentGradient = Brush.linearGradient(listOf(ElectricBlue, Violet))
    val BackdropGradient = Brush.verticalGradient(
        listOf(Color(0xFF0E1230), Background, Background),
    )
}

private val KbColorScheme = darkColorScheme(
    primary = KbColors.ElectricBlue,
    onPrimary = Color.White,
    secondary = KbColors.Violet,
    onSecondary = Color.White,
    background = KbColors.Background,
    onBackground = KbColors.TextPrimary,
    surface = KbColors.Surface,
    onSurface = KbColors.TextPrimary,
    surfaceVariant = KbColors.SurfaceHigh,
    onSurfaceVariant = KbColors.TextSecondary,
    border = KbColors.ElectricBlueLight,
    error = KbColors.Error,
)

private val Sans = FontFamily.SansSerif

private val KbTypography = Typography(
    displaySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Black, fontSize = 40.sp, letterSpacing = 1.sp),
    headlineMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 28.sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 22.sp),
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

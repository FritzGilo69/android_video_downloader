package com.fritzzz.videodownloader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// VidSave's visual system: deep ink surfaces, warm action coral and a calm mint accent.
private val VidSaveColors = darkColorScheme(
    primary = Color(0xFFC5F36B),
    onPrimary = Color(0xFF202B0B),
    primaryContainer = Color(0xFF34451B),
    onPrimaryContainer = Color(0xFFE5F8C2),
    secondary = Color(0xFF80D9C5),
    onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF164D43),
    onSecondaryContainer = Color(0xFFB5F5E8),
    tertiary = Color(0xFFB9C8FF),
    onTertiary = Color(0xFF172653),
    background = Color(0xFF0A0D0A),
    onBackground = Color(0xFFF1F4EC),
    surface = Color(0xFF141A14),
    onSurface = Color(0xFFEAF0E4),
    surfaceVariant = Color(0xFF20291F),
    onSurfaceVariant = Color(0xFFB2BDAA),
    surfaceTint = Color(0xFFC5F36B),
    outline = Color(0xFF586451),
    outlineVariant = Color(0xFF303B2C),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

private val VidSaveShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

private val VidSaveTypography = Typography().let { base ->
    base.copy(
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.45).sp),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    )
}

@Composable
fun VidSaveTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VidSaveColors,
        typography = VidSaveTypography,
        shapes = VidSaveShapes,
        content = content
    )
}

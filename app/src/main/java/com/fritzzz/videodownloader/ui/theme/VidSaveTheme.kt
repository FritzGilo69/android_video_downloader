package com.fritzzz.videodownloader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp\nimport androidx.compose.ui.unit.sp

// VidSave's visual system: deep ink surfaces, warm action coral and a calm mint accent.
private val VidSaveColors = darkColorScheme(
    primary = Color(0xFFFF8E79),
    onPrimary = Color(0xFF32120D),
    primaryContainer = Color(0xFF55251E),
    onPrimaryContainer = Color(0xFFFFDAD2),
    secondary = Color(0xFF80E0CC),
    onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF164D43),
    onSecondaryContainer = Color(0xFFB5F5E8),
    tertiary = Color(0xFFB9C8FF),
    onTertiary = Color(0xFF172653),
    background = Color(0xFF080D12),
    onBackground = Color(0xFFF0F3F6),
    surface = Color(0xFF101820),
    onSurface = Color(0xFFEAF0F4),
    surfaceVariant = Color(0xFF1B2732),
    onSurfaceVariant = Color(0xFFAFBBC6),
    surfaceTint = Color(0xFFFF8E79),
    outline = Color(0xFF53616D),
    outlineVariant = Color(0xFF303D48),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

private val VidSaveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(13.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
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

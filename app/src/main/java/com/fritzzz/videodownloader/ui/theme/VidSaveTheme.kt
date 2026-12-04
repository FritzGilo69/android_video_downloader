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

// VidSave's visual system: deep graphite surfaces with a restrained lavender accent.
private val VidSaveColors = darkColorScheme(
    primary = Color(0xFFB8A7F4),
    onPrimary = Color(0xFF211A3D),
    primaryContainer = Color(0xFF30245F),
    onPrimaryContainer = Color(0xFFE8E0FF),
    secondary = Color(0xFFC5B8F8),
    onSecondary = Color(0xFF211A3D),
    secondaryContainer = Color(0xFF30245F),
    onSecondaryContainer = Color(0xFFE8E0FF),
    tertiary = Color(0xFFB9C8FF),
    onTertiary = Color(0xFF172653),
    background = Color(0xFF171717),
    onBackground = Color(0xFFF3F1F7),
    surface = Color(0xFF1F1F1F),
    onSurface = Color(0xFFF1EFF5),
    surfaceVariant = Color(0xFF292929),
    onSurfaceVariant = Color(0xFFAAA7B0),
    surfaceTint = Color(0xFFB8A7F4),
    outline = Color(0xFF48464D),
    outlineVariant = Color(0xFF343238),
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

package com.fritzzz.videodownloader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

// A deliberate VidSave palette: neutral ink surfaces with a warm coral action color.
// Avoid wallpaper-derived dynamic colors so the app has a consistent identity on every phone.
private val VidSaveColors = darkColorScheme(
    primary = Color(0xFFFF907D),
    onPrimary = Color(0xFF35100B),
    primaryContainer = Color(0xFF5A251E),
    onPrimaryContainer = Color(0xFFFFDAD3),
    secondary = Color(0xFF7ADCCB),
    onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF164F45),
    onSecondaryContainer = Color(0xFF9AF5E2),
    tertiary = Color(0xFFB9C7FF),
    onTertiary = Color(0xFF172653),
    background = Color(0xFF0A0F14),
    onBackground = Color(0xFFE8EDF2),
    surface = Color(0xFF111922),
    onSurface = Color(0xFFE8EDF2),
    surfaceVariant = Color(0xFF202B36),
    onSurfaceVariant = Color(0xFFB5C1CC),
    outline = Color(0xFF53616D),
    outlineVariant = Color(0xFF34414C),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

private val VidSaveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VidSaveTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VidSaveColors,
        shapes = VidSaveShapes,
        content = content
    )
}

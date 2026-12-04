package com.fritzzz.videodownloader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

private val VidSaveLightColors = lightColorScheme(
    primary = Color(0xFF5945A6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E0FF),
    onPrimaryContainer = Color(0xFF211A3D),
    secondary = Color(0xFF62558D),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAE4F8),
    onSecondaryContainer = Color(0xFF241B3D),
    tertiary = Color(0xFF405A9A),
    onTertiary = Color.White,
    background = Color(0xFFF7F5FA),
    onBackground = Color(0xFF1B1A20),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1A20),
    surfaceVariant = Color(0xFFECE9F1),
    onSurfaceVariant = Color(0xFF494650),
    outline = Color(0xFF797580),
    outlineVariant = Color(0xFFD0CCD6)
)

@Composable
fun VidSaveTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("vidsave_preferences", android.content.Context.MODE_PRIVATE) }
    val appearance = remember { mutableStateOf(preferences.getString("appearance", "System") ?: "System") }
    DisposableEffect(preferences) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == "appearance") appearance.value = prefs.getString("appearance", "System") ?: "System"
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val dark = when (appearance.value) {
        "Light" -> false
        "Dark" -> true
        else -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) VidSaveColors else VidSaveLightColors,
        typography = VidSaveTypography,
        shapes = VidSaveShapes,
        content = content
    )
}

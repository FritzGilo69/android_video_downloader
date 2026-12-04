package com.fritzzz.videodownloader.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val VidSaveFallbackColors = darkColorScheme(
    primary = Color(0xFFB7A4FF),
    onPrimary = Color(0xFF24105F),
    secondary = Color(0xFF78DCCB),
    background = Color(0xFF0C0B12),
    surface = Color(0xFF171521),
    surfaceVariant = Color(0xFF282438),
    onSurface = Color(0xFFF3EFFA),
    onSurfaceVariant = Color(0xFFC2B9D2)
)

/** Dark-first Material 3 theme. Android 12+ uses the device's dynamic palette. */
@Composable
fun VidSaveTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else {
        VidSaveFallbackColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}

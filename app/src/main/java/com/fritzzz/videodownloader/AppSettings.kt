package com.fritzzz.videodownloader

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode {
    System,
    Light,
    Dark
}

/**
 * Small, process-wide preference store. Values are exposed as StateFlows so a
 * change made in the settings window is reflected immediately by the activity
 * that is already running underneath it.
 */
object AppSettings {
    private const val PREFS = "app_settings"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_DEFAULT_AUDIO = "default_audio"
    private const val KEY_AUTO_DETECT = "auto_detect"

    @Volatile
    private var initialized = false
    private lateinit var prefs: SharedPreferences

    private val _themeMode = MutableStateFlow(ThemeMode.System)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _defaultAudio = MutableStateFlow(false)
    val defaultAudio: StateFlow<Boolean> = _defaultAudio.asStateFlow()

    private val _autoDetect = MutableStateFlow(true)
    val autoDetect: StateFlow<Boolean> = _autoDetect.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _themeMode.value = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME, ThemeMode.System.name).orEmpty())
        }.getOrDefault(ThemeMode.System)
        _defaultAudio.value = prefs.getBoolean(KEY_DEFAULT_AUDIO, false)
        _autoDetect.value = prefs.getBoolean(KEY_AUTO_DETECT, true)
        initialized = true
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        persist { putString(KEY_THEME, mode.name) }
    }

    fun setDefaultAudio(audio: Boolean) {
        _defaultAudio.value = audio
        persist { putBoolean(KEY_DEFAULT_AUDIO, audio) }
    }

    fun setAutoDetect(enabled: Boolean) {
        _autoDetect.value = enabled
        persist { putBoolean(KEY_AUTO_DETECT, enabled) }
    }

    private fun persist(block: SharedPreferences.Editor.() -> Unit) {
        if (::prefs.isInitialized) prefs.edit { block() }
    }
}

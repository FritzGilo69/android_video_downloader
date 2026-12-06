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

enum class DefaultQuality(
    val maxHeight: Int?
) {
    BestAvailable(null),
    UpTo1080(1080),
    UpTo720(720),
    UpTo480(480),
    UpTo360(360)
}

enum class DestinationKind {
    Video,
    Audio,
    File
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
    private const val KEY_DEFAULT_QUALITY = "default_quality"
    private const val KEY_AUTO_DETECT = "auto_detect"
    private const val KEY_VIDEO_DESTINATION = "video_destination"
    private const val KEY_AUDIO_DESTINATION = "audio_destination"
    private const val KEY_FILE_DESTINATION = "file_destination"
    private const val KEY_HISTORY_LIMIT = "history_limit"
    private const val KEY_MAX_CONCURRENT_DOWNLOADS = "max_concurrent_downloads"
    private const val KEY_DOWNLOAD_PARTS = "download_parts"
    private const val KEY_MAX_SPEED_KBPS = "max_speed_kbps"
    private const val KEY_SMART_DOWNLOAD = "smart_download"

    const val DEFAULT_HISTORY_LIMIT = 50
    val HISTORY_LIMIT_OPTIONS = listOf(25, 50, 100, 200)
    const val DEFAULT_MAX_CONCURRENT_DOWNLOADS = 3
    val MAX_CONCURRENT_DOWNLOAD_OPTIONS = listOf(1, 2, 3, 4)
    val DOWNLOAD_PART_OPTIONS = listOf(1, 2, 4, 8, 16)
    val MAX_SPEED_OPTIONS_KBPS = listOf(0, 256, 512, 1024, 2048, 4096)

    @Volatile
    private var initialized = false
    private lateinit var prefs: SharedPreferences

    private val _themeMode = MutableStateFlow(ThemeMode.System)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _defaultAudio = MutableStateFlow(false)
    val defaultAudio: StateFlow<Boolean> = _defaultAudio.asStateFlow()

    private val _defaultQuality = MutableStateFlow(DefaultQuality.BestAvailable)
    val defaultQuality: StateFlow<DefaultQuality> = _defaultQuality.asStateFlow()

    private val _autoDetect = MutableStateFlow(true)
    val autoDetect: StateFlow<Boolean> = _autoDetect.asStateFlow()

    private val _videoDestinationUri = MutableStateFlow("")
    val videoDestinationUri: StateFlow<String> = _videoDestinationUri.asStateFlow()

    private val _audioDestinationUri = MutableStateFlow("")
    val audioDestinationUri: StateFlow<String> = _audioDestinationUri.asStateFlow()

    private val _fileDestinationUri = MutableStateFlow("")
    val fileDestinationUri: StateFlow<String> = _fileDestinationUri.asStateFlow()

    private val _historyLimit = MutableStateFlow(DEFAULT_HISTORY_LIMIT)
    val historyLimit: StateFlow<Int> = _historyLimit.asStateFlow()

    private val _maxConcurrentDownloads = MutableStateFlow(DEFAULT_MAX_CONCURRENT_DOWNLOADS)
    val maxConcurrentDownloads: StateFlow<Int> = _maxConcurrentDownloads.asStateFlow()

    private val _downloadParts = MutableStateFlow(8)
    val downloadParts: StateFlow<Int> = _downloadParts.asStateFlow()

    private val _maxSpeedKbps = MutableStateFlow(0)
    val maxSpeedKbps: StateFlow<Int> = _maxSpeedKbps.asStateFlow()

    private val _smartDownload = MutableStateFlow(true)
    val smartDownload: StateFlow<Boolean> = _smartDownload.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _themeMode.value = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME, ThemeMode.System.name).orEmpty())
        }.getOrDefault(ThemeMode.System)
        _defaultAudio.value = prefs.getBoolean(KEY_DEFAULT_AUDIO, false)
        _defaultQuality.value = runCatching {
            DefaultQuality.valueOf(
                prefs.getString(KEY_DEFAULT_QUALITY, DefaultQuality.BestAvailable.name).orEmpty()
            )
        }.getOrDefault(DefaultQuality.BestAvailable)
        _autoDetect.value = prefs.getBoolean(KEY_AUTO_DETECT, true)
        _videoDestinationUri.value = prefs.getString(KEY_VIDEO_DESTINATION, "").orEmpty()
        _audioDestinationUri.value = prefs.getString(KEY_AUDIO_DESTINATION, "").orEmpty()
        _fileDestinationUri.value = prefs.getString(KEY_FILE_DESTINATION, "").orEmpty()
        _historyLimit.value = prefs.getInt(KEY_HISTORY_LIMIT, DEFAULT_HISTORY_LIMIT)
            .coerceIn(HISTORY_LIMIT_OPTIONS.first(), HISTORY_LIMIT_OPTIONS.last())
        _maxConcurrentDownloads.value = prefs.getInt(
            KEY_MAX_CONCURRENT_DOWNLOADS,
            DEFAULT_MAX_CONCURRENT_DOWNLOADS
        ).coerceIn(
            MAX_CONCURRENT_DOWNLOAD_OPTIONS.first(),
            MAX_CONCURRENT_DOWNLOAD_OPTIONS.last()
        )
        _downloadParts.value = prefs.getInt(KEY_DOWNLOAD_PARTS, 8)
            .coerceIn(DOWNLOAD_PART_OPTIONS.first(), DOWNLOAD_PART_OPTIONS.last())
        _maxSpeedKbps.value = prefs.getInt(KEY_MAX_SPEED_KBPS, 0)
            .coerceIn(MAX_SPEED_OPTIONS_KBPS.first(), MAX_SPEED_OPTIONS_KBPS.last())
        _smartDownload.value = prefs.getBoolean(KEY_SMART_DOWNLOAD, true)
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

    fun setDefaultQuality(quality: DefaultQuality) {
        _defaultQuality.value = quality
        persist { putString(KEY_DEFAULT_QUALITY, quality.name) }
    }

    fun setAutoDetect(enabled: Boolean) {
        _autoDetect.value = enabled
        persist { putBoolean(KEY_AUTO_DETECT, enabled) }
    }

    fun destinationUri(kind: DestinationKind): String = when (kind) {
        DestinationKind.Video -> videoDestinationUri.value
        DestinationKind.Audio -> audioDestinationUri.value
        DestinationKind.File -> fileDestinationUri.value
    }

    fun setDestinationUri(kind: DestinationKind, uri: String) {
        when (kind) {
            DestinationKind.Video -> _videoDestinationUri.value = uri
            DestinationKind.Audio -> _audioDestinationUri.value = uri
            DestinationKind.File -> _fileDestinationUri.value = uri
        }
        persist {
            putString(
                when (kind) {
                    DestinationKind.Video -> KEY_VIDEO_DESTINATION
                    DestinationKind.Audio -> KEY_AUDIO_DESTINATION
                    DestinationKind.File -> KEY_FILE_DESTINATION
                },
                uri
            )
        }
    }

    fun clearDestination(kind: DestinationKind) = setDestinationUri(kind, "")

    fun setHistoryLimit(limit: Int) {
        val normalized = limit.coerceIn(HISTORY_LIMIT_OPTIONS.first(), HISTORY_LIMIT_OPTIONS.last())
        _historyLimit.value = normalized
        persist { putInt(KEY_HISTORY_LIMIT, normalized) }
    }

    fun setMaxConcurrentDownloads(value: Int) {
        val normalized = value.coerceIn(
            MAX_CONCURRENT_DOWNLOAD_OPTIONS.first(),
            MAX_CONCURRENT_DOWNLOAD_OPTIONS.last()
        )
        _maxConcurrentDownloads.value = normalized
        persist { putInt(KEY_MAX_CONCURRENT_DOWNLOADS, normalized) }
    }

    fun setDownloadParts(value: Int) {
        val normalized = value.coerceIn(DOWNLOAD_PART_OPTIONS.first(), DOWNLOAD_PART_OPTIONS.last())
        _downloadParts.value = normalized
        persist { putInt(KEY_DOWNLOAD_PARTS, normalized) }
    }

    fun setMaxSpeedKbps(value: Int) {
        val normalized = value.coerceIn(MAX_SPEED_OPTIONS_KBPS.first(), MAX_SPEED_OPTIONS_KBPS.last())
        _maxSpeedKbps.value = normalized
        persist { putInt(KEY_MAX_SPEED_KBPS, normalized) }
    }

    fun setSmartDownload(enabled: Boolean) {
        _smartDownload.value = enabled
        persist { putBoolean(KEY_SMART_DOWNLOAD, enabled) }
    }

    private fun persist(block: SharedPreferences.Editor.() -> Unit) {
        if (::prefs.isInitialized) prefs.edit { block() }
    }
}

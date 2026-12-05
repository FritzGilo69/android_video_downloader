package com.fritzzz.videodownloader

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

enum class AppScreen {
    Home,
    Settings,
    About
}

data class FormatChoice(
    val id: String,
    val height: Int,
    val fps: Int,
    val extension: String?,
    val videoCodec: String?,
    val audioCodec: String?,
    val sizeBytes: Long,
    val bitrateKbps: Int,
    val hasVideo: Boolean,
    val hasAudio: Boolean,
    val note: String?
)

data class DownloaderUiState(
    val url: String = "",
    val audio: Boolean = false,
    val trimStart: String = "",
    val trimEnd: String = "",
    val status: String = "",
    val title: String = "",
    val durationSeconds: Long = 0,
    val formats: List<FormatChoice> = emptyList(),
    val selectedFormatId: String = "",
    val showFormatPicker: Boolean = false,
    val detecting: Boolean = false,
    val updatingYtDlp: Boolean = false,
    val engine: EngineState = EngineState.Idle,
    val history: List<HistoryEntry> = emptyList(),
    val ytDlpVersion: String = ""
)

class DownloadViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {
    private val app: Application = application
    private var detectJob: Job? = null
    private var inspectProcessId: String? = null

    private val _screen = MutableStateFlow(AppScreen.Home)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _ui = MutableStateFlow(
        DownloaderUiState(
            url = savedStateHandle.get<String>(KEY_URL).orEmpty(),
            audio = savedStateHandle.get<Boolean>(KEY_AUDIO)
                ?: AppSettings.defaultAudio.value,
            trimStart = savedStateHandle.get<String>(KEY_TRIM_START).orEmpty(),
            trimEnd = savedStateHandle.get<String>(KEY_TRIM_END).orEmpty(),
            selectedFormatId = savedStateHandle.get<String>(KEY_FORMAT_ID).orEmpty(),
            status = app.getString(R.string.status_idle),
            history = DownloadHistory.latest(app),
            ytDlpVersion = currentYtDlpLabel()
        )
    )
    val ui: StateFlow<DownloaderUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            MediaEngine.state.collect { engine ->
                _ui.update { it.copy(engine = engine) }
            }
        }
        viewModelScope.launch {
            runCatching { MediaEngine.ensureInitialized(app) }
        }
    }

    fun navigateTo(screen: AppScreen) {
        _screen.value = screen
    }

    fun navigateBack() {
        _screen.value = when (_screen.value) {
            AppScreen.Home -> AppScreen.Home
            AppScreen.Settings -> AppScreen.Home
            AppScreen.About -> AppScreen.Settings
        }
    }

    fun applyIncoming(value: String) {
        val trimmed = value.trim()
        if (trimmed.isBlank()) return
        cancelInspection()
        _screen.value = AppScreen.Home
        savedStateHandle[KEY_URL] = trimmed
        _ui.update {
            it.copy(
                url = trimmed,
                formats = emptyList(),
                selectedFormatId = "",
                title = "",
                durationSeconds = 0,
                showFormatPicker = false,
                status = app.getString(R.string.status_shared_link_ready)
            )
        }
    }

    fun onUrlChange(value: String) {
        cancelInspection()
        savedStateHandle[KEY_URL] = value
        _ui.update {
            it.copy(
                url = value,
                formats = emptyList(),
                selectedFormatId = "",
                title = "",
                durationSeconds = 0,
                showFormatPicker = false,
                status = app.getString(R.string.status_idle)
            )
        }
    }

    fun setAudio(audio: Boolean) {
        savedStateHandle[KEY_AUDIO] = audio
        _ui.update { state ->
            val selected = if (audio) {
                state.formats.firstOrNull { !it.hasVideo && it.hasAudio }?.id
                    ?: state.formats.firstOrNull { it.hasAudio }?.id.orEmpty()
            } else {
                state.formats.firstOrNull { it.hasVideo && it.hasAudio }?.id
                    ?: state.formats.firstOrNull { it.hasVideo }?.id.orEmpty()
            }
            state.copy(audio = audio, selectedFormatId = selected)
        }
    }

    fun setTrimStart(value: String) {
        val digits = value.filter(Char::isDigit)
        savedStateHandle[KEY_TRIM_START] = digits
        _ui.update { it.copy(trimStart = digits) }
    }

    fun setTrimEnd(value: String) {
        val digits = value.filter(Char::isDigit)
        savedStateHandle[KEY_TRIM_END] = digits
        _ui.update { it.copy(trimEnd = digits) }
    }

    fun selectFormat(formatId: String) {
        savedStateHandle[KEY_FORMAT_ID] = formatId
        _ui.update { it.copy(selectedFormatId = formatId, showFormatPicker = false) }
    }

    fun setShowFormatPicker(show: Boolean) {
        _ui.update { it.copy(showFormatPicker = show) }
    }

    fun refreshHistory() {
        _ui.update { it.copy(history = DownloadHistory.latest(app)) }
    }

    fun clearHistory() {
        DownloadHistory.clear(app)
        refreshHistory()
    }

    fun detectFormats(openPicker: Boolean = true) {
        val url = _ui.value.url.trim()
        if (!DownloadRules.isHttpUrl(url)) {
            _ui.update { it.copy(status = app.getString(R.string.error_invalid_url)) }
            return
        }
        cancelInspection()

        val processId = "inspect-${System.nanoTime()}"
        inspectProcessId = processId
        detectJob = viewModelScope.launch {
            _ui.update {
                it.copy(
                    detecting = true,
                    status = app.getString(R.string.status_inspecting),
                    showFormatPicker = false
                )
            }
            var timedOut = false
            try {
                val info = withTimeout(INSPECT_TIMEOUT_MILLIS) {
                    MediaEngine.inspect(app, url, processId)
                }
                // A newer inspection may have replaced this one while the blocking
                // yt-dlp process was finishing; never let stale output win.
                if (inspectProcessId != processId) return@launch
                val choices = info.formats.mapNotNull { format ->
                    val id = format.id.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val hasVideo = !format.videoCodec.isNullOrBlank() && format.videoCodec != "none"
                    val hasAudio = !format.audioCodec.isNullOrBlank() && format.audioCodec != "none"
                    if (!hasVideo && !hasAudio) return@mapNotNull null
                    FormatChoice(
                        id = id,
                        height = format.height,
                        fps = format.fps,
                        extension = format.extension,
                        videoCodec = format.videoCodec?.takeUnless { it == "none" },
                        audioCodec = format.audioCodec?.takeUnless { it == "none" },
                        sizeBytes = format.sizeBytes,
                        bitrateKbps = format.bitrateKbps,
                        hasVideo = hasVideo,
                        hasAudio = hasAudio,
                        note = format.note
                    )
                }.distinctBy { it.id }
                    .sortedWith(
                        compareByDescending<FormatChoice> { it.hasVideo }
                            .thenByDescending { it.height }
                            .thenByDescending { it.hasAudio }
                            .thenBy { it.id }
                    )

                if (choices.isEmpty()) {
                    _ui.update {
                        it.copy(
                            title = info.title,
                            durationSeconds = info.durationSeconds,
                            formats = emptyList(),
                            selectedFormatId = "",
                            status = app.getString(R.string.status_no_formats)
                        )
                    }
                } else {
                    val selected = choices.firstOrNull { it.hasVideo && it.hasAudio }?.id
                        ?: choices.first().id
                    savedStateHandle[KEY_FORMAT_ID] = selected
                    _ui.update {
                        it.copy(
                            title = info.title,
                            durationSeconds = info.durationSeconds,
                            formats = choices,
                            selectedFormatId = selected,
                            showFormatPicker = openPicker,
                            status = app.resources.getQuantityString(
                                R.plurals.status_formats_found,
                                choices.size,
                                choices.size
                            )
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                timedOut = true
                _ui.update { it.copy(status = app.getString(R.string.status_inspect_timeout)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        status = app.getString(
                            R.string.status_inspect_failed,
                            DownloadRules.friendlyErrorMessage(e.message)
                        )
                    )
                }
            } finally {
                if (timedOut) {
                    runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
                }
                if (inspectProcessId == processId) {
                    inspectProcessId = null
                    _ui.update { it.copy(detecting = false) }
                }
            }
        }
    }

    fun startDownload(context: Context) {
        val state = _ui.value
        val link = state.url.trim()
        if (!DownloadRules.isHttpUrl(link)) {
            _ui.update { it.copy(status = app.getString(R.string.error_invalid_url)) }
            return
        }
        val start = state.trimStart.toLongOrNull()
        val end = state.trimEnd.toLongOrNull()
        val invalidTrim = (state.trimStart.isNotBlank() || state.trimEnd.isNotBlank()) &&
            (start == null || end == null || start < 0 || end <= start)
        if (invalidTrim) {
            _ui.update { it.copy(status = app.getString(R.string.error_trim_range)) }
            return
        }

        val chosen = state.formats.firstOrNull { it.id == state.selectedFormatId }
        // If the user switched between audio and video after detection, never send
        // a source that cannot satisfy the requested output.
        val effective = when {
            chosen == null -> null
            state.audio && !chosen.hasAudio -> state.formats.firstOrNull { it.hasAudio }
            !state.audio && !chosen.hasVideo -> state.formats.firstOrNull { it.hasVideo }
            else -> chosen
        }
        val intent = Intent(context, DownloadService::class.java).apply {
            putExtra(DownloadService.EXTRA_URL, link)
            putExtra(DownloadService.EXTRA_AUDIO, state.audio)
            putExtra(DownloadService.EXTRA_FORMAT_ID, effective?.id.orEmpty())
            putExtra(DownloadService.EXTRA_FORMAT_HAS_AUDIO, effective?.hasAudio == true)
            putExtra(DownloadService.EXTRA_TRIM_START, state.trimStart)
            putExtra(DownloadService.EXTRA_TRIM_END, state.trimEnd)
        }
        ContextCompat.startForegroundService(context, intent)
        _ui.update { it.copy(status = app.getString(R.string.status_started)) }
        viewModelScope.launch {
            delay(HISTORY_REFRESH_DELAY_MILLIS)
            refreshHistory()
        }
    }

    fun retryEngine() {
        viewModelScope.launch {
            runCatching { MediaEngine.ensureInitialized(app) }
        }
    }

    fun updateYtDlp() {
        if (_ui.value.updatingYtDlp) return
        _ui.update {
            it.copy(
                updatingYtDlp = true,
                status = app.getString(R.string.status_updating_ytdlp)
            )
        }
        viewModelScope.launch {
            try {
                val result = MediaEngine.updateYtDlp(app)
                _ui.update {
                    it.copy(
                        status = result,
                        ytDlpVersion = currentYtDlpLabel()
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        status = app.getString(
                            R.string.status_update_failed,
                            DownloadRules.friendlyErrorMessage(e.message)
                        )
                    )
                }
            } finally {
                _ui.update { it.copy(updatingYtDlp = false) }
            }
        }
    }

    override fun onCleared() {
        detectJob?.cancel()
        inspectProcessId?.let { runCatching { YoutubeDL.getInstance().destroyProcessById(it) } }
        super.onCleared()
    }

    /**
     * Invalidates any running inspection when the URL changes or a new one starts.
     * The process ID check in detectFormats prevents stale output from applying.
     */
    private fun cancelInspection() {
        detectJob?.cancel()
        detectJob = null
        inspectProcessId?.let { id ->
            inspectProcessId = null
            runCatching { YoutubeDL.getInstance().destroyProcessById(id) }
        }
        if (_ui.value.detecting) {
            _ui.update { it.copy(detecting = false) }
        }
    }

    private fun currentYtDlpLabel(): String =
        YtDlpUpdater.installedTag(app)
            ?: MediaEngine.installedYtDlpVersion(app)
            ?: app.getString(R.string.ytdlp_bundled)

    private fun formatLabel(choice: FormatChoice): String {
        val resolution = when {
            choice.height > 0 -> "${choice.height}p"
            !choice.hasVideo -> app.getString(R.string.format_audio)
            else -> choice.note ?: app.getString(R.string.format_unknown)
        }
        val kind = when {
            choice.hasVideo && choice.hasAudio -> app.getString(R.string.format_video_audio)
            choice.hasVideo -> app.getString(R.string.format_video_only)
            else -> app.getString(R.string.format_audio_only)
        }
        val codecs = listOfNotNull(
            choice.extension,
            choice.videoCodec,
            choice.audioCodec
        ).distinct().joinToString(" / ")
        val fps = if (choice.fps > 0) " · ${choice.fps} fps" else ""
        val size = if (choice.sizeBytes > 0) {
            String.format(
                java.util.Locale.US,
                "%.1f MB",
                choice.sizeBytes / 1048576.0
            )
        } else {
            app.getString(R.string.format_size_unknown)
        }
        return "$resolution · $kind · $codecs$fps · $size"
    }

    fun labelFor(choice: FormatChoice): String = formatLabel(choice)

    companion object {
        private const val KEY_URL = "url"
        private const val KEY_AUDIO = "audio"
        private const val KEY_TRIM_START = "trim_start"
        private const val KEY_TRIM_END = "trim_end"
        private const val KEY_FORMAT_ID = "format_id"
        private const val INSPECT_TIMEOUT_MILLIS = 120_000L
        private const val HISTORY_REFRESH_DELAY_MILLIS = 750L
    }
}

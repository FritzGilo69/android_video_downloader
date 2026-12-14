package com.fritzzz.videodownloader

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.os.StatFs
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID

enum class AppScreen {
    Home,
    Search,
    Downloads,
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
    val note: String?,
    val directUrl: String = "",
    val mimeType: String = ""
)

data class DownloaderUiState(
    val url: String = "",
    val audio: Boolean = false,
    val fileMode: Boolean = false,
    val fileName: String = "",
    val detectedMode: DownloadMode? = null,
    val videoPreviewUrl: String = "",
    val audioPreviewUrl: String = "",
    val videoPreviewMimeType: String = "",
    val audioPreviewMimeType: String = "",
    val fileMimeType: String = "",
    val fileSizeBytes: Long = 0L,
    val qualityLimit: DefaultQuality = DefaultQuality.BestAvailable,
    val trimStart: String = "",
    val trimEnd: String = "",
    val exactCut: Boolean = false,
    val status: String = "",
    val title: String = "",
    val durationSeconds: Long = 0,
    val formats: List<FormatChoice> = emptyList(),
    val selectedFormatId: String = "",
    val showFormatPicker: Boolean = false,
    val detecting: Boolean = false,
    val updatingYtDlp: Boolean = false,
    val ytDlpUpdateAvailable: Boolean = false,
    val ytDlpUpdateStatus: String = "",
    val engine: EngineState = EngineState.Idle,
    val history: List<HistoryEntry> = emptyList(),
    val activeHistoryCount: Int = 0,
    val estimatedBytes: Long = 0L,
    val availableBytes: Long = 0L,
    val ytDlpVersion: String = ""
)

class DownloadViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {
    private val app: Application = application
    private var detectJob: Job? = null
    private var searchJob: Job? = null
    private var inspectProcessId: String? = null
    private var searchProcessId: String? = null
    private var pendingSearchDownload = false
    private val resetAfterCompletion = mutableSetOf<String>()

    private val _screen = MutableStateFlow(AppScreen.Home)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _search = MutableStateFlow(SearchUiState())
    val search: StateFlow<SearchUiState> = _search.asStateFlow()

    private val _ui = MutableStateFlow(
        DownloaderUiState(
            url = savedStateHandle.get<String>(KEY_URL).orEmpty(),
            audio = savedStateHandle.get<Boolean>(KEY_AUDIO)
                ?: AppSettings.defaultAudio.value,
            fileMode = savedStateHandle.get<Boolean>(KEY_FILE_MODE) ?: false,
            fileName = savedStateHandle.get<String>(KEY_FILE_NAME).orEmpty(),
            qualityLimit = runCatching {
                DefaultQuality.valueOf(
                    savedStateHandle.get<String>(KEY_QUALITY_LIMIT)
                        ?: AppSettings.defaultQuality.value.name
                )
            }.getOrDefault(AppSettings.defaultQuality.value),
            trimStart = savedStateHandle.get<String>(KEY_TRIM_START).orEmpty(),
            trimEnd = savedStateHandle.get<String>(KEY_TRIM_END).orEmpty(),
            exactCut = savedStateHandle.get<Boolean>(KEY_EXACT_CUT) ?: false,
            selectedFormatId = savedStateHandle.get<String>(KEY_FORMAT_ID).orEmpty(),
            status = app.getString(R.string.status_idle),
            history = DownloadHistory.latest(app),
            activeHistoryCount = DownloadHistory.activeCount(app),
            ytDlpVersion = currentYtDlpLabel(),
            ytDlpUpdateAvailable = YtDlpUpdater.cachedUpdateAvailable(app)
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
            DownloadHistory.changes.collect {
                refreshHistory()
            }
        }
        viewModelScope.launch {
            runCatching { MediaEngine.ensureInitialized(app) }
        }
        checkYtDlpUpdate()
    }

    fun navigateTo(screen: AppScreen) {
        _screen.value = screen
    }

    fun navigateBack() {
        _screen.value = when (_screen.value) {
            AppScreen.Home -> AppScreen.Home
            AppScreen.Search -> AppScreen.Home
            AppScreen.Downloads -> AppScreen.Home
            AppScreen.Settings -> AppScreen.Home
            AppScreen.About -> AppScreen.Settings
        }
    }

    fun setSearchQuery(value: String) {
        _search.update { it.copy(query = value, error = "") }
    }

    fun setSearchKind(kind: SearchKind) {
        searchJob?.cancel()
        searchProcessId?.let(MediaEngine::cancel)
        searchProcessId = null
        _search.update {
            it.copy(kind = kind, results = emptyList(), hasSearched = false, error = "")
        }
    }

    fun setSearchFilter(filter: SearchFilter) {
        searchJob?.cancel()
        searchProcessId?.let(MediaEngine::cancel)
        searchProcessId = null
        _search.update {
            it.copy(filter = filter, results = emptyList(), hasSearched = false, error = "")
        }
    }

    fun searchInternet() {
        val query = _search.value.query.trim()
        if (query.isBlank()) {
            _search.update { it.copy(error = app.getString(R.string.search_empty_query)) }
            return
        }
        searchJob?.cancel()
        searchProcessId?.let(MediaEngine::cancel)
        val processId = "search-${System.nanoTime()}"
        searchProcessId = processId
        searchJob = viewModelScope.launch {
            _search.update { it.copy(searching = true, error = "", hasSearched = true) }
            try {
                val results = SearchEngine.search(
                    app,
                    query,
                    _search.value.filter,
                    processId
                )
                if (searchProcessId == processId) {
                    _search.update { it.copy(results = results) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (searchProcessId == processId) {
                    _search.update {
                        it.copy(error = DownloadRules.friendlyErrorMessage(e.message, app.getString(R.string.error_unknown)))
                    }
                }
            } finally {
                if (searchProcessId == processId) {
                    searchProcessId = null
                    _search.update { it.copy(searching = false) }
                }
            }
        }
    }

    fun useSearchResult(result: SearchResult) {
        if (!DownloadRules.isHttpUrl(result.url)) return
        pendingSearchDownload = false
        applyIncoming(result.url)
        prepareSearchResultMode(result)
        navigateTo(AppScreen.Home)
        if (AppSettings.autoDetect.value) detectFormats(openPicker = false)
    }

    fun downloadSearchResult(result: SearchResult) {
        if (!DownloadRules.isHttpUrl(result.url)) return
        pendingSearchDownload = true
        applyIncoming(result.url)
        prepareSearchResultMode(result)
        detectFormats(openPicker = false)
        navigateTo(AppScreen.Downloads)
    }

    private fun prepareSearchResultMode(result: SearchResult) {
        when (result.type) {
            SearchResultType.Audio -> setAudio(true)
            SearchResultType.Video -> setAudio(false)
            SearchResultType.File,
            SearchResultType.Apk,
            SearchResultType.Exe -> setFileMode(true)
            SearchResultType.Web,
            SearchResultType.Unknown -> Unit
        }
    }

    fun applyIncoming(value: String) {
        val trimmed = value.trim()
        if (trimmed.isBlank()) return
        cancelInspection()
        _screen.value = AppScreen.Home
        savedStateHandle[KEY_URL] = trimmed
        savedStateHandle[KEY_FILE_NAME] = ""
        savedStateHandle[KEY_FILE_MODE] = false
        _ui.update {
            it.copy(
                url = trimmed,
                fileMode = false,
                fileName = "",
                detectedMode = null,
                videoPreviewUrl = "",
                audioPreviewUrl = "",
                videoPreviewMimeType = "",
                audioPreviewMimeType = "",
                fileMimeType = "",
                fileSizeBytes = 0L,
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
        pendingSearchDownload = false
        cancelInspection()
        savedStateHandle[KEY_URL] = value
        savedStateHandle[KEY_FILE_NAME] = ""
        savedStateHandle[KEY_FILE_MODE] = false
        _ui.update {
            it.copy(
                url = value,
                fileMode = false,
                fileName = "",
                detectedMode = null,
                videoPreviewUrl = "",
                audioPreviewUrl = "",
                videoPreviewMimeType = "",
                audioPreviewMimeType = "",
                fileMimeType = "",
                fileSizeBytes = 0L,
                formats = emptyList(),
                selectedFormatId = "",
                title = "",
                durationSeconds = 0,
                showFormatPicker = false,
                status = app.getString(R.string.status_idle)
            )
        }
    }

    fun setFileName(value: String) {
        val cleaned = value.take(180)
        savedStateHandle[KEY_FILE_NAME] = cleaned
        _ui.update { it.copy(fileName = cleaned) }
    }

    fun setQualityLimit(quality: DefaultQuality) {
        savedStateHandle[KEY_QUALITY_LIMIT] = quality.name
        _ui.update { state ->
            val next = state.copy(qualityLimit = quality)
            val selected = preferredFormat(next.formats, next.audio, quality)?.id.orEmpty()
            val preview = previewForSelection(
                next.formats,
                selected,
                next.audio,
                if (next.audio) next.audioPreviewUrl else next.videoPreviewUrl
            )
            next.copy(
                selectedFormatId = selected,
                videoPreviewUrl = if (next.audio) next.videoPreviewUrl else preview.first,
                audioPreviewUrl = if (next.audio) preview.first else next.audioPreviewUrl,
                videoPreviewMimeType = if (next.audio) {
                    next.videoPreviewMimeType
                } else {
                    preview.second
                },
                audioPreviewMimeType = if (next.audio) preview.second else next.audioPreviewMimeType,
                estimatedBytes = estimateBytes(
                    next,
                    next.formats.firstOrNull { it.id == selected }
                ),
                availableBytes = availableStorageBytes()
            )
        }
    }

    fun ensureTrimDefaults() {
        val duration = _ui.value.durationSeconds
        if (duration <= 0L) return
        if (_ui.value.trimStart.isBlank()) setTrimStart("0")
        if (_ui.value.trimEnd.isBlank()) setTrimEnd(duration.toString())
    }

    fun setAudio(audio: Boolean) {
        savedStateHandle[KEY_AUDIO] = audio
        savedStateHandle[KEY_FILE_MODE] = false
        _ui.update { state ->
            val selected = preferredFormat(state.formats, audio)?.id.orEmpty()
            savedStateHandle[KEY_FORMAT_ID] = selected
            val preview = previewForSelection(
                state.formats,
                selected,
                audio,
                if (audio) state.audioPreviewUrl else state.videoPreviewUrl
            )
            val next = state.copy(
                audio = audio,
                fileMode = false,
                selectedFormatId = selected,
                videoPreviewUrl = if (audio) state.videoPreviewUrl else preview.first,
                audioPreviewUrl = if (audio) preview.first else state.audioPreviewUrl,
                videoPreviewMimeType = if (audio) state.videoPreviewMimeType else preview.second,
                audioPreviewMimeType = if (audio) preview.second else state.audioPreviewMimeType
            )
            next.copy(
                estimatedBytes = estimateBytes(
                    next,
                    next.formats.firstOrNull { it.id == selected }
                ),
                availableBytes = availableStorageBytes()
            )
        }
    }

    fun setFileMode(enabled: Boolean) {
        savedStateHandle[KEY_FILE_MODE] = enabled
        if (enabled) savedStateHandle[KEY_AUDIO] = false
        _ui.update {
            val next = it.copy(fileMode = enabled, audio = false, selectedFormatId = "")
            next.copy(
                estimatedBytes = estimateBytes(next, null),
                availableBytes = availableStorageBytes()
            )
        }
    }

    fun setTrimStart(value: String) {
        val cleaned = value.filter { it.isDigit() || it == ':' }.take(10)
        savedStateHandle[KEY_TRIM_START] = cleaned
        _ui.update { it.copy(trimStart = cleaned) }
    }

    fun setTrimEnd(value: String) {
        val cleaned = value.filter { it.isDigit() || it == ':' }.take(10)
        savedStateHandle[KEY_TRIM_END] = cleaned
        _ui.update { it.copy(trimEnd = cleaned) }
    }

    fun setExactCut(enabled: Boolean) {
        savedStateHandle[KEY_EXACT_CUT] = enabled
        _ui.update { it.copy(exactCut = enabled) }
    }

    fun cancelDetection() {
        cancelInspection()
        _ui.update { it.copy(status = app.getString(R.string.status_idle)) }
    }

    fun selectFormat(formatId: String) {
        savedStateHandle[KEY_FORMAT_ID] = formatId
        _ui.update {
            val next = it.copy(selectedFormatId = formatId, showFormatPicker = false)
            next.copy(
                estimatedBytes = estimateBytes(
                    next,
                    next.formats.firstOrNull { choice -> choice.id == formatId }
                ),
                availableBytes = availableStorageBytes()
            )
        }
    }

    fun setShowFormatPicker(show: Boolean) {
        _ui.update { it.copy(showFormatPicker = show) }
    }

    fun refreshHistory() {
        val history = DownloadHistory.latest(app)
        val resetId = resetAfterCompletion.firstOrNull { id ->
            history.firstOrNull { it.id == id }?.status == DownloadStatuses.COMPLETED
        }
        resetAfterCompletion.removeAll { id ->
            val match = history.firstOrNull { it.id == id }
            match != null && !DownloadStatuses.isActive(match.status) && id != resetId
        }
        if (resetId != null &&
            DownloadRules.sourceUrlForStorage(_ui.value.url) ==
            history.first { it.id == resetId }.sourceUrl
        ) {
            resetAfterCompletion.remove(resetId)
            resetForm(app.getString(R.string.status_download_complete))
        }
        _ui.update {
            it.copy(
                history = history,
                activeHistoryCount = DownloadHistory.activeCount(app),
                availableBytes = availableStorageBytes()
            )
        }
    }

    fun clearHistory() {
        if (DownloadHistory.activeCount(app) > 0) {
            refreshHistory()
            return
        }
        DownloadHistory.clear(app)
        refreshHistory()
    }

    fun pauseDownload(context: Context, id: String) = sendControl(
        context,
        DownloadService.ACTION_PAUSE_DOWNLOAD,
        id
    )

    fun resumeDownload(context: Context, entry: HistoryEntry) {
        startStoredDownload(context, entry, reuseId = true)
    }

    fun redownload(entry: HistoryEntry) {
        val source = entry.sourceUrl.takeIf(DownloadRules::isHttpUrl) ?: return
        applyIncoming(source)
        detectFormats()
    }

    fun deleteDownload(context: Context, entry: HistoryEntry) = sendControl(
        context,
        DownloadService.ACTION_DELETE_DOWNLOAD,
        entry.id
    )

    private fun sendControl(context: Context, action: String, id: String) {
        val intent = Intent(context, DownloadService::class.java)
            .setAction(action)
            .putExtra(DownloadService.EXTRA_DOWNLOAD_ID, id)
        context.startService(intent)
        viewModelScope.launch {
            delay(250L)
            refreshHistory()
        }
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
                        note = format.note,
                        directUrl = format.directUrl,
                        mimeType = format.mimeType
                    )
                }.groupBy { choice ->
                    if (!choice.hasVideo) {
                        "audio-${choice.bitrateKbps}-${choice.extension}-${choice.audioCodec}"
                    } else {
                        "video-${choice.height}-${choice.fps}-${choice.extension}-" +
                            "${choice.videoCodec}-${choice.audioCodec}"
                    }
                }.values.map { group ->
                    group.maxWithOrNull(
                        compareBy<FormatChoice> { it.hasAudio }
                            .thenBy { it.sizeBytes }
                            .thenBy { it.bitrateKbps }
                    ) ?: group.first()
                }
                    .sortedWith(
                        compareByDescending<FormatChoice> { it.hasVideo }
                            .thenByDescending { it.height }
                            .thenByDescending { it.hasAudio }
                            .thenBy { it.id }
                    )

                val suggestedFileName = _ui.value.fileName.ifBlank {
                    DownloadRules.sanitizeFileName(info.title)
                }
                if (_ui.value.fileName.isBlank()) {
                    savedStateHandle[KEY_FILE_NAME] = suggestedFileName
                }
                val sourceIsAudio = choices.none { choice -> choice.hasVideo }
                if (sourceIsAudio) {
                    savedStateHandle[KEY_AUDIO] = true
                }

                if (choices.isEmpty()) {
                    val directFile = runCatching {
                        withContext(kotlinx.coroutines.Dispatchers.IO) { inspectRemoteFile(url) }
                    }.getOrNull()
                    if (directFile != null) {
                        savedStateHandle[KEY_FILE_MODE] = true
                        savedStateHandle[KEY_AUDIO] = false
                        savedStateHandle[KEY_FILE_NAME] = directFile.fileName
                        _ui.update {
                            it.copy(
                                fileMode = true,
                                audio = false,
                                detectedMode = DownloadMode.File,
                                fileName = directFile.fileName,
                                title = directFile.fileName,
                                fileMimeType = directFile.mimeType,
                                fileSizeBytes = directFile.sizeBytes,
                                videoPreviewUrl = "",
                                audioPreviewUrl = "",
                                formats = emptyList(),
                                selectedFormatId = "",
                                estimatedBytes = directFile.sizeBytes,
                                availableBytes = availableStorageBytes(),
                                status = app.getString(R.string.status_file_detected)
                            )
                        }
                    } else {
                        _ui.update {
                            it.copy(
                                title = info.title,
                                detectedMode = if (info.videoPreviewUrl.isNotBlank()) {
                                    DownloadMode.Video
                                } else {
                                    DownloadMode.Audio
                                },
                                audio = sourceIsAudio,
                                videoPreviewUrl = info.videoPreviewUrl,
                                audioPreviewUrl = info.audioPreviewUrl,
                                videoPreviewMimeType = info.videoPreviewMimeType,
                                audioPreviewMimeType = info.audioPreviewMimeType,
                                fileMode = false,
                                fileName = suggestedFileName,
                                durationSeconds = info.durationSeconds,
                                formats = emptyList(),
                                selectedFormatId = "",
                                status = app.getString(R.string.status_no_formats)
                            )
                        }
                    }
                } else {
                    val selectionIsAudio = _ui.value.audio || sourceIsAudio
                    val selected = preferredFormat(choices, selectionIsAudio)?.id
                        ?: choices.first().id
                    val videoPreview = previewForSelection(
                        choices,
                        selected,
                        false,
                        info.videoPreviewUrl
                    )
                    val audioPreview = previewForSelection(
                        choices,
                        selected,
                        selectionIsAudio,
                        info.audioPreviewUrl
                    )
                    savedStateHandle[KEY_FORMAT_ID] = selected
                    _ui.update {
                        it.copy(
                            title = info.title,
                            detectedMode = if (choices.any { choice -> choice.hasVideo }) {
                                DownloadMode.Video
                            } else {
                                DownloadMode.Audio
                            },
                            audio = selectionIsAudio,
                            videoPreviewUrl = videoPreview.first,
                            audioPreviewUrl = audioPreview.first,
                            videoPreviewMimeType = videoPreview.second
                                .ifBlank { info.videoPreviewMimeType },
                            audioPreviewMimeType = audioPreview.second
                                .ifBlank { info.audioPreviewMimeType },
                            fileMimeType = "",
                            fileSizeBytes = choices.maxOfOrNull { choice -> choice.sizeBytes } ?: 0L,
                            fileMode = false,
                            fileName = suggestedFileName,
                            durationSeconds = info.durationSeconds,
                            formats = choices,
                            selectedFormatId = selected,
                            estimatedBytes = estimateBytes(
                                it,
                                choices.firstOrNull { choice -> choice.id == selected }
                            ),
                            availableBytes = availableStorageBytes(),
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
                if (inspectProcessId != processId) return@launch
                val file = runCatching {
                    withContext(kotlinx.coroutines.Dispatchers.IO) { inspectRemoteFile(url) }
                }.getOrNull()
                if (file != null) {
                    savedStateHandle[KEY_FILE_MODE] = true
                    savedStateHandle[KEY_AUDIO] = false
                    savedStateHandle[KEY_FILE_NAME] = file.fileName
                    _ui.update {
                        it.copy(
                            fileMode = true,
                            audio = false,
                            detectedMode = DownloadMode.File,
                            fileName = file.fileName,
                            title = file.fileName,
                            fileMimeType = file.mimeType,
                            fileSizeBytes = file.sizeBytes,
                            videoPreviewUrl = "",
                            audioPreviewUrl = "",
                            formats = emptyList(),
                            selectedFormatId = "",
                            estimatedBytes = file.sizeBytes,
                            availableBytes = availableStorageBytes(),
                            status = app.getString(R.string.status_file_detected)
                        )
                    }
                } else {
                    _ui.update {
                        it.copy(
                            status = app.getString(
                                R.string.status_inspect_failed,
                                DownloadRules.friendlyErrorMessage(e.message, app.getString(R.string.error_unknown))
                            )
                        )
                    }
                }
            } finally {
                if (timedOut) {
                    runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
                }
                if (inspectProcessId == processId) {
                    inspectProcessId = null
                    _ui.update { it.copy(detecting = false) }
                    if (pendingSearchDownload) {
                        val detected = _ui.value.detectedMode != null
                        pendingSearchDownload = false
                        if (detected) startDownload(app)
                    }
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
        val trimError = if (!state.fileMode) {
            runCatching { DownloadRules.parseTrimRange(state.trimStart, state.trimEnd) }.exceptionOrNull()
        } else null
        if (trimError != null) {
            val localized = (trimError as? TrimRangeException)
                ?.let { DownloadStatusText.trimErrorRes(it.error) }
                ?.let(app::getString)
                ?: trimError.message
                ?: app.getString(R.string.error_trim_range)
            _ui.update { it.copy(status = localized) }
            return
        }

        val chosen = state.formats.firstOrNull { it.id == state.selectedFormatId }
        val effective = when {
            state.fileMode || chosen == null -> null
            state.audio && !chosen.hasAudio -> state.formats.firstOrNull { it.hasAudio }
            !state.audio && !chosen.hasVideo -> state.formats.firstOrNull { it.hasVideo }
            else -> chosen
        }
        val mode = when {
            state.fileMode -> DownloadMode.File
            state.audio -> DownloadMode.Audio
            else -> DownloadMode.Video
        }
        val estimatedBytes = estimateBytes(state, effective)
        val availableBytes = availableStorageBytes()
        val requiredBytes = if (estimatedBytes > 0) {
            val scaled = if (mode == DownloadMode.Audio) {
                saturatedMultiply(estimatedBytes, 2L)
            } else {
                saturatedMultiply(estimatedBytes, 3L) / 2L
            }
            saturatedAdd(scaled, MIN_FREE_BYTES)
        } else MIN_FREE_BYTES
        if (availableBytes > 0 && availableBytes < requiredBytes) {
            _ui.update {
                it.copy(
                    availableBytes = availableBytes,
                    estimatedBytes = estimatedBytes,
                    status = app.getString(R.string.error_storage_low)
                )
            }
            return
        }

        val spec = DownloadSpec(
            id = UUID.randomUUID().toString(),
            url = link,
            mode = mode,
            formatId = effective?.id.orEmpty(),
            formatHasAudio = effective?.hasAudio == true,
            maxHeight = state.qualityLimit.maxHeight,
            destinationUri = AppSettings.destinationUri(
                when (mode) {
                    DownloadMode.Video -> DestinationKind.Video
                    DownloadMode.Audio -> DestinationKind.Audio
                    DownloadMode.File -> DestinationKind.File
                }
            ),
            trimStart = if (mode == DownloadMode.File) "" else state.trimStart,
            trimEnd = if (mode == DownloadMode.File) "" else state.trimEnd,
            exactCut = if (mode == DownloadMode.File) false else state.exactCut,
            fileName = DownloadRules.sanitizeFileName(state.fileName).ifBlank {
                DownloadRules.sanitizeFileName(state.title)
            },
            estimatedBytes = estimatedBytes
        )
        DownloadHistory.create(app, spec)
        resetAfterCompletion += spec.id
        startService(context, spec)
        navigateTo(AppScreen.Downloads)
        _ui.update {
            it.copy(
                status = app.getString(R.string.status_started),
                estimatedBytes = estimatedBytes,
                availableBytes = availableBytes
            )
        }
        viewModelScope.launch {
            delay(HISTORY_REFRESH_DELAY_MILLIS)
            refreshHistory()
        }
    }

    private fun startStoredDownload(context: Context, entry: HistoryEntry, reuseId: Boolean) {
        val stored = DownloadHistory.run { entry.toSpec() } ?: return
        val spec = stored.copy(id = if (reuseId) stored.id else UUID.randomUUID().toString())
        if (!reuseId) DownloadHistory.create(app, spec)
        resetAfterCompletion += spec.id
        startService(context, spec)
        navigateTo(AppScreen.Downloads)
        _ui.update { it.copy(status = app.getString(R.string.status_started)) }
    }

    private fun startService(context: Context, spec: DownloadSpec) {
        val intent = Intent(context, DownloadService::class.java).apply {
            putExtra(DownloadService.EXTRA_DOWNLOAD_ID, spec.id)
            putExtra(DownloadService.EXTRA_URL, spec.url)
            putExtra(DownloadService.EXTRA_MODE, spec.mode.name)
            putExtra(DownloadService.EXTRA_FORMAT_ID, spec.formatId)
            putExtra(DownloadService.EXTRA_FORMAT_HAS_AUDIO, spec.formatHasAudio)
            putExtra(DownloadService.EXTRA_MAX_HEIGHT, spec.maxHeight ?: 0)
            putExtra(DownloadService.EXTRA_DESTINATION_URI, spec.destinationUri)
            putExtra(DownloadService.EXTRA_TRIM_START, spec.trimStart)
            putExtra(DownloadService.EXTRA_TRIM_END, spec.trimEnd)
            putExtra(DownloadService.EXTRA_EXACT_CUT, spec.exactCut)
            putExtra(DownloadService.EXTRA_FILE_NAME, spec.fileName)
            putExtra(DownloadService.EXTRA_ESTIMATED_BYTES, spec.estimatedBytes)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    private fun resetForm(message: String) {
        savedStateHandle[KEY_URL] = ""
        savedStateHandle[KEY_FILE_NAME] = ""
        savedStateHandle[KEY_TRIM_START] = ""
        savedStateHandle[KEY_TRIM_END] = ""
        savedStateHandle[KEY_FORMAT_ID] = ""
        _ui.update {
            it.copy(
                url = "",
                fileName = "",
                trimStart = "",
                trimEnd = "",
                title = "",
                durationSeconds = 0,
                detectedMode = null,
                videoPreviewUrl = "",
                audioPreviewUrl = "",
                videoPreviewMimeType = "",
                audioPreviewMimeType = "",
                fileMimeType = "",
                fileSizeBytes = 0L,
                formats = emptyList(),
                selectedFormatId = "",
                showFormatPicker = false,
                status = message,
                estimatedBytes = 0L
            )
        }
    }

    private fun estimateBytes(state: DownloaderUiState, selected: FormatChoice?): Long {
        if (state.fileMode) return state.fileSizeBytes
        if (selected?.sizeBytes?.let { it > 0 } == true) return selected.sizeBytes
        if (state.audio && state.durationSeconds > 0) {
            return saturatedMultiply(state.durationSeconds, 320_000L) / 8L
        }
        return state.formats
            .filter { it.hasVideo && (selected == null || it.height == selected.height) }
            .fold(0L) { total, choice -> saturatedAdd(total, choice.sizeBytes.coerceAtLeast(0L)) }
            .takeIf { it > 0 }
            ?: 0L
    }

    private fun saturatedMultiply(value: Long, factor: Long): Long = when {
        value <= 0L || factor <= 0L -> 0L
        value > Long.MAX_VALUE / factor -> Long.MAX_VALUE
        else -> value * factor
    }

    private fun saturatedAdd(left: Long, right: Long): Long = when {
        left >= Long.MAX_VALUE - right -> Long.MAX_VALUE
        else -> left + right
    }

    private fun availableStorageBytes(): Long = runCatching {
        StatFs(Environment.getExternalStorageDirectory().path).availableBytes
    }.getOrDefault(0L)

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
                        ytDlpVersion = currentYtDlpLabel(),
                        ytDlpUpdateAvailable = false,
                        ytDlpUpdateStatus = result
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        status = app.getString(
                            R.string.status_update_failed,
                            DownloadRules.friendlyErrorMessage(e.message, app.getString(R.string.error_unknown))
                        ),
                        ytDlpUpdateAvailable = true,
                        ytDlpUpdateStatus = app.getString(R.string.engine_update_failed)
                    )
                }
            } finally {
                _ui.update { it.copy(updatingYtDlp = false) }
            }
        }
    }

    private fun checkYtDlpUpdate() {
        viewModelScope.launch {
            runCatching { YtDlpUpdater.checkForUpdate(app) }
                .onSuccess { result ->
                    _ui.update {
                        it.copy(
                            ytDlpUpdateAvailable = result.updateAvailable,
                            ytDlpUpdateStatus = if (result.updateAvailable) {
                                app.getString(R.string.engine_update_available, result.latestName)
                            } else {
                                app.getString(R.string.engine_up_to_date)
                            }
                        )
                    }
                }
        }
    }

    override fun onCleared() {
        detectJob?.cancel()
        inspectProcessId?.let { runCatching { YoutubeDL.getInstance().destroyProcessById(it) } }
        searchJob?.cancel()
        searchProcessId?.let(MediaEngine::cancel)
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

    private data class RemoteFileInfo(
        val fileName: String,
        val mimeType: String,
        val sizeBytes: Long
    )

    private fun inspectRemoteFile(url: String): RemoteFileInfo? {
        fun probe(method: String, range: String? = null): RemoteFileInfo? {
            val connection = (java.net.URL(url).openConnection() as java.net.HttpURLConnection)
                .apply {
                    requestMethod = method
                    connectTimeout = 15_000
                    readTimeout = 15_000
                    instanceFollowRedirects = true
                    useCaches = false
                    if (range != null) setRequestProperty("Range", range)
                }
            return try {
                if (connection.responseCode !in 200..399) return null
                val mime = connection.contentType?.substringBefore(';').orEmpty()
                val headerName = connection.getHeaderField("Content-Disposition")
                    ?.let { header ->
                        Regex(
                            "filename\\*?=(?:UTF-8''|\\\")?([^;\\\"]+)",
                            RegexOption.IGNORE_CASE
                        ).find(header)?.groupValues?.getOrNull(1)
                            ?.let { java.net.URLDecoder.decode(it.trim(), "UTF-8") }
                    }
                val pathName = runCatching { java.net.URL(url).path.substringAfterLast('/') }
                    .getOrDefault("")
                val name = DownloadRules.sanitizeFileName(headerName ?: pathName)
                    .ifBlank { "download.bin" }
                val pathHasExtension = pathName.substringAfterLast('.', "").isNotBlank()
                val looksLikeHtmlPage = mime.startsWith("text/html") && !pathHasExtension
                val size = connection.getHeaderField("Content-Range")
                    ?.substringAfterLast('/')
                    ?.toLongOrNull()
                    ?: connection.contentLengthLong.coerceAtLeast(0L)
                if (looksLikeHtmlPage ||
                    (mime.isBlank() && pathName.isBlank() && size <= 0L)
                ) null else RemoteFileInfo(
                    fileName = name,
                    mimeType = mime.ifBlank { "application/octet-stream" },
                    sizeBytes = size
                )
            } finally {
                runCatching { connection.inputStream.close() }
                connection.disconnect()
            }
        }

        return probe("HEAD") ?: probe("GET", "bytes=0-0")
    }

    private fun currentYtDlpLabel(): String =
        YtDlpUpdater.installedTag(app)
            ?: MediaEngine.installedYtDlpVersion(app)
            ?: app.getString(R.string.ytdlp_bundled)

    private fun preferredFormat(
        choices: List<FormatChoice>,
        audio: Boolean,
        quality: DefaultQuality = _ui.value.qualityLimit
    ): FormatChoice? {
        val eligible = choices.filter { if (audio) it.hasAudio else it.hasVideo }
        if (eligible.isEmpty()) return null

        if (audio) {
            return eligible
                .filter { !it.hasVideo }
                .maxWithOrNull(
                    compareBy<FormatChoice> { it.bitrateKbps }
                        .thenBy { it.sizeBytes }
                )
                ?: eligible.maxWithOrNull(
                    compareBy<FormatChoice> { it.bitrateKbps }
                        .thenBy { it.sizeBytes }
                )
        }

        val maxHeight = quality.maxHeight
        val comparator = compareBy<FormatChoice> { it.height }
            .thenBy { it.hasAudio }
            .thenBy { it.extension.equals("mp4", ignoreCase = true) }
            .thenBy { it.videoCodec?.startsWith("avc", ignoreCase = true) == true }
        return eligible
            .filter { maxHeight == null || it.height <= 0 || it.height <= maxHeight }
            .maxWithOrNull(comparator)
            ?: eligible.maxWithOrNull(comparator)
    }

    private fun previewForSelection(
        choices: List<FormatChoice>,
        selectedId: String,
        audio: Boolean,
        fallbackUrl: String
    ): Pair<String, String> {
        val selected = choices.firstOrNull { it.id == selectedId }
        val candidate = if (audio) {
            selected?.takeIf { it.hasAudio && !it.hasVideo }
                ?: choices.filter { it.hasAudio && !it.hasVideo }
                    .maxWithOrNull(
                        compareBy<FormatChoice> { it.bitrateKbps }.thenBy { it.sizeBytes }
                    )
        } else {
            selected?.takeIf { it.hasVideo && it.directUrl.isNotBlank() }
                ?: choices.filter { it.hasVideo && it.directUrl.isNotBlank() }
                    .maxWithOrNull(
                        compareBy<FormatChoice> { it.height }.thenBy { it.bitrateKbps }
                    )
        }
        return if (candidate?.directUrl?.isNotBlank() == true) {
            candidate.directUrl to candidate.mimeType
        } else {
            fallbackUrl to ""
        }
    }

    private fun formatLabel(choice: FormatChoice): String {
        val resolution = when {
            choice.height > 0 -> "${choice.height}p"
            !choice.hasVideo -> app.getString(R.string.format_audio)
            else -> choice.note ?: app.getString(R.string.format_unknown)
        }
        val kind = when {
            choice.hasVideo -> app.getString(R.string.format_video_audio)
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
        private const val KEY_FILE_MODE = "file_mode"
        private const val KEY_FILE_NAME = "file_name"
        private const val KEY_TRIM_START = "trim_start"
        private const val KEY_TRIM_END = "trim_end"
        private const val KEY_EXACT_CUT = "exact_cut"
        private const val KEY_FORMAT_ID = "format_id"
        private const val KEY_QUALITY_LIMIT = "quality_limit"
        private const val INSPECT_TIMEOUT_MILLIS = 120_000L
        private const val HISTORY_REFRESH_DELAY_MILLIS = 750L
        private const val MIN_FREE_BYTES = 128L * 1024L * 1024L
    }
}

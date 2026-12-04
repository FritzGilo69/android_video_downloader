package com.fritzzz.videodownloader

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MediaExtractionRepository {
    fun previewPlaylist(url: String): PlaylistPreview = PlaylistPreviewer.inspect(url)
    fun inspectWithNewPipe(url: String): NewPipeMediaInfo = NewPipeMetadataFallback.inspect(url)

    suspend fun inspectMedia(context: Context, url: String): MediaInspectionResult = withContext(Dispatchers.IO) {
        val engineStatus = runCatching { YtDlpEngine.ensureReady(context.applicationContext) }
            .getOrElse { "yt-dlp unavailable: ${DownloadRules.safeErrorMessage(it.message)}" }
        try {
            val info = YoutubeDL.getInstance().getInfo(url)
            val isLive = MediaExtractionRules.isManifestOnlyLive(
                info.duration, info.formats.orEmpty().map { it.manifestUrl }
            )
            val formats = if (isLive) emptyList() else info.formats.orEmpty().mapNotNull { f ->
                val id = f.formatId ?: return@mapNotNull null
                val hasVideo = !f.vcodec.isNullOrBlank() && f.vcodec != "none"
                val hasAudio = !f.acodec.isNullOrBlank() && f.acodec != "none"
                if (!hasVideo && !hasAudio) return@mapNotNull null
                val kind = when {
                    hasVideo && hasAudio -> "Video + audio"
                    hasVideo -> "Video only"
                    else -> "Audio only"
                }
                val resolution = if (f.height > 0) "${f.height}p" else f.formatNote ?: "audio"
                val codecs = listOfNotNull(
                    f.ext, f.vcodec?.takeUnless { it == "none" }, f.acodec?.takeUnless { it == "none" }
                ).distinct().joinToString(" / ")
                FormatChoice(
                    id, "$resolution · $kind", f.height, hasVideo, hasAudio,
                    f.ext.orEmpty().uppercase(), codecs, f.fps,
                    DownloadRules.formatFileSize(f.fileSize, f.fileSizeApproximate)
                )
            }.distinctBy { it.id }.sortedWith(
                compareByDescending<FormatChoice> { it.height }.thenByDescending { it.hasAudio }
            )
            val recommended = formats.firstOrNull { it.hasVideo && it.hasAudio }?.id
                ?: formats.filter { it.hasVideo }.maxByOrNull { it.height }?.id.orEmpty()
            val quality = context.getSharedPreferences("vidsave_preferences", Context.MODE_PRIVATE)
                .getString("default_quality", "Best")
            val preferredHeight = when (quality) { "1080p" -> 1080; "720p" -> 720; "480p" -> 480; else -> 0 }
            val preferred = if (preferredHeight > 0) formats.filter { it.hasVideo }
                .minByOrNull { kotlin.math.abs(it.height - preferredHeight) }?.id else null
            MediaInspectionResult(
                title = info.title.orEmpty(),
                thumbnailUrl = info.thumbnail?.takeIf { it.startsWith("https://") },
                uploader = info.uploader.orEmpty(),
                durationSeconds = info.duration,
                formats = formats,
                recommendedFormat = recommended,
                selectedFormat = preferred ?: recommended.ifBlank { formats.firstOrNull()?.id.orEmpty() },
                isLive = isLive,
                engineStatus = engineStatus
            )
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            val fallback = runCatching { inspectWithNewPipe(url) }.getOrNull()
                ?: throw IllegalStateException(
                    "Could not inspect this link with yt-dlp or NewPipe: " +
                        DownloadRules.safeErrorMessage(error.message ?: "unsupported source"), error
                )
            MediaInspectionResult(
                title = fallback.title, thumbnailUrl = fallback.thumbnailUrl,
                uploader = fallback.uploader, durationSeconds = fallback.durationSeconds,
                formats = emptyList(), recommendedFormat = "", selectedFormat = "",
                isLive = fallback.isLive, usedNewPipeFallback = true, engineStatus = engineStatus
            )
        }
    }
}

data class FormatChoice(
    val id: String, val label: String, val height: Int, val hasVideo: Boolean,
    val hasAudio: Boolean, val extension: String, val codecs: String, val fps: Int,
    val sizeLabel: String
)

data class MediaInspectionResult(
    val title: String, val thumbnailUrl: String?, val uploader: String,
    val durationSeconds: Int, val formats: List<FormatChoice>,
    val recommendedFormat: String, val selectedFormat: String, val isLive: Boolean,
    val usedNewPipeFallback: Boolean = false, val engineStatus: String = ""
)

data class MediaInspectionUiState(
    val isLoading: Boolean = false, val sourceUrl: String = "",
    val result: MediaInspectionResult? = null, val error: String? = null
)

class MediaInspectionViewModel(
    private val repository: MediaExtractionRepository = MediaExtractionRepository()
) : ViewModel() {
    private val mutableState = MutableStateFlow(MediaInspectionUiState())
    val state: StateFlow<MediaInspectionUiState> = mutableState
    private var inspectionJob: Job? = null

    fun inspect(context: Context, url: String) {
        inspectionJob?.cancel()
        mutableState.value = MediaInspectionUiState(isLoading = true, sourceUrl = url)
        inspectionJob = viewModelScope.launch {
            try {
                val result = repository.inspectMedia(context.applicationContext, url)
                mutableState.value = MediaInspectionUiState(sourceUrl = url, result = result)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.value = MediaInspectionUiState(
                    sourceUrl = url,
                    error = DownloadRules.safeErrorMessage(error.message ?: "unsupported source")
                )
            }
        }
    }
}

data class PlaylistPreviewUiState(
    val isLoading: Boolean = false, val sourceUrl: String = "",
    val preview: PlaylistPreview? = null, val error: String? = null
)

class PlaylistPreviewViewModel(
    private val repository: MediaExtractionRepository = MediaExtractionRepository()
) : ViewModel() {
    private val mutableState = MutableStateFlow(PlaylistPreviewUiState())
    val state: StateFlow<PlaylistPreviewUiState> = mutableState

    fun preview(url: String) {
        mutableState.value = PlaylistPreviewUiState(isLoading = true, sourceUrl = url)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { repository.previewPlaylist(url) } }
            mutableState.value = result.fold(
                onSuccess = { PlaylistPreviewUiState(sourceUrl = url, preview = it) },
                onFailure = {
                    PlaylistPreviewUiState(
                        sourceUrl = url, error = DownloadRules.safeErrorMessage(it.message)
                    )
                }
            )
        }
    }
}

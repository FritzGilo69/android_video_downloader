package com.fritzzz.videodownloader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Owns media extraction data access. UI code should not call extractor engines directly.
 */
class MediaExtractionRepository {
    fun previewPlaylist(url: String): PlaylistPreview = PlaylistPreviewer.inspect(url)

    fun inspectWithNewPipe(url: String): NewPipeMediaInfo = NewPipeMetadataFallback.inspect(url)
}

data class PlaylistPreviewUiState(
    val isLoading: Boolean = false,
    val sourceUrl: String = "",
    val preview: PlaylistPreview? = null,
    val error: String? = null
)

/**
 * ViewModel for playlist preview/selection preparation. Queue selection remains UI state;
 * the ViewModel owns the asynchronous extraction and survives configuration changes.
 */
class PlaylistPreviewViewModel(
    private val repository: MediaExtractionRepository = MediaExtractionRepository()
) : ViewModel() {
    private val mutableState = MutableStateFlow(PlaylistPreviewUiState())
    val state: StateFlow<PlaylistPreviewUiState> = mutableState

    fun preview(url: String) {
        mutableState.value = PlaylistPreviewUiState(isLoading = true, sourceUrl = url)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { repository.previewPlaylist(url) }
            }
            mutableState.value = result.fold(
                onSuccess = { PlaylistPreviewUiState(sourceUrl = url, preview = it) },
                onFailure = {
                    PlaylistPreviewUiState(
                        sourceUrl = url,
                        error = DownloadRules.safeErrorMessage(it.message)
                    )
                }
            )
        }
    }
}

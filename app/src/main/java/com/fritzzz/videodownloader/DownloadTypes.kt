package com.fritzzz.videodownloader

enum class DownloadMode {
    Video,
    Audio,
    File
}

object DownloadStatuses {
    const val QUEUED = "Queued"
    const val DOWNLOADING = "Downloading"
    const val PAUSED = "Paused"
    const val COMPLETED = "Completed"
    const val CANCELLED = "Cancelled"
    const val INTERRUPTED = "Interrupted before completion"
    const val FAILED = "Failed"

    fun isActive(status: String): Boolean = status == QUEUED ||
        status == DOWNLOADING ||
        status == PAUSED ||
        status == INTERRUPTED

    fun failed(reason: String): String = "$FAILED: $reason"

    fun isFailed(status: String): Boolean = status.startsWith(FAILED)
}

data class DownloadSpec(
    val id: String,
    val url: String,
    val mode: DownloadMode,
    val formatId: String = "",
    val formatHasAudio: Boolean = false,
    val maxHeight: Int? = null,
    val destinationUri: String = "",
    val trimStart: String = "",
    val trimEnd: String = "",
    val exactCut: Boolean = false,
    val fileName: String = "",
    val estimatedBytes: Long = 0L
)

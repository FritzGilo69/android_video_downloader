package com.fritzzz.videodownloader

import java.net.URI

data class TrimRange(val startSeconds: Long, val endSeconds: Long)

object DownloadRules {
    private val mediaExtensions = setOf(
        "mp4", "m4v", "mkv", "webm", "mov", "avi", "flv", "3gp",
        "mp3", "m4a", "aac", "opus", "ogg", "oga", "wav", "flac"
    )

    fun isHttpUrl(value: String): Boolean {
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return false
        return (uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)) &&
            !uri.host.isNullOrBlank()
    }

    fun extractHttpUrl(text: String): String? {
        val candidate = Regex("https?://[^\\s<>\\\"']+", RegexOption.IGNORE_CASE)
            .find(text)?.value?.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}')
            ?: return null
        return candidate.takeIf(::isHttpUrl)
    }

    fun parseTrimRange(start: String, end: String): TrimRange? {
        val hasStart = start.isNotBlank()
        val hasEnd = end.isNotBlank()
        require(hasStart == hasEnd) { "Both trim start and end times are required." }
        if (!hasStart) return null

        val startSeconds = start.toLongOrNull()
            ?: throw IllegalArgumentException("Trim start must be a valid number of seconds.")
        val endSeconds = end.toLongOrNull()
            ?: throw IllegalArgumentException("Trim end must be a valid number of seconds.")
        require(startSeconds >= 0 && endSeconds > startSeconds) {
            "Trim end must be greater than trim start."
        }
        return TrimRange(startSeconds, endSeconds)
    }

    fun videoFormatSelector(formatId: String, selectedFormatHasAudio: Boolean): String {
        require(formatId.isNotBlank()) { "A source format ID is required." }
        // Keep the selected format as the preference, but fall back when a playlist
        // entry or refreshed source does not expose that exact format ID.
        return if (selectedFormatHasAudio) {
            "$formatId/bestvideo+bestaudio/best"
        } else {
            "$formatId+bestaudio/$formatId/bestvideo+bestaudio/best"
        }
    }

    fun audioFormatSelector(formatId: String, selectedFormatHasAudio: Boolean): String {
        require(formatId.isNotBlank()) { "A source format ID is required." }
        return if (selectedFormatHasAudio) "$formatId/bestaudio/best" else "bestaudio/best"
    }

    fun isPublishableMediaFileName(fileName: String): Boolean {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return extension in mediaExtensions &&
            !fileName.endsWith(".part", ignoreCase = true) &&
            !fileName.endsWith(".ytdl", ignoreCase = true) &&
            !fileName.endsWith(".temp", ignoreCase = true)
    }

    fun uniqueFileName(fileName: String, exists: (String) -> Boolean): String {
        if (!exists(fileName)) return fileName
        val base = fileName.substringBeforeLast('.', fileName)
        val extension = fileName.substringAfterLast('.', "")
        var suffix = 1
        while (true) {
            val candidate = if (extension.isEmpty()) "$base ($suffix)"
                else "$base ($suffix).$extension"
            if (!exists(candidate)) return candidate
            suffix++
        }
    }
}

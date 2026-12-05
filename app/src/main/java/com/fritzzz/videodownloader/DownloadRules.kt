package com.fritzzz.videodownloader

import java.net.URI
import java.security.MessageDigest

data class TrimRange(val startSeconds: Long, val endSeconds: Long)

object DownloadRules {
    private val mediaExtensions = setOf(
        "mp4", "m4v", "mkv", "webm", "mov", "avi", "flv", "3gp",
        "mp3", "m4a", "aac", "opus", "ogg", "oga", "wav", "flac"
    )
    private val urlPattern = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)

    /**
     * Only HTTPS links are accepted. The app manifest disables cleartext traffic,
     * and yt-dlp's native socket stack is not governed by Android's network
     * security config, so accepting http:// would silently bypass that policy.
     */
    fun isHttpUrl(value: String): Boolean {
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
    }

    fun extractHttpUrl(text: String): String? {
        val candidate = urlPattern.find(text)?.value?.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}')
            ?: return null
        return candidate.takeIf(::isHttpUrl)
    }

    /**
     * History is rendered on screen and stored in plain SharedPreferences. Signed
     * URLs can contain credentials or tokens, so only keep the origin and path.
     */
    fun sanitizeForHistory(value: String): String {
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return "invalid link"
        val scheme = uri.scheme?.lowercase() ?: return "invalid link"
        val host = uri.host?.lowercase() ?: return "invalid link"
        val port = if (uri.port > 0) ":${uri.port}" else ""
        val path = uri.rawPath.orEmpty().ifBlank { "/" }
        return "$scheme://$host$port$path".take(300)
    }

    /**
     * A stable per-URL temporary folder lets yt-dlp resume partial downloads with
     * --continue across retries and process restarts.
     */
    fun tempFolderName(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.trim().toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    /**
     * Video-only source streams must be paired with an audio stream. Formats that
     * already contain audio must not be paired again or yt-dlp will fail.
     */
    fun formatSelector(formatId: String, hasAudio: Boolean): String {
        val id = formatId.trim()
        return when {
            id.isEmpty() -> "bestvideo+bestaudio/best"
            hasAudio -> id
            else -> "$id+bestaudio/$id"
        }
    }

    fun friendlyErrorMessage(raw: String?): String {
        val firstLine = raw.orEmpty()
            .lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: return "Unknown error"
        return firstLine
            .removePrefix("ERROR:")
            .trim()
            .ifBlank { "Unknown error" }
            .take(240)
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

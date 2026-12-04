package com.fritzzz.videodownloader

import java.net.URI

data class TrimRange(val startSeconds: Long, val endSeconds: Long)

object DownloadRules {
    private val mediaExtensions = setOf(
        "mp4", "m4v", "mkv", "webm", "mov", "avi", "flv", "3gp",
        "mp3", "m4a", "aac", "opus", "ogg", "oga", "wav", "flac",
        "srt", "vtt", "ass", "ssa", "lrc"
    )

    fun isHttpUrl(value: String): Boolean {
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return false
        return (uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)) &&
            !uri.host.isNullOrBlank()
    }

    /**
     * Returns a history-safe origin only. Query strings, fragments, credentials and
     * path segments are intentionally omitted because URLs may contain session tokens.
     */
    fun safeHistoryUrl(value: String): String {
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return "Saved link"
        val scheme = uri.scheme?.lowercase()?.takeIf { it == "http" || it == "https" } ?: return "Saved link"
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return "Saved link"
        val port = uri.port.takeIf { it > 0 && it != if (scheme == "https") 443 else 80 }
        return buildString {
            append(scheme).append("://").append(host.lowercase())
            port?.let { append(':').append(it) }
        }
    }

    fun extractHttpUrl(text: String): String? {
        val candidate = Regex("https?://[^\\s<>\\\"']+", RegexOption.IGNORE_CASE)
            .find(text)?.value?.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}')
            ?: return null
        return candidate.takeIf(::isHttpUrl)
    }


    private val trackingParameters = setOf(
        "fbclid", "gclid", "dclid", "msclkid", "mc_cid", "mc_eid",
        "igshid", "ref_src", "ref_url", "vero_id", "vero_conv"
    )

    /** Extracts a URL from shared text and removes common analytics-only query parameters. */
    fun normalizeHttpUrl(value: String): String {
        val candidate = extractHttpUrl(value) ?: value.trim()
        if (!isHttpUrl(candidate)) return candidate
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return candidate
        val kept = uri.rawQuery.orEmpty().split('&')
            .filter(String::isNotBlank)
            .filterNot { part ->
                val key = part.substringBefore('=')
                val decoded = runCatching {
                    java.net.URLDecoder.decode(key, Charsets.UTF_8.name())
                }.getOrDefault(key).lowercase()
                decoded.startsWith("utm_") || decoded in trackingParameters
            }
        return buildString {
            append(uri.scheme).append("://").append(uri.rawAuthority).append(uri.rawPath.orEmpty())
            if (kept.isNotEmpty()) append('?').append(kept.joinToString("&"))
            uri.rawFragment?.let { append('#').append(it) }
        }
    }

    /** Redacts URL paths and credential-like query values from app error messages. */
    fun safeErrorMessage(value: String?): String {
        if (value.isNullOrBlank()) return "Unknown download error"
        val withoutUrls = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE).replace(value) { match ->
            val candidate = match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}')
            safeHistoryUrl(candidate)
        }
        val redactedHeaders = Regex("(?i)(authorization\\s*:\\s*(?:bearer|basic)\\s+)[^\\s,;]+")
            .replace(withoutUrls) { match -> match.groupValues[1] + "[redacted]" }
        // Match credentials at token boundaries, including values separated from URLs
        // by whitespace. Keep the original key and separator for readable diagnostics.
        val assignmentPattern = Regex("(?i)(^|[\\s&;,])(access[_-]?token|refresh[_-]?token|token|api[_-]?key|client[_-]?secret|password|passwd|session(?:id)?|cookie|signature|sig|auth|key)(\\s*[=:]\\s*)([^&\\s,;]+)")
        val redactedAssignments = assignmentPattern.replace(redactedHeaders) { match ->
            match.groupValues[1] + match.groupValues[2] + match.groupValues[3] + "[redacted]"
        }
        val authorizationValue = Regex("(?i)(?<![A-Za-z0-9_-])authorization(\\s*=\\s*)([^&\\s,;]+)")
        return authorizationValue.replace(redactedAssignments) { match ->
            "authorization" + match.groupValues[1] + "[redacted]"
        }.take(240)
    }

    /** Exact sizes are shown as measured; yt-dlp's estimated sizes are explicitly marked. */
    fun formatFileSize(exactBytes: Long, approximateBytes: Long): String {
        val exact = exactBytes.takeIf { it > 0 }
        val bytes = exact ?: approximateBytes.takeIf { it > 0 } ?: return "size unknown"
        val divisor = when {
            bytes >= 1024L * 1024L * 1024L * 1024L -> 1099511627776.0
            bytes >= 1024L * 1024L * 1024L -> 1073741824.0
            bytes >= 1024L * 1024L -> 1048576.0
            else -> 1024.0
        }
        val unit = when {
            bytes >= 1024L * 1024L * 1024L * 1024L -> "TB"
            bytes >= 1024L * 1024L * 1024L -> "GB"
            bytes >= 1024L * 1024L -> "MB"
            else -> "KB"
        }
        val amount = bytes / divisor
        val formatted = String.format(java.util.Locale.US, "%.1f %s", amount, unit)
        return if (exact == null) "~$formatted (estimated)" else formatted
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

    /** Validates comma-separated yt-dlp subtitle language selectors without allowing option injection. */
    fun normalizeSubtitleLanguages(value: String): String {
        val languages = value.split(',').map(String::trim)
        require(languages.isNotEmpty() && languages.all { it.matches(Regex("[A-Za-z0-9][A-Za-z0-9._*-]*")) }) {
            "Subtitle languages must be comma-separated language codes."
        }
        return languages.distinct().joinToString(",")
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

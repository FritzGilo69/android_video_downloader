package com.fritzzz.videodownloader

import java.net.URI
import java.security.MessageDigest

data class TrimRange(val startSeconds: Long, val endSeconds: Long) {
    val durationSeconds: Long get() = (endSeconds - startSeconds).coerceAtLeast(1L)
}

enum class TrimRangeError {
    MissingBounds,
    InvalidStart,
    InvalidEnd,
    NotIncreasing
}

/**
 * Carries a stable error code so the UI can render a localized message instead
 * of showing the English fallback used by the pure JVM rules and their tests.
 */
class TrimRangeException(val error: TrimRangeError) : IllegalArgumentException(
    when (error) {
        TrimRangeError.MissingBounds -> "Both trim start and end times are required."
        TrimRangeError.InvalidStart -> "Trim start must be a valid number of seconds or MM:SS."
        TrimRangeError.InvalidEnd -> "Trim end must be a valid number of seconds or MM:SS."
        TrimRangeError.NotIncreasing -> "Trim end must be greater than trim start."
    }
)

data class MediaProgressUpdate(
    val percent: Int,
    val etaSeconds: Long,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSecond: Long = 0L,
    val isTrimming: Boolean = false,
    val stageLabel: String = "",
    val detailSummary: String = "",
    val elapsedTimeSeconds: Long = -1L,
    val speedMultiplier: String = "",
    val bitrateText: String = ""
)

object DownloadRules {
    private val mediaExtensions = setOf(
        "mp4", "m4v", "mkv", "webm", "mov", "avi", "flv", "3gp",
        "mp3", "m4a", "aac", "opus", "ogg", "oga", "wav", "flac"
    )
    private val urlPattern = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)
    private val ytdlpTotalRegex = Regex("""\bof\s+~?\s*([0-9]+(?:\.[0-9]+)?)\s*([KMGTP]?i?B)\b""", RegexOption.IGNORE_CASE)
    private val ytdlpSpeedRegex = Regex("""\bat\s+([0-9]+(?:\.[0-9]+)?)\s*([KMGTP]?i?B)/s\b""", RegexOption.IGNORE_CASE)
    private val ffmpegTimeRegex = Regex("""time=(\d{1,3}):(\d{2}):(\d{2})(?:\.(\d+))?""")
    private val ffmpegSpeedRegex = Regex("""speed=\s*([0-9]+(?:\.[0-9]+)?x)""")
    private val ffmpegSizeRegex = Regex("""size=\s*([0-9]+(?:\.[0-9]+)?)\s*([KMGTP]?i?B)""", RegexOption.IGNORE_CASE)
    private val ffmpegBitrateRegex = Regex("""bitrate=\s*([0-9]+(?:\.[0-9]+)?\s*[kMG]?bits/s)""", RegexOption.IGNORE_CASE)
    private val ffmpegFpsRegex = Regex("""fps=\s*([0-9]+(?:\.[0-9]+)?)""")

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
     * History is rendered on screen and stored in plain SQLite. Signed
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

    fun sourceUrlForStorage(value: String): String {
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return value.trim()
        // Keep raw components intact: signed URLs commonly encode token bytes
        // such as '+' or '/', and decoding/re-encoding them can invalidate the
        // URL needed for resume or redownload. Strip only user-info credentials.
        val authority = uri.rawAuthority?.substringAfterLast('@')
            ?: return value.trim()
        return "${uri.scheme}://$authority" +
            uri.rawPath.orEmpty() +
            uri.rawQuery?.let { "?$it" }.orEmpty() +
            uri.rawFragment?.let { "#$it" }.orEmpty()
    }

    /**
     * A stable per-URL temporary folder lets yt-dlp resume partial downloads with
     * --continue across retries and process restarts.
     */
    fun tempFolderName(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.trim().toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    fun sanitizeFileName(value: String): String {
        val cleaned = value
            .replace(Regex("[\\u0000-\\u001F<>:\"/\\\\|?*]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .replace(Regex("^\\.+"), "")
            .trim()
            .trimEnd('.', ' ')
            .take(180)
        if (cleaned.isBlank() || cleaned == "." || cleaned == "..") return ""
        return if (cleaned.uppercase() in setOf(
                "CON", "PRN", "AUX", "NUL",
                "COM1", "COM2", "COM3", "COM4", "LPT1", "LPT2", "LPT3"
            )
        ) "download" else cleaned
    }

    /**
     * Video-only source streams must be paired with an audio stream. Formats that
     * already contain audio must not be paired again or yt-dlp will fail.
     */
    fun formatSelector(
        formatId: String,
        hasAudio: Boolean,
        maxHeight: Int? = null
    ): String {
        val id = formatId.trim()
        val video = maxHeight?.let { "bestvideo[height<=$it]" } ?: "bestvideo"
        val fallback = maxHeight?.let { "best[height<=$it]/best" } ?: "best"
        return when {
            id.isEmpty() -> "$video+bestaudio/$fallback"
            hasAudio -> id
            else -> "$id+bestaudio/$id"
        }
    }

    /**
     * Groups audio source streams by codec family so the picker shows a handful
     * of choices instead of every container/bitrate variant. The app always
     * converts the chosen source to MP3, so the source family is all that matters.
     */
    fun audioFormatFamily(extension: String?, codec: String?): String {
        val normalizedCodec = codec.orEmpty().lowercase(java.util.Locale.US)
        val normalizedExtension = extension.orEmpty().lowercase(java.util.Locale.US)
        return when {
            normalizedCodec.contains("mp3") || normalizedExtension == "mp3" -> "mp3"
            normalizedCodec.contains("opus") || normalizedExtension == "opus" -> "opus"
            normalizedCodec.contains("vorbis") || normalizedExtension == "ogg" -> "vorbis"
            normalizedCodec.contains("aac") ||
                normalizedCodec.startsWith("mp4a") ||
                normalizedExtension == "m4a" ||
                normalizedExtension == "aac" -> "aac"
            normalizedExtension.isNotBlank() -> normalizedExtension
            normalizedCodec.isNotBlank() -> normalizedCodec
            else -> "other"
        }
    }

    /**
     * Collapses raw provider formats into a short, deterministic list:
     * one video entry per resolution (and 60fps bucket) and one audio entry per
     * codec family. The app converts audio to MP3, so container/bitrate
     * duplicates from the provider are not useful choices.
     */
    fun reduceFormatChoices(choices: List<FormatChoice>): List<FormatChoice> {
        return choices.groupBy { choice ->
            if (choice.hasVideo) {
                "video-${choice.height}-${if (choice.fps >= 50) "hfr" else "std"}"
            } else {
                "audio-" + audioFormatFamily(choice.extension, choice.audioCodec)
            }
        }.values.map { group ->
            val best = if (group.first().hasVideo) {
                group.maxWithOrNull(
                    compareBy<FormatChoice> { it.hasAudio }
                        .thenBy { it.extension.equals("mp4", ignoreCase = true) }
                        .thenBy {
                            it.videoCodec?.startsWith("avc", ignoreCase = true) == true
                        }
                        .thenBy { it.bitrateKbps }
                        .thenBy { it.sizeBytes }
                )
            } else {
                group.maxWithOrNull(
                    compareBy<FormatChoice> { it.bitrateKbps }
                        .thenBy { it.sizeBytes }
                )
            }
            best ?: group.first()
        }.sortedWith(
            compareByDescending<FormatChoice> { it.hasVideo }
                .thenByDescending { it.height }
                .thenByDescending { it.bitrateKbps }
                .thenByDescending { it.hasAudio }
                .thenBy { it.id }
        )
    }

    fun friendlyErrorMessage(raw: String?, unknownFallback: String = "Unknown error"): String {
        val firstLine = raw.orEmpty()
            .lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: return unknownFallback
        return firstLine
            .removePrefix("ERROR:")
            .trim()
            .ifBlank { unknownFallback }
            .take(240)
    }

    fun parseTimeToSeconds(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (!trimmed.contains(':')) {
            return trimmed.toLongOrNull()
        }
        val parts = trimmed.split(':')
        if (parts.size !in 2..3) return null
        val numbers = parts.map { part ->
            if (part.isEmpty() || !part.all(Char::isDigit)) return null
            part.toLongOrNull() ?: return null
        }
        return if (numbers.size == 2) {
            val (minutes, seconds) = numbers
            if (seconds >= 60) return null
            minutes * 60L + seconds
        } else {
            val (hours, minutes, seconds) = numbers
            if (minutes >= 60 || seconds >= 60) return null
            hours * 3600L + minutes * 60L + seconds
        }
    }

    fun formatSeconds(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600L
        val minutes = (safe % 3600L) / 60L
        val seconds = safe % 60L
        return if (hours > 0) {
            String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun parseTrimRange(start: String, end: String): TrimRange? {
        val hasStart = start.isNotBlank()
        val hasEnd = end.isNotBlank()
        if (hasStart != hasEnd) throw TrimRangeException(TrimRangeError.MissingBounds)
        if (!hasStart) return null

        val startSeconds = parseTimeToSeconds(start)
            ?: throw TrimRangeException(TrimRangeError.InvalidStart)
        val endSeconds = parseTimeToSeconds(end)
            ?: throw TrimRangeException(TrimRangeError.InvalidEnd)
        if (startSeconds < 0 || endSeconds <= startSeconds) {
            throw TrimRangeException(TrimRangeError.NotIncreasing)
        }
        return TrimRange(startSeconds, endSeconds)
    }

    fun buildTrimSummaryDetail(
        trimRange: TrimRange,
        exactCut: Boolean,
        progress: MediaProgressUpdate? = null
    ): String {
        val rangeLabel = "${formatSeconds(trimRange.startSeconds)}–${formatSeconds(trimRange.endSeconds)}"
        val modeLabel = if (exactCut) "Exact cut" else "Fast copy"
        val prefix = "Clip $rangeLabel · $modeLabel"
        val live = progress?.detailSummary?.takeIf { it.isNotBlank() }
        return if (live != null) "$prefix · $live" else "$prefix · Seeking to ${formatSeconds(trimRange.startSeconds)}…"
    }

    fun parseMediaProgress(
        line: String,
        callbackProgress: Float,
        callbackEta: Long,
        trimRange: TrimRange?,
        fallbackTotalBytes: Long = 0L
    ): MediaProgressUpdate {
        val trimmed = line.trim()
        if (trimRange != null) {
            val timeMatch = ffmpegTimeRegex.find(trimmed)
            if (timeMatch != null) {
                val hours = timeMatch.groupValues[1].toLongOrNull() ?: 0L
                val minutes = timeMatch.groupValues[2].toLongOrNull() ?: 0L
                val seconds = timeMatch.groupValues[3].toLongOrNull() ?: 0L
                val elapsed = hours * 3600L + minutes * 60L + seconds
                val total = trimRange.durationSeconds
                val pct = ((elapsed.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(1, 99)
                val speedText = ffmpegSpeedRegex.find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
                val speedMultiplier = speedText.removeSuffix("x").toDoubleOrNull()
                val remaining = (total - elapsed).coerceAtLeast(0L)
                val eta = if (speedMultiplier != null && speedMultiplier > 0.05) {
                    (remaining / speedMultiplier).toLong().coerceAtLeast(0L)
                } else {
                    0L
                }
                val sizeMatch = ffmpegSizeRegex.find(trimmed)
                val outputBytes = sizeMatch?.let {
                    parseByteUnit(it.groupValues[1], it.groupValues[2])
                } ?: 0L
                val bitrate = ffmpegBitrateRegex.find(trimmed)?.groupValues?.getOrNull(1)
                    ?.replace(" ", "").orEmpty()
                val fps = ffmpegFpsRegex.find(trimmed)?.groupValues?.getOrNull(1)
                    ?.toDoubleOrNull()?.toInt()?.takeIf { it > 0 }
                val detail = buildList {
                    add("${formatSeconds(elapsed)} / ${formatSeconds(total)}")
                    if (speedText.isNotBlank()) add(speedText)
                    if (outputBytes > 0L) add(formatCompactBytes(outputBytes))
                    if (bitrate.isNotBlank()) add(bitrate)
                    if (fps != null) add("$fps fps")
                }.joinToString(" · ")
                return MediaProgressUpdate(
                    percent = pct,
                    etaSeconds = eta,
                    downloadedBytes = outputBytes,
                    isTrimming = true,
                    stageLabel = "Cutting clip",
                    detailSummary = detail,
                    elapsedTimeSeconds = elapsed,
                    speedMultiplier = speedText,
                    bitrateText = bitrate
                )
            }
        }

        val pct = callbackProgress.takeIf { it in 0f..100f }?.toInt()?.coerceIn(0, 100) ?: 0
        val eta = callbackEta.coerceAtLeast(0L)
        val parsedTotalBytes = ytdlpTotalRegex.find(trimmed)?.let { match ->
            parseByteUnit(match.groupValues[1], match.groupValues[2])
        } ?: fallbackTotalBytes.coerceAtLeast(0L)
        val parsedSpeedBytes = ytdlpSpeedRegex.find(trimmed)?.let { match ->
            parseByteUnit(match.groupValues[1], match.groupValues[2])
        } ?: 0L
        val downloaded = if (parsedTotalBytes > 0L && pct > 0) {
            parsedTotalBytes * pct / 100L
        } else {
            0L
        }
        val stageLabel = when {
            trimmed.startsWith("[Merger]") || trimmed.startsWith("[VideoRemuxer]") || trimmed.startsWith("[Fixup") -> "Merging streams"
            trimmed.startsWith("[ExtractAudio]") -> "Converting audio"
            trimmed.startsWith("[EmbedThumbnail]") || trimmed.startsWith("[Metadata]") -> "Embedding metadata"
            trimmed.startsWith("[download] Destination:") -> if (trimRange != null) "Preparing cut" else "Starting stream"
            trimmed.startsWith("[download]") -> if (trimRange != null) "Cutting clip" else "Downloading"
            trimmed.startsWith("[") -> "Inspecting source"
            else -> ""
        }
        return MediaProgressUpdate(
            percent = pct,
            etaSeconds = eta,
            downloadedBytes = downloaded,
            totalBytes = parsedTotalBytes,
            speedBytesPerSecond = parsedSpeedBytes,
            isTrimming = trimRange != null && trimmed.contains("time=", ignoreCase = true),
            stageLabel = stageLabel
        )
    }

    private fun formatCompactBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = bytes / 1024.0
        return when {
            kb >= 1024.0 * 1024.0 -> String.format(java.util.Locale.US, "%.2f GB", kb / (1024.0 * 1024.0))
            kb >= 1024.0 -> String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
            else -> String.format(java.util.Locale.US, "%.0f KB", kb)
        }
    }

    private fun parseByteUnit(numberText: String, unitText: String): Long {
        val number = numberText.toDoubleOrNull() ?: return 0L
        val multiplier = when (unitText.uppercase(java.util.Locale.US)) {
            "B" -> 1.0
            "KB" -> 1_000.0
            "KIB" -> 1_024.0
            "MB" -> 1_000_000.0
            "MIB" -> 1_048_576.0
            "GB" -> 1_000_000_000.0
            "GIB" -> 1_073_741_824.0
            "TB" -> 1_000_000_000_000.0
            "TIB" -> 1_099_511_627_776.0
            else -> 1.0
        }
        return (number * multiplier).toLong().coerceAtLeast(0L)
    }

    fun isPublishableMediaFileName(fileName: String): Boolean {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return extension in mediaExtensions &&
            !fileName.endsWith(".part", ignoreCase = true) &&
            !fileName.endsWith(".ytdl", ignoreCase = true) &&
            !fileName.endsWith(".temp", ignoreCase = true)
    }

    /**
     * Picks exactly one file to publish. yt-dlp can leave more than one media
     * file behind (for example when a merge is interrupted), and the previous
     * implementation published every match while recording only an arbitrary
     * first entry. Prefer the largest completed file, then a deterministic name.
     */
    fun selectPrimaryOutput(candidates: List<Pair<String, Long>>): String? =
        candidates
            .filter { (name, _) -> isPublishableMediaFileName(name) }
            .maxWithOrNull(compareBy<Pair<String, Long>> { (_, size) -> size }
                .thenBy { (name, _) -> name })
            ?.first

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

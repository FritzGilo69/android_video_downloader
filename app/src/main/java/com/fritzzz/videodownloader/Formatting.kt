package com.fritzzz.videodownloader

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import java.net.URI
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun mediaMetaLine(state: DownloaderUiState): String {
    val parts = mutableListOf<String>()
    if (state.durationSeconds > 0) {
        parts += formatDuration(state.durationSeconds)
    }
    if (state.formats.isNotEmpty()) {
        parts += pluralStringResource(
            R.plurals.formats_available,
            state.formats.size,
            state.formats.size
        )
    }
    hostOf(state.url).takeIf { it.isNotBlank() }?.let { parts += it }
    return parts.joinToString(" · ")
}

@Composable
internal fun formatHeadline(format: FormatChoice): String {
    return when {
        format.height > 0 -> buildString {
            append(format.height).append('p')
            if (format.fps > 0) append(" · ").append(format.fps).append(" fps")
        }

        !format.hasVideo -> format.extension?.uppercase(Locale.US)
            ?: stringResource(R.string.format_badge_audio)

        else -> format.note ?: stringResource(R.string.format_unknown)
    }
}

@Composable
internal fun formatKind(format: FormatChoice): String = stringResource(
    when {
        format.hasVideo -> R.string.format_video_audio
        else -> R.string.format_audio_only
    }
)

@Composable
internal fun formatDetail(format: FormatChoice): String {
    val parts = mutableListOf<String>()
    format.extension?.takeIf { it.isNotBlank() }?.let {
        parts += it.uppercase(Locale.US)
    }
    if (format.hasVideo) format.videoCodec?.let { parts += it }
    if (format.hasAudio) format.audioCodec?.let { parts += it }
    if (format.hasVideo && !format.hasAudio) {
        parts += stringResource(R.string.format_audio_added)
    }
    if (format.fps > 0) parts += "${format.fps} fps"
    if (format.bitrateKbps > 0) {
        parts += stringResource(R.string.format_bitrate, format.bitrateKbps)
    }
    formatSize(format.sizeBytes)?.let { parts += it }
    if (parts.isEmpty()) {
        parts += stringResource(R.string.format_size_unknown)
    }
    return parts.joinToString(" · ")
}

@Composable
internal fun formatBadgeText(format: FormatChoice): String = when {
    format.height > 0 -> "${format.height}p"
    !format.hasVideo -> format.extension?.uppercase(Locale.US)
        ?: stringResource(R.string.format_badge_audio)

    else -> stringResource(R.string.format_unknown)
}

@Composable
internal fun formatShortLabel(format: FormatChoice): String = when {
    format.height > 0 -> "${format.height}p"
    !format.hasVideo -> format.extension?.uppercase(Locale.US)
        ?: stringResource(R.string.format_badge_audio)

    else -> format.note ?: stringResource(R.string.format_unknown)
}

@Composable
internal fun qualityLabel(quality: DefaultQuality): String = stringResource(
    when (quality) {
        DefaultQuality.BestAvailable -> R.string.quality_best
        DefaultQuality.UpTo1080 -> R.string.quality_1080
        DefaultQuality.UpTo720 -> R.string.quality_720
        DefaultQuality.UpTo480 -> R.string.quality_480
        DefaultQuality.UpTo360 -> R.string.quality_360
    }
)

@Composable
internal fun historyStatusLabel(status: String): String = when {
    status.startsWith("Completed") -> stringResource(R.string.history_status_completed)
    status.startsWith("Failed") -> stringResource(R.string.history_status_failed)
    status.startsWith("Cancelled") -> stringResource(R.string.history_status_cancelled)
    status.startsWith("Downloading") -> stringResource(R.string.history_status_downloading)
    status.startsWith("Paused") -> stringResource(R.string.history_status_paused)
    status.startsWith("Queued") -> stringResource(R.string.history_status_queued)
    status.startsWith("Interrupted") -> stringResource(R.string.history_status_interrupted)
    else -> status.take(32)
}

@Composable
internal fun historyStatusColor(status: String): Color = when {
    status.startsWith("Completed") -> Color(0xFF43A047)
    status.startsWith("Failed") -> MaterialTheme.colorScheme.error
    status.startsWith("Downloading") -> MaterialTheme.colorScheme.primary
    status.startsWith("Paused") -> Color(0xFFFFA000)
    status.startsWith("Queued") -> MaterialTheme.colorScheme.primary
    status.startsWith("Interrupted") -> Color(0xFFFFA000)
    else -> MaterialTheme.colorScheme.outline
}

internal fun formatSize(bytes: Long): String? {
    if (bytes <= 0) return null
    val kilobytes = bytes / 1024.0
    return when {
        kilobytes >= 1024 * 1024 -> String.format(
            Locale.US,
            "%.2f GB",
            kilobytes / (1024 * 1024)
        )

        kilobytes >= 1024 -> String.format(Locale.US, "%.1f MB", kilobytes / 1024)
        else -> String.format(Locale.US, "%.0f KB", kilobytes)
    }
}

internal fun formatTransferRate(bytesPerSecond: Long): String? {
    if (bytesPerSecond <= 0L) return null
    val kilobytes = bytesPerSecond / 1024.0
    return when {
        kilobytes >= 1024 -> String.format(
            Locale.US,
            "%.1f MB/s",
            kilobytes / 1024
        )

        else -> String.format(Locale.US, "%.0f KB/s", kilobytes)
    }
}

@Composable
internal fun storageEstimateLabel(state: DownloaderUiState): String {
    val free = formatSize(state.availableBytes) ?: stringResource(R.string.storage_unknown)
    val estimated = formatSize(state.estimatedBytes)
    return if (estimated != null) {
        stringResource(R.string.storage_estimate, estimated, free)
    } else {
        stringResource(R.string.storage_free_only, free)
    }
}

internal fun formatDuration(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remaining = seconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, remaining)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, remaining)
    }
}

internal fun hostOf(url: String): String =
    runCatching { URI(url.trim()).host?.removePrefix("www.") }
        .getOrNull()
        .orEmpty()

internal fun compactUrl(url: String): String = runCatching {
    val uri = URI(url)
    val host = uri.host?.removePrefix("www.") ?: url
    val path = uri.path.orEmpty().trimEnd('/')
    val shown = if (path.length > 28) path.take(27) + "…" else path
    host + shown
}.getOrDefault(url)

internal fun formatTimestamp(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(millis))

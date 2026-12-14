package com.fritzzz.videodownloader

import android.content.Context
import androidx.annotation.StringRes

/**
 * Resolves the text that [DownloadRules] produces in a locale-aware way.
 *
 * The rules stay pure JVM code (and are unit-tested without Android), while the
 * service and UI use this helper before a status detail is persisted or shown.
 */
object DownloadStatusText {
    fun trimSummary(
        context: Context,
        trimRange: TrimRange,
        exactCut: Boolean,
        progress: MediaProgressUpdate? = null
    ): String {
        val rangeLabel = "${DownloadRules.formatSeconds(trimRange.startSeconds)}–" +
            DownloadRules.formatSeconds(trimRange.endSeconds)
        val mode = context.getString(
            if (exactCut) R.string.trim_mode_exact else R.string.trim_mode_fast
        )
        val prefix = context.getString(R.string.status_clip_summary, rangeLabel, mode)
        val live = progress?.detailSummary?.takeIf { it.isNotBlank() }
        return if (live != null) {
            context.getString(R.string.status_clip_live, prefix, live)
        } else {
            context.getString(
                R.string.status_clip_seeking,
                prefix,
                DownloadRules.formatSeconds(trimRange.startSeconds)
            )
        }
    }

    /**
     * Maps the stable English stage tokens from [DownloadRules.parseMediaProgress]
     * to resources. Unknown tokens fall back to the raw value.
     */
    fun stage(context: Context, label: String): String = when (label) {
        "Cutting clip" -> context.getString(R.string.stage_cutting_clip)
        "Merging streams" -> context.getString(R.string.stage_merging_streams)
        "Converting audio" -> context.getString(R.string.stage_converting_audio)
        "Embedding metadata" -> context.getString(R.string.stage_embedding_metadata)
        "Preparing cut" -> context.getString(R.string.stage_preparing_cut)
        "Starting stream" -> context.getString(R.string.stage_starting_stream)
        "Downloading" -> context.getString(R.string.stage_downloading)
        "Inspecting source" -> context.getString(R.string.stage_inspecting_source)
        else -> label
    }

    @StringRes
    fun trimErrorRes(error: TrimRangeError?): Int? = when (error) {
        TrimRangeError.MissingBounds -> R.string.trim_error_missing_bounds
        TrimRangeError.InvalidStart -> R.string.trim_error_invalid_start
        TrimRangeError.InvalidEnd -> R.string.trim_error_invalid_end
        TrimRangeError.NotIncreasing -> R.string.trim_error_not_increasing
        null -> null
    }
}

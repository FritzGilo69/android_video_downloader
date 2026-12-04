package com.fritzzz.videodownloader

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Keeps independent, persistable folder grants for video and audio downloads. */
object DownloadDestination {
    private const val PREFS = "download_destination"
    private const val KEY_LEGACY_TREE_URI = "tree_uri"
    private const val KEY_VIDEO_TREE_URI = "video_tree_uri"
    private const val KEY_AUDIO_TREE_URI = "audio_tree_uri"

    fun defaultFolderName(audio: Boolean): String = if (audio) "Audio" else "Video"

    fun defaultRelativePath(audio: Boolean): String = "Download/VideoDownloader/${defaultFolderName(audio)}"

    fun get(context: Context, audio: Boolean): Uri? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = if (audio) KEY_AUDIO_TREE_URI else KEY_VIDEO_TREE_URI
        val raw = prefs.getString(key, null)
            ?: if (!audio) prefs.getString(KEY_LEGACY_TREE_URI, null) else null
            ?: return null
        return runCatching { Uri.parse(raw) }.getOrNull()
    }

    fun set(context: Context, uri: Uri, audio: Boolean) {
        val previous = get(context, audio)
        val otherDestination = get(context, !audio)
        if (previous != null && previous != uri && previous != otherDestination) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    previous,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        val key = if (audio) KEY_AUDIO_TREE_URI else KEY_VIDEO_TREE_URI
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(key, uri.toString()).apply()
    }

    fun clear(context: Context, audio: Boolean) {
        val previous = get(context, audio)
        val otherDestination = get(context, !audio)
        val key = if (audio) KEY_AUDIO_TREE_URI else KEY_VIDEO_TREE_URI
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(key)
        if (!audio) editor.remove(KEY_LEGACY_TREE_URI)
        editor.apply()
        // A single SAF grant can back both media destinations. Release it only when
        // neither destination still references the selected tree.
        if (previous != null && previous != otherDestination) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    previous,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
    }
}

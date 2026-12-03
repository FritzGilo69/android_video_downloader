package com.fritzzz.videodownloader

import android.content.Context
import android.net.Uri

/** Stores a persistable Storage Access Framework tree grant for download publishing. */
object DownloadDestination {
    private const val PREFS = "download_destination"
    private const val KEY_TREE_URI = "tree_uri"

    fun get(context: Context): Uri? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TREE_URI, null) ?: return null
        return runCatching { Uri.parse(raw) }.getOrNull()
    }

    fun set(context: Context, uri: Uri) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_TREE_URI, uri.toString()).apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_TREE_URI).apply()
    }
}

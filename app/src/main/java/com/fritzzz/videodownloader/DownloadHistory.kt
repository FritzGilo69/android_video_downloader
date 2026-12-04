package com.fritzzz.videodownloader

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object DownloadHistory {
    private const val PREFS = "download_history_store"
    private const val KEY = "items"

    @Synchronized
    fun add(context: Context, url: String, status: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val items = runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrElse { JSONArray() }
        val safeUrl = DownloadRules.safeHistoryUrl(url)
        val safeStatus = DownloadRules.safeErrorMessage(status)
        val entry = JSONObject()
            .put("url", safeUrl)
            .put("status", safeStatus)
            .put("time", System.currentTimeMillis())
        val updated = JSONArray()
        var replaced = false
        for (index in 0 until items.length()) {
            val old = items.optJSONObject(index) ?: continue
            // Replace only the active entry for this origin. Completed/failed downloads
            // from the same site remain distinct because their URLs are intentionally redacted.
            if (!replaced && old.optString("url") == safeUrl && old.optString("status") == "Downloading") {
                updated.put(entry)
                replaced = true
            } else if (updated.length() < 50) {
                updated.put(old)
            }
        }
        if (!replaced) {
            val capped = JSONArray().put(entry)
            for (index in 0 until minOf(updated.length(), 49)) capped.put(updated.getJSONObject(index))
            prefs.edit().putString(KEY, capped.toString()).apply()
        } else {
            prefs.edit().putString(KEY, updated.toString()).apply()
        }
    }

    fun latest(context: Context, limit: Int = 8): List<Pair<String, String>> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val items = runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrElse { JSONArray() }
        // Migrate entries written by older app versions, which stored complete source URLs.
        // Redaction on read ensures old query tokens and private paths are not retained.
        val sanitized = JSONArray()
        val visible = mutableListOf<Pair<String, String>>()
        for (index in 0 until items.length()) {
            val item = runCatching { items.getJSONObject(index) }.getOrNull() ?: continue
            val safeUrl = DownloadRules.safeHistoryUrl(item.optString("url"))
            val status = DownloadRules.safeErrorMessage(item.optString("status"))
            sanitized.put(
                JSONObject()
                    .put("url", safeUrl)
                    .put("status", status)
                    .put("time", item.optLong("time"))
            )
            if (visible.size < limit) visible += safeUrl to status
        }
        if (sanitized.toString() != items.toString()) {
            prefs.edit().putString(KEY, sanitized.toString()).apply()
        }
        return visible
    }
}

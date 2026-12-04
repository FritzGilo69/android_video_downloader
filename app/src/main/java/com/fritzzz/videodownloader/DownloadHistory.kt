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
        val entry = JSONObject()
            .put("url", safeUrl)
            .put("status", status)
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
        val items = runCatching {
            JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]"))
        }.getOrElse { JSONArray() }
        return (0 until minOf(items.length(), limit)).mapNotNull { index ->
            runCatching {
                val item = items.getJSONObject(index)
                item.optString("url") to item.optString("status")
            }.getOrNull()
        }
    }
}

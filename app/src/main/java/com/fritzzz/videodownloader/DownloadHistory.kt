package com.fritzzz.videodownloader

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

data class HistoryEntry(
    val url: String,
    val status: String,
    val timeMillis: Long
)

object DownloadHistory {
    private const val PREFS = "download_history_store"
    private const val KEY = "items"
    private const val IN_PROGRESS = "Downloading"
    private const val INTERRUPTED = "Interrupted before completion"

    @Synchronized
    fun add(context: Context, url: String, status: String) {
        val safeUrl = DownloadRules.sanitizeForHistory(url)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val items = readItems(prefs)
        val entry = JSONObject()
            .put("url", safeUrl)
            .put("status", status)
            .put("time", System.currentTimeMillis())
        val updated = JSONArray()
        var replaced = false
        for (index in 0 until items.length()) {
            val old = items.optJSONObject(index) ?: continue
            if (!replaced && DownloadRules.sanitizeForHistory(old.optString("url")) == safeUrl) {
                updated.put(entry)
                replaced = true
            } else if (updated.length() < 50) {
                updated.put(old)
            }
        }
        if (!replaced) {
            val capped = JSONArray().put(entry)
            for (index in 0 until minOf(updated.length(), 49)) capped.put(updated.getJSONObject(index))
            prefs.edit { putString(KEY, capped.toString()) }
        } else {
            prefs.edit { putString(KEY, updated.toString()) }
        }
    }

    fun latest(context: Context, limit: Int = 8): List<HistoryEntry> {
        val items = readItems(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE))
        return (0 until minOf(items.length(), limit)).mapNotNull { index ->
            runCatching {
                val item = items.getJSONObject(index)
                HistoryEntry(
                    url = DownloadRules.sanitizeForHistory(item.optString("url")),
                    status = item.optString("status"),
                    timeMillis = item.optLong("time", 0L)
                )
            }.getOrNull()
        }
    }

    /**
     * A foreground download cannot outlive the app process (the service is
     * START_NOT_STICKY), so any entry still marked as downloading when a new
     * process starts belongs to an interrupted run.
     */
    @Synchronized
    fun reconcileInterrupted(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val items = readItems(prefs)
        var changed = false
        for (index in 0 until items.length()) {
            val item = items.optJSONObject(index) ?: continue
            if (item.optString("status") == IN_PROGRESS) {
                item.put("status", INTERRUPTED)
                changed = true
            }
        }
        if (changed) {
            prefs.edit { putString(KEY, items.toString()) }
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { remove(KEY) }
    }

    private fun readItems(prefs: android.content.SharedPreferences): JSONArray =
        runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrElse { JSONArray() }
}

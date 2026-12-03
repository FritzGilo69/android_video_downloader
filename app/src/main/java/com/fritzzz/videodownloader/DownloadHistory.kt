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
        val entry = JSONObject()
            .put("url", url)
            .put("status", status)
            .put("time", System.currentTimeMillis())
        val updated = JSONArray().put(entry)
        for (index in 0 until minOf(items.length(), 49)) {
            updated.put(items.getJSONObject(index))
        }
        prefs.edit().putString(KEY, updated.toString()).apply()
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

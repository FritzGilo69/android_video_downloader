package com.fritzzz.videodownloader

import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONArray
import org.json.JSONObject

data class PlaylistItem(
    val id: String,
    val title: String,
    val url: String,
    val durationSeconds: Int,
    val thumbnail: String?
)

data class PlaylistPreview(
    val title: String,
    val items: List<PlaylistItem>
)

/**
 * Reads a playlist's flat metadata without downloading media. Entries are capped
 * to keep very large playlists responsive and avoid unbounded UI/queue creation.
 */
object PlaylistPreviewer {
    const val MAX_PREVIEW_ITEMS = 500

    fun inspect(url: String): PlaylistPreview {
        val request = YoutubeDLRequest(url).apply {
            addOption("--flat-playlist")
            addOption("--dump-single-json")
            addOption("--skip-download")
            addOption("--no-warnings")
            addOption("--playlist-end", MAX_PREVIEW_ITEMS)
        }
        val response = YoutubeDL.getInstance().execute(request)
        val root = JSONObject(response.out)
        val entries = root.optJSONArray("entries")
            ?: throw IllegalArgumentException("This link did not return a playlist.")

        val items = parseEntries(entries)
        require(items.isNotEmpty()) {
            "No downloadable playlist entries were found in the first $MAX_PREVIEW_ITEMS items."
        }
        val title = root.optString("title").takeIf { it.isNotBlank() } ?: "Playlist"
        return PlaylistPreview(title, items)
    }

    internal fun parseEntries(entries: JSONArray): List<PlaylistItem> {
        val items = ArrayList<PlaylistItem>(minOf(entries.length(), MAX_PREVIEW_ITEMS))
        val seenUrls = HashSet<String>()
        for (index in 0 until minOf(entries.length(), MAX_PREVIEW_ITEMS)) {
            val entry = entries.optJSONObject(index) ?: continue
            val id = entry.optString("id").ifBlank { "item-${index + 1}" }
            val extractor = entry.optString("ie_key").ifBlank {
                entry.optString("extractor_key")
            }
            val webpage = entry.optString("webpage_url")
            val rawUrl = entry.optString("url")
            val resolvedUrl = when {
                DownloadRules.isHttpUrl(webpage) -> webpage
                DownloadRules.isHttpUrl(rawUrl) -> rawUrl
                extractor.equals("Youtube", ignoreCase = true) && id.isNotBlank() ->
                    "https://www.youtube.com/watch?v=$id"
                else -> continue
            }
            if (!seenUrls.add(resolvedUrl)) continue

            val title = entry.optString("title").ifBlank { "Untitled item ${index + 1}" }
            val duration = entry.optDouble("duration", 0.0)
                .takeIf { it.isFinite() && it > 0.0 }
                ?.toInt() ?: 0
            val thumbnail = entry.optString("thumbnail")
                .takeIf { it.startsWith("https://") }
            items += PlaylistItem(
                id = "${index + 1}:$id",
                title = title,
                url = resolvedUrl,
                durationSeconds = duration,
                thumbnail = thumbnail
            )
        }
        return items
    }
}

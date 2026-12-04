package com.fritzzz.videodownloader

import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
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
 * Reads flat playlist metadata without downloading media. Entries are capped
 * to keep very large playlists responsive and avoid unbounded queue creation.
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
        val mapped = ArrayList<PlaylistEntryData>(minOf(entries.length(), MAX_PREVIEW_ITEMS))
        for (index in 0 until minOf(entries.length(), MAX_PREVIEW_ITEMS)) {
            val entry = entries.optJSONObject(index) ?: continue
            val extractor = entry.optString("ie_key").ifBlank { entry.optString("extractor_key") }
            mapped += PlaylistEntryData(
                id = entry.optString("id"),
                extractor = extractor,
                webpageUrl = entry.optString("webpage_url"),
                url = entry.optString("url"),
                title = entry.optString("title"),
                durationSeconds = entry.optDouble("duration", 0.0),
                thumbnail = entry.optString("thumbnail").takeIf { it.isNotBlank() }
            )
        }
        val items = MediaExtractionRules.mapPlaylistEntries(mapped)
        require(items.isNotEmpty()) {
            "No downloadable playlist entries were found in the first $MAX_PREVIEW_ITEMS items."
        }
        val title = root.optString("title").takeIf { it.isNotBlank() } ?: "Playlist"
        return PlaylistPreview(title, items)
    }
}

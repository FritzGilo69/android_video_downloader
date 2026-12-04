package com.fritzzz.videodownloader

import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest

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
        val root = YoutubeDL.objectMapper.readTree(response.out)
        val entries = root.path("entries")
        require(entries.isArray) { "This link did not return a playlist." }

        val items = entries.mapNotNullIndexed { index, entry ->
            if (entry.isNull || entry.isMissingNode) return@mapNotNullIndexed null
            val id = entry.path("id").asText("").ifBlank { "item-${index + 1}" }
            val extractor = entry.path("ie_key").asText("").ifBlank {
                entry.path("extractor_key").asText("")
            }
            val webpage = entry.path("webpage_url").asText("")
            val rawUrl = entry.path("url").asText("")
            val resolvedUrl = when {
                DownloadRules.isHttpUrl(webpage) -> webpage
                DownloadRules.isHttpUrl(rawUrl) -> rawUrl
                extractor.equals("Youtube", ignoreCase = true) && id.isNotBlank() ->
                    "https://www.youtube.com/watch?v=$id"
                else -> return@mapNotNullIndexed null
            }
            val title = entry.path("title").asText("").ifBlank { "Untitled item ${index + 1}" }
            val duration = entry.path("duration").asInt(0).coerceAtLeast(0)
            val thumbnail = entry.path("thumbnail").asText("").takeIf { it.startsWith("https://") }
            PlaylistItem(
                id = "${index + 1}:$id",
                title = title,
                url = resolvedUrl,
                durationSeconds = duration,
                thumbnail = thumbnail
            )
        }.distinctBy { it.url }

        require(items.isNotEmpty()) { "No downloadable playlist entries were found in the first $MAX_PREVIEW_ITEMS items." }
        val title = root.path("title").asText("").ifBlank { "Playlist" }
        return PlaylistPreview(title, items)
    }
}

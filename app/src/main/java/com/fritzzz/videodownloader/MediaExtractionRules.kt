package com.fritzzz.videodownloader

data class PlaylistEntryData(
    val id: String,
    val extractor: String,
    val webpageUrl: String,
    val url: String,
    val title: String,
    val durationSeconds: Double,
    val thumbnail: String?
)

object MediaExtractionRules {
    fun isManifestOnlyLive(durationSeconds: Int, manifestUrls: Iterable<String?>): Boolean {
        if (durationSeconds > 0) return false
        return manifestUrls.any { value ->
            val manifest = value.orEmpty().lowercase()
            manifest.contains(".m3u8") || manifest.contains(".mpd")
        }
    }

    fun mapPlaylistEntries(entries: List<PlaylistEntryData>, maxItems: Int = PlaylistPreviewer.MAX_PREVIEW_ITEMS): List<PlaylistItem> {
        val mapped = ArrayList<PlaylistItem>(minOf(entries.size, maxItems))
        val seenUrls = HashSet<String>()
        entries.take(maxItems).forEachIndexed { index, entry ->
            val id = entry.id.ifBlank { "item-${index + 1}" }
            val resolvedUrl = when {
                DownloadRules.isHttpUrl(entry.webpageUrl) -> entry.webpageUrl
                DownloadRules.isHttpUrl(entry.url) -> entry.url
                entry.extractor.equals("Youtube", ignoreCase = true) && id.isNotBlank() ->
                    "https://www.youtube.com/watch?v=$id"
                else -> return@forEachIndexed
            }
            if (!seenUrls.add(resolvedUrl)) return@forEachIndexed
            val title = entry.title.ifBlank { "Untitled item ${index + 1}" }
            val duration = entry.durationSeconds
                .takeIf { it.isFinite() && it > 0.0 }
                ?.toInt() ?: 0
            val thumbnail = entry.thumbnail?.takeIf { it.startsWith("https://") }
            mapped += PlaylistItem("${index + 1}:$id", title, resolvedUrl, duration, thumbnail)
        }
        return mapped
    }
}

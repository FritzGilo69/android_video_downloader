package com.fritzzz.videodownloader

import android.content.Context
import androidx.core.net.toUri
import android.net.Uri
import android.text.Html
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object SearchEngine {
    suspend fun search(
        context: Context,
        query: String,
        filter: SearchFilter,
        processId: String
    ): List<SearchResult> = when (filter) {
        SearchFilter.Movie -> withContext(Dispatchers.IO) { searchOpenMovies(query) }
        SearchFilter.Audio -> MediaEngine.searchMedia(context, query, processId, filter)
        SearchFilter.All -> {
            val media = runCatching {
                MediaEngine.searchMedia(context, query, processId, SearchFilter.All)
            }.getOrDefault(emptyList())
            val web = runCatching {
                withContext(Dispatchers.IO) { searchWeb(query, SearchFilter.All) }
            }.getOrDefault(emptyList())
            (media + web).distinctBy { it.url }.take(40)
        }
        SearchFilter.Files,
        SearchFilter.Apk,
        SearchFilter.Exe,
        SearchFilter.Web -> withContext(Dispatchers.IO) { searchWeb(query, filter) }
    }

    private fun searchWeb(query: String, filter: SearchFilter): List<SearchResult> {
        val searchQuery = when (filter) {
            SearchFilter.Apk -> "$query filetype:apk"
            SearchFilter.Exe -> "$query filetype:exe"
            SearchFilter.Files -> "$query filetype:pdf OR filetype:zip OR filetype:7z OR " +
                "filetype:rar OR filetype:iso OR filetype:apk OR filetype:exe"
            else -> query
        }
        val encoded = URLEncoder.encode(searchQuery, StandardCharsets.UTF_8.name())
        val apiResults = runCatching {
            val url = "https://api.duckduckgo.com/?q=$encoded&format=json" +
                "&no_html=1&skip_disambig=1"
            parseApi(fetch(url), filter)
        }.getOrDefault(emptyList())
        if (apiResults.isNotEmpty()) return apiResults

        return runCatching {
            parseHtml(fetch("https://html.duckduckgo.com/html/?q=$encoded"), filter)
        }.getOrDefault(emptyList())
    }

    /**
     * Movie search deliberately uses openly licensed/public-domain metadata from
     * Internet Archive instead of a video platform search. Each result resolves
     * to a real playable video file from the archive item, not just a landing page.
     */
    private suspend fun searchOpenMovies(query: String): List<SearchResult> {
        val archiveQuery = "collection:opensource_movies AND mediatype:movies AND " +
            "(licenseurl:*creativecommons.org* OR rights:\"public domain\") AND " +
            "(${query.trim()})"
        val encoded = URLEncoder.encode(archiveQuery, StandardCharsets.UTF_8.name())
        val searchUrl = "https://archive.org/advancedsearch.php?q=$encoded" +
            "&fl%5B%5D=identifier&fl%5B%5D=title&fl%5B%5D=description" +
            "&fl%5B%5D=creator&fl%5B%5D=year&fl%5B%5D=licenseurl&fl%5B%5D=rights" +
            "&rows=20&page=1&output=json"
        val root = JSONObject(fetch(searchUrl))
        val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: JSONArray()
        return coroutineScope {
            (0 until docs.length()).mapNotNull { index ->
                val item = docs.optJSONObject(index) ?: return@mapNotNull null
                val identifier = item.stringOrNull("identifier") ?: return@mapNotNull null
                async(Dispatchers.IO) {
                    runCatching { buildArchiveMovieResult(item, identifier) }.getOrNull()
                }
            }.awaitAll().filterNotNull().distinctBy { it.url }.take(20)
        }
    }

    private fun buildArchiveMovieResult(item: JSONObject, identifier: String): SearchResult? {
        val metadataUrl = "https://archive.org/metadata/${Uri.encode(identifier)}"
        val root = JSONObject(fetch(metadataUrl, maxChars = 5_000_000))
        val file = selectArchiveVideoFile(root) ?: return null
        val title = item.stringOrNull("title")
            ?: root.optJSONObject("metadata")?.stringOrNull("title")
            ?: identifier
        val creator = jsonText(item, "creator")
            .ifBlank { jsonText(root.optJSONObject("metadata"), "creator") }
        val year = jsonText(item, "year")
            .ifBlank { jsonText(root.optJSONObject("metadata"), "year") }
        val license = item.stringOrNull("licenseurl")
            ?: item.stringOrNull("rights")
            ?: root.optJSONObject("metadata")?.stringOrNull("licenseurl")
            ?: "Open-license metadata"
        val extension = file.name.substringAfterLast('.', "").lowercase()
        val landingUrl = "https://archive.org/details/${Uri.encode(identifier)}"
        return SearchResult(
            id = "archive:$identifier",
            title = title,
            url = "https://archive.org/download/${Uri.encode(identifier)}/${Uri.encode(file.name)}",
            source = "Internet Archive · open movie",
            subtitle = listOfNotNull(
                creator.takeIf { it.isNotBlank() },
                year.takeIf { it.isNotBlank() },
                license
            ).joinToString(" · "),
            durationSeconds = file.lengthSeconds,
            kind = SearchKind.Media,
            type = SearchResultType.Video,
            sizeBytes = file.sizeBytes,
            extension = extension,
            mimeType = file.mimeType,
            width = file.width,
            height = file.height,
            bitrateKbps = file.bitrateKbps,
            licenseLabel = license,
            landingUrl = landingUrl
        )
    }

    private data class ArchiveVideoFile(
        val name: String,
        val sizeBytes: Long,
        val lengthSeconds: Long,
        val mimeType: String,
        val width: Int,
        val height: Int,
        val bitrateKbps: Int
    )

    private fun selectArchiveVideoFile(root: JSONObject): ArchiveVideoFile? {
        val files = root.optJSONArray("files") ?: return null
        val metadata = root.optJSONObject("metadata")
        return (0 until files.length()).mapNotNull { index ->
            val file = files.optJSONObject(index) ?: return@mapNotNull null
            val name = file.stringOrNull("name") ?: return@mapNotNull null
            val extension = name.substringAfterLast('.', "").lowercase()
            if (extension !in setOf("mp4", "mkv", "webm", "ogv", "avi", "mov", "m4v")) {
                return@mapNotNull null
            }
            if (name.contains("thumb", true) || name.contains("sample", true) ||
                name.contains("preview", true)
            ) return@mapNotNull null
            ArchiveVideoFile(
                name = name,
                sizeBytes = numberValue(file, "size"),
                lengthSeconds = numberValue(file, "length").coerceAtLeast(0L),
                mimeType = when (extension) {
                    "mp4", "m4v" -> "video/mp4"
                    "webm" -> "video/webm"
                    "ogv" -> "video/ogg"
                    "mkv" -> "video/x-matroska"
                    "mov" -> "video/quicktime"
                    else -> "video/avi"
                },
                width = numberValue(file, "width").toInt().takeIf { it > 0 }
                    ?: numberValue(metadata, "width").toInt().coerceAtLeast(0),
                height = numberValue(file, "height").toInt().takeIf { it > 0 }
                    ?: numberValue(metadata, "height").toInt().coerceAtLeast(0),
                bitrateKbps = (numberValue(file, "bitrate") / 1000L).toInt()
                    .coerceAtLeast(0)
            )
        }.maxWithOrNull(
            compareBy<ArchiveVideoFile> { it.sizeBytes > 0L }
                .thenBy { it.sizeBytes }
                .thenBy { it.lengthSeconds }
        )
    }

    private fun fetch(url: String, maxChars: Int = 1_000_000): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty(
                "User-Agent",
                "MyDownloader/${BuildConfig.VERSION_NAME} (Android; on-device search)"
            )
            if (connection.responseCode !in 200..399) {
                throw IllegalStateException("Search returned HTTP ${connection.responseCode}")
            }
            // Read at most maxChars instead of buffering an unbounded response
            // and slicing the resulting String afterwards.
            val limit = maxChars.coerceAtLeast(1)
            val builder = StringBuilder(minOf(limit, 8_192))
            val buffer = CharArray(8_192)
            connection.inputStream.bufferedReader().use { reader ->
                while (builder.length < limit) {
                    val wanted = minOf(buffer.size, limit - builder.length)
                    val read = reader.read(buffer, 0, wanted)
                    if (read <= 0) break
                    builder.append(buffer, 0, read)
                }
            }
            builder.toString()
        } finally {
            connection.disconnect()
        }
    }

    private fun parseApi(raw: String, filter: SearchFilter): List<SearchResult> {
        val root = JSONObject(raw)
        val results = LinkedHashMap<String, SearchResult>()
        val abstractUrl = root.optString("AbstractURL")
        val abstractText = root.optString("AbstractText")
        if (abstractUrl.isNotBlank() && abstractText.isNotBlank()) {
            webResult(
                title = root.optString("Heading").ifBlank { abstractUrl },
                url = abstractUrl,
                subtitle = abstractText,
                filter = filter
            )?.let { results[abstractUrl] = it }
        }
        collectTopics(root.optJSONArray("RelatedTopics"), results, filter)
        return results.values.take(20)
    }

    private fun collectTopics(
        topics: JSONArray?,
        results: LinkedHashMap<String, SearchResult>,
        filter: SearchFilter
    ) {
        if (topics == null) return
        for (index in 0 until topics.length()) {
            val item = topics.optJSONObject(index) ?: continue
            val nested = item.optJSONArray("Topics")
            if (nested != null) {
                collectTopics(nested, results, filter)
                continue
            }
            val url = item.optString("FirstURL")
            val text = item.optString("Text")
            if (url.isBlank() || text.isBlank()) continue
            webResult(
                title = Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY).toString(),
                url = url,
                subtitle = url.substringAfter("//").substringBefore('/'),
                filter = filter
            )?.let { results.putIfAbsent(url, it) }
        }
    }

    private fun parseHtml(raw: String, filter: SearchFilter): List<SearchResult> {
        val pattern = Regex(
            "<a[^>]*class=[\\\"'][^\\\"']*result__a[^\\\"']*[\\\"'][^>]*href=[\\\"']([^\\\"']+)[\\\"'][^>]*>(.*?)</a>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        return pattern.findAll(raw).mapNotNull { match ->
            val href = match.groupValues[1]
            val title = Html.fromHtml(match.groupValues[2], Html.FROM_HTML_MODE_LEGACY)
                .toString().trim()
            if (title.isBlank()) return@mapNotNull null
            val target = runCatching {
                href.toUri().getQueryParameter("uddg")
                    ?.let { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }
            }.getOrNull().orEmpty().ifBlank { href }
            if (!target.startsWith("http")) return@mapNotNull null
            webResult(
                title = title,
                url = target,
                subtitle = target.toUri().host.orEmpty(),
                filter = filter
            )
        }.distinctBy { it.url }.take(20).toList()
    }

    private fun webResult(
        title: String,
        url: String,
        subtitle: String,
        filter: SearchFilter
    ): SearchResult? {
        val extension = url.toUri().path.orEmpty()
            .substringAfterLast('/', "")
            .substringAfterLast('.', "")
            .lowercase()
        val classified = classifySearchResult(extension = extension)
        val type = if (classified == SearchResultType.Unknown) {
            SearchResultType.Web
        } else {
            classified
        }
        if (!filter.accepts(type)) return null
        return SearchResult(
            id = url,
            title = title,
            url = url,
            source = "DuckDuckGo",
            subtitle = subtitle,
            kind = SearchKind.Web,
            type = type,
            extension = extension
        )
    }

    private fun JSONObject.stringOrNull(key: String): String? =
        optString(key).takeUnless { it.isBlank() || it == "null" }

    private fun jsonText(root: JSONObject?, key: String): String {
        val value = root?.opt(key) ?: return ""
        return when (value) {
            is JSONArray -> (0 until value.length()).mapNotNull { value.optString(it) }
                .filter { it.isNotBlank() }
                .joinToString(", ")
            else -> value.toString().takeUnless { it == "null" }.orEmpty()
        }
    }

    private fun numberValue(root: JSONObject?, key: String): Long {
        if (root == null || !root.has(key) || root.isNull(key)) return 0L
        return root.optLong(key, 0L).takeIf { it > 0L }
            ?: root.optString(key).toDoubleOrNull()?.toLong()?.coerceAtLeast(0L)
            ?: 0L
    }
}

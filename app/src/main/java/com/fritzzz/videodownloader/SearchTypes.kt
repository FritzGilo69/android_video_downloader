package com.fritzzz.videodownloader

enum class SearchKind {
    Media,
    Web
}

enum class SearchFilter {
    All,
    Movie,
    Audio,
    Files,
    Apk,
    Exe,
    Web
}

enum class SearchResultType {
    Video,
    Audio,
    File,
    Apk,
    Exe,
    Web,
    Unknown
}

fun classifySearchResult(
    extension: String = "",
    mimeType: String = "",
    hasVideo: Boolean = false,
    hasAudio: Boolean = false
): SearchResultType {
    val ext = extension.substringAfterLast('.').lowercase()
    return when {
        ext == "apk" || mimeType.equals("application/vnd.android.package-archive", true) ->
            SearchResultType.Apk
        ext in setOf("exe", "msi", "com", "scr") ||
            mimeType.startsWith("application/x-ms", true) ||
            mimeType.equals("application/vnd.microsoft.portable-executable", true) ->
            SearchResultType.Exe
        hasVideo || mimeType.startsWith("video/", true) ||
            ext in setOf("mp4", "m4v", "mkv", "webm", "mov", "avi", "flv", "3gp") ->
            SearchResultType.Video
        hasAudio || mimeType.startsWith("audio/", true) ||
            ext in setOf("mp3", "m4a", "aac", "opus", "ogg", "oga", "wav", "flac") ->
            SearchResultType.Audio
        mimeType.startsWith("text/html", true) -> SearchResultType.Web
        ext in setOf(
            "pdf", "zip", "7z", "rar", "tar", "gz", "bz2", "xz", "iso", "dmg",
            "deb", "rpm", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt",
            "csv", "json", "xml", "epub", "srt", "bin", "dat"
        ) -> SearchResultType.File
        mimeType.isNotBlank() && !mimeType.startsWith("text/", true) -> SearchResultType.File
        else -> SearchResultType.Unknown
    }
}

fun SearchFilter.accepts(type: SearchResultType): Boolean = when (this) {
    SearchFilter.All -> true
    SearchFilter.Movie -> type == SearchResultType.Video
    SearchFilter.Audio -> type == SearchResultType.Audio
    SearchFilter.Files -> type == SearchResultType.File ||
        type == SearchResultType.Apk || type == SearchResultType.Exe
    SearchFilter.Apk -> type == SearchResultType.Apk
    SearchFilter.Exe -> type == SearchResultType.Exe
    SearchFilter.Web -> type == SearchResultType.Web
}

data class SearchResult(
    val id: String,
    val title: String,
    val url: String,
    val source: String,
    val subtitle: String = "",
    val thumbnailUrl: String = "",
    val durationSeconds: Long = 0L,
    val kind: SearchKind,
    val type: SearchResultType = SearchResultType.Unknown,
    val sizeBytes: Long = 0L,
    val extension: String = "",
    val mimeType: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 0,
    val bitrateKbps: Int = 0,
    val licenseLabel: String = "",
    val landingUrl: String = ""
)

data class SearchUiState(
    val query: String = "",
    val kind: SearchKind = SearchKind.Media,
    val filter: SearchFilter = SearchFilter.All,
    val results: List<SearchResult> = emptyList(),
    val searching: Boolean = false,
    val hasSearched: Boolean = false,
    val error: String = ""
)

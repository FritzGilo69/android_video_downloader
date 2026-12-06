package com.fritzzz.videodownloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTypesTest {
    @Test
    fun classifiesCommonDownloadTypes() {
        assertEquals(SearchResultType.Apk, classifySearchResult(extension = "apk"))
        assertEquals(SearchResultType.Exe, classifySearchResult(extension = "exe"))
        assertEquals(SearchResultType.Video, classifySearchResult(extension = "mp4"))
        assertEquals(SearchResultType.Audio, classifySearchResult(extension = "mp3"))
        assertEquals(SearchResultType.File, classifySearchResult(extension = "pdf"))
        assertEquals(SearchResultType.Web, classifySearchResult(mimeType = "text/html"))
    }

    @Test
    fun filtersKeepOnlyTheirRequestedTypes() {
        assertTrue(SearchFilter.Movie.accepts(SearchResultType.Video))
        assertTrue(!SearchFilter.Movie.accepts(SearchResultType.Audio))
        assertTrue(SearchFilter.Files.accepts(SearchResultType.Apk))
        assertTrue(SearchFilter.Files.accepts(SearchResultType.Exe))
        assertTrue(!SearchFilter.Files.accepts(SearchResultType.Web))
        assertTrue(SearchFilter.All.accepts(SearchResultType.Unknown))
    }
}

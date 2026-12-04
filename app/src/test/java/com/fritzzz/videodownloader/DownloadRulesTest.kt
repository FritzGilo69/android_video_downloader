package com.fritzzz.videodownloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadRulesTest {
    @Test fun validatesOnlyAbsoluteHttpUrlsWithHosts() {
        assertTrue(DownloadRules.isHttpUrl("https://example.com/watch?v=1"))
        assertTrue(DownloadRules.isHttpUrl("HTTP://example.com/video"))
        assertFalse(DownloadRules.isHttpUrl("ftp://example.com/file"))
        assertFalse(DownloadRules.isHttpUrl("https:///missing-host"))
        assertFalse(DownloadRules.isHttpUrl("not a url"))
    }

    @Test fun extractsSharedUrlFromSurroundingText() {
        assertEquals("https://example.com/watch?v=1", DownloadRules.extractHttpUrl("Check this out: https://example.com/watch?v=1."))
        assertEquals("https://example.com/a", DownloadRules.extractHttpUrl("https://example.com/a)"))
        assertNull(DownloadRules.extractHttpUrl("No link in this message"))
    }

    @Test fun historySanitizerNeverPersistsQueryTokensOrPaths() {
        assertEquals("https://example.com", DownloadRules.safeHistoryUrl("https://user:pass@example.com/private/path?access_token=secret#fragment"))
        assertEquals("http://example.com:8080", DownloadRules.safeHistoryUrl("http://example.com:8080/watch?token=secret"))
        assertEquals("Saved link", DownloadRules.safeHistoryUrl("not a url"))
    }

    @Test fun errorMessagesRedactUrlsAndCredentialValues() {
        val safe = DownloadRules.safeErrorMessage("Failed at https://example.com/private?access_token=secret&x=1 token=another-secret password=hunter2 client_secret=client-value")
        assertTrue(safe.contains("https://example.com"))
        assertFalse(safe.contains("/private"))
        assertFalse(safe.contains("another-secret"))
        assertFalse(safe.contains("access_token=secret"))
        assertTrue(safe.contains("token=[redacted]"))
        assertTrue(safe.contains("password=[redacted]"))
        assertTrue(safe.contains("client_secret=[redacted]"))
        assertFalse(safe.contains("hunter2"))
        assertFalse(safe.contains("client-value"))
        val headerSafe = DownloadRules.safeErrorMessage("Request failed Authorization: Bearer abc.def.ghi and api_key: xyz123")
        assertFalse(headerSafe.contains("abc.def.ghi"))
        assertFalse(headerSafe.contains("xyz123"))
        assertTrue(headerSafe.contains("Bearer [redacted]"))
        assertTrue(headerSafe.contains("api_key: [redacted]"))
    }

    @Test fun fileSizeLabelsDistinguishExactEstimatedAndUnknownValues() {
        assertEquals("2.0 MB", DownloadRules.formatFileSize(2L * 1024L * 1024L, 0))
        assertEquals("~512.0 KB (estimated)", DownloadRules.formatFileSize(0, 512L * 1024L))
        assertEquals("size unknown", DownloadRules.formatFileSize(0, 0))
        assertEquals("1.0 MB", DownloadRules.formatFileSize(1024L * 1024L, 3L * 1024L * 1024L))
        assertEquals("2.0 GB", DownloadRules.formatFileSize(2L * 1024L * 1024L * 1024L, 0))
        assertEquals("1.0 TB", DownloadRules.formatFileSize(1024L * 1024L * 1024L * 1024L, 0))
    }

    @Test fun emptyTrimMeansFullDownload() {
        assertNull(DownloadRules.parseTrimRange("", ""))
        assertNull(DownloadRules.parseTrimRange("  ", ""))
    }

    @Test fun validTrimRangeIsParsed() {
        assertEquals(TrimRange(12, 90), DownloadRules.parseTrimRange("12", "90"))
    }

    @Test fun partialTrimIsRejected() {
        val error = runCatching { DownloadRules.parseTrimRange("12", "") }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals("Both trim start and end times are required.", error?.message)
    }

    @Test fun nonNumericTrimIsRejected() {
        assertTrue(runCatching { DownloadRules.parseTrimRange("start", "90") }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { DownloadRules.parseTrimRange("1", "end") }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun negativeOrNonIncreasingTrimIsRejected() {
        assertTrue(runCatching { DownloadRules.parseTrimRange("-1", "90") }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { DownloadRules.parseTrimRange("90", "90") }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { DownloadRules.parseTrimRange("91", "90") }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun videoFormatSelectorDoesNotAppendDuplicateAudioToCombinedFormats() {
        assertEquals("18/bestvideo+bestaudio/best", DownloadRules.videoFormatSelector("18", true))
        assertEquals("137+bestaudio/137/bestvideo+bestaudio/best", DownloadRules.videoFormatSelector("137", false))
        assertTrue(runCatching { DownloadRules.videoFormatSelector("", true) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun audioFormatSelectorFallsBackWhenSelectedFormatIsUnavailable() {
        assertEquals("140/bestaudio/best", DownloadRules.audioFormatSelector("140", true))
        assertEquals("bestaudio/best", DownloadRules.audioFormatSelector("137", false))
        assertTrue(runCatching { DownloadRules.audioFormatSelector("", true) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun subtitleLanguageSelectorsAreNormalizedAndDeduplicated() {
        assertEquals("en.*,es", DownloadRules.normalizeSubtitleLanguages(" en.* , es, en.* "))
        assertTrue(runCatching { DownloadRules.normalizeSubtitleLanguages("--exec, en") }.isFailure)
        assertTrue(runCatching { DownloadRules.normalizeSubtitleLanguages("en;--exec") }.isFailure)
        assertTrue(runCatching { DownloadRules.normalizeSubtitleLanguages("") }.isFailure)
    }

    @Test fun subtitleFilesArePublishableButOtherSidecarsAreNot() {
        assertTrue(DownloadRules.isPublishableMediaFileName("movie.en.srt"))
        assertTrue(DownloadRules.isPublishableMediaFileName("movie.es.vtt"))
        assertTrue(DownloadRules.isPublishableMediaFileName("movie.ass"))
        assertFalse(DownloadRules.isPublishableMediaFileName("movie.en.srt.part"))
        assertFalse(DownloadRules.isPublishableMediaFileName("movie.info.json"))
    }

    @Test fun onlySupportedMediaFilesArePublishable() {
        assertTrue(DownloadRules.isPublishableMediaFileName("movie.mp4"))
        assertTrue(DownloadRules.isPublishableMediaFileName("track.MP3"))
        assertFalse(DownloadRules.isPublishableMediaFileName("movie.mp4.part"))
        assertTrue(DownloadRules.isPublishableMediaFileName("movie.en.srt"))
        assertFalse(DownloadRules.isPublishableMediaFileName("movie.info.json"))
        assertFalse(DownloadRules.isPublishableMediaFileName("cover.jpg"))
        assertFalse(DownloadRules.isPublishableMediaFileName("download.ytdl"))
    }

    @Test fun uniqueNamesPreserveExtensionAndAvoidCollisions() {
        val existing = setOf("clip.mp4", "clip (1).mp4", "clip (2).mp4")
        assertEquals("clip (3).mp4", DownloadRules.uniqueFileName("clip.mp4") { it in existing })
        assertEquals("no-extension (1)", DownloadRules.uniqueFileName("no-extension") { it == "no-extension" })
        assertEquals("fresh.mp4", DownloadRules.uniqueFileName("fresh.mp4") { false })
    }
}

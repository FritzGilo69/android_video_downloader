package com.fritzzz.videodownloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadRulesTest {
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

    @Test fun onlySupportedMediaFilesArePublishable() {
        assertTrue(DownloadRules.isPublishableMediaFileName("movie.mp4"))
        assertTrue(DownloadRules.isPublishableMediaFileName("track.MP3"))
        assertFalse(DownloadRules.isPublishableMediaFileName("movie.mp4.part"))
        assertFalse(DownloadRules.isPublishableMediaFileName("movie.en.srt"))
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

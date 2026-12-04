package com.fritzzz.videodownloader

import org.junit.Assert.*
import org.junit.Test

class MediaExtractionRulesTest {
    @Test fun detectsOnlyManifestBackedZeroDurationLiveSources() {
        assertTrue(MediaExtractionRules.isManifestOnlyLive(0, listOf("https://cdn.example/live/index.m3u8")))
        assertTrue(MediaExtractionRules.isManifestOnlyLive(-1, listOf("https://cdn.example/live/manifest.MPD?token=x")))
        assertFalse(MediaExtractionRules.isManifestOnlyLive(120, listOf("https://cdn.example/live/index.m3u8")))
        assertFalse(MediaExtractionRules.isManifestOnlyLive(0, listOf("https://cdn.example/video.mp4")))
        assertFalse(MediaExtractionRules.isManifestOnlyLive(0, emptyList()))
    }

    @Test fun mapsPlaylistEntriesAndResolvesYoutubeIds() {
        val result = MediaExtractionRules.mapPlaylistEntries(listOf(
            PlaylistEntryData("abc123", "Youtube", "", "abc123", "A video", 65.9, "https://img.example/a.jpg"),
            PlaylistEntryData("other", "Generic", "https://media.example/b.mp4", "", "B video", 0.0, null)
        ))
        assertEquals(2, result.size)
        assertEquals("https://www.youtube.com/watch?v=abc123", result[0].url)
        assertEquals("1:abc123", result[0].id)
        assertEquals(65, result[0].durationSeconds)
        assertEquals("https://img.example/a.jpg", result[0].thumbnail)
        assertEquals("https://media.example/b.mp4", result[1].url)
    }

    @Test fun skipsUnsupportedEntriesAndDeduplicatesResolvedUrls() {
        val result = MediaExtractionRules.mapPlaylistEntries(listOf(
            PlaylistEntryData("x", "Generic", "", "relative/path", "Bad", 10.0, null),
            PlaylistEntryData("a", "Generic", "https://media.example/a.mp4", "", "First", 10.0, null),
            PlaylistEntryData("b", "Generic", "https://media.example/a.mp4", "", "Duplicate", 20.0, null)
        ))
        assertEquals(1, result.size)
        assertEquals("First", result.single().title)
    }

    @Test fun enforcesPreviewCapAndSafeFallbackFields() {
        val entries = (1..(PlaylistPreviewer.MAX_PREVIEW_ITEMS + 10)).map { index ->
            PlaylistEntryData("id$index", "Youtube", "", "", "", Double.NaN, "http://insecure.example/thumb.jpg")
        }
        val result = MediaExtractionRules.mapPlaylistEntries(entries)
        assertEquals(PlaylistPreviewer.MAX_PREVIEW_ITEMS, result.size)
        assertEquals("Untitled item 1", result.first().title)
        assertEquals(0, result.first().durationSeconds)
        assertNull(result.first().thumbnail)
    }
}

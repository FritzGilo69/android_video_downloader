package com.fritzzz.videodownloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadRulesTest {
    @Test fun validatesOnlyAbsoluteHttpsUrlsWithHosts() {
        assertTrue(DownloadRules.isHttpUrl("https://example.com/watch?v=1"))
        assertTrue(DownloadRules.isHttpUrl("HTTPS://example.com/video"))
        assertFalse(DownloadRules.isHttpUrl("http://example.com/video"))
        assertFalse(DownloadRules.isHttpUrl("ftp://example.com/file"))
        assertFalse(DownloadRules.isHttpUrl("https:///missing-host"))
        assertFalse(DownloadRules.isHttpUrl("not a url"))
    }

    @Test fun extractsSharedUrlFromSurroundingText() {
        assertEquals("https://example.com/watch?v=1", DownloadRules.extractHttpUrl("Check this out: https://example.com/watch?v=1."))
        assertEquals("https://example.com/a", DownloadRules.extractHttpUrl("https://example.com/a)"))
        assertNull(DownloadRules.extractHttpUrl("No link in this message"))
        assertNull(DownloadRules.extractHttpUrl("Insecure http://example.com/video is ignored"))
    }

    @Test fun historyUrlsDropQueriesFragmentsAndCredentials() {
        assertEquals(
            "https://example.com/watch",
            DownloadRules.sanitizeForHistory("https://example.com/watch?v=secret&token=abc#fragment")
        )
        assertEquals(
            "https://example.com:8443/path",
            DownloadRules.sanitizeForHistory("https://user:pass@example.com:8443/path?q=1")
        )
        assertEquals("invalid link", DownloadRules.sanitizeForHistory("not a url"))
    }

    @Test fun storedSourceUrlsKeepQueryForResumeButDropCredentials() {
        assertEquals(
            "https://example.com/watch?v=1%2B2&sig=a%2Fb",
            DownloadRules.sourceUrlForStorage(
                "https://user:pass@example.com/watch?v=1%2B2&sig=a%2Fb"
            )
        )
    }

    @Test fun audioFamiliesCollapseContainerAndBitrateVariants() {
        assertEquals("aac", DownloadRules.audioFormatFamily("m4a", "mp4a.40.2"))
        assertEquals("aac", DownloadRules.audioFormatFamily("m4a", "mp4a.40.5"))
        assertEquals("opus", DownloadRules.audioFormatFamily("webm", "opus"))
        assertEquals("vorbis", DownloadRules.audioFormatFamily("ogg", "vorbis"))
        assertEquals("mp3", DownloadRules.audioFormatFamily("mp3", "mp3"))
        assertEquals("flac", DownloadRules.audioFormatFamily("flac", null))
        assertEquals("other", DownloadRules.audioFormatFamily(null, null))
    }

    @Test fun formatChoicesCollapseProviderVariantsToOnePerResolution() {
        val formats = listOf(
            testVideo("137", height = 1080, ext = "mp4", videoCodec = "avc1", bitrate = 4500),
            testVideo("248", height = 1080, ext = "webm", videoCodec = "vp9", bitrate = 3800),
            testVideo("399", height = 1080, ext = "mp4", videoCodec = "av01", bitrate = 4000),
            testVideo(
                "22",
                height = 720,
                ext = "mp4",
                videoCodec = "avc1",
                audioCodec = "mp4a.40.2",
                hasAudio = true,
                bitrate = 1200
            ),
            testVideo("136", height = 720, ext = "mp4", videoCodec = "avc1", bitrate = 1800)
        )

        val reduced = DownloadRules.reduceFormatChoices(formats)

        assertEquals(2, reduced.size)
        assertEquals("137", reduced[0].id)
        assertEquals("22", reduced[1].id)
    }

    @Test fun formatChoicesKeepHighFrameRateVariantsSeparate() {
        val formats = listOf(
            testVideo("137", height = 1080, fps = 30, bitrate = 4500),
            testVideo("299", height = 1080, fps = 60, bitrate = 6500)
        )

        val reduced = DownloadRules.reduceFormatChoices(formats)

        assertEquals(2, reduced.size)
        assertEquals("299", reduced[0].id)
        assertEquals("137", reduced[1].id)
    }

    @Test fun audioFormatChoicesCollapseToBestSourcePerFamily() {
        val formats = listOf(
            testAudio("140", ext = "m4a", codec = "mp4a.40.2", bitrate = 128),
            testAudio("139", ext = "m4a", codec = "mp4a.40.5", bitrate = 48),
            testAudio("251", ext = "webm", codec = "opus", bitrate = 160),
            testAudio("250", ext = "webm", codec = "opus", bitrate = 70)
        )

        val reduced = DownloadRules.reduceFormatChoices(formats)

        assertEquals(2, reduced.size)
        assertEquals("251", reduced[0].id)
        assertEquals("140", reduced[1].id)
        assertTrue(reduced.all { !it.hasVideo && it.hasAudio })
    }

    private fun testVideo(
        id: String,
        height: Int,
        fps: Int = 30,
        ext: String = "mp4",
        videoCodec: String? = "avc1",
        audioCodec: String? = null,
        hasAudio: Boolean = false,
        bitrate: Int = 1000,
        size: Long = 10
    ) = FormatChoice(
        id = id,
        height = height,
        fps = fps,
        extension = ext,
        videoCodec = videoCodec,
        audioCodec = audioCodec,
        sizeBytes = size,
        bitrateKbps = bitrate,
        hasVideo = true,
        hasAudio = hasAudio,
        note = null,
        directUrl = "https://example.com/$id",
        mimeType = "video/mp4"
    )

    private fun testAudio(
        id: String,
        ext: String,
        codec: String,
        bitrate: Int,
        size: Long = 5
    ) = FormatChoice(
        id = id,
        height = 0,
        fps = 0,
        extension = ext,
        videoCodec = null,
        audioCodec = codec,
        sizeBytes = size,
        bitrateKbps = bitrate,
        hasVideo = false,
        hasAudio = true,
        note = null,
        directUrl = "https://example.com/$id",
        mimeType = "audio/mp4"
    )

    @Test fun formatSelectorPairsVideoOnlyStreamsWithAudio() {        assertEquals("bestvideo+bestaudio/best", DownloadRules.formatSelector("", false))
        assertEquals(
            "bestvideo[height<=720]+bestaudio/best[height<=720]/best",
            DownloadRules.formatSelector("", false, 720)
        )
        assertEquals("137+bestaudio/137", DownloadRules.formatSelector("137", false))
        assertEquals(
            "137+bestaudio/137",
            DownloadRules.formatSelector("137", false, 360)
        )
        assertEquals("22", DownloadRules.formatSelector("22", true))
        assertEquals("best", DownloadRules.formatSelector(" best ", true))
    }

    @Test fun tempFolderNameIsStableAndUrlSpecific() {
        val a = DownloadRules.tempFolderName("https://example.com/a")
        val b = DownloadRules.tempFolderName(" https://example.com/a ")
        val c = DownloadRules.tempFolderName("https://example.com/b")
        assertEquals(a, b)
        assertNotEquals(a, c)
        assertEquals(32, a.length)
        assertTrue(a.matches(Regex("[0-9a-f]{32}")))
    }

    @Test fun friendlyErrorsKeepOnlyTheFirstMeaningfulLine() {
        assertEquals("Unsupported URL", DownloadRules.friendlyErrorMessage("ERROR: Unsupported URL\nmore details"))
        assertEquals("Unknown error", DownloadRules.friendlyErrorMessage(null))
        assertEquals("Unknown error", DownloadRules.friendlyErrorMessage("   "))
        assertEquals(240, DownloadRules.friendlyErrorMessage("x".repeat(500)).length)
    }

    @Test fun emptyTrimMeansFullDownload() {
        assertNull(DownloadRules.parseTrimRange("", ""))
        assertNull(DownloadRules.parseTrimRange("  ", ""))
    }

    @Test fun validTrimRangeIsParsed() {
        assertEquals(TrimRange(12, 90), DownloadRules.parseTrimRange("12", "90"))
    }

    @Test fun formattedMinutesAndHoursTrimRangesAreParsed() {
        assertEquals(TrimRange(75, 165), DownloadRules.parseTrimRange("1:15", "02:45"))
        assertEquals(TrimRange(3661, 3725), DownloadRules.parseTrimRange("1:01:01", "1:02:05"))
        assertEquals("1:15", DownloadRules.formatSeconds(75))
        assertEquals("1:01:05", DownloadRules.formatSeconds(3665))
        assertNull(DownloadRules.parseTimeToSeconds("1:60"))
        assertNull(DownloadRules.parseTimeToSeconds("1:60:00"))
    }

    @Test fun parsesFfmpegTrimAndYtdlpProgressLines() {
        val range = TrimRange(30, 90)
        val initialDetail = DownloadRules.buildTrimSummaryDetail(range, exactCut = false)
        assertEquals("Clip 0:30–1:30 · Fast copy · Seeking to 0:30…", initialDetail)

        val trimProgress = DownloadRules.parseMediaProgress(
            line = "frame= 450 fps=120 q=-1.0 size= 2048kB time=00:00:30.00 bitrate= 559.2kbits/s speed=2.5x",
            callbackProgress = 0f,
            callbackEta = 0L,
            trimRange = range
        )
        assertEquals(50, trimProgress.percent)
        assertEquals(12L, trimProgress.etaSeconds)
        assertEquals(2_048_000L, trimProgress.downloadedBytes)
        assertEquals("Cutting clip", trimProgress.stageLabel)
        assertTrue(trimProgress.isTrimming)
        assertEquals("0:30 / 1:00 · 2.5x · 2.0 MB · 559.2kbits/s · 120 fps", trimProgress.detailSummary)

        val liveDetail = DownloadRules.buildTrimSummaryDetail(range, exactCut = true, progress = trimProgress)
        assertEquals("Clip 0:30–1:30 · Exact cut · 0:30 / 1:00 · 2.5x · 2.0 MB · 559.2kbits/s · 120 fps", liveDetail)

        val ytdlpProgress = DownloadRules.parseMediaProgress(
            line = "[download]  50.0% of   10.00MiB at    2.00MiB/s ETA 00:05",
            callbackProgress = 50f,
            callbackEta = 5L,
            trimRange = null
        )
        assertEquals(50, ytdlpProgress.percent)
        assertEquals(5L, ytdlpProgress.etaSeconds)
        assertEquals(10_485_760L, ytdlpProgress.totalBytes)
        assertEquals(5_242_880L, ytdlpProgress.downloadedBytes)
        assertEquals(2_097_152L, ytdlpProgress.speedBytesPerSecond)
        assertEquals("Downloading", ytdlpProgress.stageLabel)

        val mergeProgress = DownloadRules.parseMediaProgress(
            line = "[Merger] Merging formats into \"clip.mp4\"",
            callbackProgress = -1f,
            callbackEta = -1L,
            trimRange = null
        )
        assertEquals("Merging streams", mergeProgress.stageLabel)

        val audioProgress = DownloadRules.parseMediaProgress(
            line = "[ExtractAudio] Destination: clip.mp3",
            callbackProgress = -1f,
            callbackEta = -1L,
            trimRange = null
        )
        assertEquals("Converting audio", audioProgress.stageLabel)
    }

    @Test fun downloadStatusesClassifyActiveAndFailedCorrectly() {
        assertTrue(DownloadStatuses.isActive(DownloadStatuses.QUEUED))
        assertTrue(DownloadStatuses.isActive(DownloadStatuses.DOWNLOADING))
        assertTrue(DownloadStatuses.isActive(DownloadStatuses.PAUSED))
        assertTrue(DownloadStatuses.isActive(DownloadStatuses.INTERRUPTED))
        assertFalse(DownloadStatuses.isActive(DownloadStatuses.COMPLETED))
        assertFalse(DownloadStatuses.isActive(DownloadStatuses.CANCELLED))
        assertFalse(DownloadStatuses.isActive("Failed: Network timeout"))
        assertTrue(DownloadStatuses.isFailed("Failed: Network timeout"))
    }

    @Test fun partialTrimIsRejected() {
        val error = runCatching { DownloadRules.parseTrimRange("12", "") }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals("Both trim start and end times are required.", error?.message)
    }

    @Test fun trimValidationExposesStableErrorCodesForLocalization() {
        fun failure(start: String, end: String): TrimRangeError =
            (runCatching { DownloadRules.parseTrimRange(start, end) }
                .exceptionOrNull() as TrimRangeException).error

        assertEquals(TrimRangeError.MissingBounds, failure("12", ""))
        assertEquals(TrimRangeError.InvalidStart, failure("start", "90"))
        assertEquals(TrimRangeError.InvalidEnd, failure("1", "end"))
        assertEquals(TrimRangeError.NotIncreasing, failure("90", "90"))
    }

    @Test fun primaryOutputPrefersLargestMediaFileAndIgnoresSidecars() {
        val candidates = listOf(
            "clip.mp4.part" to 900L,
            "clip.en.srt" to 2L,
            "clip.info.json" to 3L,
            "clip.webm" to 10L,
            "clip.mp4" to 500L
        )
        assertEquals("clip.mp4", DownloadRules.selectPrimaryOutput(candidates))
        assertEquals(
            "b.mp4",
            DownloadRules.selectPrimaryOutput(listOf("a.mp4" to 5L, "b.mp4" to 5L))
        )
        assertNull(DownloadRules.selectPrimaryOutput(emptyList()))
        assertNull(DownloadRules.selectPrimaryOutput(listOf("cover.jpg" to 1L)))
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

    @Test fun filenamesAreSafeAndPathTraversalCannotEscapeTheFolder() {
        assertEquals("My video", DownloadRules.sanitizeFileName("../My:video"))
        assertEquals("download", DownloadRules.sanitizeFileName("CON"))
        assertEquals("", DownloadRules.sanitizeFileName("..."))
        assertTrue(DownloadRules.sanitizeFileName("x".repeat(300)).length <= 180)
    }
}

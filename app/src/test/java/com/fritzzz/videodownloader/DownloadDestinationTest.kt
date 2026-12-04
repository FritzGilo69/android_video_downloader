package com.fritzzz.videodownloader

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadDestinationTest {
    @Test fun videoAndAudioUseSeparateDefaultFolders() {
        assertEquals("Video", DownloadDestination.defaultFolderName(false))
        assertEquals("Audio", DownloadDestination.defaultFolderName(true))
        assertEquals("Download/VideoDownloader/Video", DownloadDestination.defaultRelativePath(false))
        assertEquals("Download/VideoDownloader/Audio", DownloadDestination.defaultRelativePath(true))
    }
}

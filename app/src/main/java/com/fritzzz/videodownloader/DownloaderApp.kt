package com.fritzzz.videodownloader

import android.app.Application

class DownloaderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Mark downloads that belonged to a previous process as interrupted before
        // any new work can overwrite the same history entry.
        DownloadHistory.reconcileInterrupted(this)
        // Extract Python/FFmpeg off the main thread; the UI observes EngineState.
        MediaEngine.start(this)
    }
}

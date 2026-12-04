package com.fritzzz.videodownloader

import android.app.Application
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.ffmpeg.FFmpeg

class DownloaderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Recovery is coordinated by MainActivity. Doing a second asynchronous
        // markInterrupted() here can race a newly resumed transfer and revert its
        // RUNNING state back to QUEUED while yt-dlp is already writing the file.
        try {
            YoutubeDL.getInstance().init(this)
            FFmpeg.getInstance().init(this)
        } catch (e: Exception) {
            Log.e("VideoDownloader", "Media engine initialization failed; it will retry when needed", e)
        }
    }
}

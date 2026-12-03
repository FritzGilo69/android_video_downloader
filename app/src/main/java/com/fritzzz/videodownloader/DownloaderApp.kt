package com.fritzzz.videodownloader

import android.app.Application
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.ffmpeg.FFmpeg

class DownloaderApp : Application() {
 override fun onCreate() {
  super.onCreate()
  try { YoutubeDL.getInstance().init(this); FFmpeg.getInstance().init(this) }
  catch (e: YoutubeDLException) { Log.e("VideoDownloader", "Media engine initialization failed", e) }
 }
}

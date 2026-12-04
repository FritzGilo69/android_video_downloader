package com.fritzzz.videodownloader

import android.app.Application
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.ffmpeg.FFmpeg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DownloaderApp : Application() {
 override fun onCreate() {
  super.onCreate()
  CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
   runCatching { DownloadDatabase.get(this@DownloaderApp).downloads().markInterrupted(System.currentTimeMillis()) }
  }
  try { YoutubeDL.getInstance().init(this); FFmpeg.getInstance().init(this) }
  catch (e: YoutubeDLException) { Log.e("VideoDownloader", "Media engine initialization failed", e) }
 }
}

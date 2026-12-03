package com.fritzzz.videodownloader

import android.app.*
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.*
import java.io.File

class DownloadService : Service() {
 private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
 @Volatile private var processId: String? = null
 override fun onBind(intent: Intent?): IBinder? = null
 override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
  val url = intent?.getStringExtra(EXTRA_URL) ?: run { stopSelf(startId); return START_NOT_STICKY }
  val quality = intent.getStringExtra(EXTRA_QUALITY) ?: "best"
  val audio = intent.getBooleanExtra(EXTRA_AUDIO, false)\n  val trimStart = intent.getStringExtra(EXTRA_TRIM_START).orEmpty()\n  val trimEnd = intent.getStringExtra(EXTRA_TRIM_END).orEmpty()
  createChannel(); startForeground(NOTIFICATION_ID, notification("Preparing download", 0, true))
  scope.launch {
   val id = "download-" + startId; processId = id
   try {
    val folder = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "VideoDownloader")
    folder.mkdirs()
    val request = YoutubeDLRequest(url)
    request.addOption("-o", File(folder, "%(title).180B.%(ext)s").absolutePath)
    request.addOption("--no-playlist"); request.addOption("--newline"); request.addOption("--no-mtime")\n    if (trimStart.isNotBlank() && trimEnd.isNotBlank()) { request.addOption("--download-sections", "*" + trimStart + "-" + trimEnd); request.addOption("--force-keyframes-at-cuts") }
    if (audio) {
     request.addOption("-x"); request.addOption("--audio-format", "mp3"); request.addOption("--audio-quality", "0")
    } else {
     val fmt = when (quality) {
      "2160" -> "bestvideo[height<=2160]+bestaudio/best[height<=2160]"
      "1440" -> "bestvideo[height<=1440]+bestaudio/best[height<=1440]"
      "1080" -> "bestvideo[height<=1080]+bestaudio/best[height<=1080]"
      "720" -> "bestvideo[height<=720]+bestaudio/best[height<=720]"
      "480" -> "bestvideo[height<=480]+bestaudio/best[height<=480]"
      "360" -> "bestvideo[height<=360]+bestaudio/best[height<=360]"
      else -> "bestvideo+bestaudio/best"
     }
     request.addOption("-f", fmt); request.addOption("--merge-output-format", "mp4")
    }
    YoutubeDL.getInstance().execute(request, { progress, eta ->
     val p = progress.toInt().coerceIn(0, 100)
     val suffix = if (eta > 0) " · " + eta + "s left" else ""
     getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification("Downloading " + p + "%" + suffix, p, true))
    }, id)
    getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification("Download finished. See app download storage.", 100, false))
   } catch (e: Exception) {
    getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification("Download failed: " + (e.message ?: "Unknown error"), 0, false))
   } finally { processId = null; stopSelf(startId) }
  }
  return START_NOT_STICKY
 }
 override fun onDestroy() { processId?.let { runCatching { YoutubeDL.getInstance().destroyProcessById(it) } }; scope.cancel(); super.onDestroy() }
 private fun createChannel() { if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW)) }
 private fun notification(msg: String, progress: Int, ongoing: Boolean): Notification = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("Video Downloader").setContentText(msg).setProgress(100, progress, false).setOngoing(ongoing).build()
 companion object { const val EXTRA_URL = "url"; const val EXTRA_QUALITY = "quality"; const val EXTRA_AUDIO = "audio"; const val EXTRA_TRIM_START = "trim_start"; const val EXTRA_TRIM_END = "trim_end"; private const val CHANNEL = "video_downloads"; private const val NOTIFICATION_ID = 4102 }
}

package com.fritzzz.videodownloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob\nimport kotlinx.coroutines.sync.Mutex\nimport kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var processId: String? = null\n    private val queueMutex = Mutex()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra(EXTRA_URL) ?: run {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val audio = intent.getBooleanExtra(EXTRA_AUDIO, false)
        val formatId = intent.getStringExtra(EXTRA_FORMAT_ID).orEmpty()
        val trimStart = intent.getStringExtra(EXTRA_TRIM_START).orEmpty()
        val trimEnd = intent.getStringExtra(EXTRA_TRIM_END).orEmpty()

        createChannel()
        startForeground(NOTIFICATION_ID, notification("Preparing download", 0, true))
        scope.launch {
            val id = "download-$startId"
            processId = id
            try {
                // The downloader library supports direct writes to the public Download directory.
                val folder = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "VideoDownloader"
                )
                if (!folder.exists() && !folder.mkdirs()) error("Cannot create Downloads/VideoDownloader")
                val request = YoutubeDLRequest(url)
                request.addOption("-o", File(folder, "%(title).180B.%(ext)s").absolutePath)
                request.addOption("--no-playlist")
                request.addOption("--newline")
                request.addOption("--no-mtime")

                if (trimStart.isNotBlank() && trimEnd.isNotBlank()) {
                    request.addOption("--download-sections", "*$trimStart-$trimEnd")
                    request.addOption("--force-keyframes-at-cuts")
                }

                if (audio) {
                    request.addOption("-x")
                    request.addOption("--audio-format", "mp3")
                    request.addOption("--audio-quality", "0")
                } else {
                    if (formatId.isNotBlank()) {
                        // A selected video-only stream is paired with the best available audio stream.
                        request.addOption("-f", "$formatId+bestaudio/$formatId")
                    } else {
                        request.addOption("-f", "bestvideo+bestaudio/best")
                    }
                    request.addOption("--merge-output-format", "mp4")
                }

                DownloadHistory.add(this@DownloadService, url, "Downloading")\n                YoutubeDL.getInstance().execute(request, id) { progress, eta, _ ->
                    val pct = progress.toInt().coerceIn(0, 100)
                    val etaText = if (eta > 0) " · ${eta}s left" else ""
                    getSystemService(NotificationManager::class.java).notify(
                        NOTIFICATION_ID,
                        notification("Downloading $pct%$etaText", pct, true)
                    )
                }
                getSystemService(NotificationManager::class.java).notify(
                    NOTIFICATION_ID,
                    notification("Download finished. Saved in Downloads/VideoDownloader.", 100, false)
                )
            } catch (e: Exception) {
                getSystemService(NotificationManager::class.java).notify(
                    NOTIFICATION_ID,
                    notification("Download failed: ${e.message ?: "Unknown error"}", 0, false)
                )
            } finally {
                processId = null
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        processId?.let { runCatching { YoutubeDL.getInstance().destroyProcessById(it) } }
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(message: String, progress: Int, ongoing: Boolean): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Video Downloader")
            .setContentText(message)
            .setProgress(100, progress, false)
            .setOngoing(ongoing)
            .build()

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_AUDIO = "audio"
        const val EXTRA_FORMAT_ID = "format_id"
        const val EXTRA_TRIM_START = "trim_start"
        const val EXTRA_TRIM_END = "trim_end"
        private const val CHANNEL = "video_downloads"
        private const val NOTIFICATION_ID = 4102
    }
}

package com.fritzzz.videodownloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueMutex = Mutex()
    @Volatile private var processId: String? = null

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
        startForeground(NOTIFICATION_ID, notification("Added to download queue", 0, true))
        scope.launch {
            queueMutex.withLock {
                val id = "download-$startId"
                processId = id
                DownloadHistory.add(this@DownloadService, url, "Downloading")
                var temporaryFolder: File? = null
                try {
                    if (Build.VERSION.SDK_INT <= 28 &&
                        checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                    ) {
                        error("Storage permission is required to save files on this Android version.")
                    }

                    val jobRoot = File(
                        getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir,
                        "VideoDownloader"
                    )
                    val folder = File(jobRoot, startId.toString())
                    temporaryFolder = folder
                    if (!folder.exists() && !folder.mkdirs()) error("Cannot create the temporary download folder.")

                    val request = YoutubeDLRequest(url)
                    request.addOption("-o", File(folder, "%(title).180B.%(ext)s").absolutePath)
                    request.addOption("--no-playlist")
                    request.addOption("--newline")
                    request.addOption("--no-mtime")

                    val hasTrimStart = trimStart.isNotBlank()
                    val hasTrimEnd = trimEnd.isNotBlank()
                    if (hasTrimStart != hasTrimEnd) {
                        error("Both trim start and end times are required.")
                    }
                    if (hasTrimStart && hasTrimEnd) {
                        val startSeconds = trimStart.toLongOrNull()
                            ?: error("Trim start must be a valid number of seconds.")
                        val endSeconds = trimEnd.toLongOrNull()
                            ?: error("Trim end must be a valid number of seconds.")
                        if (startSeconds < 0 || endSeconds <= startSeconds) {
                            error("Trim end must be greater than trim start.")
                        }
                        request.addOption("--download-sections", "*$startSeconds-$endSeconds")
                        request.addOption("--force-keyframes-at-cuts")
                    }

                    if (audio) {
                        // Respect the audio format selected in the source format picker.
                        // Without this, the UI selection was silently ignored and yt-dlp
                        // always chose its own best audio stream.
                        if (formatId.isNotBlank()) request.addOption("-f", formatId)
                        request.addOption("-x")
                        request.addOption("--audio-format", "mp3")
                        request.addOption("--audio-quality", "0")
                    } else {
                        if (formatId.isNotBlank()) request.addOption("-f", "$formatId+bestaudio/$formatId")
                        else request.addOption("-f", "bestvideo+bestaudio/best")
                        request.addOption("--merge-output-format", "mp4")
                    }

                    YoutubeDL.getInstance().execute(request, id, false) { progress, eta, _ ->
                        val pct = progress.toInt().coerceIn(0, 100)
                        val etaText = if (eta > 0) " · ${eta}s left" else ""
                        getSystemService(NotificationManager::class.java).notify(
                            NOTIFICATION_ID,
                            notification("Downloading $pct%$etaText", pct, true)
                        )
                    }

                    // Only publish actual media. yt-dlp may also leave metadata, subtitles,
                    // thumbnails, and other sidecars in the output directory.
                    val mediaExtensions = setOf(
                        "mp4", "m4v", "mkv", "webm", "mov", "avi", "flv", "3gp",
                        "mp3", "m4a", "aac", "opus", "ogg", "oga", "wav", "flac"
                    )
                    val outputs = folder.listFiles()?.filter { file ->
                        file.isFile && file.extension.lowercase() in mediaExtensions &&
                            !file.name.endsWith(".part", ignoreCase = true) &&
                            !file.name.endsWith(".ytdl", ignoreCase = true) &&
                            !file.name.endsWith(".temp", ignoreCase = true)
                    }?.sortedBy { it.name }.orEmpty()
                    if (outputs.isEmpty()) error("The media engine finished without producing an output file.")

                    outputs.forEach { output ->
                        if (Build.VERSION.SDK_INT >= 29) {
                            val extension = output.extension.lowercase()
                            val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                                ?: "application/octet-stream"
                            val values = ContentValues().apply {
                                put(MediaStore.MediaColumns.DISPLAY_NAME, uniqueMediaStoreName(output.name))
                                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                                put(
                                    MediaStore.MediaColumns.RELATIVE_PATH,
                                    "${Environment.DIRECTORY_DOWNLOADS}/VideoDownloader"
                                )
                                put(MediaStore.MediaColumns.IS_PENDING, 1)
                            }
                            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                                ?: error("Android could not create the Downloads media entry.")
                            try {
                                val destination = contentResolver.openOutputStream(uri, "w")
                                    ?: error("Android could not open the Downloads output stream.")
                                destination.use { stream ->
                                    output.inputStream().use { input -> input.copyTo(stream) }
                                }
                                val published = ContentValues().apply {
                                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                                }
                                val updatedRows = contentResolver.update(uri, published, null, null)
                                if (updatedRows != 1) {
                                    error("Android could not publish the completed download.")
                                }
                            } catch (e: Exception) {
                                contentResolver.delete(uri, null, null)
                                throw e
                            }
                        } else {
                            val publicFolder = File(
                                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                                "VideoDownloader"
                            )
                            if (!publicFolder.exists() && !publicFolder.mkdirs()) {
                                error("Cannot create Downloads/VideoDownloader.")
                            }
                            val destination = uniqueLegacyDestination(publicFolder, output.name)
                            try {
                                output.copyTo(destination, overwrite = false)
                            } catch (e: Exception) {
                                // Do not leave a truncated file that looks like a completed download.
                                runCatching { destination.delete() }
                                throw e
                            }
                        }
                    }

                    DownloadHistory.add(this@DownloadService, url, "Completed")
                    getSystemService(NotificationManager::class.java).notify(
                        NOTIFICATION_ID,
                        notification("Saved in Downloads/VideoDownloader.", 100, false)
                    )
                } catch (e: Exception) {
                    DownloadHistory.add(this@DownloadService, url, "Failed: ${e.message ?: "unknown error"}")
                    getSystemService(NotificationManager::class.java).notify(
                        NOTIFICATION_ID,
                        notification("Download failed: ${e.message ?: "Unknown error"}", 0, false)
                    )
                } finally {
                    processId = null
                    runCatching { temporaryFolder?.deleteRecursively() }
                    stopSelf(startId)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        processId?.let { runCatching { YoutubeDL.getInstance().destroyProcessById(it) } }
        scope.cancel()
        super.onDestroy()
    }

    private fun uniqueLegacyDestination(directory: File, fileName: String): File {
        val original = File(directory, fileName)
        if (!original.exists()) return original
        val base = original.nameWithoutExtension
        val extension = original.extension
        var suffix = 1
        while (true) {
            val candidateName = if (extension.isEmpty()) "$base ($suffix)" else "$base ($suffix).$extension"
            val candidate = File(directory, candidateName)
            if (!candidate.exists()) return candidate
            suffix++
        }
    }

    private fun uniqueMediaStoreName(fileName: String): String {
        val base = fileName.substringBeforeLast('.', fileName)
        val extension = fileName.substringAfterLast('.', "")
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        var candidate = fileName
        var suffix = 1
        while (true) {
            val selection = MediaStore.MediaColumns.DISPLAY_NAME + " = ? AND " + MediaStore.MediaColumns.RELATIVE_PATH + " = ?"
            val args = arrayOf(candidate, Environment.DIRECTORY_DOWNLOADS + "/VideoDownloader/")
            val exists = contentResolver.query(collection, arrayOf(MediaStore.MediaColumns._ID), selection, args, null)?.use {
                it.moveToFirst()
            } ?: false
            if (!exists) return candidate
            candidate = if (extension.isEmpty()) "$base ($suffix)" else "$base ($suffix).$extension"
            suffix++
        }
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

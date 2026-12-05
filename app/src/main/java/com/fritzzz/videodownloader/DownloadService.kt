package com.fritzzz.videodownloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.annotation.RequiresApi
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
import java.io.IOException

class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueMutex = Mutex()

    @Volatile private var currentProcessId: String? = null
    @Volatile private var currentUrl: String? = null
    @Volatile private var currentSpec: DownloadSpec? = null
    @Volatile private var cancelledProcessId: String? = null
    @Volatile private var timedOutProcessId: String? = null

    private var pendingDownloads: Int = 0
    private var latestStartId: Int = 0
    private var cancelNextQueued: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        scope.launch { cleanupStaleTemporaryFolders() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Track every delivered start ID, including cancel and retry actions. The
        // service can only stop with an ID that is at least as new as all requests.
        synchronized(this) { latestStartId = maxOf(latestStartId, startId) }

        if (intent?.action == ACTION_CANCEL_CURRENT) {
            handleCancel(startId)
            return START_NOT_STICKY
        }

        val url = intent?.getStringExtra(EXTRA_URL)
        if (url.isNullOrBlank()) {
            // A startForegroundService() request that carries no work must be
            // stopped promptly so Android does not report a missing notification.
            stopSelfResult(startId)
            return START_NOT_STICKY
        }

        val spec = DownloadSpec(
            url = url,
            audio = intent.getBooleanExtra(EXTRA_AUDIO, false),
            formatId = intent.getStringExtra(EXTRA_FORMAT_ID).orEmpty(),
            formatHasAudio = intent.getBooleanExtra(EXTRA_FORMAT_HAS_AUDIO, false),
            trimStart = intent.getStringExtra(EXTRA_TRIM_START).orEmpty(),
            trimEnd = intent.getStringExtra(EXTRA_TRIM_END).orEmpty()
        )
        currentSpec = spec

        val shouldEnterForeground = synchronized(this) {
            val wasIdle = pendingDownloads == 0
            pendingDownloads++
            wasIdle
        }
        if (shouldEnterForeground) {
            startForeground(
                NOTIFICATION_ID,
                notification(getString(R.string.notification_queued), 0, ongoing = true)
            )
        }

        scope.launch {
            queueMutex.withLock {
                runDownload(startId, spec)
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun runDownload(startId: Int, spec: DownloadSpec) {
        val id = "download-$startId"
        val jobRoot = File(
            getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir,
            "VideoDownloader"
        )
        val folder = File(jobRoot, DownloadRules.tempFolderName(spec.url))
        var keepPartial = false
        var finalMessage: String? = null
        var failedButRetryable = false

        try {
            synchronized(this) {
                currentProcessId = id
                currentUrl = spec.url
                if (cancelNextQueued) {
                    cancelledProcessId = id
                    cancelNextQueued = false
                }
            }
            notifyProgress(
                if (cancelledProcessId == id) getString(R.string.notification_cancelling)
                else getString(R.string.notification_starting),
                0
            )

            // History persistence must never bypass queue accounting/final cleanup.
            runCatching { DownloadHistory.add(this, spec.url, "Downloading") }

            if (!DownloadRules.isHttpUrl(spec.url)) {
                throw IllegalArgumentException(getString(R.string.error_invalid_url))
            }
            if (Build.VERSION.SDK_INT <= 28 &&
                checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                throw IllegalStateException(getString(R.string.error_storage_permission))
            }

            MediaEngine.ensureInitialized(this)

            if (!folder.exists() && !folder.mkdirs()) {
                throw IOException(getString(R.string.error_temp_folder))
            }

            val request = YoutubeDLRequest(spec.url).apply {
                addOption("-o", File(folder, "%(title).180B.%(ext)s").absolutePath)
                addOption("--no-playlist")
                addOption("--newline")
                addOption("--no-mtime")
                // Keep partial files so a failed or interrupted transfer can resume.
                addOption("--continue")
            }

            DownloadRules.parseTrimRange(spec.trimStart, spec.trimEnd)?.let { range ->
                request.addOption("--download-sections", "*${range.startSeconds}-${range.endSeconds}")
                request.addOption("--force-keyframes-at-cuts")
            }

            if (spec.audio) {
                if (spec.formatId.isNotBlank()) request.addOption("-f", spec.formatId)
                request.addOption("-x")
                request.addOption("--audio-format", "mp3")
                request.addOption("--audio-quality", "0")
            } else {
                request.addOption(
                    "-f",
                    DownloadRules.formatSelector(spec.formatId, spec.formatHasAudio)
                )
                // WebM/AV1/Opus sources cannot always be muxed into MP4.
                request.addOption("--merge-output-format", "mp4/mkv")
            }

            checkCancelled(id)
            YoutubeDL.getInstance().execute(request, id, false) { progress, eta, _ ->
                if (cancelledProcessId != id) {
                    val pct = progress.toInt().coerceIn(0, 100)
                    val etaText = if (eta > 0) getString(R.string.notification_eta, eta) else ""
                    notifyProgress(getString(R.string.notification_progress, pct, etaText), pct)
                }
            }
            checkCancelled(id)

            publishOutputs(folder, id)
            checkCancelled(id)

            runCatching { DownloadHistory.add(this, spec.url, "Completed") }
            finalMessage = getString(R.string.notification_saved)
        } catch (e: YoutubeDL.CanceledException) {
            runCatching { DownloadHistory.add(this, spec.url, "Cancelled") }
            finalMessage = getString(R.string.notification_cancelled)
        } catch (e: CancelledDownloadException) {
            runCatching { DownloadHistory.add(this, spec.url, "Cancelled") }
            finalMessage = getString(R.string.notification_cancelled)
        } catch (e: Exception) {
            val exceededServiceLimit = timedOutProcessId == id
            val wasCancelled = cancelledProcessId == id && !exceededServiceLimit
            when {
                exceededServiceLimit -> {
                    runCatching {
                        DownloadHistory.add(
                            this,
                            spec.url,
                            "Failed: Android foreground-service time limit reached"
                        )
                    }
                    finalMessage = getString(R.string.notification_timeout)
                }
                wasCancelled -> {
                    runCatching { DownloadHistory.add(this, spec.url, "Cancelled") }
                    finalMessage = getString(R.string.notification_cancelled)
                }
                else -> {
                    Log.e(TAG, "Download failed for $currentUrl", e)
                    val reason = DownloadRules.friendlyErrorMessage(e.message)
                    runCatching { DownloadHistory.add(this, spec.url, "Failed: $reason") }
                    finalMessage = getString(R.string.notification_failed, reason)
                    failedButRetryable = true
                    keepPartial = true
                }
            }
        } finally {
            val remaining = synchronized(this) {
                currentProcessId = null
                currentUrl = null
                cancelledProcessId = null
                timedOutProcessId = null
                pendingDownloads = (pendingDownloads - 1).coerceAtLeast(0)
                pendingDownloads
            }
            if (!keepPartial) {
                runCatching { folder.deleteRecursively() }
            }
            if (remaining == 0) {
                val stopId = synchronized(this) { latestStartId }
                stopForeground(STOP_FOREGROUND_REMOVE)
                finalMessage?.let { message ->
                    val retrySpec = if (failedButRetryable) spec else null
                    notifyFinal(message, retrySpec)
                }
                stopSelfResult(stopId)
            }
        }
    }

    private fun publishOutputs(folder: File, id: String) {
        // Only publish actual media. yt-dlp may also leave metadata, subtitles,
        // thumbnails, and other sidecars in the output directory.
        val outputs = folder.listFiles()
            ?.filter { file -> file.isFile && DownloadRules.isPublishableMediaFileName(file.name) }
            ?.sortedBy { it.name }
            .orEmpty()
        if (outputs.isEmpty()) {
            throw IOException(getString(R.string.error_no_output))
        }

        outputs.forEach { output ->
            checkCancelled(id)
            if (Build.VERSION.SDK_INT >= 29) {
                publishToMediaStore(output, id)
            } else {
                publishToLegacyStorage(output, id)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun publishToMediaStore(output: File, id: String) {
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
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val uri = contentResolver.insert(collection, values)
            ?: throw IOException(getString(R.string.error_media_store_entry))
        try {
            val destination = contentResolver.openOutputStream(uri, "w")
                ?: throw IOException(getString(R.string.error_media_store_stream))
            destination.use { stream ->
                output.inputStream().use { input -> input.copyTo(stream) }
            }
            checkCancelled(id)
            val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            val updatedRows = contentResolver.update(uri, published, null, null)
            if (updatedRows != 1) {
                throw IOException(getString(R.string.error_media_store_publish))
            }
        } catch (e: Exception) {
            contentResolver.delete(uri, null, null)
            throw e
        }
    }

    private fun publishToLegacyStorage(output: File, id: String) {
        val publicFolder = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "VideoDownloader"
        )
        if (!publicFolder.exists() && !publicFolder.mkdirs()) {
            throw IOException(getString(R.string.error_legacy_folder))
        }
        // createNewFile() reserves the name atomically, so a failed copy can never
        // delete a file that another writer created in the meantime.
        val destination = createLegacyDestination(publicFolder, output.name)
        try {
            output.copyTo(destination, overwrite = true)
            if (cancelledProcessId == id) {
                destination.delete()
                throw CancelledDownloadException()
            }
        } catch (e: Exception) {
            runCatching { destination.delete() }
            throw e
        }
    }

    private fun createLegacyDestination(directory: File, fileName: String): File {
        val base = fileName.substringBeforeLast('.', fileName)
        val extension = fileName.substringAfterLast('.', "")
        var suffix = 0
        while (true) {
            val candidate = when {
                suffix == 0 -> fileName
                extension.isEmpty() -> "$base ($suffix)"
                else -> "$base ($suffix).$extension"
            }
            val file = File(directory, candidate)
            try {
                if (file.createNewFile()) return file
            } catch (_: IOException) {
                // Try the next candidate.
            }
            suffix++
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun uniqueMediaStoreName(fileName: String): String {
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        return DownloadRules.uniqueFileName(fileName) { candidate ->
            val selection = MediaStore.MediaColumns.DISPLAY_NAME + " = ? AND " +
                MediaStore.MediaColumns.RELATIVE_PATH + " = ?"
            val args = arrayOf(candidate, Environment.DIRECTORY_DOWNLOADS + "/VideoDownloader/")
            contentResolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID),
                selection,
                args,
                null
            )?.use { it.moveToFirst() } ?: false
        }
    }

    private fun handleCancel(startId: Int) {
        val (activeId, hasPending) = synchronized(this) {
            val active = currentProcessId
            if (active != null) {
                cancelledProcessId = active
            } else if (pendingDownloads > 0) {
                // Preserve cancellation taps during the handoff between queued jobs.
                cancelNextQueued = true
            }
            active to (pendingDownloads > 0)
        }

        if (activeId != null) {
            notifyProgress(getString(R.string.notification_cancelling), 0)
            runCatching { YoutubeDL.getInstance().destroyProcessById(activeId) }
        } else if (hasPending) {
            notifyProgress(getString(R.string.notification_cancelling_queued), 0)
        } else {
            stopSelfResult(startId)
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15 limits dataSync foreground services to six hours per rolling
        // day. Stop synchronously within the system grace period; never leave a
        // timed-out foreground service running while waiting for coroutine cleanup.
        val spec = currentSpec
        val activeUrl = synchronized(this) { currentUrl }
        if (!activeUrl.isNullOrBlank()) {
            runCatching {
                DownloadHistory.add(
                    this,
                    activeUrl,
                    "Failed: Android foreground-service time limit reached"
                )
            }
        }
        val activeId = synchronized(this) { currentProcessId }
        if (activeId != null) {
            timedOutProcessId = activeId
            cancelledProcessId = activeId
            runCatching { YoutubeDL.getInstance().destroyProcessById(activeId) }
        }
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        notifyFinal(getString(R.string.notification_timeout), retrySpec = spec)
        stopSelf()
    }

    override fun onDestroy() {
        currentProcessId?.let { runCatching { YoutubeDL.getInstance().destroyProcessById(it) } }
        scope.cancel()
        super.onDestroy()
    }

    private fun cleanupStaleTemporaryFolders() {
        val root = File(
            getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir,
            "VideoDownloader"
        )
        val cutoff = System.currentTimeMillis() - STALE_TEMP_MILLIS
        root.listFiles()?.forEach { entry ->
            if (entry.isDirectory && entry.lastModified() < cutoff) {
                runCatching { entry.deleteRecursively() }
            }
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notifyProgress(message: String, progress: Int) {
        getSystemService(NotificationManager::class.java).notify(
            NOTIFICATION_ID,
            notification(message, progress, ongoing = true)
        )
    }

    private fun notifyFinal(message: String, retrySpec: DownloadSpec?) {
        getSystemService(NotificationManager::class.java).notify(
            FINAL_NOTIFICATION_ID,
            notification(message, progress = 0, ongoing = false, retrySpec = retrySpec)
        )
    }

    private fun notification(
        message: String,
        progress: Int,
        ongoing: Boolean,
        retrySpec: DownloadSpec? = null
    ): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(openAppPendingIntent())
            .setOnlyAlertOnce(ongoing)
            .setAutoCancel(!ongoing)
            .setOngoing(ongoing)
            .setCategory(
                if (ongoing) NotificationCompat.CATEGORY_PROGRESS
                else NotificationCompat.CATEGORY_STATUS
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (ongoing) {
            if (progress in 1..99) builder.setProgress(100, progress, false)
            else builder.setProgress(0, 0, true)
            builder.addAction(
                0,
                getString(R.string.notification_cancel),
                cancelPendingIntent()
            )
            builder.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }
        if (retrySpec != null) {
            builder.addAction(
                0,
                getString(R.string.notification_retry),
                retryPendingIntent(retrySpec)
            )
        }
        return builder.build()
    }

    private fun openAppPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            this,
            REQUEST_OPEN,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelPendingIntent(): PendingIntent {
        val intent = Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL_CURRENT)
        return PendingIntent.getService(
            this,
            REQUEST_CANCEL,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun retryPendingIntent(spec: DownloadSpec): PendingIntent {
        val intent = Intent(this, DownloadService::class.java).apply {
            action = ACTION_RETRY
            putExtra(EXTRA_URL, spec.url)
            putExtra(EXTRA_AUDIO, spec.audio)
            putExtra(EXTRA_FORMAT_ID, spec.formatId)
            putExtra(EXTRA_FORMAT_HAS_AUDIO, spec.formatHasAudio)
            putExtra(EXTRA_TRIM_START, spec.trimStart)
            putExtra(EXTRA_TRIM_END, spec.trimEnd)
        }
        return if (Build.VERSION.SDK_INT >= 26) {
            PendingIntent.getForegroundService(
                this,
                REQUEST_RETRY,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                this,
                REQUEST_RETRY,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    private fun checkCancelled(id: String) {
        if (cancelledProcessId == id) throw CancelledDownloadException()
    }

    private class CancelledDownloadException : Exception("Download cancelled.")

    data class DownloadSpec(
        val url: String,
        val audio: Boolean,
        val formatId: String,
        val formatHasAudio: Boolean,
        val trimStart: String,
        val trimEnd: String
    )

    companion object {
        private const val TAG = "DownloadService"
        const val ACTION_CANCEL_CURRENT = "com.fritzzz.videodownloader.CANCEL_CURRENT"
        const val ACTION_RETRY = "com.fritzzz.videodownloader.RETRY_DOWNLOAD"
        const val EXTRA_URL = "url"
        const val EXTRA_AUDIO = "audio"
        const val EXTRA_FORMAT_ID = "format_id"
        const val EXTRA_FORMAT_HAS_AUDIO = "format_has_audio"
        const val EXTRA_TRIM_START = "trim_start"
        const val EXTRA_TRIM_END = "trim_end"

        private const val CHANNEL = "video_downloads"
        private const val NOTIFICATION_ID = 4102
        private const val FINAL_NOTIFICATION_ID = 4104
        private const val REQUEST_OPEN = 4101
        private const val REQUEST_CANCEL = 4103
        private const val REQUEST_RETRY = 4105
        private const val STALE_TEMP_MILLIS = 7L * 24 * 60 * 60 * 1000
    }
}

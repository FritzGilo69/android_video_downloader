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
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobControls = mutableMapOf<String, JobControl>()
    private val pendingSpecs = LinkedHashMap<String, DownloadSpec>()
    private val activeIds = mutableSetOf<String>()
    private val runningJobs = mutableMapOf<String, Job>()
    private val lastHistoryProgress = ConcurrentHashMap<String, Int>()
    private val lastHistoryUpdateMillis = ConcurrentHashMap<String, Long>()
    private val lastMetricBytes = ConcurrentHashMap<String, Long>()
    private val lastMetricMillis = ConcurrentHashMap<String, Long>()
    private var latestStartId: Int = 0
    @Volatile private var serviceForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        scope.launch { cleanupStaleTemporaryFolders() }
        scope.launch {
            AppSettings.maxConcurrentDownloads.collect {
                scheduleDownloads()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Track every delivered start ID, including cancel and retry actions. The
        // service can only stop with an ID that is at least as new as all requests.
        synchronized(this) { latestStartId = maxOf(latestStartId, startId) }

        when (intent?.action) {
            ACTION_CANCEL_CURRENT -> {
                handleCancel(startId, intent.getStringExtra(EXTRA_DOWNLOAD_ID))
                return START_NOT_STICKY
            }
            ACTION_PAUSE_DOWNLOAD -> {
                handlePause(
                    startId,
                    intent.getStringExtra(EXTRA_DOWNLOAD_ID).orEmpty()
                )
                return START_NOT_STICKY
            }
            ACTION_DELETE_DOWNLOAD -> {
                handleDelete(
                    startId,
                    intent.getStringExtra(EXTRA_DOWNLOAD_ID).orEmpty()
                )
                return START_NOT_STICKY
            }
        }

        val url = intent?.getStringExtra(EXTRA_URL)
        if (url.isNullOrBlank()) {
            // A startForegroundService() request that carries no work must be
            // stopped promptly so Android does not report a missing notification.
            stopSelfResult(startId)
            return START_NOT_STICKY
        }

        val spec = DownloadSpec(
            id = intent.getStringExtra(EXTRA_DOWNLOAD_ID).takeIf { !it.isNullOrBlank() }
                ?: UUID.randomUUID().toString(),
            url = url,
            mode = runCatching {
                DownloadMode.valueOf(intent.getStringExtra(EXTRA_MODE).orEmpty())
            }.getOrDefault(DownloadMode.Video),
            formatId = intent.getStringExtra(EXTRA_FORMAT_ID).orEmpty(),
            formatHasAudio = intent.getBooleanExtra(EXTRA_FORMAT_HAS_AUDIO, false),
            maxHeight = intent.getIntExtra(EXTRA_MAX_HEIGHT, 0).takeIf { it > 0 },
            destinationUri = intent.getStringExtra(EXTRA_DESTINATION_URI).orEmpty(),
            trimStart = intent.getStringExtra(EXTRA_TRIM_START).orEmpty(),
            trimEnd = intent.getStringExtra(EXTRA_TRIM_END).orEmpty(),
            exactCut = intent.getBooleanExtra(EXTRA_EXACT_CUT, false),
            fileName = intent.getStringExtra(EXTRA_FILE_NAME).orEmpty(),
            estimatedBytes = intent.getLongExtra(EXTRA_ESTIMATED_BYTES, 0L)
        )
        val existing = DownloadHistory.find(this, spec.id)
        if (existing == null) {
            DownloadHistory.create(this, spec)
        } else {
            DownloadHistory.update(this, spec.id) {
                it.copy(
                    sourceUrl = DownloadRules.sourceUrlForStorage(spec.url),
                    url = DownloadRules.sanitizeForHistory(spec.url),
                    status = DownloadStatuses.QUEUED,
                    mode = spec.mode,
                    fileName = spec.fileName,
                    formatId = spec.formatId,
                    formatHasAudio = spec.formatHasAudio,
                    maxHeight = spec.maxHeight,
                    destinationUri = spec.destinationUri,
                    trimStart = spec.trimStart,
                    trimEnd = spec.trimEnd,
                    estimatedBytes = spec.estimatedBytes,
                    progress = if (it.status == DownloadStatuses.PAUSED ||
                        it.status == DownloadStatuses.INTERRUPTED ||
                        it.status.startsWith("Failed")
                    ) it.progress else 0
                )
            }
        }
        val shouldEnterForeground = synchronized(this) {
            val wasIdle = jobControls.isEmpty()
            if (!jobControls.containsKey(spec.id)) {
                jobControls[spec.id] = JobControl(spec)
                pendingSpecs[spec.id] = spec
            }
            wasIdle
        }
        if (shouldEnterForeground || !serviceForeground) {
            startForeground(
                NOTIFICATION_ID,
                notification(
                    getString(R.string.notification_queued),
                    0,
                    ongoing = true,
                    actionId = spec.id
                )
            )
            serviceForeground = true
        }
        scheduleDownloads()
        return START_NOT_STICKY
    }

    private fun scheduleDownloads() {
        val toLaunch = synchronized(this) {
            val capacity = (AppSettings.maxConcurrentDownloads.value - activeIds.size)
                .coerceAtLeast(0)
            val next = pendingSpecs.values.take(capacity)
            next.forEach { spec ->
                pendingSpecs.remove(spec.id)
                activeIds += spec.id
            }
            next
        }
        toLaunch.forEach { spec ->
            val job = scope.launch { runDownload(spec) }
            synchronized(this) { runningJobs[spec.id] = job }
            job.invokeOnCompletion {
                synchronized(this) { runningJobs.remove(spec.id) }
            }
        }
        updateAggregateNotification()
    }

    private suspend fun runDownload(spec: DownloadSpec) {
        val id = spec.id
        val jobRoot = File(
            getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir,
            getString(R.string.app_name)
        )
        val folder = File(jobRoot, DownloadRules.tempFolderName(spec.id + spec.url))
        var keepPartial = false
        var finalMessage: String? = null
        var failedButRetryable = false

        try {
            lastHistoryProgress[id] = -1
            lastHistoryUpdateMillis[id] = 0L
            checkControl(id)
            val trimRange = runCatching { DownloadRules.parseTrimRange(spec.trimStart, spec.trimEnd) }.getOrNull()
            val startDetail = trimRange?.let {
                DownloadStatusText.trimSummary(this, it, spec.exactCut)
            } ?: getString(R.string.status_connecting_source)
            updateHistory(spec) {
                it.copy(
                    status = DownloadStatuses.DOWNLOADING,
                    progress = 0,
                    etaSeconds = 0L,
                    speedBytesPerSecond = 0L,
                    statusDetail = startDetail
                )
            }
            notifyProgress(id, startDetail, 0, 0L)

            if (!DownloadRules.isHttpUrl(spec.url)) {
                throw IllegalArgumentException(getString(R.string.error_invalid_url))
            }
            if (Build.VERSION.SDK_INT <= 28 && spec.destinationUri.isBlank() &&
                checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                throw IllegalStateException(getString(R.string.error_storage_permission))
            }
            checkStorage(spec)

            if (spec.mode != DownloadMode.File) MediaEngine.ensureInitialized(this)

            if (!folder.exists() && !folder.mkdirs()) {
                throw IOException(getString(R.string.error_temp_folder))
            }

            val published = if (spec.mode == DownloadMode.File) {
                publishSingle(
                    downloadHttpFile(folder, id, spec),
                    id,
                    spec.destinationUri,
                    spec
                )
            } else {
                publishOutputs(downloadMedia(folder, id, spec), id, spec.destinationUri, spec)
            }
            checkControl(id)
            updateHistory(spec) {
                it.copy(
                    status = DownloadStatuses.COMPLETED,
                    progress = 100,
                    etaSeconds = 0L,
                    outputUri = published.uri,
                    outputPath = published.path,
                    fileName = published.fileName.ifBlank { it.fileName },
                    sizeBytes = published.sizeBytes,
                    downloadedBytes = published.sizeBytes,
                    speedBytesPerSecond = 0L,
                    statusDetail = ""
                )
            }
            finalMessage = getString(
                R.string.notification_saved,
                if (spec.destinationUri.isBlank()) {
                    getString(R.string.save_location_value)
                } else {
                    getString(R.string.selected_folder)
                }
            )
        } catch (_: DownloadPausedException) {
            keepPartial = true
            updateHistory(spec) {
                it.copy(
                    status = DownloadStatuses.PAUSED,
                    speedBytesPerSecond = 0L,
                    etaSeconds = 0L,
                    statusDetail = getString(R.string.status_paused_at, it.progress)
                )
            }
            finalMessage = getString(R.string.notification_paused)
        } catch (e: YoutubeDL.CanceledException) {
            if (isPauseRequested(id)) {
                keepPartial = true
                updateHistory(spec) {
                    it.copy(
                        status = DownloadStatuses.PAUSED,
                        speedBytesPerSecond = 0L,
                        etaSeconds = 0L,
                        statusDetail = getString(R.string.status_paused_at, it.progress)
                    )
                }
                finalMessage = getString(R.string.notification_paused)
            } else if (isDeleteRequested(id)) {
                DownloadHistory.remove(this, id)
            } else {
                updateHistory(spec) {
                    it.copy(
                        status = DownloadStatuses.CANCELLED,
                        speedBytesPerSecond = 0L,
                        etaSeconds = 0L,
                        statusDetail = ""
                    )
                }
                finalMessage = getString(R.string.notification_cancelled)
            }
        } catch (e: CancelledDownloadException) {
            if (isDeleteRequested(id)) {
                DownloadHistory.remove(this, id)
            } else {
                updateHistory(spec) {
                    it.copy(
                        status = DownloadStatuses.CANCELLED,
                        speedBytesPerSecond = 0L,
                        etaSeconds = 0L,
                        statusDetail = ""
                    )
                }
                finalMessage = getString(R.string.notification_cancelled)
            }
        } catch (_: DeleteDownloadException) {
            DownloadHistory.remove(this, id)
        } catch (e: Exception) {
            val exceededServiceLimit = isTimedOut(id)
            val wasPaused = isPauseRequested(id)
            val wasDeleted = isDeleteRequested(id)
            val wasCancelled = isCancelRequested(id) && !exceededServiceLimit
            when {
                exceededServiceLimit -> {
                    keepPartial = true
                    updateHistory(spec) {
                        it.copy(
                            status = DownloadStatuses.failed(
                                getString(R.string.status_fgs_timeout_reason)
                            ),
                            speedBytesPerSecond = 0L,
                            etaSeconds = 0L,
                            statusDetail = ""
                        )
                    }
                    finalMessage = getString(R.string.notification_timeout)
                    failedButRetryable = true
                }
                wasPaused -> {
                    keepPartial = true
                    updateHistory(spec) {
                        it.copy(
                            status = DownloadStatuses.PAUSED,
                            speedBytesPerSecond = 0L,
                            etaSeconds = 0L,
                            statusDetail = getString(R.string.status_paused_at, it.progress)
                        )
                    }
                    finalMessage = getString(R.string.notification_paused)
                }
                wasDeleted -> {
                    DownloadHistory.remove(this, id)
                }
                wasCancelled -> {
                    updateHistory(spec) {
                        it.copy(
                            status = DownloadStatuses.CANCELLED,
                            speedBytesPerSecond = 0L,
                            etaSeconds = 0L,
                            statusDetail = ""
                        )
                    }
                    finalMessage = getString(R.string.notification_cancelled)
                }
                else -> {
                    Log.e(TAG, "Download failed for ${spec.url}", e)
                    val reason = DownloadRules.friendlyErrorMessage(
                        e.message,
                        getString(R.string.error_unknown)
                    )
                    updateHistory(spec) {
                        it.copy(
                            status = DownloadStatuses.failed(reason),
                            speedBytesPerSecond = 0L,
                            etaSeconds = 0L,
                            statusDetail = ""
                        )
                    }
                    finalMessage = getString(R.string.notification_failed, reason)
                    failedButRetryable = true
                    keepPartial = true
                }
            }
        } finally {
            val shouldStop = synchronized(this) {
                activeIds.remove(id)
                pendingSpecs.remove(id)
                jobControls.remove(id)
                lastHistoryProgress.remove(id)
                lastHistoryUpdateMillis.remove(id)
                lastMetricBytes.remove(id)
                lastMetricMillis.remove(id)
                jobControls.isEmpty()
            }
            if (!keepPartial) {
                runCatching { folder.deleteRecursively() }
            }
            finalMessage?.let { message ->
                notifyFinal(message, if (failedButRetryable) spec else null)
            }
            scheduleDownloads()
            if (shouldStop) {
                val stopId = synchronized(this) { latestStartId }
                if (serviceForeground) stopForeground(STOP_FOREGROUND_REMOVE)
                serviceForeground = false
                stopSelfResult(stopId)
            }
        }
    }

    private fun updateHistory(spec: DownloadSpec, transform: (HistoryEntry) -> HistoryEntry) {
        runCatching { DownloadHistory.update(this, spec.id, transform) }
            .onFailure { Log.e(TAG, "Could not update history for ${spec.id}", it) }
    }

    private fun controlFor(id: String): JobControl? = synchronized(this) {
        jobControls[id]
    }

    private fun isPauseRequested(id: String): Boolean = controlFor(id)?.pauseRequested == true

    private fun isDeleteRequested(id: String): Boolean = controlFor(id)?.deleteRequested == true

    private fun isCancelRequested(id: String): Boolean = controlFor(id)?.cancelRequested == true

    private fun isTimedOut(id: String): Boolean = controlFor(id)?.timedOut == true

    private fun updateProgressHistory(
        spec: DownloadSpec,
        progress: Int,
        etaSeconds: Long,
        downloadedBytes: Long = 0L,
        totalBytes: Long = 0L,
        speedBytesPerSecond: Long = 0L,
        statusDetail: String = ""
    ) {
        val now = System.currentTimeMillis()
        val previous = lastHistoryProgress[spec.id] ?: -1
        val previousTime = lastHistoryUpdateMillis[spec.id] ?: 0L
        if (progress != previous || now - previousTime >= 500L) {
            lastHistoryProgress[spec.id] = progress
            lastHistoryUpdateMillis[spec.id] = now
            val safeDownloaded = downloadedBytes.coerceAtLeast(0L)
            val measuredSpeed = speedBytesPerSecond.takeIf { it > 0L }
                ?: rollingSpeed(spec.id, safeDownloaded, now)
            updateHistory(spec) {
                if (isPauseRequested(spec.id) || isCancelRequested(spec.id) || isDeleteRequested(spec.id)) {
                    return@updateHistory it
                }
                it.copy(
                    status = DownloadStatuses.DOWNLOADING,
                    progress = progress,
                    etaSeconds = etaSeconds,
                    sizeBytes = totalBytes.takeIf { value -> value > 0L } ?: it.sizeBytes,
                    estimatedBytes = totalBytes.takeIf { value -> value > 0L }
                        ?: it.estimatedBytes,
                    downloadedBytes = safeDownloaded.takeIf { value -> value > 0L } ?: it.downloadedBytes,
                    speedBytesPerSecond = measuredSpeed,
                    statusDetail = statusDetail.ifBlank { it.statusDetail }
                )
            }
        }
    }

    private fun rollingSpeed(id: String, bytes: Long, now: Long): Long {
        val previousBytes = lastMetricBytes.put(id, bytes) ?: bytes
        val previousMillis = lastMetricMillis.put(id, now) ?: now
        val elapsedMillis = now - previousMillis
        return if (elapsedMillis > 0L && bytes >= previousBytes) {
            ((bytes - previousBytes) * 1000L / elapsedMillis).coerceAtLeast(0L)
        } else {
            0L
        }
    }

    private fun checkStorage(spec: DownloadSpec) {
        val available = runCatching {
            android.os.StatFs(Environment.getExternalStorageDirectory().path).availableBytes
        }.getOrDefault(0L)
        if (available <= 0L) return
        val estimated = spec.estimatedBytes.takeIf { it > 0L }
            ?: if (spec.mode == DownloadMode.File) remoteContentLength(spec.url) else 0L
        val required = if (estimated > 0L) {
            (estimated * if (spec.mode == DownloadMode.Audio) 2.0 else 1.5).toLong() +
                128L * 1024L * 1024L
        } else {
            128L * 1024L * 1024L
        }
        if (available < required) throw IOException(getString(R.string.error_storage_low))
    }

    private fun remoteContentLength(url: String): Long {
        fun probe(method: String, range: String? = null): Long {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                useCaches = false
                if (range != null) setRequestProperty("Range", range)
            }
            return try {
                if (connection.responseCode !in 200..399) return 0L
                connection.getHeaderField("Content-Range")
                    ?.substringAfterLast('/')
                    ?.toLongOrNull()
                    ?: connection.contentLengthLong.coerceAtLeast(0L)
            } finally {
                runCatching { connection.inputStream.close() }
                connection.disconnect()
            }
        }
        return runCatching { probe("HEAD") }.getOrDefault(0L)
            .takeIf { it > 0L }
            ?: runCatching { probe("GET", "bytes=0-0") }.getOrDefault(0L)
    }

    private fun downloadMedia(folder: File, id: String, spec: DownloadSpec): File {
        val trimRange = DownloadRules.parseTrimRange(spec.trimStart, spec.trimEnd)
        val request = YoutubeDLRequest(spec.url).apply {
            addOption("--cache-dir", MediaEngine.cacheDir(this@DownloadService).absolutePath)
            addOption("-o", mediaOutputTemplate(folder, spec))
            addOption("--no-playlist")
            addOption("--newline")
            addOption("--no-mtime")
            addOption("--continue")
            addOption("--buffer-size", "64K")
            // A stalled HLS fragment must fail and be retried instead of
            // leaving the foreground service alive forever with no callback.
            addOption("--socket-timeout", "15")
            addOption("--retries", "3")
            addOption("--fragment-retries", "3")
            addOption("--extractor-retries", "2")
            if (trimRange == null && spec.mode != DownloadMode.Audio) {
                addOption("--http-chunk-size", "10M")
            }
            addOption(
                "--concurrent-fragments",
                if (AppSettings.smartDownload.value) {
                    AppSettings.downloadParts.value.toString()
                } else {
                    "1"
                }
            )
            AppSettings.maxSpeedKbps.value.takeIf { it > 0 }?.let {
                addOption("--limit-rate", "${it}K")
            }
        }

        trimRange?.let { range ->
            request.addOption("--download-sections", "*${range.startSeconds}-${range.endSeconds}")
            if (spec.exactCut) {
                request.addOption("--force-keyframes-at-cuts")
            }
        }

        if (spec.mode == DownloadMode.Audio) {
            request.addOption("-f", spec.formatId.ifBlank { "bestaudio/best" })
            request.addOption("-x")
            request.addOption("--audio-format", "mp3")
            request.addOption("--audio-quality", "2")
            request.addOption("--embed-thumbnail")
            request.addOption("--convert-thumbnails", "jpg")
            request.addOption("--add-metadata")
        } else {
            request.addOption(
                "-f",
                DownloadRules.formatSelector(spec.formatId, spec.formatHasAudio, spec.maxHeight)
            )
            if (spec.formatId.isBlank()) {
                request.addOption("-S", "res,ext:mp4:m4a,vcodec:h264")
            } else if (!spec.formatHasAudio) {
                request.addOption("-S", "aext:m4a")
            }
            request.addOption("--merge-output-format", "mp4/mkv")
        }

        checkControl(id)
        var lastNotifyMillis = 0L
        var lastNotifiedPct = -1
        var lastStageDetail = trimRange?.let {
            DownloadStatusText.trimSummary(this, it, spec.exactCut)
        }.orEmpty()
        YoutubeDL.getInstance().execute(request, id, true) { progress, eta, line ->
            if (!isCancelRequested(id) && !isPauseRequested(id) && !isDeleteRequested(id)) {
                val parsed = DownloadRules.parseMediaProgress(
                    line = line,
                    callbackProgress = progress,
                    callbackEta = eta,
                    trimRange = trimRange,
                    fallbackTotalBytes = spec.estimatedBytes
                )
                val pct = downloadPhaseProgress(parsed.percent)
                val detail = if (trimRange != null) {
                    when {
                        parsed.isTrimming -> DownloadStatusText.trimSummary(
                            this,
                            trimRange,
                            spec.exactCut,
                            parsed
                        )
                        parsed.stageLabel.isNotBlank() -> getString(
                            R.string.status_detail_joined,
                            DownloadStatusText.trimSummary(this, trimRange, spec.exactCut),
                            DownloadStatusText.stage(this, parsed.stageLabel)
                        )
                        else -> lastStageDetail
                    }
                } else {
                    DownloadStatusText.stage(this, parsed.stageLabel).ifBlank { lastStageDetail }
                }
                if (detail.isNotBlank()) lastStageDetail = detail

                val now = System.currentTimeMillis()
                if (pct != lastNotifiedPct || now - lastNotifyMillis >= 350L) {
                    lastNotifyMillis = now
                    lastNotifiedPct = pct
                    val notifText = if (trimRange != null && lastStageDetail.isNotBlank()) {
                        lastStageDetail
                    } else {
                        getString(
                            R.string.notification_progress,
                            pct,
                            if (parsed.etaSeconds > 0) getString(R.string.notification_eta, parsed.etaSeconds) else ""
                        )
                    }
                    notifyProgress(id, notifText, pct, parsed.etaSeconds)
                }
                updateProgressHistory(
                    spec = spec,
                    progress = pct,
                    etaSeconds = parsed.etaSeconds,
                    downloadedBytes = parsed.downloadedBytes,
                    totalBytes = parsed.totalBytes,
                    speedBytesPerSecond = parsed.speedBytesPerSecond,
                    statusDetail = lastStageDetail
                )
            }
        }
        checkControl(id)
        return folder
    }

    private fun downloadHttpFile(folder: File, id: String, spec: DownloadSpec): File {
        var fileName = DownloadRules.sanitizeFileName(spec.fileName)
        var connection: HttpURLConnection? = null
        try {
            connection = URL(spec.url).openConnection() as HttpURLConnection
            connection.connectTimeout = 30_000
            connection.readTimeout = 30_000
            val existingName = fileName.ifBlank { "download.bin" }
            val part = File(folder, "$existingName.part")
            val resumeAt = part.length()
            if (resumeAt > 0L) connection.setRequestProperty("Range", "bytes=$resumeAt-")
            controlFor(id)?.httpConnection = connection
            val response = connection.responseCode
            if (response !in 200..299) throw IOException("HTTP $response")
            val append = resumeAt > 0L && response == HttpURLConnection.HTTP_PARTIAL
            if (resumeAt > 0L && !append) part.delete()
            val startBytes = if (append) resumeAt else 0L
            if (fileName.isBlank()) {
                fileName = fileNameFromConnection(connection, spec.url)
            }
            updateHistory(spec) { it.copy(fileName = fileName) }
            val actualPart = File(folder, "$fileName.part")
            if (actualPart.absolutePath != part.absolutePath && part.exists()) {
                // The resume offset was measured on `part`. Never continue into a
                // different file unless the bytes moved successfully, otherwise
                // progress accounting and the final file would both be corrupt.
                val moved = part.renameTo(actualPart)
                if (!moved) {
                    try {
                        part.copyTo(actualPart, overwrite = true)
                        part.delete()
                    } catch (e: IOException) {
                        throw IOException(getString(R.string.error_prepare_partial), e)
                    }
                }
            }
            val total = connection.contentLengthLong.takeIf { it > 0L }?.let { it + startBytes }
            var copied = if (append) startBytes else 0L
            val startedAt = System.nanoTime()
            var lastNotifyMillis = 0L
            var lastNotifiedPct = -1
            connection.inputStream.use { input ->
                FileOutputStream(actualPart, append).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 16)
                    while (true) {
                        checkControl(id)
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        copied += count
                        throttleIfNeeded(startedAt, copied - startBytes)
                        val downloadedPct = total
                            ?.let { (copied * 100L / it).toInt().coerceIn(0, 100) }
                            ?: 0
                        val pct = downloadPhaseProgress(downloadedPct)
                        val elapsed = (System.nanoTime() - startedAt) / 1_000_000_000.0
                        val speed = if (elapsed > 0) (copied - startBytes) / elapsed else 0.0
                        val eta = if (total != null && speed > 0) {
                            ((total - copied) / speed).toLong().coerceAtLeast(0L)
                        } else 0L
                        val now = System.currentTimeMillis()
                        if (pct != lastNotifiedPct || now - lastNotifyMillis >= 350L) {
                            lastNotifyMillis = now
                            lastNotifiedPct = pct
                            notifyProgress(
                                id,
                                getString(
                                    R.string.notification_progress,
                                    pct,
                                    if (eta > 0) getString(R.string.notification_eta, eta) else ""
                                ),
                                pct,
                                eta
                            )
                        }
                        updateProgressHistory(
                            spec = spec,
                            progress = pct,
                            etaSeconds = eta,
                            downloadedBytes = copied,
                            totalBytes = total ?: 0L,
                            speedBytesPerSecond = speed.toLong(),
                            statusDetail = getString(R.string.status_downloading_file)
                        )
                    }
                }
            }
            checkControl(id)
            val output = File(folder, fileName)
            if (output.exists()) output.delete()
            if (!actualPart.renameTo(output)) {
                actualPart.copyTo(output, overwrite = true)
                actualPart.delete()
            }
            return output
        } catch (e: IOException) {
            if (isPauseRequested(id)) throw DownloadPausedException()
            if (isCancelRequested(id) || isDeleteRequested(id)) {
                throw CancelledDownloadException()
            }
            throw e
        } finally {
            connection?.disconnect()
            if (controlFor(id)?.httpConnection === connection) {
                controlFor(id)?.httpConnection = null
            }
        }
    }

    private fun mediaOutputTemplate(folder: File, spec: DownloadSpec): String {
        val fallback = "%(title).180B"
        val requested = DownloadRules.sanitizeFileName(spec.fileName)
        val base = requested.substringBeforeLast('.', requested).ifBlank { fallback }
        return File(folder, "$base.%(ext)s").absolutePath
    }

    private fun downloadPhaseProgress(percent: Int): Int =
        (percent.coerceIn(0, 100) * 90 / 100).coerceIn(0, 90)

    private fun throttleIfNeeded(startedAt: Long, transferredBytes: Long) {
        val maxKbps = AppSettings.maxSpeedKbps.value
        if (maxKbps <= 0 || transferredBytes <= 0L) return
        val bytesPerSecond = maxKbps * 1024.0
        val expectedMillis = transferredBytes / bytesPerSecond * 1000.0
        val elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000.0
        val waitMillis = (expectedMillis - elapsedMillis).toLong()
        if (waitMillis > 0L) runCatching { Thread.sleep(waitMillis) }
    }

    private fun fileNameFromConnection(connection: HttpURLConnection, source: String): String {
        val header = connection.getHeaderField("Content-Disposition").orEmpty()
        val fromHeader = Regex("filename\\*?=(?:UTF-8''|\\\")?([^;\\\"]+)", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.getOrNull(1)
            ?.let { URLDecoder.decode(it.trim(), StandardCharsets.UTF_8.name()) }
        val fromUrl = runCatching { URL(source).path.substringAfterLast('/').takeIf { it.isNotBlank() } }
            .getOrNull()
        return DownloadRules.sanitizeFileName(fromHeader ?: fromUrl ?: "download.bin")
            .ifBlank { "download.bin" }
    }

    private fun checkControl(id: String) {
        if (isDeleteRequested(id)) throw DeleteDownloadException()
        if (isPauseRequested(id)) throw DownloadPausedException()
        if (isCancelRequested(id)) throw CancelledDownloadException()
    }

    private fun publishOutputs(
        folder: File,
        id: String,
        destinationUri: String,
        spec: DownloadSpec
    ): PublishedOutput {
        // Only publish actual media. yt-dlp may also leave metadata, subtitles,
        // thumbnails, and other sidecars in the output directory.
        val outputs = folder.listFiles()
            ?.filter { file -> file.isFile && DownloadRules.isPublishableMediaFileName(file.name) }
            .orEmpty()
        if (outputs.isEmpty()) {
            throw IOException(getString(R.string.error_no_output))
        }

        // Publish exactly one file. Publishing every match while recording only
        // one history entry left invisible orphan copies in the destination.
        val primaryName = DownloadRules.selectPrimaryOutput(
            outputs.map { file -> file.name to file.length() }
        ) ?: throw IOException(getString(R.string.error_no_output))
        val primary = outputs.firstOrNull { it.name == primaryName }
            ?: throw IOException(getString(R.string.error_no_output))
        return publishSingle(primary, id, destinationUri, spec)
    }

    private fun publishSingle(
        output: File,
        id: String,
        destinationUri: String,
        spec: DownloadSpec
    ): PublishedOutput {
        checkControl(id)
        return if (destinationUri.isNotBlank()) {
            val location = publishToDocumentTree(output, id, destinationUri, spec)
            PublishedOutput(
                uri = location.uri,
                fileName = location.fileName,
                sizeBytes = output.length()
            )
        } else if (Build.VERSION.SDK_INT >= 29) {
            val location = publishToMediaStore(output, id, spec)
            PublishedOutput(
                uri = location.uri,
                fileName = location.fileName,
                sizeBytes = output.length()
            )
        } else {
            val location = publishToLegacyStorage(output, id, spec)
            PublishedOutput(
                path = location.path,
                fileName = location.fileName,
                sizeBytes = output.length()
            )
        }
    }

    private fun publishToDocumentTree(
        output: File,
        id: String,
        treeUriString: String,
        spec: DownloadSpec
    ): PublishedLocation {
        val directory = DocumentFile.fromTreeUri(this, treeUriString.toUri())
            ?: throw IOException(getString(R.string.error_folder_unavailable))
        if (!directory.canWrite()) {
            throw IOException(getString(R.string.error_folder_unavailable))
        }

        val fileName = uniqueDocumentName(directory, output.name)
        val mimeType = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(output.extension.lowercase())
            ?: "application/octet-stream"
        val destination = directory.createFile(mimeType, fileName)
            ?: throw IOException(getString(R.string.error_folder_create_file))
        try {
            val stream = contentResolver.openOutputStream(destination.uri, "w")
                ?: throw IOException(getString(R.string.error_media_store_stream))
            stream.use { target -> copyWithProgress(output, target, id, spec) }
            checkControl(id)
            return PublishedLocation(destination.uri.toString(), "", fileName)
        } catch (e: Exception) {
            runCatching { destination.delete() }
            throw e
        }
    }

    private fun uniqueDocumentName(directory: DocumentFile, fileName: String): String {
        if (directory.findFile(fileName) == null) return fileName
        val base = fileName.substringBeforeLast('.', fileName)
        val extension = fileName.substringAfterLast('.', "")
        var suffix = 1
        while (true) {
            val candidate = if (extension.isEmpty()) "$base ($suffix)"
            else "$base ($suffix).$extension"
            if (directory.findFile(candidate) == null) return candidate
            suffix++
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun publishToMediaStore(
        output: File,
        id: String,
        spec: DownloadSpec
    ): PublishedLocation {
        val extension = output.extension.lowercase()
        val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: "application/octet-stream"
        val displayName = uniqueMediaStoreName(output.name)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_DOWNLOADS}/${getString(R.string.app_name)}"
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val uri = contentResolver.insert(collection, values)
            ?: throw IOException(getString(R.string.error_media_store_entry))
        try {
            val destination = contentResolver.openOutputStream(uri, "w")
                ?: throw IOException(getString(R.string.error_media_store_stream))
            destination.use { stream -> copyWithProgress(output, stream, id, spec) }
            checkControl(id)
            val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            val updatedRows = contentResolver.update(uri, published, null, null)
            if (updatedRows != 1) {
                throw IOException(getString(R.string.error_media_store_publish))
            }
            return PublishedLocation(uri.toString(), "", displayName)
        } catch (e: Exception) {
            contentResolver.delete(uri, null, null)
            throw e
        }
    }

    private fun publishToLegacyStorage(
        output: File,
        id: String,
        spec: DownloadSpec
    ): PublishedLocation {
        val publicFolder = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            getString(R.string.app_name)
        )
        if (!publicFolder.exists() && !publicFolder.mkdirs()) {
            throw IOException(getString(R.string.error_legacy_folder))
        }
        // createNewFile() reserves the name atomically, so a failed copy can never
        // delete a file that another writer created in the meantime.
        val destination = createLegacyDestination(publicFolder, output.name)
        try {
            destination.outputStream().use { target ->
                copyWithProgress(output, target, id, spec)
            }
            if (isCancelRequested(id) || isPauseRequested(id)) {
                destination.delete()
                if (isPauseRequested(id)) throw DownloadPausedException()
                throw CancelledDownloadException()
            }
            return PublishedLocation("", destination.absolutePath, destination.name)
        } catch (e: Exception) {
            runCatching { destination.delete() }
            throw e
        }
    }

    private fun copyWithProgress(
        source: File,
        target: OutputStream,
        id: String,
        spec: DownloadSpec
    ) {
        val total = source.length().takeIf { it > 0L }
        var copied = 0L
        val startedAt = System.nanoTime()
        var lastNotifyMillis = 0L
        var lastNotifiedPct = -1
        source.inputStream().use { input: InputStream ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 16)
            while (true) {
                checkControl(id)
                val count = input.read(buffer)
                if (count < 0) break
                target.write(buffer, 0, count)
                copied += count
                val pct = total?.let {
                    (90L + copied * 10L / it).toInt().coerceIn(90, 99)
                } ?: 90
                val elapsed = (System.nanoTime() - startedAt) / 1_000_000_000.0
                val speed = if (elapsed > 0) copied / elapsed else 0.0
                val eta = if (total != null && speed > 0) {
                    ((total - copied) / speed).toLong().coerceAtLeast(0L)
                } else {
                    0L
                }
                val now = System.currentTimeMillis()
                if (pct != lastNotifiedPct || now - lastNotifyMillis >= 350L) {
                    lastNotifyMillis = now
                    lastNotifiedPct = pct
                    notifyProgress(
                        id,
                        getString(
                            R.string.notification_progress,
                            pct,
                            if (eta > 0) getString(R.string.notification_eta, eta) else ""
                        ),
                        pct,
                        eta
                    )
                }
                updateProgressHistory(
                    spec = spec,
                    progress = pct,
                    etaSeconds = eta,
                    downloadedBytes = copied,
                    totalBytes = total ?: 0L,
                    speedBytesPerSecond = speed.toLong(),
                    statusDetail = getString(R.string.status_saving_storage)
                )
            }
        }
        notifyProgress(
            id,
            getString(R.string.notification_progress, 100, ""),
            100,
            0L
        )
        updateProgressHistory(
            spec = spec,
            progress = 100,
            etaSeconds = 0L,
            downloadedBytes = copied,
            totalBytes = total ?: copied,
            speedBytesPerSecond = 0L,
            statusDetail = ""
        )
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
            val args = arrayOf(
                candidate,
                Environment.DIRECTORY_DOWNLOADS + "/${getString(R.string.app_name)}/"
            )
            contentResolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID),
                selection,
                args,
                null
            )?.use { it.moveToFirst() } ?: false
        }
    }

    private fun deletePublishedFile(entry: HistoryEntry?) {
        if (entry == null) return
        if (entry.outputUri.isNotBlank()) {
            runCatching {
                val uri = entry.outputUri.toUri()
                val documentDeleted = DocumentFile.fromSingleUri(this, uri)?.delete() == true
                if (!documentDeleted) contentResolver.delete(uri, null, null)
            }
        }
        if (entry.outputPath.isNotBlank()) runCatching { File(entry.outputPath).delete() }
    }

    private fun handleCancel(startId: Int, targetId: String?) {
        val target = synchronized(this) {
            targetId?.takeIf { it.isNotBlank() }
                ?: (activeIds.firstOrNull() ?: pendingSpecs.keys.firstOrNull())
        }
        if (target == null) {
            stopSelfResult(startId)
            return
        }
        val queued = synchronized(this) {
            val control = jobControls[target]
            val isQueued = pendingSpecs.remove(target) != null && !activeIds.contains(target)
            if (isQueued) {
                jobControls.remove(target)
            } else {
                control?.cancelRequested = true
                control?.httpConnection?.disconnect()
            }
            isQueued
        }
        if (queued) {
            DownloadHistory.update(this, target) {
                it.copy(
                    status = DownloadStatuses.CANCELLED,
                    speedBytesPerSecond = 0L,
                    etaSeconds = 0L,
                    statusDetail = ""
                )
            }
            stopForegroundIfIdle()
        } else {
            DownloadHistory.update(this, target) {
                it.copy(
                    statusDetail = getString(R.string.status_cancelling),
                    speedBytesPerSecond = 0L
                )
            }
            notifyProgress(target, getString(R.string.notification_cancelling), 0, 0L)
            runCatching { YoutubeDL.getInstance().destroyProcessById(target) }
        }
    }

    private fun handlePause(startId: Int, id: String) {
        if (id.isBlank()) {
            stopSelfResult(startId)
            return
        }
        val queued = synchronized(this) {
            val isQueued = pendingSpecs.remove(id) != null && !activeIds.contains(id)
            if (isQueued) {
                jobControls.remove(id)
            } else {
                jobControls[id]?.pauseRequested = true
                jobControls[id]?.httpConnection?.disconnect()
            }
            isQueued
        }
        if (queued) {
            DownloadHistory.update(this, id) {
                it.copy(
                    status = DownloadStatuses.PAUSED,
                    speedBytesPerSecond = 0L,
                    etaSeconds = 0L,
                    statusDetail = getString(R.string.status_paused_at, it.progress)
                )
            }
            stopForegroundIfIdle()
        } else if (controlFor(id) != null) {
            DownloadHistory.update(this, id) {
                it.copy(
                    status = DownloadStatuses.PAUSED,
                    speedBytesPerSecond = 0L,
                    etaSeconds = 0L,
                    statusDetail = getString(R.string.status_paused_at, it.progress)
                )
            }
            runCatching { YoutubeDL.getInstance().destroyProcessById(id) }
        } else if (synchronized(this) { jobControls.isEmpty() }) {
            stopSelfResult(startId)
        }
    }

    private fun handleDelete(startId: Int, id: String) {
        if (id.isBlank()) {
            stopSelfResult(startId)
            return
        }
        val queued = synchronized(this) {
            val isQueued = pendingSpecs.remove(id) != null && !activeIds.contains(id)
            if (isQueued) {
                jobControls.remove(id)
            } else {
                jobControls[id]?.deleteRequested = true
                jobControls[id]?.httpConnection?.disconnect()
            }
            isQueued
        }
        if (queued) {
            DownloadHistory.remove(this, id)
            stopForegroundIfIdle()
        } else if (controlFor(id) != null) {
            runCatching { YoutubeDL.getInstance().destroyProcessById(id) }
        } else {
            deletePublishedFile(DownloadHistory.find(this, id))
            DownloadHistory.remove(this, id)
            if (synchronized(this) { jobControls.isEmpty() }) {
                stopSelfResult(startId)
            }
        }
    }

    private fun stopForegroundIfIdle() {
        scheduleDownloads()
        val (isEmpty, stopId) = synchronized(this) {
            jobControls.isEmpty() to latestStartId
        }
        if (isEmpty) {
            if (serviceForeground) stopForeground(STOP_FOREGROUND_REMOVE)
            serviceForeground = false
            stopSelfResult(stopId)
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15 limits dataSync foreground services to six hours per rolling
        // day. Stop synchronously within the system grace period; never leave a
        // timed-out foreground service running while waiting for coroutine cleanup.
        val activeIdsSnapshot = synchronized(this) {
            activeIds.toList().also { ids ->
                ids.forEach { id ->
                    jobControls[id]?.timedOut = true
                    jobControls[id]?.cancelRequested = true
                    jobControls[id]?.httpConnection?.disconnect()
                }
            }
        }
        activeIdsSnapshot.forEach { id ->
            runCatching { YoutubeDL.getInstance().destroyProcessById(id) }
        }
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        notifyFinal(getString(R.string.notification_timeout), retrySpec = null)
        stopSelf()
    }

    override fun onDestroy() {
        val ids = synchronized(this) {
            jobControls.values.forEach { control -> control.httpConnection?.disconnect() }
            jobControls.keys.toList()
        }
        ids.forEach { id ->
            runCatching { YoutubeDL.getInstance().destroyProcessById(id) }
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun cleanupStaleTemporaryFolders() {
        val root = File(
            getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir,
            getString(R.string.app_name)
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

    private fun updateAggregateNotification() {
        if (!serviceForeground) return
        val (activeCount, queuedCount, actionId) = synchronized(this) {
            Triple(activeIds.size, pendingSpecs.size, activeIds.firstOrNull()
                ?: pendingSpecs.keys.firstOrNull().orEmpty())
        }
        val message = if (activeCount > 0) {
            resources.getQuantityString(
                R.plurals.notification_multiple_progress,
                activeCount,
                activeCount,
                queuedCount
            )
        } else {
            getString(R.string.notification_queued)
        }
        getSystemService(NotificationManager::class.java).notify(
            NOTIFICATION_ID,
            notification(message, 0, ongoing = true, actionId = actionId)
        )
    }

    private fun notifyProgress(id: String, message: String, progress: Int, etaSeconds: Long) {
        val activeCount = synchronized(this) { activeIds.size }
        val shownMessage = if (activeCount > 1) {
            resources.getQuantityString(
                R.plurals.notification_multiple_item_progress,
                activeCount,
                activeCount,
                message
            )
        } else {
            message
        }
        getSystemService(NotificationManager::class.java).notify(
            NOTIFICATION_ID,
            notification(shownMessage, progress, ongoing = true, actionId = id)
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
        retrySpec: DownloadSpec? = null,
        actionId: String = ""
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
                getString(R.string.notification_pause),
                pausePendingIntent(actionId)
            )
            builder.addAction(
                0,
                getString(R.string.notification_cancel),
                cancelPendingIntent(actionId)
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

    private fun cancelPendingIntent(id: String): PendingIntent {
        val intent = Intent(this, DownloadService::class.java)
            .setAction(ACTION_CANCEL_CURRENT)
            .putExtra(EXTRA_DOWNLOAD_ID, id)
        return PendingIntent.getService(
            this,
            REQUEST_CANCEL,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun pausePendingIntent(id: String): PendingIntent {
        val intent = Intent(this, DownloadService::class.java)
            .setAction(ACTION_PAUSE_DOWNLOAD)
            .putExtra(EXTRA_DOWNLOAD_ID, id)
        return PendingIntent.getService(
            this,
            REQUEST_PAUSE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun retryPendingIntent(spec: DownloadSpec): PendingIntent {
        val intent = Intent(this, DownloadService::class.java).apply {
            action = ACTION_RETRY
            putExtra(EXTRA_DOWNLOAD_ID, spec.id)
            putExtra(EXTRA_URL, spec.url)
            putExtra(EXTRA_MODE, spec.mode.name)
            putExtra(EXTRA_FORMAT_ID, spec.formatId)
            putExtra(EXTRA_FORMAT_HAS_AUDIO, spec.formatHasAudio)
            putExtra(EXTRA_MAX_HEIGHT, spec.maxHeight ?: 0)
            putExtra(EXTRA_DESTINATION_URI, spec.destinationUri)
            putExtra(EXTRA_TRIM_START, spec.trimStart)
            putExtra(EXTRA_TRIM_END, spec.trimEnd)
            putExtra(EXTRA_EXACT_CUT, spec.exactCut)
            putExtra(EXTRA_FILE_NAME, spec.fileName)
            putExtra(EXTRA_ESTIMATED_BYTES, spec.estimatedBytes)
        }
        val requestCode = REQUEST_RETRY + (spec.id.hashCode() and 0x0FFF)
        return if (Build.VERSION.SDK_INT >= 26) {
            PendingIntent.getForegroundService(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    private class JobControl(val spec: DownloadSpec) {
        @Volatile var cancelRequested: Boolean = false
        @Volatile var pauseRequested: Boolean = false
        @Volatile var deleteRequested: Boolean = false
        @Volatile var timedOut: Boolean = false
        @Volatile var httpConnection: HttpURLConnection? = null
    }

    private class CancelledDownloadException : Exception("Download cancelled.")
    private class DownloadPausedException : Exception("Download paused.")
    private class DeleteDownloadException : Exception("Download deleted.")

    private data class PublishedOutput(
        val uri: String = "",
        val path: String = "",
        val fileName: String = "",
        val sizeBytes: Long = 0L
    )

    private data class PublishedLocation(
        val uri: String = "",
        val path: String = "",
        val fileName: String
    )

    companion object {
        private const val TAG = "DownloadService"
        const val ACTION_CANCEL_CURRENT = "com.fritzzz.videodownloader.CANCEL_CURRENT"
        const val ACTION_PAUSE_DOWNLOAD = "com.fritzzz.videodownloader.PAUSE_DOWNLOAD"
        const val ACTION_DELETE_DOWNLOAD = "com.fritzzz.videodownloader.DELETE_DOWNLOAD"
        const val ACTION_RETRY = "com.fritzzz.videodownloader.RETRY_DOWNLOAD"
        const val EXTRA_DOWNLOAD_ID = "download_id"
        const val EXTRA_URL = "url"
        const val EXTRA_MODE = "mode"
        const val EXTRA_FORMAT_ID = "format_id"
        const val EXTRA_FORMAT_HAS_AUDIO = "format_has_audio"
        const val EXTRA_MAX_HEIGHT = "max_height"
        const val EXTRA_DESTINATION_URI = "destination_uri"
        const val EXTRA_TRIM_START = "trim_start"
        const val EXTRA_TRIM_END = "trim_end"
        const val EXTRA_EXACT_CUT = "exact_cut"
        const val EXTRA_FILE_NAME = "file_name"
        const val EXTRA_ESTIMATED_BYTES = "estimated_bytes"

        private const val CHANNEL = "video_downloads"
        private const val NOTIFICATION_ID = 4102
        private const val FINAL_NOTIFICATION_ID = 4104
        private const val REQUEST_OPEN = 4101
        private const val REQUEST_CANCEL = 4103
        private const val REQUEST_PAUSE = 4106
        private const val REQUEST_RETRY = 4105
        private const val STALE_TEMP_MILLIS = 7L * 24 * 60 * 60 * 1000
    }
}

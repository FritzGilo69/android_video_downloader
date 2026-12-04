package com.fritzzz.videodownloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.PendingIntent
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID

class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // This mutex protects only slot accounting; it is never held during a transfer.
    private val transferGate = Mutex()
    private var activeTransfers = 0
    private val processIds = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val scheduledDownloadCounts = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()
    private val activeUrls = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val cancelledProcessIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val pausedDownloadIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val cancelledDownloadIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    @Volatile private var timedOutProcessIds = emptySet<String>()
    private var pendingDownloads: Int = 0
    private var latestStartId: Int = 0
    private var cancelNextQueued: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        synchronized(this) { latestStartId = maxOf(latestStartId, startId) }
        if (intent?.action == ACTION_PAUSE_DOWNLOAD) {
            synchronized(this) { latestStartId = maxOf(latestStartId, startId) }
            val requestedId = intent.getStringExtra(EXTRA_DOWNLOAD_ID) ?: run { stopIfIdle(); return START_NOT_STICKY }
            scope.launch {
                try {
                    val dao = DownloadDatabase.get(this@DownloadService).downloads()
                    // A queued job can be paused without starting yt-dlp.
                    if (dao.pauseQueued(requestedId, System.currentTimeMillis()) > 0) return@launch
                    // If the worker won the QUEUED -> RUNNING race, mark it paused even
                    // during the tiny interval before it publishes its process ID.
                    if (dao.getById(requestedId)?.status == "RUNNING") {
                        pausedDownloadIds.add(requestedId)
                        val activeProcess = synchronized(this@DownloadService) {
                            processIds[requestedId]
                        }
                        if (activeProcess != null) {
                            runCatching { YoutubeDL.getInstance().destroyProcessById(activeProcess) }
                        } else if (!scheduledDownloadCounts.containsKey(requestedId)) {
                            // A RUNNING row with no worker belongs to a process that died.
                            dao.setStatus(requestedId, "PAUSED", System.currentTimeMillis())
                            pausedDownloadIds.remove(requestedId)
                        }
                    }
                } finally {
                    stopIfIdle()
                }
            }
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_CANCEL_DOWNLOAD) {
            synchronized(this) { latestStartId = maxOf(latestStartId, startId) }
            val requestedId = intent.getStringExtra(EXTRA_DOWNLOAD_ID) ?: run { stopIfIdle(); return START_NOT_STICKY }
            scope.launch {
                try {
                    val dao = DownloadDatabase.get(this@DownloadService).downloads()
                val priorStatus = dao.getById(requestedId)?.status
                val queued = dao.cancelQueued(requestedId, System.currentTimeMillis())
                if (queued > 0) {
                    // Only a QUEUED row has a waiting coroutine that needs this in-memory signal.
                    // A fully PAUSED row has no worker; leave no stale cancellation flag that
                    // could accidentally cancel a later retry using the same durable ID.
                    if (priorStatus == "QUEUED") cancelledDownloadIds.add(requestedId)
                    return@launch
                }
                    if (dao.getById(requestedId)?.status == "RUNNING") {
                        cancelledDownloadIds.add(requestedId)
                        val activeProcess = synchronized(this@DownloadService) {
                            processIds[requestedId]?.also { cancelledProcessIds.add(it) }
                        }
                        if (activeProcess != null) {
                            runCatching { YoutubeDL.getInstance().destroyProcessById(activeProcess) }
                        } else if (!scheduledDownloadCounts.containsKey(requestedId)) {
                            // A RUNNING row with no worker belongs to a process that died.
                            dao.setStatus(requestedId, "CANCELLED", System.currentTimeMillis())
                            cancelledDownloadIds.remove(requestedId)
                        }
                    }
                } finally {
                    stopIfIdle()
                }
            }
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_CANCEL_CURRENT) {
            synchronized(this) { latestStartId = maxOf(latestStartId, startId) }
            val activeId = synchronized(this) {
                val activeEntry = processIds.entries.firstOrNull()
                if (activeEntry != null) {
                    cancelledProcessIds.add(activeEntry.value)
                    activeEntry.value
                } else {
                    // Preserve cancellation taps during the handoff between queued jobs.
                    if (pendingDownloads > 0) cancelNextQueued = true
                    null
                }
            }
            if (activeId != null) {
                getSystemService(NotificationManager::class.java).notify(
                    NOTIFICATION_ID,
                    notification("Cancelling download…", 0, true)
                )
                runCatching { YoutubeDL.getInstance().destroyProcessById(activeId) }
            } else if (synchronized(this) { cancelNextQueued }) {
                getSystemService(NotificationManager::class.java).notify(
                    NOTIFICATION_ID,
                    notification("Cancelling queued download…", 0, true)
                )
            }
            stopIfIdle()
            return START_NOT_STICKY
        }
        val url = intent?.getStringExtra(EXTRA_URL) ?: run {
            stopIfIdle()
            return START_NOT_STICKY
        }
        val audio = intent.getBooleanExtra(EXTRA_AUDIO, false)
        val audioFormat = intent.getStringExtra(EXTRA_AUDIO_FORMAT)?.lowercase()?.takeIf { it in setOf("mp3", "m4a", "opus") } ?: "mp3"
        val audioQuality = intent.getStringExtra(EXTRA_AUDIO_QUALITY)?.takeIf { it in setOf("128K", "192K", "320K") } ?: "192K"
        val includePlaylist = intent.getBooleanExtra(EXTRA_PLAYLIST, false)
        val formatId = intent.getStringExtra(EXTRA_FORMAT_ID).orEmpty()
        val selectedFormatHasAudio = intent.getBooleanExtra(EXTRA_FORMAT_HAS_AUDIO, false)
        val trimStart = intent.getStringExtra(EXTRA_TRIM_START).orEmpty()
        val trimEnd = intent.getStringExtra(EXTRA_TRIM_END).orEmpty()
        val includeSubtitles = intent.getBooleanExtra(EXTRA_INCLUDE_SUBTITLES, false)
        val testLimitRate = BuildConfig.DEBUG && intent.getBooleanExtra(EXTRA_TEST_LIMIT_RATE, false)
        val subtitleLanguages = if (includeSubtitles) {
            runCatching { DownloadRules.normalizeSubtitleLanguages(intent.getStringExtra(EXTRA_SUBTITLE_LANGUAGES).orEmpty()) }
                .getOrElse { "en.*" }
        } else ""

        // Recovered queue entries reuse their durable Room ID instead of creating duplicates.
        val downloadId = intent.getStringExtra(EXTRA_DOWNLOAD_ID) ?: UUID.randomUUID().toString()
        val downloadDao = DownloadDatabase.get(this).downloads()
        val createdAt = System.currentTimeMillis()
        val downloadRecord = DownloadEntity(
            id = downloadId, url = url, displayUrl = DownloadRules.safeHistoryUrl(url), audio = audio,
            status = "QUEUED", formatId = formatId, formatHasAudio = selectedFormatHasAudio,
            audioFormat = audioFormat, audioQuality = audioQuality, includePlaylist = includePlaylist,
            trimStart = trimStart, trimEnd = trimEnd, includeSubtitles = includeSubtitles,
            subtitleLanguages = subtitleLanguages, createdAt = createdAt, updatedAt = createdAt
        )
        val shouldEnterForeground = synchronized(this) {
            val wasIdle = pendingDownloads == 0
            pendingDownloads++
            latestStartId = maxOf(latestStartId, startId)
            wasIdle
        }
        if (shouldEnterForeground) {
            createChannel()
            startForeground(NOTIFICATION_ID, notification("Added to download queue", 0, true))
        }
        scheduledDownloadCounts.compute(downloadId) { _, count ->
            (count ?: java.util.concurrent.atomic.AtomicInteger()).also { it.incrementAndGet() }
        }
        scope.launch {
            var hasSlot = false
            try {
            val existingRecord = downloadDao.getById(downloadId)
            if (existingRecord == null) {
                downloadDao.upsert(downloadRecord)
            } else if (existingRecord.status == "FAILED" || existingRecord.status == "CANCELLED") {
                // A user retry reuses the original ID and partial folder; reset its state
                // before entering the worker instead of treating its old terminal state
                // as a queued-cancellation signal.
                downloadDao.setStatus(downloadId, "QUEUED", System.currentTimeMillis())
                downloadDao.setProgress(downloadId, 0, "", 0, System.currentTimeMillis())
            } else if (existingRecord.status == "PAUSED") {
                // Resume keeps the last measured progress and lets yt-dlp continue its .part file.
                downloadDao.setStatus(downloadId, "QUEUED", System.currentTimeMillis())
            }
            // Wait for this job's persisted FIFO turn. Several consecutive jobs may
            // then reserve separate transfer slots and execute concurrently.
            while (downloadDao.getById(downloadId)?.status == "QUEUED" &&
                downloadDao.getQueued().firstOrNull()?.id != downloadId) {
                delay(100)
            }
            // Admit jobs in persisted FIFO order, up to the current user-selected limit.
            // The gate is held only while reserving/releasing a slot, never while yt-dlp runs.
            while (!hasSlot) {
                val state = downloadDao.getById(downloadId)?.status
                if (state != "QUEUED") break
                val firstQueuedId = downloadDao.getQueued().firstOrNull()?.id
                if (firstQueuedId == downloadId) {
                    hasSlot = transferGate.withLock {
                        val limit = getSharedPreferences("vidsave_preferences", MODE_PRIVATE)
                            .getInt("max_concurrent_downloads", 2).coerceIn(1, 3)
                        if (activeTransfers < limit) { activeTransfers++; true } else false
                    }
                }
                if (!hasSlot) delay(100)
            }
            } catch (e: Exception) {
                // Queue admission happens before the transfer's cleanup block. A Room or
                // scheduler failure here must not strand the foreground service's pending count.
                val current = runCatching { downloadDao.getById(downloadId) }.getOrNull()
                if (current?.status == "QUEUED") {
                    val safeError = DownloadRules.safeErrorMessage(e.message)
                    runCatching {
                        downloadDao.setStatus(downloadId, "FAILED", System.currentTimeMillis(), safeError)
                    }
                    runCatching { DownloadHistory.add(this@DownloadService, url, "Failed: $safeError") }
                    runCatching {
                        getSystemService(NotificationManager::class.java).notify(
                            downloadNotificationId(downloadId),
                            notification("Download failed: $safeError", 0, false, downloadId)
                        )
                    }
                }
                unregisterScheduledDownload(downloadId)
                val stopId = synchronized(this@DownloadService) {
                    pendingDownloads = (pendingDownloads - 1).coerceAtLeast(0)
                    if (pendingDownloads == 0) latestStartId else null
                }
                stopId?.let { stopSelfResult(it) }
                return@launch
            }
            val reservedSlot = hasSlot
            run {
                val id = "download-$startId"
                var temporaryFolder: File? = null
                var completedSuccessfully = false
                try {
                    // A queued item may be paused while waiting for the active transfer.
                    // Do not let its already-launched coroutine silently start it later.
                    val queuedState = downloadDao.getById(downloadId)?.status
                    if (queuedState == "PAUSED") {
                        DownloadTransferStore.update(this@DownloadService, url, audio, "Paused",
                            downloadDao.getById(downloadId)?.progress ?: 0, "", 0, false,
                            (pendingDownloads - 1).coerceAtLeast(0))
                        return@run
                    }
                    if (cancelledDownloadIds.contains(downloadId)) {
                        cancelledDownloadIds.add(downloadId)
                        error("Download cancelled.")
                    }
                    if (downloadDao.startQueued(downloadId, System.currentTimeMillis()) == 0) {
                        // Another command paused/cancelled this queue entry before it started.
                        return@run
                    }
                    synchronized(this@DownloadService) {
                        processIds[downloadId] = id
                        activeUrls[downloadId] = url
                        DownloadTransferStore.update(this@DownloadService, url, audio, "Preparing download", 0, "", 0, true, pendingDownloads)
                        if (cancelNextQueued) {
                            cancelledProcessIds.add(id)
                            cancelNextQueued = false
                        }
                    }
                    if (cancelledDownloadIds.contains(downloadId)) error("Download cancelled.")
                    if (pausedDownloadIds.contains(downloadId)) error("Download paused.")
                    getSystemService(NotificationManager::class.java).notify(
                        downloadNotificationId(downloadId),
                        notification(if (cancelledProcessIds.contains(id)) "Cancelling queued download…" else "Starting download…", 0, true, downloadId)
                    )
                    // History persistence must never bypass queue accounting/final cleanup.
                    runCatching { DownloadHistory.add(this@DownloadService, url, "Downloading") }
                    if (!DownloadRules.isHttpUrl(url)) error("Enter a valid http or https URL.")
                    if (Build.VERSION.SDK_INT <= 28 &&
                        checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                    ) {
                        error("Storage permission is required to save files on this Android version.")
                    }

                    getSystemService(NotificationManager::class.java).notify(
                        downloadNotificationId(downloadId),
                        notification("Checking for yt-dlp updates…", 0, true, downloadId)
                    )
                    val engineVersion = YtDlpEngine.ensureReady(this@DownloadService)
                    getSystemService(NotificationManager::class.java).notify(
                        downloadNotificationId(downloadId),
                        notification("Engine ready ($engineVersion). Starting download…", 0, true, downloadId)
                    )

                    val jobRoot = File(
                        getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir,
                        "VideoDownloader"
                    )
                    val safeJobFolder = downloadId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80)
                    val folder = File(jobRoot, safeJobFolder)
                    temporaryFolder = folder
                    if (!folder.exists() && !folder.mkdirs()) error("Cannot create the temporary download folder.")

                    val request = YoutubeDLRequest(url)
                    // Debug-only throttle keeps fixture downloads alive long enough to exercise
                    // concurrent scheduling and independent pause/cancel controls on CI.
                    if (testLimitRate) request.addOption("--limit-rate", "128K")
                    request.addOption("-o", File(folder, "%(title).180B.%(ext)s").absolutePath)
                    if (includePlaylist) request.addOption("--yes-playlist") else request.addOption("--no-playlist")
                    request.addOption("--newline")
                    request.addOption("--continue")
                    request.addOption("--no-mtime")
                    if (includeSubtitles) {
                        request.addOption("--write-subs")
                        request.addOption("--write-auto-subs")
                        request.addOption("--sub-langs", subtitleLanguages)
                        request.addOption("--sub-format", "srt/best")
                    }

                    DownloadRules.parseTrimRange(trimStart, trimEnd)?.let { range ->
                        request.addOption("--download-sections", "*${range.startSeconds}-${range.endSeconds}")
                        request.addOption("--force-keyframes-at-cuts")
                    }

                    if (audio) {
                        // Respect the audio format selected in the source format picker.
                        // Without this, the UI selection was silently ignored and yt-dlp
                        // always chose its own best audio stream.
                        if (formatId.isNotBlank()) {
                            request.addOption("-f", DownloadRules.audioFormatSelector(formatId, selectedFormatHasAudio))
                        } else {
                            request.addOption("-f", "bestaudio/best")
                        }
                        request.addOption("-x")
                        request.addOption("--audio-format", audioFormat)
                        request.addOption("--audio-quality", audioQuality)
                    } else {
                        if (formatId.isNotBlank()) {
                            request.addOption("-f", DownloadRules.videoFormatSelector(formatId, selectedFormatHasAudio))
                        } else request.addOption("-f", "bestvideo+bestaudio/best")
                        request.addOption("--merge-output-format", "mp4")
                    }

                    if (cancelledProcessIds.contains(id)) error("Download cancelled.")
                    if (pausedDownloadIds.contains(downloadId)) error("Download paused.")
                    YoutubeDL.getInstance().execute(request, id, false) { progress, eta, speed ->
                        val pct = progress.toInt().coerceIn(0, 100)
                        DownloadTransferStore.update(this@DownloadService, url, audio, "Downloading", pct, speed.orEmpty(), eta, true, pendingDownloads)
                        scope.launch(Dispatchers.IO) { downloadDao.setProgress(downloadId, pct, speed.orEmpty(), eta, System.currentTimeMillis()) }
                        val etaText = if (eta > 0) " · ${eta}s left" else ""
                        getSystemService(NotificationManager::class.java).notify(
                            downloadNotificationId(downloadId),
                            notification("Downloading $pct%$etaText", pct, true, downloadId)
                        )
                    }
                    if (cancelledProcessIds.contains(id)) error("Download cancelled.")
                    if (pausedDownloadIds.contains(downloadId)) error("Download paused.")

                    // Publish media and explicitly requested subtitle files. Ignore metadata,
                    // thumbnails, partial downloads, and unrelated yt-dlp sidecars.
                    val outputs = folder.listFiles()?.filter { file ->
                        file.isFile && DownloadRules.isPublishableMediaFileName(file.name)
                    }?.sortedBy { it.name }.orEmpty()
                    if (outputs.isEmpty()) error("The media engine finished without producing an output file.")

                    outputs.forEach { output ->
                        if (cancelledProcessIds.contains(id)) error("Download cancelled.")
                        val selectedTree = DownloadDestination.get(this@DownloadService, audio)
                        if (selectedTree != null) {
                            val extension = output.extension.lowercase()
                            val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                                ?: "application/octet-stream"
                            val treeDocumentId = DocumentsContract.getTreeDocumentId(selectedTree)
                            val parentDocument = DocumentsContract.buildDocumentUriUsingTree(selectedTree, treeDocumentId)
                            val document = DocumentsContract.createDocument(
                                contentResolver, parentDocument, mimeType, output.name
                            ) ?: error("Android could not create a file in the selected folder.")
                            try {
                                val destination = contentResolver.openOutputStream(document, "w")
                                    ?: error("Android could not open the selected-folder output stream.")
                                destination.use { stream ->
                                    output.inputStream().use { input -> input.copyTo(stream) }
                                }
                                if (cancelledProcessIds.contains(id)) error("Download cancelled.")
                            } catch (e: Exception) {
                                runCatching { DocumentsContract.deleteDocument(contentResolver, document) }
                                throw e
                            }
                        } else if (Build.VERSION.SDK_INT >= 29) {
                            val extension = output.extension.lowercase()
                            val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                                ?: "application/octet-stream"
                            val values = ContentValues().apply {
                                put(MediaStore.MediaColumns.DISPLAY_NAME, uniqueMediaStoreName(output.name, audio))
                                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                                put(
                                    MediaStore.MediaColumns.RELATIVE_PATH,
                                    "${DownloadDestination.defaultRelativePath(audio)}"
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
                                if (cancelledProcessIds.contains(id)) error("Download cancelled.")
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
                                "VideoDownloader/${DownloadDestination.defaultFolderName(audio)}"
                            )
                            if (!publicFolder.exists() && !publicFolder.mkdirs()) {
                                error("Cannot create Downloads/VideoDownloader/${DownloadDestination.defaultFolderName(audio)}.")
                            }
                            val destination = uniqueLegacyDestination(publicFolder, output.name)
                            try {
                                output.copyTo(destination, overwrite = false)
                                if (cancelledProcessIds.contains(id)) {
                                    destination.delete()
                                    error("Download cancelled.")
                                }
                            } catch (e: Exception) {
                                // Do not leave a truncated file that looks like a completed download.
                                runCatching { destination.delete() }
                                throw e
                            }
                        }
                    }

                    if (cancelledProcessIds.contains(id)) error("Download cancelled.")
                    // A history-storage failure must not turn a published download into failure.
                    downloadDao.setProgress(downloadId, 100, "", 0, System.currentTimeMillis())
                    downloadDao.setStatus(downloadId, "COMPLETED", System.currentTimeMillis())
                    completedSuccessfully = true
                    runCatching { DownloadHistory.add(this@DownloadService, url, "Completed") }
                    DownloadTransferStore.update(this@DownloadService, url, audio, "Completed", 100, "", 0, false, (pendingDownloads - 1).coerceAtLeast(0))
                    getSystemService(NotificationManager::class.java).notify(
                        downloadNotificationId(downloadId),
                        notification(if (DownloadDestination.get(this@DownloadService, audio) != null) "Saved to selected folder." else "Saved in Downloads/VideoDownloader/${if (audio) "Audio" else "Video"}.", 100, false, downloadId)
                    )
                } catch (e: Exception) {
                    val exceededServiceLimit = timedOutProcessIds.contains(id)
                    val wasPaused = pausedDownloadIds.contains(downloadId) && !exceededServiceLimit
                    val wasCancelled = (cancelledProcessIds.contains(id) || cancelledDownloadIds.contains(downloadId)) && !exceededServiceLimit && !wasPaused
                    val result = when {
                        wasPaused -> "Paused"
                        exceededServiceLimit -> "Failed: Android 15 foreground-service time limit reached"
                        wasCancelled -> "Cancelled"
                        else -> "Failed: ${DownloadRules.safeErrorMessage(e.message)}"
                    }
                    val message = when {
                        exceededServiceLimit -> "Download stopped: Android foreground-service time limit reached."
                        wasPaused -> "Download paused. Resume anytime to continue the partial file."
                        wasCancelled -> "Download cancelled."
                        else -> "Download failed: ${DownloadRules.safeErrorMessage(e.message)}"
                    }
                    downloadDao.setStatus(downloadId, when { wasPaused -> "PAUSED"; wasCancelled -> "CANCELLED"; else -> "FAILED" }, System.currentTimeMillis(), if (wasCancelled || wasPaused) "" else DownloadRules.safeErrorMessage(e.message))
                    runCatching { DownloadHistory.add(this@DownloadService, url, result) }
                    DownloadTransferStore.update(this@DownloadService, url, audio, when { wasPaused -> "Paused"; wasCancelled -> "Cancelled"; else -> "Failed" }, if (wasPaused) (downloadDao.getById(downloadId)?.progress ?: 0) else 0, "", 0, false, (pendingDownloads - 1).coerceAtLeast(0))
                    getSystemService(NotificationManager::class.java).notify(
                        downloadNotificationId(downloadId),
                        notification(message, 0, false, downloadId)
                    )
                } finally {
                    unregisterScheduledDownload(downloadId)
                    processIds.remove(downloadId)
                    activeUrls.remove(downloadId)
                    cancelledDownloadIds.remove(downloadId)
                    pausedDownloadIds.remove(downloadId)
                    cancelledProcessIds.remove(id)
                    timedOutProcessIds = timedOutProcessIds - id
                    if (reservedSlot) transferGate.withLock {
                        activeTransfers = (activeTransfers - 1).coerceAtLeast(0)
                    }
                    // Keep yt-dlp partial files after failures/cancellation so Retry can continue.
                    if (completedSuccessfully) runCatching { temporaryFolder?.deleteRecursively() }
                    val stopStartId = synchronized(this@DownloadService) {
                        pendingDownloads = (pendingDownloads - 1).coerceAtLeast(0)
                        if (pendingDownloads == 0) latestStartId else null
                    }
                    // Use the newest start ID: coroutine scheduling can differ from
                    // the order in which Android delivered queued start requests.
                    stopStartId?.let { stopSelfResult(it) }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun unregisterScheduledDownload(downloadId: String) {
        scheduledDownloadCounts.computeIfPresent(downloadId) { _, count ->
            if (count.decrementAndGet() <= 0) null else count
        }
    }

    /** Stop a control-only service start without interrupting any queued/running transfer. */
    private fun stopIfIdle() {
        val stopId = synchronized(this) {
            if (pendingDownloads == 0) latestStartId else null
        }
        stopId?.let { stopSelfResult(it) }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15 limits dataSync foreground services to six hours per rolling day.
        // Stop synchronously within the system grace period; never leave a timed-out
        // foreground service running while waiting for coroutine cleanup.
        val activeEntries = processIds.toMap()
        activeEntries.forEach { (downloadId, activeId) ->
            activeUrls[downloadId]?.let { url -> runCatching {
                DownloadHistory.add(this, url, "Failed: Android 15 foreground-service time limit reached")
            } }
            timedOutProcessIds = timedOutProcessIds + activeId
            cancelledProcessIds.add(activeId)
            runCatching { YoutubeDL.getInstance().destroyProcessById(activeId) }
        }
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        processIds.values.toList().forEach { id -> runCatching { YoutubeDL.getInstance().destroyProcessById(id) } }
        scope.cancel()
        super.onDestroy()
    }

    private fun uniqueLegacyDestination(directory: File, fileName: String): File =
        File(directory, DownloadRules.uniqueFileName(fileName) { File(directory, it).exists() })

    private fun uniqueMediaStoreName(fileName: String, audio: Boolean): String {
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        return DownloadRules.uniqueFileName(fileName) { candidate ->
            val selection = MediaStore.MediaColumns.DISPLAY_NAME + " = ? AND " + MediaStore.MediaColumns.RELATIVE_PATH + " = ?"
            val category = DownloadDestination.defaultFolderName(audio)
            val args = arrayOf(candidate, Environment.DIRECTORY_DOWNLOADS + "/VideoDownloader/" + category + "/")
            contentResolver.query(collection, arrayOf(MediaStore.MediaColumns._ID), selection, args, null)?.use {
                it.moveToFirst()
            } ?: false
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun downloadNotificationId(downloadId: String): Int =
        5000 + (downloadId.hashCode() and 0x3fffffff)

    private fun notification(message: String, progress: Int, ongoing: Boolean, downloadId: String? = null): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Video Downloader")
            .setContentText(message)
            .setProgress(100, progress, false)
            .setOngoing(ongoing)
        if (ongoing) {
            val cancelIntent = Intent(this, DownloadService::class.java).apply {
                if (downloadId == null) {
                    action = ACTION_CANCEL_CURRENT
                } else {
                    action = ACTION_CANCEL_DOWNLOAD
                    putExtra(EXTRA_DOWNLOAD_ID, downloadId)
                }
            }
            val cancelPendingIntent = PendingIntent.getService(
                this,
                downloadId?.hashCode() ?: 4103,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (downloadId != null) {
                val pauseIntent = Intent(this, DownloadService::class.java).apply {
                    action = ACTION_PAUSE_DOWNLOAD
                    putExtra(EXTRA_DOWNLOAD_ID, downloadId)
                }
                val pausePendingIntent = PendingIntent.getService(
                    this,
                    downloadId.hashCode() xor 0x13579,
                    pauseIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(android.R.drawable.ic_media_pause, "Pause", pausePendingIntent)
            }
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPendingIntent)
        }
        return builder.build()
    }

    companion object {
        const val ACTION_CANCEL_CURRENT = "com.fritzzz.videodownloader.CANCEL_CURRENT"
        const val ACTION_PAUSE_DOWNLOAD = "com.fritzzz.videodownloader.PAUSE_DOWNLOAD"
        const val ACTION_CANCEL_DOWNLOAD = "com.fritzzz.videodownloader.CANCEL_DOWNLOAD"
        const val EXTRA_DOWNLOAD_ID = "download_id"
        const val EXTRA_URL = "url"
        const val EXTRA_AUDIO = "audio"
        const val EXTRA_PLAYLIST = "playlist"
        const val EXTRA_FORMAT_ID = "format_id"
        const val EXTRA_FORMAT_HAS_AUDIO = "format_has_audio"
        const val EXTRA_AUDIO_FORMAT = "audio_format"
        const val EXTRA_AUDIO_QUALITY = "audio_quality"
        const val EXTRA_TRIM_START = "trim_start"
        const val EXTRA_TRIM_END = "trim_end"
        const val EXTRA_INCLUDE_SUBTITLES = "include_subtitles"
        const val EXTRA_TEST_LIMIT_RATE = "test_limit_rate"
        const val EXTRA_SUBTITLE_LANGUAGES = "subtitle_languages"
        private const val CHANNEL = "video_downloads"
        private const val NOTIFICATION_ID = 4102
    }
}

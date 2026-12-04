package com.fritzzz.videodownloader

import android.Manifest
import android.content.Intent
import android.content.ContentUris
import android.provider.MediaStore
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.IconButton
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.yausername.youtubedl_android.YoutubeDL
import com.fritzzz.videodownloader.ui.theme.VidSaveTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun formatMediaDuration(seconds: Int): String {
    val safeSeconds = seconds.coerceAtLeast(0)
    val hours = safeSeconds / 3600
    val minutes = (safeSeconds % 3600) / 60
    val remainingSeconds = safeSeconds % 60
    return if (hours > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, remainingSeconds)
    else String.format(java.util.Locale.US, "%d:%02d", minutes, remainingSeconds)
}

class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf("")
    private val storagePermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) recoverQueuedDownloads()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incoming = readIncoming(intent)
        setContent { VidSaveTheme { VidSaveApp(incoming) { incoming = it } } }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
        if (Build.VERSION.SDK_INT <= 28 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            recoverQueuedDownloads()
        }
    }

    private fun recoverQueuedDownloads() {
        if (!beginRecovery()) return
        lifecycleScope.launch {
            var completed = false
            try {
            val queued = withContext(Dispatchers.IO) {
                val dao = DownloadDatabase.get(this@MainActivity).downloads()
                // A RUNNING row cannot survive process death as an active transfer.
                // QUEUED rows, however, are safe to replay from their persisted options.
                dao.markInterrupted(System.currentTimeMillis())
                dao.getQueued()
            }
            queued.forEach { item ->
                val serviceIntent = Intent(this@MainActivity, DownloadService::class.java).apply {
                    putExtra(DownloadService.EXTRA_DOWNLOAD_ID, item.id)
                    putExtra(DownloadService.EXTRA_URL, item.url)
                    putExtra(DownloadService.EXTRA_AUDIO, item.audio)
                    putExtra(DownloadService.EXTRA_AUDIO_FORMAT, item.audioFormat)
                    putExtra(DownloadService.EXTRA_AUDIO_QUALITY, item.audioQuality)
                    putExtra(DownloadService.EXTRA_PLAYLIST, item.includePlaylist)
                    putExtra(DownloadService.EXTRA_FORMAT_ID, item.formatId)
                    putExtra(DownloadService.EXTRA_FORMAT_HAS_AUDIO, item.formatHasAudio)
                    putExtra(DownloadService.EXTRA_TRIM_START, item.trimStart)
                    putExtra(DownloadService.EXTRA_TRIM_END, item.trimEnd)
                    putExtra(DownloadService.EXTRA_INCLUDE_SUBTITLES, item.includeSubtitles)
                    putExtra(DownloadService.EXTRA_SUBTITLE_LANGUAGES, item.subtitleLanguages)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent)
                else startService(serviceIntent)
            }
            completed = true
            } finally {
                if (!completed) recoveryStarted = false
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incoming = readIncoming(intent)
    }
    private fun readIncoming(i: Intent?): String = when (i?.action) {
        Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { DownloadRules.normalizeHttpUrl(it) }.orEmpty()
        Intent.ACTION_VIEW -> i.dataString?.let { DownloadRules.normalizeHttpUrl(it) }.orEmpty()
        else -> ""
    }

    companion object {
        @Volatile private var recoveryStarted = false
        @Synchronized private fun beginRecovery(): Boolean {
            if (recoveryStarted) return false
            recoveryStarted = true
            return true
        }
    }
}

private data class FormatChoice(
    val id: String,
    val label: String,
    val height: Int,
    val hasVideo: Boolean,
    val hasAudio: Boolean,
    val extension: String,
    val codecs: String,
    val fps: Int,
    val sizeLabel: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloaderScreen(sharedUrl: String, onUrlChange: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember { context.getSharedPreferences("vidsave_preferences", android.content.Context.MODE_PRIVATE) }
    var url by remember(sharedUrl) { mutableStateOf(sharedUrl) }
    var audio by remember { mutableStateOf(false) }
    var audioOutputFormat by remember { mutableStateOf(preferences.getString("audio_format", "mp3") ?: "mp3") }
    var audioBitrate by remember { mutableStateOf(preferences.getString("audio_bitrate", "192K") ?: "192K") }
    var includePlaylist by remember { mutableStateOf(false) }
    var playlistPreview by remember { mutableStateOf<PlaylistPreview?>(null) }
    var playlistPreviewUrl by remember { mutableStateOf("") }
    var selectedPlaylistItems by remember { mutableStateOf<Set<String>>(emptySet()) }
    var previewingPlaylist by remember { mutableStateOf(false) }
    var liveStreamDetected by remember { mutableStateOf(false) }
    var newPipeFallbackUsed by remember { mutableStateOf(false) }
    var includeSubtitles by remember { mutableStateOf(false) }
    var subtitleLanguages by remember { mutableStateOf("en.*") }
    var trimStart by remember { mutableStateOf("") }
    var trimEnd by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Paste a link or share one from another app.") }
    var title by remember { mutableStateOf("") }
    var formats by remember { mutableStateOf<List<FormatChoice>>(emptyList()) }
    var selectedFormat by remember { mutableStateOf("") }
    var recommendedFormat by remember { mutableStateOf("") }
    var formatTab by remember { mutableIntStateOf(0) }
    var thumbnailUrl by remember { mutableStateOf<String?>(null) }
    var channelName by remember { mutableStateOf("") }
    var mediaDuration by remember { mutableIntStateOf(0) }
    var showFormatPicker by remember { mutableStateOf(false) }
    var detecting by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    var clipboardSuggestion by remember {
        mutableStateOf(DownloadRules.extractHttpUrl(clipboard.getText()?.text.orEmpty()))
    }
    var history by remember { mutableStateOf(DownloadHistory.latest(context)) }
    val scope = rememberCoroutineScope()
    val destinationLabel = if (DownloadDestination.get(context, audio) == null) {
        if (audio) "Downloads/VideoDownloader/Audio" else "Downloads/VideoDownloader/Video"
    } else {
        "Custom ${if (audio) "audio" else "video"} folder"
    }
    val destinationPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                DownloadDestination.set(context, uri, audio)
                status = "Future ${if (audio) "audio" else "video"} downloads will use the selected folder."
            }.onFailure {
                status = "Could not keep access to that folder: " + (it.message ?: "permission error")
            }
        }
    }

    Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("V", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleLarge)
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text("VidSave", style = MaterialTheme.typography.titleMedium)
                                Text("VIDEO DOWNLOADER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    actions = {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.padding(end = 16.dp)
                        ) {
                            Text("READY", modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text("CREATE", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                    Text("Save what matters.", style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground)
                    Text("Paste a media link, choose your output, and keep it organized.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.extraLarge
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Link, null, tint = MaterialTheme.colorScheme.primary)
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("01  /  SOURCE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text("Where should we get your media?", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        clipboardSuggestion?.let { copiedUrl ->
                            AssistChip(
                                onClick = {
                                    url = copiedUrl
                                    onUrlChange(copiedUrl)
                                    clipboardSuggestion = null
                                    formats = emptyList()
                                    selectedFormat = ""
                                    title = ""
                                    thumbnailUrl = null
                                    channelName = ""
                                    mediaDuration = 0
                                },
                                label = { Text("Paste copied link?") },
                                leadingIcon = { Icon(Icons.Default.ContentPaste, contentDescription = null) }
                            )
                        }
                        OutlinedTextField(
                            value = url,
                            onValueChange = { url = it; onUrlChange(it); formats = emptyList(); selectedFormat = ""; title = ""; thumbnailUrl = null; channelName = ""; mediaDuration = 0 },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Paste a video or audio URL") },
                            minLines = 1,
                            shape = MaterialTheme.shapes.large,
                            singleLine = true
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.getText()?.text?.let {
                                        val value = DownloadRules.extractHttpUrl(it) ?: it.trim()
                                        url = value; onUrlChange(value); clipboardSuggestion = null; formats = emptyList(); selectedFormat = ""; title = ""; thumbnailUrl = null; channelName = ""; mediaDuration = 0
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ContentPaste, null)
                                Spacer(Modifier.width(7.dp))
                                Text("Paste link")
                            }
                            Button(
                                enabled = DownloadRules.isHttpUrl(url) && !detecting,
                                onClick = {
                                    detecting = true
                                    liveStreamDetected = false
                                    newPipeFallbackUsed = false
                                    val normalized = DownloadRules.normalizeHttpUrl(url)
                                    url = normalized
                                    onUrlChange(normalized)
                                    status = "Inspecting source formats…"
                                    scope.launch {
                                        try {
                                            val engineStatus = withContext(Dispatchers.IO) { YtDlpEngine.ensureReady(context) }
                                            status = "Engine ready ($engineStatus). Inspecting source formats…"
                                            val info = withContext(Dispatchers.IO) { YoutubeDL.getInstance().getInfo(normalized) }
                                            title = info.title.orEmpty()
                                            thumbnailUrl = info.thumbnail?.takeIf { it.startsWith("https://") }
                                            channelName = info.uploader.orEmpty()
                                            mediaDuration = info.duration
                                            val manifestOnlyLive = MediaExtractionRules.isManifestOnlyLive(
                                                info.duration,
                                                info.formats.orEmpty().map { it.manifestUrl }
                                            )
                                            liveStreamDetected = manifestOnlyLive
                                            formats = if (manifestOnlyLive) emptyList() else info.formats.orEmpty().mapNotNull { f ->
                                                val id = f.formatId ?: return@mapNotNull null
                                                val video = !f.vcodec.isNullOrBlank() && f.vcodec != "none"
                                                val sound = !f.acodec.isNullOrBlank() && f.acodec != "none"
                                                if (!video && !sound) return@mapNotNull null
                                                val size = DownloadRules.formatFileSize(f.fileSize, f.fileSizeApproximate)
                                                val kind = when { video && sound -> "Video + audio"; video -> "Video only"; else -> "Audio only" }
                                                val resolution = if (f.height > 0) "${f.height}p" else f.formatNote ?: "audio"
                                                val fps = if (f.fps > 0) " · ${f.fps} fps" else ""
                                                val codecs = listOfNotNull(f.ext, f.vcodec?.takeUnless { it == "none" }, f.acodec?.takeUnless { it == "none" }).distinct().joinToString(" / ")
                                                FormatChoice(id, "$resolution · $kind", f.height, video, sound, f.ext.orEmpty().uppercase(), codecs, f.fps, size)
                                            }.distinctBy { it.id }.sortedWith(compareByDescending<FormatChoice> { it.height }.thenByDescending { it.hasAudio })
                                            if (manifestOnlyLive) {
                                                selectedFormat = ""
                                                recommendedFormat = ""
                                                status = "Live stream detected. Download will capture from the current point and continue until the stream ends."
                                            }
                                            else if (formats.isEmpty()) status = "The source returned no selectable formats."
                                            else {
                                                recommendedFormat = formats.firstOrNull { it.hasVideo && it.hasAudio }?.id
                                                    ?: formats.filter { it.hasVideo }.maxByOrNull { it.height }?.id.orEmpty()
                                                val preferredHeight = when (preferences.getString("default_quality", "Best")) {
                                                    "1080p" -> 1080
                                                    "720p" -> 720
                                                    "480p" -> 480
                                                    else -> 0
                                                }
                                                val preferred = if (preferredHeight > 0) formats.filter { it.hasVideo }
                                                    .minByOrNull { kotlin.math.abs(it.height - preferredHeight) }?.id else null
                                                selectedFormat = preferred ?: recommendedFormat.ifBlank { formats.first().id }
                                                status = "Found ${formats.size} formats."
                                                showFormatPicker = true
                                            }
                                        } catch (e: Exception) {
                                            val fallback = runCatching {
                                                withContext(Dispatchers.IO) { NewPipeMetadataFallback.inspect(normalized) }
                                            }.getOrNull()
                                            if (fallback != null) {
                                                newPipeFallbackUsed = true
                                                title = fallback.title
                                                thumbnailUrl = fallback.thumbnailUrl
                                                channelName = fallback.uploader
                                                mediaDuration = fallback.durationSeconds
                                                formats = emptyList()
                                                selectedFormat = ""
                                                recommendedFormat = ""
                                                liveStreamDetected = fallback.isLive
                                                status = if (fallback.isLive) {
                                                    "yt-dlp inspection failed; NewPipe identified a live manifest. Download will retry through yt-dlp from the current point."
                                                } else {
                                                    "NewPipe recovered source metadata, but could not provide yt-dlp format IDs. Download will retry with yt-dlp's automatic format selection."
                                                }
                                            } else {
                                                status = "Could not inspect this link with yt-dlp or NewPipe: ${DownloadRules.safeErrorMessage(e.message ?: "unsupported source")}"
                                            }
                                        } finally { detecting = false }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (detecting) "Checking…" else "Detect formats")
                            }
                        }
                    }
                }

                if (title.isNotBlank()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (thumbnailUrl != null) AsyncImage(model = thumbnailUrl, contentDescription = "Video thumbnail", modifier = Modifier.size(width = 112.dp, height = 72.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("SOURCE DETECTED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                if (channelName.isNotBlank() || mediaDuration > 0) Text(listOf(channelName.takeIf { it.isNotBlank() }, mediaDuration.takeIf { it > 0 }?.let(::formatMediaDuration)).filterNotNull().joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.extraLarge
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                        Text("02  /  OUTPUT", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text("Save as", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            FilterChip(
                                selected = !audio,
                                onClick = {
                                    audio = false
                                    selectedFormat = formats.firstOrNull { it.hasVideo && it.hasAudio }?.id
                                        ?: formats.firstOrNull { it.hasVideo }?.id.orEmpty()
                                },
                                label = { Text("Video") }
                            )
                            FilterChip(
                                selected = audio,
                                onClick = {
                                    audio = true
                                    selectedFormat = formats.firstOrNull { !it.hasVideo && it.hasAudio }?.id
                                        ?: formats.firstOrNull { it.hasAudio }?.id.orEmpty()
                                },
                                label = { Text("Audio · MP3") }
                            )
                        }
                        if (audio) {
                            Text("Audio file type", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("mp3", "m4a", "opus").forEach { format ->
                                    FilterChip(
                                        selected = audioOutputFormat == format,
                                        onClick = { audioOutputFormat = format },
                                        label = { Text(format.uppercase()) }
                                    )
                                }
                            }
                            Text("Audio bitrate", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("128K", "192K", "320K").forEach { bitrate ->
                                    FilterChip(
                                        selected = audioBitrate == bitrate,
                                        onClick = { audioBitrate = bitrate },
                                        label = { Text(bitrate) }
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Include playlist", style = MaterialTheme.typography.titleSmall)
                                Text("Download every item in a playlist", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = includePlaylist, onCheckedChange = { includePlaylist = it })
                        }

                        OutlinedButton(
                            onClick = {
                                previewingPlaylist = true
                                status = "Reading playlist items…"
                                scope.launch {
                                    try {
                                        val preview = withContext(Dispatchers.IO) { PlaylistPreviewer.inspect(url.trim()) }
                                        playlistPreview = preview
                                        playlistPreviewUrl = url.trim()
                                        selectedPlaylistItems = preview.items.map { it.id }.toSet()
                                        status = "Loaded ${preview.items.size} playlist items."
                                    } catch (e: Exception) {
                                        playlistPreview = null
                                        playlistPreviewUrl = ""
                                        selectedPlaylistItems = emptySet()
                                        status = "Could not preview playlist: ${DownloadRules.safeErrorMessage(e.message)}"
                                    } finally {
                                        previewingPlaylist = false
                                    }
                                }
                            },
                            enabled = DownloadRules.isHttpUrl(url) && !previewingPlaylist,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (previewingPlaylist) "Reading playlist…" else "Preview and select playlist items")
                        }
                        if (playlistPreview != null && playlistPreviewUrl == url.trim()) {
                            val preview = playlistPreview!!
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(preview.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("${selectedPlaylistItems.size} of ${preview.items.size} selected",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f))
                                        TextButton(onClick = { selectedPlaylistItems = preview.items.map { it.id }.toSet() }) {
                                            Text("Select all")
                                        }
                                        TextButton(onClick = { selectedPlaylistItems = emptySet() }) {
                                            Text("Clear")
                                        }
                                    }
                                    Column(
                                        Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        preview.items.forEachIndexed { index, item ->
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Checkbox(
                                                    checked = item.id in selectedPlaylistItems,
                                                    onCheckedChange = { checked ->
                                                        selectedPlaylistItems = if (checked) selectedPlaylistItems + item.id
                                                        else selectedPlaylistItems - item.id
                                                    }
                                                )
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text("${index + 1}. ${item.title}",
                                                        style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                                    Text(
                                                        if (item.durationSeconds > 0) formatMediaDuration(item.durationSeconds) else "Duration unavailable",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            if (index < preview.items.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                                        }
                                    }
                                    Text(
                                        if (preview.items.size == PlaylistPreviewer.MAX_PREVIEW_ITEMS)
                                            "Preview limited to the first ${PlaylistPreviewer.MAX_PREVIEW_ITEMS} items."
                                        else "Only selected items will be added to the download queue.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Save subtitles", style = MaterialTheme.typography.titleSmall)
                                Text("Include available captions with the download", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = includeSubtitles, onCheckedChange = { includeSubtitles = it })
                        }
                        if (includeSubtitles) {
                            OutlinedTextField(
                                value = subtitleLanguages,
                                onValueChange = { subtitleLanguages = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Subtitle languages") },
                                supportingText = { Text("Comma-separated yt-dlp language codes, e.g. en.*,es") },
                                singleLine = true
                            )
                        }
                        if (liveStreamDetected) {
                            Text(
                                "LIVE STREAM DETECTED · The download engine will capture the stream from the current point. Long-running streams can be paused or cancelled from Downloads.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        } else if (formats.isNotEmpty()) {
                            val selected = formats.firstOrNull { it.id == selectedFormat }
                            OutlinedButton(onClick = { formatTab = if (audio) 1 else 0; showFormatPicker = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (selected == null) "Choose source quality" else "Quality · ${selected.label}")
                            }
                        } else {
                            Text(
                                if (newPipeFallbackUsed) "NewPipe recovered metadata. Source-specific format selection is unavailable; the download will retry with yt-dlp automatic format selection." else "Detect formats to choose the source's available resolutions, codecs and sizes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.extraLarge
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("03  /  EDIT CLIP  ·  OPTIONAL", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text("Keep only the part you need", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(value = trimStart, onValueChange = { trimStart = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("Start · sec") }, singleLine = true)
                            OutlinedTextField(value = trimEnd, onValueChange = { trimEnd = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("End · sec") }, singleLine = true)
                        }
                        Text("Leave both fields empty to save the full media.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.extraLarge
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (audio) "04  /  AUDIO DESTINATION" else "04  /  VIDEO DESTINATION",
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(destinationLabel, style = MaterialTheme.typography.bodyMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { destinationPicker.launch(null) }, modifier = Modifier.weight(1f)) {
                                Text(if (audio) "Choose audio folder" else "Choose video folder")
                            }
                            TextButton(onClick = {
                                runCatching {
                                    DownloadDestination.get(context, audio)?.let { uri ->
                                        runCatching {
                                            context.contentResolver.releasePersistableUriPermission(
                                                uri,
                                                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                            )
                                        }
                                    }
                                    DownloadDestination.clear(context, audio)
                                    status = "${if (audio) "Audio" else "Video"} destination restored."
                                }.onFailure { status = "Could not reset folder access: " + it.message }
                            }) { Text("Reset") }
                        }
                    }
                }

                Button(
                    onClick = {
                        val link = url.trim()
                        val start = trimStart.toLongOrNull()
                        val end = trimEnd.toLongOrNull()
                        val invalidTrim = (trimStart.isNotBlank() || trimEnd.isNotBlank()) && (start == null || end == null || start < 0 || end <= start)
                        if (!DownloadRules.isHttpUrl(link)) status = "Enter a valid http or https link."
                        else if (invalidTrim) status = "End time must be greater than start time."
                        else if (includeSubtitles && runCatching { DownloadRules.normalizeSubtitleLanguages(subtitleLanguages) }.isFailure) status = "Enter valid comma-separated subtitle language codes, such as en.* or en,es."
                        else if (playlistPreviewUrl == link && playlistPreview != null && selectedPlaylistItems.isEmpty()) status = "Select at least one playlist item to download."
                        else {
                            val selectedItems = playlistPreview
                                ?.takeIf { playlistPreviewUrl == link }
                                ?.items
                                ?.filter { it.id in selectedPlaylistItems }
                                .orEmpty()
                            val targets = if (selectedItems.isNotEmpty()) {
                                selectedItems.map { it.url to false }
                            } else {
                                listOf(link to includePlaylist)
                            }
                            targets.forEach { (targetUrl, isPlaylist) ->
                                val i = Intent(context, DownloadService::class.java).apply {
                                    putExtra(DownloadService.EXTRA_URL, targetUrl)
                                    putExtra(DownloadService.EXTRA_AUDIO, audio)
                                    putExtra(DownloadService.EXTRA_PLAYLIST, isPlaylist)
                                    // Each playlist item can expose different formats; let yt-dlp
                                    // select the best compatible streams for each selected entry.
                                    putExtra(DownloadService.EXTRA_FORMAT_ID, if (selectedItems.isEmpty()) selectedFormat else "")
                                    putExtra(DownloadService.EXTRA_FORMAT_HAS_AUDIO, if (selectedItems.isEmpty()) formats.firstOrNull { it.id == selectedFormat }?.hasAudio == true else false)
                                    putExtra(DownloadService.EXTRA_AUDIO_FORMAT, audioOutputFormat)
                                    putExtra(DownloadService.EXTRA_AUDIO_QUALITY, audioBitrate)
                                    putExtra(DownloadService.EXTRA_TRIM_START, if (liveStreamDetected) "" else trimStart)
                                    putExtra(DownloadService.EXTRA_TRIM_END, if (liveStreamDetected) "" else trimEnd)
                                    putExtra(DownloadService.EXTRA_INCLUDE_SUBTITLES, includeSubtitles)
                                    if (includeSubtitles) putExtra(DownloadService.EXTRA_SUBTITLE_LANGUAGES, DownloadRules.normalizeSubtitleLanguages(subtitleLanguages))
                                }
                                androidx.core.content.ContextCompat.startForegroundService(context, i)
                            }
                            status = if (selectedItems.isNotEmpty()) {
                                "Queued ${selectedItems.size} selected playlist items."
                            } else if (liveStreamDetected) {
                                "Live stream capture started from the current point. Use Downloads to monitor, pause or cancel it."
                            } else {
                                "Download started. Check the notification for progress."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    enabled = DownloadRules.isHttpUrl(url),
                    shape = MaterialTheme.shapes.extraLarge
                ) {
                    Icon(Icons.Default.Download, null)
                    Spacer(Modifier.width(9.dp))
                    Text("Download now", style = MaterialTheme.typography.titleMedium)
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = MaterialTheme.shapes.large
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, modifier = Modifier.size(34.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Download, null, tint = MaterialTheme.colorScheme.secondary)
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("ACTIVITY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(status, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Recent downloads", style = MaterialTheme.typography.titleLarge)
                        Text("Your latest activity", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { history = DownloadHistory.latest(context) }) {
                        Icon(Icons.Default.History, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Refresh")
                    }
                }
                if (history.isEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Text("Your download history will appear here.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    history.forEach { (historyUrl, historyStatus) ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(historyStatus, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                                Text(historyUrl, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            }
                        }
                    }
                }
                Text(
                    "Download only content you have permission to save. DRM-protected or unsupported sources may not be available.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

    if (showFormatPicker) {
        ModalBottomSheet(onDismissRequest = { showFormatPicker = false }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Choose your format", style = MaterialTheme.typography.headlineSmall)
                Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                TabRow(selectedTabIndex = formatTab) {
                    Tab(selected = formatTab == 0, onClick = { formatTab = 0 }, text = { Text("Video") })
                    Tab(selected = formatTab == 1, onClick = { formatTab = 1 }, text = { Text("Audio") })
                }
                val visibleFormats = formats.filter { if (formatTab == 0) it.hasVideo else it.hasAudio }
                if (visibleFormats.isEmpty()) {
                    EmptyState("No ${if (formatTab == 0) "video" else "audio"} formats", "This source did not expose a compatible stream.")
                } else {
                    Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        visibleFormats.forEach { item ->
                            val selected = selectedFormat == item.id
                            Card(
                                onClick = { selectedFormat = item.id; audio = formatTab == 1; showFormatPicker = false },
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant),
                                border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
                            ) {
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                            Text(item.label, style = MaterialTheme.typography.titleSmall)
                                            if (item.id == recommendedFormat) SuggestionChip(onClick = { selectedFormat = item.id; audio = formatTab == 1; showFormatPicker = false }, label = { Text("Recommended") })
                                        }
                                        Text(listOfNotNull(item.extension.takeIf { it.isNotBlank() }, item.codecs.takeIf { it.isNotBlank() }, item.fps.takeIf { it > 0 }?.let { "$it fps" }, item.sizeLabel).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(if (item.hasAudio) "Audio included" else if (item.hasVideo) "Video-only stream · audio will be merged" else "Audio stream", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    RadioButton(selected = selected, onClick = { selectedFormat = item.id; audio = formatTab == 1; showFormatPicker = false })
                                }
                            }
                        }
                    }
                }
                TextButton(onClick = { showFormatPicker = false }, modifier = Modifier.align(Alignment.End)) { Text("Done") }
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VidSaveApp(sharedUrl: String, onUrlChange: (String) -> Unit) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showLibrary by remember { mutableStateOf(false) }
    val labels = listOf("Home", "Downloads", "Settings")
    Scaffold(
        topBar = {
            if (selectedTab != 0 && selectedTab != 2 && showLibrary) {
                TopAppBar(title = { Text("Library") }, navigationIcon = {
                    TextButton(onClick = { showLibrary = false }) { Text("Back") }
                })
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                val icons = listOf(Icons.Default.Home, Icons.Default.Download, Icons.Default.Settings)
                labels.forEachIndexed { index, label ->
                    NavigationBarItem(selected = selectedTab == index && !showLibrary,
                        onClick = { selectedTab = index; showLibrary = false },
                        icon = { Icon(icons[index], contentDescription = label) },
                        label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant))
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        when {
            selectedTab == 0 -> Box(Modifier.fillMaxSize().padding(padding)) { DownloaderScreen(sharedUrl, onUrlChange) }
            selectedTab == 1 && showLibrary -> LibraryPage(Modifier.fillMaxSize().padding(padding))
            selectedTab == 1 -> DownloadsPage(Modifier.fillMaxSize().padding(padding)) { showLibrary = true }
            else -> SettingsPage(Modifier.fillMaxSize().padding(padding))
        }
    }
}

private fun retryDownload(context: android.content.Context, item: DownloadEntity) {
    val intent = Intent(context, DownloadService::class.java).apply {
        // Reuse the durable job identity so yt-dlp can continue its retained partial file.
        putExtra(DownloadService.EXTRA_DOWNLOAD_ID, item.id)
        putExtra(DownloadService.EXTRA_URL, item.url)
        putExtra(DownloadService.EXTRA_AUDIO, item.audio)
        putExtra(DownloadService.EXTRA_FORMAT_ID, item.formatId)
        putExtra(DownloadService.EXTRA_FORMAT_HAS_AUDIO, item.formatHasAudio)
        putExtra(DownloadService.EXTRA_AUDIO_FORMAT, item.audioFormat)
        putExtra(DownloadService.EXTRA_AUDIO_QUALITY, item.audioQuality)
        putExtra(DownloadService.EXTRA_PLAYLIST, item.includePlaylist)
        putExtra(DownloadService.EXTRA_TRIM_START, item.trimStart)
        putExtra(DownloadService.EXTRA_TRIM_END, item.trimEnd)
        putExtra(DownloadService.EXTRA_INCLUDE_SUBTITLES, item.includeSubtitles)
        putExtra(DownloadService.EXTRA_SUBTITLE_LANGUAGES, item.subtitleLanguages)
    }
    androidx.core.content.ContextCompat.startForegroundService(context, intent)
}

@Composable
private fun DownloadsPage(modifier: Modifier = Modifier, onOpenLibrary: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val dao = remember { DownloadDatabase.get(context).downloads() }
    val records by dao.observeAll().collectAsState(initial = emptyList())
    var selectedFilter by remember { mutableIntStateOf(0) }

    // Present active work in the same oldest-first order used by the durable queue.
    val active = records.filter { it.status in setOf("QUEUED", "RUNNING", "PAUSED") }.sortedBy { it.createdAt }
    val completed = records.filter { it.status == "COMPLETED" }
    val failed = records.filter { it.status in setOf("FAILED", "CANCELLED") }
    val visible = when (selectedFilter) { 0 -> active; 1 -> completed; else -> failed }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Downloads", style = MaterialTheme.typography.headlineLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Active ${active.size}", "Completed ${completed.size}", "Failed ${failed.size}").forEachIndexed { index, label ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    TextButton(onClick = { selectedFilter = index }) {
                        Text(label, color = if (selectedFilter == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (selectedFilter == index) HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
                    else Spacer(Modifier.height(2.dp))
                }
            }
        }
        if (visible.isEmpty()) {
            val heading = when (selectedFilter) { 0 -> "No active downloads"; 1 -> "No completed downloads"; else -> "No failed downloads" }
            val description = when (selectedFilter) {
                0 -> "New transfers and queued downloads will appear here with live progress."
                1 -> "Successfully saved media will appear here."
                else -> "Failed or interrupted downloads will appear here."
            }
            EmptyState(heading, description)
        } else {
            visible.forEachIndexed { index, item ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.extraLarge) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(modifier = Modifier.size(48.dp), shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceVariant) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(if (item.audio) Icons.Default.Download else Icons.Default.VideoLibrary, null,
                                        tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(item.displayUrl, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Text(if (item.audio) "Audio" else "Video", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(if (item.status == "RUNNING") "${item.progress}%" else item.status.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (item.status == "FAILED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                        }
                        if (item.status == "RUNNING" || item.status == "QUEUED") {
                            LinearProgressIndicator(progress = item.progress / 100f, modifier = Modifier.fillMaxWidth())
                            val details = when {
                                item.status == "QUEUED" -> "Queued · position ${active.take(index + 1).count { it.status == "QUEUED" }}"
                                item.status == "PAUSED" -> "Paused"
                                else -> buildString {
                                    append("Downloading · ${item.progress}%")
                                    if (item.speed.isNotBlank()) append(" · ${item.speed}")
                                    if (item.etaSeconds > 0) append(" · ${item.etaSeconds}s left")
                                }
                            }
                            Text(details, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                OutlinedButton(onClick = {
                                    context.startService(
                                        Intent(context, DownloadService::class.java)
                                            .setAction(DownloadService.ACTION_PAUSE_DOWNLOAD)
                                            .putExtra(DownloadService.EXTRA_DOWNLOAD_ID, item.id)
                                    )
                                }) { Text("Pause") }
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(onClick = {
                                    context.startService(
                                        Intent(context, DownloadService::class.java)
                                            .setAction(DownloadService.ACTION_CANCEL_DOWNLOAD)
                                            .putExtra(DownloadService.EXTRA_DOWNLOAD_ID, item.id)
                                    )
                                }) { Text("Cancel") }
                            }
                        } else if (item.status == "PAUSED") {
                            LinearProgressIndicator(progress = item.progress / 100f, modifier = Modifier.fillMaxWidth())
                            Text("Paused · " + item.progress + "% saved; resume continues from the partial file",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Button(onClick = { retryDownload(context, item) }) { Text("Resume") }
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(onClick = {
                                    context.startService(
                                        Intent(context, DownloadService::class.java)
                                            .setAction(DownloadService.ACTION_CANCEL_DOWNLOAD)
                                            .putExtra(DownloadService.EXTRA_DOWNLOAD_ID, item.id)
                                    )
                                }) { Text("Cancel") }
                            }
                        } else if (item.status == "FAILED" && item.errorMessage.isNotBlank()) {
                            Text(item.errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        } else if (item.status == "FAILED" || item.status == "CANCELLED") {
                            if (item.errorMessage.isNotBlank()) Text(item.errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                OutlinedButton(onClick = { retryDownload(context, item) }) { Text("Retry") }
                            }
                        } else if (item.status == "COMPLETED") {
                            Text("Saved successfully", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { selectedFilter = 0 }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.History, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Active queue")
            }
            OutlinedButton(onClick = onOpenLibrary, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.VideoLibrary, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Open Library")
            }
        }
    }
}

private data class LibraryMedia(
    val uri: android.net.Uri,
    val name: String,
    val mimeType: String,
    val size: Long,
    val modifiedAt: Long = 0L,
    val fromSaf: Boolean = false
) { val isAudio: Boolean get() = mimeType.startsWith("audio/") }

@Composable
private fun LibraryPage(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var media by remember { mutableStateOf<List<LibraryMedia>>(emptyList()) }
    var filter by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("Newest") }
    var selectedUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun refresh() {
        loading = true
        val result = withContext(Dispatchers.IO) {
            val items = linkedMapOf<String, LibraryMedia>()
            val collection = MediaStore.Files.getContentUri("external")
            val legacyStorage = Build.VERSION.SDK_INT < 29
            val pathColumn = if (legacyStorage) MediaStore.Files.FileColumns.DATA else MediaStore.MediaColumns.RELATIVE_PATH
            val pathPattern = if (legacyStorage) "%/Download/VideoDownloader/%" else "%Download/VideoDownloader/%"
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.SIZE, pathColumn,
                MediaStore.MediaColumns.DATE_MODIFIED
            )
            val selection = "(" + MediaStore.MediaColumns.MIME_TYPE + " LIKE ? OR " +
                MediaStore.MediaColumns.MIME_TYPE + " LIKE ?) AND " + pathColumn + " LIKE ?"
            runCatching {
                context.contentResolver.query(
                    collection, projection, selection,
                    arrayOf("video/%", "audio/%", pathPattern),
                    MediaStore.MediaColumns.DATE_MODIFIED + " DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                    while (cursor.moveToNext()) {
                        val uri = ContentUris.withAppendedId(collection, cursor.getLong(idCol))
                        items[uri.toString()] = LibraryMedia(
                            uri, cursor.getString(nameCol) ?: "Untitled media",
                            cursor.getString(mimeCol) ?: "application/octet-stream",
                            cursor.getLong(sizeCol),
                            modifiedAt = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)) * 1000L
                        )
                    }
                }
            }.onFailure { throw IllegalStateException("MediaStore: " + (it.message ?: "storage query failed"), it) }

            // SAF destinations are independent of MediaStore and must be enumerated through
            // DocumentsContract. Query only direct children: these are the files VidSave writes.
            listOf(DownloadDestination.get(context, false), DownloadDestination.get(context, true))
                .filterNotNull().distinctBy { it.toString() }.forEach { tree ->
                    runCatching {
                        val rootId = android.provider.DocumentsContract.getTreeDocumentId(tree)
                        val children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, rootId)
                        val columns = arrayOf(
                            android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                            android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
                            android.provider.DocumentsContract.Document.COLUMN_SIZE,
                            android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED
                        )
                        context.contentResolver.query(children, columns, null, null,
                            android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME + " ASC")?.use { cursor ->
                            val idCol = cursor.getColumnIndexOrThrow(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                            val nameCol = cursor.getColumnIndexOrThrow(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                            val mimeCol = cursor.getColumnIndexOrThrow(android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE)
                            val sizeCol = cursor.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_SIZE)
                            while (cursor.moveToNext()) {
                                val mime = cursor.getString(mimeCol) ?: continue
                                if (!mime.startsWith("audio/") && !mime.startsWith("video/")) continue
                                val docId = cursor.getString(idCol) ?: continue
                                val uri = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, docId)
                                items[uri.toString()] = LibraryMedia(
                                    uri, cursor.getString(nameCol) ?: "Untitled media", mime,
                                    if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L,
                                    modifiedAt = cursor.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                                        .let { col -> if (col >= 0 && !cursor.isNull(col)) cursor.getLong(col) else 0L },
                                    fromSaf = true
                                )
                            }
                        }
                    }.onFailure { /* A revoked or unavailable folder must not hide other destinations. */ }
                }
            items.values.toList()
        }
        media = result
        loading = false
    }

    LaunchedEffect(Unit) {
        runCatching { refresh() }.onFailure {
            message = "Could not load Library: " + (it.message ?: "storage access error")
            loading = false
        }
    }
    val filtered = media.filter {
        (filter == 0 || (filter == 1 && !it.isAudio) || (filter == 2 && it.isAudio)) &&
            it.name.contains(query, ignoreCase = true)
    }
    val visible = when (sort) {
        "Name" -> filtered.sortedBy { it.name.lowercase() }
        "Largest" -> filtered.sortedByDescending { it.size }
        "Smallest" -> filtered.sortedBy { it.size }
        "Type" -> filtered.sortedWith(compareBy<LibraryMedia> { if (it.isAudio) 1 else 0 }.thenBy { it.name.lowercase() })
        else -> filtered.sortedByDescending { it.modifiedAt }
    }
    val selectedItems = media.filter { it.uri.toString() in selectedUris }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageHeading("Library", "Browse and manage downloaded media on this device.")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${media.size} files", style = MaterialTheme.typography.titleMedium)
                Text("Default and custom download folders", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(enabled = !loading, onClick = {
                scope.launch {
                    runCatching { refresh() }.onFailure {
                        message = "Could not refresh Library: " + (it.message ?: "storage access error")
                        loading = false
                    }
                }
            }) { Text(if (loading) "Loading…" else "Refresh") }
        }
        OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, placeholder = { Text("Search downloaded files") })
        if (selectedItems.isNotEmpty()) {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${selectedItems.size} selected", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                            val uris = ArrayList<android.net.Uri>(selectedItems.map { it.uri })
                            val share = Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
                                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            runCatching { context.startActivity(Intent.createChooser(share, "Share media")) }
                                .onFailure { message = "Could not share the selected files." }
                        }) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(5.dp)); Text("Share") }
                        OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                            scope.launch {
                                val results = withContext(Dispatchers.IO) {
                                    selectedItems.count { item -> runCatching {
                                        if (item.fromSaf) android.provider.DocumentsContract.deleteDocument(context.contentResolver, item.uri)
                                        else context.contentResolver.delete(item.uri, null, null) > 0
                                    }.getOrDefault(false) }
                                }
                                selectedUris = emptySet()
                                message = "Deleted $results of ${selectedItems.size} selected files."
                                runCatching { refresh() }.onFailure { message += " Library refresh failed." ; loading = false }
                            }
                        }) { Icon(Icons.Default.Delete, null); Spacer(Modifier.width(5.dp)); Text("Delete") }
                        TextButton(onClick = { selectedUris = emptySet() }) { Text("Clear") }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Sort by", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            var sortMenu by remember { mutableStateOf(false) }
            Box {
                TextButton(onClick = { sortMenu = true }) { Text(sort) }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    listOf("Newest", "Name", "Largest", "Smallest", "Type").forEach { option ->
                        DropdownMenuItem(text = { Text(option) }, onClick = { sort = option; sortMenu = false })
                    }
                }
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("All", "Video", "Audio").forEachIndexed { index, label ->
                SegmentedButton(selected = filter == index, onClick = { filter = index },
                    shape = SegmentedButtonDefaults.itemShape(index, 3)) { Text(label) }
            }
        }
        if (visible.isEmpty()) {
            EmptyState(if (loading) "Loading your Library…" else if (media.isEmpty()) "No downloaded media yet" else "No matching files",
                if (media.isEmpty()) "Completed video and audio downloads from both default and selected custom folders appear here."
                else "Try another search or media filter.")
        } else {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.extraLarge) {
                Column {
                    visible.forEachIndexed { index, item ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Checkbox(
                                checked = item.uri.toString() in selectedUris,
                                onCheckedChange = { checked ->
                                    selectedUris = if (checked) selectedUris + item.uri.toString()
                                        else selectedUris - item.uri.toString()
                                }
                            )
                            Surface(
                                modifier = Modifier.size(44.dp),
                                shape = MaterialTheme.shapes.medium,
                                color = if (item.isAudio) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        if (item.isAudio) Icons.Default.Download else Icons.Default.VideoLibrary,
                                        contentDescription = null,
                                        tint = if (item.isAudio) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(if (item.isAudio) "AUDIO" else "VIDEO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isAudio) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)
                                    Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(android.text.format.Formatter.formatFileSize(context, item.size),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(item.uri, item.mimeType)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                                    .onFailure { message = "No compatible player found." }
                            }) { Icon(Icons.Default.PlayArrow, contentDescription = "Play") }
                            IconButton(onClick = {
                                val send = Intent(Intent.ACTION_SEND).setType(item.mimeType)
                                    .putExtra(Intent.EXTRA_STREAM, item.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                runCatching { context.startActivity(Intent.createChooser(send, "Share media")) }
                                    .onFailure { message = "Could not share this file." }
                            }) { Icon(Icons.Default.Share, contentDescription = "Share") }
                            IconButton(onClick = {
                                runCatching {
                                    val deleted = if (item.fromSaf)
                                        android.provider.DocumentsContract.deleteDocument(context.contentResolver, item.uri)
                                    else context.contentResolver.delete(item.uri, null, null) > 0
                                    if (deleted) {
                                        message = "File deleted."
                                        scope.launch { runCatching { refresh() }.onFailure {
                                            message = "Deleted, but Library refresh failed: " + (it.message ?: "unknown error")
                                            loading = false
                                        } }
                                    } else message = "Android did not delete this file."
                                }.onFailure { message = "Delete not permitted. Check folder access or use your file manager." }
                            }) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
                        }
                        if (index != visible.lastIndex) HorizontalDivider(
                            modifier = Modifier.padding(start = 42.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }
        if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsPage(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("vidsave_preferences", android.content.Context.MODE_PRIVATE) }
    var defaultQuality by remember { mutableStateOf(prefs.getString("default_quality", "Best") ?: "Best") }
    var audioFormat by remember { mutableStateOf(prefs.getString("audio_format", "mp3") ?: "mp3") }
    var audioBitrate by remember { mutableStateOf(prefs.getString("audio_bitrate", "192K") ?: "192K") }
    var maxConcurrentDownloads by remember { mutableIntStateOf(prefs.getInt("max_concurrent_downloads", 2).coerceIn(1, 3)) }
    var videoDestination by remember { mutableStateOf(if (DownloadDestination.get(context, false) == null) "Downloads/VideoDownloader/Video" else "Custom video folder") }
    var audioDestination by remember { mutableStateOf(if (DownloadDestination.get(context, true) == null) "Downloads/VideoDownloader/Audio" else "Custom audio folder") }
    var message by remember { mutableStateOf("") }
    var pickingAudio by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            DownloadDestination.set(context, uri, pickingAudio)
            if (pickingAudio) audioDestination = "Custom audio folder" else videoDestination = "Custom video folder"
            message = "Destination updated. New downloads will use the selected folder."
        }.onFailure { message = "Could not save folder access: " + (it.message ?: "permission error") }
    }
    fun savePreference(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineLarge)
        Text("Appearance", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        val appearance = remember { mutableStateOf(prefs.getString("appearance", "System") ?: "System") }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("System", "Light", "Dark").forEachIndexed { index, option ->
                SegmentedButton(
                    selected = appearance.value == option,
                    onClick = { appearance.value = option; savePreference("appearance", option) },
                    shape = SegmentedButtonDefaults.itemShape(index, 3)
                ) { Text(option) }
            }
        }
        Text("Downloads", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Default quality", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("Best", "1080p", "720p", "480p").forEach { value ->
                    FilterChip(selected = defaultQuality == value, onClick = { defaultQuality = value; savePreference("default_quality", value) }, label = { Text(value) })
                }
            }
            Text("Simultaneous downloads", color = MaterialTheme.colorScheme.onSurfaceVariant)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(1, 2, 3).forEachIndexed { index, value ->
                    SegmentedButton(
                        selected = maxConcurrentDownloads == value,
                        onClick = {
                            maxConcurrentDownloads = value
                            prefs.edit().putInt("max_concurrent_downloads", value).apply()
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, 3)
                    ) { Text(value.toString()) }
                }
            }
            Text("The queue starts downloads in order and respects this limit. You can change it while downloads are running.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Audio format", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("mp3", "m4a", "opus").forEach { value ->
                    FilterChip(selected = audioFormat == value, onClick = { audioFormat = value; savePreference("audio_format", value) }, label = { Text(value.uppercase()) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("128K", "192K", "320K").forEach { value ->
                    FilterChip(selected = audioBitrate == value, onClick = { audioBitrate = value; savePreference("audio_bitrate", value) }, label = { Text(value) })
                }
            }
            Text("Save to", color = MaterialTheme.colorScheme.onSurfaceVariant)
            DestinationCard("Video downloads", "Video files are saved separately", videoDestination,
                onChoose = { pickingAudio = false; picker.launch(null) },
                onRestore = { DownloadDestination.clear(context, false); videoDestination = "Downloads/VideoDownloader/Video"; message = "Video destination restored." })
            DestinationCard("Audio downloads", "Audio files are saved separately", audioDestination,
                onChoose = { pickingAudio = true; picker.launch(null) },
                onRestore = { DownloadDestination.clear(context, true); audioDestination = "Downloads/VideoDownloader/Audio"; message = "Audio destination restored." })
        }
        Text("Maintenance", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Extractor", style = MaterialTheme.typography.titleMedium)
                Text("yt-dlp is checked and updated when the downloader engine initializes. Use the Home screen to initialize or retry the extractor if a source cannot be inspected.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("VidSave · Download only content you own or have permission to save.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun DestinationCard(
    title: String,
    description: String,
    destination: String,
    onChoose: () -> Unit,
    onRestore: () -> Unit
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.extraLarge
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    modifier = Modifier.size(46.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (title.startsWith("Audio")) Icons.Default.Download else Icons.Default.VideoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("SAVING TO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Text(destination, style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                }
            }
            Button(onClick = onChoose, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                Text("Choose folder")
            }
            TextButton(onClick = onRestore, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Restore default location")
            }
        }
    }
}

@Composable
private fun PageHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(
            modifier = Modifier.padding(top = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        )
    }
}

@Composable
private fun HistoryRow(url: String, status: String) {
    val failed = status.contains("fail", ignoreCase = true) || status.contains("error", ignoreCase = true)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = if (failed) MaterialTheme.colorScheme.error.copy(alpha = 0.13f) else MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (failed) Icons.Default.History else Icons.Default.Download,
                    null,
                    tint = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(status, style = MaterialTheme.typography.titleSmall, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            Text(url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

@Composable
private fun LibraryStep(number: String, title: String, description: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Text(number, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptyState(title: String, description: String) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(58.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.VideoLibrary, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp)) }
            }
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

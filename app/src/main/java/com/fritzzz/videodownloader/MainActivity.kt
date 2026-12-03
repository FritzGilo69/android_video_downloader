package com.fritzzz.videodownloader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf("")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incoming = readIncoming(intent)
        setContent { DownloaderScreen(incoming) { incoming = it } }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        } else if (Build.VERSION.SDK_INT <= 28 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1002)
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incoming = readIncoming(intent)
    }
    private fun readIncoming(i: Intent?): String = when (i?.action) {
        Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { DownloadRules.extractHttpUrl(it) ?: it }.orEmpty()
        Intent.ACTION_VIEW -> i.dataString.orEmpty()
        else -> ""
    }
}

private data class FormatChoice(
    val id: String,
    val label: String,
    val height: Int,
    val hasVideo: Boolean,
    val hasAudio: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloaderScreen(sharedUrl: String, onUrlChange: (String) -> Unit) {
    var url by remember(sharedUrl) { mutableStateOf(sharedUrl) }
    var audio by remember { mutableStateOf(false) }
    var includePlaylist by remember { mutableStateOf(false) }
    var trimStart by remember { mutableStateOf("") }
    var trimEnd by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Paste a link or share one from another app.") }
    var title by remember { mutableStateOf("") }
    var formats by remember { mutableStateOf<List<FormatChoice>>(emptyList()) }
    var selectedFormat by remember { mutableStateOf("") }
    var showFormatPicker by remember { mutableStateOf(false) }
    var detecting by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var history by remember { mutableStateOf(DownloadHistory.latest(context)) }
    val scope = rememberCoroutineScope()
    var destinationLabel by remember {
        mutableStateOf(if (DownloadDestination.get(context) == null) "Downloads/VideoDownloader" else "Custom folder selected")
    }
    val destinationPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                DownloadDestination.set(context, uri)
                destinationLabel = "Custom folder selected"
                status = "Future downloads will be saved in the selected folder."
            }.onFailure {
                status = "Could not keep access to that folder: " + (it.message ?: "permission error")
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Scaffold(topBar = { TopAppBar(title = { Text("Video Downloader") }) }) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Save media from the web", style = MaterialTheme.typography.headlineMedium)
                Text("Share a link to this app or paste it below. Detect the formats actually offered by the source before downloading.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = url, onValueChange = { url = it; onUrlChange(it); formats = emptyList(); selectedFormat = ""; title = "" },
                    modifier = Modifier.fillMaxWidth(), label = { Text("Video or audio URL") },
                    placeholder = { Text("https://…") }, leadingIcon = { Icon(Icons.Default.Link, null) }, minLines = 2
                )
                OutlinedButton(onClick = {
                    clipboard.getText()?.text?.let { val value = DownloadRules.extractHttpUrl(it) ?: it.trim(); url = value; onUrlChange(value); formats = emptyList(); selectedFormat = "" }
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.ContentPaste, null); Spacer(Modifier.width(8.dp)); Text("Paste link")
                }
                Button(
                    enabled = DownloadRules.isHttpUrl(url) && !detecting,
                    onClick = {
                        detecting = true; status = "Inspecting source formats…"
                        scope.launch {
                            try {
                                val info = withContext(Dispatchers.IO) { YoutubeDL.getInstance().getInfo(url.trim()) }
                                title = info.title.orEmpty()
                                formats = info.formats.orEmpty().mapNotNull { f ->
                                    val id = f.formatId ?: return@mapNotNull null
                                    val video = !f.vcodec.isNullOrBlank() && f.vcodec != "none"
                                    val sound = !f.acodec.isNullOrBlank() && f.acodec != "none"
                                    if (!video && !sound) return@mapNotNull null
                                    val size = (if (f.fileSize > 0) f.fileSize else f.fileSizeApproximate).takeIf { it > 0 }?.let { bytes ->
                                        String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)
                                    } ?: "size unknown"
                                    val kind = when { video && sound -> "Video + audio"; video -> "Video only"; else -> "Audio only" }
                                    val resolution = if (f.height > 0) "${f.height}p" else f.formatNote ?: "audio"
                                    val fps = if (f.fps > 0) " · ${f.fps} fps" else ""
                                    val codecs = listOfNotNull(f.ext, f.vcodec?.takeUnless { it == "none" }, f.acodec?.takeUnless { it == "none" }).distinct().joinToString(" / ")
                                    FormatChoice(id, "$resolution · $kind · $codecs$fps · $size", f.height, video, sound)
                                }.distinctBy { it.id }.sortedWith(compareByDescending<FormatChoice> { it.height }.thenByDescending { it.hasAudio })
                                if (formats.isEmpty()) status = "The source returned no selectable formats."
                                else {
                                    selectedFormat = formats.firstOrNull { it.hasVideo && it.hasAudio }?.id ?: formats.first().id
                                    status = "Found ${formats.size} formats."
                                    showFormatPicker = true
                                }
                            } catch (e: Exception) {
                                status = "Could not inspect this link: ${e.message ?: "unsupported source"}"
                            } finally { detecting = false }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (detecting) "Checking formats…" else "Detect available formats") }

                if (title.isNotBlank()) Text(title, style = MaterialTheme.typography.titleMedium)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Download location", style = MaterialTheme.typography.titleMedium)
                        Text(destinationLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { destinationPicker.launch(null) }, modifier = Modifier.weight(1f)) {
                                Text("Choose folder")
                            }
                            TextButton(onClick = {
                                runCatching {
                                    DownloadDestination.get(context)?.let { uri ->
                                        runCatching {
                                            context.contentResolver.releasePersistableUriPermission(
                                                uri,
                                                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                            )
                                        }
                                    }
                                    DownloadDestination.clear(context)
                                    destinationLabel = "Downloads/VideoDownloader"
                                    status = "Default download folder restored."
                                }.onFailure { status = "Could not reset folder access: " + it.message }
                            }) { Text("Default") }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Include playlist", style = MaterialTheme.typography.titleMedium)
                        Text("Download all entries when the link points to a playlist.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = includePlaylist, onCheckedChange = { includePlaylist = it })
                }

                Text("Download type", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = !audio, onClick = {
                        audio = false
                        selectedFormat = formats.firstOrNull { it.hasVideo && it.hasAudio }?.id
                            ?: formats.firstOrNull { it.hasVideo }?.id.orEmpty()
                    }, label = { Text("Video") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = audio, onClick = {
                        audio = true
                        selectedFormat = formats.firstOrNull { !it.hasVideo && it.hasAudio }?.id
                            ?: formats.firstOrNull { it.hasAudio }?.id.orEmpty()
                    }, label = { Text("Audio · MP3") })
                }
                if (formats.isNotEmpty()) {
                    val selected = formats.firstOrNull { it.id == selectedFormat }
                    OutlinedButton(onClick = { showFormatPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (selected == null) "Choose source format" else "Format: ${selected.label}")
                    }
                    Text("Format list is read directly from the source. Some sources provide separate video and audio streams.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("Detect formats to see every resolution, codec, frame rate and estimated size provided by this source.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Text("Trim (optional)", style = MaterialTheme.typography.titleMedium)
                Text("Enter start and end times in whole seconds. Leave both empty for the full media.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = trimStart, onValueChange = { trimStart = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("Start (sec)") }, singleLine = true)
                    OutlinedTextField(value = trimEnd, onValueChange = { trimEnd = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("End (sec)") }, singleLine = true)
                }
                Button(
                    onClick = {
                        val link = url.trim()
                        val start = trimStart.toLongOrNull()
                        val end = trimEnd.toLongOrNull()
                        val invalidTrim = (trimStart.isNotBlank() || trimEnd.isNotBlank()) && (start == null || end == null || start < 0 || end <= start)
                        if (!DownloadRules.isHttpUrl(link)) status = "Enter a valid http or https link."
                        else if (invalidTrim) status = "End time must be greater than start time."
                        else {
                            val i = Intent(context, DownloadService::class.java).apply {
                                putExtra(DownloadService.EXTRA_URL, link)
                                putExtra(DownloadService.EXTRA_AUDIO, audio)
                                putExtra(DownloadService.EXTRA_PLAYLIST, includePlaylist)
                                putExtra(DownloadService.EXTRA_FORMAT_ID, selectedFormat)
                                putExtra(
                                    DownloadService.EXTRA_FORMAT_HAS_AUDIO,
                                    formats.firstOrNull { it.id == selectedFormat }?.hasAudio == true
                                )
                                putExtra(DownloadService.EXTRA_TRIM_START, trimStart)
                                putExtra(DownloadService.EXTRA_TRIM_END, trimEnd)
                            }
                            androidx.core.content.ContextCompat.startForegroundService(context, i)
                            status = "Download started. Check the notification for progress."
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = DownloadRules.isHttpUrl(url)
                ) { Icon(Icons.Default.Download, null); Spacer(Modifier.width(8.dp)); Text("Start download") }

                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Text(status, Modifier.padding(16.dp))
                }
                HorizontalDivider()
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent downloads", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { history = DownloadHistory.latest(context) }) { Text("Refresh") }
                }
                if (history.isEmpty()) {
                    Text("Your download history will appear here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    history.forEach { (historyUrl, historyStatus) ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(historyStatus, style = MaterialTheme.typography.labelLarge)
                                Text(historyUrl, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            }
                        }
                    }
                }
                HorizontalDivider()
                Text("DRM-protected, private or unsupported sources may not be available. Download only content you have permission to save.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (showFormatPicker) {
        AlertDialog(
            onDismissRequest = { showFormatPicker = false },
            title = { Text("Available source formats") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    formats.filter { if (audio) it.hasAudio else it.hasVideo }.forEach { item ->
                        TextButton(onClick = { selectedFormat = item.id; showFormatPicker = false }) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(item.label, color = MaterialTheme.colorScheme.onSurface)
                                Text("Format ID: ${item.id}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFormatPicker = false }) { Text("Close") } }
        )
    }
}

package com.fritzzz.videodownloader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PREFS = "nate_downloader_settings"
private const val PREF_FOLDER = "target_folder_uri"

class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf("")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incoming = readIncoming(intent)
        setContent { NateDownloaderScreen(incoming) { incoming = it } }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        } else if (Build.VERSION.SDK_INT <= 28 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1002)
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); setIntent(intent); incoming = readIncoming(intent)
    }
    private fun readIncoming(i: Intent?): String = when (i?.action) {
        Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { DownloadRules.extractHttpUrl(it) ?: it }.orEmpty()
        Intent.ACTION_VIEW -> i.dataString.orEmpty()
        else -> ""
    }
}

private data class FormatChoice(val id: String, val label: String, val height: Int, val hasVideo: Boolean, val hasAudio: Boolean, val size: String, val container: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NateDownloaderScreen(sharedUrl: String, onUrlChange: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, 0) }
    var url by remember(sharedUrl) { mutableStateOf(sharedUrl) }
    var audio by remember { mutableStateOf(false) }
    var trimStart by remember { mutableStateOf("") }
    var trimEnd by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Ready when you are. Paste a link to get started.") }
    var title by remember { mutableStateOf("") }
    var formats by remember { mutableStateOf<List<FormatChoice>>(emptyList()) }
    var selectedFormat by remember { mutableStateOf("") }
    var showFormats by remember { mutableStateOf(false) }
    var detecting by remember { mutableStateOf(false) }
    var targetFolder by remember { mutableStateOf(prefs.getString(PREF_FOLDER, null)) }
    var history by remember { mutableStateOf(DownloadHistory.latest(context)) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            targetFolder = uri.toString()
            prefs.edit().putString(PREF_FOLDER, targetFolder).apply()
            status = "Download destination updated."
        }
    }
    val colors = darkColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFFB8A1FF),
        onPrimary = androidx.compose.ui.graphics.Color(0xFF211642),
        secondary = androidx.compose.ui.graphics.Color(0xFF8ED9D0),
        background = androidx.compose.ui.graphics.Color(0xFF0D0D14),
        surface = androidx.compose.ui.graphics.Color(0xFF171722),
        surfaceVariant = androidx.compose.ui.graphics.Color(0xFF222231),
        onSurface = androidx.compose.ui.graphics.Color(0xFFF3F0FA),
        onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFB8B4C5)
    )
    MaterialTheme(colorScheme = colors) {
        Scaffold(containerColor = colors.background) { insets ->
            Column(
                Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    BrandMark(Modifier.size(52.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("NATE", style = MaterialTheme.typography.labelMedium, color = colors.secondary, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text("Video Downloader", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { folderPicker.launch(targetFolder?.let(Uri::parse)) }) { Icon(Icons.Default.Settings, "Settings") }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Save what you love.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("Fast, simple downloads from links you share.", color = colors.onSurfaceVariant)
                }
                Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = colors.surface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("VIDEO OR AUDIO LINK", style = MaterialTheme.typography.labelMedium, color = colors.secondary, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        OutlinedTextField(
                            value = url, onValueChange = { url = it; onUrlChange(it); formats = emptyList(); selectedFormat = ""; title = "" },
                            modifier = Modifier.fillMaxWidth(), placeholder = { Text("Paste a video URL…") },
                            leadingIcon = { Icon(Icons.Default.Link, null) }, minLines = 2, shape = RoundedCornerShape(16.dp)
                        )
                        OutlinedButton(onClick = {
                            clipboard.getText()?.text?.let { val value = DownloadRules.extractHttpUrl(it) ?: it.trim(); url = value; onUrlChange(value); formats = emptyList(); selectedFormat = "" }
                        }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Default.ContentPaste, null); Spacer(Modifier.width(8.dp)); Text("Paste from clipboard")
                        }
                        Button(
                            enabled = DownloadRules.isHttpUrl(url) && !detecting,
                            onClick = {
                                detecting = true; status = "Checking source…"
                                scope.launch {
                                    try {
                                        val info = withContext(Dispatchers.IO) { YoutubeDL.getInstance().getInfo(url.trim()) }
                                        title = info.title.orEmpty()
                                        formats = info.formats.orEmpty().mapNotNull { f ->
                                            val id = f.formatId ?: return@mapNotNull null
                                            val video = !f.vcodec.isNullOrBlank() && f.vcodec != "none"
                                            val sound = !f.acodec.isNullOrBlank() && f.acodec != "none"
                                            if (!video && !sound) return@mapNotNull null
                                            val bytes = (if (f.fileSize > 0) f.fileSize else f.fileSizeApproximate).takeIf { it > 0 }
                                            val size = bytes?.let { String.format(java.util.Locale.US, "%.1f MB", it / 1048576.0) } ?: "Size unavailable"
                                            val resolution = if (f.height > 0) "${f.height}p" else f.formatNote ?: "Audio"
                                            val codecs = listOfNotNull(f.ext, f.vcodec?.takeUnless { it == "none" }, f.acodec?.takeUnless { it == "none" }).distinct().joinToString(" · ")
                                            val fps = if (f.fps > 0) " · ${f.fps} fps" else ""
                                            val kind = if (video && sound) "Video + audio" else if (video) "Video only" else "Audio only"
                                            FormatChoice(id, "$resolution · $kind · $codecs$fps", f.height, video, sound, size, f.ext.orEmpty().uppercase())
                                        }.distinctBy { it.id }.sortedWith(compareByDescending<FormatChoice> { it.height }.thenByDescending { it.hasAudio })
                                        if (formats.isEmpty()) status = "No selectable formats were returned by this source."
                                        else {
                                            selectedFormat = formats.firstOrNull { it.hasVideo && it.hasAudio }?.id ?: formats.first().id
                                            status = "Found ${formats.size} available formats."
                                            showFormats = true
                                        }
                                    } catch (e: Exception) { status = "Couldn't inspect this link: ${e.message ?: "unsupported source"}" }
                                    finally { detecting = false }
                                }
                            }, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)
                        ) { Text(if (detecting) "Checking formats…" else "Detect available formats", fontWeight = FontWeight.SemiBold) }
                    }
                }
                if (title.isNotBlank()) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                SectionHeading("DOWNLOAD SETTINGS")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(selected = !audio, onClick = { audio = false; selectedFormat = formats.firstOrNull { it.hasVideo && it.hasAudio }?.id ?: formats.firstOrNull { it.hasVideo }?.id.orEmpty() }, label = { Text("Video") }, leadingIcon = { Icon(Icons.Default.VideoLibrary, null) })
                    FilterChip(selected = audio, onClick = { audio = true; selectedFormat = formats.firstOrNull { !it.hasVideo && it.hasAudio }?.id ?: formats.firstOrNull { it.hasAudio }?.id.orEmpty() }, label = { Text("Audio · MP3") }, leadingIcon = { Icon(Icons.Default.MusicNote, null) })
                }
                if (formats.isNotEmpty()) {
                    val selected = formats.firstOrNull { it.id == selectedFormat }
                    Card(onClick = { showFormats = true }, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant)) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("OUTPUT FORMAT", style = MaterialTheme.typography.labelSmall, color = colors.secondary, fontWeight = FontWeight.Bold)
                                Text(selected?.let { "${it.height.takeIf { h -> h > 0 }?.let { h -> "${h}p" } ?: "Audio"} · ${it.container} · ${it.size}" } ?: "Choose a format", fontWeight = FontWeight.SemiBold)
                                Text("Tap to change", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            Text("Change", color = colors.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else Text("Detect formats to choose the resolution and quality offered by the source.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                SectionHeading("SAVE LOCATION")
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = colors.surface)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Folder, null, tint = colors.secondary, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Target folder", fontWeight = FontWeight.SemiBold)
                            Text(if (targetFolder == null) "Default · Downloads/Nate Video Downloader" else "Custom folder selected", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { folderPicker.launch(targetFolder?.let(Uri::parse)) }) { Text("Choose") }
                    }
                }
                SectionHeading("TRIM CLIP  ·  OPTIONAL")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = trimStart, onValueChange = { trimStart = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("Start · sec") }, singleLine = true, shape = RoundedCornerShape(14.dp))
                    OutlinedTextField(value = trimEnd, onValueChange = { trimEnd = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("End · sec") }, singleLine = true, shape = RoundedCornerShape(14.dp))
                }
                Button(
                    onClick = {
                        val link = url.trim(); val start = trimStart.toLongOrNull(); val end = trimEnd.toLongOrNull()
                        val invalidTrim = (trimStart.isNotBlank() || trimEnd.isNotBlank()) && (start == null || end == null || start < 0 || end <= start)
                        if (!DownloadRules.isHttpUrl(link)) status = "Enter a valid http or https link."
                        else if (invalidTrim) status = "End time must be greater than start time."
                        else {
                            val i = Intent(context, DownloadService::class.java).apply {
                                putExtra(DownloadService.EXTRA_URL, link); putExtra(DownloadService.EXTRA_AUDIO, audio)
                                putExtra(DownloadService.EXTRA_FORMAT_ID, selectedFormat)
                                putExtra(DownloadService.EXTRA_TRIM_START, trimStart); putExtra(DownloadService.EXTRA_TRIM_END, trimEnd)
                                putExtra(DownloadService.EXTRA_TARGET_TREE_URI, targetFolder)
                            }
                            ContextCompat.startForegroundService(context, i)
                            status = "Download added. Track progress in your notifications."
                        }
                    }, enabled = DownloadRules.isHttpUrl(url), modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp)
                ) { Icon(Icons.Default.Download, null); Spacer(Modifier.width(10.dp)); Text("Start download", fontWeight = FontWeight.Bold) }
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant)) {
                    Text(status, Modifier.padding(16.dp), color = colors.onSurfaceVariant)
                }
                SectionHeading("RECENT DOWNLOADS")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Your library", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { history = DownloadHistory.latest(context) }) { Text("Refresh") }
                }
                if (history.isEmpty()) Text("Your completed downloads will appear here.", color = colors.onSurfaceVariant)
                else history.forEach { (historyUrl, historyStatus) ->
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = colors.surface)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text(historyStatus, fontWeight = FontWeight.SemiBold)
                            Text(historyUrl, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                        }
                    }
                }
                Text("Only download content you have permission to save. DRM-protected or unsupported sources may not be available.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 28.dp))
            }
        }
    }
    if (showFormats) {
        ModalBottomSheet(onDismissRequest = { showFormats = false }, containerColor = colors.surface) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text("Choose your quality", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Formats provided by the source", color = colors.onSurfaceVariant)
                Spacer(Modifier.height(14.dp))
                val visible = formats.filter { if (audio) it.hasAudio else it.hasVideo }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp), contentPadding = PaddingValues(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(visible, key = { it.id }) { item ->
                        val chosen = item.id == selectedFormat
                        Card(onClick = { selectedFormat = item.id; showFormats = false }, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = if (chosen) colors.primary.copy(alpha = .16f) else colors.surfaceVariant), border = if (chosen) androidx.compose.foundation.BorderStroke(1.dp, colors.primary) else null) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (item.height > 0) "${item.height}p" else "Audio", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                        if (item.id == formats.firstOrNull { it.hasVideo && it.hasAudio }?.id) {
                                            Spacer(Modifier.width(8.dp)); Surface(color = colors.secondary.copy(alpha = .18f), shape = CircleShape) { Text("RECOMMENDED", Modifier.padding(horizontal = 8.dp, vertical = 3.dp), color = colors.secondary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                                        }
                                    }
                                    Text(item.container + " · " + item.size, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                    Text(if (item.hasVideo && item.hasAudio) "Video + audio" else if (item.hasVideo) "Video stream" else "Audio stream", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                }
                                if (chosen) Icon(Icons.Default.Check, "Selected", tint = colors.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = MaterialTheme.colorScheme.secondary)
}

@Composable
private fun BrandMark(modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(17.dp)).background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary))), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.PlayArrow, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(34.dp))
        Box(Modifier.align(Alignment.BottomEnd).padding(5.dp).size(17.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Download, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
        }
    }
}

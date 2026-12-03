package com.fritzzz.videodownloader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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

class MainActivity : ComponentActivity() {
 private var incoming by mutableStateOf("")
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); incoming = readIncoming(intent); setContent { DownloaderScreen(incoming) { incoming = it } } }
 override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); incoming = readIncoming(intent) }
 private fun readIncoming(i: Intent?): String = when (i?.action) { Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT).orEmpty(); Intent.ACTION_VIEW -> i.dataString.orEmpty(); else -> "" }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloaderScreen(sharedUrl: String, onUrlChange: (String) -> Unit) {
 var url by remember(sharedUrl) { mutableStateOf(sharedUrl) }
 var quality by remember { mutableStateOf("best") }; var audio by remember { mutableStateOf(false) }; var trimStart by remember { mutableStateOf("") }; var trimEnd by remember { mutableStateOf("") }; var status by remember { mutableStateOf("Paste a link or share one from another app.") }
 val clipboard = LocalClipboardManager.current; val context = androidx.compose.ui.platform.LocalContext.current
 MaterialTheme(colorScheme = darkColorScheme()) {
  Scaffold(topBar = { TopAppBar(title = { Text("Video Downloader") }) }) { padding ->
   Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Text("Save media from the web", style = MaterialTheme.typography.headlineMedium)
    Text("Share a link to this app or paste it below. Choose a format, then download.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(value = url, onValueChange = { url = it; onUrlChange(it) }, modifier = Modifier.fillMaxWidth(), label = { Text("Video or audio URL") }, placeholder = { Text("https://…") }, leadingIcon = { Icon(Icons.Default.Link, null) }, minLines = 2)
    OutlinedButton(onClick = { clipboard.getText()?.text?.let { url = it; onUrlChange(it) } }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.ContentPaste, null); Spacer(Modifier.width(8.dp)); Text("Paste link") }
    Text("Download type", style = MaterialTheme.typography.titleMedium)
    Row(verticalAlignment = Alignment.CenterVertically) { FilterChip(selected = !audio, onClick = { audio = false }, label = { Text("Video") }); Spacer(Modifier.width(8.dp)); FilterChip(selected = audio, onClick = { audio = true }, label = { Text("Audio · MP3") }) }
    if (!audio) {
     Text("Maximum quality", style = MaterialTheme.typography.titleMedium)
     val options = listOf("Best" to "best", "4K" to "2160", "1440p" to "1440", "1080p" to "1080", "720p" to "720", "480p" to "480", "360p" to "360")
     options.chunked(2).forEach { group -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { group.forEach { (label, value) -> FilterChip(selected = quality == value, onClick = { quality = value }, label = { Text(label) }) } } }
     Text("The chosen resolution is a maximum cap; the source must offer it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Text("Trim (optional)", style = MaterialTheme.typography.titleMedium)
    Text("Enter start and end times in whole seconds. Leave both empty to download the full media.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
     OutlinedTextField(value = trimStart, onValueChange = { trimStart = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("Start (sec)") }, singleLine = true)
     OutlinedTextField(value = trimEnd, onValueChange = { trimEnd = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("End (sec)") }, singleLine = true)
    }
    Button(onClick = {
     val link = url.trim()
     if (!link.startsWith("https://") && !link.startsWith("http://")) status = "Enter a valid http or https link."
     else { val i = Intent(context, DownloadService::class.java).apply { putExtra(DownloadService.EXTRA_URL, link); putExtra(DownloadService.EXTRA_QUALITY, quality); putExtra(DownloadService.EXTRA_AUDIO, audio) }; androidx.core.content.ContextCompat.startForegroundService(context, i); status = "Download started. Check the notification for progress." }
    }, modifier = Modifier.fillMaxWidth(), enabled = url.startsWith("http://") || url.startsWith("https://")) { Icon(Icons.Default.Download, null); Spacer(Modifier.width(8.dp)); Text("Start download") }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) { Text(status, Modifier.padding(16.dp)) }
    HorizontalDivider()
    Text("DRM-protected, private or unsupported sources may not be available. Download only content you have permission to save.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
 }
}

package com.fritzzz.videodownloader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    private val viewModel: DownloadViewModel by viewModels()

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private val storagePermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            viewModel.applyIncoming(readIncoming(intent))
        }
        setContent {
            VideoDownloaderTheme {
                DownloaderScreen(viewModel)
            }
        }
        requestNeededPermissions()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.applyIncoming(readIncoming(intent))
    }

    private fun readIncoming(intent: Intent?): String = when (intent?.action) {
        Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            ?.let { DownloadRules.extractHttpUrl(it) ?: it }
            .orEmpty()

        Intent.ACTION_VIEW -> intent.dataString.orEmpty()
        else -> ""
    }

    private fun requestNeededPermissions() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (Build.VERSION.SDK_INT <= 28 &&
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
}

@Composable
private fun VideoDownloaderTheme(content: @Composable () -> Unit) {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloaderScreen(viewModel: DownloadViewModel) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engineReady = state.engine is EngineState.Ready

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.app_name)) })
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                stringResource(R.string.hero_title),
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                stringResource(R.string.hero_subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = state.url,
                onValueChange = viewModel::onUrlChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.url_label)) },
                placeholder = { Text(stringResource(R.string.url_placeholder)) },
                leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                minLines = 2
            )

            OutlinedButton(
                onClick = {
                    scope.launch {
                        val text = clipboard.getText()?.text.orEmpty()
                        val value = DownloadRules.extractHttpUrl(text) ?: text.trim()
                        viewModel.onUrlChange(value)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.ContentPaste, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.paste_link))
            }

            EngineStatus(state.engine, onRetry = viewModel::retryEngine)

            Button(
                enabled = DownloadRules.isHttpUrl(state.url) && !state.detecting && engineReady,
                onClick = viewModel::detectFormats,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    stringResource(
                        if (state.detecting) R.string.checking_formats
                        else R.string.detect_formats
                    )
                )
            }

            if (state.title.isNotBlank()) {
                Text(state.title, style = MaterialTheme.typography.titleMedium)
            }

            Text(
                stringResource(R.string.download_type),
                style = MaterialTheme.typography.titleMedium
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = !state.audio,
                    onClick = { viewModel.setAudio(false) },
                    label = { Text(stringResource(R.string.video)) }
                )
                Spacer(Modifier.width(8.dp))
                FilterChip(
                    selected = state.audio,
                    onClick = { viewModel.setAudio(true) },
                    label = { Text(stringResource(R.string.audio_mp3)) }
                )
            }

            if (state.formats.isNotEmpty()) {
                val selected = state.formats.firstOrNull { it.id == state.selectedFormatId }
                OutlinedButton(
                    onClick = { viewModel.setShowFormatPicker(true) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (selected == null) stringResource(R.string.choose_source_format)
                        else stringResource(
                            R.string.format_prefix,
                            viewModel.labelFor(selected)
                        )
                    )
                }
                Text(
                    stringResource(R.string.formats_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    stringResource(R.string.formats_empty_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                stringResource(R.string.trim_title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.trim_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = state.trimStart,
                    onValueChange = viewModel::setTrimStart,
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(R.string.trim_start_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedTextField(
                    value = state.trimEnd,
                    onValueChange = viewModel::setTrimEnd,
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(R.string.trim_end_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }

            Button(
                onClick = { viewModel.startDownload(context) },
                modifier = Modifier.fillMaxWidth(),
                enabled = DownloadRules.isHttpUrl(state.url) &&
                    state.engine !is EngineState.Failed
            ) {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.start_download))
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Text(
                    state.status,
                    Modifier.padding(16.dp)
                )
            }

            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.recent_downloads),
                    style = MaterialTheme.typography.titleMedium
                )
                Row {
                    TextButton(onClick = viewModel::refreshHistory) {
                        Text(stringResource(R.string.refresh))
                    }
                    if (state.history.isNotEmpty()) {
                        TextButton(onClick = viewModel::clearHistory) {
                            Text(stringResource(R.string.clear))
                        }
                    }
                }
            }
            if (state.history.isEmpty()) {
                Text(
                    stringResource(R.string.history_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                state.history.forEach { entry ->
                    HistoryCard(entry)
                }
            }

            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.ytdlp_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        state.ytDlpVersion,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.updatingYtDlp) {
                    CircularProgressIndicator(
                        Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    TextButton(onClick = viewModel::updateYtDlp) {
                        Text(stringResource(R.string.ytdlp_update))
                    }
                }
            }

            Text(
                stringResource(R.string.limits),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (state.showFormatPicker) {
        AlertDialog(
            onDismissRequest = { viewModel.setShowFormatPicker(false) },
            title = { Text(stringResource(R.string.dialog_formats_title)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    val visible = state.formats.filter {
                        if (state.audio) it.hasAudio else it.hasVideo
                    }
                    items(visible, key = { it.id }) { item ->
                        TextButton(
                            onClick = { viewModel.selectFormat(item.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(
                                    viewModel.labelFor(item),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    stringResource(R.string.format_id, item.id),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.setShowFormatPicker(false) }) {
                    Text(stringResource(R.string.dialog_close))
                }
            }
        )
    }
}

@Composable
private fun EngineStatus(state: EngineState, onRetry: () -> Unit) {
    when (state) {
        EngineState.Idle, EngineState.Initializing -> {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.engine_preparing))
                }
            }
        }

        is EngineState.Failed -> {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(
                        stringResource(R.string.engine_failed, state.message),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    TextButton(onClick = onRetry) {
                        Text(stringResource(R.string.engine_retry))
                    }
                }
            }
        }

        EngineState.Ready -> Unit
    }
}

@Composable
private fun HistoryCard(entry: HistoryEntry) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(entry.status, style = MaterialTheme.typography.labelLarge)
            Text(
                entry.url,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2
            )
            if (entry.timeMillis > 0) {
                Text(
                    formatTimestamp(entry.timeMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatTimestamp(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(millis))

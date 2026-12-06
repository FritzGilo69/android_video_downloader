package com.fritzzz.videodownloader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val REPOSITORY_URL =
    "https://github.com/FritzGilo69/android_video_downloader"
private const val PRIVACY_URL = "$REPOSITORY_URL/blob/main/PRIVACY.md"
private const val NOTICES_URL = "$REPOSITORY_URL/blob/main/THIRD_PARTY_NOTICES.md"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    themeMode: ThemeMode,
    defaultAudio: Boolean,
    defaultQuality: DefaultQuality,
    autoDetect: Boolean,
    maxConcurrentDownloads: Int,
    downloadParts: Int,
    maxSpeedKbps: Int,
    smartDownload: Boolean,
    videoDestination: String,
    audioDestination: String,
    fileDestination: String,
    engine: EngineState,
    ytDlpVersion: String,
    updatingYtDlp: Boolean,
    engineUpdateAvailable: Boolean,
    engineUpdateStatus: String,
    historyLimit: Int,
    historyCount: Int,
    activeHistoryCount: Int,
    versionName: String,
    onThemeMode: (ThemeMode) -> Unit,
    onDefaultAudio: (Boolean) -> Unit,
    onDefaultQuality: (DefaultQuality) -> Unit,
    onAutoDetect: (Boolean) -> Unit,
    onMaxConcurrentDownloads: (Int) -> Unit,
    onDownloadParts: (Int) -> Unit,
    onMaxSpeedKbps: (Int) -> Unit,
    onSmartDownload: (Boolean) -> Unit,
    onHistoryLimit: (Int) -> Unit,
    onChooseVideoFolder: () -> Unit,
    onChooseAudioFolder: () -> Unit,
    onChooseFileFolder: () -> Unit,
    onResetVideoFolder: () -> Unit,
    onResetAudioFolder: () -> Unit,
    onResetFileFolder: () -> Unit,
    onClearHistory: () -> Unit,
    onUpdateEngine: () -> Unit,
    onOpenAbout: () -> Unit,
    onBack: () -> Unit
) {
    var showClearDialog by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            stringResource(R.string.settings_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            stringResource(R.string.settings_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = 8.dp,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    SettingsSectionLabel(stringResource(R.string.section_appearance))
                }
                item {
                    ThemeCard(current = themeMode, onSelect = onThemeMode)
                }

                item {
                    Spacer(Modifier.size(4.dp))
                    SettingsSectionLabel(stringResource(R.string.section_downloads))
                }
                item {
                    DownloadsCard(
                        defaultAudio = defaultAudio,
                        defaultQuality = defaultQuality,
                        autoDetect = autoDetect,
                        maxConcurrentDownloads = maxConcurrentDownloads,
                        downloadParts = downloadParts,
                        maxSpeedKbps = maxSpeedKbps,
                        smartDownload = smartDownload,
                        onDefaultAudio = onDefaultAudio,
                        onDefaultQuality = onDefaultQuality,
                        onAutoDetect = onAutoDetect,
                        onMaxConcurrentDownloads = onMaxConcurrentDownloads,
                        onDownloadParts = onDownloadParts,
                        onMaxSpeedKbps = onMaxSpeedKbps,
                        onSmartDownload = onSmartDownload
                    )
                }

                item {
                    Spacer(Modifier.size(4.dp))
                    SettingsSectionLabel(stringResource(R.string.section_storage))
                }
                item {
                    StorageCard(
                        videoDestination = videoDestination,
                        audioDestination = audioDestination,
                        fileDestination = fileDestination,
                        onChooseVideoFolder = onChooseVideoFolder,
                        onChooseAudioFolder = onChooseAudioFolder,
                        onChooseFileFolder = onChooseFileFolder,
                        onResetVideoFolder = onResetVideoFolder,
                        onResetAudioFolder = onResetAudioFolder,
                        onResetFileFolder = onResetFileFolder
                    )
                }

                item {
                    Spacer(Modifier.size(4.dp))
                    SettingsSectionLabel(stringResource(R.string.section_engine))
                }
                item {
                    EngineSettingsCard(
                        engine = engine,
                        ytDlpVersion = ytDlpVersion,
                        updating = updatingYtDlp,
                        updateAvailable = engineUpdateAvailable,
                        updateStatus = engineUpdateStatus,
                        onUpdate = onUpdateEngine
                    )
                }

                item {
                    Spacer(Modifier.size(4.dp))
                    SettingsSectionLabel(stringResource(R.string.section_data))
                }
                item {
                    DataSettingsCard(
                        historyCount = historyCount,
                        activeHistoryCount = activeHistoryCount,
                        historyLimit = historyLimit,
                        onHistoryLimit = onHistoryLimit,
                        onClear = { showClearDialog = true }
                    )
                }

                item {
                    Spacer(Modifier.size(4.dp))
                    SettingsSectionLabel(stringResource(R.string.section_about))
                }
                item {
                    AboutSettingsCard(
                        versionName = versionName,
                        onOpenAbout = onOpenAbout
                    )
                }

                item {
                    Text(
                        stringResource(R.string.settings_footer),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.history_clear_title)) },
            text = { Text(stringResource(R.string.history_clear_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearHistory()
                    }
                ) {
                    Text(stringResource(R.string.clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutScreen(
    versionName: String,
    onBack: () -> Unit
) {
    val uriHandler = LocalUriHandler.current

    Scaffold(
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.about_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                Modifier
                    .fillMaxHeight()
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = 8.dp,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    AboutHeader(versionName = versionName)
                }

                item {
                    Spacer(Modifier.size(4.dp))
                    SettingsSectionLabel(stringResource(R.string.section_privacy))
                }
                item {
                    SettingsCard {
                        Text(
                            stringResource(R.string.privacy_summary),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                item {
                    Spacer(Modifier.size(4.dp))
                    SettingsSectionLabel(stringResource(R.string.section_on_device))
                }
                item {
                    SettingsCard {
                        BulletRow(stringResource(R.string.data_history))
                        BulletRow(stringResource(R.string.data_downloads))
                        BulletRow(stringResource(R.string.data_temp))
                        BulletRow(stringResource(R.string.data_settings))
                        BulletRow(stringResource(R.string.data_backup))
                    }
                }

                item {
                    Spacer(Modifier.size(4.dp))
                    SettingsSectionLabel(stringResource(R.string.section_components))
                }
                item {
                    SettingsCard {
                        ComponentRow(stringResource(R.string.component_youtubedl))
                        SettingsDivider()
                        ComponentRow(stringResource(R.string.component_ytdlp))
                        SettingsDivider()
                        ComponentRow(stringResource(R.string.component_ffmpeg))
                        SettingsDivider()
                        ComponentRow(stringResource(R.string.component_python))
                        SettingsDivider()
                        ComponentRow(stringResource(R.string.component_quickjs))
                        SettingsDivider()
                        ComponentRow(stringResource(R.string.component_androidx))
                        SettingsDivider()
                        Text(
                            stringResource(R.string.licenses_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                item {
                    Spacer(Modifier.size(4.dp))
                    SettingsSectionLabel(stringResource(R.string.section_links))
                }
                item {
                    SettingsCard {
                        LinkRow(
                            label = stringResource(R.string.privacy_policy),
                            onClick = { uriHandler.openUri(PRIVACY_URL) }
                        )
                        SettingsDivider(start = 12.dp)
                        LinkRow(
                            label = stringResource(R.string.third_party_notices),
                            onClick = { uriHandler.openUri(NOTICES_URL) }
                        )
                        SettingsDivider(start = 12.dp)
                        LinkRow(
                            label = stringResource(R.string.source_code),
                            onClick = { uriHandler.openUri(REPOSITORY_URL) }
                        )
                    }
                }

                item {
                    Text(
                        stringResource(R.string.about_footer),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeCard(
    current: ThemeMode,
    onSelect: (ThemeMode) -> Unit
) {
    SettingsCard {
        ThemeMode.entries.forEachIndexed { index, mode ->
            if (index > 0) SettingsDivider(start = 50.dp)
            val selected = mode == current
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(mode) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    themeIcon(mode),
                    contentDescription = null,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        themeLabel(mode),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        themeDescription(mode),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                RadioButton(
                    selected = selected,
                    onClick = { onSelect(mode) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadsCard(
    defaultAudio: Boolean,
    defaultQuality: DefaultQuality,
    autoDetect: Boolean,
    maxConcurrentDownloads: Int,
    downloadParts: Int,
    maxSpeedKbps: Int,
    smartDownload: Boolean,
    onDefaultAudio: (Boolean) -> Unit,
    onDefaultQuality: (DefaultQuality) -> Unit,
    onAutoDetect: (Boolean) -> Unit,
    onMaxConcurrentDownloads: (Int) -> Unit,
    onDownloadParts: (Int) -> Unit,
    onMaxSpeedKbps: (Int) -> Unit,
    onSmartDownload: (Boolean) -> Unit
) {
    SettingsCard {
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column {
                Text(
                    stringResource(R.string.default_output),
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    stringResource(R.string.default_output_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !defaultAudio,
                    onClick = { onDefaultAudio(false) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {
                        Icon(
                            Icons.Default.Movie,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = {
                        Text(
                            stringResource(R.string.video),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                )
                SegmentedButton(
                    selected = defaultAudio,
                    onClick = { onDefaultAudio(true) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        Icon(
                            Icons.Default.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = {
                        Text(
                            stringResource(R.string.audio_mp3),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                )
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.default_quality),
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    stringResource(R.string.default_quality_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                DefaultQuality.entries.forEach { quality ->
                    val selected = quality == defaultQuality
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onDefaultQuality(quality) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onDefaultQuality(quality) }
                        )
                        Text(
                            qualityLabel(quality),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.auto_detect),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        stringResource(R.string.auto_detect_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = autoDetect,
                    onCheckedChange = onAutoDetect
                )
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
            QueueSettingsBlock(
                maxConcurrentDownloads = maxConcurrentDownloads,
                downloadParts = downloadParts,
                maxSpeedKbps = maxSpeedKbps,
                smartDownload = smartDownload,
                onMaxConcurrentDownloads = onMaxConcurrentDownloads,
                onDownloadParts = onDownloadParts,
                onMaxSpeedKbps = onMaxSpeedKbps,
                onSmartDownload = onSmartDownload
            )
        }
    }
}

@Composable
private fun QueueSettingsBlock(
    maxConcurrentDownloads: Int,
    downloadParts: Int,
    maxSpeedKbps: Int,
    smartDownload: Boolean,
    onMaxConcurrentDownloads: (Int) -> Unit,
    onDownloadParts: (Int) -> Unit,
    onMaxSpeedKbps: (Int) -> Unit,
    onSmartDownload: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.queue_settings_title),
            style = MaterialTheme.typography.labelLarge
        )
        Text(
            stringResource(R.string.queue_settings_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            stringResource(R.string.queue_concurrent_title),
            style = MaterialTheme.typography.labelMedium
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            AppSettings.MAX_CONCURRENT_DOWNLOAD_OPTIONS.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = maxConcurrentDownloads == option,
                    onClick = { onMaxConcurrentDownloads(option) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = AppSettings.MAX_CONCURRENT_DOWNLOAD_OPTIONS.size
                    ),
                    label = { Text(option.toString()) }
                )
            }
        }
        Text(
            stringResource(R.string.queue_parts_title),
            style = MaterialTheme.typography.labelMedium
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            AppSettings.DOWNLOAD_PART_OPTIONS.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = downloadParts == option,
                    onClick = { onDownloadParts(option) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = AppSettings.DOWNLOAD_PART_OPTIONS.size
                    ),
                    label = { Text(option.toString()) }
                )
            }
        }
        Text(
            stringResource(R.string.queue_speed_title),
            style = MaterialTheme.typography.labelMedium
        )
        AppSettings.MAX_SPEED_OPTIONS_KBPS.forEach { option ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onMaxSpeedKbps(option) }
                    .padding(vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = maxSpeedKbps == option,
                    onClick = { onMaxSpeedKbps(option) }
                )
                Text(
                    if (option == 0) stringResource(R.string.queue_speed_unlimited)
                    else stringResource(R.string.queue_speed_value, option),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.queue_smart_title),
                    style = MaterialTheme.typography.labelMedium
                )
                Text(
                    stringResource(R.string.queue_smart_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = smartDownload, onCheckedChange = onSmartDownload)
        }
    }
}

@Composable
private fun StorageCard(
    videoDestination: String,
    audioDestination: String,
    fileDestination: String,
    onChooseVideoFolder: () -> Unit,
    onChooseAudioFolder: () -> Unit,
    onChooseFileFolder: () -> Unit,
    onResetVideoFolder: () -> Unit,
    onResetAudioFolder: () -> Unit,
    onResetFileFolder: () -> Unit
) {
    val defaultFolder = stringResource(R.string.save_location_value)
    SettingsCard {
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DestinationRow(
                title = stringResource(R.string.video_save_location),
                destination = videoDestination,
                isCustom = videoDestination != defaultFolder,
                onChoose = onChooseVideoFolder,
                onReset = onResetVideoFolder
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
            DestinationRow(
                title = stringResource(R.string.audio_save_location),
                destination = audioDestination,
                isCustom = audioDestination != defaultFolder,
                onChoose = onChooseAudioFolder,
                onReset = onResetAudioFolder
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
            DestinationRow(
                title = stringResource(R.string.file_save_location),
                destination = fileDestination,
                isCustom = fileDestination != defaultFolder,
                onChoose = onChooseFileFolder,
                onReset = onResetFileFolder
            )
            Text(
                stringResource(R.string.save_location_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DestinationRow(
    title: String,
    destination: String,
    isCustom: Boolean,
    onChoose: () -> Unit,
    onReset: () -> Unit
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            Icons.Default.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(
                destination,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row {
                OutlinedButton(
                    onClick = onChoose,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Text(
                        stringResource(R.string.change_folder),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                if (isCustom) {
                    TextButton(
                        onClick = onReset,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(
                            stringResource(R.string.reset_folder),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineSettingsCard(
    engine: EngineState,
    ytDlpVersion: String,
    updating: Boolean,
    updateAvailable: Boolean,
    updateStatus: String,
    onUpdate: () -> Unit
) {
    val status = when (engine) {
        EngineState.Ready -> if (updateAvailable) {
            stringResource(R.string.engine_update_available_short)
        } else {
            stringResource(R.string.engine_ready)
        }
        is EngineState.Failed -> stringResource(R.string.engine_unavailable)
        else -> stringResource(R.string.engine_starting)
    }
    val statusColor = when (engine) {
        EngineState.Ready -> if (updateAvailable) {
            MaterialTheme.colorScheme.primary
        } else {
            Color(0xFF43A047)
        }
        is EngineState.Failed -> MaterialTheme.colorScheme.error
        else -> Color(0xFFFFA000)
    }

    SettingsCard {
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.ytdlp_title),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "$status · " + stringResource(
                                R.string.engine_chip,
                                ytDlpVersion
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TextButton(onClick = onUpdate, enabled = !updating) {
                    if (updating) {
                        CircularProgressIndicator(
                            Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(
                            when {
                                updating -> R.string.engine_update_in_progress
                                updateAvailable -> R.string.engine_update_now
                                else -> R.string.engine_check_update
                            }
                        ),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Text(
                stringResource(R.string.engine_update_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (updateStatus.isNotBlank()) {
                Text(
                    updateStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (updateAvailable) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun DataSettingsCard(
    historyCount: Int,
    activeHistoryCount: Int,
    historyLimit: Int,
    onHistoryLimit: (Int) -> Unit,
    onClear: () -> Unit
) {
    SettingsCard {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.history_entries),
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    pluralStringResource(
                        R.plurals.history_entry_count,
                        historyCount,
                        historyCount
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = onClear,
                enabled = historyCount > 0 && activeHistoryCount == 0
            ) {
                Text(stringResource(R.string.clear_history_short))
            }
        }
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 0.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                stringResource(R.string.history_limit_title),
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                stringResource(R.string.history_limit_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AppSettings.HISTORY_LIMIT_OPTIONS.forEach { limit ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onHistoryLimit(limit) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = historyLimit == limit,
                        onClick = { onHistoryLimit(limit) }
                    )
                    Text(
                        stringResource(R.string.history_limit_value, limit),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Text(
                stringResource(R.string.history_clear_settings_only),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            if (activeHistoryCount > 0) {
                Text(
                    stringResource(R.string.history_clear_active),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun AboutSettingsCard(
    versionName: String,
    onOpenAbout: () -> Unit
) {
    SettingsCard {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenAbout)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.about_privacy_licenses),
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    stringResource(R.string.about_privacy_licenses_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        SettingsDivider(start = 44.dp)
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.version_label),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f)
            )
            Text(
                versionName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AboutHeader(versionName: String) {
    SettingsCard {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    stringResource(R.string.version_label) + " " + versionName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    stringResource(R.string.about_tagline),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BulletRow(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun ComponentRow(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

@Composable
private fun LinkRow(
    label: String,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        content = content
    )
}

@Composable
private fun SettingsDivider(start: Dp = 0.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = start),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

private fun themeIcon(mode: ThemeMode): ImageVector = when (mode) {
    ThemeMode.System -> Icons.Default.BrightnessAuto
    ThemeMode.Light -> Icons.Default.LightMode
    ThemeMode.Dark -> Icons.Default.DarkMode
}

@Composable
private fun themeLabel(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.System -> R.string.theme_system
        ThemeMode.Light -> R.string.theme_light
        ThemeMode.Dark -> R.string.theme_dark
    }
)

@Composable
private fun themeDescription(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.System -> R.string.theme_system_desc
        ThemeMode.Light -> R.string.theme_light_desc
        ThemeMode.Dark -> R.string.theme_dark_desc
    }
)

@Composable
private fun qualityLabel(quality: DefaultQuality): String = stringResource(
    when (quality) {
        DefaultQuality.BestAvailable -> R.string.quality_best
        DefaultQuality.UpTo1080 -> R.string.quality_1080
        DefaultQuality.UpTo720 -> R.string.quality_720
        DefaultQuality.UpTo480 -> R.string.quality_480
        DefaultQuality.UpTo360 -> R.string.quality_360
    }
)

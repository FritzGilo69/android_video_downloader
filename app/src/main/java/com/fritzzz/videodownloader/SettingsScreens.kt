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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInNew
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
    autoDetect: Boolean,
    engine: EngineState,
    ytDlpVersion: String,
    updatingYtDlp: Boolean,
    historyCount: Int,
    versionName: String,
    onThemeMode: (ThemeMode) -> Unit,
    onDefaultAudio: (Boolean) -> Unit,
    onAutoDetect: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onUpdateEngine: () -> Unit,
    onOpenAbout: () -> Unit,
    onBack: () -> Unit
) {
    var showClearDialog by remember { mutableStateOf(false) }

    Scaffold(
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
                        autoDetect = autoDetect,
                        onDefaultAudio = onDefaultAudio,
                        onAutoDetect = onAutoDetect
                    )
                }

                item {
                    Spacer(Modifier.size(4.dp))
                    SettingsSectionLabel(stringResource(R.string.section_storage))
                }
                item {
                    StorageCard()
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
    autoDetect: Boolean,
    onDefaultAudio: (Boolean) -> Unit,
    onAutoDetect: (Boolean) -> Unit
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
        }
    }
}

@Composable
private fun StorageCard() {
    SettingsCard {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.save_location),
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    stringResource(R.string.save_location_value),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    stringResource(R.string.save_location_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EngineSettingsCard(
    engine: EngineState,
    ytDlpVersion: String,
    updating: Boolean,
    onUpdate: () -> Unit
) {
    val status = when (engine) {
        EngineState.Ready -> stringResource(R.string.engine_ready)
        is EngineState.Failed -> stringResource(R.string.engine_unavailable)
        else -> stringResource(R.string.engine_starting)
    }
    val statusColor = when (engine) {
        EngineState.Ready -> Color(0xFF43A047)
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
                            if (updating) R.string.engine_update_in_progress
                            else R.string.engine_check_update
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
        }
    }
}

@Composable
private fun DataSettingsCard(
    historyCount: Int,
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
            TextButton(onClick = onClear, enabled = historyCount > 0) {
                Text(
                    stringResource(R.string.clear_history_short),
                    style = MaterialTheme.typography.labelMedium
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
                Icons.Default.KeyboardArrowRight,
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
            Icons.Default.OpenInNew,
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

package com.fritzzz.videodownloader

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import java.net.URI
import java.text.DateFormat
import java.util.Date
import java.util.Locale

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
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Keep the three-button navigation bar from painting a bright contrast
            // scrim over the app surface.
            window.isNavigationBarContrastEnforced = false
        }
        if (savedInstanceState == null) {
            handleIncoming(readIncoming(intent))
        }
        setContent {
            DownloaderApp(viewModel)
        }
        requestNeededPermissions()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncoming(readIncoming(intent))
    }

    private fun handleIncoming(value: String) {
        if (value.isBlank()) return
        viewModel.applyIncoming(value)
        if (AppSettings.autoDetect.value) {
            // A shared link is an explicit intent to download, so inspect it
            // immediately but leave the format sheet closed for a calmer entry.
            viewModel.detectFormats(openPicker = false)
        }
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
private fun VideoDownloaderTheme(
    dark: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = compactTypography(),
        content = content
    )
}

@Composable
private fun DownloaderApp(viewModel: DownloadViewModel) {
    val systemDark = isSystemInDarkTheme()
    val themeMode by AppSettings.themeMode.collectAsStateWithLifecycle()
    val defaultAudio by AppSettings.defaultAudio.collectAsStateWithLifecycle()
    val autoDetect by AppSettings.autoDetect.collectAsStateWithLifecycle()
    val dark = when (themeMode) {
        ThemeMode.System -> systemDark
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

    VideoDownloaderTheme(dark = dark) {
        AppSystemBars(dark = dark)

        val state by viewModel.ui.collectAsStateWithLifecycle()
        val screen by viewModel.screen.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val versionName = remember(context) { packageVersion(context) }

        BackHandler(enabled = screen != AppScreen.Home) {
            viewModel.navigateBack()
        }

        when (screen) {
            AppScreen.Home -> DownloaderScreen(
                state = state,
                viewModel = viewModel,
                onOpenSettings = { viewModel.navigateTo(AppScreen.Settings) }
            )

            AppScreen.Settings -> SettingsScreen(
                themeMode = themeMode,
                defaultAudio = defaultAudio,
                autoDetect = autoDetect,
                engine = state.engine,
                ytDlpVersion = state.ytDlpVersion,
                updatingYtDlp = state.updatingYtDlp,
                historyCount = state.history.size,
                versionName = versionName,
                onThemeMode = AppSettings::setThemeMode,
                onDefaultAudio = AppSettings::setDefaultAudio,
                onAutoDetect = AppSettings::setAutoDetect,
                onClearHistory = viewModel::clearHistory,
                onUpdateEngine = viewModel::updateYtDlp,
                onOpenAbout = { viewModel.navigateTo(AppScreen.About) },
                onBack = viewModel::navigateBack
            )

            AppScreen.About -> AboutScreen(
                versionName = versionName,
                onBack = viewModel::navigateBack
            )
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun AppSystemBars(dark: Boolean) {
    val view = LocalView.current
    val activity = LocalContext.current.findActivity()
    SideEffect {
        val window = activity?.window ?: return@SideEffect
        window.navigationBarColor = (if (dark) "#0F1216" else "#F7F9FC").toColorInt()
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightNavigationBars = !dark
        controller.isAppearanceLightStatusBars = !dark
    }
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun packageVersion(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
}.getOrNull().orEmpty()

/**
 * A deliberate slate/blue palette keeps the utility consistent across devices
 * instead of inheriting muddy tones from the user's wallpaper.
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFF1B5FD9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF0A2C66),
    secondary = Color(0xFF50606F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4E4F6),
    onSecondaryContainer = Color(0xFF111F2B),
    tertiary = Color(0xFF00696E),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF7F9FC),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFE1E6EE),
    onSurfaceVariant = Color(0xFF5A6472),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF1F4F8),
    surfaceContainerHighest = Color(0xFFE8EDF4),
    outline = Color(0xFF8A94A3),
    outlineVariant = Color(0xFFD3DAE4),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA9C4FF),
    onPrimary = Color(0xFF002E6A),
    primaryContainer = Color(0xFF1B3E76),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFFB8C8DA),
    onSecondary = Color(0xFF22313F),
    secondaryContainer = Color(0xFF2A3C4C),
    onSecondaryContainer = Color(0xFFD4E4F6),
    tertiary = Color(0xFF82D5DA),
    onTertiary = Color(0xFF003739),
    background = Color(0xFF0F1216),
    onBackground = Color(0xFFE3E6EB),
    surface = Color(0xFF0F1216),
    onSurface = Color(0xFFE3E6EB),
    surfaceVariant = Color(0xFF2A313A),
    onSurfaceVariant = Color(0xFFAAB4C2),
    surfaceContainerLow = Color(0xFF161A20),
    surfaceContainer = Color(0xFF161A20),
    surfaceContainerHigh = Color(0xFF1D232B),
    surfaceContainerHighest = Color(0xFF252C35),
    outline = Color(0xFF7A8492),
    outlineVariant = Color(0xFF2C333C),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

/**
 * The stock Material type scale is generous for a data-heavy utility screen.
 * Shrinking the scale lets more source details fit without losing hierarchy.
 */
private fun compactTypography(): Typography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.5.sp,
        lineHeight = 16.sp
    ),
    bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontSize = 12.5.sp, lineHeight = 18.sp),
    bodySmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.4.sp
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloaderScreen(
    state: DownloaderUiState,
    viewModel: DownloadViewModel,
    onOpenSettings: () -> Unit
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engineReady = state.engine is EngineState.Ready
    var trimExpanded by remember {
        mutableStateOf(state.trimStart.isNotBlank() || state.trimEnd.isNotBlank())
    }
    var showClearDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                stringResource(R.string.about_privacy),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = stringResource(R.string.settings_open),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                )
                if (state.engine is EngineState.Idle ||
                    state.engine is EngineState.Initializing
                ) {
                    LinearProgressIndicator(
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                }
            }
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                (state.engine as? EngineState.Failed)?.let { failure ->
                    item {
                        EngineFailureBanner(
                            message = failure.message,
                            onRetry = viewModel::retryEngine
                        )
                    }
                }

                item {
                    NewDownloadCard(
                        state = state,
                        engineReady = engineReady,
                        trimExpanded = trimExpanded,
                        onToggleTrim = { trimExpanded = !trimExpanded },
                        onUrlChange = viewModel::onUrlChange,
                        onPaste = {
                            scope.launch {
                                val text = clipboard.getText()?.text.orEmpty()
                                val value = DownloadRules.extractHttpUrl(text) ?: text.trim()
                                viewModel.onUrlChange(value)
                            }
                        },
                        onDetect = { viewModel.detectFormats() },
                        onSetAudio = viewModel::setAudio,
                        onOpenPicker = { viewModel.setShowFormatPicker(true) },
                        onTrimStart = viewModel::setTrimStart,
                        onTrimEnd = viewModel::setTrimEnd,
                        onResetTrim = {
                            viewModel.setTrimStart("")
                            viewModel.setTrimEnd("")
                        },
                        onDownload = { viewModel.startDownload(context) }
                    )
                }

                item {
                    StatusLine(status = state.status, busy = state.detecting)
                }

                item {
                    HistorySection(
                        history = state.history,
                        onRequestClear = { showClearDialog = true }
                    )
                }

                item {
                    EngineFooter(
                        state = state,
                        onUpdate = viewModel::updateYtDlp
                    )
                }
            }
        }
    }

    if (state.showFormatPicker) {
        FormatPickerSheet(
            state = state,
            onDismiss = { viewModel.setShowFormatPicker(false) },
            onSelect = viewModel::selectFormat
        )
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
                        viewModel.clearHistory()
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
private fun NewDownloadCard(
    state: DownloaderUiState,
    engineReady: Boolean,
    trimExpanded: Boolean,
    onToggleTrim: () -> Unit,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onDetect: () -> Unit,
    onSetAudio: (Boolean) -> Unit,
    onOpenPicker: () -> Unit,
    onTrimStart: (String) -> Unit,
    onTrimEnd: (String) -> Unit,
    onResetTrim: () -> Unit,
    onDownload: () -> Unit
) {
    val selected = state.formats.firstOrNull { it.id == state.selectedFormatId }
    val trimSummary = if (state.trimStart.isNotBlank() && state.trimEnd.isNotBlank()) {
        stringResource(R.string.trim_summary, state.trimStart, state.trimEnd)
    } else {
        stringResource(R.string.trim_full)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionLabel(stringResource(R.string.source_section))

            OutlinedTextField(
                value = state.url,
                onValueChange = onUrlChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        stringResource(R.string.url_placeholder),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Link,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (state.url.isNotBlank()) {
                        IconButton(onClick = { onUrlChange("") }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.clear_link),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                textStyle = MaterialTheme.typography.bodyMedium,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onPaste,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(
                        Icons.Default.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.paste_short),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Button(
                    onClick = onDetect,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp),
                    enabled = DownloadRules.isHttpUrl(state.url) &&
                        !state.detecting &&
                        engineReady,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    if (state.detecting) {
                        CircularProgressIndicator(
                            Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(
                            if (state.detecting) R.string.detecting_short
                            else R.string.detect_formats_short
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (state.title.isNotBlank() || state.formats.isNotEmpty()) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(34.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Movie,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            state.title.ifBlank { hostOf(state.url) },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = mediaMetaLine(state)
                        if (meta.isNotBlank()) {
                            Text(
                                meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            SectionLabel(stringResource(R.string.output_section))

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !state.audio,
                    onClick = { onSetAudio(false) },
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
                    selected = state.audio,
                    onClick = { onSetAudio(true) },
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

            FormatSummaryRow(
                state = state,
                selected = selected,
                onOpenPicker = onOpenPicker
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleTrim)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.ContentCut,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.trim_title),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        trimSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        if (trimExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(
                            if (trimExpanded) R.string.collapse_section
                            else R.string.expand_section
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                AnimatedVisibility(trimExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.trim_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = state.trimStart,
                                onValueChange = onTrimStart,
                                modifier = Modifier.weight(1f),
                                label = {
                                    Text(stringResource(R.string.trim_start_label))
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(9.dp),
                                textStyle = MaterialTheme.typography.bodyMedium,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number
                                )
                            )
                            OutlinedTextField(
                                value = state.trimEnd,
                                onValueChange = onTrimEnd,
                                modifier = Modifier.weight(1f),
                                label = {
                                    Text(stringResource(R.string.trim_end_label))
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(9.dp),
                                textStyle = MaterialTheme.typography.bodyMedium,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number
                                )
                            )
                        }
                        if (state.trimStart.isNotBlank() || state.trimEnd.isNotBlank()) {
                            TextButton(
                                onClick = onResetTrim,
                                contentPadding = PaddingValues(
                                    horizontal = 6.dp,
                                    vertical = 0.dp
                                )
                            ) {
                                Text(
                                    stringResource(R.string.trim_reset),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onDownload,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                enabled = DownloadRules.isHttpUrl(state.url) &&
                    state.engine !is EngineState.Failed &&
                    !state.detecting,
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Icon(
                    Icons.Default.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.start_download),
                    style = MaterialTheme.typography.titleSmall
                )
                if (selected != null) {
                    Spacer(Modifier.weight(1f))
                    Text(
                        formatShortLabel(selected),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FormatSummaryRow(
    state: DownloaderUiState,
    selected: FormatChoice?,
    onOpenPicker: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val pickable = state.formats.isNotEmpty()

    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .then(
                if (pickable) Modifier.clickable(onClick = onOpenPicker)
                else Modifier
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when {
            state.detecting -> CircularProgressIndicator(
                Modifier.size(20.dp),
                strokeWidth = 2.dp
            )

            selected != null -> FormatBadge(selected)

            else -> Icon(
                Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    selected != null -> formatHeadline(selected)
                    state.detecting -> stringResource(R.string.checking_formats)
                    else -> stringResource(R.string.best_available)
                },
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                when {
                    selected != null -> "${formatKind(selected)} · ${formatDetail(selected)}"
                    state.detecting -> stringResource(R.string.status_inspecting)
                    else -> stringResource(R.string.best_available_hint)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (pickable) {
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(R.string.format_change),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Icon(
                Icons.Default.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun FormatBadge(format: FormatChoice) {
    Surface(
        modifier = Modifier.size(width = 54.dp, height = 34.dp),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                formatBadgeText(format),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StatusLine(status: String, busy: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (busy) {
            CircularProgressIndicator(
                Modifier.size(12.dp),
                strokeWidth = 1.5.dp
            )
        } else {
            Icon(
                Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            status,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HistorySection(
    history: List<HistoryEntry>,
    onRequestClear: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.recent_downloads),
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.weight(1f))
            if (history.isNotEmpty()) {
                TextButton(
                    onClick = onRequestClear,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Icon(
                        Icons.Default.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.clear_history_short),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        if (history.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            stringResource(R.string.history_empty_title),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            stringResource(R.string.history_empty_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column {
                    history.forEachIndexed { index, entry ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 29.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                        HistoryRow(entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(entry: HistoryEntry) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(historyStatusColor(entry.status))
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    historyStatusLabel(entry.status),
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(Modifier.weight(1f))
                if (entry.timeMillis > 0) {
                    Text(
                        formatTimestamp(entry.timeMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                compactUrl(entry.url),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EngineFooter(
    state: DownloaderUiState,
    onUpdate: () -> Unit
) {
    val engineLabel = when (state.engine) {
        EngineState.Ready -> stringResource(R.string.engine_ready)
        is EngineState.Failed -> stringResource(R.string.engine_unavailable)
        else -> stringResource(R.string.engine_starting)
    }
    val engineColor = when (state.engine) {
        EngineState.Ready -> Color(0xFF43A047)
        is EngineState.Failed -> MaterialTheme.colorScheme.error
        else -> Color(0xFFFFA000)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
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
                                .background(engineColor)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "$engineLabel · " + stringResource(
                                R.string.engine_chip,
                                state.ytDlpVersion
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (state.updatingYtDlp) {
                    CircularProgressIndicator(
                        Modifier
                            .padding(end = 8.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    TextButton(onClick = onUpdate) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            stringResource(R.string.update_now),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
            Text(
                stringResource(R.string.limits),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EngineFailureBanner(message: String, onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        ),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
        )
    ) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.engine_failed, message),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            TextButton(onClick = onRetry) {
                Text(
                    stringResource(R.string.engine_retry),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormatPickerSheet(
    state: DownloaderUiState,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val visible = remember(state.formats, state.audio) {
        state.formats
            .filter { if (state.audio) it.hasAudio else it.hasVideo }
            .sortedWith(
                if (state.audio) {
                    compareByDescending<FormatChoice> { it.bitrateKbps }
                        .thenByDescending { it.sizeBytes }
                } else {
                    compareByDescending<FormatChoice> { it.height }
                        .thenByDescending { it.fps }
                        .thenByDescending { it.sizeBytes }
                }
            )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Text(
                stringResource(R.string.dialog_formats_title),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                stringResource(R.string.dialog_formats_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            if (visible.isEmpty()) {
                Text(
                    stringResource(R.string.status_no_formats),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(visible, key = { it.id }) { format ->
                        FormatOptionRow(
                            format = format,
                            selected = format.id == state.selectedFormatId,
                            onClick = { onSelect(format.id) }
                        )
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.dialog_close))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun FormatOptionRow(
    format: FormatChoice,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val background = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
    } else {
        Color.Transparent
    }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .then(
                if (selected) {
                    Modifier.border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                        shape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(width = 46.dp, height = 40.dp),
            shape = RoundedCornerShape(8.dp),
            color = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    formatBadgeText(format),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    formatKind(format),
                    style = MaterialTheme.typography.labelLarge
                )
                if (selected) {
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                formatDetail(format) + " · " + stringResource(R.string.format_id, format.id),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun mediaMetaLine(state: DownloaderUiState): String {
    val parts = mutableListOf<String>()
    if (state.durationSeconds > 0) {
        parts += formatDuration(state.durationSeconds)
    }
    if (state.formats.isNotEmpty()) {
        parts += pluralStringResource(
            R.plurals.formats_available,
            state.formats.size,
            state.formats.size
        )
    }
    hostOf(state.url).takeIf { it.isNotBlank() }?.let { parts += it }
    return parts.joinToString(" · ")
}

@Composable
private fun formatHeadline(format: FormatChoice): String {
    return when {
        format.height > 0 -> buildString {
            append(format.height).append('p')
            if (format.fps > 0) append(" · ").append(format.fps).append(" fps")
        }

        !format.hasVideo -> format.extension?.uppercase(Locale.US)
            ?: stringResource(R.string.format_badge_audio)

        else -> format.note ?: stringResource(R.string.format_unknown)
    }
}

@Composable
private fun formatKind(format: FormatChoice): String = stringResource(
    when {
        format.hasVideo && format.hasAudio -> R.string.format_video_audio
        format.hasVideo -> R.string.format_video_only
        else -> R.string.format_audio_only
    }
)

@Composable
private fun formatDetail(format: FormatChoice): String {
    val parts = mutableListOf<String>()
    format.extension?.takeIf { it.isNotBlank() }?.let {
        parts += it.uppercase(Locale.US)
    }
    if (format.hasVideo) format.videoCodec?.let { parts += it }
    if (format.hasAudio) format.audioCodec?.let { parts += it }
    if (format.fps > 0) parts += "${format.fps} fps"
    if (format.bitrateKbps > 0) {
        parts += stringResource(R.string.format_bitrate, format.bitrateKbps)
    }
    formatSize(format.sizeBytes)?.let { parts += it }
    if (parts.isEmpty()) {
        parts += stringResource(R.string.format_size_unknown)
    }
    return parts.joinToString(" · ")
}

@Composable
private fun formatBadgeText(format: FormatChoice): String = when {
    format.height > 0 -> "${format.height}p"
    !format.hasVideo -> format.extension?.uppercase(Locale.US)
        ?: stringResource(R.string.format_badge_audio)

    else -> stringResource(R.string.format_unknown)
}

@Composable
private fun formatShortLabel(format: FormatChoice): String = when {
    format.height > 0 -> "${format.height}p"
    !format.hasVideo -> format.extension?.uppercase(Locale.US)
        ?: stringResource(R.string.format_badge_audio)

    else -> format.id
}

@Composable
private fun historyStatusLabel(status: String): String = when {
    status.startsWith("Completed") -> stringResource(R.string.history_status_completed)
    status.startsWith("Failed") -> stringResource(R.string.history_status_failed)
    status.startsWith("Cancelled") -> stringResource(R.string.history_status_cancelled)
    status.startsWith("Downloading") -> stringResource(R.string.history_status_downloading)
    status.startsWith("Interrupted") -> stringResource(R.string.history_status_interrupted)
    else -> status.take(32)
}

@Composable
private fun historyStatusColor(status: String): Color = when {
    status.startsWith("Completed") -> Color(0xFF43A047)
    status.startsWith("Failed") -> MaterialTheme.colorScheme.error
    status.startsWith("Downloading") -> MaterialTheme.colorScheme.primary
    status.startsWith("Interrupted") -> Color(0xFFFFA000)
    else -> MaterialTheme.colorScheme.outline
}

private fun formatSize(bytes: Long): String? {
    if (bytes <= 0) return null
    val kilobytes = bytes / 1024.0
    return when {
        kilobytes >= 1024 * 1024 -> String.format(
            Locale.US,
            "%.2f GB",
            kilobytes / (1024 * 1024)
        )

        kilobytes >= 1024 -> String.format(Locale.US, "%.1f MB", kilobytes / 1024)
        else -> String.format(Locale.US, "%.0f KB", kilobytes)
    }
}

private fun formatDuration(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remaining = seconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, remaining)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, remaining)
    }
}

private fun hostOf(url: String): String =
    runCatching { URI(url.trim()).host?.removePrefix("www.") }
        .getOrNull()
        .orEmpty()

private fun compactUrl(url: String): String = runCatching {
    val uri = URI(url)
    val host = uri.host?.removePrefix("www.") ?: url
    val path = uri.path.orEmpty().trimEnd('/')
    val shown = if (path.length > 28) path.take(27) + "…" else path
    host + shown
}.getOrDefault(url)

private fun formatTimestamp(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(millis))

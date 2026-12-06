package com.fritzzz.videodownloader

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.media.MediaPlayer
import android.provider.MediaStore
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Typography
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.toColorInt
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlin.math.roundToLong
import java.net.URI
import java.text.SimpleDateFormat
import java.text.DateFormat
import java.util.Date
import java.util.Calendar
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
    val defaultQuality by AppSettings.defaultQuality.collectAsStateWithLifecycle()
    val autoDetect by AppSettings.autoDetect.collectAsStateWithLifecycle()
    val maxConcurrentDownloads by AppSettings.maxConcurrentDownloads.collectAsStateWithLifecycle()
    val downloadParts by AppSettings.downloadParts.collectAsStateWithLifecycle()
    val maxSpeedKbps by AppSettings.maxSpeedKbps.collectAsStateWithLifecycle()
    val smartDownload by AppSettings.smartDownload.collectAsStateWithLifecycle()
    val videoDestinationUri by AppSettings.videoDestinationUri.collectAsStateWithLifecycle()
    val audioDestinationUri by AppSettings.audioDestinationUri.collectAsStateWithLifecycle()
    val fileDestinationUri by AppSettings.fileDestinationUri.collectAsStateWithLifecycle()
    val historyLimit by AppSettings.historyLimit.collectAsStateWithLifecycle()
    val dark = when (themeMode) {
        ThemeMode.System -> systemDark
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

    VideoDownloaderTheme(dark = dark) {
        AppSystemBars(dark = dark)

        val state by viewModel.ui.collectAsStateWithLifecycle()
        val searchState by viewModel.search.collectAsStateWithLifecycle()
        val screen by viewModel.screen.collectAsStateWithLifecycle()
        val context = LocalContext.current
        @Suppress("DEPRECATION")
        val clipboard = LocalClipboardManager.current
        val versionName = remember(context) { packageVersion(context) }
        val lifecycleOwner = LocalLifecycleOwner.current
        LaunchedEffect(lifecycleOwner) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    viewModel.refreshHistory()
                    delay(1500L)
                }
            }
        }
        var pickingDestination by remember { mutableStateOf<DestinationKind?>(null) }
        val destinationPicker = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocumentTree()
        ) { uri ->
            val kind = pickingDestination
            pickingDestination = null
            if (uri != null && kind != null) {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, flags)
                    val previous = AppSettings.destinationUri(kind)
                    if (previous.isNotBlank() && previous != uri.toString()) {
                        runCatching {
                            context.contentResolver.releasePersistableUriPermission(
                                Uri.parse(previous),
                                flags
                            )
                        }
                    }
                    AppSettings.setDestinationUri(kind, uri.toString())
                }.onFailure {
                    Toast.makeText(
                        context,
                        R.string.folder_picker_error,
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        BackHandler(enabled = screen != AppScreen.Home) {
            viewModel.navigateBack()
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (screen != AppScreen.About) {
                    AppNavigation(
                        screen = screen,
                        historyCount = state.activeHistoryCount,
                        settingsUpdateAvailable = state.ytDlpUpdateAvailable,
                        onSelect = viewModel::navigateTo
                    )
                }
            }
        ) { padding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
            ) {
                when (screen) {
                    AppScreen.Home -> DownloaderScreen(
                        state = state,
                        viewModel = viewModel,
                        onOpenSettings = { viewModel.navigateTo(AppScreen.Settings) },
                        onOpenDownloads = { viewModel.navigateTo(AppScreen.Downloads) }
                    )

                    AppScreen.Search -> SearchScreen(
                        state = searchState,
                        onQueryChange = viewModel::setSearchQuery,
                        onFilterChange = viewModel::setSearchFilter,
                        onSearch = viewModel::searchInternet,
                        onPreview = viewModel::useSearchResult,
                        onDownload = viewModel::downloadSearchResult
                    )

                    AppScreen.Downloads -> DownloadsScreen(
                        history = state.history,
                        onRefresh = viewModel::refreshHistory,
                        onPause = { viewModel.pauseDownload(context, it.id) },
                        onResume = { viewModel.resumeDownload(context, it) },
                        onRedownload = viewModel::redownload,
                        onDelete = { viewModel.deleteDownload(context, it) },
                        onShare = { shareDownloadedFile(context, it) },
                        onCopyLink = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(it.sourceUrl)) },
                        onOpen = { openDownloadedFile(context, it) },
                        onShowInExplorer = { showDownloadedInExplorer(context, it) }
                    )

                    AppScreen.Settings -> SettingsScreen(
                        themeMode = themeMode,
                        defaultAudio = defaultAudio,
                        defaultQuality = defaultQuality,
                        autoDetect = autoDetect,
                        maxConcurrentDownloads = maxConcurrentDownloads,
                        downloadParts = downloadParts,
                        maxSpeedKbps = maxSpeedKbps,
                        smartDownload = smartDownload,
                        videoDestination = videoDestinationUri
                            .takeIf { it.isNotBlank() }
                            ?.let(::folderLabel)
                            ?: stringResource(R.string.save_location_value),
                        audioDestination = audioDestinationUri
                            .takeIf { it.isNotBlank() }
                            ?.let(::folderLabel)
                            ?: stringResource(R.string.save_location_value),
                        fileDestination = fileDestinationUri
                            .takeIf { it.isNotBlank() }
                            ?.let(::folderLabel)
                            ?: stringResource(R.string.save_location_value),
                        engine = state.engine,
                        ytDlpVersion = state.ytDlpVersion,
                        updatingYtDlp = state.updatingYtDlp,
                        engineUpdateAvailable = state.ytDlpUpdateAvailable,
                        engineUpdateStatus = state.ytDlpUpdateStatus,
                        historyLimit = historyLimit,
                        historyCount = state.history.size,
                        activeHistoryCount = state.activeHistoryCount,
                        versionName = versionName,
                        onThemeMode = AppSettings::setThemeMode,
                        onDefaultAudio = AppSettings::setDefaultAudio,
                        onDefaultQuality = AppSettings::setDefaultQuality,
                        onAutoDetect = AppSettings::setAutoDetect,
                        onMaxConcurrentDownloads = AppSettings::setMaxConcurrentDownloads,
                        onDownloadParts = AppSettings::setDownloadParts,
                        onMaxSpeedKbps = AppSettings::setMaxSpeedKbps,
                        onSmartDownload = AppSettings::setSmartDownload,
                        onHistoryLimit = {
                            AppSettings.setHistoryLimit(it)
                            viewModel.refreshHistory()
                        },
                        onChooseVideoFolder = {
                            pickingDestination = DestinationKind.Video
                            destinationPicker.launch(
                                videoDestinationUri.takeIf { it.isNotBlank() }?.let(Uri::parse)
                            )
                        },
                        onChooseAudioFolder = {
                            pickingDestination = DestinationKind.Audio
                            destinationPicker.launch(
                                audioDestinationUri.takeIf { it.isNotBlank() }?.let(Uri::parse)
                            )
                        },
                        onChooseFileFolder = {
                            pickingDestination = DestinationKind.File
                            destinationPicker.launch(
                                fileDestinationUri.takeIf { it.isNotBlank() }?.let(Uri::parse)
                            )
                        },
                        onResetVideoFolder = {
                            clearDestination(context, DestinationKind.Video)
                        },
                        onResetAudioFolder = {
                            clearDestination(context, DestinationKind.Audio)
                        },
                        onResetFileFolder = {
                            clearDestination(context, DestinationKind.File)
                        },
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
    }
}

@Composable
private fun AppNavigation(
    screen: AppScreen,
    historyCount: Int,
    settingsUpdateAvailable: Boolean,
    onSelect: (AppScreen) -> Unit
) {
    NavigationBar {
        NavigationBarItem(
            selected = screen == AppScreen.Home,
            onClick = { onSelect(AppScreen.Home) },
            icon = { Icon(Icons.Default.Home, contentDescription = null) },
            label = { Text(stringResource(R.string.tab_home)) }
        )
        NavigationBarItem(
            selected = screen == AppScreen.Downloads,
            onClick = { onSelect(AppScreen.Downloads) },
            icon = {
                if (historyCount > 0) {
                    androidx.compose.material3.BadgedBox(
                        badge = { Badge { Text(historyCount.coerceAtMost(99).toString()) } }
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                    }
                } else {
                    Icon(Icons.Default.Download, contentDescription = null)
                }
            },
            label = { Text(stringResource(R.string.tab_downloads)) }
        )
        NavigationBarItem(
            selected = screen == AppScreen.Search,
            onClick = { onSelect(AppScreen.Search) },
            icon = { Icon(Icons.Default.Search, contentDescription = null) },
            label = { Text(stringResource(R.string.tab_search)) }
        )
        NavigationBarItem(
            selected = screen == AppScreen.Settings,
            onClick = { onSelect(AppScreen.Settings) },
            icon = {
                if (settingsUpdateAvailable) {
                    androidx.compose.material3.BadgedBox(
                        badge = { Badge { Text("!") } }
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null)
                    }
                } else {
                    Icon(Icons.Default.Settings, contentDescription = null)
                }
            },
            label = { Text(stringResource(R.string.tab_settings)) }
        )
    }
}

@Suppress("DEPRECATION")
@Composable
private fun AppSystemBars(dark: Boolean) {
    val view = LocalView.current
    val activity = LocalContext.current.findActivity()
    SideEffect {
        val window = activity?.window ?: return@SideEffect
        window.navigationBarColor = (if (dark) "#0B0E14" else "#F6F8FC").toColorInt()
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

private fun folderLabel(uri: String): String = Uri.decode(
    Uri.parse(uri).lastPathSegment.orEmpty()
).substringAfter(':').trim('/').ifBlank { "Selected folder" }

private fun clearDestination(context: Context, kind: DestinationKind) {
    val current = AppSettings.destinationUri(kind)
    if (current.isNotBlank()) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(current), flags)
        }
    }
    AppSettings.clearDestination(kind)
}

private fun openDownloadedFile(context: Context, entry: HistoryEntry) {
    val uri = when {
        entry.outputUri.isNotBlank() -> Uri.parse(entry.outputUri)
        entry.outputPath.isNotBlank() -> runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                java.io.File(entry.outputPath)
            )
        }.getOrNull()
        else -> null
    } ?: return
    val mime = MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(entry.fileName.substringAfterLast('.', ""))
        ?: "application/octet-stream"
    val explorerUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        uri.scheme == "content"
    ) {
        runCatching { MediaStore.getDocumentUri(context, uri) }.getOrNull() ?: uri
    } else {
        uri
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(explorerUri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(intent) }
        .onFailure {
            Toast.makeText(context, R.string.no_file_app, Toast.LENGTH_SHORT).show()
        }
}

private fun showDownloadedInExplorer(context: Context, entry: HistoryEntry) {
    val uri = when {
        entry.outputUri.isNotBlank() -> Uri.parse(entry.outputUri)
        entry.outputPath.isNotBlank() -> runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                java.io.File(entry.outputPath)
            )
        }.getOrNull()
        else -> null
    } ?: return
    val mime = MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(entry.fileName.substringAfterLast('.', ""))
        ?: "application/octet-stream"
    val explorerUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        uri.scheme == "content"
    ) {
        runCatching { MediaStore.getDocumentUri(context, uri) }.getOrNull() ?: uri
    } else {
        uri
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(explorerUri, mime)
        putExtra(Intent.EXTRA_TITLE, entry.fileName)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(intent) }
        .onFailure {
            val fallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = mime
                    putExtra(DocumentsContract.EXTRA_INITIAL_URI, explorerUri)
                    putExtra(Intent.EXTRA_TITLE, entry.fileName)
                }
            } else if (entry.destinationUri.isNotBlank()) {
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(
                        Uri.parse(entry.destinationUri),
                        "vnd.android.document/directory"
                    )
                }
            } else {
                null
            }
            if (fallback != null) {
                runCatching { context.startActivity(fallback) }
                    .onFailure {
                        Toast.makeText(context, R.string.no_file_app, Toast.LENGTH_SHORT).show()
                    }
            } else {
                Toast.makeText(context, R.string.no_file_app, Toast.LENGTH_SHORT).show()
            }
        }
}

private fun shareDownloadedFile(context: Context, entry: HistoryEntry) {
    val uri = when {
        entry.outputUri.isNotBlank() -> Uri.parse(entry.outputUri)
        entry.outputPath.isNotBlank() -> runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                java.io.File(entry.outputPath)
            )
        }.getOrNull()
        else -> null
    } ?: return
    val mime = MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(entry.fileName.substringAfterLast('.', ""))
        ?: "application/octet-stream"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, entry.fileName)) }
        .onFailure {
            Toast.makeText(context, R.string.no_file_app, Toast.LENGTH_SHORT).show()
        }
}

/**
 * A deliberate slate/blue palette keeps the utility consistent across devices
 * instead of inheriting muddy tones from the user's wallpaper.
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF0A2463),
    secondary = Color(0xFF475569),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF1E293B),
    tertiary = Color(0xFF0F766E),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F8FC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF6F8FC),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF1F5F9),
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF062030),
    primaryContainer = Color(0xFF13334C),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = Color(0xFF818CF8),
    onSecondary = Color(0xFF131636),
    secondaryContainer = Color(0xFF23294D),
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF052E1E),
    background = Color(0xFF0B0E14),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF0B0E14),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1F2737),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLow = Color(0xFF131823),
    surfaceContainer = Color(0xFF161C29),
    surfaceContainerHigh = Color(0xFF1C2333),
    surfaceContainerHighest = Color(0xFF242D40),
    outline = Color(0xFF475569),
    outlineVariant = Color(0xFF273247),
    error = Color(0xFFF43F5E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF4C1120),
    onErrorContainer = Color(0xFFFFD6DD)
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
        fontSize = 18.sp,
        lineHeight = 23.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 17.sp
    ),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 13.5.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloaderScreen(
    state: DownloaderUiState,
    viewModel: DownloadViewModel,
    onOpenSettings: () -> Unit,
    onOpenDownloads: () -> Unit
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val detected = state.detectedMode != null
    var trimExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(state.url) {
        trimExpanded = false
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.secondary
                                            )
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Download,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Column {
                                Text(
                                    stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val dotColor = when (state.engine) {
                                        EngineState.Ready -> Color(0xFF22C55E)
                                        is EngineState.Failed -> MaterialTheme.colorScheme.error
                                        else -> Color(0xFFF59E0B)
                                    }
                                    val engineText = when (state.engine) {
                                        EngineState.Ready -> stringResource(R.string.engine_ready)
                                        is EngineState.Failed -> stringResource(R.string.engine_unavailable)
                                        else -> stringResource(R.string.engine_starting)
                                    }
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Text(
                                        "$engineText · ${stringResource(R.string.about_privacy)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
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
                (state.engine as? EngineState.Failed)?.let { failed ->
                    item {
                        EngineFailureBanner(
                            message = failed.message,
                            onRetry = viewModel::retryEngine
                        )
                    }
                }

                state.history.firstOrNull { DownloadStatuses.isActive(it.status) }?.let { entry ->
                    item {
                        DownloadActivityCard(
                            entry = entry,
                            onOpenDownloads = onOpenDownloads,
                            onPause = { viewModel.pauseDownload(context, entry.id) },
                            onResume = { viewModel.resumeDownload(context, entry) },
                            onCancel = {
                                val cancelIntent = Intent(context, DownloadService::class.java)
                                    .setAction(DownloadService.ACTION_CANCEL_CURRENT)
                                    .putExtra(DownloadService.EXTRA_DOWNLOAD_ID, entry.id)
                                context.startService(cancelIntent)
                            }
                        )
                    }
                }

                item {
                    NewDownloadCard(
                        state = state,
                        detected = detected,
                        trimExpanded = trimExpanded,
                        onToggleTrim = {
                            if (!trimExpanded) viewModel.ensureTrimDefaults()
                            trimExpanded = !trimExpanded
                        },
                        onUrlChange = viewModel::onUrlChange,
                        onFileNameChange = viewModel::setFileName,
                        onPaste = {
                            scope.launch {
                                val text = clipboard.getText()?.text.orEmpty()
                                val value = DownloadRules.extractHttpUrl(text) ?: text.trim()
                                viewModel.onUrlChange(value)
                            }
                        },
                        onDetect = { viewModel.detectFormats() },
                        onStopDetect = viewModel::cancelDetection,
                        onSetAudio = viewModel::setAudio,
                        onSetFileMode = viewModel::setFileMode,
                        onSetQualityLimit = viewModel::setQualityLimit,
                        onOpenPicker = { viewModel.setShowFormatPicker(true) },
                        onTrimStart = viewModel::setTrimStart,
                        onTrimEnd = viewModel::setTrimEnd,
                        onExactCut = viewModel::setExactCut,
                        onResetTrim = {
                            viewModel.setTrimStart("")
                            viewModel.setTrimEnd("")
                        },
                        onDownload = { viewModel.startDownload(context) }
                    )
                }

                if (state.detecting ||
                    (state.url.isNotBlank() && (
                        state.status.startsWith("Could") ||
                            state.status.startsWith("Enter") ||
                            state.status.startsWith("Trim") ||
                            state.status.startsWith("Not enough") ||
                            state.status.startsWith("Format inspection")
                        ))
                ) {
                    item { StatusLine(status = state.status, busy = state.detecting) }
                }

                if (state.history.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(Modifier.padding(vertical = 8.dp)) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        stringResource(R.string.recent_downloads),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Spacer(Modifier.weight(1f))
                                    TextButton(
                                        onClick = onOpenDownloads,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Text(
                                            stringResource(R.string.home_view_all),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                                state.history.take(3).forEachIndexed { index, entry ->
                                    if (index > 0) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                        )
                                    }
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable(onClick = onOpenDownloads)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(historyStatusColor(entry.status))
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                entry.fileName.ifBlank { compactUrl(entry.url) },
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                historyStatusLabel(entry.status),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (entry.outputUri.isNotBlank() || entry.outputPath.isNotBlank()) {
                                            IconButton(
                                                onClick = { openDownloadedFile(context, entry) },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.PlayArrow,
                                                    contentDescription = stringResource(R.string.play_download),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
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

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewDownloadCard(
    state: DownloaderUiState,
    detected: Boolean,
    trimExpanded: Boolean,
    onToggleTrim: () -> Unit,
    onUrlChange: (String) -> Unit,
    onFileNameChange: (String) -> Unit,
    onPaste: () -> Unit,
    onDetect: () -> Unit,
    onStopDetect: () -> Unit,
    onSetAudio: (Boolean) -> Unit,
    onSetFileMode: (Boolean) -> Unit,
    onSetQualityLimit: (DefaultQuality) -> Unit,
    onOpenPicker: () -> Unit,
    onTrimStart: (String) -> Unit,
    onTrimEnd: (String) -> Unit,
    onExactCut: (Boolean) -> Unit,
    onResetTrim: () -> Unit,
    onDownload: () -> Unit
) {
    val selected = state.formats.firstOrNull { it.id == state.selectedFormatId }
    val urlValid = DownloadRules.isHttpUrl(state.url)
    val parsedTrim = remember(state.trimStart, state.trimEnd) {
        runCatching { DownloadRules.parseTrimRange(state.trimStart, state.trimEnd) }
    }
    val trimSummary = parsedTrim.getOrNull()?.let { range ->
        "${DownloadRules.formatSeconds(range.startSeconds)} – ${DownloadRules.formatSeconds(range.endSeconds)}"
    } ?: stringResource(R.string.trim_full)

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
            OutlinedTextField(
                value = state.url,
                onValueChange = onUrlChange,
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(
                        stringResource(R.string.source_link_label),
                        style = MaterialTheme.typography.bodySmall
                    )
                },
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
                    onClick = if (state.detecting) onStopDetect else onDetect,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp),
                    enabled = urlValid || state.detecting,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    if (state.detecting) {
                        CircularProgressIndicator(
                            Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.stop_detect),
                            style = MaterialTheme.typography.labelLarge
                        )
                    } else {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.detect_formats_short),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            AnimatedVisibility(visible = detected) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DetectionPreviewCard(state = state)
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                }
            }

            if (state.detectedMode == DownloadMode.File) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Description, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.file_detected),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            } else {
                SectionLabel(stringResource(R.string.output_section))
            }

            if (state.detectedMode != DownloadMode.File) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !state.audio && !state.fileMode,
                    onClick = { onSetAudio(false) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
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
                    selected = state.audio && !state.fileMode,
                    onClick = { onSetAudio(true) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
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
                SegmentedButton(
                    selected = state.fileMode,
                    onClick = { onSetFileMode(true) },
                    shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                    icon = {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = {
                        Text(
                            stringResource(R.string.file_download),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                )
            }

            OutlinedTextField(
                value = state.fileName,
                onValueChange = onFileNameChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.filename_label)) },
                supportingText = {
                    Text(
                        stringResource(
                            if (state.fileMode) R.string.filename_file_hint
                            else R.string.filename_media_hint
                        ),
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                textStyle = MaterialTheme.typography.bodyMedium
            )

            if (state.availableBytes > 0L) {
                Text(
                    storageEstimateLabel(state),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.estimatedBytes > 0L &&
                        state.availableBytes < state.estimatedBytes
                    ) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            if (!state.fileMode) FormatSummaryRow(
                state = state,
                defaultQuality = state.qualityLimit,
                selected = selected,
                onOpenPicker = onOpenPicker
            )

            if (!state.fileMode && !state.audio) {
                QualityLimitRow(
                    quality = state.qualityLimit,
                    onSelect = onSetQualityLimit
                )
            }

            if (!state.fileMode) HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            if (!state.fileMode) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        if (state.durationSeconds > 1L) {
                            val parsedStartSec = (DownloadRules.parseTimeToSeconds(state.trimStart) ?: 0L)
                                .coerceIn(0L, state.durationSeconds - 1L)
                            val parsedEndSec = (DownloadRules.parseTimeToSeconds(state.trimEnd) ?: state.durationSeconds)
                                .coerceIn(parsedStartSec + 1L, state.durationSeconds)
                            TrimFlagSeekBar(
                                durationSeconds = state.durationSeconds,
                                startSeconds = parsedStartSec,
                                endSeconds = parsedEndSec,
                                onStartChange = onTrimStart,
                                onEndChange = onTrimEnd
                            )
                            Text(
                                stringResource(
                                    R.string.trim_total,
                                    formatDuration((parsedEndSec - parsedStartSec).coerceAtLeast(0L))
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = state.trimStart,
                                onValueChange = onTrimStart,
                                modifier = Modifier.weight(1f),
                                label = {
                                    Text(stringResource(R.string.trim_start_label))
                                },
                                placeholder = { Text("0:00") },
                                singleLine = true,
                                shape = RoundedCornerShape(9.dp),
                                textStyle = MaterialTheme.typography.bodyMedium,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Ascii
                                )
                            )
                            OutlinedTextField(
                                value = state.trimEnd,
                                onValueChange = onTrimEnd,
                                modifier = Modifier.weight(1f),
                                label = {
                                    Text(stringResource(R.string.trim_end_label))
                                },
                                placeholder = { Text("1:30") },
                                singleLine = true,
                                shape = RoundedCornerShape(9.dp),
                                textStyle = MaterialTheme.typography.bodyMedium,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Ascii
                                )
                            )
                        }
                        parsedTrim.exceptionOrNull()?.message?.let { trimMsg ->
                            Text(
                                trimMsg,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = if (!state.exactCut) MaterialTheme.colorScheme.tertiary else Color(0xFFF59E0B),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        stringResource(
                                            if (state.exactCut) R.string.trim_exact_cut
                                            else R.string.trim_fast_cut
                                        ),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        stringResource(
                                            if (state.exactCut) R.string.trim_exact_cut_desc
                                            else R.string.trim_fast_cut_desc
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = state.exactCut,
                                    onCheckedChange = onExactCut
                                )
                            }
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
                    (state.fileMode || state.engine !is EngineState.Failed) &&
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
                if (selected != null && !state.fileMode) {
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
private fun QualityLimitRow(
    quality: DefaultQuality,
    onSelect: (DefaultQuality) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DefaultQuality.entries.forEach { option ->
            val shortLabel = when (option) {
                DefaultQuality.BestAvailable -> stringResource(R.string.quality_best)
                DefaultQuality.UpTo1080 -> "1080p"
                DefaultQuality.UpTo720 -> "720p"
                DefaultQuality.UpTo480 -> "480p"
                DefaultQuality.UpTo360 -> "360p"
            }
            FilterChip(
                selected = option == quality,
                onClick = { onSelect(option) },
                label = { Text(shortLabel, style = MaterialTheme.typography.labelMedium) }
            )
        }
    }
}

@Composable
private fun TrimFlagSeekBar(
    durationSeconds: Long,
    startSeconds: Long,
    endSeconds: Long,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit
) {
    val safeDuration = durationSeconds.coerceAtLeast(1L)
    val gap = if (safeDuration > 1L) 1L else 0L
    val start = startSeconds.coerceIn(0L, (safeDuration - gap).coerceAtLeast(0L))
    val end = endSeconds.coerceIn((start + gap).coerceAtMost(safeDuration), safeDuration)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(70.dp)
    ) {
        RangeSlider(
            value = start.toFloat()..end.toFloat(),
            onValueChange = { range ->
                val startMoved = kotlin.math.abs(range.start - start) >=
                    kotlin.math.abs(range.endInclusive - end)
                if (startMoved) {
                    onStartChange(
                        range.start.roundToLong()
                            .coerceIn(0L, (end - gap).coerceAtLeast(0L))
                            .toString()
                    )
                } else {
                    onEndChange(
                        range.endInclusive.roundToLong()
                            .coerceIn((start + gap).coerceAtMost(safeDuration), safeDuration)
                            .toString()
                    )
                }
            },
            valueRange = 0f..safeDuration.toFloat(),
            steps = 0,
            modifier = Modifier.fillMaxWidth()
        )
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = (maxWidth - 54.dp) * (start.toFloat() / safeDuration.toFloat())),
            shape = RoundedCornerShape(5.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Text(
                stringResource(R.string.trim_start_flag),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = (maxWidth - 42.dp) * (end.toFloat() / safeDuration.toFloat())),
            shape = RoundedCornerShape(5.dp),
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Text(
                stringResource(R.string.trim_end_flag),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun DetectionPreviewCard(state: DownloaderUiState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (state.detectedMode) {
                DownloadMode.File -> FilePreview(state)
                DownloadMode.Video,
                DownloadMode.Audio -> MediaPreview(
                    state = state,
                    url = if (state.audio || state.detectedMode == DownloadMode.Audio) {
                        state.audioPreviewUrl.ifBlank { state.videoPreviewUrl }
                    } else {
                        state.videoPreviewUrl.ifBlank { state.audioPreviewUrl }
                    },
                    video = state.detectedMode == DownloadMode.Video && !state.audio
                )
                null -> Unit
            }
            DetectionDetails(state)
        }
    }
}

@Composable
private fun FilePreview(state: DownloaderUiState) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            modifier = Modifier.size(64.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.file_preview_title),
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                state.fileName.ifBlank { compactUrl(state.url) },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MediaPreview(
    state: DownloaderUiState,
    url: String,
    video: Boolean
) {
    Text(
        stringResource(if (video) R.string.video_preview else R.string.audio_preview),
        style = MaterialTheme.typography.labelLarge
    )
    if (url.isBlank()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(100.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (video) Icons.Default.Movie else Icons.Default.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.preview_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else if (video) {
        VideoPreviewPlayer(
            url = url,
            startSeconds = DownloadRules.parseTimeToSeconds(state.trimStart) ?: 0L,
            endSeconds = DownloadRules.parseTimeToSeconds(state.trimEnd) ?: state.durationSeconds
        )
    } else {
        AudioPreviewPlayer(
            url = url,
            startSeconds = DownloadRules.parseTimeToSeconds(state.trimStart) ?: 0L,
            endSeconds = DownloadRules.parseTimeToSeconds(state.trimEnd) ?: state.durationSeconds
        )
    }
}

@Composable
private fun VideoPreviewPlayer(url: String, startSeconds: Long, endSeconds: Long) {
    val context = LocalContext.current
    val videoView = remember(url) { VideoView(context) }
    var playing by remember(url) { mutableStateOf(false) }
    var streamError by remember(url) { mutableStateOf(false) }
    var positionSeconds by remember(url) { mutableStateOf(startSeconds) }
    val startMs = startSeconds.coerceAtLeast(0L) * 1000L
    val endMs = if (endSeconds > 0L) endSeconds * 1000L else Long.MAX_VALUE

    DisposableEffect(url, startMs, endMs) {
        streamError = false
        videoView.setVideoURI(Uri.parse(url))
        videoView.setOnPreparedListener {
            videoView.seekTo(startMs.toInt().coerceAtMost(Int.MAX_VALUE))
        }
        videoView.setOnErrorListener { _, _, _ ->
            playing = false
            streamError = true
            true
        }
        videoView.setOnCompletionListener { playing = false }
        onDispose {
            playing = false
            videoView.stopPlayback()
        }
    }
    LaunchedEffect(playing, endMs) {
        while (playing) {
            val current = videoView.currentPosition.toLong()
            positionSeconds = current / 1000L
            if (current >= endMs) {
                videoView.pause()
                videoView.seekTo(startMs.toInt().coerceAtMost(Int.MAX_VALUE))
                positionSeconds = startSeconds
                playing = false
            }
            delay(200L)
        }
    }
    if (streamError) {
        Text(
            stringResource(R.string.preview_stream_error),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        return
    }
    AndroidView(
        factory = { videoView },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 170.dp, max = 260.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black)
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            if (playing) {
                videoView.pause()
                playing = false
            } else {
                if (videoView.currentPosition.toLong() >= endMs) {
                    videoView.seekTo(startMs.toInt().coerceAtMost(Int.MAX_VALUE))
                }
                videoView.start()
                playing = true
            }
        }) {
            Icon(
                if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = stringResource(R.string.preview_play),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            stringResource(R.string.preview_time, formatDuration(positionSeconds)),
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.weight(1f))
        Text(
            stringResource(R.string.preview_range, formatDuration(startSeconds), formatDuration(endSeconds)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AudioPreviewPlayer(url: String, startSeconds: Long, endSeconds: Long) {
    val context = LocalContext.current
    val player = remember(url) { MediaPlayer() }
    var prepared by remember(url) { mutableStateOf(false) }
    var playing by remember(url) { mutableStateOf(false) }
    var positionSeconds by remember(url) { mutableStateOf(startSeconds) }
    val startMs = startSeconds.coerceAtLeast(0L) * 1000L
    val endMs = if (endSeconds > 0L) endSeconds * 1000L else Long.MAX_VALUE

    DisposableEffect(url) {
        runCatching {
            player.setDataSource(context, Uri.parse(url))
            player.setOnPreparedListener {
                prepared = true
                player.seekTo(startMs.toInt().coerceAtMost(Int.MAX_VALUE))
            }
            player.setOnCompletionListener { playing = false }
            player.prepareAsync()
        }
        onDispose {
            playing = false
            runCatching { player.stop() }
            player.release()
        }
    }
    LaunchedEffect(playing, endMs) {
        while (playing && prepared) {
            val current = player.currentPosition.toLong()
            positionSeconds = current / 1000L
            if (current >= endMs) {
                player.pause()
                player.seekTo(startMs.toInt().coerceAtMost(Int.MAX_VALUE))
                positionSeconds = startSeconds
                playing = false
            }
            delay(200L)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            enabled = prepared,
            onClick = {
                if (playing) {
                    player.pause()
                    playing = false
                } else {
                    if (player.currentPosition.toLong() >= endMs) {
                        player.seekTo(startMs.toInt().coerceAtMost(Int.MAX_VALUE))
                    }
                    player.start()
                    playing = true
                }
            }
        ) {
            Icon(
                if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = stringResource(R.string.preview_play),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = positionSeconds.toFloat().coerceIn(
                startSeconds.toFloat(),
                endSeconds.coerceAtLeast(startSeconds + 1L).toFloat()
            ),
            onValueChange = { value ->
                positionSeconds = value.roundToLong()
                if (prepared) player.seekTo((positionSeconds * 1000L).toInt())
            },
            valueRange = startSeconds.toFloat()..endSeconds.coerceAtLeast(startSeconds + 1L).toFloat(),
            modifier = Modifier.weight(1f)
        )
    }
    Text(
        if (prepared) {
            stringResource(R.string.preview_time_range, formatDuration(positionSeconds), formatDuration(endSeconds))
        } else {
            stringResource(R.string.preview_loading)
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun DetectionDetails(state: DownloaderUiState) {
    val selected = state.formats.firstOrNull { it.id == state.selectedFormatId }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            state.title.ifBlank { state.fileName.ifBlank { compactUrl(state.url) } },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        DetailLine(stringResource(R.string.detail_source), hostOf(state.url))
        if (state.detectedMode == DownloadMode.File) {
            DetailLine(stringResource(R.string.detail_filename), state.fileName)
            DetailLine(stringResource(R.string.detail_type), state.fileMimeType)
            DetailLine(stringResource(R.string.detail_size), formatSize(state.fileSizeBytes) ?: stringResource(R.string.format_size_unknown))
        } else {
            if (state.durationSeconds > 0L) {
                DetailLine(stringResource(R.string.detail_duration), formatDuration(state.durationSeconds))
            }
            selected?.let { choice ->
                DetailLine(stringResource(R.string.detail_format), formatDetail(choice))
                if (choice.height > 0) DetailLine(stringResource(R.string.detail_resolution), "${choice.height}p")
            }
            if (state.audio) {
                DetailLine(stringResource(R.string.detail_output), stringResource(R.string.audio_mp3))
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth()) {
        Text(
            "$label: ",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DownloadActivityCard(
    entry: HistoryEntry,
    onOpenDownloads: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDownloads),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (entry.status == DownloadStatuses.PAUSED) Icons.Default.Pause
                    else Icons.Default.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(
                        if (entry.status == DownloadStatuses.PAUSED) {
                            R.string.download_paused_short
                        } else {
                            R.string.download_active_short
                        }
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${entry.progress}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                IconButton(
                    onClick = if (entry.status == DownloadStatuses.PAUSED || entry.status == DownloadStatuses.INTERRUPTED) onResume else onPause,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        if (entry.status == DownloadStatuses.PAUSED || entry.status == DownloadStatuses.INTERRUPTED) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = stringResource(
                            if (entry.status == DownloadStatuses.PAUSED || entry.status == DownloadStatuses.INTERRUPTED) R.string.resume_download else R.string.pause_download
                        ),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.cancel),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            val isPaused = entry.status == DownloadStatuses.PAUSED ||
                entry.status == DownloadStatuses.INTERRUPTED
            val trimRange = remember(entry.trimStart, entry.trimEnd) {
                runCatching { DownloadRules.parseTrimRange(entry.trimStart, entry.trimEnd) }.getOrNull()
            }
            Text(
                entry.fileName.ifBlank { compactUrl(entry.url) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (trimRange != null || entry.statusDetail.isNotBlank()) {
                val trimBanner = entry.statusDetail.ifBlank {
                    trimRange?.let { DownloadRules.buildTrimSummaryDetail(it, entry.exactCut) }.orEmpty()
                }
                if (trimBanner.isNotBlank()) {
                    Text(
                        trimBanner,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isPaused || entry.progress in 1..99) {
                LinearProgressIndicator(
                    progress = { entry.progress.coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f)
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f)
                )
            }
            val activityDetails = if (isPaused) {
                listOfNotNull(
                    entry.downloadedBytes.takeIf { it > 0L }?.let(::formatSize),
                    entry.sizeBytes.takeIf { it > 0L }?.let(::formatSize),
                    if (entry.status == DownloadStatuses.PAUSED) "Paused" else "Interrupted"
                ).distinct().joinToString(" · ")
            } else {
                listOfNotNull(
                    entry.downloadedBytes.takeIf { it > 0L }?.let(::formatSize),
                    entry.sizeBytes.takeIf { it > 0L }?.let(::formatSize),
                    formatTransferRate(entry.speedBytesPerSecond),
                    entry.etaSeconds.takeIf { it > 0L }?.let {
                        stringResource(R.string.preview_eta, formatDuration(it))
                    }
                ).distinct().joinToString(" · ")
            }
            if (activityDetails.isNotBlank()) {
                Text(
                    activityDetails,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun FormatSummaryRow(
    state: DownloaderUiState,
    defaultQuality: DefaultQuality,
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
                    state.audio -> stringResource(R.string.audio_quality_highest)
                    else -> qualityLabel(defaultQuality)
                },
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                when {
                    selected != null -> "${formatKind(selected)} · ${formatDetail(selected)}"
                    state.detecting -> stringResource(R.string.status_inspecting)
                    state.audio -> stringResource(R.string.audio_quality_highest_hint)
                    else -> stringResource(
                        R.string.default_quality_hint,
                        qualityLabel(defaultQuality)
                    )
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
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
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
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (busy) {
            CircularProgressIndicator(
                Modifier.size(16.dp),
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            status,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun HistorySection(
    history: List<HistoryEntry>,
    onPause: (HistoryEntry) -> Unit,
    onResume: (HistoryEntry) -> Unit,
    onRedownload: (HistoryEntry) -> Unit,
    onDelete: (HistoryEntry) -> Unit,
    onCopyLink: (HistoryEntry) -> Unit,
    onShowLink: (HistoryEntry) -> Unit,
    onOpen: (HistoryEntry) -> Unit,
    onShowInExplorer: (HistoryEntry) -> Unit,
    onShare: (HistoryEntry) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.recent_downloads),
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.weight(1f))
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
                        HistoryRow(
                            entry = entry,
                            onPause = onPause,
                            onResume = onResume,
                            onRedownload = onRedownload,
                            onDelete = onDelete,
                            onCopyLink = onCopyLink,
                            onShowLink = onShowLink,
                            onOpen = onOpen,
                            onShowInExplorer = onShowInExplorer,
                            onShare = onShare
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    onPause: (HistoryEntry) -> Unit,
    onResume: (HistoryEntry) -> Unit,
    onRedownload: (HistoryEntry) -> Unit,
    onDelete: (HistoryEntry) -> Unit,
    onCopyLink: (HistoryEntry) -> Unit,
    onShowLink: (HistoryEntry) -> Unit,
    onOpen: (HistoryEntry) -> Unit,
    onShowInExplorer: (HistoryEntry) -> Unit,
    onShare: (HistoryEntry) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(historyStatusColor(entry.status))
        )
        Spacer(Modifier.width(8.dp))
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
                entry.fileName.ifBlank { compactUrl(entry.url) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val active = DownloadStatuses.isActive(entry.status)
            val isPaused = entry.status == DownloadStatuses.PAUSED ||
                entry.status == DownloadStatuses.INTERRUPTED
            val trimRange = remember(entry.trimStart, entry.trimEnd) {
                runCatching { DownloadRules.parseTrimRange(entry.trimStart, entry.trimEnd) }.getOrNull()
            }
            val compactDetails = buildList {
                add(historyModeLabel(entry.mode))
                trimRange?.let { range ->
                    val modeTag = if (entry.exactCut) "Exact cut" else "Fast copy"
                    add("Clip ${DownloadRules.formatSeconds(range.startSeconds)}–${DownloadRules.formatSeconds(range.endSeconds)} ($modeTag)")
                }
                if (active) {
                    add("${entry.progress.coerceIn(0, 100)}%")
                    if (entry.downloadedBytes > 0L) {
                        val transferred = formatSize(entry.downloadedBytes)
                        val total = formatSize(entry.sizeBytes)
                        add(
                            if (total != null) "$transferred / $total"
                            else "$transferred downloaded"
                        )
                    } else {
                        formatSize(entry.sizeBytes)?.let { add("of $it") }
                    }
                    if (!isPaused) {
                        formatTransferRate(entry.speedBytesPerSecond)?.let { add(it) }
                        entry.etaSeconds.takeIf { it > 0L }?.let {
                            add("ETA ${formatDuration(it)}")
                        }
                    }
                } else {
                    formatSize(entry.sizeBytes)?.let { add(it) }
                    if (entry.status.startsWith("Failed:")) {
                        add(entry.status.substringAfter("Failed:").trim())
                    }
                }
            }.joinToString(" · ")
            if (compactDetails.isNotBlank()) {
                Text(
                    compactDetails,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (active && entry.statusDetail.isNotBlank()) {
                Text(
                    entry.statusDetail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (active) {
                if (isPaused || entry.progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { entry.progress.coerceIn(0, 100) / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 3.dp),
                        color = if (isPaused) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 3.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.download_actions)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                if (entry.status == DownloadStatuses.DOWNLOADING ||
                    entry.status == DownloadStatuses.QUEUED
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.pause_download)) },
                        onClick = { menuExpanded = false; onPause(entry) },
                        leadingIcon = { Icon(Icons.Default.Pause, contentDescription = null) }
                    )
                }
                if (entry.status == DownloadStatuses.PAUSED ||
                    entry.status == DownloadStatuses.INTERRUPTED ||
                    entry.status.startsWith("Failed")
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.resume_download)) },
                        onClick = { menuExpanded = false; onResume(entry) },
                        leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) }
                    )
                }
                if (entry.outputUri.isNotBlank() || entry.outputPath.isNotBlank()) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (entry.mode == DownloadMode.File) {
                                        R.string.open_download
                                    } else {
                                        R.string.play_download
                                    }
                                )
                            )
                        },
                        onClick = { menuExpanded = false; onOpen(entry) },
                        leadingIcon = {
                            Icon(
                                if (entry.mode == DownloadMode.File) {
                                    Icons.Default.FolderOpen
                                } else {
                                    Icons.Default.PlayArrow
                                },
                                contentDescription = null
                            )
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.show_in_explorer)) },
                        onClick = { menuExpanded = false; onShowInExplorer(entry) },
                        leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share_download)) },
                        onClick = { menuExpanded = false; onShare(entry) },
                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) }
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.show_download_link)) },
                    onClick = { menuExpanded = false; onShowLink(entry) },
                    leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.copy_link)) },
                    onClick = { menuExpanded = false; onCopyLink(entry) },
                    leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.redownload)) },
                    onClick = { menuExpanded = false; onRedownload(entry) },
                    leadingIcon = { Icon(Icons.Default.Replay, contentDescription = null) }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.delete_history_file)) },
                    onClick = { menuExpanded = false; onDelete(entry) },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) }
                )
            }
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
private fun SearchScreen(
    state: SearchUiState,
    onQueryChange: (String) -> Unit,
    onFilterChange: (SearchFilter) -> Unit,
    onSearch: () -> Unit,
    onPreview: (SearchResult) -> Unit,
    onDownload: (SearchResult) -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            stringResource(R.string.search_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            stringResource(R.string.search_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 8.dp,
                bottom = 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text(stringResource(R.string.search_query)) },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null)
                        },
                        shape = RoundedCornerShape(10.dp),
                        textStyle = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = onSearch,
                        enabled = state.query.isNotBlank() && !state.searching,
                        contentPadding = PaddingValues(horizontal = 13.dp)
                    ) {
                        Text(stringResource(R.string.search_action))
                    }
                }
            }
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SearchFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = state.filter == filter,
                            onClick = { onFilterChange(filter) },
                            label = {
                                Text(
                                    searchFilterLabel(filter),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }
            }
            if (state.searching) {
                item {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            if (state.error.isNotBlank()) {
                item {
                    Text(
                        state.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (!state.searching && state.hasSearched && state.results.isEmpty() &&
                state.error.isBlank()
            ) {
                item {
                    Text(
                        stringResource(R.string.search_no_results),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            }
            items(state.results, key = { it.id }) { result ->
                SearchResultRow(result, onPreview, onDownload)
            }
            if (!state.hasSearched) {
                item {
                    Text(
                        stringResource(R.string.search_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    result: SearchResult,
    onPreview: (SearchResult) -> Unit,
    onDownload: (SearchResult) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    searchResultIcon(result.type),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp)
                )
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        result.title,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val details = listOf(
                        searchResultTypeLabel(result.type),
                        result.extension.takeIf { it.isNotBlank() }?.uppercase(Locale.US),
                        formatSize(result.sizeBytes) ?: stringResource(R.string.search_size_unknown),
                        result.durationSeconds.takeIf { it > 0L }?.let(::formatDuration),
                        if (result.width > 0 && result.height > 0) {
                            "${result.width}×${result.height}"
                        } else null,
                        result.fps.takeIf { it > 0 }?.let { "$it fps" },
                        result.bitrateKbps.takeIf { it > 0 }?.let {
                            stringResource(R.string.format_bitrate, it)
                        },
                        result.licenseLabel.takeIf { it.isNotBlank() }
                    ).filterNotNull().joinToString(" · ")
                    Text(
                        details,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        listOfNotNull(
                            result.source.takeIf { it.isNotBlank() },
                            result.subtitle.takeIf { it.isNotBlank() },
                            hostOf(result.url).takeIf { it.isNotBlank() }
                        ).distinct().joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { onPreview(result) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.search_preview))
                }
                TextButton(
                    onClick = { onDownload(result) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Icon(
                        Icons.Default.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.search_download))
                }
            }
        }
    }
}

@Composable
private fun searchFilterLabel(filter: SearchFilter): String = stringResource(
    when (filter) {
        SearchFilter.All -> R.string.search_filter_all
        SearchFilter.Movie -> R.string.search_filter_movie
        SearchFilter.Audio -> R.string.search_filter_audio
        SearchFilter.Files -> R.string.search_filter_files
        SearchFilter.Apk -> R.string.search_filter_apk
        SearchFilter.Exe -> R.string.search_filter_exe
        SearchFilter.Web -> R.string.search_filter_web
    }
)

@Composable
private fun searchResultTypeLabel(type: SearchResultType): String = stringResource(
    when (type) {
        SearchResultType.Video -> R.string.search_type_movie
        SearchResultType.Audio -> R.string.search_type_audio
        SearchResultType.File -> R.string.search_type_file
        SearchResultType.Apk -> R.string.search_type_apk
        SearchResultType.Exe -> R.string.search_type_exe
        SearchResultType.Web -> R.string.search_type_web
        SearchResultType.Unknown -> R.string.search_type_unknown
    }
)

private fun searchResultIcon(type: SearchResultType) = when (type) {
    SearchResultType.Video -> Icons.Default.Movie
    SearchResultType.Audio -> Icons.Default.MusicNote
    SearchResultType.File,
    SearchResultType.Apk,
    SearchResultType.Exe,
    SearchResultType.Web,
    SearchResultType.Unknown -> Icons.Default.Description
}

private enum class HistoryFilter {
    All,
    Active,
    Completed,
    Failed
}

private enum class DownloadTab {
    Queue,
    Finished
}

private enum class DownloadSort {
    Recent,
    Name,
    Progress,
    Size
}

private enum class HistoryTypeFilter {
    All,
    Video,
    Audio,
    File
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadsScreen(
    history: List<HistoryEntry>,
    onRefresh: () -> Unit,
    onPause: (HistoryEntry) -> Unit,
    onResume: (HistoryEntry) -> Unit,
    onRedownload: (HistoryEntry) -> Unit,
    onDelete: (HistoryEntry) -> Unit,
    onCopyLink: (HistoryEntry) -> Unit,
    onOpen: (HistoryEntry) -> Unit,
    onShowInExplorer: (HistoryEntry) -> Unit,
    onShare: (HistoryEntry) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var fromDate by remember { mutableStateOf("") }
    var toDate by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(DownloadTab.Queue) }
    var sorting by remember { mutableStateOf(DownloadSort.Recent) }
    var filter by remember { mutableStateOf(HistoryFilter.All) }
    var typeFilter by remember { mutableStateOf(HistoryTypeFilter.All) }
    var showAdvancedFilters by remember { mutableStateOf(false) }
    var deleteEntry by remember { mutableStateOf<HistoryEntry?>(null) }
    var linkEntry by remember { mutableStateOf<HistoryEntry?>(null) }
    val activeFilterCount = remember(query, sorting, filter, typeFilter, fromDate, toDate) {
        listOf(
            query.isNotBlank(),
            sorting != DownloadSort.Recent,
            filter != HistoryFilter.All,
            typeFilter != HistoryTypeFilter.All,
            fromDate.isNotBlank(),
            toDate.isNotBlank()
        ).count { it }
    }
    val fromMillis = remember(fromDate) { parseDateBoundary(fromDate, endOfDay = false) }
    val toMillis = remember(toDate) { parseDateBoundary(toDate, endOfDay = true) }
    val filtered = remember(
        history,
        query,
        filter,
        typeFilter,
        fromMillis,
        toMillis,
        tab,
        sorting
    ) {
        val needle = query.trim().lowercase(Locale.US)
        val matches = history.filter { entry ->
            val matchesTab = if (tab == DownloadTab.Queue) {
                DownloadStatuses.isActive(entry.status)
            } else {
                !DownloadStatuses.isActive(entry.status)
            }
            val matchesQuery = needle.isBlank() ||
                entry.url.lowercase(Locale.US).contains(needle) ||
                entry.status.lowercase(Locale.US).contains(needle) ||
                entry.fileName.lowercase(Locale.US).contains(needle)
            val matchesFrom = fromMillis == null || entry.timeMillis >= fromMillis
            val matchesTo = toMillis == null || entry.timeMillis <= toMillis
            matchesTab && matchesQuery && matchesFrom && matchesTo &&
                entry.matches(filter) && entry.matches(typeFilter)
        }
        when (sorting) {
            DownloadSort.Recent -> matches.sortedByDescending { it.timeMillis }
            DownloadSort.Name -> matches.sortedBy { it.fileName.lowercase(Locale.US) }
            DownloadSort.Progress -> matches.sortedByDescending { it.progress }
            DownloadSort.Size -> matches.sortedByDescending { it.sizeBytes }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            stringResource(R.string.downloads_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            stringResource(R.string.downloads_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (history.isNotEmpty()) {
                        IconButton(onClick = { showAdvancedFilters = !showAdvancedFilters }) {
                            Icon(
                                Icons.Default.FilterList,
                                contentDescription = stringResource(R.string.filters_toggle),
                                tint = if (showAdvancedFilters || activeFilterCount > 0) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.history_refresh)
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(
                start = 10.dp,
                end = 10.dp,
                top = 8.dp,
                bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    DownloadTab.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = tab == option,
                            onClick = { tab = option },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = DownloadTab.entries.size
                            ),
                            label = {
                                Text(
                                    downloadTabLabel(option),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }
            }

            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        pluralStringResource(
                            R.plurals.history_entry_count,
                            filtered.size,
                            filtered.size
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (activeFilterCount > 0) {
                        TextButton(
                            onClick = {
                                query = ""
                                fromDate = ""
                                toDate = ""
                                sorting = DownloadSort.Recent
                                filter = HistoryFilter.All
                                typeFilter = HistoryTypeFilter.All
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text(
                                stringResource(R.string.filters_reset),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    if (history.isNotEmpty()) {
                        FilterChip(
                            selected = showAdvancedFilters || activeFilterCount > 0,
                            onClick = { showAdvancedFilters = !showAdvancedFilters },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.FilterList,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    if (activeFilterCount > 0) {
                                        stringResource(R.string.filters_active, activeFilterCount)
                                    } else {
                                        stringResource(R.string.filters_toggle)
                                    },
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }
            }

            if (history.isNotEmpty() && showAdvancedFilters) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DownloadSort.entries.forEach { option ->
                            FilterChip(
                                selected = sorting == option,
                                onClick = { sorting = option },
                                label = {
                                    Text(
                                        downloadSortLabel(option),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.history_search)) },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = stringResource(R.string.clear_link)
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        textStyle = MaterialTheme.typography.bodyMedium
                    )
                }
                item {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        HistoryFilter.entries.forEachIndexed { index, option ->
                            SegmentedButton(
                                selected = filter == option,
                                onClick = { filter = option },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = HistoryFilter.entries.size
                                ),
                                label = {
                                    Text(
                                        historyFilterLabel(option),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }
                item {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        HistoryTypeFilter.entries.forEachIndexed { index, option ->
                            SegmentedButton(
                                selected = typeFilter == option,
                                onClick = { typeFilter = option },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = HistoryTypeFilter.entries.size
                                ),
                                label = {
                                    Text(
                                        historyTypeFilterLabel(option),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = fromDate,
                            onValueChange = { fromDate = it.take(10) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text(stringResource(R.string.history_from)) },
                            placeholder = { Text(stringResource(R.string.history_date_hint)) },
                            shape = RoundedCornerShape(9.dp),
                            textStyle = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = toDate,
                            onValueChange = { toDate = it.take(10) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text(stringResource(R.string.history_to)) },
                            placeholder = { Text(stringResource(R.string.history_date_hint)) },
                            shape = RoundedCornerShape(9.dp),
                            textStyle = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                if ((fromDate.isNotBlank() && fromMillis == null) ||
                    (toDate.isNotBlank() && toMillis == null)
                ) {
                    item {
                        Text(
                            stringResource(R.string.history_date_invalid),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            item {
                if (filtered.isEmpty() && history.isNotEmpty()) {
                    NoHistoryMatches()
                } else {
                    HistorySection(
                        history = filtered,
                        onPause = onPause,
                        onResume = onResume,
                        onRedownload = onRedownload,
                        onDelete = { deleteEntry = it },
                        onCopyLink = onCopyLink,
                        onShowLink = { linkEntry = it },
                        onOpen = onOpen,
                        onShowInExplorer = onShowInExplorer,
                        onShare = onShare
                    )
                }
            }
        }
    }

    deleteEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteEntry = null },
            title = { Text(stringResource(R.string.delete_history_file_title)) },
            text = { Text(stringResource(R.string.delete_history_file_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteEntry = null
                        onDelete(entry)
                    }
                ) {
                    Text(stringResource(R.string.delete_history_file))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteEntry = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    linkEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { linkEntry = null },
            title = { Text(stringResource(R.string.download_link_title)) },
            text = {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(entry.sourceUrl, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { onCopyLink(entry); linkEntry = null }) {
                    Text(stringResource(R.string.copy_link))
                }
            },
            dismissButton = {
                TextButton(onClick = { linkEntry = null }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }
}

private fun parseDateBoundary(value: String, endOfDay: Boolean): Long? {
    if (value.isBlank()) return null
    val parsed = runCatching {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
        }.parse(value)
    }.getOrNull() ?: return null
    val calendar = Calendar.getInstance().apply {
        time = parsed
        if (endOfDay) {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        } else {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    return calendar.timeInMillis
}

private fun HistoryEntry.matches(filter: HistoryFilter): Boolean = when (filter) {
    HistoryFilter.All -> true
    HistoryFilter.Active -> DownloadStatuses.isActive(status)
    HistoryFilter.Completed -> status == DownloadStatuses.COMPLETED
    HistoryFilter.Failed -> DownloadStatuses.isFailed(status)
}

private fun HistoryEntry.matches(filter: HistoryTypeFilter): Boolean = when (filter) {
    HistoryTypeFilter.All -> true
    HistoryTypeFilter.Video -> mode == DownloadMode.Video
    HistoryTypeFilter.Audio -> mode == DownloadMode.Audio
    HistoryTypeFilter.File -> mode == DownloadMode.File
}

@Composable
private fun historyFilterLabel(filter: HistoryFilter): String = stringResource(
    when (filter) {
        HistoryFilter.All -> R.string.history_filter_all
        HistoryFilter.Active -> R.string.history_filter_active
        HistoryFilter.Completed -> R.string.history_filter_completed
        HistoryFilter.Failed -> R.string.history_filter_failed
    }
)

@Composable
private fun downloadTabLabel(tab: DownloadTab): String = stringResource(
    when (tab) {
        DownloadTab.Queue -> R.string.downloads_queue
        DownloadTab.Finished -> R.string.downloads_finished
    }
)

@Composable
private fun downloadSortLabel(sort: DownloadSort): String = stringResource(
    when (sort) {
        DownloadSort.Recent -> R.string.download_sort_recent
        DownloadSort.Name -> R.string.download_sort_name
        DownloadSort.Progress -> R.string.download_sort_progress
        DownloadSort.Size -> R.string.download_sort_size
    }
)

@Composable
private fun historyTypeFilterLabel(filter: HistoryTypeFilter): String = stringResource(
    when (filter) {
        HistoryTypeFilter.All -> R.string.history_filter_all
        HistoryTypeFilter.Video -> R.string.history_filter_video
        HistoryTypeFilter.Audio -> R.string.history_filter_audio
        HistoryTypeFilter.File -> R.string.history_filter_file
    }
)

private fun historyModeLabel(mode: DownloadMode): String = when (mode) {
    DownloadMode.Video -> "Video"
    DownloadMode.Audio -> "Audio"
    DownloadMode.File -> "File"
}

@Composable
private fun NoHistoryMatches() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.history_no_matches),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

private enum class VideoStreamFilter {
    All,
    Muxed,
    VideoOnly
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormatPickerSheet(
    state: DownloaderUiState,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var streamFilter by remember { mutableStateOf(VideoStreamFilter.All) }
    val recommendedId = remember(state.formats, state.audio) {
        if (state.audio) {
            state.formats.firstOrNull { !it.hasVideo && it.hasAudio }?.id
        } else {
            state.formats.firstOrNull { it.hasVideo && it.hasAudio }?.id
        }
    }
    val visible = remember(state.formats, state.audio, streamFilter) {
        state.formats
            .filter { choice ->
                if (state.audio) choice.hasAudio && !choice.hasVideo
                else when (streamFilter) {
                    VideoStreamFilter.All -> choice.hasVideo
                    VideoStreamFilter.Muxed -> choice.hasVideo && choice.hasAudio
                    VideoStreamFilter.VideoOnly -> choice.hasVideo && !choice.hasAudio
                }
            }
            .sortedWith(
                if (state.audio) {
                    compareByDescending<FormatChoice> { it.bitrateKbps }
                        .thenByDescending { it.sizeBytes }
                } else {
                    compareByDescending<FormatChoice> { it.height }
                        .thenByDescending { it.hasAudio }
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
            if (!state.audio) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = streamFilter == VideoStreamFilter.All,
                        onClick = { streamFilter = VideoStreamFilter.All },
                        label = { Text(stringResource(R.string.format_filter_all)) }
                    )
                    FilterChip(
                        selected = streamFilter == VideoStreamFilter.Muxed,
                        onClick = { streamFilter = VideoStreamFilter.Muxed },
                        label = { Text(stringResource(R.string.format_filter_muxed)) }
                    )
                    FilterChip(
                        selected = streamFilter == VideoStreamFilter.VideoOnly,
                        onClick = { streamFilter = VideoStreamFilter.VideoOnly },
                        label = { Text(stringResource(R.string.format_filter_video_only)) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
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
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(visible, key = { it.id }) { format ->
                        FormatOptionRow(
                            format = format,
                            selected = format.id == state.selectedFormatId,
                            recommended = format.id == recommendedId,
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
    recommended: Boolean,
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    formatKind(format),
                    style = MaterialTheme.typography.labelLarge
                )
                if (recommended) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
                    ) {
                        Text(
                            stringResource(R.string.format_recommended),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                if (selected) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                formatDetail(format),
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
        format.hasVideo -> R.string.format_video_audio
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
    if (format.hasVideo && !format.hasAudio) {
        parts += stringResource(R.string.format_audio_added)
    }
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

    else -> format.note ?: stringResource(R.string.format_unknown)
}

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

@Composable
private fun historyStatusLabel(status: String): String = when {
    status.startsWith("Completed") -> stringResource(R.string.history_status_completed)
    status.startsWith("Failed") -> stringResource(R.string.history_status_failed)
    status.startsWith("Cancelled") -> stringResource(R.string.history_status_cancelled)
    status.startsWith("Downloading") -> stringResource(R.string.history_status_downloading)
    status.startsWith("Paused") -> stringResource(R.string.history_status_paused)
    status.startsWith("Queued") -> stringResource(R.string.history_status_queued)
    status.startsWith("Interrupted") -> stringResource(R.string.history_status_interrupted)
    else -> status.take(32)
}

@Composable
private fun historyStatusColor(status: String): Color = when {
    status.startsWith("Completed") -> Color(0xFF43A047)
    status.startsWith("Failed") -> MaterialTheme.colorScheme.error
    status.startsWith("Downloading") -> MaterialTheme.colorScheme.primary
    status.startsWith("Paused") -> Color(0xFFFFA000)
    status.startsWith("Queued") -> MaterialTheme.colorScheme.primary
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

private fun formatTransferRate(bytesPerSecond: Long): String? {
    if (bytesPerSecond <= 0L) return null
    val kilobytes = bytesPerSecond / 1024.0
    return when {
        kilobytes >= 1024 -> String.format(
            Locale.US,
            "%.1f MB/s",
            kilobytes / 1024
        )

        else -> String.format(Locale.US, "%.0f KB/s", kilobytes)
    }
}

private fun storageEstimateLabel(state: DownloaderUiState): String {
    val free = formatSize(state.availableBytes) ?: "unknown"
    val estimated = formatSize(state.estimatedBytes)
    return if (estimated != null) {
        "Estimated $estimated · Free $free"
    } else {
        "Free $free · final size checked before download"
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

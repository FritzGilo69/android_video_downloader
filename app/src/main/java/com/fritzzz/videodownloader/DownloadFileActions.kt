package com.fritzzz.videodownloader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.net.toUri

internal fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun packageVersion(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
}.getOrNull().orEmpty()

internal fun folderLabel(uri: String): String? = Uri.decode(
    uri.toUri().lastPathSegment.orEmpty()
).substringAfter(':').trim('/').takeIf { it.isNotBlank() }

internal fun clearDestination(context: Context, kind: DestinationKind) {
    val current = AppSettings.destinationUri(kind)
    if (current.isNotBlank()) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.releasePersistableUriPermission(current.toUri(), flags)
        }
    }
    AppSettings.clearDestination(kind)
}

private fun HistoryEntry.shareableUri(context: Context) = when {
    outputUri.isNotBlank() -> outputUri.toUri()
    outputPath.isNotBlank() -> runCatching {
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            java.io.File(outputPath)
        )
    }.getOrNull()
    else -> null
}

private fun HistoryEntry.mimeType(): String = MimeTypeMap.getSingleton()
    .getMimeTypeFromExtension(fileName.substringAfterLast('.', ""))
    ?: "application/octet-stream"

private fun HistoryEntry.explorerUri(context: Context, uri: android.net.Uri) =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
        runCatching { MediaStore.getDocumentUri(context, uri) }.getOrNull() ?: uri
    } else {
        uri
    }

internal fun openDownloadedFile(context: Context, entry: HistoryEntry) {
    val uri = entry.shareableUri(context) ?: return
    val mime = entry.mimeType()
    val explorerUri = entry.explorerUri(context, uri)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(explorerUri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(intent) }
        .onFailure {
            Toast.makeText(context, R.string.no_file_app, Toast.LENGTH_SHORT).show()
        }
}

internal fun showDownloadedInExplorer(context: Context, entry: HistoryEntry) {
    val uri = entry.shareableUri(context) ?: return
    val mime = entry.mimeType()
    val explorerUri = entry.explorerUri(context, uri)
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
                        entry.destinationUri.toUri(),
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

internal fun shareDownloadedFile(context: Context, entry: HistoryEntry) {
    val uri = entry.shareableUri(context) ?: return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = entry.mimeType()
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, entry.fileName)) }
        .onFailure {
            Toast.makeText(context, R.string.no_file_app, Toast.LENGTH_SHORT).show()
        }
}

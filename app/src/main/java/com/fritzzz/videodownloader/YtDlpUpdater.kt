package com.fritzzz.videodownloader

import android.content.Context
import androidx.core.content.edit
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Downloads the latest yt-dlp release binary and verifies it against the SHA-256
 * checksum published by the yt-dlp project before replacing the bundled copy.
 * The youtubedl-android updater does not verify integrity, so it is not used here.
 */
object YtDlpUpdater {
    private const val RELEASE_API = "https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest"
    private const val PREFS = "ytdlp_update"
    private const val KEY_TAG = "tag"
    private const val KEY_NAME = "name"
    private const val KEY_LATEST_TAG = "latest_tag"
    private const val KEY_LATEST_NAME = "latest_name"
    private const val MAX_API_BYTES = 5L * 1024 * 1024
    private const val MAX_CHECKSUM_BYTES = 2L * 1024 * 1024
    private const val MAX_BINARY_BYTES = 100L * 1024 * 1024

    data class UpdateCheck(
        val latestTag: String,
        val latestName: String,
        val updateAvailable: Boolean
    )

    fun cachedUpdateAvailable(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val latest = prefs.getString(KEY_LATEST_TAG, null) ?: return false
        return latest != prefs.getString(KEY_TAG, null)
    }

    suspend fun checkForUpdate(context: Context): UpdateCheck = withContext(Dispatchers.IO) {
        val release = JSONObject(httpGetText(RELEASE_API, MAX_API_BYTES))
        val latestTag = release.optString("tag_name").ifBlank { "unknown" }
        val latestName = release.optString("name").ifBlank { latestTag }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY_LATEST_TAG, latestTag)
            putString(KEY_LATEST_NAME, latestName)
        }
        UpdateCheck(
            latestTag = latestTag,
            latestName = latestName,
            updateAvailable = latestTag != installedTag(context)
        )
    }

    suspend fun update(context: Context): String = withContext(Dispatchers.IO) {
        val release = JSONObject(httpGetText(RELEASE_API, MAX_API_BYTES))
        val tag = release.optString("tag_name").ifBlank { "unknown" }
        val name = release.optString("name").ifBlank { tag }
        val targetDir = File(
            context.noBackupFilesDir,
            "${YoutubeDL.baseName}/${YoutubeDL.ytdlpDirName}"
        )
        val target = File(targetDir, YoutubeDL.ytdlpBin)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_TAG, null) == tag && target.isFile) {
            return@withContext "yt-dlp is already up to date ($name)."
        }

        val assets = release.optJSONArray("assets")
            ?: throw IOException("The yt-dlp release did not list any assets.")
        var binaryAsset: JSONObject? = null
        var sumsAsset: JSONObject? = null
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            when (asset.optString("name")) {
                "yt-dlp" -> binaryAsset = asset
                "SHA2-256SUMS" -> sumsAsset = asset
            }
        }
        val asset = binaryAsset
            ?: throw IOException("The yt-dlp release does not contain a yt-dlp binary.")
        val downloadUrl = asset.optString("browser_download_url")
        if (downloadUrl.isBlank()) throw IOException("The yt-dlp asset has no download URL.")

        val expected = expectedSha256(asset, sumsAsset)
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            throw IOException("Cannot create the yt-dlp installation directory.")
        }
        val staging = File(targetDir, "${YoutubeDL.ytdlpBin}.new")
        try {
            downloadToFile(downloadUrl, staging, MAX_BINARY_BYTES)
            val actual = sha256(staging)
            if (!actual.equals(expected, ignoreCase = true)) {
                throw IOException(
                    "The downloaded yt-dlp binary failed checksum verification " +
                        "(expected $expected, got $actual)."
                )
            }
            staging.setReadable(true, true)
            staging.setExecutable(true, true)
            install(staging, target)
        } finally {
            staging.delete()
        }

        prefs.edit {
            putString(KEY_TAG, tag)
            putString(KEY_NAME, name)
            putString(KEY_LATEST_TAG, tag)
            putString(KEY_LATEST_NAME, name)
        }
        "Updated yt-dlp to $name."
    }

    fun installedTag(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TAG, null)

    private fun expectedSha256(
        binaryAsset: JSONObject,
        sumsAsset: JSONObject?
    ): String {
        val digest = binaryAsset.optString("digest")
        if (digest.startsWith("sha256:", ignoreCase = true)) {
            val value = digest.substringAfter(':').trim()
            if (value.matches(HEX_SHA256)) return value
        }

        val sumsUrl = sumsAsset?.optString("browser_download_url").orEmpty()
        if (sumsUrl.isNotBlank()) {
            val sums = httpGetText(sumsUrl, MAX_CHECKSUM_BYTES)
            for (line in sums.lineSequence()) {
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size >= 2 && parts.last().removePrefix("*") == "yt-dlp") {
                    val value = parts.first()
                    if (value.matches(HEX_SHA256)) return value
                }
            }
        }
        throw IOException(
            "The yt-dlp release does not publish a usable SHA-256 checksum; " +
                "refusing to install an unverified binary."
        )
    }

    private fun install(staging: File, target: File) {
        val backup = File(target.parentFile, "${target.name}.old")
        backup.delete()
        var backedUp = false
        try {
            if (target.exists()) {
                backedUp = target.renameTo(backup)
                if (!backedUp) {
                    target.copyTo(backup, overwrite = true)
                    target.delete()
                    backedUp = true
                }
            }
            if (!staging.renameTo(target)) {
                staging.copyTo(target, overwrite = true)
            }
            backup.delete()
        } catch (e: Exception) {
            target.delete()
            if (backedUp) backup.renameTo(target)
            throw e
        }
        target.setReadable(true, true)
        target.setExecutable(true, true)
    }

    private fun httpGetText(url: String, maxBytes: Long): String {
        val connection = open(url)
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                val message = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IOException("GitHub returned HTTP $code while fetching $url. ${message.take(200)}")
            }
            val bytes = connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                val output = java.io.ByteArrayOutputStream()
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) throw IOException("Response from $url is too large.")
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
            return bytes.toString(Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadToFile(url: String, destination: File, maxBytes: Long) {
        val connection = open(url)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("Download failed with HTTP $code.")
            connection.inputStream.use { input ->
                destination.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > maxBytes) throw IOException("The yt-dlp download is unexpectedly large.")
                        output.write(buffer, 0, read)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "MyDownloader")
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private val HEX_SHA256 = Regex("[0-9a-fA-F]{64}")
}

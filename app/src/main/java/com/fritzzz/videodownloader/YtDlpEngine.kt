package com.fritzzz.videodownloader

import android.content.Context
import com.yausername.youtubedl_android.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Initializes native tools and refreshes yt-dlp from its NIGHTLY channel.
 * The bundled binary is a bootstrap; refresh before first extraction/download,
 * then recheck every 12 hours.
 */
object YtDlpEngine {
    private const val PREFS = "ytdlp_engine"
    private const val KEY_LAST_SUCCESSFUL_UPDATE = "last_successful_update"
    private const val UPDATE_INTERVAL_MS = 12L * 60L * 60L * 1000L
    private val updateMutex = Mutex()

    suspend fun ensureReady(context: Context): String = withContext(Dispatchers.IO) {
        updateMutex.withLock {
            val appContext = context.applicationContext
            YoutubeDL.getInstance().init(appContext)
            FFmpeg.getInstance().init(appContext)

            val preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val lastSuccessfulUpdate = preferences.getLong(KEY_LAST_SUCCESSFUL_UPDATE, 0L)
            val now = System.currentTimeMillis()
            if (lastSuccessfulUpdate > 0L && now - lastSuccessfulUpdate < UPDATE_INTERVAL_MS) {
                return@withLock "yt-dlp " + YoutubeDL.getInstance().versionName(appContext)
            }

            val result = YoutubeDL.getInstance().updateYoutubeDL(
                appContext,
                YoutubeDL.UpdateChannel._NIGHTLY
            )
            val status = result.toString()
            if (status != "DONE" && status != "ALREADY_UP_TO_DATE") {
                throw IllegalStateException("Could not update yt-dlp ($status). Check your internet connection and try again.")
            }
            preferences.edit().putLong(KEY_LAST_SUCCESSFUL_UPDATE, System.currentTimeMillis()).apply()
            "yt-dlp " + YoutubeDL.getInstance().versionName(appContext)
        }
    }
}

package com.fritzzz.videodownloader

import android.content.Context

data class TransferSnapshot(
    val url: String = "",
    val audio: Boolean = false,
    val phase: String = "Idle",
    val progress: Int = 0,
    val speed: String = "",
    val etaSeconds: Long = 0,
    val active: Boolean = false,
    val queued: Int = 0,
    val updatedAt: Long = 0
)

object DownloadTransferStore {
    private const val PREFS = "download_transfer_state"

    fun update(
        context: Context,
        url: String,
        audio: Boolean,
        phase: String,
        progress: Int,
        speed: String,
        etaSeconds: Long,
        active: Boolean,
        queued: Int
    ) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("url", DownloadRules.safeHistoryUrl(url))
            .putBoolean("audio", audio)
            .putString("phase", phase)
            .putInt("progress", progress.coerceIn(0, 100))
            .putString("speed", speed.take(48))
            .putLong("eta", etaSeconds.coerceAtLeast(0))
            .putBoolean("active", active)
            .putInt("queued", queued.coerceAtLeast(0))
            .putLong("updated", System.currentTimeMillis())
            .apply()
    }

    fun snapshot(context: Context): TransferSnapshot {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return TransferSnapshot(
            url = prefs.getString("url", "").orEmpty(),
            audio = prefs.getBoolean("audio", false),
            phase = prefs.getString("phase", "Idle").orEmpty(),
            progress = prefs.getInt("progress", 0).coerceIn(0, 100),
            speed = prefs.getString("speed", "").orEmpty(),
            etaSeconds = prefs.getLong("eta", 0),
            active = prefs.getBoolean("active", false),
            queued = prefs.getInt("queued", 0),
            updatedAt = prefs.getLong("updated", 0)
        )
    }
}

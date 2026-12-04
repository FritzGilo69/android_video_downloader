package com.fritzzz.videodownloader

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/** Debug-build-only entry point used by the emulator regression workflow. */
class DownloadTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val url = intent.getStringExtra("url") ?: return
        val serviceIntent = Intent(context, DownloadService::class.java).apply {
            putExtra(DownloadService.EXTRA_URL, url)
            putExtra(DownloadService.EXTRA_AUDIO, intent.getBooleanExtra("audio", false))
            putExtra(DownloadService.EXTRA_PLAYLIST, false)
            putExtra(DownloadService.EXTRA_FORMAT_HAS_AUDIO, false)
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }
}

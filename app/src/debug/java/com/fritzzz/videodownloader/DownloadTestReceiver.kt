package com.fritzzz.videodownloader

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Debug-only control/inspection bridge for real yt-dlp transfer regression tests.
 * Release builds do not include this receiver.
 */
class DownloadTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: java.util.UUID.randomUUID().toString()
        val url = intent.getStringExtra("url").orEmpty()
        when (intent.getStringExtra("command") ?: "start") {
            "start", "resume" -> {
                if (url.isBlank()) return
                val serviceIntent = Intent(context, DownloadService::class.java).apply {
                    putExtra(DownloadService.EXTRA_URL, url)
                    putExtra(DownloadService.EXTRA_DOWNLOAD_ID, id)
                    putExtra(DownloadService.EXTRA_AUDIO, intent.getBooleanExtra("audio", false))
                    putExtra(DownloadService.EXTRA_AUDIO_FORMAT, intent.getStringExtra("audioFormat") ?: "mp3")
                    putExtra(DownloadService.EXTRA_AUDIO_QUALITY, intent.getStringExtra("audioQuality") ?: "192K")
                    putExtra(DownloadService.EXTRA_PLAYLIST, false)
                    putExtra(DownloadService.EXTRA_FORMAT_HAS_AUDIO, false)
                    putExtra(DownloadService.EXTRA_TEST_LIMIT_RATE, true)
                }
                ContextCompat.startForegroundService(context, serviceIntent)
            }
            "pause", "cancel" -> {
                val serviceIntent = Intent(context, DownloadService::class.java).apply {
                    action = if (intent.getStringExtra("command") == "pause") {
                        DownloadService.ACTION_PAUSE_DOWNLOAD
                    } else {
                        DownloadService.ACTION_CANCEL_DOWNLOAD
                    }
                    putExtra(DownloadService.EXTRA_DOWNLOAD_ID, id)
                }
                context.startService(serviceIntent)
            }
            "status" -> {
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    val row = DownloadDatabase.get(context).downloads().getById(id)
                    Log.i(TAG, "STATUS id=$id state=${row?.status ?: "MISSING"} progress=${row?.progress ?: -1}")
                }
            }
        }
    }

    companion object {
        private const val TAG = "DownloadTestReceiver"
    }
}

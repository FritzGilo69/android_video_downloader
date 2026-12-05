package com.fritzzz.videodownloader

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed interface EngineState {
    data object Idle : EngineState
    data object Initializing : EngineState
    data object Ready : EngineState
    data class Failed(val message: String) : EngineState
}

data class InspectedFormat(
    val id: String,
    val height: Int,
    val fps: Int,
    val extension: String?,
    val videoCodec: String?,
    val audioCodec: String?,
    val sizeBytes: Long,
    val bitrateKbps: Int,
    val note: String?
)

data class InspectedMedia(
    val title: String,
    val durationSeconds: Long,
    val formats: List<InspectedFormat>
)

/**
 * Owns the heavyweight yt-dlp/Python/FFmpeg initialization. The native payload is
 * extracted on a background dispatcher instead of blocking Application.onCreate.
 */
object MediaEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    @Volatile
    private var initialized = false

    private val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    val state: StateFlow<EngineState> = _state.asStateFlow()

    fun start(context: Context) {
        scope.launch {
            runCatching { ensureInitialized(context) }
        }
    }

    suspend fun ensureInitialized(context: Context) {
        if (initialized) return
        mutex.withLock {
            if (initialized) return
            _state.value = EngineState.Initializing
            try {
                withContext(Dispatchers.IO) {
                    YoutubeDL.getInstance().init(context.applicationContext)
                    FFmpeg.getInstance().init(context.applicationContext)
                }
                initialized = true
                _state.value = EngineState.Ready
            } catch (e: Exception) {
                _state.value = EngineState.Failed(
                    DownloadRules.friendlyErrorMessage(e.message)
                )
                throw e
            }
        }
    }

    /**
     * Inspects a URL with a cancellable process ID so that leaving the screen or
     * starting a new inspection terminates the previous yt-dlp process.
     */
    suspend fun inspect(context: Context, url: String, processId: String): InspectedMedia {
        ensureInitialized(context)
        return withContext(Dispatchers.IO) {
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--socket-timeout", 30)
                addOption("--retries", 2)
                addOption("--dump-json")
            }
            val response = YoutubeDL.getInstance().execute(request, processId, false)
            parseInfo(response.out)
        }
    }

    private fun parseInfo(raw: String): InspectedMedia {
        val json = JSONObject(raw)
        val formats = mutableListOf<InspectedFormat>()
        val array: JSONArray? = json.optJSONArray("formats")
        if (array != null) {
            for (index in 0 until array.length()) {
                val format = array.optJSONObject(index) ?: continue
                val id = format.stringOrNull("format_id") ?: continue
                formats += InspectedFormat(
                    id = id,
                    height = format.optInt("height", 0),
                    fps = format.optInt("fps", 0),
                    extension = format.stringOrNull("ext"),
                    videoCodec = format.stringOrNull("vcodec"),
                    audioCodec = format.stringOrNull("acodec"),
                    sizeBytes = format.optLong("filesize", 0L)
                        .takeIf { it > 0 }
                        ?: format.optLong("filesize_approx", 0L),
                    bitrateKbps = format.optDouble("tbr", 0.0).toInt().coerceAtLeast(0),
                    note = format.stringOrNull("format_note")
                )
            }
        }
        return InspectedMedia(
            title = json.stringOrNull("title").orEmpty(),
            durationSeconds = json.optDouble("duration", 0.0).toLong().coerceAtLeast(0L),
            formats = formats
        )
    }

    private fun JSONObject.stringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeUnless { it.isBlank() || it == "null" }
    }

    fun installedYtDlpVersion(context: Context): String? =
        runCatching { YoutubeDL.versionName(context) }.getOrNull()

    suspend fun updateYtDlp(context: Context): String = YtDlpUpdater.update(context)
}

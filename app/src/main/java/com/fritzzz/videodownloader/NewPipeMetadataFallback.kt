package com.fritzzz.videodownloader

import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class NewPipeMediaInfo(
    val title: String,
    val uploader: String,
    val durationSeconds: Int,
    val thumbnailUrl: String?,
    val isLive: Boolean
)

/**
 * Secondary metadata extractor used only when yt-dlp cannot inspect a supported source.
 * Media transfer remains owned by DownloadService/yt-dlp; this fallback does not pretend
 * that NewPipe's short-lived stream URLs are durable download jobs.
 */
object NewPipeMetadataFallback {
    @Volatile private var initialized = false

    @Synchronized
    private fun ensureInitialized() {
        if (initialized) return
        NewPipe.init(object : Downloader() {
            override fun execute(request: Request): Response {
                val connection = (URL(request.url()).openConnection() as HttpURLConnection).apply {
                    requestMethod = request.httpMethod()
                    connectTimeout = 15_000
                    readTimeout = 25_000
                    instanceFollowRedirects = true
                    request.headers().forEach { (name, values) ->
                        values.forEach { addRequestProperty(name, it) }
                    }
                }
                try {
                    request.dataToSend()?.let { payload ->
                        connection.doOutput = true
                        connection.outputStream.use { it.write(payload) }
                    }
                    val code = connection.responseCode
                    val stream = if (code >= 400) connection.errorStream else connection.inputStream
                    val body = stream?.use { input ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= MAX_RESPONSE_BYTES) { "Extractor response exceeded the size limit." }
                            output.write(buffer, 0, count)
                        }
                        output.toString(Charsets.UTF_8.name())
                    }.orEmpty()
                    val headers = linkedMapOf<String, List<String>>()
                    connection.headerFields.forEach { (name, values) ->
                        if (name != null) headers[name] = values.orEmpty()
                    }
                    return Response(code, connection.responseMessage.orEmpty(), headers, body, connection.url.toString())
                } finally {
                    connection.disconnect()
                }
            }
        })
        initialized = true
    }

    fun inspect(url: String): NewPipeMediaInfo {
        require(DownloadRules.isHttpUrl(url)) { "A valid http or https URL is required." }
        ensureInitialized()
        val info = StreamInfo.getInfo(url)
        val duration = info.duration.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        val live = duration <= 0 && (!info.hlsUrl.isNullOrBlank() || !info.dashMpdUrl.isNullOrBlank())
        val thumbnail = info.thumbnails.firstOrNull()?.url?.takeIf { it.startsWith("https://") }
        return NewPipeMediaInfo(
            title = info.name.orEmpty(),
            uploader = info.uploaderName.orEmpty(),
            durationSeconds = duration,
            thumbnailUrl = thumbnail,
            isLive = live
        )
    }

    private const val MAX_RESPONSE_BYTES = 20 * 1024 * 1024
}

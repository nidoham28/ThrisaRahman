package com.naira.assistant.terminal.sandbox.packages

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Downloads one Alpine index or package archive to a file, checking cancellation between reads. */
internal object AlpineDownloads {
    suspend fun fetch(url: String, destination: File, onProgress: (String) -> Unit) {
        currentCoroutineContext().ensureActive()
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 30_000
            connection.readTimeout = 60_000
            onProgress("Connecting to ${connection.url.host}...")
            val code = connection.responseCode
            onProgress("HTTP $code (${connection.contentLengthLong} bytes)")
            check(code == 200) { "HTTP $code from $url" }
            connection.inputStream.use { input ->
                destination.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}

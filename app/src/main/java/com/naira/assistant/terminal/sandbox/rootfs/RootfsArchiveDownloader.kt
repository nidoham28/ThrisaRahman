package com.naira.assistant.terminal.sandbox.rootfs

import com.naira.assistant.terminal.sandbox.SandboxDistribution
import com.naira.assistant.terminal.sandbox.SandboxMirror
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Downloads the pinned rootfs archive and probes the package index of a mirror. */
internal class RootfsArchiveDownloader(
    private val openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    data class Result(val bytes: Long, val sha256: String)

    /** Tries each source of the mirror in turn; a checksum mismatch is never retried. */
    suspend fun download(
        distribution: SandboxDistribution,
        mirror: SandboxMirror,
        archive: File,
        progress: (Float?) -> Unit,
        output: (String) -> Unit,
    ): Result {
        var lastError: Exception? = null
        for (url in RootfsCatalog.archiveUrls(distribution, mirror)) {
            currentCoroutineContext().ensureActive()
            try {
                return downloadFrom(url, archive, progress, output)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                lastError = error
                output("Download attempt failed: ${error.message}\n")
                archive.delete()
                progress(null)
            }
        }
        throw lastError ?: IllegalStateException("No rootfs source configured")
    }

    private suspend fun downloadFrom(
        url: String,
        archive: File,
        progress: (Float?) -> Unit,
        output: (String) -> Unit,
    ): Result {
        val context = currentCoroutineContext()
        val connection = openConnection(URL(url))
        try {
            connection.connectTimeout = 20_000
            connection.readTimeout = 60_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept-Encoding", "identity")
            context.ensureActive()
            connection.connect()
            val code = connection.responseCode
            check(code == HttpURLConnection.HTTP_OK) { "HTTP $code fetching rootfs" }
            val length = connection.contentLengthLong
            output("Source: ${connection.url.host}${connection.url.path}\n")
            output("Expected size: ${if (length >= 0) "$length bytes" else "unknown"}\n")
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            progress(if (length > 0) 0f else null)
            CancellationInputStream(connection.inputStream, context).use { input ->
                archive.outputStream().buffered().use { outputStream ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count == -1) break
                        outputStream.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        downloaded += count
                        progress(if (length > 0) (downloaded.toFloat() / length).coerceIn(0f, 1f) else null)
                    }
                }
            }
            context.ensureActive()
            check(length < 0 || downloaded == length) {
                "Rootfs download was truncated ($downloaded of $length bytes)"
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            return Result(downloaded, actual)
        } finally {
            connection.disconnect()
        }
    }

    /** Probes the configured package index so a bad mirror is visible before the first install. */
    suspend fun verifyPackageIndex(
        distribution: SandboxDistribution,
        mirror: SandboxMirror,
        output: (String) -> Unit,
    ) {
        val url = RootfsSources.packageIndexUrl(distribution, mirror)
        currentCoroutineContext().ensureActive()
        try {
            val connection = openConnection(URL(url))
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 15_000
                connection.instanceFollowRedirects = true
                connection.requestMethod = "HEAD"
                connection.setRequestProperty("Accept-Encoding", "identity")
                val code = connection.responseCode
                val length = connection.contentLengthLong
                if (code == HttpURLConnection.HTTP_OK) {
                    output(
                        "Package index verified: HTTP 200, " +
                            (if (length >= 0) "$length bytes" else "length unknown") + ".\n",
                    )
                } else {
                    output("Warning: package index returned HTTP $code: $url\n")
                }
            } finally {
                connection.disconnect()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            output("Warning: package index check failed: ${error.message}\n")
        }
    }
}

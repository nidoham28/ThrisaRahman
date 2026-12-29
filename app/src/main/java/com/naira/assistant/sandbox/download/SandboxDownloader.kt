package com.naira.assistant.sandbox.download

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Downloads one file from equivalent mirror sources with retry, mirror fallback, HTTP Range resume
 * and content verification. A source that serves a corrupt or wrong-sized file is abandoned for
 * the next source instead of being retried.
 */
internal class SandboxDownloader(
    private val openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    suspend fun download(request: DownloadRequest): DownloadResult = withContext(Dispatchers.IO) {
        require(request.sources.isNotEmpty()) { "No download source configured" }
        val destination = request.destination
        destination.parentFile?.let { parent ->
            check(parent.isDirectory || parent.mkdirs()) { "Cannot create download directory" }
        }
        val expectedBytes = request.expectedBytes?.takeIf { it >= 0L }
        if (destination.isFile) {
            val (verified, failure) = verifyCompleted(destination, request)
            if (verified != null) {
                File(destination.parentFile, destination.name + ".part").delete()
                request.onProgress(DownloadProgress(1f, verified.bytes, verified.bytes))
                return@withContext verified
            }
            request.onLog("Discarding cached download: ${failure ?: "verification failed"}\n")
            destination.delete()
        }
        val partial = File(destination.parentFile, destination.name + ".part")
        if (expectedBytes != null && partial.isFile && partial.length() > expectedBytes) {
            partial.delete()
        }
        if (partial.isFile && expectedBytes != null && partial.length() == expectedBytes) {
            val (verified, failure) = verifyCompleted(partial, request)
            if (verified != null) {
                publish(partial, destination)
                request.onProgress(DownloadProgress(1f, verified.bytes, verified.bytes))
                return@withContext verified
            }
            request.onLog("Discarding incomplete download: ${failure ?: "verification failed"}\n")
            partial.delete()
        }

        var lastError: Exception? = null
        for (source in request.sources) {
            currentCoroutineContext().ensureActive()
            for (attempt in 1..request.attemptsPerSource) {
                currentCoroutineContext().ensureActive()
                try {
                    downloadFrom(source, partial, request)
                    val (verified, failure) = verifyCompleted(partial, request)
                    if (verified == null) {
                        partial.delete()
                        val message = failure ?: "verification failed"
                        lastError = NonRetryableDownloadException(message)
                        request.onLog("Download attempt failed: $message\n")
                        break
                    }
                    publish(partial, destination)
                    request.onProgress(DownloadProgress(1f, verified.bytes, verified.bytes))
                    return@withContext verified
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    currentCoroutineContext().ensureActive()
                    lastError = error
                    request.onProgress(null)
                    request.onLog("Download attempt failed: ${error.message}\n")
                    if (error is NonRetryableDownloadException) break
                    if (attempt < request.attemptsPerSource) {
                        val wait = request.retryDelayMillis(attempt)
                        if (wait > 0) delay(wait)
                    }
                }
            }
        }
        throw lastError ?: IllegalStateException("Download failed")
    }

    private suspend fun downloadFrom(
        source: String,
        partial: File,
        request: DownloadRequest,
    ) {
        val context = currentCoroutineContext()
        val url = URL(source)
        val connection = openConnection(url)
        // The transfer runs in its own coroutine so a cancellation can disconnect the connection
        // and unblock a socket read that has no timeout-friendly boundary.
        coroutineScope {
            val transfer = async(Dispatchers.IO) {
                try {
                    transfer(connection, url, partial, request)
                } finally {
                    try {
                        connection.disconnect()
                    } catch (_: Exception) {
                        // The connection is already being torn down.
                    }
                }
            }
            try {
                transfer.await()
            } catch (cancelled: CancellationException) {
                try {
                    connection.disconnect()
                } catch (_: Exception) {
                    // The connection is already being torn down by cancellation.
                }
                transfer.cancel()
                throw cancelled
            }
        }
    }

    private suspend fun transfer(
        connection: HttpURLConnection,
        url: URL,
        partial: File,
        request: DownloadRequest,
    ) {
        val context = currentCoroutineContext()
        connection.connectTimeout = 20_000
        connection.readTimeout = 60_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("Accept-Encoding", "identity")
        var offset = if (partial.isFile) partial.length() else 0L
        if (offset > 0) connection.setRequestProperty("Range", "bytes=$offset-")
        context.ensureActive()
        val code = connection.responseCode
        context.ensureActive()
        when {
            code == HttpURLConnection.HTTP_PARTIAL && offset > 0 -> {
                val contentRange = connection.getHeaderField("Content-Range")
                if (!contentRangeMatches(contentRange, offset)) {
                    partial.delete()
                    throw IOException("Unexpected Content-Range: ${contentRange ?: "missing"} for resume at $offset")
                }
            }
            code == HttpURLConnection.HTTP_OK -> {
                if (offset > 0) {
                    request.onLog("Source does not support resume; restarting download\n")
                    partial.delete()
                    offset = 0
                }
            }
            code == RANGE_NOT_SATISFIABLE -> {
                partial.delete()
                throw IOException("HTTP 416 resuming download")
            }
            else -> throw httpError(code, url)
        }
        val contentLength = connection.contentLengthLong
        val total = when {
            code == HttpURLConnection.HTTP_PARTIAL && contentLength >= 0 -> offset + contentLength
            contentLength >= 0 -> contentLength
            else -> request.expectedBytes
        }
        val expectedBytes = request.expectedBytes
        if (expectedBytes != null && total != null && total > 0 && total != expectedBytes) {
            partial.delete()
            throw NonRetryableDownloadException(
                "Unexpected download size: expected $expectedBytes bytes, server reports $total",
            )
        }
        request.onLog("Source: ${connection.url.host}${connection.url.path}\n")
        request.onLog("Expected size: ${if (total != null && total > 0) "$total bytes" else "unknown"}\n")
        if (offset > 0) request.onLog("Resuming at $offset bytes\n")
        val progressReporter = ProgressReporter(request.onProgress, total)
        progressReporter.report(offset)
        var downloaded = offset
        val resumed = offset > 0
        CancellationInputStream(connection.inputStream, context).use { input ->
            BufferedOutputStream(FileOutputStream(partial, resumed)).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    context.ensureActive()
                    val count = input.read(buffer)
                    if (count == -1) break
                    output.write(buffer, 0, count)
                    downloaded += count
                    progressReporter.report(downloaded)
                }
            }
        }
        context.ensureActive()
        if (contentLength >= 0 && downloaded - offset != contentLength) {
            throw IOException("Download was truncated (${downloaded - offset} of $contentLength bytes)")
        }
        if (expectedBytes != null && downloaded != expectedBytes) {
            partial.delete()
            throw NonRetryableDownloadException(
                "Download size mismatch: expected $expectedBytes bytes, got $downloaded",
            )
        }
    }

    private fun contentRangeMatches(header: String?, offset: Long): Boolean =
        header?.trim()?.startsWith("bytes $offset-") == true

    private fun httpError(code: Int, url: URL): IOException {
        val message = "HTTP $code fetching ${url.host}"
        val retryable = code == HttpURLConnection.HTTP_CLIENT_TIMEOUT ||
            code == 429 ||
            code >= 500
        return if (retryable) IOException(message) else NonRetryableDownloadException(message)
    }

    private fun verifyCompleted(file: File, request: DownloadRequest): Pair<DownloadResult?, String?> {
        if (!file.isFile) return null to "Downloaded file is missing"
        val bytes = file.length()
        val expectedBytes = request.expectedBytes
        if (expectedBytes != null && bytes != expectedBytes) {
            return null to "Download size mismatch: expected $expectedBytes bytes, got $bytes"
        }
        var sha256: String? = null
        val expectedSha = request.expectedSha256
        if (expectedSha != null) {
            sha256 = sha256(file)
            if (!sha256.equals(expectedSha, ignoreCase = true)) {
                return null to "SHA-256 verification failed: expected $expectedSha, got $sha256"
            }
        }
        val validate = request.validate
        if (validate != null) {
            val error = validate(file)
            if (error != null) return null to error
        }
        return DownloadResult(bytes, sha256) to null
    }

    private fun publish(partial: File, destination: File) {
        try {
            Files.move(
                partial.toPath(),
                destination.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(partial.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private class NonRetryableDownloadException(message: String) : IOException(message)

    /** Coalesces byte callbacks into whole-percent updates so the UI recomposes at most 101 times. */
    private class ProgressReporter(
        private val onProgress: (DownloadProgress?) -> Unit,
        private val total: Long?,
    ) {
        private val knownTotal = total?.takeIf { it > 0L }
        private var lastPercent = Int.MIN_VALUE
        private var emittedUnknown = false

        fun report(downloaded: Long) {
            if (knownTotal == null) {
                if (!emittedUnknown) {
                    emittedUnknown = true
                    onProgress(DownloadProgress(null, downloaded, null))
                }
                return
            }
            val fraction = (downloaded.toFloat() / knownTotal).coerceIn(0f, 1f)
            val percent = (fraction * 100f).toInt()
            if (percent != lastPercent) {
                lastPercent = percent
                onProgress(DownloadProgress(fraction, downloaded, knownTotal))
            }
        }
    }

    private companion object {
        const val RANGE_NOT_SATISFIABLE = 416
    }
}

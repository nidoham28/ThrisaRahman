package com.naira.assistant.sandbox.rootfs

import com.naira.assistant.sandbox.SandboxDistribution
import com.naira.assistant.sandbox.SandboxMirror
import com.naira.assistant.sandbox.download.DownloadProgress
import com.naira.assistant.sandbox.download.DownloadRequest
import com.naira.assistant.sandbox.download.SandboxDownloader
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Downloads the pinned rootfs archive and probes the package index of a mirror. */
internal class RootfsArchiveDownloader(
    openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    private val downloader = SandboxDownloader(openConnection)
    private val probe = openConnection

    /** Tries each source of the mirror in turn; a checksum mismatch is never retried. */
    suspend fun download(
        distribution: SandboxDistribution,
        mirror: SandboxMirror,
        archive: File,
        progress: (DownloadProgress?) -> Unit,
        output: (String) -> Unit,
    ): DownloadResult {
        val result = downloader.download(
            DownloadRequest(
                sources = RootfsCatalog.archiveUrls(distribution, mirror),
                destination = archive,
                expectedBytes = RootfsCatalog.archiveBytes(distribution),
                expectedSha256 = RootfsCatalog.archiveSha256(distribution),
                onProgress = progress,
                onLog = output,
            ),
        )
        return DownloadResult(result.bytes, result.sha256.orEmpty())
    }

    data class DownloadResult(val bytes: Long, val sha256: String)

    /** Probes the configured package index so a bad mirror is visible before the first install. */
    suspend fun verifyPackageIndex(
        distribution: SandboxDistribution,
        mirror: SandboxMirror,
        output: (String) -> Unit,
    ) {
        val url = RootfsSources.packageIndexUrl(distribution, mirror)
        currentCoroutineContext().ensureActive()
        try {
            val connection = probe(URL(url))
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
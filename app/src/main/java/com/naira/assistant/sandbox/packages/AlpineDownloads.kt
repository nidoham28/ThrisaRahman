package com.naira.assistant.sandbox.packages

import com.naira.assistant.sandbox.download.DownloadProgress
import com.naira.assistant.sandbox.download.DownloadRequest
import com.naira.assistant.sandbox.download.SandboxDownloader
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Host-side downloads for Alpine package operations. Host sources are HTTPS so they work under
 * Android's cleartext-traffic policy; the guest's package sources stay plain HTTP because its
 * TLS stack has no reliable CA path.
 */
internal class AlpineDownloads(
    openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    private val downloader = SandboxDownloader(openConnection)

    suspend fun fetch(
        url: String,
        destination: File,
        expectedBytes: Long? = null,
        expectedChecksum: String? = null,
        onProgress: (String) -> Unit,
        onDownloadProgress: (DownloadProgress?) -> Unit = {},
    ) {
        try {
            downloader.download(
                DownloadRequest(
                    sources = sourcesFor(url),
                    destination = destination,
                    expectedBytes = expectedBytes,
                    validate = { file ->
                        if (expectedBytes != null && file.length() != expectedBytes) {
                            "Package size mismatch: expected $expectedBytes bytes, got ${file.length()}"
                        } else {
                            ApkArchiveVerifier.mismatch(file, expectedChecksum)
                        }
                    },
                    onProgress = onDownloadProgress,
                    onLog = { onProgress(it.trimEnd('\n')) },
                ),
            )
        } finally {
            // A completed or failed transfer must never leave its percentage on screen.
            onDownloadProgress(null)
        }
    }

    /** Host downloads use HTTPS even when the guest repository URL is plain HTTP. */
    fun httpsUrl(url: String): String = when {
        url.startsWith("http://") -> "https://" + url.removePrefix("http://")
        else -> url
    }

    /** Tries the chosen mirror first, then the official Alpine CDN when the URL points at Alpine. */
    private fun sourcesFor(url: String): List<String> {
        val https = httpsUrl(url)
        val official = officialEquivalent(https) ?: return listOf(https)
        if (official == https) return listOf(https)
        return listOf(https, official)
    }

    private fun officialEquivalent(httpsUrl: String): String? {
        val uri = runCatching { URL(httpsUrl) }.getOrNull() ?: return null
        if (uri.host == "dl-cdn.alpinelinux.org") return null
        if (!uri.path.startsWith("/alpine/")) return null
        return URL("https", "dl-cdn.alpinelinux.org", uri.path).toString()
    }
}

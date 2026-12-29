package com.naira.assistant.sandbox.rootfs

import com.naira.assistant.sandbox.RootfsInstallPhase
import com.naira.assistant.sandbox.SandboxDistribution
import com.naira.assistant.sandbox.SandboxMirror
import com.naira.assistant.sandbox.download.DownloadProgress
import com.naira.assistant.sandbox.download.CancellationInputStream
import com.naira.assistant.sandbox.download.ProgressInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream

/**
 * Downloads, verifies and extracts a pinned rootfs into an empty staging directory, then configures
 * it. The manager owns publication and rollback.
 */
internal class ProotRootfsInstaller(
    openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    private val downloader = RootfsArchiveDownloader(openConnection)

    suspend fun install(
        distribution: SandboxDistribution,
        mirror: SandboxMirror,
        destination: File,
        phase: (RootfsInstallPhase) -> Unit = {},
        progress: (DownloadProgress?) -> Unit,
        output: (String) -> Unit,
    ) = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        require(!Files.isSymbolicLink(destination.toPath())) { "Rootfs staging directory must not be a symbolic link" }
        check(destination.isDirectory || destination.mkdirs()) { "Cannot create rootfs staging directory" }
        check(destination.list()?.isEmpty() == true) { "Rootfs staging directory must be empty" }
        val archive = File(destination.parentFile, "naira-sandbox-${distribution.id}-rootfs.tar.gz")
        var installed = false
        try {
            phase(RootfsInstallPhase.DOWNLOADING)
            output("Downloading ${distribution.displayName} ${distribution.versionLabel} rootfs…\n")
            val downloaded = downloader.download(distribution, mirror, archive, progress, output)
            progress(null)
            phase(RootfsInstallPhase.VERIFYING)
            val expected = RootfsCatalog.archiveSha256(distribution)
            check(downloaded.sha256 == expected) {
                "Rootfs SHA-256 verification failed: expected $expected, got ${downloaded.sha256}"
            }
            output("Verified ${downloaded.bytes} bytes; SHA-256 $expected.\n")
            phase(RootfsInstallPhase.EXTRACTING)
            output("Extracting rootfs…\n")
            val context = currentCoroutineContext()
            val archiveBytes = archive.length().coerceAtLeast(0L)
            CancellationInputStream(archive.inputStream().buffered(), context).use { input ->
                val counted = ProgressInputStream(input, archiveBytes) { bytes ->
                    val fraction = if (archiveBytes > 0L) (bytes.toFloat() / archiveBytes).coerceIn(0f, 1f) else null
                    progress(fraction?.let { DownloadProgress(it, bytes, archiveBytes) })
                }
                GZIPInputStream(counted).use { gzip ->
                    // Check cancellation for uncompressed reads too, including highly compressed files.
                    TarArchiveInputStream(CancellationInputStream(gzip, context)).use { tar ->
                        RootfsArchiveExtractor.extract(tar, destination, checkActive = { context.ensureActive() })
                    }
                }
            }
            progress(null)
            context.ensureActive()
            phase(RootfsInstallPhase.VALIDATING)
            RootfsConfigurator.configure(distribution, destination, mirror)
            context.ensureActive()
            downloader.verifyPackageIndex(distribution, mirror, output)
            context.ensureActive()
            installed = true
            output("${distribution.displayName} rootfs prepared and verified.\n")
        } finally {
            // Keep the partial/verified archive on failure so the next attempt can resume or reuse it.
            if (installed) archive.delete()
            progress(null)
        }
    }
}
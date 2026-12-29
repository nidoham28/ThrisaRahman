package com.naira.assistant.sandbox.packages

import com.naira.assistant.sandbox.SandboxManager
import com.naira.assistant.sandbox.SandboxMirror
import com.naira.assistant.sandbox.download.DownloadProgress
import java.io.File
import kotlinx.coroutines.CancellationException

/** Alpine's package flows; every guest command stays under the manager's rootfs mutation boundary. */
internal class ProotAlpinePackages(
    private val rootfsDir: File,
    private val cacheDir: File,
    mirror: SandboxMirror = SandboxMirror.OFFICIAL,
    private val execute: suspend (
        command: String,
        timeoutMs: Int,
        onOutput: ((String) -> Unit)?,
    ) -> SandboxManager.SandboxResult,
    private val downloads: AlpineDownloads = AlpineDownloads(),
) {
    var lastError: String? = null
    private val metadata = AlpinePackageMetadataStore(rootfsDir)
    private val repositories = mirror.alpineRepositories
    private val runner = PackageCommandRunner(execute)
    private val index = AlpineIndexFetcher(repositories, cacheDir, downloads)
    private val installer = AlpinePackageInstaller(rootfsDir, cacheDir, repositories, runner, downloads)

    fun prepare(forceBaseWorld: Boolean = false) {
        if (forceBaseWorld) {
            metadata.captureBaseWorld(force = true)
            metadata.writeExplicitPackages(emptySet())
        }
        metadata.ensurePackageMetadata()
    }

    fun list(): List<SandboxManager.PackageInfo> = try {
        AlpineInstalledDb.read(rootfsDir)
    } catch (error: Exception) {
        if (error is CancellationException) throw error
        lastError = error.message
        emptyList()
    }

    suspend fun install(
        name: String,
        onProgress: (String) -> Unit = {},
        onDownloadProgress: (DownloadProgress?) -> Unit = {},
    ): Boolean {
        lastError = null
        val requested = validate(name, onProgress) ?: return false
        try {
            prepare()
            val installed = metadata.readInstalledVersions()
            val (packages, providers) = index.fetch(installed.keys, onProgress, onDownloadProgress)
            if (requested !in packages) {
                // The host index is definitive when it is reachable; the guest apk can still
                // resolve a package for a repository layout the host index does not carry.
                if (installWithApk(requested, onProgress)) {
                    lastError = null
                    metadata.addExplicitPackage(requested)
                    return true
                }
                lastError = "Not found: $requested"
                onProgress("FAIL: package '$requested' not found in index")
                return false
            }
            val changes = AlpinePackageChanges.collect(listOf(requested), packages, providers, installed)
            onProgress("${changes.size} packages to install")
            if (changes.isEmpty()) {
                metadata.addExplicitPackage(requested)
                onProgress("$requested is already installed and up to date.")
                return true
            }
            recordExit(installer.apply(changes, packages, 120_000, onProgress, onDownloadProgress), "Install failed")
            // Preserve Alpine's behavior for nonzero post-install scripts: installed DB is authoritative.
            if (requested !in metadata.readInstalledVersions()) {
                if (lastError == null) lastError = "Package was not installed: $requested"
                return false
            }
            lastError = null
            metadata.addExplicitPackage(requested)
            return true
        } catch (error: Exception) {
            failure(error, onProgress)
            return false
        }
    }

    /**
     * Fallback for a package the host index does not list: lets the guest's own apk resolve,
     * download and signature-check it, which keeps dependency, virtual-package and key handling
     * correct. The host-side index resolver is the fast path because it verifies checksums and
     * shows real download percentages.
     */
    private suspend fun installWithApk(
        requested: String,
        onProgress: (String) -> Unit,
    ): Boolean {
        onProgress("Running: apk add $requested")
        run("apk add --no-progress ${ShellQuote.wrap(requested)}", 300_000, onProgress)
        if (requested in metadata.readInstalledVersions()) return true
        onProgress("apk add did not install $requested; retrying with the host downloader")
        return false
    }

    suspend fun remove(name: String, onProgress: (String) -> Unit = {}): Boolean {
        lastError = null
        val requested = validate(name, onProgress) ?: return false
        try {
            prepare()
            val installed = metadata.readInstalledVersions()
            onProgress("DB has package: ${requested in installed}")
            if (requested !in installed) {
                val explicit = metadata.readExplicitPackages().apply { remove(requested) }
                metadata.writeExplicitPackages(explicit)
                metadata.normalizeWorld(explicit)
                return true
            }
            if (metadata.isBasePackage(requested)) {
                lastError = "Refusing to remove base package: $requested"
                onProgress(lastError.orEmpty())
                return false
            }
            val previous = metadata.readExplicitPackages()
            val next = previous.toMutableSet().apply { remove(requested) }.toSet()
            metadata.writeExplicitPackages(next)
            metadata.normalizeWorld(next)
            var removed = false
            try {
                onProgress("Running: apk del $requested")
                val result = run("apk del ${ShellQuote.wrap(requested)}", 60_000, onProgress)
                removed = requested !in metadata.readInstalledVersions()
                if (!removed) {
                    lastError = result.stderr.ifBlank { result.stdout }.ifBlank { "Package was not removed: $requested" }
                    return false
                }
                metadata.normalizeWorld()
                return true
            } finally {
                if (!removed) {
                    metadata.writeExplicitPackages(previous)
                    metadata.normalizeWorld(previous)
                }
            }
        } catch (error: Exception) {
            failure(error, onProgress)
            return false
        }
    }

    suspend fun upgrade(
        onProgress: (String) -> Unit = {},
        onDownloadProgress: (DownloadProgress?) -> Unit = {},
    ): Int {
        lastError = null
        try {
            prepare()
            val installed = metadata.readInstalledVersions()
            val (packages, providers) = index.fetch(installed.keys, onProgress, onDownloadProgress)
            val targets = installed.filter { (name, version) ->
                packages[name]?.let { AlpineVersions.compare(it.version, version) > 0 } == true
            }.keys
            if (targets.isEmpty()) {
                onProgress("All packages up to date.")
                return 0
            }
            val changes = AlpinePackageChanges.collect(targets, packages, providers, installed)
            onProgress("${changes.size} packages to upgrade")
            val result = installer.apply(changes, packages, 300_000, onProgress, onDownloadProgress)
            recordExit(result, "Upgrade failed")
            metadata.normalizeWorld()
            val after = metadata.readInstalledVersions()
            val upgraded = targets.count { name ->
                val beforeVersion = installed[name]
                val afterVersion = after[name]
                beforeVersion != null && afterVersion != null && AlpineVersions.compare(afterVersion, beforeVersion) > 0
            }
            if (result.exitCode == 0 || upgraded > 0) lastError = null
            return upgraded
        } catch (error: Exception) {
            failure(error, onProgress)
            return 0
        }
    }

    private suspend fun run(
        command: String,
        timeoutMs: Int,
        onProgress: (String) -> Unit,
    ): SandboxManager.SandboxResult = runner.run(command, timeoutMs, onProgress, "apk")

    /** A failed offline install keeps its output as the error the user sees. */
    private fun recordExit(result: SandboxManager.SandboxResult, fallback: String) {
        if (result.exitCode != 0) lastError = result.stderr.ifBlank { result.stdout }.ifBlank { fallback }
    }

    private fun validate(name: String, onProgress: (String) -> Unit): String? = try {
        metadata.sanitizePackageName(name)
    } catch (error: IllegalArgumentException) {
        lastError = error.message
        onProgress("FAIL: $lastError")
        null
    }

    private fun failure(error: Exception, onProgress: (String) -> Unit) {
        if (error is CancellationException) throw error
        lastError = error.message ?: error.javaClass.simpleName
        onProgress("FAIL: $lastError")
    }
}

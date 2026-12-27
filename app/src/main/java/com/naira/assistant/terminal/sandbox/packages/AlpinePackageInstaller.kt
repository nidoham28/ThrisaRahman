package com.naira.assistant.terminal.sandbox.packages

import com.naira.assistant.terminal.sandbox.SandboxManager
import java.io.File
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Stages the archives of a resolved change set inside the guest and installs them offline. */
internal class AlpinePackageInstaller(
    private val rootfsDir: File,
    private val cacheDir: File,
    private val repositories: List<String>,
    private val runner: PackageCommandRunner,
) {
    suspend fun apply(
        changes: Set<String>,
        packages: Map<String, FullPkgEntry>,
        timeoutMs: Int,
        onProgress: (String) -> Unit,
    ): SandboxManager.SandboxResult {
        val tmpDir = File(rootfsDir, "tmp/naira-apk-${java.util.UUID.randomUUID()}")
        check(tmpDir.mkdirs()) { "Cannot create package staging directory" }
        cacheDir.mkdirs()
        val staged = mutableListOf<File>()
        try {
            for (name in changes) {
                currentCoroutineContext().ensureActive()
                val entry = packages.getValue(name)
                val version = entry.version
                val filename = "$name-$version.apk"
                val cached = File(cacheDir, filename)
                if (!cached.exists() || cached.length() == 0L) {
                    onProgress("Downloading $filename...")
                    try {
                        AlpineDownloads.fetch(
                            "${entry.repositoryBase.ifBlank { repositories.first() }}/aarch64/$filename",
                            cached,
                            onProgress,
                        )
                    } catch (error: Exception) {
                        cached.delete()
                        throw error
                    }
                }
                val destination = File(tmpDir, filename)
                staged.add(destination)
                cached.copyTo(destination, overwrite = true)
                cached.delete()
            }
            onProgress("Installing ${staged.size} packages...")
            currentCoroutineContext().ensureActive()
            return runner.run(
                "apk add --allow-untrusted --no-network ${staged.joinToString(" ") { ShellQuote.wrap("/tmp/${tmpDir.name}/${it.name}") }}",
                timeoutMs,
                onProgress,
                "apk",
            )
        } finally {
            // Only this transaction's archives are temporary; /tmp may contain user files.
            tmpDir.deleteRecursively()
        }
    }
}

package com.naira.assistant.sandbox.manager

import com.naira.assistant.sandbox.SandboxDistribution
import com.naira.assistant.sandbox.SandboxManager
import com.naira.assistant.sandbox.download.DownloadProgress
import com.naira.assistant.sandbox.packages.ProotAlpinePackages
import com.naira.assistant.sandbox.packages.ProotAptPackages
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The package flows of the terminal manager: every call runs under the rootfs mutation lock on a
 * prepared rootfs, and the backend's own [ProotAptPackages.lastError] / [ProotAlpinePackages.lastError]
 * becomes the manager's error afterwards.
 */
internal class SandboxPackageOperations(
    private val rootfs: () -> File,
    private val mutationMutex: Mutex,
    private val executeRaw: suspend (command: String, timeoutMs: Int, onOutput: ((String) -> Unit)?) -> SandboxManager.SandboxResult,
    private val recover: suspend () -> Unit,
    private val prepareAvailability: () -> Boolean,
    private val setLastError: (String?) -> Unit,
    private val appendOutput: (String) -> Unit,
    private val setDownloadProgress: (DownloadProgress?) -> Unit = {},
    /** Prepares the rootfs without recording an error; a plain listing is not a failed transaction. */
    private val prepareAvailabilityQuiet: () -> Boolean = prepareAvailability,
    /** Builds the package facade; the manager injects the Alpine cache and mirror from settings. */
    private val packagesFor: (
        rootfs: File,
        execute: suspend (
            command: String,
            timeoutMs: Int,
            onOutput: ((String) -> Unit)?,
        ) -> SandboxManager.SandboxResult,
    ) -> SandboxPackages,
) {
    private fun packages(): SandboxPackages {
        val execute: suspend (
            command: String,
            timeoutMs: Int,
            onOutput: ((String) -> Unit)?,
        ) -> SandboxManager.SandboxResult =
            { command, timeout, onOutput -> executeRaw(command, timeout, onOutput) }
        return packagesFor(rootfs(), execute)
    }

    /**
     * Runs one package call under the mutation lock. [unavailable] is the result when the sandbox
     * cannot be used; after a [transaction] the backend's error becomes the manager's last error.
     */
    private suspend fun <T> packageCall(
        unavailable: T,
        transaction: Boolean = true,
        prepare: () -> Boolean = prepareAvailability,
        action: suspend (SandboxPackages) -> T,
    ): T = withContext(Dispatchers.IO) {
        recover()
        mutationMutex.withLock {
            if (!prepare()) return@withLock unavailable
            val packages = packages()
            val result = action(packages)
            if (transaction) setLastError(packages.lastError)
            result
        }
    }

    suspend fun list(): List<SandboxManager.PackageInfo> =
        packageCall(unavailable = emptyList(), transaction = false, prepare = prepareAvailabilityQuiet) { it.list() }

    suspend fun install(name: String, onProgress: (String) -> Unit): Boolean =
        packageCall(unavailable = false) { it.install(name, onProgress, setDownloadProgress) }

    suspend fun remove(name: String): Boolean =
        packageCall(unavailable = false) { it.remove(name) { appendOutput(it) } }

    suspend fun upgrade(onProgress: (String) -> Unit): Int =
        packageCall(unavailable = 0) { it.upgrade(onProgress, setDownloadProgress) }
}
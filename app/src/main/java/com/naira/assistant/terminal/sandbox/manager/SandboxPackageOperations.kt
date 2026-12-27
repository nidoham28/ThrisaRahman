package com.naira.assistant.terminal.sandbox.manager

import android.content.Context
import com.naira.assistant.terminal.sandbox.SandboxDistribution
import com.naira.assistant.terminal.sandbox.SandboxManager
import com.naira.assistant.terminal.sandbox.SandboxMirror
import com.naira.assistant.terminal.sandbox.packages.ProotAlpinePackages
import com.naira.assistant.terminal.sandbox.packages.ProotAptPackages
import com.naira.assistant.terminal.settings.SandboxSettingsStorage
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
    private val context: Context,
    private val settings: SandboxSettingsStorage,
    private val layout: SandboxLayout,
    private val mutationMutex: Mutex,
    private val currentDistribution: () -> SandboxDistribution,
    private val executeRaw: suspend (command: String, timeoutMs: Int, onOutput: ((String) -> Unit)?) -> SandboxManager.SandboxResult,
    private val recover: suspend () -> Unit,
    private val prepareAvailability: () -> Boolean,
    private val setLastError: (String?) -> Unit,
    private val appendOutput: (String) -> Unit,
) {
    private fun packages(): SandboxPackages {
        val execute: suspend (
            command: String,
            timeoutMs: Int,
            onOutput: ((String) -> Unit)?,
        ) -> SandboxManager.SandboxResult =
            { command, timeout, onOutput -> executeRaw(command, timeout, onOutput) }
        val rootfs = layout.rootfs(currentDistribution())
        return SandboxPackages(
            usesApt = currentDistribution().usesApt,
            alpine = { ProotAlpinePackages(rootfs, context.filesDir, SandboxMirror.fromId(settings.getMirrorId()), execute) },
            apt = { ProotAptPackages(rootfs, execute) },
        )
    }

    /**
     * Runs one package call under the mutation lock. [unavailable] is the result when the sandbox
     * cannot be used; after a [transaction] the backend's error becomes the manager's last error.
     */
    private suspend fun <T> packageCall(
        unavailable: T,
        transaction: Boolean = true,
        action: suspend (SandboxPackages) -> T,
    ): T = withContext(Dispatchers.IO) {
        recover()
        mutationMutex.withLock {
            if (!prepareAvailability()) return@withLock unavailable
            val packages = packages()
            val result = action(packages)
            if (transaction) setLastError(packages.lastError)
            result
        }
    }

    suspend fun list(): List<SandboxManager.PackageInfo> =
        packageCall(unavailable = emptyList(), transaction = false) { it.list() }

    suspend fun install(name: String, onProgress: (String) -> Unit): Boolean =
        packageCall(unavailable = false) { it.install(name, onProgress) }

    suspend fun remove(name: String): Boolean =
        packageCall(unavailable = false) { it.remove(name) { appendOutput(it) } }

    suspend fun upgrade(onProgress: (String) -> Unit): Int =
        packageCall(unavailable = 0) { it.upgrade(onProgress) }
}

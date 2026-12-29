package com.naira.assistant.sandbox.manager

import com.naira.assistant.sandbox.RootfsInstallPhase
import com.naira.assistant.sandbox.SandboxDistribution
import com.naira.assistant.sandbox.SandboxMirror
import com.naira.assistant.sandbox.download.DownloadProgress
import com.naira.assistant.sandbox.files.SandboxPathResolver
import com.naira.assistant.sandbox.files.SandboxTreeDeletion
import com.naira.assistant.sandbox.rootfs.ProotRootfsInstaller
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Installs a distribution into its staging directory, verifies it and publishes it in one move,
 * never leaving the staging directory behind. The caller holds the rootfs mutation lock.
 */
internal class RootfsInstallation(
    private val layout: SandboxLayout,
    private val binaries: SandboxBinaries,
    private val installer: ProotRootfsInstaller,
    private val sharedStorageHostDir: () -> File?,
) {
    /**
     * Returns false when a complete sandbox is already installed, as judged by [alreadyComplete],
     * and true after a fresh installation. Failures throw; the staging directory is removed either way.
     */
    suspend fun install(
        distribution: SandboxDistribution,
        mirror: SandboxMirror,
        alreadyComplete: () -> Boolean,
        phase: (RootfsInstallPhase) -> Unit,
        progress: (DownloadProgress?) -> Unit,
        output: (String) -> Unit,
    ): Boolean {
        val destination = layout.rootfs(distribution)
        val staging = layout.staging(distribution)
        try {
            if (destination.exists()) {
                check(alreadyComplete()) { "Existing sandbox is incomplete; reset this distribution before reinstalling" }
                return false
            }
            SandboxTreeDeletion.delete(staging)
            check(staging.mkdirs()) { "Cannot create sandbox staging directory" }
            installer.install(distribution, mirror, staging, phase = phase, progress = progress, output = output)
            phase(RootfsInstallPhase.VALIDATING)
            val paths = SandboxPathResolver(
                staging, layout.homeMountDir, layout.homeMountPath, layout.sharedStorageMountPath, sharedStorageHostDir,
            )
            check(paths.resolvePath("/bin/sh").isFile) { "Installed sandbox has no shell" }
            output("Shell verified: /bin/sh\n")
            check(binaries.linkerExists(distribution, paths)) { "Installed sandbox has no dynamic linker" }
            output("Dynamic linker verified.\n")
            paths.ensureSandboxMountTargets()
            currentCoroutineContext().ensureActive()
            Files.move(staging.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE)
            return true
        } finally {
            try {
                withContext(NonCancellable) { SandboxTreeDeletion.delete(staging) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                output("Cannot remove rootfs staging directory: ${error.message}\n")
            }
        }
    }
}
package com.naira.assistant.sandbox.manager

import com.naira.assistant.sandbox.SandboxManager
import com.naira.assistant.sandbox.SandboxMirror
import com.naira.assistant.sandbox.download.DownloadProgress
import com.naira.assistant.sandbox.packages.ProotAlpinePackages
import com.naira.assistant.sandbox.packages.ProotAptPackages
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The package flows must never nest the rootfs mutation lock, and a plain listing must not record
 * an error: a stalled or failed state after a completed operation kept the terminal screen stuck
 * showing "Downloading…" / "Preparing…".
 */
class SandboxPackageOperationsTest {

    private val rootfs = File("/tmp/naira-rootfs-test")

    private fun stub(
        onList: () -> List<SandboxManager.PackageInfo> = { emptyList() },
        onInstall: suspend (onDownloadProgress: (DownloadProgress?) -> Unit) -> Boolean = { true },
    ): SandboxPackages {
        val noGuests: suspend (String, Int, ((String) -> Unit)?) -> SandboxManager.SandboxResult =
            { _, _, _ -> SandboxManager.SandboxResult("", "", 0) }
        return object : SandboxPackages(
            usesApt = true,
            alpine = { ProotAlpinePackages(rootfs, rootfs, SandboxMirror.OFFICIAL, noGuests) },
            apt = { ProotAptPackages(rootfs, noGuests) },
        ) {
            override fun list(): List<SandboxManager.PackageInfo> = onList()

            override suspend fun install(
                name: String,
                onProgress: (String) -> Unit,
                onDownloadProgress: (DownloadProgress?) -> Unit,
            ): Boolean = onInstall(onDownloadProgress)
        }
    }

    private fun operations(
        mutex: Mutex,
        prepareResult: Boolean = true,
        prepareQuietResult: Boolean = true,
        progress: MutableList<DownloadProgress?> = mutableListOf(),
        packages: () -> SandboxPackages,
    ): Pair<SandboxPackageOperations, MutableList<String>> {
        val errors = mutableListOf<String>()
        val ops = SandboxPackageOperations(
            rootfs = { rootfs },
            mutationMutex = mutex,
            executeRaw = { _, _, _ -> SandboxManager.SandboxResult("", "", 0) },
            recover = {},
            prepareAvailability = {
                if (!prepareResult) errors.add("rootfs not ready")
                prepareResult
            },
            setLastError = {},
            appendOutput = {},
            setDownloadProgress = { progress.add(it) },
            prepareAvailabilityQuiet = {
                if (!prepareQuietResult) errors.add("quiet prepare failed")
                prepareQuietResult
            },
            packagesFor = { _, _ -> packages() },
        )
        return ops to errors
    }

    @Test
    fun `listing takes the mutation lock once and returns the packages`() = runBlocking {
        val mutex = Mutex()
        val (ops, errors) = operations(mutex) {
            stub(onList = { listOf(SandboxManager.PackageInfo(name = "python3", version = "3.12")) })
        }

        val packages = withTimeout(5_000) { ops.list() }

        assertEquals(listOf("python3"), packages.map { it.name })
        assertFalse("The lock must be released after a listing", mutex.isLocked)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun `a listing on an unavailable rootfs returns an empty list without recording an error`() = runBlocking {
        val mutex = Mutex()
        var listed = false
        val (ops, _) = operations(mutex, prepareQuietResult = false) {
            stub(onList = { listed = true; emptyList() })
        }

        val packages = withTimeout(5_000) { ops.list() }

        assertTrue(packages.isEmpty())
        assertFalse("An unavailable rootfs must not be listed", listed)
        assertFalse(mutex.isLocked)
    }

    @Test
    fun `an unavailable rootfs fails an install and keeps the lock free`() = runBlocking {
        val mutex = Mutex()
        val (ops, errors) = operations(mutex, prepareResult = false) {
            stub(onInstall = { error("an unavailable rootfs must not run a package manager") })
        }

        val ok = withTimeout(5_000) { ops.install("python3") {} }

        assertFalse(ok)
        assertFalse("An early return must still release the lock", mutex.isLocked)
        assertTrue(errors.contains("rootfs not ready"))
    }

    @Test
    fun `a completed install clears the download progress it reported`() = runBlocking {
        val mutex = Mutex()
        val progress = mutableListOf<DownloadProgress?>()
        val (ops, _) = operations(mutex, progress = progress) {
            stub(onInstall = { onDownloadProgress ->
                onDownloadProgress(DownloadProgress(0.4f, 40L, 100L))
                onDownloadProgress(null)
                true
            })
        }

        val ok = withTimeout(5_000) { ops.install("python3") {} }

        assertTrue(ok)
        // A stale percentage after a finished transfer is what kept the progress bar on screen.
        assertNull(progress.lastOrNull())
        assertEquals(2, progress.size)
        assertFalse(mutex.isLocked)
    }
}

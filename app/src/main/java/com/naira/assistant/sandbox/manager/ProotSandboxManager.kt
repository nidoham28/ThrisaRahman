package com.naira.assistant.sandbox.manager

import android.content.Context
import com.naira.assistant.sandbox.RootfsInstallPhase
import com.naira.assistant.sandbox.SandboxDistribution
import com.naira.assistant.sandbox.SandboxManager
import com.naira.assistant.sandbox.SandboxMirror
import com.naira.assistant.sandbox.SandboxNativeBinaries
import com.naira.assistant.sandbox.download.DownloadProgress
import com.naira.assistant.sandbox.files.SandboxFileEditor.fileEdit
import com.naira.assistant.sandbox.files.SandboxFileReader.fileRead
import com.naira.assistant.sandbox.files.SandboxFileSearch.fileGlob
import com.naira.assistant.sandbox.files.SandboxFileSearch.fileGrep
import com.naira.assistant.sandbox.files.SandboxFileWriter.fileWrite
import com.naira.assistant.sandbox.files.SandboxPathResolver
import com.naira.assistant.sandbox.files.SandboxStorageUsage
import com.naira.assistant.sandbox.files.SandboxTreeDeletion
import com.naira.assistant.sandbox.jobs.SandboxJobStore
import com.naira.assistant.sandbox.packages.ProotAlpinePackages
import com.naira.assistant.sandbox.packages.ProotAptPackages
import com.naira.assistant.sandbox.process.ProotProcessRunner
import com.naira.assistant.sandbox.process.SandboxProcessRunner
import com.naira.assistant.sandbox.rootfs.ProotRootfsInstaller
import com.naira.assistant.sandbox.rootfs.RootfsConfigurator
import com.naira.assistant.presentation.terminal.settings.SandboxSettingsStorage
import com.naira.assistant.presentation.terminal.tool.result.ShellFileEdit
import com.naira.assistant.presentation.terminal.tool.result.ShellFileEditResult
import com.naira.assistant.presentation.terminal.tool.result.ShellFileReadResult
import com.naira.assistant.presentation.terminal.tool.result.ShellGrepOptions
import com.naira.assistant.presentation.terminal.tool.result.ShellGrepResult
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The PRoot implementation of [SandboxManager]; it owns the rootfs mutation lock everything runs under. */
class ProotSandboxManager internal constructor(
    private val context: Context,
    private val settings: SandboxSettingsStorage,
    rootfsInstaller: ProotRootfsInstaller,
) : SandboxManager {
    constructor(context: Context, settings: SandboxSettingsStorage) : this(context, settings, ProotRootfsInstaller())

    // One authority serializes rootfs selection, commands and filesystem/package mutations.
    private val mutationMutex = Mutex()
    private val layout = SandboxLayout(context)
    private val selection = SandboxDistributionStore(layout.selectionFile, layout.selectionTemporary)
    private val sharedStorage = SharedStorageMount(context, settings, layout.sharedStorageMountPath)
    private val binaries = SandboxBinaries(layout)
    private val installation = RootfsInstallation(layout, binaries, rootfsInstaller, sharedStorage::hostDir)
    private val messages = SandboxMessages(context)
    private val operations: SandboxOperationState = SandboxOperationState { message ->
        lastError = message
        operations.emitSnackbar(messages.error(message))
    }

    private val _distribution = MutableStateFlow(selection.read())
    override val distribution: StateFlow<SandboxDistribution> = _distribution.asStateFlow()
    private val _packageList = MutableStateFlow<List<SandboxManager.PackageInfo>>(emptyList())
    override val packageList = _packageList.asStateFlow()
    override val terminalOutput = operations.terminalOutput
    override val isBusy = operations.isBusy
    override val isInstallingRootfs = operations.isInstallingRootfs
    override val downloadProgress = operations.downloadProgress
    override val rootfsPhase = operations.rootfsPhase
    override val packageOperation = operations.packageOperation
    override val snackbarMessage = operations.snackbarMessage
    override var pendingPkgName = ""
    override var lastError: String? = null

    private fun resolver(distribution: SandboxDistribution = _distribution.value): SandboxPathResolver {
        // Decided once per operation, and only when a /mnt/shared path asks: a file walk resolves
        // thousands of guest paths, while a shell or linker check should never need Android.
        val hostDir = lazy { sharedStorage.hostDir() }
        return SandboxPathResolver(
            layout.rootfs(distribution), layout.homeMountDir, layout.homeMountPath, layout.sharedStorageMountPath,
        ) { hostDir.value }
    }

    private fun runner(distribution: SandboxDistribution = _distribution.value) =
        ProotProcessRunner(context, layout.rootfs(distribution), layout.homeMountDir, sharedStorage::hostDir)

    private val shellJobs by lazy {
        SandboxJobStore(
            layout.jobsDir, mutationMutex,
            processBuilder = { command, workdir ->
                check(prepareAvailability()) { lastError ?: "Sandbox not installed" }
                runner().builder(command, workdir)
            },
            recoverProcess = { identity -> runner().interruptOrphan(identity) },
        )
    }

    private val packageOperations: SandboxPackageOperations by lazy {
        SandboxPackageOperations(
            rootfs = { layout.rootfs(_distribution.value) },
            mutationMutex = mutationMutex,
            executeRaw = { command, timeoutMs, onOutput -> executeRaw(command, timeoutMs = timeoutMs, onOutput = onOutput) },
            recover = { shellJobs.recover() },
            prepareAvailability = { prepareAvailability() },
            setLastError = { lastError = it },
            appendOutput = { operations.appendOutput("$it\n") },
            setDownloadProgress = { operations.setDownloadProgress(it) },
            prepareAvailabilityQuiet = { prepareAvailability(recordError = false) },
            packagesFor = { rootfs, execute ->
                SandboxPackages(
                    usesApt = _distribution.value.usesApt,
                    alpine = {
                        ProotAlpinePackages(rootfs, context.filesDir, SandboxMirror.fromId(settings.getMirrorId()), execute)
                    },
                    apt = { ProotAptPackages(rootfs, execute) },
                )
            },
        )
    }

    override suspend fun selectDistribution(distribution: SandboxDistribution): Boolean = withContext(Dispatchers.IO) {
        if (distribution == _distribution.value) return@withContext true
        // One Linux environment per device: its packages, home and tool paths are built around the
        // selected distribution, so switching would require reinstalling everything. Reset the
        // installed environment first if the user wants a different distribution.
        if (isAvailableSync()) {
            lastError = messages.distributionBusy()
            return@withContext false
        }
        try {
            shellJobs.whileIdle {
                check(mutationMutex.tryLock()) { "Sandbox files are in use" }
                try {
                    operations.exclusive {
                        check(operations.isIdle()) { "Sandbox operation is in progress" }
                        selection.write(distribution)
                        _packageList.value = emptyList()
                        operations.clearOutput()
                        pendingPkgName = ""
                        lastError = null
                        _distribution.value = distribution
                    }
                } finally {
                    mutationMutex.unlock()
                }
            }
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            lastError = if (error is IllegalStateException) messages.distributionBusy() else error.message
            false
        }
    }

    override fun isAvailableSync(): Boolean {
        val selected = _distribution.value
        return layout.rootfs(selected).isDirectory &&
            binaries.shellExists(selected, resolver(selected)) &&
            binaries.linkerExists(selected, resolver(selected))
    }

    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        if (!SandboxNativeBinaries.arePresent(context)) {
            lastError = "The PRoot terminal binaries are only available for arm64-v8a devices."
            return@withContext false
        }
        shellJobs.recover()
        // A status refresh must not overwrite the failure from the action it observes.
        mutationMutex.withLock { prepareAvailability(recordError = false) }
    }

    /** Caller holds the mutation boundary, including these small legacy repair writes. */
    private fun prepareAvailability(recordError: Boolean = true): Boolean {
        fun unavailable(message: String): Boolean {
            if (recordError) lastError = message
            return false
        }
        val selected = _distribution.value
        if (!layout.rootfs(selected).isDirectory) return unavailable("Sandbox rootfs not installed")
        if (!binaries.ensureShell(selected, resolver(selected))) return unavailable("/bin/sh missing")
        if (!binaries.linkerExists(selected, resolver())) return unavailable("Sandbox dynamic linker missing")
        RootfsRepairs.apply(selected, layout.rootfs(selected), resolver())
        return true
    }

    override suspend fun install(): Boolean = install(notifyFailure = false)

    private suspend fun install(notifyFailure: Boolean): Boolean = withContext(Dispatchers.IO) {
        shellJobs.recover()
        mutationMutex.withLock {
            val selected = _distribution.value
            lastError = null
            try {
                check(SandboxNativeBinaries.arePresent(context)) {
                    "The PRoot terminal binaries are only available for arm64-v8a devices."
                }
                installation.install(
                    selected, SandboxMirror.fromId(settings.getMirrorId()),
                    alreadyComplete = { isAvailableSync() },
                    phase = { operations.setPhase(it) },
                    progress = { operations.setDownloadProgress(it) },
                    output = { operations.appendOutput(it) },
                )
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val message = error.message ?: error.javaClass.simpleName
                lastError = message
                operations.appendOutput("Installation failed: $message\n")
                if (notifyFailure) emitSnackbar(messages.error(message))
                false
            }
        }
    }

    override fun installRootfs() {
        operations.launch(installing = true) {
            operations.clearOutput()
            operations.setDownloadProgress(null)
            operations.setPhase(RootfsInstallPhase.DOWNLOADING)
            _packageList.value = emptyList()
            if (install(notifyFailure = true)) refreshPackageList()
        }
    }

    override fun cancelOperation() {
        operations.cancel()
    }

    override fun clearOutput() {
        operations.clearOutput()
    }

    override fun installPackage(name: String) = operations.launch {
        operations.clearOutput()
        operations.setPackageOperation("Installing $name")
        val ok = packageInstall(name) { operations.appendOutput("$it\n") }
        refreshPackageList()
        operations.appendOutput(if (ok) "✓ Done\n" else "✗ Failed\n")
        emitSnackbar(if (ok) messages.installed(name) else messages.installFailed(name))
    }

    override fun removePackage(name: String) = operations.launch {
        operations.clearOutput()
        operations.setPackageOperation("Removing $name")
        val ok = packageDelete(name)
        refreshPackageList()
        emitSnackbar(if (ok) messages.removed(name) else messages.removeFailed(name))
    }

    override fun upgradePackages() = operations.launch {
        operations.clearOutput()
        operations.setPackageOperation("Upgrading packages")
        val upgraded = packageUpgrade { operations.appendOutput("$it\n") }
        refreshPackageList()
        emitSnackbar(when {
            lastError != null -> messages.upgradeFailed()
            upgraded > 0 -> messages.upgraded(upgraded)
            else -> messages.nothingUpgraded()
        })
    }

    override suspend fun applyMirror(mirror: SandboxMirror): Boolean = withContext(Dispatchers.IO) {
        shellJobs.recover()
        mutationMutex.withLock {
            if (!prepareAvailability()) return@withLock false
            try {
                RootfsConfigurator.configureSources(_distribution.value, layout.rootfs(_distribution.value), mirror)
                lastError = null
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                lastError = error.message ?: error.javaClass.simpleName
                false
            }
        }
    }

    private fun emitSnackbar(message: String): Unit = operations.emitSnackbar(message)

    override suspend fun refreshPackageList() = withContext(Dispatchers.IO) {
        shellJobs.recover()
        // SandboxPackageOperations.list() already runs under the rootfs mutation lock on a
        // prepared rootfs. Wrapping it in the same (non-reentrant) lock here deadlocked the
        // operation coroutine after every successful install or package change.
        _packageList.value = packageOperations.list()
    }

    override suspend fun reset(): Boolean = shellJobs.reset {
        val previous = operations.beginReset()
        previous.coroutineContext[Job]?.join()
        operations.markResetting()
        mutationMutex.withLock {
            try {
                SandboxTreeDeletion.delete(layout.rootfs(_distribution.value))
                operations.clearOutput()
                _packageList.value = emptyList()
                lastError = null
                emitSnackbar(messages.resetDone())
                true
            } catch (error: Exception) {
                lastError = error.message
                emitSnackbar(messages.resetFailed())
                false
            } finally {
                operations.finishReset()
            }
        }
    }

    // ------------------------------------------------------------------ shell jobs and commands

    private suspend fun executeRaw(
        command: String,
        workdir: String = layout.homeMountPath,
        timeoutMs: Int = 30000,
        onOutput: ((String) -> Unit)? = null,
    ): SandboxManager.SandboxResult {
        return try {
            // Called by package commands that already hold mutationMutex for their whole run.
            SandboxProcessRunner.execute(
                builder = { runner().builder(command, workdir) },
                timeoutMs = timeoutMs,
                onOutput = onOutput,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            SandboxManager.SandboxResult("", error.message ?: "proot failed", -1)
        }
    }

    override suspend fun executeCommand(command: String, workdir: String, timeoutMs: Int): SandboxManager.SandboxResult =
        withContext(Dispatchers.IO) {
            shellJobs.recover()
            mutationMutex.withLock {
                if (!prepareAvailability()) return@withLock SandboxManager.SandboxResult("", "Sandbox not installed", -1)
                executeRaw(command, workdir.ifBlank { layout.homeMountPath }, timeoutMs)
            }
        }

    override suspend fun startJob(command: String, workdir: String, timeoutMs: Int, description: String): String {
        check(isAvailableSync()) { "Sandbox not installed" }
        return shellJobs.start(command, workdir, timeoutMs, description)
    }
    override suspend fun listJobs(offset: Int, limit: Int): String = shellJobs.list(offset, limit)
    override suspend fun getJob(jobId: String): String = shellJobs.get(jobId)
    override suspend fun stopJob(jobId: String): String = shellJobs.stop(jobId)
    override suspend fun acknowledgeJob(jobId: String): String = shellJobs.acknowledge(jobId)
    override suspend fun stopAllJobs(): Int = shellJobs.stopAll()

    // ------------------------------------------------------------------ sandbox files

    override fun getSandboxHomeDir() = layout.homeMountDir
    override fun resolveHostFile(path: String) = resolver().resolvePath(path)
    override fun resolveHostFile(path: String, distribution: SandboxDistribution): File =
        resolver(distribution).resolvePath(path)

    override fun sharedStoragePath(): String? = sharedStorage.pathOrNull()

    override suspend fun fileRead(path: String, offset: Long, limit: Long): ShellFileReadResult =
        resolver().fileRead(path, offset, limit)

    override suspend fun fileWrite(path: String, content: String, expectedSha256: String): String? {
        shellJobs.recover()
        return mutationMutex.withLock { resolver().fileWrite(path, content, expectedSha256) }
    }

    override suspend fun fileGlob(pattern: String, basePath: String, depth: Int?): Pair<List<String>, Boolean> =
        resolver().fileGlob(pattern, basePath, layout.homeMountPath, depth)

    override suspend fun fileGrep(
        pattern: String,
        basePath: String,
        fileGlob: String,
        options: ShellGrepOptions,
    ): Result<ShellGrepResult> =
        resolver().fileGrep(pattern, basePath, layout.homeMountPath, fileGlob, options)

    override suspend fun fileEdit(path: String, edits: List<ShellFileEdit>, expectedSha256: String): ShellFileEditResult {
        shellJobs.recover()
        return mutationMutex.withLock { resolver().fileEdit(path, edits, expectedSha256) }
    }

    // ------------------------------------------------------------------ packages

    override suspend fun installedPackages(): List<SandboxManager.PackageInfo> = packageOperations.list()

    override suspend fun packageInstall(packageName: String, onProgress: (String) -> Unit): Boolean =
        packageOperations.install(packageName, onProgress)

    override suspend fun packageDelete(packageName: String): Boolean = packageOperations.remove(packageName)

    override suspend fun packageUpgrade(onProgress: (String) -> Unit): Int = packageOperations.upgrade(onProgress)

    override suspend fun getDiskUsageMB(): Long = withContext(Dispatchers.IO) {
        SandboxStorageUsage.privateBytes(layout.rootfs(_distribution.value), layout.homeMountDir) / (1024 * 1024)
    }
}

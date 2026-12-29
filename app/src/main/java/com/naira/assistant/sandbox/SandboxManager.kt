package com.naira.assistant.sandbox

import com.naira.assistant.presentation.terminal.tool.result.ShellFileEdit
import com.naira.assistant.presentation.terminal.tool.result.ShellFileEditResult
import com.naira.assistant.presentation.terminal.tool.result.ShellFileReadResult
import com.naira.assistant.presentation.terminal.tool.result.ShellGrepOptions
import com.naira.assistant.presentation.terminal.tool.result.ShellGrepResult
import com.naira.assistant.sandbox.download.DownloadProgress
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface SandboxManager {

    /** Device-local active userland; existing installations default to Alpine. */
    val distribution: StateFlow<SandboxDistribution>

    /** Select without installing. Refuses active work and preserves every installed rootfs. */
    suspend fun selectDistribution(distribution: SandboxDistribution): Boolean

    /** Real-time terminal output stream for install/uninstall operations. */
    val terminalOutput: StateFlow<String>

    /** Live package list — updated automatically after install/remove. */
    val packageList: StateFlow<List<PackageInfo>>

    /** Process-local buffered one-shot messages for install/remove/upgrade/reset outcomes. */
    val snackbarMessage: Flow<String>

    /** Load installed packages (call on UI init after confirming available). */
    suspend fun refreshPackageList()

    /** Whether an install/uninstall operation is in progress. */
    val isBusy: StateFlow<Boolean>

    /** Whether the base-rootfs install (download + extract) is currently running.
     *  Held on the manager so the UI can leave and re-enter the page without losing state. */
    val isInstallingRootfs: StateFlow<Boolean>

    /** Progress of the base rootfs install (download, verify, extract) in 0f..1f, or null when
     *  not running or when the total size is unknown. */
    val downloadProgress: StateFlow<DownloadProgress?>

    /** Current rootfs install stage, or null when no install is running. */
    val rootfsPhase: StateFlow<RootfsInstallPhase?>

    /** Short label of the package operation in progress (for example "Installing python3"), or null. */
    val packageOperation: StateFlow<String?>

    /** Fire-and-forget base-rootfs install (download + extract). Runs on the manager's
     *  own scope so it survives navigation; observe [isInstallingRootfs] / [downloadProgress]. */
    fun installRootfs()

    /** Cancels the rootfs install or package operation that is currently running. */
    fun cancelOperation() = Unit

    /** Clears the retained output log shown on the terminal screen. */
    fun clearOutput() = Unit

    /** Rewrite the installed guest's package sources for [mirror] after a source change. */
    suspend fun applyMirror(mirror: SandboxMirror): Boolean = false

    /** Last typed package name — persisted across navigation. */
    var pendingPkgName: String

    /** Fire-and-forget package install. Runs on internal scope, survives navigation. */
    fun installPackage(name: String)

    /** Fire-and-forget package removal. */
    fun removePackage(name: String)

    /** Fire-and-forget package upgrade for all installed packages. */
    fun upgradePackages()

    /** Human-readable error from the last check, if any. */
    val lastError: String?

    /** Fast synchronous check — does the selected rootfs minimally exist? Returns immediately. */
    fun isAvailableSync(): Boolean

    /** Whether the sandbox rootfs is installed and ready. */
    suspend fun isAvailable(): Boolean

    /** Download, verify and install the selected rootfs without replacing existing data. */
    suspend fun install(): Boolean

    /** Execute a shell command inside the sandbox via proot. */
    suspend fun executeCommand(
        command: String,
        workdir: String = "",
        timeoutMs: Int = 30000
    ): SandboxResult

    /** Admit a retained shell job; its runtime limit is independent of any client's wait budget. */
    suspend fun startJob(command: String, workdir: String, timeoutMs: Int, description: String): String =
        throw UnsupportedOperationException("Durable shell jobs are unavailable in this flavor")

    suspend fun listJobs(offset: Int, limit: Int): String =
        throw UnsupportedOperationException("Durable shell jobs are unavailable in this flavor")

    suspend fun getJob(jobId: String): String =
        throw UnsupportedOperationException("Durable shell jobs are unavailable in this flavor")

    /** Stop the process tree and wait for its output and retained state to settle. */
    suspend fun stopJob(jobId: String): String =
        throw UnsupportedOperationException("Durable shell jobs are unavailable in this flavor")

    /** Record result delivery without deleting the retained job or its output. */
    suspend fun acknowledgeJob(jobId: String): String =
        throw UnsupportedOperationException("Durable shell jobs are unavailable in this flavor")

    /** Stop every running shell job and return how many were running. */
    suspend fun stopAllJobs(): Int =
        throw UnsupportedOperationException("Durable shell jobs are unavailable in this flavor")

    /**
     * Guest path where the device's shared storage is mounted, or null while the terminal is
     * confined to the sandbox. Null whenever the user keeps Sandbox on or has not granted storage
     * access, and in a flavor that has no sandbox.
     */
    fun sharedStoragePath(): String? = null

    /** Read a bounded file slice and return transport-neutral metadata. */
    suspend fun fileRead(path: String, offset: Long = 0, limit: Long = 0): ShellFileReadResult

    /**
     * Write a file into the sandbox filesystem. Returns null on success. A non-blank
     * [expectedSha256] must match the current file or nothing is written.
     */
    suspend fun fileWrite(path: String, content: String, expectedSha256: String = ""): String?

    /**
     * List files matching a glob pattern within the sandbox.
     * depth: null = recurse fully (legacy behavior); >= 1 = at most that many
     * directory levels below basePath; 0 = unlimited recursion.
     */
    suspend fun fileGlob(
        pattern: String,
        basePath: String = "",
        depth: Int? = null,
    ): Pair<List<String>, Boolean>

    /** Grep for a regex pattern within sandbox files. */
    suspend fun fileGrep(
        pattern: String,
        basePath: String = "",
        fileGlob: String = "",
        options: ShellGrepOptions = ShellGrepOptions(),
    ): Result<ShellGrepResult>

    /** Apply ordered edits atomically within the sandbox mutation boundary; all or nothing. */
    suspend fun fileEdit(
        path: String,
        edits: List<ShellFileEdit>,
        expectedSha256: String = "",
    ): ShellFileEditResult

    /** Install using the terminal environment's package manager (apt). */
    suspend fun packageInstall(packageName: String, onProgress: (String) -> Unit = {}): Boolean

    /** Upgrade all installed packages to latest repo versions. Returns upgrade count. */
    suspend fun packageUpgrade(onProgress: (String) -> Unit = {}): Int

    /** List packages installed in the terminal environment. */
    suspend fun installedPackages(): List<PackageInfo>

    /** Remove a package from the terminal environment. */
    suspend fun packageDelete(packageName: String): Boolean

    /** Approximate private rootfs + home regular-file usage in MiB, excluding shared storage. */
    suspend fun getDiskUsageMB(): Long

    /** Delete the selected rootfs after settling jobs; keep home, other systems and job history. */
    suspend fun reset(): Boolean

    /** Physical directory mounted as /home/naira, or null if not available. */
    fun getSandboxHomeDir(): File?

    /**
     * Physical file for a sandbox path, resolved with the same mount and traversal rules as the
     * file tools. Null when the flavor has no sandbox; throws when the path is outside every mount.
     */
    fun resolveHostFile(path: String): File? = null

    /** Resolve a retained document against its original distribution, independent of current selection. */
    fun resolveHostFile(path: String, distribution: SandboxDistribution): File? = null

    // ── Nested types ───────────────────────────────────────

    data class SandboxResult(
        val stdout: String,
        val stderr: String,
        val exitCode: Int,
        val warning: String? = null,
    )

    data class GrepMatch(
        val path: String,
        val line: Int,
        val content: String
    )

    data class PackageInfo(
        val name: String,
        val version: String = "",
        val sizeBytes: Long = 0,
        val description: String = ""
    )
}

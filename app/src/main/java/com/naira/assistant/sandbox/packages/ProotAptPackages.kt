package com.naira.assistant.sandbox.packages

import com.naira.assistant.sandbox.SandboxManager
import com.naira.assistant.sandbox.download.DownloadProgress
import com.naira.assistant.sandbox.files.SandboxPathResolver
import java.io.File
import kotlinx.coroutines.CancellationException

/** Package transactions run inside the manager's existing rootfs mutation boundary. */
internal class ProotAptPackages(
    private val rootfsDir: File,
    private val execute: suspend (
        command: String,
        timeoutMs: Int,
        onOutput: ((String) -> Unit)?,
    ) -> SandboxManager.SandboxResult,
) {
    var lastError: String? = null

    private val paths = SandboxPathResolver(rootfsDir, rootfsDir, "", "") { null }
    private val runner = PackageCommandRunner(execute)
    private val apt = "env DEBIAN_FRONTEND=noninteractive DEBCONF_NONINTERACTIVE_SEEN=true " +
        "UCF_FORCE_CONFFOLD=1 NEEDRESTART_MODE=l LC_ALL=C apt-get " +
        "-o Dpkg::Use-Pty=0 -o DPkg::Options::=--force-confdef " +
        "-o DPkg::Options::=--force-confold -o APT::Sandbox::User=root " +
        "-o APT::Get::AutomaticRemove=false"

    fun prepare() = AptPackageBase.prepare(rootfsDir)

    fun list(): List<SandboxManager.PackageInfo> = try {
        DpkgStatus.readInstalled(rootfsDir).map { it.info }
    } catch (error: Exception) {
        if (error is CancellationException) throw error
        lastError = error.message ?: "Cannot read dpkg status"
        emptyList()
    }

    suspend fun install(
        name: String,
        onProgress: (String) -> Unit = {},
        onDownloadProgress: (DownloadProgress?) -> Unit = {},
    ): Boolean {
        lastError = null
        val requested = validate(name, onProgress) ?: return false
        return try {
            prepare()
            if (!update(onProgress)) return false
            val operand = AptPackageNames.operand(requested)
            val available = execute(
                "env LC_ALL=C apt-cache show --no-all-versions -- ${ShellQuote.wrap(operand)}", 60_000, null,
            )
            val exact = available.stdout.lineSequence().any {
                it.startsWith("Package:") && it.substringAfter(':').trim() == requested.substringBefore(':')
            }
            if (available.exitCode != 0 || !exact) {
                return fail(available, "Package not found: $requested", onProgress)
            }
            val result = run(
                "--assume-yes --no-remove install -- ${ShellQuote.wrap(operand)}",
                300_000,
                onProgress,
                onDownloadProgress,
            )
            if (result.exitCode != 0) return fail(result, "Install failed", onProgress)
            if (DpkgStatus.readInstalled(rootfsDir).none { AptPackageNames.matches(requested, it.info.name) }) {
                lastError = "Package was not installed: $requested"
                onProgress("FAIL: $lastError")
                return false
            }
            true
        } catch (error: Exception) {
            failure(error, onProgress)
            false
        }
    }

    suspend fun remove(name: String, onProgress: (String) -> Unit = {}): Boolean {
        lastError = null
        val requested = validate(name, onProgress) ?: return false
        return try {
            prepare()
            val installed = DpkgStatus.readInstalled(rootfsDir, includeUnconfigured = true)
            if (installed.none { AptPackageNames.matches(requested, it.info.name) }) return true
            val baseFile = paths.resolvePath("/etc/naira/apt-base-packages")
            val base = if (baseFile.isFile) baseFile.readLines().toSet() else emptySet()
            val protectedPackages = installed.filter { it.essential || it.info.name in base }.map { it.info.name }.toSet()
            if (protectedPackages.any { AptPackageNames.matches(requested, it) }) {
                lastError = "Refusing to remove base or essential package: $requested"
                onProgress("FAIL: $lastError")
                return false
            }
            // apt may remove reverse dependencies. Check its complete plan against the base userland.
            val plan = run("--simulate remove -- ${ShellQuote.wrap(AptPackageNames.operand(requested))}", 60_000, onProgress)
            if (plan.exitCode != 0) return fail(plan, "Cannot resolve removal", onProgress)
            val removals = plan.stdout.lineSequence().filter { it.startsWith("Remv ") }
                .map { it.removePrefix("Remv ").substringBefore(' ') }.toSet()
            if (removals.none { AptPackageNames.matches(requested, it) }) {
                lastError = "Cannot verify removal plan for: $requested"
                onProgress("FAIL: $lastError")
                return false
            }
            val blocked = removals.filter { removal -> protectedPackages.any { AptPackageNames.matches(removal, it) } }
            if (blocked.isNotEmpty()) {
                lastError = "Removal would remove base or essential packages: ${blocked.joinToString(", ")}"
                onProgress("FAIL: $lastError")
                return false
            }
            val result = run("--assume-yes remove -- ${ShellQuote.wrap(AptPackageNames.operand(requested))}", 300_000, onProgress)
            if (result.exitCode != 0) return fail(result, "Removal failed", onProgress)
            if (DpkgStatus.readInstalled(rootfsDir, includeUnconfigured = true).any { AptPackageNames.matches(requested, it.info.name) }) {
                lastError = "Package was not removed: $requested"
                onProgress("FAIL: $lastError")
                return false
            }
            true
        } catch (error: Exception) {
            failure(error, onProgress)
            false
        }
    }

    /** A partial transaction reports its observed version changes and retains its failure in lastError. */
    suspend fun upgrade(
        onProgress: (String) -> Unit = {},
        onDownloadProgress: (DownloadProgress?) -> Unit = {},
    ): Int {
        lastError = null
        val before = try {
            prepare()
            DpkgStatus.readInstalled(rootfsDir).associate { it.info.name to it.info.version }
        } catch (error: Exception) {
            failure(error, onProgress)
            return 0
        }
        try {
            if (!update(onProgress)) return 0
            val result = run(
                "--assume-yes --no-remove upgrade",
                600_000,
                onProgress,
                onDownloadProgress,
            )
            if (result.exitCode != 0) fail(result, "Upgrade failed", onProgress)
        } catch (error: Exception) {
            failure(error, onProgress)
        }
        return try {
            DpkgStatus.readInstalled(rootfsDir, includeUnconfigured = true).count { entry ->
                val previous = before[entry.info.name]
                previous != null && previous != entry.info.version
            }
        } catch (error: Exception) {
            failure(error, onProgress)
            0
        }
    }

    private suspend fun update(onProgress: (String) -> Unit): Boolean {
        onProgress("Fetching package index...")
        // apt otherwise accepts stale indexes after some acquisition failures with exit code zero.
        val result = run("-o APT::Update::Error-Mode=any update", 300_000, onProgress)
        return result.exitCode == 0 || fail(result, "Package index update failed", onProgress)
    }

    private suspend fun run(
        arguments: String,
        timeoutMs: Int,
        onProgress: (String) -> Unit,
        onDownloadProgress: (DownloadProgress?) -> Unit = {},
    ): SandboxManager.SandboxResult {
        val result = runner.run("$apt $arguments", timeoutMs, { line ->
            val percent = AptProgress.percent(line)
            if (percent != null) {
                onDownloadProgress(DownloadProgress(percent / 100f, totalBytes = 100L, downloadedBytes = percent.toLong()))
            } else {
                onProgress(line)
            }
        }, "apt-get")
        onDownloadProgress(null)
        return result
    }

    private fun fail(result: SandboxManager.SandboxResult, fallback: String, onProgress: (String) -> Unit): Boolean {
        lastError = result.stderr.ifBlank { result.stdout }.ifBlank { "$fallback (exit ${result.exitCode})" }
        onProgress("FAIL: $lastError")
        return false
    }

    private fun failure(error: Exception, onProgress: (String) -> Unit) {
        if (error is CancellationException) throw error
        lastError = error.message ?: error.javaClass.simpleName
        onProgress("FAIL: $lastError")
    }

    private fun validate(name: String, onProgress: (String) -> Unit): String? {
        val trimmed = AptPackageNames.valid(name)
        if (trimmed != null) return trimmed
        lastError = "Invalid package name: $name"
        onProgress("FAIL: $lastError")
        return null
    }
}

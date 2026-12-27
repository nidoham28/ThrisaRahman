package com.naira.assistant.terminal.sandbox.packages

import com.naira.assistant.terminal.sandbox.SandboxManager
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Runs one package-manager command in the guest and streams its output as whole lines. */
internal class PackageCommandRunner(
    private val execute: suspend (
        command: String,
        timeoutMs: Int,
        onOutput: ((String) -> Unit)?,
    ) -> SandboxManager.SandboxResult,
) {
    /**
     * [tool] names the package manager for the exit-code line, for example `apk` or `apt-get`.
     * Forwarding each output line as it arrives is what turns the terminal from a post-run dump
     * into a live log.
     */
    suspend fun run(
        command: String,
        timeoutMs: Int,
        onProgress: (String) -> Unit,
        tool: String,
    ): SandboxManager.SandboxResult {
        // A cancelled mutation must not start a guest process at all.
        currentCoroutineContext().ensureActive()
        val lines = SandboxOutputLines(onProgress)
        val result = try {
            execute(command, timeoutMs, lines::accept)
        } finally {
            lines.flush()
        }
        onProgress("$tool exit code: ${result.exitCode}")
        return result
    }
}

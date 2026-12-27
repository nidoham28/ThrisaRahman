package com.naira.assistant.presentation.terminal.tool

import com.naira.assistant.sandbox.SandboxManager
import com.naira.assistant.presentation.terminal.tool.result.json.ShellToolJson
import kotlinx.coroutines.CancellationException

/**
 * Runs one action against the installed sandbox, converting unavailability and exceptions into
 * the tool's JSON error envelope.
 */
internal object TerminalSession {

    suspend fun withManager(
        action: String,
        managerProvider: () -> SandboxManager?,
        block: suspend (SandboxManager) -> String,
    ): String {
        val manager = managerProvider()
            ?: return ShellToolJson.error(action, "The local terminal is unavailable. ${TerminalSetupGuidance.UNSUPPORTED_DEVICE}")
        if (!manager.isAvailable()) {
            return ShellToolJson.error(action, TerminalSetupGuidance.message(manager.lastError))
        }
        return try {
            block(manager)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            ShellToolJson.error(action, error.message ?: "Terminal action failed")
        }
    }
}

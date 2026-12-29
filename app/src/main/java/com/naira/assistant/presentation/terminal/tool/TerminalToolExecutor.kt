package com.naira.assistant.presentation.terminal.tool

import android.content.Context
import com.naira.assistant.sandbox.SandboxManager
import com.naira.assistant.sandbox.SandboxRuntime
import com.naira.assistant.presentation.terminal.tool.result.ShellLimits
import com.naira.assistant.presentation.terminal.tool.result.json.ShellToolJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * Routes one independent terminal tool (`shell_*` or `file_*`) into the on-device PRoot sandbox
 * (ported from Agora's Local Sandbox shell/file tools).
 *
 * Each tool returns Agora's JSON envelope; the model receives the plain-text rendering from
 * [TerminalModelText.render], while the JSON envelope stays structured for the chat UI.
 */
object TerminalToolExecutor {

    /** Runs one terminal tool against the process-shared sandbox. */
    suspend fun execute(toolName: String, rawArgs: JsonObject, context: Context): TerminalOutcome =
        executeWith(toolName, rawArgs) { managerOrNull(context.applicationContext) }

    /**
     * Runs one terminal tool and returns both forms of the result:
     * - [TerminalOutcome.envelope] is the structured JSON the UI parses;
     * - [TerminalOutcome.modelText] is the plain-text view the model receives.
     *
     * [managerProvider] yields the installed sandbox or null where none can exist; tests inject a
     * fake manager here instead of the Android-backed one.
     */
    internal suspend fun executeWith(
        toolName: String,
        rawArgs: JsonObject,
        managerProvider: () -> SandboxManager?,
    ): TerminalOutcome {
        val action = TerminalAction.fromWireName(toolName)
            ?: return invalidToolOutcome(toolName)
        val args = try {
            TerminalCallBudget.json.decodeFromJsonElement(TerminalManagementArgs.serializer(), rawArgs)
        } catch (error: Exception) {
            val message = ShellToolJson.error(toolName, "Invalid arguments: ${error.message}")
            return TerminalOutcome(envelope = message, modelText = message)
        }
        val argumentsJson = rawArgs.toString()
        val wireName = action.wireName
        val envelope = try {
            withCallBudget(TerminalCallBudget.CALL_TIMEOUT_MS, wireName) {
                dispatch(action, args, rawArgs, managerProvider)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            ShellToolJson.error(wireName, error.message ?: "Terminal action failed")
        }
        return TerminalOutcome(
            envelope = envelope,
            modelText = TerminalModelText.render(wireName, argumentsJson, envelope),
        )
    }

    /** Kept for tests that pin the timeout contract through a single named action. */
    internal suspend fun executeWith(
        rawArgs: JsonObject,
        managerProvider: () -> SandboxManager?,
    ): TerminalOutcome {
        val action = (rawArgs["action"] as? kotlinx.serialization.json.JsonPrimitive)?.content
            ?: return invalidToolOutcome("terminal")
        return executeWith(action, rawArgs, managerProvider)
    }

    /** A budget that runs out is a result, not a cancellation; the tests pin that behavior. */
    internal suspend fun terminalCallTimeout(timeoutMs: Long, action: String, block: suspend () -> String): String =
        withCallBudget(timeoutMs, action, block)

    private fun managerOrNull(context: Context): SandboxManager? =
        runCatching { SandboxRuntime.manager(context) }.getOrNull()

    /** Says why the sandbox cannot run a command and what the user does about it. */
    internal fun unavailableMessage(detail: String?): String = TerminalSetupGuidance.message(detail)

    private suspend fun dispatch(
        action: TerminalAction,
        args: TerminalManagementArgs,
        rawArgs: Map<String, JsonElement>,
        managerProvider: () -> SandboxManager?,
    ): String = when (action) {
        TerminalAction.shell_list -> TerminalShellList.envelope(managerProvider())
        TerminalAction.shell_exec -> shellExec(args, managerProvider)
        TerminalAction.shell_job_list -> TerminalSession.withManager("shell_job_list", managerProvider) { manager ->
            manager.listJobs((args.offset ?: 0).coerceAtLeast(0), (args.limit ?: 10).coerceIn(1, 100))
        }
        TerminalAction.shell_job_get -> {
            val jobId = args.job_id?.takeIf(String::isNotBlank)
            if (jobId == null) ShellToolJson.error("shell_job_get", "job_id is required")
            else TerminalSession.withManager("shell_job_get", managerProvider) { manager -> manager.getJob(jobId) }
        }
        TerminalAction.shell_job_wait -> shellJobWait(args, managerProvider)
        TerminalAction.shell_job_stop -> {
            val jobId = args.job_id?.takeIf(String::isNotBlank)
            if (jobId == null) ShellToolJson.error("shell_job_stop", "job_id is required")
            else TerminalSession.withManager("shell_job_stop", managerProvider) { manager -> manager.stopJob(jobId) }
        }
        TerminalAction.file_read -> TerminalFileActions.read(args, rawArgs, managerProvider)
        TerminalAction.file_write -> TerminalFileActions.write(args, managerProvider)
        TerminalAction.file_edit -> TerminalFileActions.edit(args, rawArgs, managerProvider, multi = false)
        TerminalAction.file_multi_edit -> TerminalFileActions.edit(args, rawArgs, managerProvider, multi = true)
        TerminalAction.file_glob -> TerminalFileActions.glob(args, managerProvider)
        TerminalAction.file_grep -> TerminalFileActions.grep(args, managerProvider)
    }

    private suspend fun shellExec(
        args: TerminalManagementArgs,
        managerProvider: () -> SandboxManager?,
    ): String {
        val command = args.command.orEmpty()
        if (command.isBlank()) return ShellToolJson.error("shell_exec", "command is required")
        if (command.toByteArray(Charsets.UTF_8).size > ShellLimits.COMMAND_MAX_BYTES) {
            return ShellToolJson.error("shell_exec", "command exceeds 64KB limit")
        }
        val workdir = args.workdir.orEmpty()
        if (workdir.toByteArray(Charsets.UTF_8).size > ShellLimits.WORKDIR_MAX_BYTES) {
            return ShellToolJson.error("shell_exec", "workdir exceeds 32KB limit")
        }
        val background = args.background == true
        val timeoutMax = if (background) TerminalCallBudget.BACKGROUND_JOB_MAX_MS else TerminalCallBudget.FOREGROUND_WAIT_MAX_MS
        // A background job gets the full runtime budget unless the caller narrows it; the model's
        // omitted timeout must not silently cap a long job at the 30s foreground wait.
        val defaultTimeout = if (background) TerminalCallBudget.BACKGROUND_JOB_MAX_MS else TERMINAL_DEFAULT_WAIT_MILLIS
        val timeoutMs = (args.timeout_ms ?: defaultTimeout)
            .coerceIn(TerminalCallBudget.MIN_WAIT_JOB_MS, timeoutMax)
        val description = args.description.orEmpty()

        return TerminalSession.withManager("shell_exec", managerProvider) { manager ->
            val envelope = if (background) {
                manager.startJob(command, workdir, timeoutMs, description)
            } else {
                TerminalJobWaiter.foregroundExec(manager, command, workdir, timeoutMs, description)
            }
            TerminalStorageNote.attach(envelope, TerminalStorageNote.note(manager, command))
        }
    }

    private suspend fun shellJobWait(
        args: TerminalManagementArgs,
        managerProvider: () -> SandboxManager?,
    ): String {
        val jobId = args.job_id?.takeIf(String::isNotBlank)
            ?: return ShellToolJson.error("shell_job_wait", "job_id is required")
        val timeoutMs = (args.timeout_ms ?: TERMINAL_DEFAULT_WAIT_MILLIS)
            .coerceIn(TerminalCallBudget.MIN_WAIT_JOB_MS, TerminalCallBudget.FOREGROUND_WAIT_MAX_MS)
        return TerminalSession.withManager("shell_job_wait", managerProvider) { manager ->
            TerminalJobWaiter.waitOnJob(manager, jobId, timeoutMs)
        }
    }

    private fun invalidToolOutcome(toolName: String): TerminalOutcome {
        val message = ShellToolJson.error(
            toolName,
            "Unknown terminal tool '$toolName'. Use shell_list, shell_exec, shell_job_*, file_*.",
        )
        return TerminalOutcome(envelope = message, modelText = message)
    }
}

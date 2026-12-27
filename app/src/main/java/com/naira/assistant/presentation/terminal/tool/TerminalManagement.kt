package com.naira.assistant.presentation.terminal.tool

import android.content.Context
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The on-device PRoot terminal tool: name, description, schema, availability, approval gate and
 * execution all live here. [TerminalToolExecutor] performs the actual sandbox call.
 */
object TerminalManagement : ToolManagement() {

    override val name: String = TERMINAL_MANAGEMENT_TOOL_NAME

    override val description: String =
        "Runs Linux shell commands and manages durable jobs and files inside Naira's on-device sandbox with bounded paged output. Use when the user asks to run a terminal or Linux command, install or inspect a package, list/read/edit/search files for programming or diagnostics, or manage a long-running sandbox command. Start with action=shell_list when unsure: it reports whether the Linux environment is installed. If it is not installed, tell the user to install it at $TERMINAL_SETUP_PATH and stop; retrying other actions cannot work before that. Valid actions: shell_list, shell_exec, shell_job_list, shell_job_get, shell_job_wait, shell_job_stop, file_read, file_write, file_edit, file_multi_edit, file_glob, file_grep. Sandbox paths are absolute guest paths such as /home/naira; the shell_list access field says what is reachable: sandbox keeps every action inside the sandbox, and full also mounts the device's shared storage at the reported shared_storage path. Do not use for ordinary notes, calendar, reminders, or phone UI actions, and never for Android root or system changes. Do not re-run a command that was started as a durable job; inspect it with shell_job_get or shell_job_wait instead. Never claim work succeeded unless the result shows it."

    override val parameters: ToolParameters = ToolParameters(
        properties = mapOf(
            "action" to ToolProperty(
                "string",
                "Terminal capability to run. One of: " +
                    TerminalAction.entries.joinToString(", ") { it.name } + ".",
            ),
            "command" to ToolProperty("string", "Shell command to execute for shell_exec (max 64KB)."),
            "workdir" to ToolProperty("string", "Optional working directory inside the sandbox; defaults to /home/naira."),
            "timeout_ms" to ToolProperty("integer", "For shell_exec/shell_job_wait: wait budget in milliseconds (default 30000, max 295000). For background shell_exec: total runtime cap."),
            "background" to ToolProperty("boolean", "For shell_exec: start a durable background job and return its job_id immediately."),
            "description" to ToolProperty("string", "Optional short summary of this shell call."),
            "job_id" to ToolProperty("string", "Durable job id for shell_job_get, shell_job_wait, or shell_job_stop."),
            "offset" to ToolProperty("integer", "For file_read: byte offset; for shell_job_list: zero-based page offset."),
            "limit" to ToolProperty("integer", "For file_read: byte limit (max 1MB). For shell_job_list: max jobs per page (default 10, max 100)."),
            "path" to ToolProperty("string", "Absolute sandbox file or directory path."),
            "start_line" to ToolProperty("integer", "Optional 1-based start line for file_read line mode."),
            "max_lines" to ToolProperty("integer", "Optional max lines for file_read line mode (default 200, max 5000)."),
            "content" to ToolProperty("string", "UTF-8 content to write for file_write (max 1MB)."),
            "old_string" to ToolProperty("string", "Exact text to find for file_edit."),
            "new_string" to ToolProperty("string", "Replacement text for file_edit (may be empty to delete)."),
            "replace_all" to ToolProperty("boolean", "Optional (default false) for file_edit: replace all occurrences."),
            "edits" to ToolProperty(
                type = "array",
                description = "Ordered replacements for file_multi_edit (1 to 100 operations).",
                items = ToolProperty(
                    type = "object",
                    description = "One replacement operation.",
                    properties = mapOf(
                        "old_string" to ToolProperty("string", "Exact non-empty text to find."),
                        "new_string" to ToolProperty("string", "Replacement text (may be empty to delete)."),
                        "replace_all" to ToolProperty("boolean", "Optional (default false): replace all occurrences."),
                    ),
                    required = listOf("old_string", "new_string"),
                ),
            ),
            "expected_sha256" to ToolProperty("string", "Optional expected current SHA-256 (hex); nothing is written on mismatch."),
            "pattern" to ToolProperty("string", "Glob or regular expression pattern for file_glob and file_grep."),
            "glob" to ToolProperty("string", "Optional glob filter for file_grep file names."),
            "case_insensitive" to ToolProperty("boolean", "Optional (default false) for file_grep: case-insensitive match."),
            "context" to ToolProperty("integer", "Optional context lines before and after each file_grep match (0-10)."),
            "depth" to ToolProperty("integer", "Optional max directory depth for file_glob: 1 = base only, 0 = unlimited."),
            "head_lines" to ToolProperty("integer", "Optional: return only the first N output lines of shell_exec."),
            "tail_lines" to ToolProperty("integer", "Optional: return only the last N output lines of shell_exec."),
        ),
        required = listOf("action"),
    )

    override val settingsPermissionRequired: Boolean = true

    override val ioBound: Boolean = true

    override val executionTimeoutMillis: Long = TERMINAL_MANAGEMENT_TOOL_TIMEOUT_MILLIS

    override fun approvalRequired(args: JsonObject): String? =
        terminalApprovalRequired(name, args)

    override fun isAvailable(environment: ToolEnvironment): Boolean =
        TerminalOffer.availability(environment.appContext) == TerminalAvailability.AVAILABLE

    override fun unavailableGuidance(environment: ToolEnvironment): String? =
        TerminalOffer.unavailableGuidance(environment.appContext)

    override fun unavailableExecutionMessage(environment: ToolEnvironment): String {
        val guidance = TerminalOffer.unavailableGuidance(environment.appContext)
        return if (guidance != null) {
            "The local terminal is unavailable. $guidance"
        } else {
            "The local terminal is unavailable."
        }
    }

    override suspend fun execute(args: JsonObject, environment: ToolEnvironment): ToolExecutionResult {
        val outcome = TerminalToolExecutor.execute(args, environment.appContext)
        val response = runCatching {
            Json.parseToJsonElement(outcome.envelope) as? JsonObject
        }.getOrNull() ?: buildJsonObject { put("result", outcome.envelope) }
        return ToolExecutionResult(response = response, text = outcome.modelText)
    }
}

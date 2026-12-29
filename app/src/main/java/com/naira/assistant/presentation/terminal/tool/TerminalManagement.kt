package com.naira.assistant.presentation.terminal.tool

import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.managedTool
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The on-device PRoot terminal tools: each shell and file capability is its own independent tool
 * with its own schema, description, approval gate and handler. [TerminalToolExecutor] performs
 * the actual sandbox call.
 */
object TerminalManagement : ToolManagement() {

    override val tools: List<ManagedTool> = listOf(
        tool(
            action = TerminalAction.shell_list,
            description = "Reports whether the on-device Linux environment is installed, which distribution it is, and what storage is reachable inside the sandbox. Start here when unsure about the terminal. If installed is false, tell the user to install it at $TERMINAL_SETUP_PATH and stop.",
            parameters = ToolParameters(),
        ),
        tool(
            action = TerminalAction.shell_exec,
            description = "Runs a Linux shell command inside Naira's on-device sandbox and returns its bounded output and exit code. Use when the user asks to run a shell or Linux command for programming, package inspection, or diagnostics. Paths are absolute guest paths such as /home/naira. A command whose wait budget expires keeps running as a durable job: inspect it with shell_job_get or shell_job_wait instead of re-running it. Never claim a command succeeded unless the result shows it.",
            parameters = ToolParameters(
                properties = mapOf(
                    "command" to ToolProperty("string", "Shell command to execute (max 64KB)."),
                    "workdir" to ToolProperty("string", "Optional working directory inside the sandbox; defaults to /home/naira."),
                    "timeout_ms" to ToolProperty("integer", "Wait budget in milliseconds (default 30000, max 295000); for background runs, the total runtime cap."),
                    "background" to ToolProperty("boolean", "Start a durable background job and return its job_id immediately."),
                    "description" to ToolProperty("string", "Optional short summary of this shell call."),
                    "head_lines" to ToolProperty("integer", "Optional: return only the first N output lines."),
                    "tail_lines" to ToolProperty("integer", "Optional: return only the last N output lines."),
                ),
                required = listOf("command"),
            ),
        ),
        tool(
            action = TerminalAction.shell_job_list,
            description = "Lists durable terminal jobs with their job IDs, states, and commands. Use when the user asks what background shell jobs are running or recent.",
            parameters = ToolParameters(
                properties = mapOf(
                    "offset" to ToolProperty("integer", "Zero-based page offset."),
                    "limit" to ToolProperty("integer", "Maximum jobs per page (1-100; default 10)."),
                ),
            ),
        ),
        tool(
            action = TerminalAction.shell_job_get,
            description = "Reads the current state and output of one durable terminal job by job_id. Use a job_id returned by shell_exec with background=true or shell_job_list.",
            parameters = ToolParameters(
                properties = mapOf(
                    "job_id" to ToolProperty("string", "Durable job id."),
                    "head_lines" to ToolProperty("integer", "Optional: return only the first N output lines."),
                    "tail_lines" to ToolProperty("integer", "Optional: return only the last N output lines."),
                ),
                required = listOf("job_id"),
            ),
        ),
        tool(
            action = TerminalAction.shell_job_wait,
            description = "Waits on one durable terminal job until it finishes or the wait budget expires. Use the same job_id returned by shell_exec with background=true or shell_job_list; on expiry the job keeps running and the result says how long it has been running.",
            parameters = ToolParameters(
                properties = mapOf(
                    "job_id" to ToolProperty("string", "Durable job id."),
                    "timeout_ms" to ToolProperty("integer", "Wait budget in milliseconds (default 30000, max 295000)."),
                    "head_lines" to ToolProperty("integer", "Optional: return only the first N output lines."),
                    "tail_lines" to ToolProperty("integer", "Optional: return only the last N output lines."),
                ),
                required = listOf("job_id"),
            ),
        ),
        tool(
            action = TerminalAction.shell_job_stop,
            description = "Stops one running durable terminal job by job_id. Use only when the user asks to stop a job or it must be cancelled; the job's job_id comes from shell_exec, shell_job_list, or shell_job_get.",
            parameters = ToolParameters(
                properties = mapOf("job_id" to ToolProperty("string", "Durable job id.")),
                required = listOf("job_id"),
            ),
        ),
        tool(
            action = TerminalAction.file_read,
            description = "Reads a bounded slice of a file inside the sandbox, in byte mode or numbered line mode. Use when the user asks to open or inspect a sandbox file. Sandbox paths are absolute guest paths such as /home/naira/notes.txt.",
            parameters = ToolParameters(
                properties = mapOf(
                    "path" to ToolProperty("string", "Absolute sandbox file path."),
                    "offset" to ToolProperty("integer", "Optional byte offset."),
                    "limit" to ToolProperty("integer", "Optional byte limit (max 1MB)."),
                    "start_line" to ToolProperty("integer", "Optional 1-based start line for line mode."),
                    "max_lines" to ToolProperty("integer", "Optional max lines for line mode (default 200, max 5000)."),
                ),
                required = listOf("path"),
            ),
        ),
        tool(
            action = TerminalAction.file_write,
            description = "Writes UTF-8 content to a file inside the sandbox, optionally guarded by the file's current SHA-256. Use when the user asks to create or overwrite a sandbox file. Paths are absolute guest paths such as /home/naira/notes.txt.",
            parameters = ToolParameters(
                properties = mapOf(
                    "path" to ToolProperty("string", "Absolute sandbox file path."),
                    "content" to ToolProperty("string", "UTF-8 content to write (max 1MB)."),
                    "expected_sha256" to ToolProperty("string", "Optional expected current SHA-256 (hex); nothing is written on mismatch."),
                ),
                required = listOf("path", "content"),
            ),
        ),
        tool(
            action = TerminalAction.file_edit,
            description = "Replaces one exact text match inside a sandbox file and returns numbered snippets around the change. Use when the user asks to change a small part of a sandbox file. Read the file first; old_string must match exactly and new_string may be empty to delete.",
            parameters = ToolParameters(
                properties = mapOf(
                    "path" to ToolProperty("string", "Absolute sandbox file path."),
                    "old_string" to ToolProperty("string", "Exact text to find."),
                    "new_string" to ToolProperty("string", "Replacement text (may be empty to delete)."),
                    "replace_all" to ToolProperty("boolean", "Optional (default false): replace all occurrences."),
                    "expected_sha256" to ToolProperty("string", "Optional expected current SHA-256 (hex); nothing is written on mismatch."),
                ),
                required = listOf("path", "old_string", "new_string"),
            ),
        ),
        tool(
            action = TerminalAction.file_multi_edit,
            description = "Applies ordered replacements to one sandbox file in a single atomic edit and returns snippets around the changes. Use when the user asks for several changes to one file. Read the file first; provide edits as an array of old_string/new_string/replace_all objects.",
            parameters = ToolParameters(
                properties = mapOf(
                    "path" to ToolProperty("string", "Absolute sandbox file path."),
                    "edits" to ToolProperty(
                        type = "array",
                        description = "Ordered replacements (1 to 100 operations).",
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
                ),
                required = listOf("path", "edits"),
            ),
        ),
        tool(
            action = TerminalAction.file_glob,
            description = "Finds files inside the sandbox matching a glob pattern. Use when the user asks to locate files by name or path. Paths are absolute guest paths such as /home/naira.",
            parameters = ToolParameters(
                properties = mapOf(
                    "pattern" to ToolProperty("string", "Glob pattern to match."),
                    "path" to ToolProperty("string", "Optional absolute sandbox directory to search; defaults to /home/naira."),
                    "depth" to ToolProperty("integer", "Optional max directory depth: 1 = base only, 0 = unlimited."),
                ),
                required = listOf("pattern"),
            ),
        ),
        tool(
            action = TerminalAction.file_grep,
            description = "Searches file contents inside the sandbox for a regular expression. Use when the user asks to find text in files. Results are bounded and paths are relative to the search root.",
            parameters = ToolParameters(
                properties = mapOf(
                    "pattern" to ToolProperty("string", "Regular expression pattern to search for."),
                    "path" to ToolProperty("string", "Optional absolute sandbox directory to search; defaults to /home/naira."),
                    "glob" to ToolProperty("string", "Optional glob filter for file names."),
                    "case_insensitive" to ToolProperty("boolean", "Optional (default false): case-insensitive match."),
                    "context" to ToolProperty("integer", "Optional context lines before and after each match (0-10)."),
                ),
                required = listOf("pattern"),
            ),
        ),
    )

    private fun tool(
        action: TerminalAction,
        description: String,
        parameters: ToolParameters,
    ): ManagedTool {
        val name = action.wireName
        return managedTool(
            name = name,
            description = description,
            parameters = parameters,
            settingsPermissionRequired = true,
            ioBound = true,
            executionTimeoutMillis = TERMINAL_MANAGEMENT_TOOL_TIMEOUT_MILLIS,
            approvalRequired = { args -> terminalApprovalRequired(name, args) },
            isAvailable = { environment ->
                TerminalOffer.availability(environment.appContext) == TerminalAvailability.AVAILABLE
            },
            unavailableGuidance = { environment ->
                TerminalOffer.unavailableGuidance(environment.appContext)
            },
            unavailableExecutionMessage = { environment ->
                val guidance = TerminalOffer.unavailableGuidance(environment.appContext)
                if (guidance != null) {
                    "The local terminal is unavailable. $guidance"
                } else {
                    "The local terminal is unavailable."
                }
            },
            execute = { args, environment ->
                executeTerminal(name, args, environment)
            },
        )
    }

    private suspend fun executeTerminal(
        toolName: String,
        args: JsonObject,
        environment: ToolEnvironment,
    ): ToolExecutionResult {
        val outcome = TerminalToolExecutor.execute(toolName, args, environment.appContext)
        val response = runCatching {
            Json.parseToJsonElement(outcome.envelope) as? JsonObject
        }.getOrNull() ?: buildJsonObject { put("result", outcome.envelope) }
        return ToolExecutionResult(response = response, text = outcome.modelText)
    }
}

package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toolBlueprint
import com.naira.assistant.tool.domain.universalToolDescription
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val TERMINAL_MANAGEMENT_TOOL_NAME = "terminal_management"

/** Runtime budget for one terminal tool call; job waits clamp below this so results can return. */
const val TERMINAL_MANAGEMENT_TOOL_TIMEOUT_MILLIS = 330_000L

/** Wait budget used when the model omits `timeout_ms` for `shell_exec` or `shell_job_wait`. */
const val TERMINAL_DEFAULT_WAIT_MILLIS = 30_000

/** Where the Linux environment is installed; surfaced by the tool when the sandbox is not ready. */
const val TERMINAL_SETUP_PATH = "Settings → Terminal → Manage Terminal → Install"

@Suppress("EnumEntryName")
@Serializable
enum class TerminalAction {
    // Shell and durable jobs (Agora "shell_*" tools).
    @SerialName("shell_list") shell_list,
    @SerialName("shell_exec") shell_exec,
    @SerialName("shell_job_list") shell_job_list,
    @SerialName("shell_job_get") shell_job_get,
    @SerialName("shell_job_wait") shell_job_wait,
    @SerialName("shell_job_stop") shell_job_stop,

    // Files inside the sandbox (Agora "file_*" tools).
    @SerialName("file_read") file_read,
    @SerialName("file_write") file_write,
    @SerialName("file_edit") file_edit,
    @SerialName("file_multi_edit") file_multi_edit,
    @SerialName("file_glob") file_glob,
    @SerialName("file_grep") file_grep,
}

/** The action name exactly as the model sends and receives it. */
val TerminalAction.wireName: String
    get() = when (this) {
        TerminalAction.shell_list -> "shell_list"
        TerminalAction.shell_exec -> "shell_exec"
        TerminalAction.shell_job_list -> "shell_job_list"
        TerminalAction.shell_job_get -> "shell_job_get"
        TerminalAction.shell_job_wait -> "shell_job_wait"
        TerminalAction.shell_job_stop -> "shell_job_stop"
        TerminalAction.file_read -> "file_read"
        TerminalAction.file_write -> "file_write"
        TerminalAction.file_edit -> "file_edit"
        TerminalAction.file_multi_edit -> "file_multi_edit"
        TerminalAction.file_glob -> "file_glob"
        TerminalAction.file_grep -> "file_grep"
    }

/**
 * Actions that run commands or change sandbox files. Each needs the user's on-screen approval
 * before it runs; the remaining actions only read.
 *
 * This is the single source of truth for the chat agent's approval prompt and for callers that
 * cannot ask the user, so the two can never disagree about what is gated.
 */
val TerminalAction.needsUserApproval: Boolean
    get() = when (this) {
        TerminalAction.shell_exec,
        TerminalAction.file_write,
        TerminalAction.file_edit,
        TerminalAction.file_multi_edit,
        TerminalAction.shell_job_stop -> true

        TerminalAction.shell_list,
        TerminalAction.shell_job_list,
        TerminalAction.shell_job_get,
        TerminalAction.shell_job_wait,
        TerminalAction.file_read,
        TerminalAction.file_glob,
        TerminalAction.file_grep -> false
    }

/**
 * The wire name of the terminal action in [call] that must be approved on screen, or null when
 * [call] is not a terminal call or only reads.
 *
 * Arguments that do not decode count as needing approval: a command that cannot be inspected is
 * never run unchecked.
 */
fun terminalApprovalRequired(call: FunctionCall): String? {
    if (call.name != TERMINAL_MANAGEMENT_TOOL_NAME) return null
    val args = runCatching {
        terminalJson.decodeFromJsonElement(TerminalManagementArgs.serializer(), call.args)
    }.getOrNull() ?: return "action"
    return args.action.wireName.takeIf { args.action.needsUserApproval }
}

private val terminalJson = Json { ignoreUnknownKeys = true }

@Serializable
data class TerminalFileEditArgs(
    @property:LLMDescription("Exact non-empty text to find.")
    @SerialName("old_string")
    val oldString: String,
    @property:LLMDescription("Replacement text (may be empty to delete).")
    @SerialName("new_string")
    val newString: String,
    @property:LLMDescription("Optional (default false): replace all occurrences.")
    @SerialName("replace_all")
    val replaceAll: Boolean = false,
)

@Serializable
data class TerminalManagementArgs(
    @property:LLMDescription("Terminal capability to run.")
    val action: TerminalAction,
    @property:LLMDescription("Shell command to execute for shell_exec (max 64KB).")
    val command: String? = null,
    @property:LLMDescription("Optional working directory inside the sandbox; defaults to /home/naira.")
    val workdir: String? = null,
    @property:LLMDescription("For shell_exec/shell_job_wait: wait budget in milliseconds (default 30000, max 295000). For background shell_exec: total runtime cap.")
    val timeout_ms: Int? = null,
    @property:LLMDescription("For shell_exec: start a durable background job and return its job_id immediately.")
    val background: Boolean? = null,
    @property:LLMDescription("Optional short summary of this shell call.")
    val description: String? = null,
    @property:LLMDescription("Durable job id for shell_job_get, shell_job_wait, or shell_job_stop.")
    val job_id: String? = null,
    @property:LLMDescription("For file_read: byte offset; for shell_job_list: zero-based page offset.")
    val offset: Int? = null,
    @property:LLMDescription("For file_read: byte limit (max 1MB). For shell_job_list: max jobs per page (default 10, max 100).")
    val limit: Int? = null,
    @property:LLMDescription("Absolute sandbox file or directory path.")
    val path: String? = null,
    @property:LLMDescription("Optional 1-based start line for file_read line mode.")
    val start_line: Int? = null,
    @property:LLMDescription("Optional max lines for file_read line mode (default 200, max 5000).")
    val max_lines: Int? = null,
    @property:LLMDescription("UTF-8 content to write for file_write (max 1MB).")
    val content: String? = null,
    @property:LLMDescription("Exact text to find for file_edit.")
    val old_string: String? = null,
    @property:LLMDescription("Replacement text for file_edit (may be empty to delete).")
    val new_string: String? = null,
    @property:LLMDescription("Optional (default false) for file_edit: replace all occurrences.")
    val replace_all: Boolean? = null,
    @property:LLMDescription("Ordered replacements for file_multi_edit (1 to 100 operations).")
    val edits: List<TerminalFileEditArgs>? = null,
    @property:LLMDescription("Optional expected current SHA-256 (hex); nothing is written on mismatch.")
    val expected_sha256: String? = null,
    @property:LLMDescription("Glob or regular expression pattern for file_glob and file_grep.")
    val pattern: String? = null,
    @property:LLMDescription("Optional glob filter for file_grep file names.")
    val glob: String? = null,
    @property:LLMDescription("Optional (default false) for file_grep: case-insensitive match.")
    val case_insensitive: Boolean? = null,
    @property:LLMDescription("Optional context lines before and after each file_grep match (0-10).")
    val context: Int? = null,
    @property:LLMDescription("Optional max directory depth for file_glob: 1 = base only, 0 = unlimited.")
    val depth: Int? = null,
    @property:LLMDescription("Optional: return only the first N output lines of shell_exec.")
    val head_lines: Int? = null,
    @property:LLMDescription("Optional: return only the last N output lines of shell_exec.")
    val tail_lines: Int? = null,
)

fun terminalManagementToolBlueprint(): ToolBlueprint = toolBlueprint<TerminalManagementArgs>(
    name = TERMINAL_MANAGEMENT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Runs Linux shell commands and manages durable jobs and files inside Naira's on-device sandbox, " +
            "with bounded paged output.",
        trigger = "Use when the user asks to run a terminal or Linux command, install or inspect a package, " +
            "list/read/edit/search files for programming or diagnostics, or manage a long-running sandbox command.",
        notFor = "Do not use for ordinary notes, calendar, reminders, or phone UI actions, and never for Android root " +
            "or system changes. Do not re-run a command that was started as a durable job; inspect it with shell_job_get " +
            "or shell_job_wait instead. Never claim work succeeded unless the result shows it.",
        prerequisite = "Start with `action=shell_list` when unsure: it reports whether the Linux environment is " +
            "installed. If it is not, or a result says the terminal is not installed, tell the user to install it at " +
            "$TERMINAL_SETUP_PATH and stop; retrying other actions cannot work before that. Valid actions: " +
            "shell_list, shell_exec, shell_job_list, shell_job_get, shell_job_wait, shell_job_stop, file_read, " +
            "file_write, file_edit, file_multi_edit, file_glob, file_grep. Sandbox paths are absolute guest paths " +
            "such as /home/naira. Its `access` field says what is reachable: `sandbox` keeps every action inside " +
            "the sandbox, and `full` also mounts the device's shared storage at the reported `shared_storage` path.",
    ),
    timeoutMillis = TERMINAL_MANAGEMENT_TOOL_TIMEOUT_MILLIS,
    approval = { args -> args.action.needsUserApproval },
)

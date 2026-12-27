package com.naira.assistant.presentation.terminal.tool

import ai.koog.agents.core.tools.annotations.LLMDescription
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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

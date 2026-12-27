package com.naira.assistant.presentation.terminal.tool

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TerminalFileEditArgs(
    @SerialName("old_string")
    val oldString: String,
    @SerialName("new_string")
    val newString: String,
    @SerialName("replace_all")
    val replaceAll: Boolean = false,
)

/** Arguments shared by the independent terminal tools; each tool reads only the fields its schema declares. */
@Serializable
data class TerminalManagementArgs(
    val command: String? = null,
    val workdir: String? = null,
    val timeout_ms: Int? = null,
    val background: Boolean? = null,
    val description: String? = null,
    val job_id: String? = null,
    val offset: Int? = null,
    val limit: Int? = null,
    val path: String? = null,
    val start_line: Int? = null,
    val max_lines: Int? = null,
    val content: String? = null,
    val old_string: String? = null,
    val new_string: String? = null,
    val replace_all: Boolean? = null,
    val edits: List<TerminalFileEditArgs>? = null,
    val expected_sha256: String? = null,
    val pattern: String? = null,
    val glob: String? = null,
    val case_insensitive: Boolean? = null,
    val context: Int? = null,
    val depth: Int? = null,
    val head_lines: Int? = null,
    val tail_lines: Int? = null,
)

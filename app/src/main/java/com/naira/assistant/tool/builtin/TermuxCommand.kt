package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toolBlueprint
import com.naira.assistant.tool.domain.universalToolDescription
import com.nidoham.terminal.TermuxCommandPolicy
import com.nidoham.terminal.TermuxWorkspace
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val TERMUX_COMMAND_TOOL_NAME = "termux_command"
const val TERMUX_COMMAND_TOOL_TIMEOUT_MILLIS = 30 * 60 * 1_000L

@Suppress("EnumEntryName")
@Serializable
enum class TermuxCommandAction {
    @SerialName("run_command") run_command,
    @SerialName("write_text_file") write_text_file,
    @SerialName("overwrite_text_file") overwrite_text_file,
    @SerialName("create_directory") create_directory,
    @SerialName("install_package") install_package,
    @SerialName("remove_package") remove_package,
    @SerialName("get_package") get_package,
}

@Serializable
data class TermuxCommandArgs(
    @property:LLMDescription("Operation to perform.")
    val action: TermuxCommandAction,
    @property:LLMDescription("Required for run_command. One Termux command without shell chaining, expansion, or redirection.")
    val command: String? = null,
    @property:LLMDescription("Relative path inside the Termux workspace. No absolute paths or '..' segments.")
    val path: String? = null,
    @property:LLMDescription("Text content for write_text_file or overwrite_text_file in a supported format (.py, .sh, .js, .json, .txt, .md, .html, .css, .csv, etc.), limited to 16 KiB UTF-8.")
    val content: String? = null,
    @property:LLMDescription("Valid Termux package name for install, remove, or installed-status lookup.")
    @SerialName("package")
    val `package`: String? = null,
)

fun termuxCommandToolBlueprint(): ToolBlueprint = toolBlueprint<TermuxCommandArgs>(
    name = TERMUX_COMMAND_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Runs safe Termux commands, manages packages, and creates or updates text files and directories in the Termux workspace. Command results are returned as plain terminal output, not JSON.",
        trigger = "The user asks to perform a safe terminal operation, install or remove a package, or inspect a package.",
        notFor = "Never run root/system-level commands, Android system path operations, shell chaining or expansions, or security-scanning/exploitation tools. Never wrap or reformat terminal output as JSON for the user. Do not claim success without a successful result.",
        prerequisite = "Normal package install, remove, update, upgrade, and query operations do not need extra approval. " +
            "Workspace script files in supported formats (python, shell, node, ruby, perl, lua, php) run directly with their interpreter from the workspace directory. " +
            "Phone data or device information access, network access, scripts outside the workspace, and unclassified commands require user approval. " +
            "Root/system-level commands remain blocked even if requested. " +
            "Workspace file writes are limited to text files with relative paths; write_text_file creates new files and overwrite_text_file replaces an existing text file.",
    ),
    timeoutMillis = TERMUX_COMMAND_TOOL_TIMEOUT_MILLIS,
    approval = { args, allowSensitiveCommands ->
        if (allowSensitiveCommands || args.action != TermuxCommandAction.run_command) {
            false
        } else {
            args.command?.let(TermuxCommandPolicy::requiresApproval) == true
        }
    },
)

package com.naira.assistant.tool.builtin

import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.universalToolDescription
import com.naira.assistant.tool.domain.toolSpec
import com.nidoham.terminal.TermuxCommandPolicy
import com.nidoham.terminal.TermuxWorkspace
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

const val TERMUX_COMMAND_TOOL_NAME = "termux_command"
const val TERMUX_COMMAND_TOOL_TIMEOUT_MILLIS = 30 * 60 * 1_000L

fun termuxCommandToolSpec(): ToolSpec = toolSpec(
    name = TERMUX_COMMAND_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Runs safe Termux commands, manages packages, and creates text files or directories in the Termux workspace. Command results are returned as plain terminal output, not JSON.",
        trigger = "The user asks to perform a safe terminal operation, install or remove a package, or inspect a package.",
        notFor = "Never run root/system-level commands, Android system path operations, shell chaining or expansions, or security-scanning/exploitation tools. Never wrap or reformat terminal output as JSON for the user. Do not claim success without a successful result.",
        prerequisite = "Normal package install, remove, update, upgrade, and query operations do not need extra approval. " +
            "Workspace script files in supported formats (python, shell, node, ruby, perl, lua, php) run directly with their interpreter from the workspace directory. " +
            "Phone data or device information access, network access, scripts outside the workspace, and unclassified commands require user approval. " +
            "Root/system-level commands remain blocked even if requested. " +
            "Workspace file writes are limited to new text files with relative paths.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "Operation to perform.")
                putJsonArray("enum") {
                    add("run_command")
                    add("write_text_file")
                    add("create_directory")
                    add("install_package")
                    add("remove_package")
                    add("get_package")
                }
            }
            putJsonObject("command") {
                put("type", "string")
                put("description", "Required for run_command. One Termux command without shell chaining, expansion, or redirection.")
                put("maxLength", TermuxCommandPolicy.MAX_COMMAND_LENGTH)
            }
            putJsonObject("path") {
                put("type", "string")
                put("description", "Relative path inside the Termux workspace. No absolute paths or '..' segments.")
            }
            putJsonObject("content") {
                put("type", "string")
                put("description", "Text content for a new file in a supported format (.py, .sh, .js, .json, .txt, .md, .html, .csv, etc.), limited to 16 KiB UTF-8.")
                put("maxLength", TermuxWorkspace.MAX_TEXT_FILE_BYTES)
            }
            putJsonObject("package") {
                put("type", "string")
                put("description", "Valid Termux package name for install, remove, or installed-status lookup.")
            }
        }
        putJsonArray("required") { add("action") }
    },
    executionTimeoutMillis = TERMUX_COMMAND_TOOL_TIMEOUT_MILLIS,
)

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
        purpose = "Runs a limited set of local Termux diagnostics, creates text files and directories in its workspace, or installs a small allowlist of utility packages.",
        trigger = "The user explicitly requests one of the supported Termux actions.",
        notFor = "Do not run arbitrary shell commands, delete or overwrite files, install unlisted packages, access the network directly, or use shell syntax. Never claim success without a successful result.",
        prerequisite = "The bounded actions in this tool do not need an additional approval prompt. " +
            "Requests outside these limits are rejected. Read-only commands: " +
            TermuxCommandPolicy.supportedCommands.joinToString() +
            ". Installable packages: " + TermuxCommandPolicy.installablePackages.joinToString() +
            ". File writes are limited to new .txt, .md, .json, .csv, and .log files inside the Termux workspace.",
    ),
    parameters = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("action") {
                put("type", "string")
                put("description", "Supported operation to perform.")
                putJsonArray("enum") {
                    add("run_diagnostic")
                    add("write_text_file")
                    add("create_directory")
                    add("install_package")
                }
            }
            putJsonObject("command") {
                put("type", "string")
                put("description", "Required for run_diagnostic. One exact read-only command.")
                putJsonArray("enum") {
                    TermuxCommandPolicy.supportedCommands.forEach { add(it) }
                }
            }
            putJsonObject("path") {
                put("type", "string")
                put("description", "Relative path inside the Termux workspace. No absolute paths or '..' segments.")
            }
            putJsonObject("content") {
                put("type", "string")
                put("description", "Text content for a new file, limited to 16 KiB UTF-8.")
                put("maxLength", TermuxWorkspace.MAX_TEXT_FILE_BYTES)
            }
            putJsonObject("package") {
                put("type", "string")
                put("description", "Package to install from the Termux repository.")
                putJsonArray("enum") {
                    TermuxCommandPolicy.installablePackages.forEach { add(it) }
                }
            }
        }
        putJsonArray("required") { add("action") }
    },
    executionTimeoutMillis = TERMUX_COMMAND_TOOL_TIMEOUT_MILLIS,
)

package com.naira.assistant.presentation.terminal.tool

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

private val terminalJson = Json { ignoreUnknownKeys = true }

/**
 * The wire name of the terminal action in [args] that must be approved on screen, or null when
 * [name] is not a terminal call or the action only reads.
 *
 * Arguments that do not decode count as needing approval: a command that cannot be inspected is
 * never run unchecked.
 */
fun terminalApprovalRequired(name: String, args: JsonObject): String? {
    if (name != TERMINAL_MANAGEMENT_TOOL_NAME) return null
    val parsed = runCatching {
        terminalJson.decodeFromJsonElement(TerminalManagementArgs.serializer(), args)
    }.getOrNull() ?: return "action"
    return parsed.action.wireName.takeIf { parsed.action.needsUserApproval }
}

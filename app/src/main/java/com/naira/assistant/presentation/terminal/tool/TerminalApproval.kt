package com.naira.assistant.presentation.terminal.tool

import com.naira.assistant.domain.FunctionCall
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement

private val terminalJson = Json { ignoreUnknownKeys = true }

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

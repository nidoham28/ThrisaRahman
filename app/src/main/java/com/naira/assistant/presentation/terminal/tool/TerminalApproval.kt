package com.naira.assistant.presentation.terminal.tool

import kotlinx.serialization.json.JsonObject

/**
 * The tool name that must be approved on screen before it runs, or null when [name] is not a
 * terminal tool or the tool only reads.
 *
 * Each terminal capability is its own tool, so approval is decided by the called tool's name:
 * arguments can never make a gated tool look read-only.
 */
fun terminalApprovalRequired(name: String, @Suppress("UNUSED_PARAMETER") args: JsonObject): String? {
    val action = TerminalAction.fromWireName(name) ?: return null
    return action.wireName.takeIf { action.needsUserApproval }
}

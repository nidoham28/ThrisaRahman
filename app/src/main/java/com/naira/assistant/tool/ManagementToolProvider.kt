package com.naira.assistant.tool

import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolProvider
import com.naira.assistant.domain.tool.parseToolArguments
import kotlinx.serialization.json.JsonObject

/**
 * Bridges the app's independent [ToolDefinition]s to the domain [ToolProvider] contract.
 *
 * Every call is forwarded to the manager's execute function, so availability checks, schema
 * validation, approval gating, IO dispatch and error normalization stay in [ToolManager] for
 * every model transport (chat agent, Live voice, skill tools).
 */
class ManagementToolProvider(
    private val definitions: List<ToolDefinition>,
    private val execute: suspend (name: String, args: JsonObject) -> ToolExecutionResult,
) : ToolProvider {

    private val names: Set<String> = definitions.mapTo(HashSet()) { it.function.name }

    override fun definitions(): List<ToolDefinition> = definitions

    override fun handles(name: String): Boolean = name in names

    override suspend fun executeOneShotResult(name: String, arguments: String): ToolExecutionResult =
        execute(name, parseToolArguments(arguments))
}

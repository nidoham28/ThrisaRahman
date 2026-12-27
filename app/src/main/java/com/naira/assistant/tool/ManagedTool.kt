package com.naira.assistant.tool

import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import kotlinx.serialization.json.JsonObject

/**
 * One independent tool owned by a [ToolManagement] provider.
 *
 * Each [ManagedTool] carries its own [ToolDefinition] (name, description, parameters), policy
 * flags and handler. A management file declares several of these instead of one grouped tool
 * with an `action` enum, so every capability has its own schema and description.
 */
class ManagedTool(
    val definition: ToolDefinition,
    val settingsPermissionRequired: Boolean = false,
    val pluginId: String? = null,
    val parallelizable: Boolean = false,
    val ioBound: Boolean = false,
    val executionTimeoutMillis: Long? = null,
    val approvalRequired: (JsonObject) -> String? = { null },
    val isAvailable: (ToolEnvironment) -> Boolean = { true },
    val unavailableGuidance: (ToolEnvironment) -> String? = { null },
    val unavailableExecutionMessage: (ToolEnvironment) -> String =
        { "This plugin is not installed. Set it up in Plugins before using it." },
    val execute: suspend (JsonObject, ToolEnvironment) -> ToolExecutionResult,
) {
    /** Wire name the model calls. */
    val name: String get() = definition.function.name

    /** Model-facing description of what this tool does and when to use it. */
    val description: String get() = definition.function.description
}

/**
 * Builds one independent tool from its name, description and parameters.
 *
 * Management files list the returned [ManagedTool]s in their `tools` property; the registry
 * flattens them and the manager executes them through their own definition and handler.
 */
fun managedTool(
    name: String,
    description: String,
    parameters: ToolParameters = ToolParameters(),
    settingsPermissionRequired: Boolean = false,
    pluginId: String? = null,
    parallelizable: Boolean = false,
    ioBound: Boolean = false,
    executionTimeoutMillis: Long? = null,
    approvalRequired: (JsonObject) -> String? = { null },
    isAvailable: (ToolEnvironment) -> Boolean = { true },
    unavailableGuidance: (ToolEnvironment) -> String? = { null },
    unavailableExecutionMessage: (ToolEnvironment) -> String =
        { "This plugin is not installed. Set it up in Plugins before using it." },
    execute: suspend (JsonObject, ToolEnvironment) -> ToolExecutionResult,
): ManagedTool = ManagedTool(
    definition = ToolDefinition(
        function = ToolFunction(
            name = name,
            description = description,
            parameters = parameters,
        ),
    ),
    settingsPermissionRequired = settingsPermissionRequired,
    pluginId = pluginId,
    parallelizable = parallelizable,
    ioBound = ioBound,
    executionTimeoutMillis = executionTimeoutMillis,
    approvalRequired = approvalRequired,
    isAvailable = isAvailable,
    unavailableGuidance = unavailableGuidance,
    unavailableExecutionMessage = unavailableExecutionMessage,
    execute = execute,
)

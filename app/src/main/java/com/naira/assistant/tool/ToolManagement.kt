package com.naira.assistant.tool

import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import kotlinx.serialization.json.JsonObject

/**
 * One AI tool: its wire name, model-facing description, schema and execution.
 *
 * Every tool owns its metadata and handler in the same class, so adding a tool means adding one
 * [ToolManagement] subclass and registering it in [ToolRegistry]. There is no central dispatcher
 * that needs to learn tool names or actions.
 */
abstract class ToolManagement {
    /** Wire name the model calls. */
    abstract val name: String

    /** Model-facing description of what the tool does and when to use it. */
    abstract val description: String

    /** JSON schema of the tool's arguments. */
    abstract val parameters: ToolParameters

    /** True when the tool exposes private or destructive data that settings gate. */
    open val settingsPermissionRequired: Boolean get() = false

    /** Plugin id (weather, cricket) when the tool only works once the user installs the plugin. */
    open val pluginId: String? get() = null

    /** True when multiple calls to this tool can safely run in parallel. */
    open val parallelizable: Boolean get() = false

    /** True when execution performs blocking I/O and must leave the caller's dispatcher. */
    open val ioBound: Boolean get() = false

    /** Optional per-tool override for the runner's execution timeout. */
    open val executionTimeoutMillis: Long? get() = null

    /** [ToolDefinition] advertised to the model. */
    val definition: ToolDefinition
        get() = ToolDefinition(
            function = ToolFunction(
                name = name,
                description = description,
                parameters = parameters,
            ),
        )

    /**
     * Returns the action that needs the user's explicit on-screen approval before it can run, or
     * null when the call is read-only. Chat runners pause for approval; callers that cannot ask
     * refuse the call.
     */
    open fun approvalRequired(args: JsonObject): String? = null

    /** Whether this tool is offered on this device and settings state. */
    open fun isAvailable(environment: ToolEnvironment): Boolean = true

    /** Model-facing note when the tool is requested while unavailable, or null when it is offered. */
    open fun unavailableGuidance(environment: ToolEnvironment): String? = null

    /** Message returned when a caller invokes the tool while it is unavailable. */
    open fun unavailableExecutionMessage(environment: ToolEnvironment): String =
        "This plugin is not installed. Set it up in Plugins before using it."

    /** Executes one call with validated JSON arguments and returns the model- and UI-facing result. */
    abstract suspend fun execute(args: JsonObject, environment: ToolEnvironment): ToolExecutionResult
}

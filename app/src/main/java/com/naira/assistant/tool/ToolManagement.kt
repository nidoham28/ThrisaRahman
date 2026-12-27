package com.naira.assistant.tool

import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolExecutionResult
import kotlinx.serialization.json.JsonObject

/**
 * A provider of one or more independent tools.
 *
 * Every `*Management` class lists its tools as [ManagedTool] entries, each with its own name,
 * description, schema, policy and handler. There is no central dispatcher that needs to learn
 * tool names or actions: [ToolRegistry] registers provider instances and flattens their tools.
 */
abstract class ToolManagement {
    /** Independent tools exposed by this provider, in the order they should be offered. */
    abstract val tools: List<ManagedTool>

    /** [ToolDefinition]s advertised to the model. */
    val definitions: List<ToolDefinition>
        get() = tools.map(ManagedTool::definition)

    private val toolsByName: Map<String, ManagedTool> by lazy {
        tools.associateBy(ManagedTool::name)
    }

    /** True when one of this provider's tools has the wire [name]. */
    fun handles(name: String): Boolean = toolsByName.containsKey(name)

    /** The tool with wire [name], or null when this provider does not own it. */
    fun tool(name: String): ManagedTool? = toolsByName[name]

    /** Executes one of this provider's tools with validated arguments. */
    suspend fun execute(
        name: String,
        args: JsonObject,
        environment: ToolEnvironment,
    ): ToolExecutionResult {
        val tool = tool(name) ?: return ToolResults.error("Unknown tool '$name'.")
        return tool.execute(args, environment)
    }
}

package com.naira.assistant.tool

import com.naira.assistant.tool.builtin.createMemoryTool
import com.naira.assistant.tool.domain.Tool
import com.naira.assistant.tool.domain.ToolCall
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.callback.MemoryStore
import com.naira.assistant.tool.domain.toToolSpec
import com.naira.assistant.util.JsonObject
import com.naira.assistant.util.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/**
 * The set of tools offered to a model.
 *
 * Invocation is defensive: unknown tools, malformed arguments, and tool failures all come back as a
 * short error string so the model can recover instead of the whole turn aborting.
 *
 * `ToolRegistry()` is empty on purpose — use [ToolRegistry.default] to enable all built-in tools,
 * or [ToolRegistry.of] to pass a custom set.
 */
class ToolRegistry(tools: List<Tool> = emptyList()) {

    /** Every registered tool, deduplicated by name in registration order. */
    val available: List<Tool> = tools.distinctBy { it.name }

    private val byName: Map<String, Tool> = available.associateBy { it.name }

    /** True when no tool can be offered to the model. */
    val isEmpty: Boolean get() = available.isEmpty()

    /** Looks up a registered tool by [name], or `null` if absent. */
    operator fun get(name: String): Tool? = byName[name]

    /** Wire description of every tool. */
    fun specs(): List<ToolSpec> = available.map { tool ->
        ToolSpec(
            name = tool.name,
            description = tool.description,
            parameters = tool.parametersSchema,
        )
    }

    /** Runs [call] and always returns a string suitable for sending back to the model. */
    suspend fun invoke(call: ToolCall): String {
        val tool = byName[call.name] ?: run {
            val known = if (byName.isEmpty()) "none" else byName.keys.joinToString(", ")
            return "Error: unknown tool '${call.name}'. Available: $known."
        }

        val arguments = if (call.arguments.isBlank()) {
            JsonObject(emptyMap())
        } else {
            JsonParser.parseOrNull(call.arguments)
                ?: return "Error: arguments for '${call.name}' are not valid JSON."
        }

        return try {
            tool.invoke(arguments)
        } catch (e: CancellationException) {
            throw e
        } catch (error: Exception) {
            "Error: '${call.name}' failed: ${error.message ?: error::class.simpleName}"
        }
    }

    companion object {
        /** Builds a registry from [tools], ignoring duplicates so registration order wins. */
        fun of(vararg tools: Tool): ToolRegistry = ToolRegistry(tools.toList())

        /** Central registry containing all built-in assistant tools. */
        fun default(
            memoryStore: MemoryStore,
        ): ToolRegistry = of(
            createMemoryTool(memoryStore),
            // নতুন কোনো টুল বানালে শুধু এখানে যোগ করবেন
        )

        /** Existing app tools, exposed as canonical [ToolSpec] declarations. */
        val definitions: List<ToolSpec>
            get() = com.naira.assistant.core.tools.ToolRegistry.definitions.map { it.toToolSpec() }

        val customPluginTools: Map<String, Set<String>>
            get() = com.naira.assistant.core.tools.ToolRegistry.customPluginTools

        val settingsPermissionRequiredNames: Set<String>
            get() = com.naira.assistant.core.tools.ToolRegistry.settingsPermissionRequiredNames

        fun find(name: String): ToolSpec? =
            com.naira.assistant.core.tools.ToolRegistry.find(name)?.toToolSpec()

        fun search(
            query: String,
            topK: Int = 5,
            queryEmbedding: List<Float>? = null,
        ): List<ToolSpec> =
            com.naira.assistant.core.tools.ToolRegistry.search(query, topK, queryEmbedding)
                .map { it.toToolSpec() }

        fun definitionsForInstalledCustomPlugins(installedPluginIds: Set<String>): List<ToolSpec> =
            com.naira.assistant.core.tools.ToolRegistry
                .definitionsForInstalledCustomPlugins(installedPluginIds)
                .map { it.toToolSpec() }
    }
}
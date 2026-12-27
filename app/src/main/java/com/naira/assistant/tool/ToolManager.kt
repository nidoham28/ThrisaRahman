package com.naira.assistant.tool

import android.content.Context
import com.naira.assistant.ai.DELEGATE_TOOL_NAME
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolExecutionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/**
 * Runs one independent tool call end to end: lookup, availability, argument validation,
 * approval gating, dispatcher selection and failure normalization.
 *
 * Each [ManagedTool] owns its name, description, schema, policy and handler; this class only
 * applies the app-wide rules around calling it, so adding a tool never means editing a
 * tool-name switch.
 */
class ToolManager(
    context: Context,
    private val executeSpecialists: (suspend (JsonObject) -> ToolExecutionResult)? = null,
    /**
     * Whether the caller can pause a tool call for the user's on-screen approval. The chat agent
     * runner can; the Live voice session cannot, so it must refuse actions that need one.
     */
    private val approvalsEnabled: Boolean = true,
) {
    private val environment = ToolEnvironment(context)

    suspend fun execute(name: String, args: JsonObject): ToolExecutionResult {
        if (name == DELEGATE_TOOL_NAME) {
            return executeSpecialists?.invoke(args)
                ?: ToolResults.error("Unknown tool '$name'.")
        }

        val tool = ToolRegistry.tool(name)
            ?: return ToolResults.error("Unknown tool '$name'.")

        if (!tool.isAvailable(environment)) {
            return ToolResults.error(tool.unavailableExecutionMessage(environment))
        }

        ToolArgumentValidator.validate(tool.definition, args)?.let { validationError ->
            return ToolResults.error(validationError)
        }

        if (!approvalsEnabled) {
            tool.approvalRequired(args)?.let { action ->
                return ToolResults.error(
                    "'$action' needs the user's approval on screen before it can run, and this " +
                        "session cannot ask for it. Ask the user to request it in the chat and " +
                        "confirm it there.",
                )
            }
        }

        return executeTool(tool, args)
    }

    private suspend fun executeTool(tool: ManagedTool, args: JsonObject): ToolExecutionResult =
        try {
            if (tool.ioBound) {
                withContext(Dispatchers.IO) { tool.execute(args, environment) }
            } else {
                tool.execute(args, environment)
            }
        } catch (timeout: TimeoutCancellationException) {
            // A tool-side timeout is a result, not a caller cancellation: report it so the model
            // gets an answer. If the enclosing coroutine is cancelled, rethrow instead.
            if (!currentCoroutineContext().isActive) throw timeout
            ToolResults.timeout(tool.name)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            ToolResults.failure(tool.name, exception)
        }

    companion object {
        /** Definitions offered on this device: installed plugins and the enabled terminal only. */
        fun definitionsFor(context: Context): List<ToolDefinition> {
            val environment = ToolEnvironment(context)
            return ToolRegistry.tools
                .filter { it.isAvailable(environment) }
                .map { it.definition }
        }

        /** Wire names of every tool offered on this device right now. */
        fun definitionNames(context: Context): Set<String> =
            definitionsFor(context).mapTo(HashSet()) { it.function.name }

        /** What a user who asks for an unavailable tool needs to hear, keyed by tool name. */
        fun unavailableToolGuidance(context: Context): Map<String, String> {
            val environment = ToolEnvironment(context)
            return ToolRegistry.tools
                .mapNotNull { tool ->
                    tool.unavailableGuidance(environment)?.let { guidance -> tool.name to guidance }
                }
                .toMap()
        }
    }
}

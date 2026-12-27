package com.naira.assistant.ai.koog

import ai.koog.agents.core.tools.Tool as KoogTool
import ai.koog.agents.core.tools.ToolDescriptor
import ai.koog.agents.core.tools.ToolParameterDescriptor
import ai.koog.agents.core.tools.ToolParameterType
import ai.koog.agents.core.tools.ToolRegistry as KoogToolRegistry
import ai.koog.prompt.message.AttachmentContent
import ai.koog.prompt.message.AttachmentSource
import ai.koog.prompt.message.MessagePart
import ai.koog.serialization.JSONSerializer
import ai.koog.serialization.typeToken
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolProvider
import com.naira.assistant.domain.tool.enumValues
import com.naira.assistant.domain.tool.parseToolArguments
import com.naira.assistant.presentation.terminal.tool.TERMINAL_MANAGEMENT_TOOL_NAME
import com.naira.assistant.presentation.terminal.tool.TERMINAL_MANAGEMENT_TOOL_TIMEOUT_MILLIS
import com.naira.assistant.presentation.terminal.tool.terminalApprovalRequired
import com.naira.assistant.tool.ToolRegistry
import kotlinx.serialization.json.JsonObject

/** Koog adapter over one [ToolDefinition], executed through a [ToolProvider] or fallback. */
internal class ProviderTool(
    private val definition: ToolDefinition,
    private val provider: ToolProvider?,
    private val executeFallback: suspend (String, JsonObject) -> ToolExecutionResult,
    val executionTimeoutMillis: Long?,
    val parallelizable: Boolean,
) : KoogTool<JsonObject, ToolExecutionResult>(
    argsType = typeToken<JsonObject>(),
    resultType = typeToken<ToolExecutionResult>(),
    descriptor = definition.toToolDescriptor(),
) {
    val toolName: String get() = definition.function.name

    fun requiresApproval(rawArguments: String): Boolean {
        if (definition.function.name != TERMINAL_MANAGEMENT_TOOL_NAME) return false
        if (rawArguments.isBlank()) return true
        val args = parseToolArguments(rawArguments)
        return terminalApprovalRequired(definition.function.name, args) != null
    }

    override suspend fun execute(args: JsonObject): ToolExecutionResult {
        val name = definition.function.name
        return provider?.executeOneShotResult(name, args.toString())
            ?: executeFallback(name, args)
    }

    override fun encodeResultToString(result: ToolExecutionResult, serializer: JSONSerializer): String =
        result.text

    override fun encodeResultToParts(
        result: ToolExecutionResult,
        serializer: JSONSerializer,
    ): List<MessagePart.ContentPart> = buildList {
        add(MessagePart.Text(result.text))
        result.image?.let { bytes ->
            val base64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            add(
                MessagePart.Attachment(
                    AttachmentSource.Image(
                        content = AttachmentContent.Binary.Base64(base64),
                        format = result.imageMimeType.substringAfter('/', "jpeg"),
                        mimeType = result.imageMimeType,
                    ),
                ),
            )
        }
    }
}

internal fun createKoogToolRegistry(
    definitions: List<ToolDefinition>,
    executeTool: suspend (String, JsonObject) -> ToolExecutionResult,
    providers: List<ToolProvider> = emptyList(),
): KoogToolRegistry {
    val tools = definitions.map { definition ->
        val name = definition.function.name
        ProviderTool(
            definition = definition,
            provider = providers.firstOrNull { it.handles(name) },
            executeFallback = executeTool,
            executionTimeoutMillis = if (name == TERMINAL_MANAGEMENT_TOOL_NAME) {
                TERMINAL_MANAGEMENT_TOOL_TIMEOUT_MILLIS
            } else {
                null
            },
            parallelizable = ToolRegistry.isParallelizable(name),
        )
    }
    val duplicateNames = tools.groupingBy(ProviderTool::toolName)
        .eachCount()
        .filterValues { it > 1 }
        .keys
    require(duplicateNames.isEmpty()) {
        "Koog tool names must be unique: ${duplicateNames.joinToString()}."
    }
    return KoogToolRegistry {
        tools(tools.map { tool -> tool as ai.koog.agents.core.tools.ToolBase<*, *> })
    }
}

/** Builds a Koog [ToolDescriptor] from a [ToolDefinition]'s typed parameters. */
private fun ToolDefinition.toToolDescriptor(): ToolDescriptor {
    val parameters = function.parameters
    val required = parameters.required.toSet()
    val requiredDescriptors = mutableListOf<ToolParameterDescriptor>()
    val optionalDescriptors = mutableListOf<ToolParameterDescriptor>()
    parameters.properties.forEach { (name, property) ->
        val descriptor = ToolParameterDescriptor(
            name = name,
            description = property.description,
            type = property.toKoogType(),
        )
        if (name in required) requiredDescriptors += descriptor else optionalDescriptors += descriptor
    }
    return ToolDescriptor(
        name = function.name,
        description = function.description,
        requiredParameters = requiredDescriptors,
        optionalParameters = optionalDescriptors,
    )
}

private fun com.naira.assistant.domain.tool.ToolProperty.toKoogType(): ToolParameterType =
    when (type.lowercase()) {
        "string" -> {
            val values = enumValues()
            if (values != null) ToolParameterType.Enum(values.toTypedArray()) else ToolParameterType.String
        }
        "integer" -> ToolParameterType.Integer
        "number" -> ToolParameterType.Float
        "boolean" -> ToolParameterType.Boolean
        "null" -> ToolParameterType.Null
        "array" -> ToolParameterType.List(items?.toKoogType() ?: ToolParameterType.String)
        "object" -> ToolParameterType.Object(
            properties = properties.map { (name, property) ->
                ToolParameterDescriptor(
                    name = name,
                    description = property.description,
                    type = property.toKoogType(),
                )
            },
            requiredProperties = required,
        )
        else -> ToolParameterType.String
    }

package com.naira.assistant.tool.domain

import ai.koog.agents.core.tools.Tool as KoogTool
import ai.koog.agents.core.tools.ToolBase
import ai.koog.agents.core.tools.ToolDescriptor
import ai.koog.agents.core.tools.ToolParameterDescriptor
import ai.koog.agents.core.tools.ToolParameterType
import ai.koog.agents.core.tools.annotations.InternalAgentToolsApi
import ai.koog.agents.core.tools.schema.getToolDescriptor
import ai.koog.prompt.message.AttachmentContent
import ai.koog.prompt.message.AttachmentSource
import ai.koog.prompt.message.MessagePart
import ai.koog.serialization.JSONSerializer
import ai.koog.serialization.typeToken
import com.naira.assistant.ai.AssistantToolResult
import com.naira.assistant.domain.FunctionCall
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.serializer

@Serializable
data class AgentToolResult(
    val output: String,
    val imageBase64: String? = null,
    val imageMimeType: String = "image/jpeg",
)

abstract class AgentTool<Args : Any>(
    toolName: String,
    toolDescription: String,
    argsType: ai.koog.serialization.TypeToken,
    private val argsSerializer: KSerializer<Args>,
    val executionTimeoutMillis: Long?,
    val parallelizable: Boolean,
    private val approvalCheck: (Args) -> Boolean,
) : KoogTool<Args, AgentToolResult>(
    argsType = argsType,
    resultType = typeToken<AgentToolResult>(),
    name = toolName,
    description = toolDescription,
) {
    protected abstract suspend fun executeTyped(args: Args): AgentToolResult

    final override suspend fun execute(args: Args): AgentToolResult = executeTyped(args)

    fun requiresApproval(rawArguments: String): Boolean {
        if (rawArguments.isBlank()) return false
        return runCatching {
            val element = Json.parseToJsonElement(rawArguments)
            approvalCheck(Json.decodeFromJsonElement(argsSerializer, element))
        }.getOrDefault(false)
    }

    override fun encodeResultToString(result: AgentToolResult, serializer: JSONSerializer): String =
        result.output

    override fun encodeResultToParts(
        result: AgentToolResult,
        serializer: JSONSerializer,
    ): List<MessagePart.ContentPart> = buildList {
        add(MessagePart.Text(result.output))
        result.imageBase64?.takeIf(String::isNotBlank)?.let { base64 ->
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

interface ToolBlueprint {
    val name: String
    val description: String
    val executionTimeoutMillis: Long?
    val parallelizable: Boolean
    val descriptor: ToolDescriptor

    val parameters: JsonObject
        get() = descriptor.toJsonSchema()

    fun create(
        executeTool: suspend (FunctionCall) -> AssistantToolResult,
        allowSensitiveCommands: Boolean = false,
    ): ToolBase<*, *>
}

@OptIn(InternalAgentToolsApi::class)
fun descriptorFor(
    argsType: ai.koog.serialization.TypeToken,
    name: String,
    description: String,
): ToolDescriptor = getToolDescriptor(argsType, name, description)

inline fun <reified Args : Any> toolBlueprint(
    name: String,
    description: String,
    timeoutMillis: Long? = null,
    parallelizable: Boolean = false,
    noinline approval: (Args, Boolean) -> Boolean = { _, _ -> false },
): ToolBlueprint = object : ToolBlueprint {
    private val argsSerializer: KSerializer<Args> = serializer<Args>()
    private val argsType = typeToken<Args>()

    override val name: String = name
    override val description: String = description
    override val executionTimeoutMillis: Long? = timeoutMillis
    override val parallelizable: Boolean = parallelizable
    override val descriptor: ToolDescriptor by lazy {
        descriptorFor(argsType, name, description)
    }

    override fun create(
        executeTool: suspend (FunctionCall) -> AssistantToolResult,
        allowSensitiveCommands: Boolean,
    ): ToolBase<*, *> = object : AgentTool<Args>(
        toolName = name,
        toolDescription = description,
        argsType = argsType,
        argsSerializer = argsSerializer,
        executionTimeoutMillis = timeoutMillis,
        parallelizable = parallelizable,
        approvalCheck = { args -> approval(args, allowSensitiveCommands) },
    ) {
        override suspend fun executeTyped(args: Args): AgentToolResult {
            val arguments = Json.encodeToJsonElement(argsSerializer, args).jsonObject
            val result = executeTool(FunctionCall(name = name, args = arguments))
            return AgentToolResult(
                output = result.text ?: result.response.toString(),
                imageBase64 = result.image?.let { bytes ->
                    android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                },
                imageMimeType = result.imageMimeType,
            )
        }
    }
}

inline fun <reified Args : Any> directToolBlueprint(
    name: String,
    description: String,
    timeoutMillis: Long? = null,
    parallelizable: Boolean = false,
    noinline execute: suspend (Args) -> AgentToolResult,
): ToolBlueprint = object : ToolBlueprint {
    private val argsSerializer: KSerializer<Args> = serializer<Args>()
    private val argsType = typeToken<Args>()

    override val name: String = name
    override val description: String = description
    override val executionTimeoutMillis: Long? = timeoutMillis
    override val parallelizable: Boolean = parallelizable
    override val descriptor: ToolDescriptor by lazy {
        descriptorFor(argsType, name, description)
    }

    override fun create(
        executeTool: suspend (FunctionCall) -> AssistantToolResult,
        allowSensitiveCommands: Boolean,
    ): ToolBase<*, *> = object : AgentTool<Args>(
        toolName = name,
        toolDescription = description,
        argsType = argsType,
        argsSerializer = argsSerializer,
        executionTimeoutMillis = timeoutMillis,
        parallelizable = parallelizable,
        approvalCheck = { false },
    ) {
        override suspend fun executeTyped(args: Args): AgentToolResult = execute(args)
    }
}

fun JsonObject.toKotlinxJsonObject(): JsonObject = this

fun ToolDescriptor.toJsonSchema(): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        (requiredParameters + optionalParameters).forEach { parameter ->
            put(parameter.name, parameter.toSchema())
        }
    }
    if (requiredParameters.isNotEmpty()) {
        put(
            "required",
            JsonArray(requiredParameters.map { JsonPrimitive(it.name) }),
        )
    }
}

private fun ToolParameterDescriptor.toSchema(): JsonObject =
    buildJsonObject {
        put("description", description)
        type.appendSchemaTo(this)
    }

private fun ToolParameterType.toSchema(): JsonObject =
    buildJsonObject {
        appendSchemaTo(this)
    }

private fun ToolParameterType.appendSchemaTo(target: JsonObjectBuilder) {
    when (this) {
        ToolParameterType.String -> target.put("type", "string")
        ToolParameterType.Integer -> target.put("type", "integer")
        ToolParameterType.Float -> target.put("type", "number")
        ToolParameterType.Boolean -> target.put("type", "boolean")
        ToolParameterType.Null -> target.put("type", "null")
        is ToolParameterType.Enum -> {
            target.put("type", "string")
            target.put("enum", JsonArray(entries.map(::JsonPrimitive)))
        }
        is ToolParameterType.List -> {
            target.put("type", "array")
            target.put("items", itemsType.toSchema())
        }
        is ToolParameterType.Object -> {
            target.put("type", "object")
            target.putJsonObject("properties") {
                properties.forEach { property -> put(property.name, property.toSchema()) }
            }
            if (requiredProperties.isNotEmpty()) {
                target.put(
                    "required",
                    JsonArray(requiredProperties.map(::JsonPrimitive)),
                )
            }
        }
        is ToolParameterType.AnyOf -> {
            val nonNull = types.firstOrNull { it.type !is ToolParameterType.Null }
            if (nonNull != null) {
                nonNull.type.appendSchemaTo(target)
            } else {
                target.put("type", "null")
            }
        }
    }
}

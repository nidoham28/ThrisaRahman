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
import com.naira.assistant.ai.AssistantToolResult
import com.naira.assistant.ai.chat.UIMessagePart
import com.naira.assistant.ai.core.InputSchema
import com.naira.assistant.ai.core.Tool as AssistantTool
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.tool.builtin.TERMUX_COMMAND_TOOL_NAME
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.toKotlinxJsonObject
import com.nidoham.terminal.TermuxCommandPolicy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
internal data class KoogToolResult(
    val response: JsonObject,
    val image: ByteArray? = null,
    val imageMimeType: String = "image/jpeg",
    val text: String? = null,
) {
    val rendered: String get() = text ?: response.toString()

    fun toAssistantToolResult(): AssistantToolResult = AssistantToolResult(
        response = response,
        image = image,
        imageMimeType = imageMimeType,
        text = text,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as KoogToolResult
        if (response != other.response) return false
        if (!image.contentEquals(other.image)) return false
        if (imageMimeType != other.imageMimeType) return false
        if (text != other.text) return false
        return true
    }

    override fun hashCode(): Int {
        var result = response.hashCode()
        result = 31 * result + (image?.contentHashCode() ?: 0)
        result = 31 * result + imageMimeType.hashCode()
        result = 31 * result + (text?.hashCode() ?: 0)
        return result
    }
}

internal fun createKoogToolRegistry(
    specifications: List<ToolSpec>,
    handler: suspend (FunctionCall) -> AssistantToolResult,
): KoogToolRegistry {
    val duplicateNames = specifications.groupingBy(ToolSpec::name)
        .eachCount()
        .filterValues { it > 1 }
        .keys
    require(duplicateNames.isEmpty()) {
        "Koog tool names must be unique: ${duplicateNames.joinToString()}."
    }
    return KoogToolRegistry {
        tools(specifications.map { specification -> KoogAssistantTool(specification, handler) })
    }
}

internal class KoogAssistantTool(
    val specification: ToolSpec,
    private val handler: suspend (FunctionCall) -> AssistantToolResult,
) : KoogTool<JsonObject, KoogToolResult>(
    argsType = typeToken<JsonObject>(),
    resultType = typeToken<KoogToolResult>(),
    descriptor = specification.toKoogDescriptor(),
) {
    override suspend fun execute(args: JsonObject): KoogToolResult {
        val result = handler(FunctionCall(name = specification.name, args = args))
        return KoogToolResult(
            response = result.response,
            image = result.image,
            imageMimeType = result.imageMimeType,
            text = result.text,
        )
    }

    override fun encodeResultToString(result: KoogToolResult, serializer: JSONSerializer): String =
        result.rendered

    override fun encodeResultToParts(
        result: KoogToolResult,
        serializer: JSONSerializer,
    ): List<MessagePart.ContentPart> = buildList {
        add(MessagePart.Text(result.rendered))
        result.image?.let { bytes ->
            add(
                MessagePart.Attachment(
                    AttachmentSource.Image(
                        content = AttachmentContent.Binary.Base64(
                            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP),
                        ),
                        format = result.imageMimeType.substringAfter('/', "jpeg"),
                        mimeType = result.imageMimeType,
                    ),
                ),
            )
        }
    }

    fun toAssistantTool(parallelizable: Boolean): AssistantTool {
        val schema = specification.parameters.toKotlinxJsonObject()
        val properties = schema["properties"] as? JsonObject ?: JsonObject(emptyMap())
        val required = (schema["required"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

        return AssistantTool(
            name = specification.name,
            description = specification.description,
            parameters = { InputSchema.Obj(properties = properties, required = required) },
            needsApproval = { arguments ->
                if (specification.name != TERMUX_COMMAND_TOOL_NAME) {
                    false
                } else {
                    val fields = arguments as? JsonObject
                    val action = fields?.get("action") as? JsonPrimitive
                    val command = fields?.get("command") as? JsonPrimitive
                    val commandText = command?.takeIf { it.isString }?.content
                    action?.content == "run_command" &&
                        commandText?.let(TermuxCommandPolicy::requiresApproval) == true
                }
            },
            execute = { arguments ->
                val objectArguments = arguments as? JsonObject
                if (objectArguments == null) {
                    listOf(
                        UIMessagePart.Text(
                            """{"error":"Tool '${specification.name}' arguments must be a JSON object."}""",
                        ),
                    )
                } else {
                    execute(objectArguments).toAssistantToolResult().toMessageParts()
                }
            },
            parallelizable = parallelizable,
            executionTimeoutMillis = specification.executionTimeoutMillis,
        )
    }

    private fun AssistantToolResult.toMessageParts(): List<UIMessagePart> = buildList {
        add(UIMessagePart.Text(text ?: response.toString()))
        image?.let { bytes ->
            add(
                UIMessagePart.Image(
                    url = "data:$imageMimeType;base64," +
                        android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP),
                ),
            )
        }
    }
}

private fun ToolSpec.toKoogDescriptor(): ToolDescriptor {
    val schema = parameters.toKotlinxJsonObject()
    val properties = schema["properties"] as? JsonObject ?: JsonObject(emptyMap())
    val required = (schema["required"] as? JsonArray)
        .orEmpty()
        .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        .toSet()
    val undeclaredRequired = required - properties.keys
    require(undeclaredRequired.isEmpty()) {
        "Tool '$name' requires undeclared parameters: ${undeclaredRequired.joinToString()}."
    }
    val descriptors = properties.map { (parameterName, parameterSchema) ->
        val objectSchema = parameterSchema as? JsonObject
            ?: error("Tool '$name' parameter '$parameterName' must have an object schema.")
        objectSchema.toKoogParameter(parameterName)
    }
    return ToolDescriptor(
        name = name,
        description = description,
        requiredParameters = descriptors.filter { it.name in required },
        optionalParameters = descriptors.filterNot { it.name in required },
    )
}

private fun JsonObject.toKoogParameter(parameterName: String): ToolParameterDescriptor =
    ToolParameterDescriptor(
        name = parameterName,
        description = this["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        type = toKoogParameterType(parameterName),
    )

private fun JsonObject.toKoogParameterType(parameterName: String): ToolParameterType {
    val rawType = this["type"]
        ?: error("Tool parameter '$parameterName' is missing its JSON Schema type.")
    if (rawType is JsonArray) {
        val variants = rawType.mapIndexed { index, type ->
            val typeName = type.jsonPrimitive.contentOrNull
                ?: error("Tool parameter '$parameterName' has an invalid union type.")
            ToolParameterDescriptor(
                name = "${parameterName}_$index",
                description = "",
                type = typeName.toKoogScalarType(parameterName),
            )
        }
        return ToolParameterType.AnyOf(variants.toTypedArray())
    }

    val typeName = rawType.jsonPrimitive.contentOrNull
        ?: error("Tool parameter '$parameterName' has an invalid JSON Schema type.")
    val enumValues = (this["enum"] as? JsonArray)?.map { value -> value.jsonPrimitive.content }
    if (enumValues != null) {
        require(typeName == "string") {
            "Koog enum parameters currently require string values ('$parameterName')."
        }
        return ToolParameterType.Enum(enumValues.toTypedArray())
    }

    return when (typeName) {
        "string" -> ToolParameterType.String
        "integer" -> ToolParameterType.Integer
        "number" -> ToolParameterType.Float
        "boolean" -> ToolParameterType.Boolean
        "null" -> ToolParameterType.Null
        "array" -> {
            val items = this["items"] as? JsonObject
                ?: error("Array parameter '$parameterName' must declare an item schema.")
            items.toKoogParameterType("${parameterName}_item")
                .let { ToolParameterType.List(it) }
        }
        "object" -> {
            val properties = (this["properties"] as? JsonObject)
                .orEmpty()
                .map { (propertyName, propertySchema) ->
                    val objectSchema = propertySchema as? JsonObject
                        ?: error("Nested parameter '$parameterName.$propertyName' must have an object schema.")
                    objectSchema.toKoogParameter(propertyName)
                }
            val required = (this["required"] as? JsonArray)
                .orEmpty()
                .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            val additionalProperties = this["additionalProperties"]
            val allowsAdditionalProperties = (additionalProperties as? JsonPrimitive)?.booleanOrNull
            val additionalPropertiesType = (additionalProperties as? JsonObject)
                ?.toKoogParameterType("${parameterName}_additional")
            ToolParameterType.Object(
                properties = properties,
                requiredProperties = required,
                additionalProperties = allowsAdditionalProperties,
                additionalPropertiesType = additionalPropertiesType,
            )
        }
        else -> error("Tool parameter '$parameterName' uses unsupported JSON Schema type '$typeName'.")
    }
}

private fun String.toKoogScalarType(parameterName: String): ToolParameterType = when (this) {
    "string" -> ToolParameterType.String
    "integer" -> ToolParameterType.Integer
    "number" -> ToolParameterType.Float
    "boolean" -> ToolParameterType.Boolean
    "null" -> ToolParameterType.Null
    else -> error("Tool parameter '$parameterName' has unsupported union type '$this'.")
}

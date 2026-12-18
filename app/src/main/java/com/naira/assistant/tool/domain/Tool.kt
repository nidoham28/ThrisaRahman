package com.naira.assistant.tool.domain

import com.naira.assistant.util.JsonArray
import com.naira.assistant.util.JsonObject
import com.naira.assistant.util.JsonParser
import com.naira.assistant.util.JsonString
import com.naira.assistant.util.JsonValue
import com.naira.assistant.util.asStringOrNull
import com.naira.assistant.util.field

/**
 * A capability the model may invoke, with a JSON-Schema style parameter description.
 *
 * Implement this interface directly for tools that need state or dependencies; for the common case
 * use [tool], or [actionTool] for a single tool that dispatches multiple actions.
 *
 * Rules of the road: validate every argument, return a short string, and never throw —
 * [com.naira.assistant.tool.ToolRegistry] turns exceptions into an `Error: …` result,
 * but the model recovers faster from a precise message.
 */
interface Tool {

    /** Function name exposed to the model; must be unique inside a registry. */
    val name: String

    /** One-line description that tells the model when to use this tool. */
    val description: String

    /** JSON schema describing the accepted arguments; defaults to "no arguments". */
    val parametersSchema: JsonValue get() = ToolSchema.noArguments()

    /** Runs the tool. Implementations must validate their own input and never throw. */
    suspend fun invoke(arguments: JsonValue): String
}

/** Creates a stateless single-action [Tool] without subclassing. */
fun tool(
    name: String,
    description: String,
    parameters: JsonValue = ToolSchema.noArguments(),
    handler: suspend (JsonValue) -> String,
): Tool = object : Tool {
    override val name: String = name
    override val description: String = description
    override val parametersSchema: JsonValue = parameters
    override suspend fun invoke(arguments: JsonValue): String = handler(arguments)
}

/** A single sub-action inside a multi-action [actionTool]. */
data class ToolAction(
    val name: String,
    val description: String,
    val properties: Map<String, JsonValue> = emptyMap(),
    val required: List<String> = emptyList(),
    val handler: suspend (JsonValue) -> String,
)

/** DSL builder for [actionTool]. */
class ActionToolBuilder(private val toolName: String) {
    private val actions = LinkedHashMap<String, ToolAction>()

    fun action(
        name: String,
        description: String,
        vararg properties: Pair<String, JsonValue>,
        required: List<String> = emptyList(),
        handler: suspend (JsonValue) -> String,
    ) {
        require(name !in actions) { "Duplicate action '$name' in tool '$toolName'." }
        actions[name] = ToolAction(
            name = name,
            description = description,
            properties = properties.toMap(LinkedHashMap(properties.size)),
            required = required,
            handler = handler,
        )
    }

    internal fun build(baseDescription: String): Tool {
        require(actions.isNotEmpty()) { "Tool '$toolName' must define at least one action." }

        val mergedProperties = LinkedHashMap<String, JsonValue>()
        mergedProperties["action"] = ToolSchema.string(
            description = "Action to perform.",
            values = actions.keys.toList(),
        )
        for (action in actions.values) {
            for ((propName, propSchema) in action.properties) {
                mergedProperties.putIfAbsent(propName, propSchema)
            }
        }

        val actionSummary = actions.values.joinToString(" | ") { action ->
            val req = if (action.required.isNotEmpty()) " (requires: ${action.required.joinToString()})" else ""
            "${action.name}: ${action.description}$req"
        }

        val schema = ToolSchema.objectSchema(
            properties = mergedProperties,
            required = listOf("action"),
        )

        return object : Tool {
            override val name: String = toolName
            override val description: String = "$baseDescription Actions: $actionSummary"
            override val parametersSchema: JsonValue = schema

            override suspend fun invoke(arguments: JsonValue): String {
                val obj = arguments as? JsonObject
                    ?: return "Error: Arguments must be a JSON object."

                val actionName = arguments.field("action").asStringOrNull()
                    ?: return "Error: 'action' is required. Valid actions: ${actions.keys.joinToString()}."

                val action = actions[actionName]
                    ?: return "Error: Unknown action '$actionName'. Valid actions: ${actions.keys.joinToString()}."

                val missing = action.required.filter { it !in obj.fields }
                if (missing.isNotEmpty()) {
                    return "Error: Action '$actionName' requires: ${missing.joinToString()}."
                }

                return action.handler(arguments)
            }
        }
    }
}

/**
 * Creates a single [Tool] that routes multiple sub-actions via an `"action"` enum argument.
 * Merges all action properties into one provider-compatible object schema and validates
 * per-action required fields at runtime.
 */
fun actionTool(
    name: String,
    description: String,
    block: ActionToolBuilder.() -> Unit,
): Tool = ActionToolBuilder(name).apply(block).build(description)

/**
 * Builders for the JSON-Schema fragment a [Tool] advertises to the model.
 */
object ToolSchema {

    /** Root (or nested) object schema: `{"type":"object","properties":{…},"required":[…]}`. */
    fun objectSchema(
        vararg properties: Pair<String, JsonValue>,
        required: List<String> = emptyList(),
        description: String? = null,
    ): JsonObject = objectSchema(
        properties = properties.toMap(LinkedHashMap<String, JsonValue>(properties.size)),
        required = required,
        description = description,
    )

    /** Map-based counterpart of the vararg overload, for schemas assembled at runtime. */
    fun objectSchema(
        properties: Map<String, JsonValue>,
        required: List<String> = emptyList(),
        description: String? = null,
    ): JsonObject {
        val fields = LinkedHashMap<String, JsonValue>()
        fields["type"] = JsonString("object")
        if (description != null) fields["description"] = JsonString(description)
        fields["properties"] = JsonObject(LinkedHashMap(properties))
        if (required.isNotEmpty()) fields["required"] = JsonArray(required.map { JsonString(it) })
        return JsonObject(fields)
    }

    /** Schema for a tool that takes no arguments. */
    fun noArguments(): JsonObject = objectSchema()

    /** `{"type":"string"}`, optionally restricted to [values] (an `enum`). */
    fun string(description: String? = null, values: List<String> = emptyList()): JsonObject {
        val fields = LinkedHashMap<String, JsonValue>()
        fields["type"] = JsonString("string")
        if (description != null) fields["description"] = JsonString(description)
        if (values.isNotEmpty()) fields["enum"] = JsonArray(values.map { JsonString(it) })
        return JsonObject(fields)
    }

    /** `{"type":"number"}`: any finite decimal. */
    fun number(description: String? = null): JsonObject = scalar("number", description)

    /** `{"type":"integer"}`: whole numbers only, with optional bounds and default. */
    fun integer(
        description: String? = null,
        minimum: Int? = null,
        maximum: Int? = null,
        default: Int? = null,
    ): JsonObject {
        val fields = scalarFields("integer", description)
        minimum?.let { fields["minimum"] = com.naira.assistant.util.JsonNumber(it.toDouble()) }
        maximum?.let { fields["maximum"] = com.naira.assistant.util.JsonNumber(it.toDouble()) }
        default?.let { fields["default"] = com.naira.assistant.util.JsonNumber(it.toDouble()) }
        return JsonObject(fields)
    }

    /** `{"type":"boolean"}`. */
    fun boolean(description: String? = null): JsonObject = scalar("boolean", description)

    /** `{"type":"array","items":…}`: a list whose elements match [items]. */
    fun array(items: JsonValue, description: String? = null): JsonObject {
        val fields = LinkedHashMap<String, JsonValue>()
        fields["type"] = JsonString("array")
        if (description != null) fields["description"] = JsonString(description)
        fields["items"] = items
        return JsonObject(fields)
    }

    private fun scalar(type: String, description: String?): JsonObject {
        return JsonObject(scalarFields(type, description))
    }

    private fun scalarFields(type: String, description: String?): LinkedHashMap<String, JsonValue> {
        val fields = LinkedHashMap<String, JsonValue>()
        fields["type"] = JsonString(type)
        if (description != null) fields["description"] = JsonString(description)
        return fields
    }
}

/** Declares a tool to a provider in a wire-agnostic way. */
data class ToolSpec(
    val name: String,
    val description: String,
    val parameters: JsonValue,
    val executionTimeoutMillis: Long? = null,
)

/** A tool invocation requested by the model. */
data class ToolCall(
    val id: String,
    val name: String,
    /** Raw JSON text of the arguments, exactly as the provider sent them. */
    val arguments: String = "{}",
) {
    /** Arguments decoded for tool execution; never `null`. */
    val decodedArguments: JsonValue
        get() = JsonParser.parseOrNull(arguments) ?: JsonObject(emptyMap())
}
package com.naira.assistant.ai.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart

@Serializable
@SerialName("me.rerere.ai.core.Tool")
data class Tool(
    val name: String,
    val description: String,
    val parameters: () -> InputSchema? = { null },
    val systemPrompt: (model: Model, messages: List<UIMessage>) -> String = { _, _ -> "" },
    val needsApproval: (JsonElement) -> Boolean = { false },
    val execute: suspend (JsonElement) -> List<UIMessagePart>,
    val parallelizable: Boolean = false,
    val executionTimeoutMillis: Long? = null,
)

@Serializable
@SerialName("me.rerere.ai.core.InputSchema")
sealed class InputSchema {
    @Serializable
    @SerialName("object")
    data class Obj(
        val properties: JsonObject,
        val required: List<String>? = null,
    ) : InputSchema()
}

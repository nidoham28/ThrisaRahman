package me.rerere.ai.provider.providers.openai

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import me.rerere.common.http.jsonArrayOrNull
import me.rerere.common.http.jsonObjectOrNull
import me.rerere.common.http.jsonPrimitiveOrNull

internal data class ChatCompletionsContent(
    val text: String,
    val reasoning: String?,
)

/**
 * Parses the content inside a response / delta.
 *
 * It is usually a string; with Mistral's reasoning enabled it is a block list, and the thinking field of a thinking
 * block is itself a text block list.
 * When streaming, the frame where thinking ends carries both the closing thinking block and the answer's first text
 * block, so every block must be iterated.
 * https://docs.mistral.ai/capabilities/reasoning
 */
internal fun parseChatCompletionsContent(content: JsonElement?): ChatCompletionsContent {
    content?.jsonPrimitiveOrNull?.contentOrNull?.let { return ChatCompletionsContent(it, null) }
    val chunks = content?.jsonArrayOrNull ?: return ChatCompletionsContent("", null)

    val text = StringBuilder()
    val reasoning = StringBuilder()
    chunks.forEach { element ->
        val chunk = element.jsonObjectOrNull ?: return@forEach
        when (chunk["type"]?.jsonPrimitiveOrNull?.contentOrNull) {
            "text" -> text.append(chunk["text"]?.jsonPrimitiveOrNull?.contentOrNull.orEmpty())
            "thinking" -> chunk["thinking"]?.jsonArrayOrNull?.forEach { inner ->
                val innerChunk = inner.jsonObjectOrNull ?: return@forEach
                if (innerChunk["type"]?.jsonPrimitiveOrNull?.contentOrNull == "text") {
                    reasoning.append(innerChunk["text"]?.jsonPrimitiveOrNull?.contentOrNull.orEmpty())
                }
            }
        }
    }
    return ChatCompletionsContent(text.toString(), reasoning.toString().ifEmpty { null })
}

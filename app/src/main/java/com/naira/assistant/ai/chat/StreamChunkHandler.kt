package com.naira.assistant.ai.chat

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.naira.assistant.ai.AssistantGenerationResult
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.core.MessageRole
import com.naira.assistant.ai.core.TokenUsage
import com.naira.assistant.ai.core.merge
import com.naira.assistant.ai.util.json
import kotlin.time.Clock

/**
 * Merges the generic stream events produced by the model transport into a single [UIMessage].
 *
 * Text, reasoning, and images may arrive interleaved, so updating only the last part is not enough. When this class
 * receives the corresponding `Start` event it records the position of the event id in [UIMessage.parts]; later
 * `Delta`, `Snapshot`, and `End` events locate and update that part by the same id. Tool calls are located directly
 * by [UIMessagePart.Tool.toolCallId].
 *
 * [handle] does not modify the passed-in message list; it returns a new list containing the updated message. If the
 * list does not end with an assistant message, the first event creates an empty assistant message automatically.
 * After [StreamChunk.Finish] is received, the message is marked complete and internal state is cleared.
 *
 * ## How it works
 *
 * 1. Receive one [StreamChunk] and check that the message list is not empty.
 * 2. If the list does not end with an assistant message, create an empty assistant message with the current [model] id.
 * 3. Update the assistant message according to the event type:
 *    - `TextStart/Delta/End`: create, append to, and end a text part.
 *    - `ReasoningStart/Delta/End`: create a reasoning part, append to it, and record its completion time.
 *    - `ToolCallStart/Delta/End`: create a tool part by call id and incrementally concatenate the tool name and input arguments.
 *    - `ServerToolStart/InputDelta/InputEnd/End`: track the JSON input, result, and status of server-side tools.
 *    - `ImageStart/Delta/End`: create an image part and incrementally append Base64 data.
 *    - `ImageSnapshot`: replace the old data of the image with the same id with the latest complete Base64 snapshot.
 *    - `Annotations`: append and deduplicate message annotations.
 *    - `Usage`: merge this usage into the message's existing token usage.
 *    - `Finish`: set the message completion time, end any reasoning part still open, and clear the event indexes.
 * 4. Use [UIMessage.copy] to produce the updated assistant message, replace it at the end of the list, and return the
 *    new list.
 *
 * A typical call sequence for one text stream looks like this:
 *
 * ```
 * TextStart(id) -> TextDelta(id, ...) -> TextDelta(id, ...) -> TextEnd(id) -> Finish
 * ```
 *
 * [StreamChunk.Finish] only means the response stream ended normally and is not guaranteed to arrive. On network
 * errors, protocol parse failures, or when the caller cancels the Flow, the stream may end with an exception. In that
 * case the content merged so far is kept, but the message's `finishedAt` may be null, and reasoning parts that never
 * received `ReasoningEnd` are not ended by this class either. The caller should perform any necessary UI cleanup in
 * the Flow's completion or exception handler and discard the current handler; do not reuse it for the next response
 * stream.
 *
 * This class holds the merge state of one response stream and is not a stateless transformer. Every concurrent
 * response stream must use its own instance, and events must be handed to the same instance in transport order
 * produced them.
 */
class StreamChunkHandler(private val model: Model? = null) {
    // The map value is the index of the corresponding part in the current assistant message's parts list.
    private val textPartIndexes = mutableMapOf<String, Int>()
    private val reasoningPartIndexes = mutableMapOf<String, Int>()
    private val imagePartIndexes = mutableMapOf<String, Int>()
    private val serverToolInputBuffers = mutableMapOf<String, StringBuilder>()

    /**
     * Merges one [chunk] into the assistant message at the end of the message list and returns the new message list.
     *
     * @throws IllegalArgumentException when [messages] is empty
     */
    fun handle(messages: List<UIMessage>, chunk: StreamChunk): List<UIMessage> {
        require(messages.isNotEmpty()) { "messages must not be empty" }

        val targetMessages = if (messages.last().role != MessageRole.ASSISTANT) {
            messages + UIMessage(modelId = model?.id, role = MessageRole.ASSISTANT, parts = emptyList())
        } else {
            messages
        }
        val updatedMessage = append(targetMessages.last(), chunk)
        return targetMessages.dropLast(1) + updatedMessage
    }

    private fun append(message: UIMessage, chunk: StreamChunk): UIMessage = with(message) {
        when (chunk) {
            is StreamChunk.TextStart -> {
                if (chunk.id in textPartIndexes) {
                    this
                } else {
                    copy(parts = parts + UIMessagePart.Text("", chunk.metadata)).also {
                        textPartIndexes[chunk.id] = parts.size
                    }
                }
            }
            is StreamChunk.TextDelta -> {
                val index = textPartIndexes[chunk.id]
                // Tolerate a stream that never sends Start: on the first Delta, create the corresponding part directly.
                if (index == null || parts.getOrNull(index) !is UIMessagePart.Text) {
                    copy(parts = parts + UIMessagePart.Text(chunk.text, chunk.metadata)).also {
                        textPartIndexes[chunk.id] = parts.size
                    }
                } else {
                    copy(parts = parts.toMutableList().apply {
                        val text = get(index) as UIMessagePart.Text
                        set(
                            index,
                            text.copy(
                                text = text.text + chunk.text,
                                metadata = chunk.metadata ?: text.metadata,
                            )
                        )
                    })
                }
            }

            is StreamChunk.TextEnd -> this.also { textPartIndexes.remove(chunk.id) }
            is StreamChunk.ReasoningStart -> {
                if (chunk.id in reasoningPartIndexes) {
                    this
                } else {
                    copy(parts = parts + UIMessagePart.Reasoning(
                        reasoning = "",
                        createdAt = Clock.System.now(),
                        finishedAt = null,
                        metadata = chunk.metadata,
                        reasoningType = chunk.reasoningType,
                    )).also { reasoningPartIndexes[chunk.id] = parts.size }
                }
            }

            is StreamChunk.ReasoningDelta -> {
                val index = reasoningPartIndexes[chunk.id]
                if (index == null || parts.getOrNull(index) !is UIMessagePart.Reasoning) {
                    copy(parts = parts + UIMessagePart.Reasoning(
                        reasoning = chunk.text,
                        createdAt = Clock.System.now(),
                        finishedAt = null,
                        metadata = chunk.metadata,
                        reasoningType = chunk.reasoningType,
                    )).also { reasoningPartIndexes[chunk.id] = parts.size }
                } else {
                    copy(parts = parts.toMutableList().apply {
                        val reasoning = get(index) as UIMessagePart.Reasoning
                        set(index, reasoning.copy(
                            reasoning = reasoning.reasoning + chunk.text,
                            metadata = chunk.metadata ?: reasoning.metadata,
                            reasoningType = chunk.reasoningType,
                        ))
                    })
                }
            }

            is StreamChunk.ReasoningEnd -> {
                val index = reasoningPartIndexes.remove(chunk.id)
                if (index == null || parts.getOrNull(index) !is UIMessagePart.Reasoning) {
                    this
                } else {
                    copy(parts = parts.toMutableList().apply {
                        val reasoning = get(index) as UIMessagePart.Reasoning
                        set(index, reasoning.copy(
                            finishedAt = Clock.System.now(),
                            metadata = chunk.metadata ?: reasoning.metadata,
                        ))
                    })
                }
            }

            is StreamChunk.ToolCallStart -> {
                if (parts.any { it is UIMessagePart.Tool && it.toolCallId == chunk.id }) {
                    this
                } else {
                    copy(parts = parts + UIMessagePart.Tool(
                        toolCallId = chunk.id,
                        toolName = chunk.toolName,
                        input = "",
                        metadata = chunk.metadata,
                    ))
                }
            }

            is StreamChunk.ToolCallDelta -> copy(parts = parts.map { part ->
                // Tool calls can be generated in parallel, so the target is identified by toolCallId rather than part position.
                if (part is UIMessagePart.Tool && part.toolCallId == chunk.id) {
                    part.copy(
                        toolName = part.toolName + chunk.toolNameDelta,
                        input = part.input + chunk.inputDelta,
                        metadata = chunk.metadata ?: part.metadata,
                    )
                } else {
                    part
                }
            })

            is StreamChunk.ToolCallEnd -> copy(parts = parts.map { part ->
                if (part is UIMessagePart.Tool && part.toolCallId == chunk.id) {
                    part.copy(metadata = chunk.metadata ?: part.metadata)
                } else {
                    part
                }
            })
            is StreamChunk.ToolCallOutput -> copy(parts = parts.map { part ->
                if (part is UIMessagePart.Tool && part.toolCallId == chunk.id) {
                    part.copy(output = listOf(UIMessagePart.Text(chunk.output)))
                } else {
                    part
                }
            })
            is StreamChunk.ServerToolStart -> {
                val index = parts.indexOfFirst {
                    it is UIMessagePart.ServerTool && it.toolCallId == chunk.id
                }
                if (index < 0) {
                    copy(parts = parts + UIMessagePart.ServerTool(
                        toolCallId = chunk.id,
                        toolName = chunk.toolName,
                        input = chunk.input,
                        status = ServerToolStatus.IN_PROGRESS,
                        metadata = chunk.metadata,
                    ))
                } else {
                    copy(parts = parts.toMutableList().apply {
                        val tool = get(index) as UIMessagePart.ServerTool
                        set(index, tool.copy(
                            toolName = chunk.toolName.ifBlank { tool.toolName },
                            input = chunk.input ?: tool.input,
                            metadata = mergeMetadata(tool.metadata, chunk.metadata),
                        ))
                    })
                }
            }

            is StreamChunk.ServerToolInputDelta -> {
                val buffer = serverToolInputBuffers.getOrPut(chunk.id) { StringBuilder() }
                buffer.append(chunk.inputDelta)
                updateServerTool(chunk.id) { tool ->
                    tool.copy(metadata = mergeMetadata(tool.metadata, chunk.metadata))
                }
            }

            is StreamChunk.ServerToolInputEnd -> {
                val input = serverToolInputBuffers.remove(chunk.id)?.toString()?.takeIf { it.isNotBlank() }
                    ?.let(::parseServerToolJson)
                if (input == null) this else updateServerTool(chunk.id) { it.copy(input = input) }
            }

            is StreamChunk.ServerToolEnd -> {
                val bufferedInput = serverToolInputBuffers.remove(chunk.id)?.toString()?.takeIf { it.isNotBlank() }
                    ?.let(::parseServerToolJson)
                val index = parts.indexOfFirst {
                    it is UIMessagePart.ServerTool && it.toolCallId == chunk.id
                }
                if (index < 0) {
                    copy(parts = parts + UIMessagePart.ServerTool(
                        toolCallId = chunk.id,
                        toolName = "",
                        input = chunk.input ?: bufferedInput,
                        output = chunk.output,
                        status = chunk.status,
                        metadata = chunk.metadata,
                    ))
                } else {
                    updateServerTool(chunk.id) { tool ->
                        tool.copy(
                            input = chunk.input ?: bufferedInput ?: tool.input,
                            output = chunk.output ?: tool.output,
                            status = chunk.status,
                            metadata = mergeMetadata(tool.metadata, chunk.metadata),
                        )
                    }
                }
            }
            is StreamChunk.ImageStart -> {
                if (chunk.id in imagePartIndexes) {
                    this
                } else {
                    copy(parts = parts + UIMessagePart.Image(
                        url = "data:${chunk.mimeType};base64,",
                        metadata = chunk.metadata,
                    )).also { imagePartIndexes[chunk.id] = parts.size }
                }
            }

            is StreamChunk.ImageDelta -> {
                val index = imagePartIndexes[chunk.id]
                if (index == null || parts.getOrNull(index) !is UIMessagePart.Image) {
                    copy(parts = parts + UIMessagePart.Image(chunk.data, chunk.metadata)).also {
                        imagePartIndexes[chunk.id] = parts.size
                    }
                } else {
                    copy(parts = parts.toMutableList().apply {
                        val image = get(index) as UIMessagePart.Image
                        set(index, image.copy(
                            url = image.url + chunk.data,
                            metadata = chunk.metadata ?: image.metadata,
                        ))
                    })
                }
            }

            is StreamChunk.ImageSnapshot -> {
                val index = imagePartIndexes[chunk.id]
                if (index == null || parts.getOrNull(index) !is UIMessagePart.Image) {
                    copy(
                        parts = parts + UIMessagePart.Image(
                            url = "data:image/png;base64,${chunk.data}",
                            metadata = chunk.metadata,
                        )
                    ).also { imagePartIndexes[chunk.id] = parts.size }
                } else {
                    copy(parts = parts.toMutableList().apply {
                        val image = get(index) as UIMessagePart.Image
                        // A Snapshot is one complete renderable image, so only the data part of the data URL is replaced;
                        // unlike ImageDelta, it does not append data after the previous frame.
                        val dataUrlPrefix = image.url.substringBefore(",").takeIf { it.startsWith("data:") }
                            ?: "data:image/png;base64"
                        set(index, image.copy(
                            url = "$dataUrlPrefix,${chunk.data}",
                            metadata = chunk.metadata ?: image.metadata,
                        ))
                    })
                }
            }

            is StreamChunk.ImageEnd -> this.also { imagePartIndexes.remove(chunk.id) }
            is StreamChunk.Annotations -> copy(annotations = (annotations + chunk.annotations).distinct())
            is StreamChunk.Usage -> copy(usage = usage.merge(chunk.usage))
            is StreamChunk.Finish -> copy(
                finishedAt = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
            ).finishReasoning().also {
                // Finish also ends reasoning blocks that were never explicitly ended and releases this stream's index state.
                textPartIndexes.clear()
                reasoningPartIndexes.clear()
                imagePartIndexes.clear()
                serverToolInputBuffers.clear()
            }
        }
    }

    private fun UIMessage.updateServerTool(
        id: String,
        transform: (UIMessagePart.ServerTool) -> UIMessagePart.ServerTool,
    ): UIMessage = copy(parts = parts.map { part ->
        if (part is UIMessagePart.ServerTool && part.toolCallId == id) transform(part) else part
    })
}

private fun parseServerToolJson(value: String) = runCatching {
    json.parseToJsonElement(value)
}.getOrElse { JsonPrimitive(value) }

private fun mergeMetadata(old: JsonObject?, new: JsonObject?): JsonObject? = when {
    old == null -> new
    new == null -> old
    else -> JsonObject(old + new)
}

internal fun List<UIMessage>.handleTextGenerationResult(
    result: AssistantGenerationResult,
    model: Model? = null,
): List<UIMessage> {
    require(isNotEmpty()) { "messages must not be empty" }
    val incoming = result.message.copy(
        modelId = model?.id,
        usage = result.usage,
        finishedAt = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()),
    ).finishReasoning()
    return if (last().role != incoming.role) {
        this + incoming
    } else {
        dropLast(1) + last().appendMessage(incoming).copy(
            modelId = model?.id ?: last().modelId,
            usage = last().usage.merge(result.usage ?: TokenUsage()),
            finishedAt = incoming.finishedAt,
        ).finishReasoning()
    }
}

private fun UIMessage.appendMessage(delta: UIMessage): UIMessage {
    var newParts = delta.parts.fold(parts) { acc, deltaPart ->
        when (deltaPart) {
            is UIMessagePart.Text -> {
                if (deltaPart.text.isEmpty()) {
                    acc
                } else {
                    val lastPart = acc.lastOrNull()
                    if (lastPart is UIMessagePart.Text) {
                        acc.dropLast(1) + lastPart.copy(text = lastPart.text + deltaPart.text)
                    } else {
                        acc + deltaPart
                    }
                }
            }

            // Non-streaming parsing already produces complete renderable URLs (data URI or http), so each image here is a
            // complete image on its own; URLs must not be concatenated and no data prefix may be added.
            is UIMessagePart.Image -> acc + deltaPart

            is UIMessagePart.Reasoning -> {
                // In non-streaming results every reasoning block is complete, and metadata such as the signature is only
                // valid for its own block; carrying it over to an adjacent block fails validation when sent back.
                if (deltaPart.reasoning.isEmpty() && deltaPart.metadata == null) acc else acc + deltaPart
            }

            is UIMessagePart.Tool -> {
                if (deltaPart.toolCallId.isBlank()) {
                    val lastTool = acc.lastOrNull { it is UIMessagePart.Tool } as? UIMessagePart.Tool
                    if (lastTool != null) {
                        acc.map { part -> if (part === lastTool) part.merge(deltaPart) else part }
                    } else {
                        acc + deltaPart.copy()
                    }
                } else {
                    val existingPart = acc.find {
                        it is UIMessagePart.Tool && it.toolCallId == deltaPart.toolCallId
                    } as? UIMessagePart.Tool
                    if (existingPart == null) {
                        acc + deltaPart.copy()
                    } else {
                        acc.map { part ->
                            if (part is UIMessagePart.Tool && part.toolCallId == deltaPart.toolCallId) {
                                part.merge(deltaPart)
                            } else {
                                part
                            }
                        }
                    }
                }
            }

            is UIMessagePart.ServerTool -> {
                val existingPart = acc.find {
                    it is UIMessagePart.ServerTool && it.toolCallId == deltaPart.toolCallId
                } as? UIMessagePart.ServerTool
                if (existingPart == null) {
                    acc + deltaPart
                } else {
                    acc.map { part ->
                        if (part is UIMessagePart.ServerTool && part.toolCallId == deltaPart.toolCallId) {
                            part.copy(
                                toolName = deltaPart.toolName.ifBlank { part.toolName },
                                input = deltaPart.input ?: part.input,
                                output = deltaPart.output ?: part.output,
                                status = deltaPart.status,
                                metadata = mergeMetadata(part.metadata, deltaPart.metadata),
                            )
                        } else {
                            part
                        }
                    }
                }
            }

            else -> acc
        }
    }

    if (parts.filterIsInstance<UIMessagePart.Reasoning>().isNotEmpty() &&
        delta.parts.filterIsInstance<UIMessagePart.Reasoning>().isEmpty()
    ) {
        newParts = newParts.map { part ->
            if (part is UIMessagePart.Reasoning && part.finishedAt == null) {
                part.copy(finishedAt = Clock.System.now())
            } else {
                part
            }
        }
    }

    return copy(
        parts = newParts,
        annotations = delta.annotations.ifEmpty { annotations },
    )
}

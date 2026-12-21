package com.naira.assistant.ai.koog

import ai.koog.prompt.streaming.StreamFrame
import com.naira.assistant.ai.chat.GoogleThoughtMetadata
import com.naira.assistant.ai.chat.StreamChunk
import com.naira.assistant.ai.chat.toMetadata
import com.naira.assistant.domain.settings.AssistantProviderApiType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

internal data class KoogStreamToolCall(
    val id: String,
    val name: String,
    val arguments: String,
)

internal class KoogStreamToolCallAssembler(
    private val separateCallsOnNameChange: Boolean = false,
    private val argumentsAreSnapshots: Boolean = false,
) {
    private data class Buffer(
        var id: String? = null,
        var index: Int? = null,
        val name: StringBuilder = StringBuilder(),
        val arguments: StringBuilder = StringBuilder(),
    )

    private val buffers = mutableListOf<Buffer>()

    fun add(frame: StreamFrame.ToolCallDelta) {
        val buffer = bufferFor(frame.id, frame.index, frame.name)
        frame.name?.let { name ->
            if (!separateCallsOnNameChange || buffer.name.isEmpty()) {
                buffer.name.append(name)
            }
        }
        frame.content?.let { arguments ->
            if (argumentsAreSnapshots) {
                buffer.arguments.clear()
            }
            buffer.arguments.append(arguments)
        }
    }

    fun complete(frame: StreamFrame.ToolCallComplete) {
        val buffer = bufferFor(frame.id, frame.index, frame.name)
        appendMissingSuffix(buffer.name, frame.name)
        if (argumentsAreSnapshots) {
            if (buffer.arguments.isEmpty()) buffer.arguments.append(frame.content)
        } else {
            appendMissingSuffix(buffer.arguments, frame.content)
        }
    }

    fun finish(): List<KoogStreamToolCall> {
        val usedIds = mutableSetOf<String>()
        return buffers.mapIndexed { index, buffer ->
            val name = buffer.name.toString()
            require(name.isNotBlank()) {
                "Model response contained a tool call without a function name (index ${buffer.index ?: index})."
            }
            val baseId = buffer.id ?: "tool-${buffer.index ?: index}"
            var id = baseId
            var suffix = 1
            while (!usedIds.add(id)) {
                id = "$baseId-${suffix++}"
            }
            KoogStreamToolCall(
                id = id,
                name = name,
                arguments = buffer.arguments.toString().ifBlank { "{}" },
            )
        }
    }

    private fun bufferFor(id: String?, index: Int?, name: String?): Buffer {
        val normalizedId = id?.takeUnless(String::isBlank)
        val matchingId = normalizedId?.let { callId -> buffers.firstOrNull { it.id == callId } }
        val matchingIndex = buffers.filter { buffer ->
            (if (index == null) buffer.index == null else buffer.index == index) &&
                (normalizedId == null || buffer.id == null) &&
                (!separateCallsOnNameChange || name.isNullOrBlank() ||
                    buffer.name.isEmpty() || buffer.name.toString() == name)
        }.singleOrNull()
        val buffer = matchingId ?: matchingIndex ?: Buffer().also(buffers::add)
        if (normalizedId != null) buffer.id = normalizedId
        if (index != null) buffer.index = index
        return buffer
    }

    private fun appendMissingSuffix(target: StringBuilder, completeValue: String) {
        if (completeValue.isBlank()) return
        val current = target.toString()
        if (current.isEmpty()) {
            target.append(completeValue)
        } else if (completeValue.startsWith(current)) {
            target.append(completeValue.removePrefix(current))
        }
    }
}

internal fun Flow<StreamFrame>.toStreamChunks(
    apiType: AssistantProviderApiType,
    googleThoughtSignatures: GoogleThoughtSignatureStore? = null,
): Flow<StreamChunk> = flow {
    val textBuffers = mutableMapOf<String, StringBuilder>()
    val reasoningBuffers = mutableMapOf<String, StringBuilder>()
    val toolCalls = KoogStreamToolCallAssembler(
        separateCallsOnNameChange = apiType == AssistantProviderApiType.GEMINI,
        argumentsAreSnapshots = apiType == AssistantProviderApiType.GEMINI,
    )

    collect { frame ->
        when (frame) {
            is StreamFrame.TextDelta -> {
                val id = "text-${frame.index ?: 0}"
                val buffer = textBuffers.getOrPut(id) {
                    emit(StreamChunk.TextStart(id))
                    StringBuilder()
                }
                buffer.append(frame.text)
                emit(StreamChunk.TextDelta(id, frame.text))
            }
            is StreamFrame.TextComplete -> {
                val id = "text-${frame.index ?: 0}"
                val buffer = textBuffers.getOrPut(id) {
                    emit(StreamChunk.TextStart(id))
                    StringBuilder()
                }
                val missing = frame.text.removePrefix(buffer.toString())
                if (missing.isNotEmpty()) {
                    buffer.append(missing)
                    emit(StreamChunk.TextDelta(id, missing))
                }
                emit(StreamChunk.TextEnd(id))
            }
            is StreamFrame.ReasoningDelta -> {
                val id = frame.id ?: "reasoning-${frame.index ?: 0}"
                val text = frame.text ?: frame.summary.orEmpty()
                val buffer = reasoningBuffers.getOrPut(id) {
                    emit(StreamChunk.ReasoningStart(id))
                    StringBuilder()
                }
                buffer.append(text)
                if (text.isNotEmpty()) emit(StreamChunk.ReasoningDelta(id, text))
            }
            is StreamFrame.ReasoningComplete -> {
                val id = frame.id ?: "reasoning-${frame.index ?: 0}"
                val buffer = reasoningBuffers.getOrPut(id) {
                    emit(StreamChunk.ReasoningStart(id))
                    StringBuilder()
                }
                val content = frame.content.joinToString("")
                val missing = content.removePrefix(buffer.toString())
                if (missing.isNotEmpty()) {
                    buffer.append(missing)
                    emit(StreamChunk.ReasoningDelta(id, missing))
                }
                val metadata = googleThoughtSignatures?.takeReasoningMetadata(id)
                    ?: frame.encrypted?.takeIf(String::isNotBlank)
                        ?.let { GoogleThoughtMetadata(it).toMetadata() }
                emit(StreamChunk.ReasoningEnd(id, metadata = metadata))
            }
            is StreamFrame.ToolCallDelta -> toolCalls.add(frame)
            is StreamFrame.ToolCallComplete -> toolCalls.complete(frame)
            is StreamFrame.End -> {
                textBuffers.keys.forEach { emit(StreamChunk.TextEnd(it)) }
                reasoningBuffers.keys.forEach { id ->
                    emit(
                        StreamChunk.ReasoningEnd(
                            id,
                            metadata = googleThoughtSignatures?.takeReasoningMetadata(id),
                        ),
                    )
                }
                toolCalls.finish().forEach { toolCall ->
                    emit(StreamChunk.ToolCallStart(toolCall.id, toolCall.name))
                    emit(StreamChunk.ToolCallDelta(toolCall.id, inputDelta = toolCall.arguments))
                    emit(
                        StreamChunk.ToolCallEnd(
                            toolCall.id,
                            metadata = googleThoughtSignatures?.take(toolCall.id),
                        ),
                    )
                }
                frame.metaInfo.toTokenUsage()?.let { emit(StreamChunk.Usage(it)) }
                emit(
                    StreamChunk.Finish(
                        finishReason = frame.finishReason,
                        model = frame.metaInfo.modelId,
                    ),
                )
            }
        }
    }
}

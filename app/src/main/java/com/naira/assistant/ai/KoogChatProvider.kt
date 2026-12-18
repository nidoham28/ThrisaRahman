package com.naira.assistant.ai

import ai.koog.agents.core.tools.ToolDescriptor
import ai.koog.prompt.executor.clients.LLMClient
import ai.koog.prompt.streaming.StreamFrame
import com.naira.assistant.ai.chat.StreamChunk
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.provider.ProviderJsonCodec
import com.naira.assistant.ai.provider.chatgpt.toTokenUsage
import com.naira.assistant.domain.settings.AssistantProviderApiType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

internal data class KoogChatSettings(
    val apiKey: String,
    val baseUrl: String,
    val codec: ProviderJsonCodec,
) {
    val apiType: AssistantProviderApiType
        get() = codec.apiType
}

internal interface AgentModelProvider {
    suspend fun generateText(
        messages: List<UIMessage>,
        params: AssistantGenerationParams,
    ): AssistantGenerationResult

    suspend fun streamText(
        messages: List<UIMessage>,
        params: AssistantGenerationParams,
    ): Flow<StreamChunk>
}

internal class KoogChatProvider(
    private val setting: KoogChatSettings,
    private val tools: List<ToolDescriptor>,
) : AgentModelProvider {
    override suspend fun generateText(
        messages: List<UIMessage>,
        params: AssistantGenerationParams,
    ): AssistantGenerationResult = withClient { client ->
        val result = client.execute(
            setting.codec.encodePrompt(messages, params),
            setting.codec.encodeModel(params.model),
            tools,
        )
        setting.codec.decodeResponse(result, params.model.modelId)
    }

    override suspend fun streamText(
        messages: List<UIMessage>,
        params: AssistantGenerationParams,
    ): Flow<StreamChunk> = flow {
        val client = createClient()
        try {
            val textBuffers = mutableMapOf<String, StringBuilder>()
            val reasoningBuffers = mutableMapOf<String, StringBuilder>()
            val toolBuffers = mutableMapOf<String, Pair<StringBuilder, StringBuilder>>()
            client.executeStreaming(
                setting.codec.encodePrompt(messages, params),
                setting.codec.encodeModel(params.model),
                tools,
            ).collect { frame ->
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
                        emit(
                            StreamChunk.ReasoningEnd(
                                id,
                                metadata = setting.codec.takeReasoningMetadata(id),
                            ),
                        )
                    }
                    is StreamFrame.ToolCallDelta -> {
                        val id = frame.id ?: "tool-${frame.index ?: 0}"
                        val buffers = toolBuffers.getOrPut(id) {
                            emit(StreamChunk.ToolCallStart(id))
                            StringBuilder() to StringBuilder()
                        }
                        frame.name?.let { name ->
                            buffers.first.append(name)
                            if (name.isNotEmpty()) emit(StreamChunk.ToolCallDelta(id, toolNameDelta = name))
                        }
                        frame.content?.let { content ->
                            buffers.second.append(content)
                            emit(StreamChunk.ToolCallDelta(id, inputDelta = content))
                        }
                    }
                    is StreamFrame.ToolCallComplete -> {
                        val id = frame.id ?: "tool-${frame.index ?: 0}"
                        val buffers = toolBuffers.getOrPut(id) {
                            emit(StreamChunk.ToolCallStart(id))
                            StringBuilder() to StringBuilder()
                        }
                        val nameDelta = frame.name.removePrefix(buffers.first.toString())
                        val argsDelta = frame.content.removePrefix(buffers.second.toString())
                        if (nameDelta.isNotEmpty() || argsDelta.isNotEmpty()) {
                            emit(StreamChunk.ToolCallDelta(id, nameDelta, argsDelta))
                        }
                        emit(
                            StreamChunk.ToolCallEnd(
                                id,
                                metadata = setting.codec.takeToolCallMetadata(id),
                            ),
                        )
                    }
                    is StreamFrame.End -> {
                        textBuffers.keys.forEach { emit(StreamChunk.TextEnd(it)) }
                        reasoningBuffers.keys.forEach { id ->
                            emit(
                                StreamChunk.ReasoningEnd(
                                    id,
                                    metadata = setting.codec.takeReasoningMetadata(id),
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
        } finally {
            client.close()
        }
    }

    private suspend fun <T> withClient(block: suspend (LLMClient) -> T): T {
        val client = createClient()
        return try {
            block(client)
        } finally {
            client.close()
        }
    }

    private fun createClient(): LLMClient = setting.codec.createClient(setting.apiKey, setting.baseUrl)
}

package com.naira.assistant.ai

import ai.koog.agents.core.tools.ToolDescriptor
import ai.koog.http.client.ktor.KtorKoogHttpClient
import ai.koog.prompt.Prompt
import ai.koog.prompt.executor.clients.openai.OpenAILLMClient
import ai.koog.prompt.executor.clients.openai.OpenAIClientSettings
import ai.koog.prompt.llm.LLMCapability
import ai.koog.prompt.llm.LLMProvider
import ai.koog.prompt.llm.LLModel
import ai.koog.prompt.message.AttachmentContent
import ai.koog.prompt.message.AttachmentSource
import ai.koog.prompt.message.Message
import ai.koog.prompt.message.MessagePart
import ai.koog.prompt.message.RequestMetaInfo
import ai.koog.prompt.message.ResponseMetaInfo
import ai.koog.prompt.params.LLMParams
import ai.koog.prompt.streaming.StreamFrame
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonPrimitive
import com.naira.assistant.ai.core.MessageRole
import com.naira.assistant.ai.core.TokenUsage
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.model.ModelAbility
import com.naira.assistant.ai.chat.StreamChunk
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart
import com.naira.assistant.ai.util.encodeBase64
import java.util.UUID
import kotlin.time.Clock

internal data class KoogChatSettings(
    val apiKey: String,
    val baseUrl: String,
)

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
    private val clientSettings: OpenAIClientSettings
        get() = OpenAIClientSettings(
            baseUrl = setting.baseUrl,
            chatCompletionsPath = "chat/completions",
        )

    override suspend fun generateText(
        messages: List<UIMessage>,
        params: AssistantGenerationParams,
    ): AssistantGenerationResult = withClient { client ->
        val result = client.execute(
            createKoogPrompt(messages, params),
            params.model.toKoogModel(),
            tools,
        )
        val parts = result.parts.mapNotNull { it.toUiPart() }
        val usage = result.metaInfo.toTokenUsage()
        AssistantGenerationResult(
            id = result.id ?: UUID.randomUUID().toString(),
            model = result.metaInfo.modelId ?: params.model.modelId,
            message = UIMessage(
                role = MessageRole.ASSISTANT,
                parts = parts,
                usage = usage,
            ),
            finishReason = result.finishReason,
            usage = usage,
        )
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
                createKoogPrompt(messages, params),
                params.model.toKoogModel(),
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
                        emit(StreamChunk.ReasoningEnd(id))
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
                        emit(StreamChunk.ToolCallEnd(id))
                    }
                    is StreamFrame.End -> {
                        textBuffers.keys.forEach { emit(StreamChunk.TextEnd(it)) }
                        reasoningBuffers.keys.forEach { emit(StreamChunk.ReasoningEnd(it)) }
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

    private suspend fun <T> withClient(block: suspend (OpenAILLMClient) -> T): T {
        val client = createClient()
        return try {
            block(client)
        } finally {
            client.close()
        }
    }

    private fun createClient() = OpenAILLMClient(
        apiKey = setting.apiKey,
        settings = clientSettings,
        httpClientFactory = KtorKoogHttpClient.Factory(),
    )
}

private fun createKoogPrompt(
    messages: List<UIMessage>,
    params: AssistantGenerationParams,
): Prompt {
    val koogMessages = messages.flatMap(UIMessage::toKoogMessages)
    return Prompt(
        messages = koogMessages,
        id = params.sessionId ?: "assistant",
        params = params.toKoogParams(),
    )
}

internal fun UIMessage.toKoogMessages(): List<Message> {
    val requestMeta = RequestMetaInfo(Clock.System.now())
    val responseMeta = ResponseMetaInfo(Clock.System.now())
    val textParts = parts.mapNotNull { part ->
        when (part) {
            is UIMessagePart.Text -> MessagePart.Text(part.text)
            is UIMessagePart.Image -> part.toKoogAttachment()
            is UIMessagePart.Video -> part.toKoogVideoAttachment()
            is UIMessagePart.Audio -> part.toKoogAudioAttachment()
            is UIMessagePart.Document -> MessagePart.Attachment(
                AttachmentSource.File(
                    content = AttachmentContent.URL(part.url),
                    format = part.fileName.substringAfterLast('.', "txt"),
                    mimeType = part.mime,
                    fileName = part.fileName,
                ),
            )
            is UIMessagePart.Reasoning -> MessagePart.Reasoning(part.reasoning)
            is UIMessagePart.Tool -> null
            is UIMessagePart.Notice -> MessagePart.Text(part.text)
            else -> null
        }
    }
    val assistantParts = parts.mapNotNull { part ->
        when (part) {
            is UIMessagePart.Text -> MessagePart.Text(part.text)
            is UIMessagePart.Reasoning -> MessagePart.Reasoning(part.reasoning)
            is UIMessagePart.Tool -> MessagePart.Tool.Call(
                id = part.toolCallId,
                tool = part.toolName,
                args = part.input,
            )
            else -> null
        }
    }
    val mainMessage = when (role) {
        MessageRole.SYSTEM -> Message.System(
            parts = textParts.filterIsInstance<MessagePart.Text>(),
            metaInfo = requestMeta,
        )
        MessageRole.ASSISTANT -> Message.Assistant(
            parts = assistantParts,
            metaInfo = responseMeta,
        )
        else -> Message.User(
            parts = textParts.filterIsInstance<MessagePart.RequestPart>(),
            metaInfo = requestMeta,
        )
    }
    val toolResults = parts.filterIsInstance<UIMessagePart.Tool>()
        .filter(UIMessagePart.Tool::isExecuted)
        .map { tool ->
            MessagePart.Tool.Result(
                id = tool.toolCallId,
                tool = tool.toolName,
                output = tool.output.joinToString("\n") { output ->
                    when (output) {
                        is UIMessagePart.Text -> output.text
                        else -> ""
                    }
                },
            )
        }
    return listOf(mainMessage) + if (toolResults.isEmpty()) {
        emptyList()
    } else {
        listOf(Message.User(toolResults, requestMeta))
    }
}

private fun UIMessagePart.Image.toKoogAttachment(): MessagePart.Attachment {
    val encoded = encodeBase64().getOrThrow()
    val dataUri = parseDataUri(encoded.base64)
    val mimeType = encoded.mimeType
    val content = when {
        dataUri != null -> AttachmentContent.Binary.Base64(dataUri)
        url.startsWith("http") -> AttachmentContent.URL(url)
        else -> AttachmentContent.Binary.Base64(encoded.base64)
    }
    return MessagePart.Attachment(
        AttachmentSource.Image(content, mimeType.substringAfter('/', "jpeg"), mimeType),
    )
}

private fun UIMessagePart.Video.toKoogVideoAttachment(): MessagePart.Attachment {
    val content = if (url.startsWith("http")) {
        AttachmentContent.URL(url)
    } else {
        AttachmentContent.Binary.Base64(
            parseDataUri(encodeBase64().getOrThrow())
                ?: error("Video encoder did not return a data URI."),
        )
    }
    return MessagePart.Attachment(AttachmentSource.Video(content, "mp4"))
}

private fun UIMessagePart.Audio.toKoogAudioAttachment(): MessagePart.Attachment {
    val content = if (url.startsWith("http")) {
        AttachmentContent.URL(url)
    } else {
        AttachmentContent.Binary.Base64(
            parseDataUri(encodeBase64().getOrThrow())
                ?: error("Audio encoder did not return a data URI."),
        )
    }
    return MessagePart.Attachment(AttachmentSource.Audio(content, "mp3"))
}

private fun parseDataUri(value: String): String? =
    Regex("^data:[^;,]+;base64,(.*)$", RegexOption.DOT_MATCHES_ALL)
        .matchEntire(value)
        ?.groupValues
        ?.get(1)

internal fun AssistantGenerationParams.toKoogParams(): LLMParams {
    val additional = buildMap {
        topP?.let { put("top_p", JsonPrimitive(it)) }
        topK?.let { put("top_k", JsonPrimitive(it)) }
        frequencyPenalty?.let { put("frequency_penalty", JsonPrimitive(it)) }
        presencePenalty?.let { put("presence_penalty", JsonPrimitive(it)) }
        repetitionPenalty?.let { put("repetition_penalty", JsonPrimitive(it)) }
        seed?.let { put("seed", JsonPrimitive(it)) }
    }
    return LLMParams(
        temperature = temperature?.toDouble(),
        maxTokens = maxTokens,
        additionalProperties = additional.takeIf { it.isNotEmpty() },
    )
}

internal fun Model.toKoogModel(): LLModel = LLModel(
    provider = LLMProvider.OpenAI,
    id = modelId,
    capabilities = buildList {
        add(LLMCapability.OpenAIEndpoint.Completions)
        add(LLMCapability.Temperature)
        if (ModelAbility.TOOL in abilities) add(LLMCapability.Tools)
        if (ModelAbility.REASONING in abilities) add(LLMCapability.Thinking)
        add(LLMCapability.Vision.Image)
    },
    contextLength = contextLength.toLong(),
)

private fun MessagePart.ResponsePart.toUiPart(): UIMessagePart? = when (this) {
    is MessagePart.Text -> UIMessagePart.Text(text)
    is MessagePart.Reasoning -> UIMessagePart.Reasoning(content.joinToString(""))
    is MessagePart.Tool.Call -> UIMessagePart.Tool(
        toolCallId = id ?: UUID.randomUUID().toString(),
        toolName = tool,
        input = args,
    )
    else -> null
}

private fun ResponseMetaInfo.toTokenUsage(): TokenUsage? {
    if (inputTokensCount == null && outputTokensCount == null) return null
    val input = inputTokensCount ?: 0
    val output = outputTokensCount ?: 0
    return TokenUsage(promptTokens = input, completionTokens = output, totalTokens = input + output)
}

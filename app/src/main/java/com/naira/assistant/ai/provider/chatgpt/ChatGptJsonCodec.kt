package com.naira.assistant.ai.provider.chatgpt

import ai.koog.http.client.KoogHttpClient
import ai.koog.http.client.ktor.KtorKoogHttpClient
import ai.koog.prompt.Prompt
import ai.koog.prompt.executor.clients.LLMClient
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
import com.naira.assistant.ai.AssistantGenerationParams
import com.naira.assistant.ai.AssistantGenerationResult
import com.naira.assistant.ai.core.MessageRole
import com.naira.assistant.ai.core.TokenUsage
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.model.ModelAbility
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart
import com.naira.assistant.ai.util.encodeBase64
import com.naira.assistant.ai.provider.ProviderJsonCodec
import com.naira.assistant.domain.settings.AssistantProviderApiType
import kotlinx.serialization.json.JsonPrimitive
import java.util.UUID
import kotlin.time.Clock

internal object ChatGptJsonCodec : ProviderJsonCodec {
    override val apiType = AssistantProviderApiType.OPENAI_COMPATIBLE

    override fun createClient(apiKey: String, baseUrl: String): LLMClient = OpenAILLMClient(
        apiKey = apiKey,
        settings = OpenAIClientSettings(
            baseUrl = baseUrl,
            chatCompletionsPath = "chat/completions",
        ),
        httpClientFactory = createHttpClientFactory(),
    )

    override fun createHttpClientFactory(): KoogHttpClient.Factory = KtorKoogHttpClient.Factory()

    override fun encodePrompt(
        messages: List<UIMessage>,
        params: AssistantGenerationParams,
    ): Prompt = encodePrompt(messages, params, apiType)

    internal fun encodePrompt(
        messages: List<UIMessage>,
        params: AssistantGenerationParams,
        apiType: AssistantProviderApiType,
    ): Prompt = Prompt(
        messages = messages.flatMap(UIMessage::toKoogMessages),
        id = params.sessionId ?: "assistant",
        params = params.toKoogParams(apiType),
    )

    override fun encodeModel(model: Model): LLModel = model.toKoogModel()

    override fun decodeResponse(
        response: Message.Assistant,
        fallbackModelId: String,
    ): AssistantGenerationResult {
        val usage = response.metaInfo.toTokenUsage()
        return AssistantGenerationResult(
            id = response.id ?: UUID.randomUUID().toString(),
            model = response.metaInfo.modelId ?: fallbackModelId,
            message = UIMessage(
                role = MessageRole.ASSISTANT,
                parts = response.parts.mapNotNull { it.toUiPart() },
                usage = usage,
            ),
            finishReason = response.finishReason,
            usage = usage,
        )
    }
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

internal fun AssistantGenerationParams.toKoogParams(apiType: AssistantProviderApiType): LLMParams {
    val additional = buildMap {
        topP?.let { put("top_p", JsonPrimitive(it)) }
        if (apiType == AssistantProviderApiType.OPENAI_COMPATIBLE) {
            topK?.let { put("top_k", JsonPrimitive(it)) }
            frequencyPenalty?.let { put("frequency_penalty", JsonPrimitive(it)) }
            presencePenalty?.let { put("presence_penalty", JsonPrimitive(it)) }
            repetitionPenalty?.let { put("repetition_penalty", JsonPrimitive(it)) }
        }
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
        add(LLMCapability.Completion)
        add(LLMCapability.OpenAIEndpoint.Completions)
        add(LLMCapability.Temperature)
        if (ModelAbility.TOOL in abilities) add(LLMCapability.Tools)
        if (ModelAbility.REASONING in abilities) add(LLMCapability.Thinking)
        add(LLMCapability.Vision.Image)
    },
    contextLength = contextLength.toLong(),
)

internal fun MessagePart.ResponsePart.toUiPart(): UIMessagePart? = when (this) {
    is MessagePart.Text -> UIMessagePart.Text(text)
    is MessagePart.Reasoning -> UIMessagePart.Reasoning(content.joinToString(""))
    is MessagePart.Tool.Call -> UIMessagePart.Tool(
        toolCallId = id ?: UUID.randomUUID().toString(),
        toolName = tool,
        input = args,
    )
    else -> null
}

internal fun ResponseMetaInfo.toTokenUsage(): TokenUsage? {
    if (inputTokensCount == null && outputTokensCount == null) return null
    val input = inputTokensCount ?: 0
    val output = outputTokensCount ?: 0
    return TokenUsage(promptTokens = input, completionTokens = output, totalTokens = input + output)
}

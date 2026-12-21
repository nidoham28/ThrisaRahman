package com.naira.assistant.ai.koog

import ai.koog.prompt.Prompt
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
import com.naira.assistant.ai.chat.ClaudeReasoningMetadata
import com.naira.assistant.ai.chat.GoogleThoughtMetadata
import com.naira.assistant.ai.chat.OpenAIReasoningMetadata
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart
import com.naira.assistant.ai.chat.metadataAs
import com.naira.assistant.ai.chat.toMetadata
import com.naira.assistant.ai.core.MessageRole
import com.naira.assistant.ai.core.TokenUsage
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.model.ModelAbility
import com.naira.assistant.ai.util.encodeBase64
import com.naira.assistant.domain.settings.AssistantProvider
import com.naira.assistant.domain.settings.AssistantProviderApiType
import kotlinx.serialization.json.JsonPrimitive
import java.util.UUID
import kotlin.time.Clock

internal fun encodeKoogPrompt(
    messages: List<UIMessage>,
    params: AssistantGenerationParams,
    setting: KoogChatSettings,
): Prompt {
    if (setting.provider == AssistantProvider.OPENROUTER) {
        require(messages.none { message ->
            message.parts.filterIsInstance<UIMessagePart.Tool>().any { it.toolName.isBlank() }
        }) {
            "This conversation contains an incomplete tool call with no function name. Start a new conversation to continue."
        }
    }
    return Prompt(
        messages = messages.flatMap { it.toKoogMessages(setting.apiType) },
        id = params.sessionId ?: "assistant",
        params = params.toKoogParams(setting.apiType),
    )
}

internal fun UIMessage.toKoogMessages(apiType: AssistantProviderApiType): List<Message> {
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
            is UIMessagePart.Reasoning -> MessagePart.Reasoning(
                content = part.reasoning.emptyToEmptyListOrSingle(),
                encrypted = part.encryptedSignature(apiType),
            )
            is UIMessagePart.Tool -> null
            is UIMessagePart.Notice -> MessagePart.Text(part.text)
            else -> null
        }
    }

    val assistantParts = buildList<MessagePart.ResponsePart> {
        parts.forEach { part ->
            when (part) {
                is UIMessagePart.Text -> add(MessagePart.Text(part.text))
                is UIMessagePart.Reasoning -> add(
                    MessagePart.Reasoning(
                        content = part.reasoning.emptyToEmptyListOrSingle(),
                        encrypted = part.encryptedSignature(apiType),
                    ),
                )
                is UIMessagePart.Tool -> {
                    if (apiType == AssistantProviderApiType.GEMINI) {
                        part.metadataAs<GoogleThoughtMetadata>()
                            ?.thoughtSignature
                            ?.takeIf(String::isNotBlank)
                            ?.let { signature ->
                                add(MessagePart.Reasoning(content = emptyList(), encrypted = signature))
                            }
                    }
                    add(
                        MessagePart.Tool.Call(
                            id = part.toolCallId,
                            tool = part.toolName,
                            args = part.input,
                        ),
                    )
                }
                else -> Unit
            }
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
            val outputParts = tool.output.mapNotNull { output ->
                when (output) {
                    is UIMessagePart.Text -> MessagePart.Text(output.text)
                    is UIMessagePart.Image -> output.toKoogAttachment()
                    else -> null
                }
            }.ifEmpty {
                listOf(MessagePart.Text(tool.output.joinToString("\n") { output ->
                    (output as? UIMessagePart.Text)?.text.orEmpty()
                }))
            }
            MessagePart.Tool.Result(
                id = tool.toolCallId,
                tool = tool.toolName,
                parts = outputParts,
            )
        }

    return listOf(mainMessage) + if (toolResults.isEmpty()) {
        emptyList()
    } else {
        listOf(Message.User(toolResults, requestMeta))
    }
}

private fun String.emptyToEmptyListOrSingle(): List<String> =
    if (isEmpty()) emptyList() else listOf(this)

private fun UIMessagePart.Reasoning.encryptedSignature(apiType: AssistantProviderApiType): String? =
    when (apiType) {
        AssistantProviderApiType.GEMINI -> metadataAs<GoogleThoughtMetadata>()?.thoughtSignature
        AssistantProviderApiType.OPENAI_COMPATIBLE ->
            metadataAs<OpenAIReasoningMetadata>()?.encryptedContent
                ?: metadataAs<ClaudeReasoningMetadata>()?.signature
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

internal fun Message.Assistant.toGenerationResult(
    setting: KoogChatSettings,
    fallbackModelId: String,
): AssistantGenerationResult {
    val usage = metaInfo.toTokenUsage()
    var pendingGoogleSignature: String? = null
    val uiParts = parts.mapNotNull { part ->
        when (part) {
            is MessagePart.Text -> UIMessagePart.Text(part.text)
            is MessagePart.Reasoning -> {
                if (setting.apiType == AssistantProviderApiType.GEMINI &&
                    part.content.isEmpty() &&
                    !part.encrypted.isNullOrBlank()
                ) {
                    pendingGoogleSignature = part.encrypted
                    null
                } else {
                    val signature = part.encrypted?.takeIf(String::isNotBlank)
                    UIMessagePart.Reasoning(
                        reasoning = part.content.joinToString(""),
                        metadata = if (setting.apiType == AssistantProviderApiType.GEMINI && signature != null) {
                            GoogleThoughtMetadata(signature).toMetadata()
                        } else {
                            null
                        },
                    )
                }
            }
            is MessagePart.Tool.Call -> {
                val signature = pendingGoogleSignature
                pendingGoogleSignature = null
                UIMessagePart.Tool(
                    toolCallId = part.id ?: UUID.randomUUID().toString(),
                    toolName = part.tool,
                    input = part.args,
                    metadata = if (setting.apiType == AssistantProviderApiType.GEMINI && signature != null) {
                        GoogleThoughtMetadata(signature).toMetadata()
                    } else {
                        null
                    },
                )
            }
            is MessagePart.Attachment -> part.toUiImage()
        }
    }
    return AssistantGenerationResult(
        id = id ?: UUID.randomUUID().toString(),
        model = metaInfo.modelId ?: fallbackModelId,
        message = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = uiParts,
            usage = usage,
        ),
        finishReason = finishReason,
        usage = usage,
    )
}

private fun MessagePart.ResponsePart.toUiImage(): UIMessagePart? {
    if (this !is MessagePart.Attachment) return null
    val image = source as? AttachmentSource.Image ?: return null
    val url = when (val content = image.content) {
        is AttachmentContent.URL -> content.url
        is AttachmentContent.Binary.Base64 -> "data:${image.mimeType};base64,${content.base64}"
        is AttachmentContent.Binary.Bytes -> "data:${image.mimeType};base64,${content.asBase64()}"
        is AttachmentContent.PlainText -> return null
    }
    return UIMessagePart.Image(url)
}

internal fun ResponseMetaInfo.toTokenUsage(): TokenUsage? {
    if (inputTokensCount == null && outputTokensCount == null) return null
    val input = inputTokensCount ?: 0
    val output = outputTokensCount ?: 0
    return TokenUsage(promptTokens = input, completionTokens = output, totalTokens = input + output)
}

internal fun Model.toKoogLLModel(setting: KoogChatSettings): LLModel = toKoogModel(setting)

internal fun Model.hasToolSupport(): Boolean = ModelAbility.TOOL in abilities

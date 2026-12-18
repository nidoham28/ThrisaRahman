package com.naira.assistant.ai.provider.google

import ai.koog.http.client.KoogHttpClient
import ai.koog.http.client.ktor.KtorKoogHttpClient
import ai.koog.prompt.Prompt
import ai.koog.prompt.executor.clients.LLMClient
import ai.koog.prompt.executor.clients.google.GoogleClientSettings
import ai.koog.prompt.executor.clients.google.GoogleLLMClient
import ai.koog.prompt.llm.LLMCapability
import ai.koog.prompt.llm.LLMProvider
import ai.koog.prompt.llm.LLModel
import ai.koog.prompt.message.Message
import ai.koog.prompt.message.MessagePart
import com.naira.assistant.ai.AssistantGenerationParams
import com.naira.assistant.ai.AssistantGenerationResult
import com.naira.assistant.ai.chat.GoogleThoughtMetadata
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart
import com.naira.assistant.ai.chat.metadataAs
import com.naira.assistant.ai.chat.toMetadata
import com.naira.assistant.ai.core.MessageRole
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.provider.ProviderJsonCodec
import com.naira.assistant.ai.provider.chatgpt.ChatGptJsonCodec
import com.naira.assistant.ai.provider.chatgpt.toKoogModel
import com.naira.assistant.ai.provider.chatgpt.toUiPart
import com.naira.assistant.domain.settings.AssistantProviderApiType
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.reflect.KClass

/** Gemini uses the native GenerateContent protocol. */
internal object GoogleJsonCodec : ProviderJsonCodec by ChatGptJsonCodec {
    private val thoughtSignatures = GoogleThoughtSignatureStore()

    override val apiType = AssistantProviderApiType.GEMINI

    override fun createClient(apiKey: String, baseUrl: String): LLMClient = GoogleLLMClient(
        apiKey = apiKey,
        settings = GoogleClientSettings(baseUrl = baseUrl),
        httpClientFactory = createHttpClientFactory(),
    )

    override fun createHttpClientFactory(): KoogHttpClient.Factory =
        GoogleThoughtSignatureCaptureFactory(thoughtSignatures)

    override fun encodePrompt(
        messages: List<UIMessage>,
        params: AssistantGenerationParams,
    ): Prompt {
        val signaturesByCallId = messages.asSequence()
            .flatMap { it.parts.asSequence() }
            .filterIsInstance<UIMessagePart.Tool>()
            .mapNotNull { tool ->
                tool.metadataAs<GoogleThoughtMetadata>()
                    ?.thoughtSignature
                    ?.takeIf(String::isNotBlank)
                    ?.let { tool.toolCallId to it }
            }
            .toMap()
        val prompt = ChatGptJsonCodec.encodePrompt(messages, params, apiType)
        val assistantMessages = messages.filter { it.role == MessageRole.ASSISTANT }
        var assistantMessageIndex = 0
        return prompt.copy(
            messages = prompt.messages.map { message ->
                if (message !is Message.Assistant) {
                    message
                } else {
                    val reasoningSignatures = assistantMessages[assistantMessageIndex++].parts
                        .filterIsInstance<UIMessagePart.Reasoning>()
                        .map { reasoning ->
                            reasoning.metadataAs<GoogleThoughtMetadata>()
                                ?.thoughtSignature
                                ?.takeIf(String::isNotBlank)
                        }
                    var reasoningIndex = 0
                    message.copy(
                        parts = buildList {
                            message.parts.forEach { part ->
                                when (part) {
                                    is MessagePart.Reasoning -> {
                                        val signature = reasoningSignatures.getOrNull(reasoningIndex++)
                                        add(if (signature == null) part else part.copy(encrypted = signature))
                                    }
                                    is MessagePart.Tool.Call -> {
                                        signaturesByCallId[part.id]?.let { signature ->
                                            add(MessagePart.Reasoning(content = emptyList(), encrypted = signature))
                                        }
                                        add(part)
                                    }
                                    else -> add(part)
                                }
                            }
                        },
                    )
                }
            },
        )
    }

    override fun encodeModel(model: Model): LLModel {
        val koogModel = model.toKoogModel()
        return koogModel.copy(
            provider = LLMProvider.Google,
            capabilities = koogModel.capabilities.orEmpty()
                .filterNot { it == LLMCapability.OpenAIEndpoint.Completions },
        )
    }

    override fun decodeResponse(
        response: ai.koog.prompt.message.Message.Assistant,
        fallbackModelId: String,
    ): AssistantGenerationResult {
        val result = ChatGptJsonCodec.decodeResponse(response, fallbackModelId)
        var pendingSignature: String? = null
        val parts = response.parts.mapNotNull { part ->
            when (part) {
                is MessagePart.Reasoning -> {
                    if (part.content.isEmpty() && !part.encrypted.isNullOrBlank()) {
                        pendingSignature = part.encrypted
                        null
                    } else {
                        val decoded = part.toUiPart() as? UIMessagePart.Reasoning
                        val signature = part.encrypted?.takeIf(String::isNotBlank)
                        if (decoded != null && signature != null) {
                            decoded.copy(metadata = GoogleThoughtMetadata(signature).toMetadata())
                        } else {
                            decoded
                        }
                    }
                }
                is MessagePart.Tool.Call -> {
                    val decoded = part.toUiPart() as? UIMessagePart.Tool
                    val signature = pendingSignature
                    pendingSignature = null
                    if (decoded != null && signature != null) {
                        decoded.copy(metadata = GoogleThoughtMetadata(signature).toMetadata())
                    } else {
                        decoded
                    }
                }
                else -> part.toUiPart()
            }
        }
        return result.copy(
            message = result.message.copy(parts = parts),
        )
    }

    override fun takeToolCallMetadata(toolCallId: String): JsonObject? =
        thoughtSignatures.take(toolCallId)

    override fun takeReasoningMetadata(reasoningId: String): JsonObject? =
        thoughtSignatures.takeReasoningMetadata(reasoningId)
}

private class GoogleThoughtSignatureCaptureFactory(
    private val thoughtSignatures: GoogleThoughtSignatureStore,
    private val delegate: KoogHttpClient.Factory = KtorKoogHttpClient.Factory(),
) : KoogHttpClient.Factory {
    override fun create(
        clientName: String,
        baseUrl: String,
        headers: Map<String, String>,
        queryParameters: Map<String, String>,
        requestTimeoutMillis: Long,
        connectTimeoutMillis: Long,
        socketTimeoutMillis: Long,
        json: Json,
    ): KoogHttpClient = GoogleThoughtSignatureCaptureClient(
        delegate = delegate.create(
            clientName = clientName,
            baseUrl = baseUrl,
            headers = headers,
            queryParameters = queryParameters,
            requestTimeoutMillis = requestTimeoutMillis,
            connectTimeoutMillis = connectTimeoutMillis,
            socketTimeoutMillis = socketTimeoutMillis,
            json = json,
        ),
        thoughtSignatures = thoughtSignatures,
    )
}

private class GoogleThoughtSignatureCaptureClient(
    private val delegate: KoogHttpClient,
    private val thoughtSignatures: GoogleThoughtSignatureStore,
) : KoogHttpClient by delegate {
    override fun <T : Any, R : Any, O : Any> sse(
        path: String,
        requestBody: T,
        requestBodyType: KClass<T>,
        dataFilter: (String?) -> Boolean,
        decodeStreamingResponse: (String) -> R,
        processStreamingChunk: (R) -> O?,
        parameters: Map<String, String>,
        headers: Map<String, String>,
    ): Flow<O> = delegate.sse(
        path = path,
        requestBody = requestBody,
        requestBodyType = requestBodyType,
        dataFilter = dataFilter,
        decodeStreamingResponse = { data ->
            thoughtSignatures.captureResponse(Json.parseToJsonElement(data))
            decodeStreamingResponse(data)
        },
        processStreamingChunk = processStreamingChunk,
        parameters = parameters,
        headers = headers,
    )
}

internal class GoogleThoughtSignatureStore {
    private val signaturesByCallId = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val reasoningSignatures = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun captureResponse(payload: JsonElement) {
        val candidates = (payload as? JsonObject)?.get("candidates") as? JsonArray ?: return
        candidates.forEach { candidateElement ->
            val candidate = candidateElement as? JsonObject ?: return@forEach
            val content = candidate["content"] as? JsonObject ?: return@forEach
            val parts = content["parts"] as? JsonArray ?: return@forEach
            parts.forEach { partElement ->
                val part = partElement as? JsonObject ?: return@forEach
                val signature = part.thoughtSignature() ?: return@forEach
                val functionCall = (part["functionCall"] ?: part["function_call"]) as? JsonObject
                val callId = (functionCall?.get("id") as? JsonPrimitive)?.contentOrNull
                if (callId != null) {
                    signaturesByCallId[callId] = signature
                } else {
                    reasoningSignatures.add(signature)
                }
            }
        }
    }

    fun take(toolCallId: String): JsonObject? =
        signaturesByCallId.remove(toolCallId)
            ?.let { GoogleThoughtMetadata(it).toMetadata() }

    fun takeReasoningMetadata(reasoningId: String): JsonObject? =
        if (reasoningSignatures.remove(reasoningId)) {
            GoogleThoughtMetadata(reasoningId).toMetadata()
        } else {
            null
        }

    private fun JsonObject.thoughtSignature(): String? {
        return (this["thoughtSignature"] as? JsonPrimitive)?.contentOrNull
            ?: (this["thought_signature"] as? JsonPrimitive)?.contentOrNull
    }
}

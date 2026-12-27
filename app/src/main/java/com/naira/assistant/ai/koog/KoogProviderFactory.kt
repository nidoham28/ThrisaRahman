package com.naira.assistant.ai.koog

import ai.koog.http.client.KoogHttpClient
import ai.koog.http.client.ktor.KtorKoogHttpClient
import ai.koog.prompt.executor.clients.google.GoogleClientSettings
import ai.koog.prompt.executor.clients.google.GoogleLLMClient
import ai.koog.prompt.executor.clients.LLMClient
import ai.koog.prompt.executor.clients.openai.OpenAIClientSettings
import ai.koog.prompt.executor.clients.openai.OpenAILLMClient
import ai.koog.prompt.executor.clients.openrouter.OpenRouterClientSettings
import ai.koog.prompt.executor.clients.openrouter.OpenRouterLLMClient
import ai.koog.prompt.llm.LLMCapability
import ai.koog.prompt.llm.LLMProvider
import ai.koog.prompt.llm.LLModel
import com.naira.assistant.ai.chat.GoogleThoughtMetadata
import com.naira.assistant.ai.chat.toMetadata
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.model.ModelAbility
import com.naira.assistant.domain.settings.AssistantProvider
import com.naira.assistant.domain.settings.AssistantProviderApiType
import com.naira.assistant.domain.settings.AssistantProviderBaseUrlPolicy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.coroutines.flow.Flow
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass

private const val GEMINI_API_BASE_URL = "https://generativelanguage.googleapis.com"

internal data class KoogChatSettings(
    val apiKey: String,
    val baseUrl: String,
    val apiType: AssistantProviderApiType,
    val provider: AssistantProvider,
)

internal fun createAssistantProviderSetting(
    provider: AssistantProvider,
    apiKey: String,
    providerBaseUrl: String? = null,
): KoogChatSettings {
    val info = provider.info
    return when (info.apiType) {
        AssistantProviderApiType.GEMINI -> KoogChatSettings(
            apiKey = apiKey.trim(),
            baseUrl = GEMINI_API_BASE_URL,
            apiType = AssistantProviderApiType.GEMINI,
            provider = provider,
        )
        AssistantProviderApiType.OPENAI_COMPATIBLE -> {
            val baseUrl = when (info.baseUrlPolicy) {
                AssistantProviderBaseUrlPolicy.NONE ->
                    error("${info.displayName} does not have an API base URL configured.")
                AssistantProviderBaseUrlPolicy.FIXED ->
                    requireNotNull(info.defaultBaseUrl)
                AssistantProviderBaseUrlPolicy.OPTIONAL_OVERRIDE ->
                    providerBaseUrl.toHttpsBaseUrlOrDefault(
                        default = requireNotNull(info.defaultBaseUrl),
                        providerName = info.displayName,
                    )
                AssistantProviderBaseUrlPolicy.REQUIRED -> {
                    val configuredBaseUrl = providerBaseUrl?.trim()?.takeIf(String::isNotEmpty)
                        ?: error("Add an API base URL for your custom provider in Settings → AI Providers.")
                    validateHttpsBaseUrl(configuredBaseUrl, "Custom provider")
                }
            }
            KoogChatSettings(
                apiKey = if (info.normalizeApiKey) {
                    sanitizeOpenRouterApiKey(apiKey)
                } else {
                    apiKey.trim()
                },
                baseUrl = baseUrl,
                apiType = AssistantProviderApiType.OPENAI_COMPATIBLE,
                provider = provider,
            )
        }
    }
}

internal fun createKoogClient(
    setting: KoogChatSettings,
    googleThoughtSignatures: GoogleThoughtSignatureStore? = null,
): LLMClient = when {
    setting.apiType == AssistantProviderApiType.GEMINI -> GoogleLLMClient(
        apiKey = setting.apiKey,
        settings = GoogleClientSettings(baseUrl = setting.baseUrl),
        httpClientFactory = GoogleThoughtSignatureCaptureFactory(
            thoughtSignatures = googleThoughtSignatures ?: GoogleThoughtSignatureStore(),
        ),
    )
    setting.provider == AssistantProvider.OPENROUTER -> OpenRouterLLMClient(
        apiKey = setting.apiKey,
        settings = OpenRouterClientSettings(
            baseUrl = setting.baseUrl,
            chatCompletionsPath = "chat/completions",
        ),
        httpClientFactory = OpenAiStreamCompatibilityFactory(),
    )
    else -> OpenAILLMClient(
        apiKey = setting.apiKey,
        settings = OpenAIClientSettings(
            baseUrl = setting.baseUrl,
            chatCompletionsPath = "chat/completions",
        ),
        httpClientFactory = OpenAiStreamCompatibilityFactory(),
    )
}

internal fun AssistantProvider.apiType(): AssistantProviderApiType = info.apiType

internal fun Model.toKoogModel(setting: KoogChatSettings): LLModel =
    toKoogModel(setting.apiType, setting.provider)

internal fun Model.toKoogModel(
    apiType: AssistantProviderApiType,
    provider: AssistantProvider? = null,
): LLModel = LLModel(
    provider = when {
        apiType == AssistantProviderApiType.GEMINI -> LLMProvider.Google
        provider == AssistantProvider.OPENROUTER -> LLMProvider.OpenRouter
        else -> LLMProvider.OpenAI
    },
    id = modelId,
    capabilities = buildList {
        add(LLMCapability.Completion)
        if (apiType == AssistantProviderApiType.OPENAI_COMPATIBLE) {
            add(LLMCapability.OpenAIEndpoint.Completions)
        }
        add(LLMCapability.Temperature)
        if (ModelAbility.TOOL in abilities) add(LLMCapability.Tools)
        if (ModelAbility.REASONING in abilities) add(LLMCapability.Thinking)
        add(LLMCapability.Vision.Image)
    },
    contextLength = contextLength.toLong(),
)

private fun String?.toHttpsBaseUrlOrDefault(default: String, providerName: String): String {
    val baseUrl = this?.trim()?.takeIf(String::isNotEmpty) ?: return default
    return validateHttpsBaseUrl(baseUrl, providerName)
}

internal fun validateHttpsBaseUrl(rawBaseUrl: String, providerName: String): String {
    val baseUrl = rawBaseUrl.trim()
    val uri = runCatching { URI(baseUrl) }.getOrNull()
    require(uri?.scheme.equals("https", ignoreCase = true) && !uri?.host.isNullOrBlank()) {
        "$providerName API base URL must be a valid HTTPS URL."
    }
    return baseUrl
}

internal class GoogleThoughtSignatureStore {
    private val signaturesByCallId = ConcurrentHashMap<String, String>()
    private val reasoningSignatures = ConcurrentHashMap.newKeySet<String>()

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

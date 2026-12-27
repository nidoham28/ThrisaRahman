package com.naira.assistant.ai.koog

import ai.koog.http.client.KoogHttpClient
import ai.koog.http.client.ktor.KtorKoogHttpClient
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.reflect.KClass

/**
 * Normalizes OpenAI-compatible SSE chunks before Koog decodes them.
 *
 * Several OpenAI-compatible providers omit fields Koog declares as required (`id`, `created`,
 * `model`, `object`, or `choices`), and some send a delta-less choice or a keepalive object.
 * Missing fields are filled with neutral defaults so the stream keeps decoding instead of failing
 * the whole turn with a serialization error.
 */
internal object OpenAiStreamChunkNormalizer {

    fun normalize(data: String): String {
        val root = runCatching { Json.parseToJsonElement(data) }.getOrNull() as? JsonObject
            ?: return data
        val choices = normalizeChoices(root["choices"])
        return buildJsonObject {
            root.forEach { (key, value) -> put(key, value) }
            if (root["id"].isMissing()) put("id", "chatcmpl")
            if (root["created"].isMissing()) put("created", 0L)
            if (root["model"].isMissing()) put("model", "")
            if (root["object"].isMissing()) put("object", "chat.completion.chunk")
            if (choices != null) {
                put("choices", choices)
            } else if (root["choices"].isMissing()) {
                put("choices", JsonArray(emptyList()))
            }
        }.toString()
    }

    private fun normalizeChoices(value: JsonElement?): JsonArray? {
        val array = value as? JsonArray ?: return null
        return JsonArray(
            array.mapIndexed { index, element ->
                val choice = element as? JsonObject ?: return@mapIndexed element
                buildJsonObject {
                    choice.forEach { (key, item) -> put(key, item) }
                    if (choice["index"].isMissing()) put("index", index)
                    if (choice["delta"] !is JsonObject) put("delta", JsonObject(emptyMap()))
                }
            },
        )
    }

    private fun JsonElement?.isMissing(): Boolean = this == null || this is JsonNull
}

internal class OpenAiStreamCompatibilityFactory(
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
    ): KoogHttpClient = OpenAiStreamCompatibilityClient(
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
    )
}

private class OpenAiStreamCompatibilityClient(
    private val delegate: KoogHttpClient,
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
            decodeStreamingResponse(OpenAiStreamChunkNormalizer.normalize(data))
        },
        processStreamingChunk = processStreamingChunk,
        parameters = parameters,
        headers = headers,
    )
}

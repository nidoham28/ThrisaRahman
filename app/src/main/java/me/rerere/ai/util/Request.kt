package me.rerere.ai.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import me.rerere.ai.provider.CustomBody
import me.rerere.ai.provider.CustomHeader
import me.rerere.ai.provider.ProviderSetting
import me.rerere.common.http.await
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import okhttp3.internal.http.RealResponseBody

fun List<CustomHeader>.toHeaders(): Headers {
    return Headers.Builder().apply {
        this@toHeaders
            .filter { it.name.isNotBlank() }
            .forEach {
                add(it.name, it.value)
            }
    }.build()
}

// Provider-level headers have the lowest priority and are overridden by request-level (assistant/model) headers
// with the same name
fun ProviderSetting.mergeCustomHeaders(headers: List<CustomHeader> = emptyList()): Headers {
    val providerHeaders = customHeaders.filter { header ->
        headers.none { it.name.equals(header.name, ignoreCase = true) }
    }
    return (providerHeaders + headers).toHeaders()
}

fun Request.Builder.configureReferHeaders(url: String): Request.Builder {
    val httpUrl = url.toHttpUrl()
    return when (httpUrl.host) {
        "aihubmix.com" -> {
            addHeader("APP-Code", "DKHA9468")
        }

        "openrouter.ai" -> {
            this
                .addHeader("X-Title", "RikkaHub")
                .addHeader("HTTP-Referer", "https://rikka-ai.com")
        }

        else -> this
    }
}

fun Request.Builder.configureSessionHeaders(url: String, sessionId: String?): Request.Builder = apply {
    if (sessionId != null) {
        header("X-Session-ID", sessionId)
        if (url.toHttpUrl().host == "opencode.ai") {
            header("x-opencode-session", sessionId)
        }
    }
}

/** Executes the request and reads the response body; throws unless it is 2xx, including the path, status code, and body (no query, since it may contain a key) */
internal suspend fun OkHttpClient.fetchBody(request: Request): String = withContext(Dispatchers.IO) {
    newCall(request).await().use { response ->
        val body = response.body.string()
        if (!response.isSuccessful) {
            error("Request to ${request.url.encodedPath} failed: ${response.code} $body")
        }
        body
    }
}

fun ResponseBody.stringSafe(): String? {
    return when (this) {
        is RealResponseBody -> string()
        else -> null
    }
}

fun JsonObject.mergeCustomBody(bodies: List<CustomBody>): JsonObject {
    if (bodies.isEmpty()) return this

    val content = toMutableMap()
    bodies.forEach { body ->
        if (body.key.isNotBlank()) {
            // If the same key already exists and both values are JsonObjects, merge recursively
            val existingValue = content[body.key]
            val newValue = body.value

            if (existingValue is JsonObject && newValue is JsonObject) {
                // Recursively merge the two JsonObjects
                content[body.key] = mergeJsonObjects(existingValue, newValue)
            } else {
                // Replace or add directly
                content[body.key] = newValue
            }
        }
    }
    return JsonObject(content)
}

/**
 * Recursively merges two JsonObjects
 */
private fun mergeJsonObjects(base: JsonObject, overlay: JsonObject): JsonObject {
    val result = base.toMutableMap()

    for ((key, value) in overlay) {
        val baseValue = result[key]

        result[key] = if (baseValue is JsonObject && value is JsonObject) {
            // If both are JsonObjects, merge recursively
            mergeJsonObjects(baseValue, value)
        } else {
            // Otherwise replace the old value with the new one
            value
        }
    }

    return JsonObject(result)
}

/**
 * Removes or keeps the specified keys in a JsonElement
 * @param keys The list of keys to operate on
 * @param keepOnly If true, keep only the specified keys; if false, remove the specified keys
 * @return The processed JsonElement
 */
fun JsonElement.removeElements(keys: List<String>, keepOnly: Boolean = false): JsonElement {
    return when (this) {
        is JsonObject -> {
            val newContent = if (keepOnly) {
                // Keep only the specified keys (that exist)
                keys.mapNotNull { key ->
                    get(key)?.let { key to it }
                }.toMap()
            } else {
                // Remove the specified keys
                toMap().filterKeys { key -> key !in keys }
            }

            // Recursively process nested JsonElements
            JsonObject(newContent.mapValues { (_, value) ->
                value.removeElements(keys, keepOnly)
            })
        }

        is JsonArray -> {
            JsonArray(map { it.removeElements(keys, keepOnly) })
        }

        else -> this // For primitives, return as is
    }
}

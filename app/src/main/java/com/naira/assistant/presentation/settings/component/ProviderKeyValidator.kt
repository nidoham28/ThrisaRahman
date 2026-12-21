@file:Suppress("SpellCheckingInspection")

package com.naira.assistant.presentation.settings.component

import com.naira.assistant.domain.settings.AssistantProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal sealed interface ProviderKeyCheck {
    data object Valid : ProviderKeyCheck
    data class Invalid(val message: String) : ProviderKeyCheck
}

internal object ProviderKeyValidator {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun check(
        provider: AssistantProvider,
        key: String,
        customBaseUrl: String,
    ): ProviderKeyCheck = withContext(Dispatchers.IO) {
        val trimmedKey = key.trim()
        if (trimmedKey.isBlank()) return@withContext ProviderKeyCheck.Invalid("Enter an API key first.")
        val request = when (provider) {
            AssistantProvider.GEMINI -> Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models")
                .header("x-goog-api-key", trimmedKey)
                .get()
                .build()

            AssistantProvider.OPENROUTER -> Request.Builder()
                .url("https://openrouter.ai/api/v1/key")
                .header("Authorization", "Bearer $trimmedKey")
                .get()
                .build()

            AssistantProvider.TOKENS_BD -> Request.Builder()
                .url("https://tokens.bd/v1/models")
                .header("Authorization", "Bearer $trimmedKey")
                .get()
                .build()

            AssistantProvider.CUSTOM -> {
                val base = customBaseUrl.trim().trimEnd('/')
                if (base.isBlank()) {
                    return@withContext ProviderKeyCheck.Invalid("Set the custom provider API endpoint first.")
                }
                Request.Builder()
                    .url("$base/models")
                    .header("Authorization", "Bearer $trimmedKey")
                    .get()
                    .build()
            }
        }
        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) return@withContext ProviderKeyCheck.Valid
                val body = response.body.string()
                val message = runCatching {
                    val json = JSONObject(body)
                    val error = json.opt("error")
                    when (error) {
                        is JSONObject -> error.optString("message")
                        is String -> error
                        else -> ""
                    }
                }.getOrDefault("")
                ProviderKeyCheck.Invalid(
                    message.ifBlank { "Request failed (${response.code})." }
                )
            }
        } catch (e: Exception) {
            ProviderKeyCheck.Invalid(e.message ?: "Could not reach the provider.")
        }
    }
}

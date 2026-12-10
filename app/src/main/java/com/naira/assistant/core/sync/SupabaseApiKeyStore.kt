package com.naira.assistant.core.sync

import android.content.Context
import com.naira.assistant.core.service.SupabaseAuthService
import com.naira.assistant.core.service.SupabaseRestClient
import com.naira.assistant.domain.settings.AssistantProvider
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray

class SupabaseApiKeyStore(
    context: Context = SupabaseAuthService.applicationContext
        ?: throw IllegalStateException("Initialize Supabase before using cloud storage."),
    private val currentUserId: () -> String? = { SupabaseAuthService(context).currentUser()?.uid },
) {
    private val rest = SupabaseRestClient()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun push(provider: AssistantProvider, apiKey: String): Boolean {
        val uid = currentUserId() ?: return false
        val key = apiKey.trim()
        require(key.isNotEmpty()) { "API key must not be blank; use delete() to remove it." }
        return runStoreOperation {
            rest.upsert("provider_keys", mapOf(
                "user_id" to uid,
                "provider" to provider.name.lowercase(),
                "api_key" to key,
                "updated_at" to System.currentTimeMillis(),
            ))
        }
    }

    suspend fun delete(provider: AssistantProvider): Boolean {
        val uid = currentUserId() ?: return false
        return runStoreOperation {
            rest.delete("provider_keys", "user_id=eq.$uid&provider=eq.${provider.name.lowercase()}")
        }
    }

    suspend fun fetchAll(): Map<AssistantProvider, String> {
        val uid = currentUserId() ?: return emptyMap()
        val rows = json.parseToJsonElement(
            rest.getJson("provider_keys?user_id=eq.$uid&select=provider,api_key"),
        ).jsonArray
        return rows.mapNotNull { element ->
            val row = element as? JsonObject ?: return@mapNotNull null
            val providerName = row.string("provider") ?: return@mapNotNull null
            val key = row.string("api_key")?.trim()?.takeIf(String::isNotEmpty)
                ?: return@mapNotNull null
            val provider = AssistantProvider.entries.firstOrNull {
                it.name.equals(providerName, ignoreCase = true)
            } ?: return@mapNotNull null
            provider to key
        }.toMap()
    }

    suspend fun pushServiceKey(service: String, apiKey: String): Boolean {
        require(service in SERVICE_KEYS) { "Unsupported service key." }
        val uid = currentUserId() ?: return false
        val key = apiKey.trim()
        if (key.isEmpty()) return deleteServiceKey(service)
        return runStoreOperation {
            rest.upsert("provider_keys", mapOf(
                "user_id" to uid,
                "provider" to service,
                "api_key" to key,
                "updated_at" to System.currentTimeMillis(),
            ))
        }
    }

    suspend fun deleteServiceKey(service: String): Boolean {
        val uid = currentUserId() ?: return false
        require(service in SERVICE_KEYS) { "Unsupported service key." }
        return runStoreOperation {
            rest.delete("provider_keys", "user_id=eq.$uid&provider=eq.$service")
        }
    }

    suspend fun fetchServiceKeys(): Map<String, String> {
        val uid = currentUserId() ?: return emptyMap()
        val rows = json.parseToJsonElement(
            rest.getJson("provider_keys?user_id=eq.$uid&select=provider,api_key"),
        ).jsonArray
        return rows.mapNotNull { element ->
            val row = element as? JsonObject ?: return@mapNotNull null
            val service = row.string("provider")?.takeIf { it in SERVICE_KEYS }
                ?: return@mapNotNull null
            val key = row.string("api_key")?.trim()?.takeIf(String::isNotEmpty)
                ?: return@mapNotNull null
            service to key
        }.toMap()
    }

    private suspend inline fun runStoreOperation(crossinline block: suspend () -> Unit): Boolean =
        try {
            block()
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            false
        }

    private companion object {
        val SERVICE_KEYS = setOf("cricapi", "weatherapi")
    }
}

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

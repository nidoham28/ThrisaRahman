package com.naira.assistant.core.service

import android.content.Context
import android.util.Log
import com.naira.assistant.core.database.settings.SqliteSettingsDatabase
import com.naira.assistant.core.tools.memory.MemoryFileSnapshot
import com.naira.assistant.core.tools.memory.MemoryManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

private const val TAG = "SettingsBackup"
private const val BACKUP_TABLE = "settings_backups"
private const val SETTINGS_FIELD = "settings"
private const val MEMORIES_FIELD = "memories"

sealed interface SettingsBackupResult {
    /** [changedAt] is the server timestamp in epoch milliseconds. */
    data class Success(
        val changedAt: Long,
        val entryCount: Int,
        val memoryCount: Int = 0,
    ) : SettingsBackupResult

    /** Restore only: the signed-in account has no backup on record. */
    data object NoBackup : SettingsBackupResult

    data object SignedOut : SettingsBackupResult

    data class Failed(val message: String) : SettingsBackupResult
}

/**
 * Explicit backup/restore against Supabase `settings_backups`.
 *
 * The backup is one JSON document per user holding only the local settings snapshot and the
 * user's Markdown memory files. It is written only when the user taps "Back up settings" and
 * applied on-device only when the user taps "Restore settings". No profile, assistant, chat,
 * reminder or API key table is used.
 */
internal class SettingsBackupRepository(
    context: Context,
    private val currentUserId: () -> String?,
    private val rest: SupabaseRestClient = SupabaseRestClient(),
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun backup(): SettingsBackupResult {
        val userId = currentUserId() ?: return SettingsBackupResult.SignedOut
        if (!SupabaseConfig.isConfigured) {
            return SettingsBackupResult.Failed("Cloud backup isn't configured in this build.")
        }
        return try {
            val snapshot = withContext(Dispatchers.IO) {
                SqliteSettingsDatabase.getInstance(appContext).exportSnapshot() to
                    MemoryManager(appContext, userId).exportSnapshot()
            }
            val settings = snapshot.first
            val memories = snapshot.second
            val payload = buildJsonObject {
                put(SETTINGS_FIELD, settings.toSettingsJsonObject())
                put(MEMORIES_FIELD, memories.toMemoryJsonObject())
            }
            val now = System.currentTimeMillis()
            rest.upsert(
                BACKUP_TABLE,
                mapOf(
                    "user_id" to userId,
                    "payload" to payload,
                    "updated_at" to now,
                ),
            )
            SettingsBackupResult.Success(
                changedAt = now,
                entryCount = settings.values.sumOf { it.size },
                memoryCount = memories.size,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Settings backup failed", e)
            SettingsBackupResult.Failed(failureMessage(e, backup = true))
        }
    }

    suspend fun restore(): SettingsBackupResult {
        val userId = currentUserId() ?: return SettingsBackupResult.SignedOut
        if (!SupabaseConfig.isConfigured) {
            return SettingsBackupResult.Failed("Cloud backup isn't configured in this build.")
        }
        return try {
            val rows = json.parseToJsonElement(
                rest.getJson("$BACKUP_TABLE?user_id=eq.$userId&select=payload,updated_at"),
            ).jsonArray
            val row = rows.firstOrNull()?.jsonObject
                ?: return SettingsBackupResult.NoBackup
            val payload = row["payload"]?.jsonObject
                ?: return SettingsBackupResult.NoBackup
            val restored = payload.toBackupContents()
            val settings = restored.first
            val memories = restored.second
            val hasMemories = restored.third
            if (settings.isEmpty() && memories.isEmpty()) return SettingsBackupResult.NoBackup
            withContext(Dispatchers.IO) {
                SqliteSettingsDatabase.getInstance(appContext).importSnapshot(settings)
                if (hasMemories) {
                    MemoryManager(appContext, userId).importSnapshot(memories)
                }
            }
            SettingsBackupResult.Success(
                changedAt = row["updated_at"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                entryCount = settings.values.sumOf { it.size },
                memoryCount = memories.size,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Settings restore failed", e)
            SettingsBackupResult.Failed(failureMessage(e, backup = false))
        }
    }

    private fun failureMessage(error: Exception, backup: Boolean): String {
        val action = if (backup) "back up" else "restore"
        return when (error) {
            is java.net.UnknownHostException,
            is java.net.SocketTimeoutException ->
                "Can't reach the backup server. Your settings weren't ${if (backup) "backed up" else "restored"}; retry when connected."
            else ->
                "Couldn't $action settings. Your local settings are unchanged; retry."
        }
    }

    /**
     * Accepts the current `{settings, memories}` payload and the older flat settings-only
     * payload where every top-level key was a preference scope. The third value says whether
     * the payload carried memories, so a legacy settings-only restore never clears local
     * memory files.
     */
    private fun JsonObject.toBackupContents(): Triple<
        Map<String, Map<String, String>>,
        Map<String, MemoryFileSnapshot>,
        Boolean,
        > {
        val settingsNode = this[SETTINGS_FIELD] as? JsonObject
        if (settingsNode != null) {
            val hasMemories = this[MEMORIES_FIELD] is JsonObject
            val memoriesNode = this[MEMORIES_FIELD] as? JsonObject ?: JsonObject(emptyMap())
            return Triple(
                settingsNode.toSettingsSnapshot(),
                memoriesNode.toMemorySnapshot(),
                hasMemories,
            )
        }
        return Triple(toSettingsSnapshot(), emptyMap(), false)
    }

    private fun Map<String, Map<String, String>>.toSettingsJsonObject(): JsonObject = buildJsonObject {
        forEach { (scope, entries) ->
            put(scope, buildJsonObject {
                entries.forEach { (key, value) -> put(key, value) }
            })
        }
    }

    private fun Map<String, MemoryFileSnapshot>.toMemoryJsonObject(): JsonObject = buildJsonObject {
        forEach { (name, file) ->
            put(name, buildJsonObject {
                put("description", file.description)
                put("content", file.content)
            })
        }
    }

    private fun JsonObject.toSettingsSnapshot(): Map<String, Map<String, String>> =
        mapValues { (_, scopeValue) ->
            val scopeObject = scopeValue as? JsonObject ?: return@mapValues emptyMap()
            scopeObject.mapNotNull { (key, value) ->
                val text = value.jsonPrimitive.contentOrNull ?: return@mapNotNull null
                key to text
            }.toMap()
        }.filterValues { it.isNotEmpty() }

    private fun JsonObject.toMemorySnapshot(): Map<String, MemoryFileSnapshot> =
        mapValues { (_, fileValue) ->
            val fileObject = fileValue as? JsonObject
            val description = fileObject?.get("description")?.jsonPrimitive?.contentOrNull.orEmpty()
            val content = fileObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
            MemoryFileSnapshot(description = description, content = content)
        }
}

package com.naira.assistant.core.service

import android.content.Context
import android.util.Log
import com.naira.assistant.core.database.settings.SqliteSettingsDatabase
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

sealed interface SettingsBackupResult {
    /** [changedAt] is the server timestamp in epoch milliseconds. */
    data class Success(
        val changedAt: Long,
        val entryCount: Int,
    ) : SettingsBackupResult

    /** Restore only: the signed-in account has no backup on record. */
    data object NoBackup : SettingsBackupResult

    data object SignedOut : SettingsBackupResult

    data class Failed(val message: String) : SettingsBackupResult
}

/**
 * Explicit settings backup/restore against Supabase.
 *
 * Every setting is stored locally in SQLite; this repository is only called
 * when the user taps "Back up settings" or "Restore settings". The backup is
 * the full settings snapshot encoded as one JSON document in
 * `settings_backups`, so restoring replaces local settings with that snapshot
 * in a single transaction.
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
                SqliteSettingsDatabase.getInstance(appContext).exportSnapshot()
            }
            val payload = snapshot.toJsonObject()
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
                entryCount = snapshot.values.sumOf { it.size },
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
            val snapshot = payload.toSnapshot()
            if (snapshot.isEmpty()) return SettingsBackupResult.NoBackup
            withContext(Dispatchers.IO) {
                SqliteSettingsDatabase.getInstance(appContext).importSnapshot(snapshot)
            }
            SettingsBackupResult.Success(
                changedAt = row["updated_at"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                entryCount = snapshot.values.sumOf { it.size },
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

    private fun Map<String, Map<String, String>>.toJsonObject(): JsonObject = buildJsonObject {
        forEach { (scope, entries) ->
            put(scope, buildJsonObject {
                entries.forEach { (key, value) -> put(key, value) }
            })
        }
    }

    private fun JsonObject.toSnapshot(): Map<String, Map<String, String>> =
        mapValues { (_, scopeValue) ->
            scopeValue.jsonObject.mapNotNull { (key, value) ->
                val text = (value as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                    ?: return@mapNotNull null
                key to text
            }.toMap()
        }
}

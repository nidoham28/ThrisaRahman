package com.naira.assistant.core.service

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.naira.assistant.core.sound.SpeechEngine
import com.naira.assistant.domain.settings.AccountSettingsStorage
import com.naira.assistant.domain.settings.ApiKeyStorage
import com.naira.assistant.domain.settings.AsrProvider
import com.naira.assistant.domain.settings.AsrProviderSettingsStorage
import com.naira.assistant.domain.settings.AssistantLanguage
import com.naira.assistant.domain.settings.AssistantProvider
import com.naira.assistant.domain.settings.AssistantSettingsStorage
import com.naira.assistant.domain.settings.AssistantThinkingMode
import com.naira.assistant.domain.settings.Gender
import com.naira.assistant.domain.settings.RelationType
import com.naira.assistant.domain.settings.SpeechSettingsStorage
import com.naira.assistant.domain.settings.UserSettingsStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonIgnoreUnknownKeys
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

private const val TAG = "CloudSettings"

internal data class CloudSettings(
    val speechEngine: SpeechEngine,
    val activeProvider: AssistantProvider = AssistantProvider.GEMINI,
    val theme: String = "system",
    val fontSize: String = "medium",
    val storedHistory: Boolean = true,
    val storedMemories: Boolean = true,
    val voiceOutputEnabled: Boolean = true,
    val username: String = "",
    val email: String = "",
    val phone: String = "",
    val gender: Gender = Gender.UNSPECIFIED,
    val assistantName: String = "Assistant",
    val assistantLanguage: AssistantLanguage = AssistantLanguage.BANGLA,
    val relationship: RelationType = RelationType.DEFAULT,
    val assistantThinkingMode: AssistantThinkingMode = AssistantThinkingMode.AUTO,
    val openRouterModelId: String = AssistantProvider.OPENROUTER.defaultModelId,
    val asrProvider: AsrProvider = AsrProvider.SYSTEM,
)

internal data class CloudSettingsPatch(
    val speechEngine: SpeechEngine? = null,
    val activeProvider: AssistantProvider? = null,
    val theme: String? = null,
    val fontSize: String? = null,
    val storedHistory: Boolean? = null,
    val storedMemories: Boolean? = null,
    val voiceOutputEnabled: Boolean? = null,
    val username: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val gender: Gender? = null,
    val assistantName: String? = null,
    val assistantLanguage: AssistantLanguage? = null,
    val relationship: RelationType? = null,
    val assistantThinkingMode: AssistantThinkingMode? = null,
    val openRouterModelId: String? = null,
    val asrProvider: AsrProvider? = null,
) {
    val isEmpty: Boolean
        get() = speechEngine == null && theme == null && fontSize == null &&
                storedHistory == null && storedMemories == null && voiceOutputEnabled == null &&
                activeProvider == null &&
                username == null && email == null && phone == null && gender == null &&
                assistantName == null && assistantLanguage == null && relationship == null &&
                assistantThinkingMode == null && openRouterModelId == null && asrProvider == null

    fun merge(override: CloudSettingsPatch): CloudSettingsPatch = CloudSettingsPatch(
        speechEngine = override.speechEngine ?: speechEngine,
        activeProvider = override.activeProvider ?: activeProvider,
        theme = override.theme ?: theme,
        fontSize = override.fontSize ?: fontSize,
        storedHistory = override.storedHistory ?: storedHistory,
        storedMemories = override.storedMemories ?: storedMemories,
        voiceOutputEnabled = override.voiceOutputEnabled ?: voiceOutputEnabled,
        username = override.username ?: username,
        email = override.email ?: email,
        phone = override.phone ?: phone,
        gender = override.gender ?: gender,
        assistantName = override.assistantName ?: assistantName,
        assistantLanguage = override.assistantLanguage ?: assistantLanguage,
        relationship = override.relationship ?: relationship,
        assistantThinkingMode = override.assistantThinkingMode ?: assistantThinkingMode,
        openRouterModelId = override.openRouterModelId ?: openRouterModelId,
        asrProvider = override.asrProvider ?: asrProvider,
    )
}

internal sealed interface CloudSettingsSyncResult {
    data class Synced(val settings: CloudSettings) : CloudSettingsSyncResult
    data object SignInRequired : CloudSettingsSyncResult
    data class Failed(val message: String) : CloudSettingsSyncResult
}

internal interface CloudSettingsLocalStore {
    fun pendingPatch(userId: String): CloudSettingsPatch
    fun markPending(userId: String, patch: CloudSettingsPatch)
    fun applyRemote(userId: String, settings: CloudSettings)
    fun clearPending(userId: String, patch: CloudSettingsPatch)
}

internal interface CloudSettingsRemoteStore {
    suspend fun fetch(userId: String): CloudSettings?
    suspend fun createIfAbsent(userId: String, defaults: CloudSettings): CloudSettings?
    suspend fun update(userId: String, patch: CloudSettingsPatch)
}

internal class CloudSettingsRepository(
    private val local: CloudSettingsLocalStore,
    private val remote: CloudSettingsRemoteStore,
    private val currentUserId: () -> String?,
) {
    // One process-wide lock, shared by every repository instance (MainScreen
    // and SettingsScreen each construct their own). Two concurrent synchronize()
    // calls against the same remote rows would interleave fetch/update/apply
    // and race each other's pending state.
    private companion object {
        val syncMutex = Mutex()

        const val MISSING_SETTINGS_MESSAGE =
            "Cloud settings aren't set up for this account yet."
        const val SAVE_FAILED_MESSAGE =
            "The server didn't confirm your settings. Changes aren't saved yet; retry."
    }

    /**
     * Queues [patch] to be pushed to the cloud on the next [synchronize].
     *
     * **Silent no-op when signed out.** The caller is expected to have already
     * persisted the change locally (via `AccountSettingsStorage` etc.), so
     * local state stays correct — but the change will not reach the cloud
     * until the user signs back in and `recordChange` + `synchronize` are
     * called again. If you need to warn the user about unsynced changes at
     * sign-out time, check [hasPendingChanges] first.
     */
    fun recordChange(patch: CloudSettingsPatch) {
        currentUserId()?.let { userId -> local.markPending(userId, patch) }
    }

    /** Whether the given account has unsynced local changes waiting. */
    fun hasPendingChanges(): Boolean {
        val userId = currentUserId() ?: return false
        return !local.pendingPatch(userId).isEmpty
    }

    /**
     * Synchronizes local pending changes with the cloud.
     *
     * ### Contract
     * - If [CloudSettingsSyncResult.Synced] is returned, its `settings` reflect
     *   server state **at the time of the second fetch**. If the user made
     *   further changes mid-sync, those remain pending and are NOT reflected
     *   in the returned `settings` — callers that want the freshest state
     *   should re-read from local storage (which preserves pending changes)
     *   rather than trust the returned snapshot blindly.
     * - If `Failed`, the pending patch is **preserved** so the next call
     *   retries the same changes.
     * - Concurrency-safe: serialised via [syncMutex].
     */
    suspend fun synchronize(): CloudSettingsSyncResult = syncMutex.withLock {
        val userId = currentUserId() ?: return@withLock CloudSettingsSyncResult.SignInRequired

        try {
            val current = remote.fetch(userId)
                ?: remote.createIfAbsent(userId, defaultCloudSettings())
                ?: return@withLock CloudSettingsSyncResult.Failed(MISSING_SETTINGS_MESSAGE)
            val patch = local.pendingPatch(userId)

            if (!patch.isEmpty) remote.update(userId, patch)

            val synced = if (patch.isEmpty) current else {
                remote.fetch(userId)
                    ?: return@withLock CloudSettingsSyncResult.Failed(MISSING_SETTINGS_MESSAGE)
            }

            // Lenient verification. Strict equality produced false positives
            // whenever the server normalised a string (trim/case) even though
            // the write succeeded — causing every retry to look like a failure.
            // We still check (to catch silent RLS rejections returning 0 rows),
            // but with trim + case-insensitive comparison for strings.
            if (!patch.isEmpty && !patch.matchesLeniently(synced)) {
                Log.w(
                    TAG,
                    "Server didn't reflect patch after update — possible RLS rejection or normalisation. " +
                            "patch=$patch synced=$synced",
                )
                return@withLock CloudSettingsSyncResult.Failed(SAVE_FAILED_MESSAGE)
            }

            local.applyRemote(userId, synced)
            local.clearPending(userId, patch)
            CloudSettingsSyncResult.Synced(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Log the raw exception (server messages, serialization errors,
            // schema mismatches) for diagnostics. The user-facing message is
            // intentionally generic.
            Log.w(TAG, "Cloud settings sync failed", e)
            val message = when (e) {
                is java.net.UnknownHostException,
                is java.net.SocketTimeoutException ->
                    "Can't reach the settings server. Changes aren't saved yet; retry when connected."
                else ->
                    "Couldn't sync settings. Changes aren't saved yet; retry."
            }
            CloudSettingsSyncResult.Failed(message)
        }
    }
}

private fun defaultCloudSettings(): CloudSettings = CloudSettings(
    speechEngine = SpeechEngine.SYSTEM,
)

/**
 * Lenient variant of [CloudSettingsPatch.matches].
 *
 * - **Enums / booleans**: strict equality — the server stores and round-trips
 *   these intact, so a mismatch is a real failure (RLS rejection, wrong user,
 *   schema bug) and warrants the [CloudSettingsRepository.SAVE_FAILED_MESSAGE]
 *   path.
 * - **Strings**: trim + case-insensitive comparison. A server-side trigger may
 *   trim whitespace or normalise casing on insert/update; strict comparison
 *   would flag these as failures even though the write succeeded, producing a
 *   "couldn't save" toast on every retry while the data was actually saved.
 */
private fun CloudSettingsPatch.matchesLeniently(settings: CloudSettings): Boolean =
    (speechEngine == null || speechEngine == settings.speechEngine) &&
            (activeProvider == null || activeProvider == settings.activeProvider) &&
            (theme == null || theme.trim().equals(settings.theme.trim(), ignoreCase = true)) &&
            (fontSize == null || fontSize.trim().equals(settings.fontSize.trim(), ignoreCase = true)) &&
            (storedHistory == null || storedHistory == settings.storedHistory) &&
            (storedMemories == null || storedMemories == settings.storedMemories) &&
            (voiceOutputEnabled == null || voiceOutputEnabled == settings.voiceOutputEnabled) &&
            (username == null || username.trim().equals(settings.username.trim(), ignoreCase = true)) &&
            (email == null || email.trim().equals(settings.email.trim(), ignoreCase = true)) &&
            (phone == null || phone.trim().equals(settings.phone.trim(), ignoreCase = true)) &&
            (gender == null || gender == settings.gender) &&
            (assistantName == null || assistantName.trim().equals(settings.assistantName.trim(), ignoreCase = true)) &&
            (assistantLanguage == null || assistantLanguage == settings.assistantLanguage) &&
            (relationship == null || relationship == settings.relationship) &&
            (assistantThinkingMode == null || assistantThinkingMode == settings.assistantThinkingMode) &&
            (openRouterModelId == null || openRouterModelId.trim().equals(
                settings.openRouterModelId.trim(),
                ignoreCase = true,
            )) && (asrProvider == null || asrProvider == settings.asrProvider)

/**
 * Process-wide store of pending (not yet confirmed by the server) settings
 * patches, backing every [CloudSettingsRepository] instance in the app.
 *
 * ### Why shared
 * MainScreen and SettingsScreen each construct their own repository. When the
 * pending map lived per-instance, a change queued in Settings whose upload
 * failed (offline, server hiccup) was invisible to MainScreen's next sync:
 * that sync saw an empty patch, downloaded the stale server values and
 * [applyRemote] silently reverted the user's change. Sharing one map makes
 * "retry on the next sync" work no matter which screen runs it.
 *
 * ### Why persisted
 * The patch carries the user's intent values, so mirroring it to
 * SharedPreferences lets an interrupted sync (offline change, process death)
 * upload on the next launch instead of being lost. Once the server confirms
 * the patch (see [clearPending]), the persisted copy is removed.
 */
private object CloudPendingPatchStore {
    private const val PREFS_NAME = "cloud_settings_pending"
    private const val KEY_PREFIX = "pending_"

    private val json = Json { ignoreUnknownKeys = true }
    private val pending = mutableMapOf<String, CloudSettingsPatch>()
    private val lock = Any()

    @Volatile
    private var prefs: SharedPreferences? = null

    // Storage wrappers are stateless in-memory singletons; context is only
    // needed to satisfy their constructors.
    private lateinit var accountStorage: AccountSettingsStorage
    private lateinit var apiKeyStorage: ApiKeyStorage
    private lateinit var speechStorage: SpeechSettingsStorage
    private lateinit var assistantStorage: AssistantSettingsStorage
    private lateinit var asrStorage: AsrProviderSettingsStorage
    private val userSettingsStorage = UserSettingsStorage()

    /** Idempotent; the first call wins. Restores previously persisted patches. */
    fun init(context: Context) {
        val appContext = context.applicationContext
        synchronized(lock) {
            accountStorage = AccountSettingsStorage(appContext)
            apiKeyStorage = ApiKeyStorage(appContext)
            speechStorage = SpeechSettingsStorage(appContext)
            assistantStorage = AssistantSettingsStorage(appContext)
            asrStorage = AsrProviderSettingsStorage(appContext)
            if (prefs == null) {
                val p = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                restorePersisted(p)
                prefs = p
            }
        }
    }

    private fun restorePersisted(p: SharedPreferences) {
        for ((key, value) in p.all) {
            if (!key.startsWith(KEY_PREFIX) || value !is String) continue
            val userId = key.removePrefix(KEY_PREFIX)
            runCatching { json.decodeFromString<PendingPatchDto>(value).toPatch() }
                .getOrNull()
                ?.takeIf { !it.isEmpty }
                ?.let { pending[userId] = it }
        }
    }

    fun pendingPatch(userId: String): CloudSettingsPatch =
        synchronized(lock) { pending[userId] ?: CloudSettingsPatch() }

    fun markPending(userId: String, patch: CloudSettingsPatch) {
        synchronized(lock) {
            // Direct map access avoids re-entering the lock via pendingPatch().
            pending[userId] = (pending[userId] ?: CloudSettingsPatch()).merge(patch)
            persist(userId)
        }
    }

    /**
     * Applies [settings] to local storage, **except** for fields that are
     * still pending sync — the user's not-yet-synced intent must not be
     * overwritten by the server's older value.
     *
     * Holds [lock] for the whole method so a concurrent [markPending] on
     * another thread can't interleave between the pending checks and the
     * storage writes.
     */
    fun applyRemote(userId: String, settings: CloudSettings) {
        synchronized(lock) {
            val patch = pending[userId] ?: CloudSettingsPatch()
            if (patch.speechEngine == null) speechStorage.setEngine(settings.speechEngine.name)
            if (patch.activeProvider == null) {
                apiKeyStorage.saveSelectedProvider(settings.activeProvider, userId)
            }
            if (patch.theme == null) userSettingsStorage.setTheme(settings.theme)
            if (patch.fontSize == null) userSettingsStorage.setFontSize(settings.fontSize)
            if (patch.storedHistory == null) userSettingsStorage.setStoredHistory(settings.storedHistory)
            if (patch.storedMemories == null) userSettingsStorage.setStoredMemories(settings.storedMemories)
            if (patch.voiceOutputEnabled == null) {
                userSettingsStorage.setVoiceOutputEnabled(settings.voiceOutputEnabled)
            }
            if (patch.username == null) accountStorage.setUserName(settings.username)
            if (patch.email == null) accountStorage.setEmail(settings.email)
            if (patch.phone == null) accountStorage.setPhoneNumber(settings.phone)
            if (patch.gender == null) accountStorage.setGender(settings.gender)
            if (patch.assistantName == null) assistantStorage.setName(settings.assistantName)
            if (patch.assistantLanguage == null) assistantStorage.setLanguage(settings.assistantLanguage)
            if (patch.relationship == null) assistantStorage.setRelationship(settings.relationship)
            if (patch.assistantThinkingMode == null) {
                assistantStorage.setThinkingMode(settings.assistantThinkingMode)
            }
            if (patch.openRouterModelId == null) {
                apiKeyStorage.saveOpenRouterModelId(settings.openRouterModelId, userId)
            }
            if (patch.asrProvider == null) asrStorage.setProvider(settings.asrProvider)
        }
    }

    /**
     * Removes the fields captured in [patch] from pending state.
     *
     * Fields **not** in [patch] are preserved — they are changes the user made
     * mid-sync (after [CloudSettingsRepository.synchronize] took its snapshot)
     * and must be retried on the next call.
     */
    fun clearPending(userId: String, patch: CloudSettingsPatch) {
        synchronized(lock) {
            val current = pending[userId] ?: return@synchronized
            val remaining = current.copy(
                speechEngine = current.speechEngine.takeUnless { it == patch.speechEngine },
                activeProvider = current.activeProvider.takeUnless { it == patch.activeProvider },
                theme = current.theme.takeUnless { it == patch.theme },
                fontSize = current.fontSize.takeUnless { it == patch.fontSize },
                storedHistory = current.storedHistory.takeUnless { it == patch.storedHistory },
                storedMemories = current.storedMemories.takeUnless { it == patch.storedMemories },
                voiceOutputEnabled = current.voiceOutputEnabled.takeUnless { it == patch.voiceOutputEnabled },
                username = current.username.takeUnless { it == patch.username },
                email = current.email.takeUnless { it == patch.email },
                phone = current.phone.takeUnless { it == patch.phone },
                gender = current.gender.takeUnless { it == patch.gender },
                assistantName = current.assistantName.takeUnless { it == patch.assistantName },
                assistantLanguage = current.assistantLanguage.takeUnless { it == patch.assistantLanguage },
                relationship = current.relationship.takeUnless { it == patch.relationship },
                assistantThinkingMode = current.assistantThinkingMode.takeUnless {
                    it == patch.assistantThinkingMode
                },
                openRouterModelId = current.openRouterModelId.takeUnless {
                    it == patch.openRouterModelId
                },
                asrProvider = current.asrProvider.takeUnless { it == patch.asrProvider },
            )
            if (remaining.isEmpty) pending.remove(userId) else pending[userId] = remaining
            persist(userId)
        }
    }

    /** Best-effort mirror of [pending] to SharedPreferences. */
    private fun persist(userId: String) {
        val p = prefs ?: return
        val patch = pending[userId]
        p.edit {
            if (patch == null || patch.isEmpty) {
                remove(KEY_PREFIX + userId)
            } else {
                putString(KEY_PREFIX + userId, json.encodeToString(patch.toDto()))
            }
        }
    }
}

/**
 * Serialization shape of [CloudSettingsPatch] for persistence. Enums travel as
 * their [enum name][Enum.name]; unknown names degrade to `null` (field
 * dropped) rather than failing the restore.
 */
@Serializable
private data class PendingPatchDto(
    val speechEngine: String? = null,
    val activeProvider: String? = null,
    val theme: String? = null,
    val fontSize: String? = null,
    val storedHistory: Boolean? = null,
    val storedMemories: Boolean? = null,
    val voiceOutputEnabled: Boolean? = null,
    val username: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val gender: String? = null,
    val assistantName: String? = null,
    val assistantLanguage: String? = null,
    val relationship: String? = null,
    val assistantThinkingMode: String? = null,
    val openRouterModelId: String? = null,
    val asrProvider: String? = null,
)

private inline fun <reified E : Enum<E>> String?.toEnumOrNull(): E? =
    this?.let { value -> enumValues<E>().firstOrNull { it.name == value } }

private fun PendingPatchDto.toPatch() = CloudSettingsPatch(
    speechEngine = speechEngine.toEnumOrNull(),
    activeProvider = activeProvider.toEnumOrNull(),
    theme = theme,
    fontSize = fontSize,
    storedHistory = storedHistory,
    storedMemories = storedMemories,
    voiceOutputEnabled = voiceOutputEnabled,
    username = username,
    email = email,
    phone = phone,
    gender = gender.toEnumOrNull(),
    assistantName = assistantName,
    assistantLanguage = assistantLanguage.toEnumOrNull(),
    relationship = relationship
        ?.takeIf(RelationType::isValidId)
        ?.let(RelationType::fromId),
    assistantThinkingMode = assistantThinkingMode.toEnumOrNull(),
    openRouterModelId = openRouterModelId,
    asrProvider = asrProvider.toEnumOrNull(),
)

private fun CloudSettingsPatch.toDto() = PendingPatchDto(
    speechEngine = speechEngine?.name,
    activeProvider = activeProvider?.name,
    theme = theme,
    fontSize = fontSize,
    storedHistory = storedHistory,
    storedMemories = storedMemories,
    voiceOutputEnabled = voiceOutputEnabled,
    username = username,
    email = email,
    phone = phone,
    gender = gender?.name,
    assistantName = assistantName,
    assistantLanguage = assistantLanguage?.name,
    relationship = relationship?.name,
    assistantThinkingMode = assistantThinkingMode?.name,
    openRouterModelId = openRouterModelId,
    asrProvider = asrProvider?.name,
)

/**
 * [CloudSettingsLocalStore] backed by the process-wide [CloudPendingPatchStore].
 *
 * Previously named `InMemoryCloudSettingsLocalStore` and instantiated
 * per-screen; each instance kept its own pending map, so a failed upload
 * queued in one screen was invisible to the other (see
 * [CloudPendingPatchStore] for the failure mode this caused).
 */
internal class SharedCloudSettingsLocalStore(context: Context) : CloudSettingsLocalStore {
    init {
        CloudPendingPatchStore.init(context)
    }

    override fun pendingPatch(userId: String): CloudSettingsPatch =
        CloudPendingPatchStore.pendingPatch(userId)

    override fun markPending(userId: String, patch: CloudSettingsPatch) =
        CloudPendingPatchStore.markPending(userId, patch)

    override fun applyRemote(userId: String, settings: CloudSettings) =
        CloudPendingPatchStore.applyRemote(userId, settings)

    override fun clearPending(userId: String, patch: CloudSettingsPatch) =
        CloudPendingPatchStore.clearPending(userId, patch)
}

internal class SupabaseCloudSettingsRemoteStore : CloudSettingsRemoteStore {
    private val rest = SupabaseRestClient()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun fetch(userId: String): CloudSettings? {
        val settingsRows = json.parseToJsonElement(
            rest.getJson("user_settings?user_id=eq.$userId&select=*"),
        ).jsonArray
        if (settingsRows.isEmpty()) return null
        val settings = settingsRows.first().jsonObject
        val profile = fetchObject("profiles?user_id=eq.$userId&select=*")
        val assistant = fetchObject("assistants?user_id=eq.$userId&select=*")
        return CloudSettings(
            speechEngine = when (settings.string("speech_engine")?.lowercase()) {
                "gemini", "advanced" -> SpeechEngine.ADVANCED
                "custom" -> SpeechEngine.CUSTOM
                else -> SpeechEngine.SYSTEM
            },
            activeProvider = AssistantProvider.fromStorageValue(settings.string("active_provider")),
            theme = settings.string("theme") ?: "system",
            fontSize = settings.string("font_size") ?: "medium",
            storedHistory = settings.boolean("stored_history") ?: true,
            storedMemories = settings.boolean("stored_memories") ?: true,
            voiceOutputEnabled = settings.boolean("voice_output_enabled") ?: true,
            username = profile.string("username").orEmpty(),
            email = profile.string("email").orEmpty(),
            phone = profile.string("phone").orEmpty(),
            gender = Gender.fromId(profile.string("gender")),
            assistantName = assistant.string("name") ?: "Assistant",
            assistantLanguage = AssistantLanguage.fromDatabaseId(assistant.string("language")),
            relationship = RelationType.fromId(assistant.string("relationship")),
            assistantThinkingMode = assistant.string("thinking_mode")
                .toEnumOrNull<AssistantThinkingMode>() ?: AssistantThinkingMode.AUTO,
            openRouterModelId = settings.string("open_router_model_id")
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?: AssistantProvider.OPENROUTER.defaultModelId,
            asrProvider = settings.string("asr_provider").toEnumOrNull() ?: AsrProvider.SYSTEM,
        )
    }

    override suspend fun createIfAbsent(userId: String, defaults: CloudSettings): CloudSettings? {
        val existing = fetch(userId)
        if (existing != null) return existing
        val row = defaults.toSupabaseMap().toMutableMap().apply { put("user_id", userId) }
        rest.upsert("user_settings", row)
        return fetch(userId)
    }

    override suspend fun update(userId: String, patch: CloudSettingsPatch) {
        val settings = buildMap<String, Any?> {
            patch.speechEngine?.let { put("speech_engine", it.name.lowercase()) }
            patch.activeProvider?.let { put("active_provider", it.name.lowercase()) }
            patch.theme?.let { put("theme", it) }
            patch.fontSize?.let { put("font_size", it) }
            patch.storedHistory?.let { put("stored_history", it) }
            patch.storedMemories?.let { put("stored_memories", it) }
            patch.voiceOutputEnabled?.let { put("voice_output_enabled", it) }
            patch.openRouterModelId?.let { put("open_router_model_id", it.trim()) }
            patch.asrProvider?.let { put("asr_provider", it.name) }
        }
        if (settings.isNotEmpty()) {
            rest.upsert("user_settings", settings + ("user_id" to userId))
        }

        val profile = buildMap<String, Any?> {
            patch.username?.let { put("username", it) }
            patch.email?.let { put("email", it) }
            patch.phone?.let { put("phone", it) }
            patch.gender?.let { put("gender", it.id) }
        }
        if (profile.isNotEmpty()) rest.upsert("profiles", profile + ("user_id" to userId))

        val assistant = buildMap<String, Any?> {
            patch.assistantName?.let { put("name", it) }
            patch.assistantLanguage?.let { put("language", it.language.id) }
            patch.relationship?.let { put("relationship", it.id) }
            patch.assistantThinkingMode?.let { put("thinking_mode", it.name) }
        }
        if (assistant.isNotEmpty()) rest.upsert("assistants", assistant + ("user_id" to userId))
    }

    private suspend fun fetchObject(path: String): kotlinx.serialization.json.JsonObject {
        val rows = json.parseToJsonElement(rest.getJson(path)).jsonArray
        return rows.firstOrNull()?.jsonObject ?: kotlinx.serialization.json.JsonObject(emptyMap())
    }

    private fun CloudSettings.toSupabaseMap(): Map<String, Any> = mapOf(
        "speech_engine" to when (speechEngine) {
            SpeechEngine.ADVANCED -> "gemini"
            SpeechEngine.CUSTOM -> "custom"
            SpeechEngine.SYSTEM -> "system"
        },
        "active_provider" to activeProvider.name.lowercase(),
        "theme" to theme,
        "font_size" to fontSize,
        "stored_history" to storedHistory,
        "stored_memories" to storedMemories,
        "voice_output_enabled" to voiceOutputEnabled,
        "open_router_model_id" to openRouterModelId,
        "asr_provider" to asrProvider.name,
    )
}

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.boolean(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.booleanOrNull


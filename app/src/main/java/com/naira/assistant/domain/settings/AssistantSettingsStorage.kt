package com.naira.assistant.domain.settings

import android.content.Context
import androidx.core.content.edit
import com.naira.assistant.core.prompt.character.AssistantRegistry
import com.naira.assistant.core.prompt.character.util.Character


enum class CharacterVoice(
    val geminiVoiceName: String,
    val localVoiceGender: AssistantVoice,
) {
    NAIRA("Aoede", AssistantVoice.FEMALE),
    VENOM("Puck", AssistantVoice.MALE),
    JERVIS("Charon", AssistantVoice.MALE),
}

enum class AssistantThinkingMode(
    val title: String,
    val description: String,
) {
    AUTO(
        title = "Auto",
        description = "Use the selected model's default thinking level.",
    ),
    OFF(
        title = "Off",
        description = "Disable thinking where supported; some models may use their minimum level.",
    ),
}

/**
 * Developer-defined selectable characters.
 *
 * Identity, instructions and knowledge come from [AssistantRegistry] presets; this enum only
 * pairs each preset id with the voice defaults the app needs. Adding a character is one preset
 * in [AssistantRegistry] plus one entry here for its voice.
 */
enum class AssistantCharacter(
    val presetId: String,
    val voice: CharacterVoice,
) {
    NAIRA("naira", CharacterVoice.NAIRA),
    VENOM("venom", CharacterVoice.VENOM),
    JERVIS("jervis", CharacterVoice.JERVIS);

    val preset: Character
        get() = AssistantRegistry.byId(presetId)

    val displayName: String
        get() = preset.name

    val gender: String
        get() = preset.gender.name.lowercase()

    val summary: String
        get() = preset.summary

    companion object {
        fun fromStorageValue(raw: String?): AssistantCharacter {
            val cleaned = raw?.trim().orEmpty()
            if (cleaned.isEmpty()) return NAIRA
            return entries.firstOrNull { character ->
                character.name.equals(cleaned, ignoreCase = true) ||
                    character.presetId.equals(cleaned, ignoreCase = true) ||
                    character.displayName.equals(cleaned, ignoreCase = true)
            } ?: fromName(cleaned)
        }

        fun fromName(name: String): AssistantCharacter =
            when (name.trim().lowercase()) {
                "thrisa", "naira rahman" -> NAIRA
                "hridoy", "raihan", "jurvis" -> JERVIS
                else -> entries.firstOrNull { character ->
                    character.displayName.equals(name.trim(), ignoreCase = true) ||
                        character.presetId.equals(name.trim(), ignoreCase = true)
                } ?: NAIRA
            }
    }
}

class AssistantSettingsStorage(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getCharacter(): AssistantCharacter {
        val stored = prefs.getString(KEY_CHARACTER, null)?.trim()
        if (!stored.isNullOrEmpty()) {
            val resolved = AssistantCharacter.fromStorageValue(stored)
            if (resolved.name != stored || prefs.contains(LEGACY_KEY_NAME)) {
                prefs.edit {
                    putString(KEY_CHARACTER, resolved.name)
                    remove(LEGACY_KEY_NAME)
                }
            }
            return resolved
        }

        // Migrate older installs that stored a free-form assistant name or an enum case.
        val legacyName = prefs.getString(LEGACY_KEY_NAME, null)?.trim().orEmpty()
        val migrated = AssistantCharacter.fromName(legacyName)
        prefs.edit {
            putString(KEY_CHARACTER, migrated.name)
            remove(LEGACY_KEY_NAME)
        }
        return migrated
    }

    fun setCharacter(value: AssistantCharacter) {
        prefs.edit {
            putString(KEY_CHARACTER, value.name)
            remove(LEGACY_KEY_NAME)
        }
    }

    fun getLanguage(): AssistantLanguage = readEnum(KEY_LANGUAGE, AssistantLanguage.BANGLA)
    fun setLanguage(value: AssistantLanguage) = writeEnum(KEY_LANGUAGE, value)

    fun getRelationship(): RelationType =
        RelationType.fromId(prefs.getString(KEY_RELATIONSHIP, null))
    fun setRelationship(value: RelationType) = writeEnum(KEY_RELATIONSHIP, value)

    fun getThinkingMode(): AssistantThinkingMode =
        readEnum(KEY_THINKING_MODE, AssistantThinkingMode.OFF)
    fun setThinkingMode(value: AssistantThinkingMode) = writeEnum(KEY_THINKING_MODE, value)

    private inline fun <reified T : Enum<T>> readEnum(key: String, default: T): T {
        val raw = prefs.getString(key, null) ?: return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }

    private fun <T : Enum<T>> writeEnum(key: String, value: T) {
        prefs.edit { putString(key, value.name) }
    }

    private companion object {
        const val PREFS_NAME = "assistant_settings"
        const val LEGACY_KEY_NAME = "name"
        const val KEY_CHARACTER = "character"
        const val KEY_LANGUAGE = "language"
        const val KEY_RELATIONSHIP = "relationship"
        const val KEY_THINKING_MODE = "thinking_mode"
    }
}

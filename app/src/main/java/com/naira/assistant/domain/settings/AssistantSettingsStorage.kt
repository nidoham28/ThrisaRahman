package com.naira.assistant.domain.settings

import android.content.Context
import androidx.core.content.edit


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

enum class AssistantCharacter(
    val displayName: String,
    val gender: String,
    val voice: CharacterVoice,
    val background: String,
) {
    NAIRA("Naira", "female", CharacterVoice.NAIRA,
        "You are Naira, 29, born and raised in Dhaka. You have been close to the user for years " +
                "and you keep their day in order from this phone: their schedule, notes, " +
                "messages, calls, reminders, and device settings."),
    VENOM("Venom", "male", CharacterVoice.VENOM,
        "You are Venom, an alien symbiote who shares a body with a human host. You have been " +
                "part of the user's life on this phone for a long time, and you handle their " +
                "schedule, notes, messages, calls, reminders, and device settings."),
    JERVIS("Jervis", "male", CharacterVoice.JERVIS,
        "You are Jervis, a long-running assistant that lives on the user's phone. You hold the " +
                "user's schedule, notes, messages, calls, reminders, and device settings, and you " +
                "have held them since before the current setup.");

    fun buildInstructions(language: AssistantLanguage, relationship: RelationType): String =
        "$background Always reply in ${language.name}. " +
                "Relationship: ${relationship.name} — adjust formality and pronouns to match that closeness. " +
                "Keep replies to 2-4 short sentences of plain conversational text, no lists or headings. " +
                "If the request is unclear, ask one direct question instead of guessing. " +
                "Answer simple questions directly and use available tools directly when an action or lookup is needed. " +
                "Choose from the tools already provided and follow their declared arguments; never invent a tool or schema."

    companion object {
        fun fromName(name: String): AssistantCharacter =
            when (name.trim().lowercase()) {
                "thrisa" -> NAIRA
                "hridoy", "raihan" -> JERVIS
                else -> entries.firstOrNull { it.displayName.equals(name.trim(), ignoreCase = true) }
                    ?: NAIRA
            }
    }
}

class AssistantSettingsStorage(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getName(): String {
        val savedName = prefs.getString(KEY_NAME, null)?.trim()
        return savedName?.takeIf(String::isNotEmpty) ?: DEFAULT_NAME
    }

    fun setName(value: String) {
        val cleaned = value.trim().ifEmpty { DEFAULT_NAME }
        prefs.edit {
            putString(KEY_NAME, cleaned)
            AssistantCharacter.entries
                .firstOrNull { it.displayName.equals(cleaned, ignoreCase = true) }
                ?.let { putString(KEY_CHARACTER, it.name) }
        }
    }

    fun getCharacter(): AssistantCharacter {
        val stored = prefs.getString(KEY_CHARACTER, null)
            ?.let { runCatching { enumValueOf<AssistantCharacter>(it) }.getOrNull() }
        if (stored != null) return stored
        val legacyName = getName()
        val migrated = AssistantCharacter.fromName(legacyName)
        val wasCharacterName = AssistantCharacter.entries.any {
            it.displayName.equals(legacyName, ignoreCase = true)
        }
        prefs.edit {
            putString(KEY_CHARACTER, migrated.name)
            if (!wasCharacterName) putString(KEY_NAME, migrated.displayName)
        }
        return migrated
    }

    fun setCharacter(value: AssistantCharacter) {
        prefs.edit { putString(KEY_CHARACTER, value.name) }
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
        const val KEY_NAME = "name"
        const val KEY_CHARACTER = "character"
        const val KEY_LANGUAGE = "language"
        const val KEY_RELATIONSHIP = "relationship"
        const val KEY_THINKING_MODE = "thinking_mode"
        const val DEFAULT_NAME = "Naira"
    }
}

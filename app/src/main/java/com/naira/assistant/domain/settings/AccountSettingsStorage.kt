package com.naira.assistant.domain.settings

import android.content.Context
import com.naira.assistant.core.database.settings.LocalSettingsStore


enum class Gender(val id: String, val label: String) {
    MALE("male", "Male"),
    FEMALE("female", "Female"),
    UNSPECIFIED("unspecified", "Unspecified");

    companion object {
        fun fromId(raw: String?): Gender =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true) }
                ?: UNSPECIFIED
    }
}

data class LanguageManager(
    val id: String,
    val label: String,
) {
    companion object {
        val ENGLISH = LanguageManager(id = "Eng", label = "English")
        val BANGLA = LanguageManager(id = "Ban", label = "Bangla")

        /**
         * Resolves a language id written by this app ("Eng"/"Ban"), a locale
         * code ("en"/"bn") or a human name ("english"/"bangla") —
         * case-insensitively, on the first 3 characters.
         *
         * Null, blank or unknown input falls back to [BANGLA] (the app
         * default) instead of throwing: the settings sync runs this for every
         * downloaded row, and one unsupported value must degrade that single
         * setting, not abort the whole sync.
         */
        fun fromId(raw: String?): LanguageManager {
            if (raw.isNullOrBlank()) return BANGLA
            return when (raw.trim().lowercase().take(3)) {
                "eng", "en" -> ENGLISH
                else -> BANGLA
            }
        }
    }
}

/** Languages the assistant can reply in. */
enum class AssistantLanguage(val code: String, val language: LanguageManager) {
    ENGLISH("en", LanguageManager.ENGLISH),
    BANGLA("bn", LanguageManager.BANGLA);

    val label: String
        get() = language.label

    companion object {
        fun fromCode(raw: String?): AssistantLanguage =
            entries.firstOrNull { it.code == raw } ?: BANGLA

        fun fromDatabaseId(raw: String?): AssistantLanguage =
            entries.firstOrNull { it.language == LanguageManager.fromId(raw) } ?: BANGLA
    }
}

/** BCP-47 speech tag for an [AssistantLanguage] (region disambiguates Bengali vs English STT/TTS voices). */
fun AssistantLanguage.sttLanguageTag(): String = when (this) {
    AssistantLanguage.BANGLA -> "bn-BD"
    AssistantLanguage.ENGLISH -> "en-US"
}

/** Local SQLite-backed account profile preferences. */
class AccountSettingsStorage(context: Context) {
    private val store = LocalSettingsStore(context, PREFERENCES_NAME)

    fun getUserName(): String = store.getString(KEY_USERNAME, "").orEmpty()
    fun setUserName(value: String) { store.putString(KEY_USERNAME, value) }

    fun getGender(): Gender = Gender.fromId(store.getString(KEY_GENDER, null))
    fun setGender(value: Gender) { store.putString(KEY_GENDER, value.id) }

    fun getPhoneNumber(): String = store.getString(KEY_PHONE, "").orEmpty()
    fun setPhoneNumber(value: String) { store.putString(KEY_PHONE, value) }

    fun getEmail(): String = store.getString(KEY_EMAIL, "").orEmpty()
    fun setEmail(value: String) { store.putString(KEY_EMAIL, value) }

    private companion object {
        const val PREFERENCES_NAME = "account_settings"
        const val KEY_USERNAME = "username"
        const val KEY_GENDER = "gender"
        const val KEY_PHONE = "phone"
        const val KEY_EMAIL = "email"
    }
}

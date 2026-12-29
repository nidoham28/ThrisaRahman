package com.naira.assistant.domain.settings

import android.content.Context
import com.naira.assistant.core.database.settings.LocalSettingsStore

/** Local SQLite-backed user preferences (theme, font size, history and voice output). */
class UserSettingsStorage(context: Context) {
    private val store = LocalSettingsStore(context, PREFERENCES_NAME)

    fun getTheme(): String = store.getString(KEY_THEME, DEFAULT_THEME) ?: DEFAULT_THEME
    fun setTheme(value: String) { store.putString(KEY_THEME, value) }

    fun getFontSize(): String = store.getString(KEY_FONT_SIZE, DEFAULT_FONT_SIZE) ?: DEFAULT_FONT_SIZE
    fun setFontSize(value: String) { store.putString(KEY_FONT_SIZE, value) }

    fun getStoredHistory(): Boolean = store.getBoolean(KEY_STORED_HISTORY, true)
    fun setStoredHistory(value: Boolean) { store.putBoolean(KEY_STORED_HISTORY, value) }

    fun getVoiceOutputEnabled(): Boolean = store.getBoolean(KEY_VOICE_OUTPUT, true)
    fun setVoiceOutputEnabled(value: Boolean) { store.putBoolean(KEY_VOICE_OUTPUT, value) }

    private companion object {
        const val PREFERENCES_NAME = "user_settings"
        const val KEY_THEME = "theme"
        const val KEY_FONT_SIZE = "font_size"
        const val KEY_STORED_HISTORY = "stored_history"
        const val KEY_VOICE_OUTPUT = "voice_output_enabled"
        const val DEFAULT_THEME = "system"
        const val DEFAULT_FONT_SIZE = "medium"
    }
}

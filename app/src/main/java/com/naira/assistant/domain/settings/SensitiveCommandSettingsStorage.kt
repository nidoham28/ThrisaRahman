package com.naira.assistant.domain.settings

import android.content.Context
import androidx.core.content.edit

/** Settings for letting sensitive Termux commands skip per-command approval. */
class SensitiveCommandSettingsStorage(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isAllowed(): Boolean = prefs.getBoolean(KEY_ALLOWED, false)

    fun setAllowed(allowed: Boolean) {
        prefs.edit { putBoolean(KEY_ALLOWED, allowed) }
    }

    private companion object {
        const val PREFS_NAME = "sensitive_command_permission"
        const val KEY_ALLOWED = "allow_sensitive_commands"
    }
}

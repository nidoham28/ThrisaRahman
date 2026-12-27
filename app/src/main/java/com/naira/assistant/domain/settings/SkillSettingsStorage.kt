package com.naira.assistant.domain.settings

import android.content.Context
import androidx.core.content.edit

/** Device-local switch for the Markdown skill library exposed through the `skill_*` tools. */
class SkillSettingsStorage(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, true)

    fun setEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, enabled) }
    }

    private companion object {
        const val PREFS_NAME = "skills_settings"
        const val KEY_ENABLED = "enabled"
    }
}

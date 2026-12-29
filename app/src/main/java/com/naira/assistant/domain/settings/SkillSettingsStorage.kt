package com.naira.assistant.domain.settings

import android.content.Context
import com.naira.assistant.core.database.settings.LocalSettingsStore

/** Device-local switch for the Markdown skill library exposed through the `skill_*` tools. */
class SkillSettingsStorage(context: Context) {
    private val store = LocalSettingsStore(context.applicationContext, PREFS_NAME)

    fun isEnabled(): Boolean = store.getBoolean(KEY_ENABLED, true)

    fun setEnabled(enabled: Boolean) {
        store.putBoolean(KEY_ENABLED, enabled)
    }

    private companion object {
        const val PREFS_NAME = "skills_settings"
        const val KEY_ENABLED = "enabled"
    }
}

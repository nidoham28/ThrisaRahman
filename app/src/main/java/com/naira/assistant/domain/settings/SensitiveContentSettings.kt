package com.naira.assistant.domain.settings

import android.content.Context
import com.naira.assistant.core.database.settings.LocalSettingsStore

class SensitiveContentSettingsStorage(context: Context) {
    private val store = LocalSettingsStore(context.applicationContext, PREFERENCES_NAME)

    fun getReduceSensitiveContent(userId: String?): Boolean =
        store.getBoolean(reduceSensitiveContentKey(userId), true)

    fun setReduceSensitiveContent(userId: String?, enabled: Boolean) {
        store.putBoolean(reduceSensitiveContentKey(userId), enabled)
    }

    private fun reduceSensitiveContentKey(userId: String?): String =
        userId?.let { "reduce_sensitive_content_${it.lowercase()}" }
            ?: "reduce_sensitive_content"

    private companion object {
        const val PREFERENCES_NAME = "assistant_mode_access"
    }
}

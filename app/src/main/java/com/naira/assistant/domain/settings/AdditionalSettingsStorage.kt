package com.naira.assistant.domain.settings

import android.content.Context
import com.naira.assistant.core.database.settings.LocalSettingsStore

/** Settings for the background wake-word listener. */
class BackgroundWakeWordSettingsStorage(context: Context) {
    private val store = LocalSettingsStore(context.applicationContext, PREFS_NAME)

    fun isServiceEnabled(): Boolean = store.getBoolean(KEY_ENABLED, true)

    fun setServiceEnabled(enabled: Boolean) {
        store.putBoolean(KEY_ENABLED, enabled)
    }

    private companion object {
        const val PREFS_NAME = "background_wake_word"
        const val KEY_ENABLED = "service_enabled"
    }
}

/** Visual preferences, including the selected assistant face and persisted image URI. */
class InterfaceSettingsStorage(context: Context) {
    private val store = LocalSettingsStore(context.applicationContext, PREFS_NAME)

    fun showAssistantAvatar(): Boolean = store.getBoolean(KEY_AVATAR, true)
    fun setShowAssistantAvatar(value: Boolean) = store.putBoolean(KEY_AVATAR, value)
    fun assistantAvatarType(): String = store.getString(KEY_ASSISTANT_AVATAR_TYPE, AVATAR_TYPE_ORB)
        .orEmpty().takeIf { it in SUPPORTED_AVATAR_TYPES } ?: AVATAR_TYPE_ORB
    fun setAssistantAvatarType(value: String) {
        if (value in SUPPORTED_AVATAR_TYPES) store.putString(KEY_ASSISTANT_AVATAR_TYPE, value)
    }
    fun assistantAvatarImageUri(): String? = store.getString(KEY_ASSISTANT_AVATAR_IMAGE_URI, null)
    fun setAssistantAvatarImageUri(value: String?) {
        if (value == null) store.remove(KEY_ASSISTANT_AVATAR_IMAGE_URI) else store.putString(KEY_ASSISTANT_AVATAR_IMAGE_URI, value)
    }
    fun codeWordWrap(): Boolean = store.getBoolean(KEY_WORD_WRAP, true)
    fun setCodeWordWrap(value: Boolean) = store.putBoolean(KEY_WORD_WRAP, value)
    fun collapseCodeBlocks(): Boolean = store.getBoolean(KEY_COLLAPSE_CODE, false)
    fun setCollapseCodeBlocks(value: Boolean) = store.putBoolean(KEY_COLLAPSE_CODE, value)
    fun showCodeLineNumbers(): Boolean = store.getBoolean(KEY_LINE_NUMBERS, true)
    fun setShowCodeLineNumbers(value: Boolean) = store.putBoolean(KEY_LINE_NUMBERS, value)

    companion object {
        private const val PREFS_NAME = "interface_settings"
        private const val KEY_AVATAR = "show_assistant_avatar"
        private const val KEY_ASSISTANT_AVATAR_TYPE = "assistant_avatar_type"
        private const val KEY_ASSISTANT_AVATAR_IMAGE_URI = "assistant_avatar_image_uri"
        const val AVATAR_TYPE_ORB = "orb"
        private val SUPPORTED_AVATAR_TYPES = setOf(AVATAR_TYPE_ORB)
        private const val KEY_WORD_WRAP = "code_word_wrap"
        private const val KEY_COLLAPSE_CODE = "collapse_code_blocks"
        private const val KEY_LINE_NUMBERS = "show_code_line_numbers"
    }
}

/** Device-local switch for the Markdown category memory library. */
class LongTermMemorySettingsStorage(context: Context) {
    private val store = LocalSettingsStore(context.applicationContext, PREFS_NAME)

    fun isEnabled(): Boolean = store.getBoolean(KEY_ENABLED, true)

    fun setEnabled(enabled: Boolean) {
        store.putBoolean(KEY_ENABLED, enabled)
    }

    private companion object {
        const val PREFS_NAME = "long_term_memory"
        const val KEY_ENABLED = "enabled"
    }
}

/** Network identity preferences for browser-style extractor requests. */
class NetworkSettingsStorage(context: Context) {
    private val store = LocalSettingsStore(context.applicationContext, PREFS_NAME)

    fun getCustomUserAgent(): String = store.getString(KEY_USER_AGENT, "").orEmpty()
    fun setCustomUserAgent(value: String) {
        store.putString(KEY_USER_AGENT, value.trim())
    }

    private companion object {
        const val PREFS_NAME = "network_settings"
        const val KEY_USER_AGENT = "custom_user_agent"
    }
}

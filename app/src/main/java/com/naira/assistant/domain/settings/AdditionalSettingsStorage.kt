package com.naira.assistant.domain.settings

import android.content.Context
import androidx.core.content.edit

/** Settings for the background wake-word listener. */
class BackgroundWakeWordSettingsStorage(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isServiceEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, true)

    fun setServiceEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, enabled) }
    }

    private companion object {
        const val PREFS_NAME = "background_wake_word"
        const val KEY_ENABLED = "service_enabled"
    }
}

/** Visual preferences, including the selected assistant face and persisted image URI. */
class InterfaceSettingsStorage(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun showAssistantAvatar(): Boolean = prefs.getBoolean(KEY_AVATAR, true)
    fun setShowAssistantAvatar(value: Boolean) = prefs.edit { putBoolean(KEY_AVATAR, value) }
    fun assistantAvatarType(): String = prefs.getString(KEY_ASSISTANT_AVATAR_TYPE, AVATAR_TYPE_ORB)
        .orEmpty().takeIf { it in SUPPORTED_AVATAR_TYPES } ?: AVATAR_TYPE_ORB
    fun setAssistantAvatarType(value: String) {
        if (value in SUPPORTED_AVATAR_TYPES) prefs.edit { putString(KEY_ASSISTANT_AVATAR_TYPE, value) }
    }
    fun assistantAvatarImageUri(): String? = prefs.getString(KEY_ASSISTANT_AVATAR_IMAGE_URI, null)
    fun setAssistantAvatarImageUri(value: String?) {
        prefs.edit { if (value == null) remove(KEY_ASSISTANT_AVATAR_IMAGE_URI) else putString(KEY_ASSISTANT_AVATAR_IMAGE_URI, value) }
    }
    fun codeWordWrap(): Boolean = prefs.getBoolean(KEY_WORD_WRAP, true)
    fun setCodeWordWrap(value: Boolean) = prefs.edit { putBoolean(KEY_WORD_WRAP, value) }
    fun collapseCodeBlocks(): Boolean = prefs.getBoolean(KEY_COLLAPSE_CODE, false)
    fun setCollapseCodeBlocks(value: Boolean) = prefs.edit { putBoolean(KEY_COLLAPSE_CODE, value) }
    fun showCodeLineNumbers(): Boolean = prefs.getBoolean(KEY_LINE_NUMBERS, true)
    fun setShowCodeLineNumbers(value: Boolean) = prefs.edit { putBoolean(KEY_LINE_NUMBERS, value) }

    companion object {
        private const val PREFS_NAME = "interface_settings"
        private const val KEY_AVATAR = "show_assistant_avatar"
        private const val KEY_ASSISTANT_AVATAR_TYPE = "assistant_avatar_type"
        private const val KEY_ASSISTANT_AVATAR_IMAGE_URI = "assistant_avatar_image_uri"
        const val AVATAR_TYPE_ORB = "orb"
        const val AVATAR_TYPE_FEMALE_1 = "female_1"
        private val SUPPORTED_AVATAR_TYPES = setOf(AVATAR_TYPE_ORB, AVATAR_TYPE_FEMALE_1)
        private const val KEY_WORD_WRAP = "code_word_wrap"
        private const val KEY_COLLAPSE_CODE = "collapse_code_blocks"
        private const val KEY_LINE_NUMBERS = "show_code_line_numbers"
    }
}

/** Device-local switch for the Koog long-term memory system. */
class LongTermMemorySettingsStorage(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, true)

    fun setEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, enabled) }
    }

    private companion object {
        const val PREFS_NAME = "long_term_memory"
        const val KEY_ENABLED = "enabled"
    }
}

/** Network identity preferences for browser-style extractor requests. */
class NetworkSettingsStorage(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getCustomUserAgent(): String = prefs.getString(KEY_USER_AGENT, "").orEmpty()
    fun setCustomUserAgent(value: String) {
        prefs.edit { putString(KEY_USER_AGENT, value.trim()) }
    }

    private companion object {
        const val PREFS_NAME = "network_settings"
        const val KEY_USER_AGENT = "custom_user_agent"
    }
}

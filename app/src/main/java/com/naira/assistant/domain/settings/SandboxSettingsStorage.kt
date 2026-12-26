package com.naira.assistant.domain.settings

import android.content.Context
import androidx.core.content.edit

/**
 * Device-local settings for the on-device Linux terminal (PRoot sandbox).
 *
 * Mirrors the switches Agora exposes for its Local Sandbox: a master enable, the
 * package-source mirror, and optional shared-storage binding. Shell commands are
 * confirmation-gated by the tool layer, so no credential storage lives here.
 */
class SandboxSettingsStorage(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isSandboxEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun setSandboxEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, enabled) }
    }

    fun getMirrorId(): String = prefs.getString(KEY_MIRROR, DEFAULT_MIRROR_ID) ?: DEFAULT_MIRROR_ID

    fun setMirrorId(id: String) {
        prefs.edit { putString(KEY_MIRROR, id.trim()) }
    }

    fun isSharedStorageEnabled(): Boolean = prefs.getBoolean(KEY_SHARED_STORAGE, false)

    fun setSharedStorageEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SHARED_STORAGE, enabled) }
    }

    private companion object {
        const val PREFS_NAME = "sandbox_settings"
        const val KEY_ENABLED = "sandbox_enabled"
        const val KEY_MIRROR = "sandbox_mirror"
        const val KEY_SHARED_STORAGE = "sandbox_shared_storage"
        const val DEFAULT_MIRROR_ID = "official"
    }
}

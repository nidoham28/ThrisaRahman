package com.naira.assistant.presentation.terminal.settings

import android.content.Context
import com.naira.assistant.core.database.settings.LocalSettingsStore

/**
 * Device-local settings for the on-device Linux terminal (PRoot sandbox).
 *
 * Mirrors the switches Agora exposes for its Local Sandbox: a master enable, the
 * package-source mirror, and sandbox isolation. Shell commands are
 * confirmation-gated by the tool layer, so no credential storage lives here.
 */
class SandboxSettingsStorage(context: Context) {
    private val store = LocalSettingsStore(context.applicationContext, PREFS_NAME)

    fun isSandboxEnabled(): Boolean = store.getBoolean(KEY_ENABLED, false)

    fun setSandboxEnabled(enabled: Boolean) {
        store.putBoolean(KEY_ENABLED, enabled)
    }

    fun getMirrorId(): String = store.getString(KEY_MIRROR, DEFAULT_MIRROR_ID) ?: DEFAULT_MIRROR_ID

    fun setMirrorId(id: String) {
        store.putString(KEY_MIRROR, id.trim())
    }

    /**
     * Whether the terminal is confined to its sandbox. On by default: with it on, nothing outside
     * the Linux environment and /home/naira is reachable. With it off, the device's shared storage
     * is mounted at /mnt/shared as soon as Android has granted the storage permission; until then
     * the terminal stays confined.
     */
    fun isSandboxIsolated(): Boolean = store.getBoolean(KEY_ISOLATED, true)

    fun setSandboxIsolated(isolated: Boolean) {
        store.putBoolean(KEY_ISOLATED, isolated)
    }

    private companion object {
        const val PREFS_NAME = "sandbox_settings"
        const val KEY_ENABLED = "sandbox_enabled"
        const val KEY_MIRROR = "sandbox_mirror"
        const val KEY_ISOLATED = "sandbox_isolated"
        const val DEFAULT_MIRROR_ID = "official"
    }
}

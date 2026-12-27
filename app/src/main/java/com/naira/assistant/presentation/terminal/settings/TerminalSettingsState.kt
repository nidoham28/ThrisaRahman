package com.naira.assistant.presentation.terminal.settings

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Observable state of the two Settings → Terminal switches, backed by device-local settings. */
@Stable
internal class TerminalSettingsState(private val storage: SandboxSettingsStorage) {
    var terminalEnabled by mutableStateOf(storage.isSandboxEnabled())
        private set
    var sandboxIsolated by mutableStateOf(storage.isSandboxIsolated())
        private set

    fun saveTerminalEnabled(enabled: Boolean) {
        storage.setSandboxEnabled(enabled)
        terminalEnabled = storage.isSandboxEnabled()
    }

    fun saveSandboxIsolated(isolated: Boolean) {
        storage.setSandboxIsolated(isolated)
        sandboxIsolated = storage.isSandboxIsolated()
    }
}

package com.naira.assistant.terminal.tool

import com.naira.assistant.terminal.sandbox.SandboxManager
import com.naira.assistant.terminal.sandbox.SandboxSharedStorageAccess
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The `shell_list` envelope: what is installed, what it is, and what is reachable. */
internal object TerminalShellList {

    fun envelope(manager: SandboxManager?): String {
        val available = manager?.isAvailableSync() == true
        val description = manager?.distribution?.value
            ?.let { "${it.displayName} ${it.versionLabel} on-device" }
            ?: "Linux on-device"
        val sharedStorage = manager?.sharedStoragePath()
        return buildJsonObject {
            put("type", "shell_list")
            put(
                "devices",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("name", TerminalCallBudget.SERVER_NAME)
                            put("description", description)
                            put("type", "local")
                            put("installed", available)
                        },
                    )
                },
            )
            // Where this terminal can reach. A shell cannot tell an unreachable mount from an empty
            // folder, so the model reads it here instead of guessing.
            put("access", if (sharedStorage == null) "sandbox" else "full")
            if (sharedStorage != null) {
                put("shared_storage", sharedStorage)
            } else if (available) {
                put("note", "Only the sandbox is reachable. ${SandboxSharedStorageAccess.SHARED_STORAGE_REMEDY}")
            }
            // The one action that works before setup, so it also tells the model what to do next.
            if (manager == null) {
                put("setup", "No terminal can run on this device. ${TerminalSetupGuidance.UNSUPPORTED_DEVICE}")
            } else if (!available) {
                put(
                    "setup",
                    "installed is false: no Linux environment is installed, so every other action " +
                        "fails. Tell the user to install one at $TERMINAL_SETUP_PATH " +
                        "(Alpine is the smallest download), then run shell_list again.",
                )
            }
        }.toString()
    }
}

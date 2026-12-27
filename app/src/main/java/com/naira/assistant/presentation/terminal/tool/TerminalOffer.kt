package com.naira.assistant.presentation.terminal.tool

import android.content.Context
import com.naira.assistant.sandbox.SandboxNativeBinaries
import com.naira.assistant.presentation.terminal.settings.SandboxSettingsStorage

/** Why the terminal tools are or are not offered to the model on this device. */
enum class TerminalAvailability {
    /** Switched on in Settings → Terminal, on a device that can run the bundled PRoot binaries. */
    AVAILABLE,

    /** Switched off in Settings → Terminal; the tools are hidden so the model never chases them. */
    DISABLED,

    /** The device cannot run the bundled arm64-v8a PRoot binaries. */
    UNSUPPORTED_DEVICE,
}

/**
 * The single source for whether the terminal tools are offered this turn, and what to say when
 * they are not. The model receives the guidance before a turn that asks for the terminal and in
 * the result of a terminal call that reaches the dispatcher anyway.
 */
object TerminalOffer {

    /** A device that cannot run the bundled PRoot binaries never sees the tools, however the Local Terminal switch is set. */
    fun availability(context: Context): TerminalAvailability {
        val appContext = context.applicationContext
        if (!SandboxNativeBinaries.arePresent(appContext)) return TerminalAvailability.UNSUPPORTED_DEVICE
        return if (SandboxSettingsStorage(appContext).isSandboxEnabled()) {
            TerminalAvailability.AVAILABLE
        } else {
            TerminalAvailability.DISABLED
        }
    }

    /** What a user who asks for the terminal needs to hear while it is not offered, or null when it is. */
    fun unavailableGuidance(context: Context): String? = when (availability(context)) {
        TerminalAvailability.AVAILABLE -> null
        TerminalAvailability.DISABLED -> "It is switched off. To use it: Settings → Terminal → turn on Local " +
            "Terminal, then $TERMINAL_SETUP_PATH to download a Linux environment. Nothing was run."
        TerminalAvailability.UNSUPPORTED_DEVICE -> "This device cannot run it; its Linux binaries need an " +
            "arm64-v8a device. Nothing was run."
    }

    /** [unavailableGuidance] keyed by every terminal tool name; empty when the terminal is offered. */
    fun guidanceByTool(context: Context): Map<String, String> =
        unavailableGuidance(context)
            ?.let { guidance ->
                TerminalAction.entries.associate { action -> action.wireName to guidance }
            }
            .orEmpty()
}

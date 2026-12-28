package com.naira.assistant.core.tools.memory

import android.content.Context
import com.naira.assistant.domain.settings.LongTermMemorySettingsStorage

/**
 * Whether the Markdown memory library is exposed to the model on this device.
 *
 * One switch (Settings → Permissions → Remember conversations) controls both the `memory_*`
 * tools and whether the memory catalog is added to the system prompt. Turning it off hides the
 * tools and empties the catalog together, so the model is never told about a memory file it
 * cannot read.
 */
object MemoryOffer {

    /** True when the user has enabled the memory library. */
    fun isEnabled(context: Context): Boolean =
        LongTermMemorySettingsStorage(context.applicationContext).isEnabled()

    /** What the model should tell a user who asks about memory while the library is switched off. */
    fun unavailableGuidance(context: Context): String? =
        if (isEnabled(context)) {
            null
        } else {
            "Memory is switched off. To use it: Settings → Permissions → turn on Remember conversations. " +
                "Nothing was read or changed."
        }

    /** [unavailableGuidance] keyed by every memory tool name; empty when memory is enabled. */
    fun guidanceByTool(context: Context): Map<String, String> =
        unavailableGuidance(context)
            ?.let { guidance -> MemoryTools.ALL_TOOL_NAMES.associateWith { guidance } }
            .orEmpty()
}

package com.naira.assistant.core.tools.skill

import android.content.Context
import com.naira.assistant.domain.settings.SkillSettingsStorage

/**
 * Whether the Markdown skill library is exposed to the model on this device.
 *
 * One switch in the Skills drawer screen controls both the `skill_*` tools and whether the compact
 * catalog is added to the system prompt. Turning it off hides the tools and empties the catalog
 * together, so the model is never told about a skill it cannot read.
 */
object SkillOffer {

    /** True when the user has enabled the skill library. */
    fun isEnabled(context: Context): Boolean =
        SkillSettingsStorage(context.applicationContext).isEnabled()

    /** What the model should tell a user who asks for a skill while the library is switched off. */
    fun unavailableGuidance(context: Context): String? =
        if (isEnabled(context)) {
            null
        } else {
            "Skills are switched off. To use them: open Skills from the menu and turn on Skill access. " +
                "Nothing was read or changed."
        }

    /** [unavailableGuidance] keyed by every skill tool name; empty when skills are enabled. */
    fun guidanceByTool(context: Context): Map<String, String> =
        unavailableGuidance(context)
            ?.let { guidance -> SkillTools.ALL_TOOL_NAMES.associateWith { guidance } }
            .orEmpty()
}

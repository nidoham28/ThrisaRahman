package com.naira.assistant.presentation.skills

import android.content.Context
import com.naira.assistant.presentation.settings.component.TrailingChevron
import com.naira.assistant.presentation.settings.component.TrailingSwitch
import com.naira.assistant.presentation.settings.model.SettingsNode
import com.naira.assistant.presentation.settings.page.CategoryNameUi
import com.naira.assistant.presentation.settings.page.SettingsPageContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension

/**
 * Settings category for the Markdown skill library.
 *
 * The switch exposes or hides the five `skill_*` tools and the compact skill catalog together,
 * mirroring Agora's "Allow skill access" setting. Opening the row reaches the full skill manager.
 */
internal object SkillsSettingsPage : CategoryNameUi() {
    override fun build(context: SettingsPageContext): SettingsNode.Category = with(context) {
        SettingsNode.Category(
            id = "skills",
            title = "Skills",
            subtitle = "Saved Markdown skill files the assistant can read on demand.",
            icon = Icons.Outlined.Extension,
            children = listOf(
                SettingsNode.Item(
                    id = "skills-access",
                    title = "Skill access",
                    subtitle = if (state.skillAccessEnabled) {
                        "On: the model sees the skill catalog and can read saved skill files"
                    } else {
                        "Off: skill tools and the skill catalog are hidden from the model"
                    },
                    icon = Icons.Outlined.Extension,
                    onClick = { onToggleSkills(!state.skillAccessEnabled) },
                    trailing = {
                        TrailingSwitch(
                            label = "Skill access",
                            checked = state.skillAccessEnabled,
                            onCheckedChange = onToggleSkills,
                        )
                    },
                ),
                SettingsNode.Item(
                    id = "skills-manage",
                    title = "Manage Skills",
                    subtitle = "Create, import, edit, or delete saved Markdown skill files",
                    icon = Icons.Outlined.Extension,
                    onClick = onOpenSkills,
                    trailing = { TrailingChevron() },
                ),
            ),
        )
    }
}

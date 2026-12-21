@file:Suppress("SpellCheckingInspection")

package com.naira.assistant.presentation.settings.page.category

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import com.naira.assistant.presentation.settings.model.SettingsNode
import com.naira.assistant.presentation.settings.page.CategoryNameUi
import com.naira.assistant.presentation.settings.page.SettingsPageContext

internal object AssistantSettingsPage : CategoryNameUi() {
    override fun build(context: SettingsPageContext): SettingsNode.Category = SettingsNode.Category(
        id = "assistant",
        title = "Assistant",
        subtitle = "Customize your assistant's background and behavior.",
        icon = Icons.Outlined.AutoAwesome,
        children = emptyList(),
    )
}

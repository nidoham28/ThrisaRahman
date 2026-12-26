package com.naira.assistant.presentation.settings.page.category

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.presentation.settings.component.TrailingChevron
import com.naira.assistant.presentation.settings.component.TrailingSwitch
import com.naira.assistant.presentation.settings.model.SettingsNode
import com.naira.assistant.presentation.settings.page.CategoryNameUi
import com.naira.assistant.presentation.settings.page.SettingsPageContext

/** Settings category for the on-device PRoot terminal (ported from Agora's Local Sandbox). */
internal object TerminalSettingsPage : CategoryNameUi() {
    override fun build(context: SettingsPageContext): SettingsNode.Category = with(context) {
        SettingsNode.Category(
            id = "terminal",
            title = "Terminal",
            subtitle = "On-device Linux terminal (PRoot) for shell and file tools.",
            icon = Icons.Outlined.Terminal,
            accent = Aqua,
            children = listOf(
                SettingsNode.Item(
                    id = "terminal-enabled",
                    title = "Local Terminal",
                    subtitle = if (state.terminalEnabled)
                        "Enabled: the assistant can run shell commands in the sandbox"
                    else "Disabled: terminal_management is hidden from the assistant",
                    icon = Icons.Outlined.Terminal,
                    onClick = { onToggleTerminal(!state.terminalEnabled) },
                    trailing = {
                        TrailingSwitch(
                            label = "Local Terminal",
                            checked = state.terminalEnabled,
                            onCheckedChange = onToggleTerminal,
                        )
                    },
                ),
                SettingsNode.Item(
                    id = "terminal-manage",
                    title = "Manage Terminal",
                    subtitle = "Choose Alpine, Debian, or Ubuntu; install packages; reset the environment",
                    icon = Icons.Outlined.Tune,
                    onClick = onOpenTerminal,
                    trailing = { TrailingChevron() },
                ),
            ),
        )
    }
}

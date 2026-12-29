@file:Suppress("SpellCheckingInspection")

package com.naira.assistant.presentation.settings.page.category

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Info
import com.naira.assistant.presentation.settings.model.SettingsNode
import com.naira.assistant.presentation.settings.page.CategoryNameUi
import com.naira.assistant.presentation.settings.page.SettingsPageContext

/**
 * Settings category for explicit Supabase backup and restore.
 *
 * Settings are always stored locally in SQLite. Nothing is sent to Supabase
 * unless the user taps "Back up settings", and "Restore settings" replaces
 * the local settings with the account's latest backup.
 */
internal object BackupSettingsPage : CategoryNameUi() {
    override fun build(context: SettingsPageContext): SettingsNode.Category = with(context) {
        SettingsNode.Category(
            id = "backup",
            title = "Backup & Restore",
            subtitle = "Back up settings to Supabase or restore them on this device.",
            icon = Icons.Outlined.CloudUpload,
            children = listOf(
                SettingsNode.Item(
                    id = "backup-settings",
                    title = "Back up settings",
                    subtitle = if (state.backupBusy) {
                        "Backing up…"
                    } else {
                        "Upload the settings stored on this device to your account"
                    },
                    icon = Icons.Outlined.CloudUpload,
                    enabled = !state.backupBusy,
                    onClick = context.onBackupSettings,
                ),
                SettingsNode.Item(
                    id = "restore-settings",
                    title = "Restore settings",
                    subtitle = if (state.backupBusy) {
                        "Restoring…"
                    } else {
                        "Replace this device's settings with the latest backup"
                    },
                    icon = Icons.Outlined.CloudDownload,
                    enabled = !state.backupBusy,
                    onClick = context.onRestoreSettings,
                ),
                SettingsNode.Item(
                    id = "backup-info",
                    title = "How it works",
                    subtitle = "Settings stay on this device. Backups are uploaded only when you tap Back up, and include saved provider keys.",
                    icon = Icons.Outlined.Info,
                ),
            ),
        )
    }
}

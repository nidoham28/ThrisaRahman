package com.naira.assistant.presentation.terminal.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.naira.assistant.core.theme.Danger

/** Confirmation for removing one package. */
@Composable
internal fun TerminalRemovePackageDialog(
    name: String,
    canManage: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove $name?") },
        text = { Text("This removes the package from the terminal environment.") },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = canManage) { Text("Remove", color = Danger) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/** Confirmation for deleting the installed Linux environment. */
@Composable
internal fun TerminalResetDialog(
    canReset: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reset environment?") },
        text = { Text("This deletes the selected Linux system and its installed packages. It cannot be undone.") },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = canReset) { Text("Reset", color = Danger) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

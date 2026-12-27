package com.naira.assistant.presentation.terminal.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.theme.Danger
import com.naira.assistant.core.theme.TextSoft

/** The reset-environment card at the bottom of the terminal screen. */
@Composable
internal fun TerminalResetCard(
    canReset: Boolean,
    onRequestReset: () -> Unit,
) {
    TerminalCard {
        Text("Reset environment", color = Danger, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            "Deletes the selected Linux system and its packages. Shared home files stay.",
            color = TextSoft,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { if (canReset) onRequestReset() }, enabled = canReset) {
            Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = Danger)
            Spacer(Modifier.width(6.dp))
            Text("Reset environment", color = Danger)
        }
    }
}

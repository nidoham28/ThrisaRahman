package com.naira.assistant.presentation.terminal.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.Night
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft

/** The package search field and the environment's quick-install chips. */
@Composable
internal fun TerminalInstallPackageCard(
    installPkg: String,
    onInstallPkgChange: (String) -> Unit,
    isBusy: Boolean,
    canManage: Boolean,
    quickPackages: List<String>,
    installedPackages: Set<String> = emptySet(),
    onInstall: () -> Unit,
    onQuickInstall: (String) -> Unit,
) {
    TerminalCard {
        Text("Install package", color = TextHigh, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = installPkg,
                onValueChange = onInstallPkgChange,
                placeholder = { Text("e.g. python3, nodejs, git") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canManage && installPkg.isNotBlank()) onInstall() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onInstall,
                enabled = canManage && installPkg.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Aqua, contentColor = Night),
                shape = RoundedCornerShape(12.dp),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Night,
                    )
                } else {
                    Text("Install")
                }
            }
        }
        val suggestions = quickPackages.filterNot { it in installedPackages }
        if (suggestions.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Quick install", color = TextSoft, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                suggestions.forEach { pkg ->
                    FilterChip(
                        selected = false,
                        enabled = canManage,
                        onClick = { onQuickInstall(pkg) },
                        label = { Text(pkg, fontSize = 11.sp) },
                    )
                }
            }
        }
    }
}

package com.naira.assistant.presentation.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.Danger
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.sandbox.SandboxManager

/** The installed package list with search, expandable details and a remove button per package. */
@Composable
internal fun TerminalInstalledPackagesCard(
    packages: List<SandboxManager.PackageInfo>,
    canManage: Boolean,
    onRequestRemove: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf<String?>(null) }
    val filtered = remember(packages, query) {
        val needle = query.trim()
        if (needle.isEmpty()) packages
        else packages.filter {
            it.name.contains(needle, ignoreCase = true) || it.description.contains(needle, ignoreCase = true)
        }
    }
    TerminalCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = Aqua, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "Installed packages (${packages.size})",
                color = TextHigh,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
            )
        }
        Spacer(Modifier.height(8.dp))
        if (packages.isNotEmpty()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Filter packages") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
        if (packages.isEmpty()) {
            Text("No packages found.", color = TextSoft, fontSize = 12.sp)
        } else if (filtered.isEmpty()) {
            Text("No packages match \"${query.trim()}\".", color = TextSoft, fontSize = 12.sp)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(240.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(filtered, key = { it.name }) { pkg ->
                    InstalledPackageRow(
                        pkg = pkg,
                        canManage = canManage,
                        expanded = expanded == pkg.name,
                        onToggleExpanded = { expanded = if (expanded == pkg.name) null else pkg.name },
                        onRequestRemove = onRequestRemove,
                    )
                }
            }
        }
    }
}

@Composable
private fun InstalledPackageRow(
    pkg: SandboxManager.PackageInfo,
    canManage: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onRequestRemove: (String) -> Unit,
) {
    val hasDetails = pkg.description.isNotBlank() || pkg.sizeBytes > 0L
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0D1622))
            .clickable(enabled = hasDetails, onClick = onToggleExpanded)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(pkg.name, color = TextHigh, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                if (pkg.version.isNotBlank()) {
                    Text(pkg.version, color = TextSoft, fontSize = 11.sp)
                }
            }
            IconButton(
                onClick = { onRequestRemove(pkg.name) },
                enabled = canManage,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    Icons.Outlined.DeleteForever,
                    contentDescription = "Remove ${pkg.name}",
                    tint = Danger,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (expanded && hasDetails) {
            Spacer(Modifier.height(4.dp))
            if (pkg.sizeBytes > 0L) {
                Text(
                    "Size: ${formatByteCount(pkg.sizeBytes)}",
                    color = TextSoft,
                    fontSize = 11.sp,
                )
            }
            if (pkg.description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    pkg.description.trim().lineSequence().take(4).joinToString(" ").take(300),
                    color = TextSoft,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

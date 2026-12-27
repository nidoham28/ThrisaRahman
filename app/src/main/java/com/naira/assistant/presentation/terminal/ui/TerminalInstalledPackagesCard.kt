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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.Danger
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.sandbox.SandboxManager

/** The installed package list with a remove button per package. */
@Composable
internal fun TerminalInstalledPackagesCard(
    packages: List<SandboxManager.PackageInfo>,
    canManage: Boolean,
    onRequestRemove: (String) -> Unit,
) {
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
        if (packages.isEmpty()) {
            Text("No packages found.", color = TextSoft, fontSize = 12.sp)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(240.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(packages, key = { it.name }) { pkg ->
                    InstalledPackageRow(pkg, canManage, onRequestRemove)
                }
            }
        }
    }
}

@Composable
private fun InstalledPackageRow(
    pkg: SandboxManager.PackageInfo,
    canManage: Boolean,
    onRequestRemove: (String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0D1622))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
}

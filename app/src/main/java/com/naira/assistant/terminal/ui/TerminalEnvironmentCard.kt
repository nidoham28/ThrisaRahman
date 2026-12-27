package com.naira.assistant.terminal.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.Night
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.terminal.sandbox.RootfsInstallPhase
import com.naira.assistant.terminal.sandbox.SandboxDistribution
import com.naira.assistant.terminal.sandbox.SandboxMirror

/**
 * The top card: the installed environment with upgrade and refresh, or the distribution chooser
 * and install button when nothing is installed yet; always the package mirror chooser.
 */
@Composable
internal fun TerminalEnvironmentCard(
    distribution: SandboxDistribution,
    available: Boolean,
    diskUsageMb: Long,
    packageCount: Int,
    canManage: Boolean,
    installing: Boolean,
    phase: RootfsInstallPhase?,
    progress: Float?,
    mirror: SandboxMirror,
    selecting: Boolean,
    onUpgrade: () -> Unit,
    onRefresh: () -> Unit,
    onSelectDistribution: (SandboxDistribution) -> Unit,
    onInstall: () -> Unit,
    onChooseMirror: (SandboxMirror) -> Unit,
) {
    TerminalCard {
        if (available) {
            InstalledEnvironment(distribution, diskUsageMb, packageCount, canManage, onUpgrade, onRefresh)
        } else {
            EnvironmentChooser(
                distribution, canManage, installing, phase, progress, selecting,
                onSelectDistribution, onInstall,
            )
        }
        Spacer(Modifier.height(12.dp))
        MirrorChooser(mirror, canManage, onChooseMirror)
    }
}

@Composable
private fun InstalledEnvironment(
    distribution: SandboxDistribution,
    diskUsageMb: Long,
    packageCount: Int,
    canManage: Boolean,
    onUpgrade: () -> Unit,
    onRefresh: () -> Unit,
) {
    Text(
        "${distribution.displayName} ${distribution.versionLabel}",
        color = TextHigh,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        if (diskUsageMb < 1024) "$diskUsageMb MB used" else "${diskUsageMb / 1024f} GB used",
        color = TextSoft,
        fontSize = 12.sp,
    )
    Text("$packageCount installed packages", color = TextSoft, fontSize = 12.sp)
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { if (canManage) onUpgrade() },
            enabled = canManage,
            colors = ButtonDefaults.buttonColors(containerColor = Aqua, contentColor = Night),
            shape = RoundedCornerShape(12.dp),
        ) { Text("Upgrade packages") }
        TextButton(onClick = onRefresh, enabled = canManage) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, tint = Aqua)
            Spacer(Modifier.width(4.dp))
            Text("Refresh", color = Aqua)
        }
    }
}

@Composable
private fun EnvironmentChooser(
    distribution: SandboxDistribution,
    canManage: Boolean,
    installing: Boolean,
    phase: RootfsInstallPhase?,
    progress: Float?,
    selecting: Boolean,
    onSelectDistribution: (SandboxDistribution) -> Unit,
    onInstall: () -> Unit,
) {
    Text("Choose a Linux environment", color = TextHigh, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SandboxDistribution.entries.forEach { item ->
            FilterChip(
                selected = item == distribution,
                enabled = canManage,
                onClick = {
                    if (selecting) return@FilterChip
                    onSelectDistribution(item)
                },
                label = { Text(item.displayName, color = TextHigh) },
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(
        "Download about ${distribution.displayName} ${distribution.versionLabel}. " +
            "Installing needs a network connection.",
        color = TextSoft,
        fontSize = 12.sp,
    )
    Spacer(Modifier.height(10.dp))
    if (installing) {
        phase?.let { Text(phaseLabel(it), color = Aqua, fontSize = 12.sp) }
        Spacer(Modifier.height(6.dp))
        if (progress != null) {
            LinearProgressIndicator(progress = { progress }, color = Aqua, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(color = Aqua, modifier = Modifier.fillMaxWidth())
        }
    } else {
        Button(
            onClick = onInstall,
            enabled = canManage,
            colors = ButtonDefaults.buttonColors(containerColor = Aqua, contentColor = Night),
            shape = RoundedCornerShape(12.dp),
        ) { Text("Install ${distribution.displayName}") }
    }
}

@Composable
private fun MirrorChooser(
    mirror: SandboxMirror,
    canManage: Boolean,
    onChooseMirror: (SandboxMirror) -> Unit,
) {
    Text("Package mirror", color = TextSoft, fontSize = 12.sp)
    Spacer(Modifier.height(6.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SandboxMirror.entries.forEach { item ->
            FilterChip(
                selected = item == mirror,
                enabled = canManage,
                onClick = { onChooseMirror(item) },
                label = { Text(item.id.replaceFirstChar { it.uppercase() }, color = TextHigh) },
            )
        }
    }
}

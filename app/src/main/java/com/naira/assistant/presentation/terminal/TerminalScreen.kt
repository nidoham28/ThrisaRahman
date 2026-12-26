package com.naira.assistant.presentation.terminal

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naira.assistant.core.sandbox.RootfsInstallPhase
import com.naira.assistant.core.sandbox.SandboxDistribution
import com.naira.assistant.core.sandbox.SandboxManager
import com.naira.assistant.core.sandbox.SandboxMirror
import com.naira.assistant.core.sandbox.SandboxRuntime
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.Danger
import com.naira.assistant.core.theme.Night
import com.naira.assistant.core.theme.SheetSurface
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.domain.settings.SandboxSettingsStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Management screen for the on-device PRoot terminal (ported from Agora's Local Sandbox page).
 *
 * Lets the user pick Alpine/Debian/Ubuntu, install the rootfs, choose a package mirror, install,
 * upgrade, or remove packages, view install output, and reset the environment.
 */
@Composable
fun TerminalScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val manager = remember(appContext) { SandboxRuntime.manager(appContext) }
    val settings = remember(appContext) { SandboxSettingsStorage(appContext) }

    val distribution by manager.distribution.collectAsStateWithLifecycle()
    val terminalOutput by manager.terminalOutput.collectAsStateWithLifecycle()
    val isBusy by manager.isBusy.collectAsStateWithLifecycle()
    val installing by manager.isInstallingRootfs.collectAsStateWithLifecycle()
    val progress by manager.downloadProgress.collectAsStateWithLifecycle()
    val phase by manager.rootfsPhase.collectAsStateWithLifecycle()
    val packages by manager.packageList.collectAsStateWithLifecycle()

    var available by remember { mutableStateOf(manager.isAvailableSync()) }
    var selecting by remember { mutableStateOf(false) }
    var installRequests by remember { mutableIntStateOf(0) }
    var installPkg by remember { mutableStateOf("") }
    var lastInstallResult by remember { mutableStateOf<Boolean?>(null) }
    var deleteConfirm by remember { mutableStateOf<String?>(null) }
    var resetConfirm by remember { mutableStateOf(false) }
    var mirror by remember { mutableStateOf(SandboxMirror.fromId(settings.getMirrorId())) }
    var diskUsageMb by remember { mutableLongStateOf(0L) }

    val canManage = !isBusy && !installing && !selecting
    val canReset = !selecting
    val showTerminalOutput = terminalOutput.isNotBlank()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!isBusy) installRequests++
    }

    LaunchedEffect(distribution, installRequests, isBusy) {
        if (isBusy) return@LaunchedEffect
        try {
            manager.isInstallingRootfs.first { !it }
            available = manager.isAvailable()
            if (available) manager.refreshPackageList()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The dashboard keeps its last snapshot when a probe fails.
        }
    }

    LaunchedEffect(distribution, packages.size, available, isBusy) {
        if (!isBusy) {
            diskUsageMb = runCatching { manager.getDiskUsageMB() }.getOrDefault(0L)
        }
    }

    fun chooseMirror(selected: SandboxMirror) {
        if (!canManage || selected == mirror) return
        mirror = selected
        settings.setMirrorId(selected.id)
        if (available) {
            scope.launch { manager.applyMirror(selected) }
        }
    }

    fun installPackage(name: String) {
        if (!canManage || name.isBlank()) return
        lastInstallResult = null
        manager.installPackage(name.trim())
    }

    // Surface install/remove/upgrade/reset outcomes that the manager publishes from its own scope.
    LaunchedEffect(manager) {
        manager.snackbarMessage.collect { message ->
            Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(Night)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = TextHigh,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text("Terminal", color = TextHigh, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        }

        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card {
                if (available) {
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
                    Text("${packages.size} installed packages", color = TextSoft, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { if (canManage) manager.upgradePackages() },
                            enabled = canManage,
                            colors = ButtonDefaults.buttonColors(containerColor = Aqua, contentColor = Night),
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("Upgrade packages") }
                        TextButton(onClick = { installRequests++ }, enabled = canManage) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, tint = Aqua)
                            Spacer(Modifier.width(4.dp))
                            Text("Refresh", color = Aqua)
                        }
                    }
                } else {
                    Text(
                        "Choose a Linux environment",
                        color = TextHigh,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SandboxDistribution.entries.forEach { item ->
                            FilterChip(
                                selected = item == distribution,
                                enabled = canManage,
                                onClick = {
                                    if (selecting) return@FilterChip
                                    selecting = true
                                    scope.launch {
                                        try {
                                            if (!manager.selectDistribution(item)) {
                                                Toast.makeText(
                                                    appContext,
                                                    manager.lastError?.takeIf(String::isNotBlank)
                                                        ?: "Could not switch distribution.",
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            } else {
                                                lastInstallResult = null
                                                resetConfirm = false
                                            }
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (error: Exception) {
                                            Toast.makeText(
                                                appContext,
                                                error.message ?: "Could not switch distribution.",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        } finally {
                                            selecting = false
                                        }
                                    }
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
                        val downloadProgress = progress
                        if (downloadProgress != null) {
                            LinearProgressIndicator(
                                progress = { downloadProgress },
                                color = Aqua,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(color = Aqua, modifier = Modifier.fillMaxWidth())
                        }
                    } else {
                        Button(
                            onClick = {
                                lastInstallResult = null
                                manager.installRootfs()
                                installRequests++
                            },
                            enabled = canManage,
                            colors = ButtonDefaults.buttonColors(containerColor = Aqua, contentColor = Night),
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("Install ${distribution.displayName}") }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Package mirror", color = TextSoft, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SandboxMirror.entries.forEach { item ->
                        FilterChip(
                            selected = item == mirror,
                            enabled = canManage,
                            onClick = { chooseMirror(item) },
                            label = {
                                Text(
                                    item.id.replaceFirstChar { it.uppercase() },
                                    color = TextHigh,
                                )
                            },
                        )
                    }
                }
            }

            if (available) {
                Card {
                    Text("Install package", color = TextHigh, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = installPkg,
                            onValueChange = {
                                installPkg = it
                                lastInstallResult = null
                            },
                            placeholder = { Text("e.g. python3, nodejs, git") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val requested = installPkg.trim()
                                if (requested.isEmpty()) return@Button
                                lastInstallResult = null
                                installPkg = ""
                                manager.installPackage(requested)
                            },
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
                    Spacer(Modifier.height(10.dp))
                    Text("Quick install", color = TextSoft, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        distribution.quickPackages.forEach { pkg ->
                            FilterChip(
                                selected = false,
                                enabled = canManage,
                                onClick = { installPackage(pkg) },
                                label = { Text(pkg, fontSize = 11.sp) },
                            )
                        }
                    }
                }
            }

            if (showTerminalOutput) {
                Card {
                    Text("Output", color = TextHigh, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0A0F18),
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                    ) {
                        Text(
                            text = terminalOutput,
                            color = TextHigh,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp),
                        )
                    }
                }
            }

            if (available) {
                Card {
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
                                        onClick = { deleteConfirm = pkg.name },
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
                        }
                    }
                }
            }

            Card {
                Text("Reset environment", color = Danger, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Deletes the selected Linux system and its packages. Shared home files stay.",
                    color = TextSoft,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { if (canReset) resetConfirm = true }, enabled = canReset) {
                    Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = Danger)
                    Spacer(Modifier.width(6.dp))
                    Text("Reset environment", color = Danger)
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }

    deleteConfirm?.let { name ->
        AlertDialog(
            onDismissRequest = { deleteConfirm = null },
            title = { Text("Remove $name?") },
            text = { Text("This removes the package from the terminal environment.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteConfirm = null
                        if (canManage) manager.removePackage(name)
                    },
                    enabled = canManage,
                ) { Text("Remove", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirm = null }) { Text("Cancel") }
            },
        )
    }

    if (resetConfirm) {
        AlertDialog(
            onDismissRequest = { resetConfirm = false },
            title = { Text("Reset environment?") },
            text = { Text("This deletes the selected Linux system and its installed packages. It cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        resetConfirm = false
                        scope.launch {
                            if (manager.reset()) {
                                available = false
                                lastInstallResult = null
                            }
                        }
                    },
                    enabled = canReset,
                ) { Text("Reset", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { resetConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SheetSurface)
            .border(1.dp, CardStroke, RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) { content() }
}

private fun phaseLabel(phase: RootfsInstallPhase): String = when (phase) {
    RootfsInstallPhase.DOWNLOADING -> "Downloading environment…"
    RootfsInstallPhase.VERIFYING -> "Verifying download…"
    RootfsInstallPhase.EXTRACTING -> "Extracting files…"
    RootfsInstallPhase.VALIDATING -> "Preparing environment…"
}

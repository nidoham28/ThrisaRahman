package com.naira.assistant.presentation.terminal.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naira.assistant.core.theme.Night
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.presentation.terminal.settings.SandboxSettingsStorage
import com.naira.assistant.sandbox.RootfsInstallPhase
import com.naira.assistant.sandbox.SandboxDistribution
import com.naira.assistant.sandbox.SandboxManager
import com.naira.assistant.sandbox.SandboxMirror
import com.naira.assistant.sandbox.SandboxRuntime
import com.naira.assistant.sandbox.download.DownloadProgress
import com.naira.assistant.sandbox.files.documents.SandboxRootOpener.openSandboxRoot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Management screen for the on-device PRoot terminal (ported from Agora's Local Sandbox page).
 *
 * Lets the user pick Alpine/Debian/Ubuntu, install the rootfs, choose a package mirror, install,
 * upgrade, or remove packages, view install output and background jobs, and reset the environment.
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
    val packageOperation by manager.packageOperation.collectAsStateWithLifecycle()
    val packages by manager.packageList.collectAsStateWithLifecycle()

    var available by remember { mutableStateOf(manager.isAvailableSync()) }
    var selecting by remember { mutableStateOf(false) }
    var installRequests by remember { mutableIntStateOf(0) }
    var installPkg by remember { mutableStateOf(manager.pendingPkgName) }
    var deleteConfirm by remember { mutableStateOf<String?>(null) }
    var resetConfirm by remember { mutableStateOf(false) }
    var mirror by remember { mutableStateOf(SandboxMirror.fromId(settings.getMirrorId())) }
    var diskUsageMb by remember { mutableLongStateOf(0L) }
    var jobs by remember { mutableStateOf<List<TerminalJobSummary>>(emptyList()) }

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
            jobs = loadJobs(manager)
        }
    }

    // Background jobs keep running after their chat turn, so the screen polls while any is live.
    LaunchedEffect(jobs.any { TerminalJobList.isLive(it.state) }, canManage) {
        if (!canManage || jobs.none { TerminalJobList.isLive(it.state) }) return@LaunchedEffect
        while (true) {
            delay(2_000)
            jobs = loadJobs(manager)
        }
    }

    // Surface install/remove/upgrade/reset outcomes that the manager publishes from its own scope.
    LaunchedEffect(manager) {
        manager.snackbarMessage.collect { message ->
            Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
            if (!isBusy) jobs = loadJobs(manager)
        }
    }

    fun switchDistribution(item: SandboxDistribution) {
        selecting = true
        scope.launch {
            try {
                if (!manager.selectDistribution(item)) {
                    Toast.makeText(
                        appContext,
                        manager.lastError?.takeIf(String::isNotBlank) ?: "Could not switch distribution.",
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    resetConfirm = false
                    jobs = emptyList()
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
    }

    TerminalScreenContent(
        modifier = modifier,
        onBack = onBack,
        distribution = distribution,
        available = available,
        diskUsageMb = diskUsageMb,
        packages = packages,
        terminalOutput = terminalOutput,
        isBusy = isBusy,
        installing = installing,
        phase = phase,
        packageOperation = packageOperation,
        progress = progress,
        mirror = mirror,
        selecting = selecting,
        canManage = canManage,
        canReset = canReset,
        showTerminalOutput = showTerminalOutput,
        installPkg = installPkg,
        deleteConfirm = deleteConfirm,
        resetConfirm = resetConfirm,
        jobs = jobs,
        onInstallPkgChange = {
            installPkg = it
            manager.pendingPkgName = it
        },
        onSelectDistribution = ::switchDistribution,
        onInstall = {
            manager.installRootfs()
            installRequests++
        },
        onRefresh = { installRequests++ },
        onUpgrade = { manager.upgradePackages() },
        onOpenSandboxFiles = { runCatching { context.openSandboxRoot() } },
        onCancel = { manager.cancelOperation() },
        onClearOutput = { manager.clearOutput() },
        onRefreshJobs = { scope.launch { jobs = loadJobs(manager) } },
        onStopJob = { jobId ->
            scope.launch {
                manager.stopJob(jobId)
                jobs = loadJobs(manager)
            }
        },
        onChooseMirror = { selected ->
            if (canManage && selected != mirror) {
                mirror = selected
                settings.setMirrorId(selected.id)
                if (available) scope.launch { manager.applyMirror(selected) }
            }
        },
        onInstallPkg = {
            val requested = installPkg.trim()
            if (canManage && requested.isNotEmpty()) {
                installPkg = ""
                manager.pendingPkgName = ""
                manager.installPackage(requested)
            }
        },
        onQuickInstall = { name ->
            if (canManage && name.isNotBlank()) manager.installPackage(name.trim())
        },
        onRequestRemove = { deleteConfirm = it },
        onDismissRemove = { deleteConfirm = null },
        onConfirmRemove = { name ->
            deleteConfirm = null
            if (canManage) manager.removePackage(name)
        },
        onRequestReset = { resetConfirm = true },
        onDismissReset = { resetConfirm = false },
        onConfirmReset = {
            resetConfirm = false
            scope.launch {
                if (manager.reset()) {
                    available = false
                    jobs = emptyList()
                }
            }
        },
    )
}

private suspend fun loadJobs(manager: SandboxManager): List<TerminalJobSummary> =
    TerminalJobList.parse(manager.listJobs(0, 20))


@Composable
private fun TerminalScreenContent(
    modifier: Modifier,
    onBack: () -> Unit,
    distribution: SandboxDistribution,
    available: Boolean,
    diskUsageMb: Long,
    packages: List<SandboxManager.PackageInfo>,
    terminalOutput: String,
    isBusy: Boolean,
    installing: Boolean,
    phase: RootfsInstallPhase?,
    packageOperation: String?,
    progress: DownloadProgress?,
    mirror: SandboxMirror,
    selecting: Boolean,
    canManage: Boolean,
    canReset: Boolean,
    showTerminalOutput: Boolean,
    installPkg: String,
    deleteConfirm: String?,
    resetConfirm: Boolean,
    jobs: List<TerminalJobSummary>,
    onInstallPkgChange: (String) -> Unit,
    onSelectDistribution: (SandboxDistribution) -> Unit,
    onInstall: () -> Unit,
    onRefresh: () -> Unit,
    onUpgrade: () -> Unit,
    onOpenSandboxFiles: () -> Unit,
    onCancel: () -> Unit,
    onClearOutput: () -> Unit,
    onRefreshJobs: () -> Unit,
    onStopJob: (String) -> Unit,
    onChooseMirror: (SandboxMirror) -> Unit,
    onInstallPkg: () -> Unit,
    onQuickInstall: (String) -> Unit,
    onRequestRemove: (String) -> Unit,
    onDismissRemove: () -> Unit,
    onConfirmRemove: (String) -> Unit,
    onRequestReset: () -> Unit,
    onDismissReset: () -> Unit,
    onConfirmReset: () -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(Night)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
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
            TerminalEnvironmentCard(
                distribution = distribution,
                available = available,
                diskUsageMb = diskUsageMb,
                packageCount = packages.size,
                canManage = canManage,
                installing = installing,
                phase = phase,
                packageOperation = packageOperation,
                progress = progress,
                mirror = mirror,
                selecting = selecting,
                onUpgrade = onUpgrade,
                onRefresh = onRefresh,
                onOpenSandboxFiles = onOpenSandboxFiles,
                onSelectDistribution = onSelectDistribution,
                onInstall = onInstall,
                onCancel = onCancel,
                onChooseMirror = onChooseMirror,
            )
            if (available) {
                TerminalInstallPackageCard(
                    installPkg = installPkg,
                    onInstallPkgChange = onInstallPkgChange,
                    isBusy = isBusy,
                    canManage = canManage,
                    quickPackages = distribution.quickPackages,
                    installedPackages = packages.mapTo(HashSet()) { it.name },
                    onInstall = onInstallPkg,
                    onQuickInstall = onQuickInstall,
                )
            }
            if (showTerminalOutput) {
                TerminalOutputCard(
                    output = terminalOutput,
                    progress = if (isBusy) progress else null,
                    onClear = onClearOutput,
                )
            }
            if (available) {
                TerminalInstalledPackagesCard(
                    packages = packages,
                    canManage = canManage,
                    onRequestRemove = onRequestRemove,
                )
            }
            if (jobs.isNotEmpty()) {
                TerminalJobsCard(
                    jobs = jobs,
                    canManage = canManage,
                    onRefresh = onRefreshJobs,
                    onStop = onStopJob,
                )
            }
            TerminalResetCard(canReset = canReset, onRequestReset = onRequestReset)
            Spacer(Modifier.height(32.dp))
        }
    }

    deleteConfirm?.let { name ->
        TerminalRemovePackageDialog(
            name = name,
            canManage = canManage,
            onDismiss = onDismissRemove,
            onConfirm = { onConfirmRemove(name) },
        )
    }
    if (resetConfirm) {
        TerminalResetDialog(canReset = canReset, onDismiss = onDismissReset, onConfirm = onConfirmReset)
    }
}


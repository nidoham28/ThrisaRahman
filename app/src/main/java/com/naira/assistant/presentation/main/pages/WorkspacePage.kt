package com.naira.assistant.presentation.main.pages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.Danger
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.nidoham.terminal.TermuxWorkspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val WorkspaceCardSurface = Color(0xFF0D1622)
private val WorkspaceIconSurface = Color(0xFF10332F)
private val WorkspaceFolderIconSurface = Color(0xFF1B2740)

private data class WorkspaceEntry(
    val file: File,
    val relativePath: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
)

@Composable
fun WorkspacePage(
    modifier: Modifier = Modifier,
) {
    val appContext = LocalContext.current.applicationContext
    val root = remember(appContext) {
        File(appContext.filesDir, TermuxWorkspace.DIRECTORY_NAME)
    }
    val scope = rememberCoroutineScope()
    var refreshKey by remember { mutableIntStateOf(0) }
    var currentDirectory by rememberSaveable { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<WorkspaceEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var openedFile by remember { mutableStateOf<WorkspaceEntry?>(null) }
    var entryToDelete by remember { mutableStateOf<WorkspaceEntry?>(null) }

    LaunchedEffect(root, currentDirectory, refreshKey) {
        loading = true
        entries = withContext(Dispatchers.IO) { loadWorkspaceEntries(root, currentDirectory) }
        loading = false
    }

    BackHandler(enabled = openedFile == null && currentDirectory.isNotEmpty()) {
        currentDirectory = parentDirectory(currentDirectory)
    }

    val editing = openedFile
    if (editing != null) {
        EditorScreen(
            file = editing.file,
            relativePath = editing.relativePath,
            root = root,
            modifier = modifier,
            onClose = { openedFile = null },
            onSaved = { refreshKey++ },
        )
    } else {
        Column(
            modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            WorkspaceToolbar(
                currentDirectory = currentDirectory,
                onNavigateUp = { currentDirectory = parentDirectory(currentDirectory) },
                onRefresh = { refreshKey++ },
            )
            Spacer(Modifier.height(10.dp))
            if (!loading && entries.isEmpty()) {
                EmptyWorkspaceState(Modifier.fillMaxWidth().weight(1f), currentDirectory)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(entries, key = { it.relativePath }) { entry ->
                        WorkspaceEntryRow(
                            entry = entry,
                            onClick = {
                                if (entry.isDirectory) {
                                    currentDirectory = entry.relativePath
                                } else {
                                    openedFile = entry
                                }
                            },
                            onDelete = { entryToDelete = entry },
                        )
                    }
                }
            }
        }
    }

    entryToDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { entryToDelete = null },
            containerColor = WorkspaceCardSurface,
            title = {
                Text(
                    text = if (entry.isDirectory) "Delete this folder?" else "Delete this file?",
                    color = TextHigh,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = if (entry.isDirectory) {
                        "${entry.relativePath}\nEverything inside this folder will be removed."
                    } else {
                        entry.relativePath
                    },
                    color = TextSoft,
                    fontSize = 14.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        entryToDelete = null
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                deleteEntry(entry.file, root)
                                pruneEmptyParents(entry.file.parentFile, root)
                            }
                            refreshKey++
                        }
                    },
                ) {
                    Text("Delete", color = Danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { entryToDelete = null }) {
                    Text("Cancel", color = TextSoft)
                }
            },
        )
    }
}

@Composable
private fun WorkspaceToolbar(
    currentDirectory: String,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (currentDirectory.isNotEmpty()) {
            IconButton(onClick = onNavigateUp) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back to parent folder",
                    tint = TextHigh,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = currentDirectory.ifEmpty { TermuxWorkspace.DIRECTORY_NAME },
                color = TextHigh,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (currentDirectory.isNotEmpty()) {
                Text(
                    text = "termux_workspace/$currentDirectory",
                    color = TextSoft,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onRefresh) {
            Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = "Refresh workspace",
                tint = TextSoft,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun WorkspaceEntryRow(
    entry: WorkspaceEntry,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(WorkspaceCardSurface)
            .border(1.dp, CardStroke.copy(alpha = 0.7f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (entry.isDirectory) WorkspaceFolderIconSurface else WorkspaceIconSurface
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (entry.isDirectory) {
                    Icons.Outlined.Folder
                } else {
                    Icons.Outlined.Description
                },
                contentDescription = null,
                tint = Aqua,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = entry.name,
                color = TextHigh,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (entry.isDirectory) {
                    "Folder"
                } else {
                    "${entry.relativePath} - ${formatBytes(entry.sizeBytes)}"
                },
                color = TextSoft,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = if (entry.isDirectory) {
                    "Delete folder: ${entry.relativePath}"
                } else {
                    "Delete file: ${entry.relativePath}"
                },
                tint = TextSoft,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun EmptyWorkspaceState(
    modifier: Modifier = Modifier,
    currentDirectory: String,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Outlined.FolderOpen,
                contentDescription = null,
                tint = TextSoft.copy(alpha = 0.4f),
                modifier = Modifier.size(64.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "This folder is empty",
                color = TextHigh,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (currentDirectory.isEmpty()) {
                    "Files created by the assistant in Termux will appear here"
                } else {
                    "No files or folders inside $currentDirectory"
                },
                color = TextSoft,
                fontSize = 14.sp,
            )
        }
    }
}

private fun parentDirectory(relativePath: String): String =
    relativePath.substringBeforeLast('/', "")

private fun loadWorkspaceEntries(root: File, currentDirectory: String): List<WorkspaceEntry> {
    val directory = resolveDirectory(root, currentDirectory) ?: return emptyList()
    val rootPath = root.toPath()
    return directory.listFiles()
        ?.filter { it.exists() }
        ?.map { child ->
            WorkspaceEntry(
                file = child,
                relativePath = rootPath.relativize(child.toPath()).toString().replace('\\', '/'),
                name = child.name,
                isDirectory = child.isDirectory,
                sizeBytes = if (child.isFile) child.length() else 0L,
                lastModifiedMs = child.lastModified(),
            )
        }
        ?.sortedWith(
            compareBy<WorkspaceEntry> { !it.isDirectory }
                .thenBy { it.name.lowercase() }
        )
        .orEmpty()
}

private fun resolveDirectory(root: File, relativePath: String): File? {
    if (!root.isDirectory) return null
    if (relativePath.isBlank()) return root
    val rootCanonical = root.canonicalFile
    val directory = File(rootCanonical, relativePath).canonicalFile
    if (!directory.path.startsWith(rootCanonical.path + File.separator)) return null
    return directory.takeIf { it.isDirectory }
}

private fun deleteEntry(file: File, root: File): Boolean {
    val rootCanonical = root.canonicalFile
    val canonical = file.canonicalFile
    if (canonical == rootCanonical) return false
    if (!canonical.path.startsWith(rootCanonical.path + File.separator)) return false
    if (canonical.isDirectory) {
        canonical.listFiles()?.forEach { child -> deleteEntry(child, root) }
    }
    return canonical.delete()
}

private fun pruneEmptyParents(directory: File?, root: File) {
    var current = directory
    val rootFile = root.canonicalFile
    while (current != null) {
        val canonical = current.canonicalFile
        if (canonical == rootFile || !canonical.path.startsWith(rootFile.path + File.separator)) return
        val children = current.listFiles()
        if (children == null || children.isNotEmpty()) return
        if (!current.delete()) return
        current = current.parentFile
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
}

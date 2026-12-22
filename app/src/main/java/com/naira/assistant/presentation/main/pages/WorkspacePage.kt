package com.naira.assistant.presentation.main.pages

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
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
private const val WORKSPACE_MAX_PREVIEW_BYTES = 64 * 1024

private data class WorkspaceFile(
    val file: File,
    val relativePath: String,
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
    var files by remember { mutableStateOf<List<WorkspaceFile>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var openedFile by remember { mutableStateOf<WorkspaceFile?>(null) }
    var previewText by remember { mutableStateOf<String?>(null) }
    var fileToDelete by remember { mutableStateOf<WorkspaceFile?>(null) }

    LaunchedEffect(root, refreshKey) {
        loading = true
        files = withContext(Dispatchers.IO) { loadWorkspaceFiles(root) }
        loading = false
    }

    LaunchedEffect(openedFile) {
        val target = openedFile ?: return@LaunchedEffect
        previewText = withContext(Dispatchers.IO) {
            readWorkspacePreview(target.file)
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        if (!loading && files.isEmpty()) {
            EmptyWorkspaceState(Modifier.fillMaxWidth().weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(files, key = { it.relativePath }) { entry ->
                    WorkspaceFileRow(
                        entry = entry,
                        onClick = { openedFile = entry },
                        onDelete = { fileToDelete = entry },
                    )
                }
            }
        }
    }

    openedFile?.let { entry ->
        AlertDialog(
            onDismissRequest = {
                openedFile = null
                previewText = null
            },
            containerColor = WorkspaceCardSurface,
            title = {
                Text(
                    text = entry.relativePath,
                    color = TextHigh,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Text(
                    text = previewText ?: "Loading…",
                    color = TextSoft,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        openedFile = null
                        previewText = null
                    },
                ) {
                    Text("Close", color = Aqua, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    fileToDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            containerColor = WorkspaceCardSurface,
            title = {
                Text(
                    text = "Delete this file?",
                    color = TextHigh,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = entry.relativePath,
                    color = TextSoft,
                    fontSize = 14.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        fileToDelete = null
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                entry.file.delete()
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
                TextButton(onClick = { fileToDelete = null }) {
                    Text("Cancel", color = TextSoft)
                }
            },
        )
    }
}

@Composable
private fun WorkspaceFileRow(
    entry: WorkspaceFile,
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
                .background(WorkspaceIconSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Description,
                contentDescription = null,
                tint = Aqua,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = entry.file.name,
                color = TextHigh,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${entry.relativePath} · ${formatBytes(entry.sizeBytes)}",
                color = TextSoft,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Delete file: ${entry.relativePath}",
                tint = TextSoft,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun EmptyWorkspaceState(modifier: Modifier = Modifier) {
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
                text = "Workspace is empty",
                color = TextHigh,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Files created by the assistant in Termux will appear here",
                color = TextSoft,
                fontSize = 14.sp,
            )
        }
    }
}

private fun loadWorkspaceFiles(root: File): List<WorkspaceFile> {
    if (!root.isDirectory) return emptyList()
    val rootPath = root.toPath()
    return root.walkTopDown()
        .onEnter { it == root || it.canonicalFile.path.startsWith(root.canonicalFile.path + File.separator) }
        .filter { it.isFile }
        .map { file ->
            WorkspaceFile(
                file = file,
                relativePath = rootPath.relativize(file.toPath()).toString().replace('\\', '/'),
                sizeBytes = file.length(),
                lastModifiedMs = file.lastModified(),
            )
        }
        .sortedByDescending { it.lastModifiedMs }
        .toList()
}

private fun readWorkspacePreview(file: File): String {
    if (!file.isFile) return "This file no longer exists."
    val length = file.length()
    if (length > WORKSPACE_MAX_PREVIEW_BYTES) {
        return "This file is too large to preview (${formatBytes(length)})."
    }
    return try {
        file.readText(Charsets.UTF_8).ifEmpty { "(empty file)" }
    } catch (error: Exception) {
        "Unable to read this file (${error.javaClass.simpleName})."
    }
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

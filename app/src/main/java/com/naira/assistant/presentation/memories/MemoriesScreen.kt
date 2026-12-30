package com.naira.assistant.presentation.memories

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.naira.assistant.core.service.SupabaseAuthService
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.Danger
import com.naira.assistant.core.theme.Night
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.core.tools.memory.MemoryFileInfo
import com.naira.assistant.core.tools.memory.MemoryManager
import com.naira.assistant.domain.settings.LongTermMemorySettingsStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DialogSurface = Color(0xFF121B2A)
private val FieldSurfaceFocused = Color(0xFF0F1A28)
private val FieldSurfaceUnfocused = Color(0xFF0C1420)

/**
 * Full-screen viewer for the Markdown memory files the assistant has saved.
 *
 * The screen lists every existing memory `.md` file (for example `preferences.md`,
 * `guidelines.md`, `responses.md`, `project_naira.md`, plus related files such as
 * `preferences_2.md`) stored per user by [MemoryManager]. The library is unlimited across
 * categories but each file is bounded by [com.naira.assistant.core.tools.memory.MemoryLimits];
 * each card shows the file's usage against that limit. The assistant creates and updates
 * categories through `memory_remember`; the user can inspect, edit or delete an existing file.
 * The on/off switch lives on this screen.
 */
@Composable
fun MemoriesScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val authService = remember { SupabaseAuthService() }
    val scope = rememberCoroutineScope()
    val memorySettings = remember { LongTermMemorySettingsStorage(context.applicationContext) }

    var userId by remember { mutableStateOf<String?>(null) }
    var authReady by remember { mutableStateOf(false) }
    var files by remember { mutableStateOf<List<MemoryFileInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var refreshSignal by remember { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var memoryEnabled by remember { mutableStateOf(memorySettings.isEnabled()) }
    var operationInFlight by remember { mutableStateOf(false) }

    var editingFile by remember { mutableStateOf<String?>(null) }
    var editorContent by remember { mutableStateOf("") }
    var fileToDelete by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        authService.awaitInitialization()
        userId = authService.currentUser()?.uid
        authReady = true
    }

    fun managerFor(uid: String?): MemoryManager = MemoryManager(context.applicationContext, uid)

    LaunchedEffect(authReady, refreshSignal) {
        if (!authReady) return@LaunchedEffect
        isLoading = true
        files = try {
            withContext(Dispatchers.IO) { managerFor(userId).listFiles() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            files
        }
        isLoading = false
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        memoryEnabled = memorySettings.isEnabled()
        refreshSignal++
    }

    fun reload() {
        refreshSignal++
    }

    fun reportFailure(action: String, error: Throwable) {
        Toast.makeText(context, "$action: ${error.message ?: "Unknown error"}", Toast.LENGTH_LONG).show()
    }

    fun openEditor(file: MemoryFileInfo) {
        if (operationInFlight) return
        operationInFlight = true
        scope.launch {
            val loaded = runCatching {
                withContext(Dispatchers.IO) {
                    managerFor(userId).readFile(file.name)
                }
            }
            loaded.onSuccess { content ->
                editorContent = content
                editingFile = file.name
            }.onFailure { error -> reportFailure("Unable to open memory file", error) }
            operationInFlight = false
        }
    }

    val visibleFiles = if (searchQuery.isBlank()) {
        files
    } else {
        val needle = searchQuery.trim().lowercase()
        files.filter { file ->
            file.name.lowercase().contains(needle) ||
                file.description.lowercase().contains(needle)
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(Night)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        TopBar(onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "memory-access") {
                MemoryAccessCard(
                    enabled = memoryEnabled,
                    onToggle = { enabled ->
                        memorySettings.setEnabled(enabled)
                        memoryEnabled = enabled
                    },
                )
            }
            item(key = "search") {
                SearchField(query = searchQuery, onQueryChange = { searchQuery = it })
            }
            item(key = "header") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "MEMORY FILES",
                        color = TextSoft,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = visibleFiles.size.toString(),
                        color = TextSoft.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                    )
                }
            }
            when {
                isLoading && files.isEmpty() -> item(key = "loading") {
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 140.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.dp,
                            color = Aqua,
                            trackColor = CardStroke,
                        )
                    }
                }

                visibleFiles.isEmpty() -> item(key = "empty") {
                    Text(
                        text = if (searchQuery.isBlank()) {
                            "No memories saved yet."
                        } else {
                            "No memory file matches \"$searchQuery\"."
                        },
                        color = TextSoft,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    )
                }

                else -> items(visibleFiles, key = { it.name }) { file ->
                    MemoryCard(
                        file = file,
                        enabled = !operationInFlight,
                        onEdit = { openEditor(file) },
                        onDelete = { fileToDelete = file.name },
                    )
                }
            }
        }
    }

    editingFile?.let { fileName ->
        MemoryEditorDialog(
            title = fileName,
            content = editorContent,
            onContentChange = { editorContent = it },
            confirmEnabled = !operationInFlight,
            onDismiss = {
                if (!operationInFlight) {
                    editingFile = null
                    editorContent = ""
                }
            },
            onConfirm = {
                if (!operationInFlight) {
                    operationInFlight = true
                    val targetName = fileName
                    scope.launch {
                        val saved = runCatching {
                            withContext(Dispatchers.IO) {
                                managerFor(userId).editFile(
                                    name = targetName,
                                    content = editorContent,
                                )
                            }
                        }
                        saved.onSuccess {
                            editingFile = null
                            editorContent = ""
                            reload()
                        }.onFailure { error -> reportFailure("Unable to save memory file", error) }
                        operationInFlight = false
                    }
                }
            },
        )
    }

    fileToDelete?.let { fileName ->
        AlertDialog(
            onDismissRequest = { if (!operationInFlight) fileToDelete = null },
            containerColor = DialogSurface,
            title = { Text("Delete memory file?", color = TextHigh, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This permanently removes $fileName and everything saved in it.",
                    color = TextSoft,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!operationInFlight) {
                            operationInFlight = true
                            scope.launch {
                                val deleted = runCatching {
                                    withContext(Dispatchers.IO) {
                                        managerFor(userId).deleteFile(fileName)
                                    }
                                }
                                deleted.onSuccess {
                                    fileToDelete = null
                                    reload()
                                }.onFailure { error -> reportFailure("Unable to delete memory file", error) }
                                operationInFlight = false
                            }
                        }
                    },
                    enabled = !operationInFlight,
                    colors = ButtonDefaults.buttonColors(containerColor = Danger),
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { fileToDelete = null }, enabled = !operationInFlight) {
                    Text("Cancel", color = TextSoft)
                }
            },
        )
    }
}

@Composable
private fun MemoryAccessCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardStroke.copy(alpha = 0.24f))
            .clickable { onToggle(!enabled) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Article,
            contentDescription = null,
            tint = Aqua,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "Remember conversations",
                color = TextHigh,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (enabled) {
                    "Memory files are shared with the model and it can update them"
                } else {
                    "Hidden from the model; saved memory files stay on this device"
                },
                color = TextSoft,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        Switch(checked = enabled, onCheckedChange = onToggle)
    }
}

@Composable
private fun MemoryCard(
    file: MemoryFileInfo,
    enabled: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardStroke.copy(alpha = 0.28f))
            .clickable(enabled = enabled, onClick = onEdit)
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.Description,
                contentDescription = null,
                tint = Aqua,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = file.name,
                color = TextHigh,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onEdit, enabled = enabled) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Edit ${file.name}",
                    tint = TextSoft,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onDelete, enabled = enabled) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Delete ${file.name}",
                    tint = TextSoft,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (file.description.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = file.description,
                color = TextSoft,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(end = 10.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (file.full) "Full — ${file.usage}" else file.usage,
            color = if (file.full) Danger else TextSoft.copy(alpha = 0.75f),
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(end = 10.dp),
        )
    }
}

@Composable
private fun MemoryEditorDialog(
    title: String,
    content: String,
    onContentChange: (String) -> Unit,
    confirmEnabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DialogSurface,
        title = { Text(title, color = TextHigh, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = content,
                    onValueChange = onContentChange,
                    label = { Text("Markdown content") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 360.dp),
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                    ),
                    colors = memoryFieldColors(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                Text("Save", color = Aqua)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSoft)
            }
        },
    )
}

@Composable
private fun memoryFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = FieldSurfaceFocused,
    unfocusedContainerColor = FieldSurfaceUnfocused,
    focusedBorderColor = Aqua,
    unfocusedBorderColor = CardStroke,
    focusedTextColor = TextHigh,
    unfocusedTextColor = TextHigh,
    focusedLabelColor = Aqua,
    unfocusedLabelColor = TextSoft,
)

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                "Search memory files...",
                color = TextSoft.copy(alpha = 0.7f),
                fontSize = 14.sp,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = TextSoft,
                modifier = Modifier.size(20.dp),
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Outlined.Clear,
                        contentDescription = "Clear search",
                        tint = TextSoft,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Night,
            unfocusedContainerColor = Night,
            focusedBorderColor = Aqua,
            unfocusedBorderColor = CardStroke,
            focusedTextColor = TextHigh,
            unfocusedTextColor = TextHigh,
        ),
    )
}

@Composable
private fun TopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Back",
                tint = TextHigh,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = "Memories",
            color = TextHigh,
            fontSize = 23.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

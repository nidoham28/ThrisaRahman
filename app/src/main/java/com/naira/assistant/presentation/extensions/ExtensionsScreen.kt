package com.naira.assistant.presentation.extensions

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.naira.assistant.core.tools.skill.SkillFileInfo
import com.naira.assistant.core.tools.skill.SkillManager
import com.naira.assistant.core.tools.skill.readSkillMarkdown
import com.naira.assistant.domain.settings.SkillSettingsStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DialogSurface = Color(0xFF121B2A)
private val FieldSurfaceFocused = Color(0xFF0F1A28)
private val FieldSurfaceUnfocused = Color(0xFF0C1420)

/**
 * Full-screen manager for the Markdown skill library, reached from the navigation drawer.
 *
 * Each skill is one `.md` file stored by [SkillManager] with a one-line description shown in the
 * model's `<available_skills>` catalog. The user can turn skill access on or off, create or import
 * Markdown files, edit their body and description, and delete them.
 */
@Composable
fun ExtensionsScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val authService = remember { SupabaseAuthService() }
    val scope = rememberCoroutineScope()
    val skillSettings = remember { SkillSettingsStorage(context.applicationContext) }

    var userId by remember { mutableStateOf<String?>(null) }
    var authReady by remember { mutableStateOf(false) }
    var skills by remember { mutableStateOf<List<SkillFileInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var refreshSignal by remember { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var skillAccessEnabled by remember { mutableStateOf(skillSettings.isEnabled()) }
    var operationInFlight by remember { mutableStateOf(false) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingSkill by remember { mutableStateOf<String?>(null) }
    var editorName by remember { mutableStateOf("") }
    var editorDescription by remember { mutableStateOf("") }
    var editorContent by remember { mutableStateOf("") }
    var skillToDelete by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        authService.awaitInitialization()
        userId = authService.currentUser()?.uid
        authReady = true
    }

    fun managerFor(uid: String?): SkillManager = SkillManager(context.applicationContext, uid)

    LaunchedEffect(authReady, refreshSignal) {
        if (!authReady) return@LaunchedEffect
        isLoading = true
        skills = try {
            withContext(Dispatchers.IO) { managerFor(userId).listFiles() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            skills
        }
        isLoading = false
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        skillAccessEnabled = skillSettings.isEnabled()
        refreshSignal++
    }

    fun reload() {
        refreshSignal++
    }

    fun reportFailure(action: String, error: Throwable) {
        Toast.makeText(context, "$action: ${error.message ?: "Unknown error"}", Toast.LENGTH_LONG).show()
    }

    fun openEditor(file: SkillFileInfo) {
        if (operationInFlight) return
        operationInFlight = true
        scope.launch {
            val loaded = runCatching {
                withContext(Dispatchers.IO) {
                    managerFor(userId).readFile(file.name) to file.description
                }
            }
            loaded.onSuccess { (content, description) ->
                editorName = file.displayName
                editorDescription = description
                editorContent = content
                editingSkill = file.name
            }.onFailure { error -> reportFailure("Unable to open skill file", error) }
            operationInFlight = false
        }
    }

    val markdownPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null && !operationInFlight) {
            operationInFlight = true
            scope.launch {
                val imported = runCatching {
                    withContext(Dispatchers.IO) {
                        val (fileName, content) = readSkillMarkdown(context, uri)
                        managerFor(userId).createFile(name = fileName, content = content)
                    }
                }
                imported.onSuccess {
                    Toast.makeText(context, "Skill file imported.", Toast.LENGTH_SHORT).show()
                    reload()
                }.onFailure { error -> reportFailure("Unable to import skill file", error) }
                operationInFlight = false
            }
        }
    }

    val visibleSkills = if (searchQuery.isBlank()) {
        skills
    } else {
        val needle = searchQuery.trim().lowercase()
        skills.filter { file ->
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
            item(key = "skill-access") {
                SkillAccessCard(
                    enabled = skillAccessEnabled,
                    onToggle = { enabled ->
                        skillSettings.setEnabled(enabled)
                        skillAccessEnabled = enabled
                    },
                )
            }
            item(key = "search") {
                SearchField(query = searchQuery, onQueryChange = { searchQuery = it })
            }
            item(key = "actions") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActionPill(
                        text = "New skill",
                        icon = Icons.Outlined.Edit,
                        enabled = !operationInFlight,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            editorName = ""
                            editorDescription = ""
                            editorContent = ""
                            showCreateDialog = true
                        },
                    )
                    ActionPill(
                        text = "Import .md",
                        icon = Icons.Outlined.Description,
                        enabled = !operationInFlight,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            markdownPicker.launch(
                                arrayOf("text/markdown", "text/plain", "application/octet-stream"),
                            )
                        },
                    )
                }
            }
            item(key = "header") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "SAVED SKILLS",
                        color = TextSoft,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = visibleSkills.size.toString(),
                        color = TextSoft.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                    )
                }
            }
            when {
                isLoading && skills.isEmpty() -> item(key = "loading") {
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

                visibleSkills.isEmpty() -> item(key = "empty") {
                    Text(
                        text = if (searchQuery.isBlank()) {
                            "No skills yet. Create one or import a Markdown (.md) file."
                        } else {
                            "No skill matches \"$searchQuery\"."
                        },
                        color = TextSoft,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    )
                }

                else -> items(visibleSkills, key = { it.name }) { file ->
                    SkillCard(
                        file = file,
                        enabled = !operationInFlight,
                        onEdit = { openEditor(file) },
                        onDelete = { skillToDelete = file.name },
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        SkillEditorDialog(
            title = "New skill",
            name = editorName,
            onNameChange = { editorName = it },
            description = editorDescription,
            onDescriptionChange = { editorDescription = it },
            content = editorContent,
            onContentChange = { editorContent = it },
            confirmLabel = "Create",
            confirmEnabled = editorName.isNotBlank() && !operationInFlight,
            onDismiss = { if (!operationInFlight) showCreateDialog = false },
            onConfirm = {
                if (!operationInFlight) {
                    operationInFlight = true
                    scope.launch {
                        val saved = runCatching {
                            withContext(Dispatchers.IO) {
                                managerFor(userId).createFile(
                                    name = editorName.trim(),
                                    content = editorContent,
                                    description = editorDescription.trim(),
                                )
                            }
                        }
                        saved.onSuccess {
                            showCreateDialog = false
                            reload()
                        }.onFailure { error -> reportFailure("Unable to create skill file", error) }
                        operationInFlight = false
                    }
                }
            },
        )
    }

    editingSkill?.let { fileName ->
        SkillEditorDialog(
            title = "Edit skill",
            name = editorName,
            onNameChange = { editorName = it },
            description = editorDescription,
            onDescriptionChange = { editorDescription = it },
            content = editorContent,
            onContentChange = { editorContent = it },
            confirmLabel = "Save",
            confirmEnabled = editorName.isNotBlank() && !operationInFlight,
            onDismiss = {
                if (!operationInFlight) {
                    editingSkill = null
                    editorName = ""
                    editorDescription = ""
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
                                val requestedName = editorName.trim()
                                val currentDisplay = targetName.removeSuffix(".md")
                                managerFor(userId).editFile(
                                    name = targetName,
                                    content = editorContent,
                                    newName = requestedName.takeIf { it != currentDisplay },
                                    description = editorDescription.trim(),
                                )
                            }
                        }
                        saved.onSuccess {
                            editingSkill = null
                            editorName = ""
                            editorDescription = ""
                            editorContent = ""
                            reload()
                        }.onFailure { error -> reportFailure("Unable to save skill file", error) }
                        operationInFlight = false
                    }
                }
            },
        )
    }

    skillToDelete?.let { fileName ->
        AlertDialog(
            onDismissRequest = { if (!operationInFlight) skillToDelete = null },
            containerColor = DialogSurface,
            title = {
                Text("Delete skill?", color = TextHigh, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "This permanently removes $fileName from your skill library.",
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
                                    skillToDelete = null
                                    reload()
                                }.onFailure { error -> reportFailure("Unable to delete skill file", error) }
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
                TextButton(onClick = { skillToDelete = null }, enabled = !operationInFlight) {
                    Text("Cancel", color = TextSoft)
                }
            },
        )
    }
}

@Composable
private fun SkillAccessCard(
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
                text = "Skill access",
                color = TextHigh,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (enabled) {
                    "The model can list, read, and edit saved Markdown skills"
                } else {
                    "Hidden from the model; saved skills stay on this device"
                },
                color = TextSoft,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        Switch(
            checked = enabled,
            onCheckedChange = onToggle,
        )
    }
}

@Composable
private fun SkillCard(
    file: SkillFileInfo,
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
                text = file.displayName,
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
                    contentDescription = "Edit ${file.displayName}",
                    tint = TextSoft,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onDelete, enabled = enabled) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Delete ${file.displayName}",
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
    }
}

@Composable
private fun ActionPill(
    text: String,
    icon: ImageVector,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Aqua.copy(alpha = if (enabled) 0.14f else 0.05f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) Aqua else TextSoft,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = if (enabled) TextHigh else TextSoft,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun SkillEditorDialog(
    title: String,
    name: String,
    onNameChange: (String) -> Unit,
    description: String,
    onDescriptionChange: (String) -> Unit,
    content: String,
    onContentChange: (String) -> Unit,
    confirmLabel: String,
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
                    value = name,
                    onValueChange = onNameChange,
                    label = { Text("Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = skillFieldColors(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = onDescriptionChange,
                    label = { Text("Description") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = skillFieldColors(),
                )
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
                    colors = skillFieldColors(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                Text(confirmLabel, color = Aqua)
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
private fun skillFieldColors() = OutlinedTextFieldDefaults.colors(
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
                "Search skills...",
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
            text = "Skills",
            color = TextHigh,
            fontSize = 23.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

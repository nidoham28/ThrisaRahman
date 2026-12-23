package com.naira.assistant.presentation.memories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Layers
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
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.naira.assistant.ai.memory.SqliteMemoryStorage
import com.naira.assistant.ai.memory.StoredMemory
import com.naira.assistant.core.service.SupabaseAuthService
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardBrush
import com.naira.assistant.core.theme.CardShape
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.Danger
import com.naira.assistant.core.theme.ErrorSoft
import com.naira.assistant.core.theme.Night
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.domain.settings.LongTermMemorySettingsStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DeleteRed = Danger
private val DeleteErrorText = ErrorSoft
private val DialogSurface = Color(0xFF121B2A)
private val FieldSurfaceFocused = Color(0xFF0F1A28)
private val FieldSurfaceUnfocused = Color(0xFF0C1420)

/**
 * Full-screen Memories destination, reached from the navigation drawer.
 *
 * Shows the device-local long-term memories the Koog `LongTermMemory` feature has stored
 * for the signed-in account (or the device while signed out), and lets the user turn the
 * feature off or forget individual details.
 */
@Composable
fun MemoriesScreen(
    modifier: Modifier = Modifier,
    assistantName: String = "NAIRA",
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val storage = remember { SqliteMemoryStorage.getInstance(context) }
    val toggleStorage = remember { LongTermMemorySettingsStorage(context) }
    val authService = remember { SupabaseAuthService() }
    val scope = rememberCoroutineScope()

    var enabled by remember { mutableStateOf(toggleStorage.isEnabled()) }
    var memories by remember { mutableStateOf<List<StoredMemory>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var authReady by remember { mutableStateOf(false) }
    var refreshSignal by remember { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var memoryToDelete by remember { mutableStateOf<StoredMemory?>(null) }

    // Scope the read to the signed-in account once auth has settled.
    LaunchedEffect(Unit) {
        authService.awaitInitialization()
        authReady = true
    }

    LaunchedEffect(authReady, searchQuery, refreshSignal) {
        if (!authReady) return@LaunchedEffect
        isLoading = true
        val namespace = SqliteMemoryStorage.namespaceFor(authService.currentUser()?.uid)
        memories = try {
            storage.list(namespace, searchQuery)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            memories
        }
        isLoading = false
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshSignal++
    }

    Column(
        modifier
            .fillMaxSize()
            .background(Night)
            // This is a standalone route (no Scaffold), so it owns its own window insets.
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        MemoriesTopBar(
            onBack = onBack,
            title = "Memories",
            subtitle = "Long-term memory for $assistantName",
        )

        Spacer(Modifier.height(12.dp))

        MemoryToggleRow(
            enabled = enabled,
            onEnabledChange = { value ->
                enabled = value
                toggleStorage.setEnabled(value)
            },
        )

        Spacer(Modifier.height(12.dp))

        SearchField(query = searchQuery, onQueryChange = { searchQuery = it })

        Spacer(Modifier.height(14.dp))

        when {
            isLoading && memories.isEmpty() -> LoadingState(
                modifier = Modifier.fillMaxWidth().weight(1f),
            )

            memories.isEmpty() -> EmptyState(
                isSearching = searchQuery.isNotBlank(),
                assistantName = assistantName,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )

            else -> MemoriesList(
                memories = memories,
                onDeleteRequest = { memoryToDelete = it },
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }

    memoryToDelete?.let { memory ->
        DeleteConfirmationDialog(
            memory = memory,
            assistantName = assistantName,
            onDismiss = { memoryToDelete = null },
            onDelete = {
                storage.delete(listOf(memory.recordId), memory.namespace)
                memoryToDelete = null
                refreshSignal++
            },
        )
    }
}

// ──────────────────────────────────────────────────────────────────────────
// Top bar / toggle / search
// ──────────────────────────────────────────────────────────────────────────

@Composable
private fun MemoriesTopBar(
    onBack: () -> Unit,
    title: String,
    subtitle: String?,
) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 4.dp),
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
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextHigh,
                fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = TextSoft,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MemoryToggleRow(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(CardBrush)
            .border(1.dp, CardStroke, CardShape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "Remember conversations",
                color = TextHigh,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (enabled) {
                    "New messages are saved locally and recalled when relevant."
                } else {
                    "Nothing new is saved or recalled. Existing memories stay here."
                },
                color = TextSoft,
                fontSize = 12.sp,
            )
        }
        Switch(
            checked = enabled,
            onCheckedChange = onEnabledChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Night,
                checkedTrackColor = Aqua,
                uncheckedThumbColor = TextSoft,
                uncheckedTrackColor = CardStroke,
            ),
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                "Search memories...",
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
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = FieldSurfaceFocused,
            unfocusedContainerColor = FieldSurfaceUnfocused,
            focusedBorderColor = Aqua,
            unfocusedBorderColor = CardStroke,
            focusedTextColor = TextHigh,
            unfocusedTextColor = TextHigh,
        ),
    )
}

// ──────────────────────────────────────────────────────────────────────────
// Loading / Empty / List
// ──────────────────────────────────────────────────────────────────────────

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            modifier = Modifier.size(32.dp),
            strokeWidth = 2.5.dp,
            color = Aqua,
            trackColor = CardStroke,
        )
    }
}

@Composable
private fun EmptyState(
    isSearching: Boolean,
    assistantName: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(CardShape)
            .background(CardBrush)
            .border(1.dp, CardStroke, CardShape)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (isSearching) Icons.Outlined.Search else Icons.Outlined.Layers,
                contentDescription = null,
                tint = TextSoft.copy(alpha = 0.5f),
                modifier = Modifier.size(44.dp),
            )
            Text(
                text = if (isSearching) "No matching memories found" else "No memories yet",
                color = TextHigh,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (isSearching) {
                    "Try searching with different keywords."
                } else {
                    "As you chat with $assistantName, relevant messages will be remembered automatically."
                },
                color = TextSoft,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

@Composable
private fun MemoriesList(
    memories: List<StoredMemory>,
    onDeleteRequest: (StoredMemory) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 12.dp),
    ) {
        items(memories, key = { it.namespace + "|" + it.recordId }) { memory ->
            MemoryCard(memory = memory, onDelete = { onDeleteRequest(memory) })
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────
// Memory card
// ──────────────────────────────────────────────────────────────────────────

@Composable
private fun MemoryCard(
    memory: StoredMemory,
    onDelete: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(CardBrush)
            .border(1.dp, CardStroke, CardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val roleLabel = when (memory.role) {
                    "user" -> "You said"
                    "assistant" -> "Assistant"
                    else -> "Memory"
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Aqua.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = roleLabel,
                        color = Aqua,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = formatMemoryTime(memory.updatedAtMs),
                    color = TextSoft,
                    fontSize = 11.sp,
                )
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Delete memory",
                    tint = TextSoft.copy(alpha = 0.8f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Text(
            text = memory.content,
            color = TextHigh,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            maxLines = 8,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatMemoryTime(millis: Long): String = runCatching {
    SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(millis))
}.getOrDefault("")

// ──────────────────────────────────────────────────────────────────────────
// Delete confirmation
// ──────────────────────────────────────────────────────────────────────────

@Composable
private fun DeleteConfirmationDialog(
    memory: StoredMemory,
    assistantName: String,
    onDismiss: () -> Unit,
    onDelete: suspend () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var isDeleting by remember(memory.recordId) { mutableStateOf(false) }
    var deleteError by remember(memory.recordId) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        containerColor = DialogSurface,
        title = {
            Text(
                text = "Forget this memory?",
                color = TextHigh,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = memory.content,
                    color = TextHigh,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$assistantName will no longer remember this detail.",
                    color = TextSoft,
                    fontSize = 13.sp,
                )
                deleteError?.let { message ->
                    Text(
                        text = message,
                        color = DeleteErrorText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    isDeleting = true
                    deleteError = null
                    scope.launch {
                        try {
                            onDelete()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            deleteError = "Couldn't delete this memory. Please try again."
                            isDeleting = false
                        }
                    }
                },
                enabled = !isDeleting,
                colors = ButtonDefaults.buttonColors(containerColor = DeleteRed),
            ) {
                if (isDeleting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                } else {
                    Text("Delete", color = Color.White)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isDeleting,
            ) {
                Text("Cancel", color = TextSoft)
            }
        },
    )
}

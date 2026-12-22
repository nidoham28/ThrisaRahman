package com.naira.assistant.presentation.editor.screen

import android.annotation.SuppressLint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.Danger
import com.naira.assistant.core.theme.FieldSurface
import com.naira.assistant.core.theme.Night
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.nidoham.terminal.TermuxWorkspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val EditorDialogSurface = Color(0xFF0D1622)
private const val EDITOR_MAX_FILE_BYTES = TermuxWorkspace.MAX_EDITABLE_TEXT_BYTES

@Composable
fun EditorScreen(
    file: File,
    relativePath: String,
    root: File,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
    onSaved: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var content by remember(file) { mutableStateOf("") }
    var savedContent by remember(file) { mutableStateOf("") }
    var loading by remember(file) { mutableStateOf(true) }
    var loadError by remember(file) { mutableStateOf<String?>(null) }
    var tooLarge by remember(file) { mutableStateOf(false) }
    var saving by remember(file) { mutableStateOf(false) }
    var saveError by remember(file) { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    LaunchedEffect(file) {
        loading = true
        loadError = null
        tooLarge = false
        val result = withContext(Dispatchers.IO) {
            when {
                !file.isFile -> EditorLoadResult.Error("This file no longer exists.")
                file.length() > EDITOR_MAX_FILE_BYTES -> EditorLoadResult.TooLarge(file.length())
                else -> try {
                    EditorLoadResult.Loaded(file.readText(Charsets.UTF_8))
                } catch (error: Exception) {
                    EditorLoadResult.Error(
                        "Unable to read this file (${error.javaClass.simpleName})."
                    )
                }
            }
        }
        when (result) {
            is EditorLoadResult.Loaded -> {
                content = result.text
                savedContent = result.text
            }
            is EditorLoadResult.TooLarge -> {
                tooLarge = true
                loadError = "This file is too large to edit (${formatEditorBytes(result.sizeBytes)})."
            }
            is EditorLoadResult.Error -> loadError = result.message
        }
        loading = false
    }

    val isDirty = !loading && loadError == null && content != savedContent
    val canSave = isDirty && !saving

    fun save() {
        if (!canSave) return
        val textToSave = content
        saving = true
        saveError = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    TermuxWorkspace.overwriteTextFile(root, relativePath, textToSave)
                }
            }
            saving = false
            if (result.isSuccess) {
                savedContent = textToSave
                onSaved()
            } else {
                saveError = result.exceptionOrNull()?.message ?: "Unable to save this file."
            }
        }
    }

    fun requestClose() {
        if (isDirty) {
            showDiscardDialog = true
        } else {
            onClose()
        }
    }

    BackHandler(onBack = ::requestClose)

    Column(
        modifier
            .fillMaxSize()
            .background(Night)
            .padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = ::requestClose) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back to workspace",
                    tint = TextHigh,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    color = TextHigh,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = relativePath,
                    color = TextSoft,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(
                onClick = ::save,
                enabled = canSave,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Save,
                    contentDescription = null,
                    tint = if (canSave) Aqua else TextSoft,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = if (saving) "Saving..." else "Save",
                    color = if (canSave) Aqua else TextSoft,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        saveError?.let { error ->
            Text(
                text = error,
                color = Danger,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> CircularProgressIndicator(color = Aqua, strokeWidth = 2.dp)
                loadError != null || tooLarge -> Text(
                    text = loadError ?: "Unable to open this file.",
                    color = TextSoft,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(24.dp),
                )
                else -> OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    modifier = Modifier.fillMaxSize(),
                    textStyle = TextStyle(
                        color = TextHigh,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        fontFamily = FontFamily.Monospace,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextHigh,
                        unfocusedTextColor = TextHigh,
                        disabledTextColor = TextHigh,
                        cursorColor = Aqua,
                        focusedBorderColor = Aqua,
                        unfocusedBorderColor = CardStroke,
                        focusedContainerColor = FieldSurface,
                        unfocusedContainerColor = FieldSurface,
                        disabledContainerColor = FieldSurface,
                    ),
                )
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = EditorDialogSurface,
            title = {
                Text(
                    text = "Discard changes?",
                    color = TextHigh,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "Your unsaved changes to ${file.name} will be lost.",
                    color = TextSoft,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onClose()
                    },
                ) {
                    Text("Discard", color = Danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep editing", color = TextSoft)
                }
            },
        )
    }
}

private sealed class EditorLoadResult {
    data class Loaded(val text: String) : EditorLoadResult()
    data class TooLarge(val sizeBytes: Long) : EditorLoadResult()
    data class Error(val message: String) : EditorLoadResult()
}

@SuppressLint("DefaultLocale")
private fun formatEditorBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
}

@file:Suppress("SpellCheckingInspection")

package com.naira.assistant.presentation.settings.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.SettingsVoice
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.core.sound.live.GeminiLiveSpec
import com.naira.assistant.domain.settings.AssistantCharacter
import com.naira.assistant.domain.settings.AssistantLanguage
import com.naira.assistant.domain.settings.RelationType
import com.naira.assistant.presentation.settings.model.SettingsNode
import com.naira.assistant.presentation.settings.page.SettingsPageContext

private data class AssistantOption(
    val key: String,
    val title: String,
    val subtitle: String? = null,
)

private fun personalitySummary(character: AssistantCharacter): String = when (character) {
    AssistantCharacter.NAIRA -> "Warm, grounded, and close to you."
    AssistantCharacter.VENOM -> "Bold, playful, and fiercely loyal."
    AssistantCharacter.JERVIS -> "Calm, precise, and dependable."
}

@Composable
internal fun AssistantCardsPage(context: SettingsPageContext) {
    val state = context.state
    var showNameDialog by remember { mutableStateOf(false) }
    var showPersonalityDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showResponseStyleDialog by remember { mutableStateOf(false) }
    var showVoiceDialog by remember { mutableStateOf(false) }
    var showVoiceModelDialog by remember { mutableStateOf(false) }

    val items = listOf(
        SettingsNode.Item(
            id = "assistant-name",
            title = "Assistant Name",
            subtitle = state.assistantName,
            icon = Icons.Outlined.SmartToy,
            onClick = { showNameDialog = true },
        ),
        SettingsNode.Item(
            id = "assistant-personality",
            title = "Personality",
            subtitle = state.assistantCharacter.displayName,
            icon = Icons.Outlined.AutoAwesome,
            onClick = { showPersonalityDialog = true },
        ),
        SettingsNode.Item(
            id = "assistant-language",
            title = "Language",
            subtitle = state.assistantLanguage.label,
            icon = Icons.Outlined.Language,
            onClick = { showLanguageDialog = true },
        ),
        SettingsNode.Item(
            id = "assistant-response-style",
            title = "Response style",
            subtitle = state.relationship.title,
            icon = Icons.Outlined.People,
            onClick = { showResponseStyleDialog = true },
        ),
        SettingsNode.Item(
            id = "assistant-voice",
            title = "Voice",
            subtitle = state.geminiTtsVoice,
            icon = Icons.Outlined.GraphicEq,
            onClick = { showVoiceDialog = true },
        ),
        SettingsNode.Item(
            id = "assistant-voice-model",
            title = "Voice model",
            subtitle = GeminiLiveSpec.voiceModelLabel(state.liveModel),
            icon = Icons.Outlined.SettingsVoice,
            onClick = { showVoiceModelDialog = true },
        ),
    )

    NodeCard(items, onOpenCategory = {})

    if (showNameDialog) {
        AssistantNameDialog(
            initialName = state.assistantName,
            onSave = { name ->
                context.onSaveAssistantName(name)
                showNameDialog = false
            },
            onDismiss = { showNameDialog = false },
        )
    }

    if (showPersonalityDialog) {
        AssistantOptionDialog(
            title = "Personality",
            selectedKey = state.assistantCharacter.name,
            options = AssistantCharacter.entries.map { character ->
                AssistantOption(
                    key = character.name,
                    title = character.displayName,
                    subtitle = personalitySummary(character),
                )
            },
            onSelect = { key ->
                AssistantCharacter.entries
                    .firstOrNull { it.name == key }
                    ?.let(context.onSaveAssistantCharacter)
                showPersonalityDialog = false
            },
            onDismiss = { showPersonalityDialog = false },
        )
    }

    if (showLanguageDialog) {
        AssistantOptionDialog(
            title = "Language",
            selectedKey = state.assistantLanguage.name,
            options = AssistantLanguage.entries.map { language ->
                AssistantOption(key = language.name, title = language.label)
            },
            onSelect = { key ->
                AssistantLanguage.entries
                    .firstOrNull { it.name == key }
                    ?.let(context.onSaveLanguage)
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false },
        )
    }

    if (showResponseStyleDialog) {
        AssistantOptionDialog(
            title = "Response style",
            selectedKey = state.relationship.name,
            options = RelationType.entries.map { relationship ->
                AssistantOption(
                    key = relationship.name,
                    title = relationship.title,
                    subtitle = relationship.summary,
                )
            },
            onSelect = { key ->
                RelationType.entries
                    .firstOrNull { it.name == key }
                    ?.let(context.onSaveRelationship)
                showResponseStyleDialog = false
            },
            onDismiss = { showResponseStyleDialog = false },
        )
    }

    if (showVoiceDialog) {
        val character = state.assistantCharacter
        AssistantOptionDialog(
            title = "Voice",
            selectedKey = state.geminiTtsVoice,
            options = character.voice.localVoiceGender.geminiVoiceNames.map { voiceName ->
                AssistantOption(
                    key = voiceName,
                    title = voiceName,
                    subtitle = if (voiceName == character.voice.geminiVoiceName) "Default" else null,
                )
            },
            onSelect = { voiceName ->
                context.onSaveGeminiTtsVoice(voiceName)
                showVoiceDialog = false
            },
            onDismiss = { showVoiceDialog = false },
        )
    }

    if (showVoiceModelDialog) {
        AssistantOptionDialog(
            title = "Voice model",
            selectedKey = GeminiLiveSpec.normalizedModel(state.liveModel),
            options = GeminiLiveSpec.VOICE_MODELS.map { model ->
                AssistantOption(
                    key = model.id,
                    title = model.label,
                    subtitle = model.id,
                )
            },
            onSelect = { modelId ->
                context.onSaveVoiceModel(modelId)
                showVoiceModelDialog = false
            },
            onDismiss = { showVoiceModelDialog = false },
        )
    }
}

@Composable
private fun AssistantOptionDialog(
    title: String,
    selectedKey: String,
    options: List<AssistantOption>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RowSurface,
        title = {
            Text(
                text = title,
                color = TextHigh,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEach { option ->
                    val selected = option.key == selectedKey
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) Aqua.copy(alpha = 0.12f) else OptionSurface)
                            .border(
                                width = 1.dp,
                                color = if (selected) Aqua.copy(alpha = 0.55f)
                                else CardStroke.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { onSelect(option.key) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = option.title,
                                color = if (selected) Aqua else TextHigh,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            option.subtitle?.takeIf { it.isNotBlank() }?.let { summary ->
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = summary,
                                    color = TextSoft,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (selected) {
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "Selected",
                                tint = Aqua,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = TextSoft)
            }
        },
    )
}

@Composable
private fun AssistantNameDialog(
    initialName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RowSurface,
        title = {
            Text(
                text = "Assistant Name",
                color = TextHigh,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column {
                Text(
                    text = "The name your assistant goes by.",
                    color = TextSoft,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("e.g. Naira", color = TextSoft.copy(alpha = 0.5f)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name.trim()) },
                enabled = name.isNotBlank(),
            ) {
                Text("Save", color = Aqua, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSoft)
            }
        },
    )
}

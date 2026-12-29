package com.naira.assistant.presentation.settings.page

import com.naira.assistant.core.sound.SpeechEngine
import com.naira.assistant.domain.settings.AssistantLanguage
import com.naira.assistant.domain.settings.AssistantCharacter
import com.naira.assistant.domain.settings.AssistantProvider
import com.naira.assistant.domain.settings.AssistantThinkingMode
import com.naira.assistant.domain.settings.EmailContact
import com.naira.assistant.domain.settings.Gender
import com.naira.assistant.domain.settings.RelationType
import com.naira.assistant.presentation.settings.model.EditField
import com.naira.assistant.presentation.settings.permission.PermissionActions
import com.naira.assistant.presentation.settings.permission.PermissionStatus
import com.naira.assistant.presentation.settings.screen.SettingsState

internal data class SettingsPageContext(
    val state: SettingsState,
    val permissionStatus: PermissionStatus,
    val permissionActions: PermissionActions,
    val onSaveActiveProvider: (AssistantProvider) -> Unit,
    val onEditKey: (AssistantProvider) -> Unit,
    val onEditField: (EditField) -> Unit,
    val onEditEmailContact: (EmailContact?) -> Unit,
    val onSaveGender: (Gender) -> Unit,
    val onSaveAssistantCharacter: (AssistantCharacter) -> Unit,
    val onSaveGeminiTtsVoice: (String) -> Unit,
    val onSaveVoiceModel: (String) -> Unit,
    val onSaveRelationship: (RelationType) -> Unit,
    val onSaveLanguage: (AssistantLanguage) -> Unit,
    val onSaveAssistantThinkingMode: (AssistantThinkingMode) -> Unit,
    val onSaveSpeechEngine: (SpeechEngine) -> Unit,
    val onToggleWakeWordService: (Boolean) -> Unit,
    val onToggleLongTermMemory: (Boolean) -> Unit,
    val onToggleTerminal: (Boolean) -> Unit,
    /** Makes the terminal match [isolated]; turning it off asks for the storage permission first. */
    val onToggleSandbox: (Boolean) -> Unit,
    val onOpenTerminal: () -> Unit,
    val onToggleSkills: (Boolean) -> Unit,
    val onOpenSkills: () -> Unit,
    val onBackupSettings: () -> Unit,
    val onRestoreSettings: () -> Unit,
    val onLogout: () -> Unit,
)

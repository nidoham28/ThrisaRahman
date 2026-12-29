package com.naira.assistant.presentation.main.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.naira.assistant.core.sound.VoiceState
import com.naira.assistant.core.sound.VoiceVisualState
import com.naira.assistant.core.sound.visualState
import com.naira.assistant.core.theme.HeroBrush
import com.naira.assistant.core.theme.HeroShape
import com.naira.assistant.core.theme.HeroStroke
import com.naira.assistant.domain.settings.InterfaceSettingsStorage
import com.naira.assistant.orb.AiOrb
import com.naira.assistant.orb.OrbState

// ───────────────────────── Hero ─────────────────────────
@Composable
fun HeroCard(
    voice: VoiceState,
    modifier: Modifier = Modifier,
    level: Float? = null,
    displayName: String = "User",
    avatarType: String = InterfaceSettingsStorage.AVATAR_TYPE_ORB,
    avatarImageUri: String? = null,
) {
    Column(
        modifier
            .fillMaxSize()
            .clip(HeroShape)
            .background(HeroBrush)
            .border(1.dp, HeroStroke, HeroShape),
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            AssistantAvatar(
                voice = voice,
                modifier = Modifier.fillMaxSize(),
                level = level,
                avatarType = avatarType,
                avatarImageUri = avatarImageUri,
            )
        }
    }
}

private fun VoiceState.toOrbState(): OrbState = when (visualState) {
    VoiceVisualState.Idle -> OrbState.Idle
    VoiceVisualState.Listening -> OrbState.Listening
    VoiceVisualState.Thinking -> OrbState.Thinking
    VoiceVisualState.Speaking -> OrbState.Speaking
}

@Composable
fun AssistantAvatar(
    voice: VoiceState,
    modifier: Modifier = Modifier,
    level: Float? = null,
    avatarType: String = InterfaceSettingsStorage.AVATAR_TYPE_ORB,
    avatarImageUri: String? = null,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter,
    ) {
        AiOrb(
            state = voice.toOrbState(),
            modifier = Modifier.fillMaxSize(),
            level = level,
        )
    }
}
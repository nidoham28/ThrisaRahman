package com.naira.assistant.presentation.main.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.naira.assistant.core.sound.VoiceState
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.ErrorSoft
import com.naira.assistant.core.theme.HeroBrush
import com.naira.assistant.core.theme.HeroShape
import com.naira.assistant.core.theme.HeroStroke
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.core.util.GreetingProvider
import com.naira.assistant.orb.AiOrb
import com.naira.assistant.orb.OrbState
import com.naira.assistant.R
import com.naira.assistant.domain.settings.InterfaceSettingsStorage
import coil3.compose.AsyncImage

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
    // Greeting refreshes on resume + at midnight while the card is visible.
    // Falls back to recomputing on cheap recompositions too — the provider
    // is a pure function of clock, so caching only saves allocation.
    val provider = remember { GreetingProvider() }
    var greeting by remember { mutableStateOf(provider.currentMessage()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        greeting = provider.currentMessage()
    }
    LaunchedEffect(Unit) {
        // Cheap ticker: wake at each minute boundary so "Good morning" →
        // "Good afternoon" flips without a full app restart.
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            greeting = provider.currentMessage()
        }
    }

    // Treat the placeholder default as "no name configured". Users whose
    // legal name is literally "User" are vanishingly rare; if that ever
    // matters, pass a distinct sentinel from the caller instead.
    val name = displayName.trim().takeUnless {
        it.isBlank() || it.equals("User", ignoreCase = true)
    }
    val hasFaceImage = avatarType == InterfaceSettingsStorage.AVATAR_TYPE_FEMALE_1 && avatarImageUri != null

    Column(
        modifier
            .fillMaxSize()
            .clip(HeroShape)
            .background(HeroBrush)
            .border(1.dp, HeroStroke, HeroShape),
    ) {
        // Orb takes remaining height and scales to fit.
        Box(
            Modifier.weight(1f).fillMaxWidth().then(
                if (hasFaceImage) Modifier else Modifier.padding(vertical = 8.dp)
            ),
            contentAlignment = if (hasFaceImage) Alignment.BottomCenter else Alignment.Center,
        ) {
            AssistantAvatar(
                voice = voice,
                modifier = Modifier.fillMaxSize(),
                level = level,
                avatarType = avatarType,
                avatarImageUri = avatarImageUri,
            )
            if (hasFaceImage && voice !is VoiceState.Idle) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.42f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    StatusLabel(voice)
                }
            }
        }

        // Status area. heightIn (not height) so multi-line errors and large
        // font scales grow the box instead of clipping. Reserved *minimum*
        // keeps the orb's size stable when status is Idle.
        if (!hasFaceImage) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                StatusLabel(voice)
            }
        }
    }
}

@Composable
private fun StatusLabel(voice: VoiceState) {
    when (voice) {
        is VoiceState.Idle -> Unit

        is VoiceState.Preparing -> StatusChip("GETTING READY")
        is VoiceState.WakeWordListening -> StatusChip("SAY HEY, HELLO OR WAKEUP ASSISTANT")
        is VoiceState.Listening -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            StatusChip(
                when {
                    voice.requiresManualTurnEnd && voice.partial.isNotBlank() ->
                        "HEARING YOU · TAP TO FINISH"
                    voice.requiresManualTurnEnd -> "SPEAK NOW · TAP TO FINISH"
                    voice.partial.isNotBlank() -> "HEARING YOU"
                    else -> "SPEAK NOW"
                }
            )
            if (voice.partial.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = voice.partial,
                    color = TextHigh,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        is VoiceState.Transcribing -> StatusChip("TRANSCRIBING")
        is VoiceState.Thinking -> StatusChip("THINKING")
        is VoiceState.Speaking -> StatusChip("SPEAKING")

        is VoiceState.Error -> Text(
            text = voice.message,
            color = ErrorSoft,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 3,
        )
    }
}

@Composable
private fun StatusChip(label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(Aqua.copy(alpha = 0.10f))
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Box(
            Modifier
                .size(6.dp)
                .background(Aqua, CircleShape)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            color = Aqua,
            fontSize = 12.sp,
            letterSpacing = 1.4.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Maps the app's voice state to the orb's visual mode. */
private fun VoiceState.toOrbState(): OrbState = when (this) {
    is VoiceState.Preparing -> OrbState.Thinking
    is VoiceState.WakeWordListening -> OrbState.Listening
    is VoiceState.Listening -> OrbState.Listening
    is VoiceState.Transcribing -> OrbState.Thinking
    is VoiceState.Thinking -> OrbState.Thinking
    is VoiceState.Speaking -> OrbState.Speaking
    is VoiceState.Idle,
    is VoiceState.Error -> OrbState.Idle
}

@Composable
fun AssistantAvatar(
    voice: VoiceState,
    modifier: Modifier = Modifier,
    level: Float? = null,
    avatarType: String = InterfaceSettingsStorage.AVATAR_TYPE_ORB,
    avatarImageUri: String? = null,
) {
    // AiOrb already sets a state-aware contentDescription
    // ("Assistant listening", "Assistant thinking", etc.). Do NOT wrap it
    // in another semantics { contentDescription = … } — that hides the
    // state from TalkBack and (previously) shipped the wrong assistant
    // name ("Bondhu") hardcoded.
    Box(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (avatarType == InterfaceSettingsStorage.AVATAR_TYPE_FEMALE_1) {
            if (avatarImageUri != null) {
                AsyncImage(
                    model = avatarImageUri,
                    contentDescription = stringResource(R.string.customize_avatar_face_content_description),
                    contentScale = ContentScale.Fit,
                    // Anchor the image to the bottom edge of the hero card so it
                    // grows from bottom to top instead of floating in the center.
                    alignment = Alignment.BottomCenter,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = stringResource(R.string.customize_avatar_choose_face_hint),
                    color = TextSoft,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        } else {
            AiOrb(
                state = voice.toOrbState(),
                modifier = Modifier.fillMaxSize(),
                level = level,
            )
        }
    }
}
@file:Suppress("SpellCheckingInspection")

package com.naira.assistant.presentation.settings.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.sound.SpeechEngine
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.OnAqua
import com.naira.assistant.core.theme.SuccessAccent
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.core.theme.WarningAccent
import com.naira.assistant.domain.settings.AssistantProvider
import com.naira.assistant.presentation.settings.page.SettingsPageContext
import kotlinx.coroutines.launch

private enum class KeyStatus { MISSING, READY, ERROR }

private val cardProviders = listOf(
    AssistantProvider.GEMINI,
    AssistantProvider.OPENROUTER,
    AssistantProvider.TOKENS_BD,
)

private fun providerTitle(provider: AssistantProvider): String = "Chat - ${provider.displayName}"

private fun providerSubtext(provider: AssistantProvider): String = when (provider) {
    AssistantProvider.GEMINI -> "Powers chat responses through the Gemini API."
    AssistantProvider.OPENROUTER -> "Powers chat responses through OpenRouter models."
    AssistantProvider.TOKENS_BD -> "Powers chat responses through Tokens BD models."
    AssistantProvider.CUSTOM -> "API key used for your custom provider."
}

private fun providerPlaceholder(provider: AssistantProvider): String = when (provider) {
    AssistantProvider.GEMINI -> "Paste your Gemini API key"
    AssistantProvider.OPENROUTER -> "Paste your OpenRouter API key"
    AssistantProvider.TOKENS_BD -> "Paste your Tokens BD API key"
    AssistantProvider.CUSTOM -> "Paste your API key"
}

private fun freeKeyLabel(provider: AssistantProvider): String = when (provider) {
    AssistantProvider.GEMINI -> "Get a free key at Google AI Studio"
    AssistantProvider.OPENROUTER -> "Get a free key at OpenRouter"
    AssistantProvider.TOKENS_BD -> "Get a free key at Tokens BD"
    AssistantProvider.CUSTOM -> "Get a free key at Custom Provider"
}

private fun freeKeyUrl(provider: AssistantProvider): String? = when (provider) {
    AssistantProvider.GEMINI -> "https://aistudio.google.com/app/apikey"
    AssistantProvider.OPENROUTER -> "https://openrouter.ai/keys"
    AssistantProvider.TOKENS_BD -> "https://tokens.bd"
    AssistantProvider.CUSTOM -> null
}

@Composable
internal fun ProviderCardsPage(
    context: SettingsPageContext,
    onSaveProviderKey: (AssistantProvider, String) -> Unit,
) {
    val state = context.state
    val uriHandler = LocalUriHandler.current
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SettingsSectionTag("Chat")
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            cardProviders.forEach { provider ->
                ProviderKeyCard(
                    provider = provider,
                    title = providerTitle(provider),
                    subtext = providerSubtext(provider),
                    selected = state.selectedProvider == provider,
                    existingKey = state.keyFor(provider),
                    customBaseUrl = state.customProviderBaseUrl,
                    onSelect = { context.onSaveActiveProvider(provider) },
                    onSaveKey = { key -> onSaveProviderKey(provider, key) },
                    onOpenUrl = { url ->
                        try {
                            uriHandler.openUri(url)
                        } catch (_: Exception) {
                        }
                    },
                )
            }
        }
        SettingsSectionTag("Voice")
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SystemVoiceCard(
                active = state.speechEngine == SpeechEngine.SYSTEM,
                onSelect = { context.onSaveSpeechEngine(SpeechEngine.SYSTEM) },
            )
            NekoVoiceCard(
                active = state.speechEngine == SpeechEngine.NEKO,
                onSelect = { context.onSaveSpeechEngine(SpeechEngine.NEKO) },
            )
            GeminiVoiceCard(
                context = context,
                onSaveProviderKey = onSaveProviderKey,
                onOpenUrl = { url ->
                    try {
                        uriHandler.openUri(url)
                    } catch (_: Exception) {
                    }
                },
            )
        }
    }
}

@Composable
private fun ProviderKeyCard(
    provider: AssistantProvider,
    title: String,
    subtext: String,
    selected: Boolean,
    existingKey: String,
    customBaseUrl: String,
    onSelect: () -> Unit,
    onSaveKey: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    readyLabel: String = "Ready",
) {
    var input by remember(provider, existingKey) { mutableStateOf(existingKey) }
    var status by remember(provider, existingKey) {
        mutableStateOf(if (existingKey.isBlank()) KeyStatus.MISSING else KeyStatus.READY)
    }
    var errorText by remember(provider, existingKey) { mutableStateOf<String?>(null) }
    var checking by remember(provider) { mutableStateOf(false) }
    var saved by remember(provider) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val url = freeKeyUrl(provider)

    val statusLabel = when (status) {
        KeyStatus.MISSING -> "Add a key"
        KeyStatus.READY -> readyLabel
        KeyStatus.ERROR -> "Not working"
    }
    val statusColor = when (status) {
        KeyStatus.MISSING -> WarningAccent
        KeyStatus.READY -> SuccessAccent
        KeyStatus.ERROR -> WarningAccent
    }
    val statusIcon = if (status == KeyStatus.READY) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(RowSurface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) Aqua.copy(alpha = 0.7f) else CardStroke.copy(alpha = 0.8f),
                shape = RoundedCornerShape(22.dp),
            )
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onSelect),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = if (selected) Aqua else TextHigh,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = subtext,
                        color = TextSoft,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = statusLabel,
                        color = statusColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        OutlinedTextField(
            value = input,
            onValueChange = { value ->
                input = value
                saved = false
                errorText = null
                status = KeyStatus.MISSING
            },
            singleLine = true,
            enabled = !checking,
            placeholder = {
                Text(
                    text = providerPlaceholder(provider),
                    color = TextSoft.copy(alpha = 0.55f),
                    fontSize = 14.sp,
                )
            },
            textStyle = LocalTextStyle.current.copy(
                color = TextHigh,
                fontSize = 15.sp,
            ),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Box(
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    when {
                        checking -> Aqua.copy(alpha = 0.55f)
                        saved -> Aqua.copy(alpha = 0.75f)
                        else -> Aqua
                    }
                )
                .clickable(enabled = !checking) {
                    if (checking) return@clickable
                    checking = true
                    saved = false
                    errorText = null
                    scope.launch {
                        when (val result = ProviderKeyValidator.check(provider, input, customBaseUrl)) {
                            ProviderKeyCheck.Valid -> {
                                onSaveKey(input.trim())
                                status = KeyStatus.READY
                                errorText = null
                                saved = true
                            }
                            is ProviderKeyCheck.Invalid -> {
                                status = KeyStatus.ERROR
                                errorText = result.message
                                saved = false
                            }
                        }
                        checking = false
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = when {
                    checking -> "checking"
                    saved -> "saved"
                    else -> "SAVE"
                },
                color = OnAqua,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }

        errorText?.takeIf { it.isNotBlank() }?.let { message ->
            Text(
                text = message,
                color = WarningAccent,
                fontSize = 12.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }

        url?.let { link ->
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onOpenUrl(link) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = freeKeyLabel(provider),
                    color = Aqua,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = Aqua,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SystemVoiceCard(
    active: Boolean,
    onSelect: () -> Unit,
) {
    val statusLabel = if (active) "Active" else "Inactive"
    val statusColor = if (active) SuccessAccent else WarningAccent
    val statusIcon = if (active) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(RowSurface)
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) Aqua.copy(alpha = 0.7f) else CardStroke.copy(alpha = 0.8f),
                shape = RoundedCornerShape(22.dp),
            )
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onSelect),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Voice - System",
                    color = if (active) Aqua else TextHigh,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Speaks replies with your device's built-in text-to-speech.",
                    color = TextSoft,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = statusLabel,
                    color = statusColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun NekoVoiceCard(
    active: Boolean,
    onSelect: () -> Unit,
) {
    val statusLabel = if (active) "Active" else "Inactive"
    val statusColor = if (active) SuccessAccent else WarningAccent
    val statusIcon = if (active) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(RowSurface)
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) Aqua.copy(alpha = 0.7f) else CardStroke.copy(alpha = 0.8f),
                shape = RoundedCornerShape(22.dp),
            )
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onSelect),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Voice - Neko Speak",
                    color = if (active) Aqua else TextHigh,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Offline Neko Speak voice (Charvi) running fully on-device.",
                    color = TextSoft,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = statusLabel,
                    color = statusColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun GeminiVoiceCard(
    context: SettingsPageContext,
    onSaveProviderKey: (AssistantProvider, String) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val state = context.state
    val active = state.speechEngine == SpeechEngine.ADVANCED
    ProviderKeyCard(
        provider = AssistantProvider.GEMINI,
        title = "Voice - Gemini",
        subtext = "Powers speech output through the Gemini TTS API.",
        selected = active,
        existingKey = state.keyFor(AssistantProvider.GEMINI),
        customBaseUrl = state.customProviderBaseUrl,
        onSelect = { context.onSaveSpeechEngine(SpeechEngine.ADVANCED) },
        onSaveKey = { key -> onSaveProviderKey(AssistantProvider.GEMINI, key) },
        onOpenUrl = onOpenUrl,
        readyLabel = if (active) "Active" else "Ready",
    )
}


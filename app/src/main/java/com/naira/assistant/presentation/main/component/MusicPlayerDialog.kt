package com.naira.assistant.presentation.main.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.rememberSliderState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.naira.assistant.core.sound.AppMediaPlayer
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.Night
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.core.util.formatDurationMs

private val PlayerSurface = Color(0xFF111E2C)

/**
 * Fullscreen now-playing surface opened from the homepage Music card.
 *
 * Dismissing this dialog only hides the UI; playback continues in the media
 * notification and system media controls.
 */
@Composable
fun MusicPlayerDialog(onDismiss: () -> Unit) {
    val playback by AppMediaPlayer.state.collectAsStateWithLifecycle()
    val track = AppMediaPlayer.current()
    var isSeeking by remember(playback.videoId, playback.title) { mutableStateOf(false) }
    val sliderState = rememberSliderState(value = playback.progress)

    LaunchedEffect(playback.progress, isSeeking) {
        if (!isSeeking) sliderState.value = playback.progress
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
        ) {
            val artworkSize = minOf(maxWidth - 40.dp, maxHeight * 0.38f)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .background(PlayerSurface)
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NOW PLAYING",
                            color = Aqua,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.4.sp,
                        )
                        Text(
                            text = "Music",
                            color = TextHigh,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close music player",
                            tint = TextSoft,
                        )
                    }
                }

                if (playback.isActive) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.SpaceEvenly,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(artworkSize)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xFF1B2B3D)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MusicNote,
                                contentDescription = null,
                                tint = Aqua.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxSize(0.28f),
                            )
                            track?.thumbnailUrl?.takeIf(String::isNotBlank)?.let { imageUrl ->
                                AsyncImage(
                                    model = imageUrl,
                                    contentDescription = "Album artwork",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = playback.title ?: "Unknown track",
                                color = TextHigh,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                            playback.channel?.takeIf(String::isNotBlank)?.let { channel ->
                                Text(
                                    text = channel,
                                    color = TextSoft,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Slider(
                            state = sliderState,
                            onValueChange = { isSeeking = true },
                            onValueChangeFinished = {
                                if (playback.durationMs > 0L) {
                                    AppMediaPlayer.seekTo(
                                        (sliderState.value * playback.durationMs).toLong(),
                                    )
                                }
                                isSeeking = false
                            },
                            enabled = playback.durationMs > 0L,
                            colors = SliderDefaults.colors(
                                thumbColor = Aqua,
                                activeTrackColor = Aqua,
                                inactiveTrackColor = TextSoft.copy(alpha = 0.3f),
                            ),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = formatDurationMs(
                                    if (isSeeking) {
                                        (sliderState.value * playback.durationMs).toLong()
                                    } else {
                                        playback.positionMs
                                    },
                                ),
                                color = TextSoft,
                                fontSize = 12.sp,
                            )
                            Text(
                                text = formatDurationMs(playback.durationMs),
                                color = TextSoft,
                                fontSize = 12.sp,
                            )
                        }
                        TransportControls(
                            isPlaying = playback.isPlaying,
                            onToggle = {
                                if (playback.isPlaying) AppMediaPlayer.pause()
                                else AppMediaPlayer.resume()
                            },
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MusicNote,
                            contentDescription = null,
                            tint = Aqua,
                            modifier = Modifier.size(72.dp),
                        )
                        Text(
                            text = "Nothing is playing",
                            color = TextHigh,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                        Text(
                            text = "Ask Naira to play music, then open this player again.",
                            color = TextSoft,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransportControls(
    isPlaying: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { AppMediaPlayer.seekBy(-AppMediaPlayer.SKIP_STEP_MS) }) {
            Icon(
                imageVector = Icons.Outlined.FastRewind,
                contentDescription = "Rewind 10 seconds",
                tint = TextHigh,
            )
        }
        FilledIconButton(
            onClick = onToggle,
            modifier = Modifier.size(64.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = Aqua,
                contentColor = Night,
            ),
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                modifier = Modifier.size(32.dp),
            )
        }
        IconButton(onClick = { AppMediaPlayer.seekBy(AppMediaPlayer.SKIP_STEP_MS) }) {
            Icon(
                imageVector = Icons.Outlined.FastForward,
                contentDescription = "Forward 10 seconds",
                tint = TextHigh,
            )
        }
    }
}

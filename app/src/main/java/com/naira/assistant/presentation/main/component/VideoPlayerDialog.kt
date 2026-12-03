package com.naira.assistant.presentation.main.component

import android.widget.MediaController
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.naira.assistant.core.sound.AppMediaPlayer
import com.naira.assistant.core.sound.VideoPlaybackController
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.core.util.formatDurationMs
import kotlinx.coroutines.delay

/** Panel colour, matching the app's dark surfaces. */
private val PopupSurface = Color(0xFF111E2C)

/**
 * In-app video popup for `play_youtube_video`.
 *
 * Streams the resolved video URL in a [android.widget.VideoView] and exposes the
 * same controls as the audio notification — rewind 10 s, play/pause, forward
 * 10 s — plus a scrubber and close. A [MediaController] is attached as well, so
 * the platform's transport controls are reachable by tapping the video.
 *
 * This composable owns all of the video state: unlike audio, video never leaves
 * the popup, so there is no background receiver to keep in sync.
 */
@Composable
fun VideoPlayerDialog(
    request: VideoPlaybackController.Request,
    onDismiss: () -> Unit,
) {
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(request.durationMs) }
    var bufferedPercent by remember { mutableIntStateOf(0) }

    // Non-null while the user drags the scrubber; the ticker must not overwrite
    // the preview position with the player's stale one meanwhile.
    var scrubFraction by remember { mutableStateOf<Float?>(null) }

    // Held so the buttons drive the same VideoView the AndroidView created.
    var videoView by remember { mutableStateOf<android.widget.VideoView?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        // Not dismissable by an outside tap: a stray tap must not kill playback.
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(20.dp))
                .background(PopupSurface)
                .padding(bottom = 8.dp),
        ) {
            VideoPopupHeader(request = request, onDismiss = onDismiss)

            VideoSurface(
                streamUrl = request.streamUrl,
                isBuffering = isBuffering && !failed,
                failed = failed,
                onPrepared = { view ->
                    videoView = view
                    isBuffering = false
                    durationMs = runCatching { view.duration.toLong() }.getOrDefault(0L)
                },
                onCompletion = {
                    isPlaying = false
                    positionMs = durationMs
                },
                onError = {
                    isBuffering = false
                    isPlaying = false
                    failed = true
                },
            )

            // Position ticker: reads the VideoView once per second so the
            // scrubber tracks playback without a callback per frame. Skipped
            // while scrubbing so the preview time is not yanked backwards.
            LaunchedEffect(videoView, failed) {
                val view = videoView ?: return@LaunchedEffect
                while (true) {
                    runCatching {
                        if (view.duration > 0) durationMs = view.duration.toLong()
                        if (view.currentPosition >= 0 && scrubFraction == null) {
                            positionMs = view.currentPosition.toLong()
                        }
                        bufferedPercent = view.bufferPercentage.coerceIn(0, 100)
                        isPlaying = view.isPlaying
                    }
                    delay(1_000L)
                }
            }

            val duration = durationMs
            val scrubbed = scrubFraction
            val progress = if (duration > 0L) {
                scrubbed ?: (positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            // Show the time the finger points at, not the last committed seek.
            val displayPositionMs = if (scrubbed != null && duration > 0L) {
                (scrubbed * duration).toLong()
            } else {
                positionMs
            }

            MediaScrubber(
                progress = progress,
                enabled = duration > 0L && !failed,
                bufferedProgress = (bufferedPercent / 100f).takeIf { duration > 0L },
                label = "Video position, ${formatDurationMs(displayPositionMs)} " +
                    "of ${formatDurationMs(duration)}",
                onScrubChange = { scrubFraction = it },
                onSeek = { fraction ->
                    if (duration > 0L) {
                        val target = (fraction * duration).toLong()
                        videoView?.let { view -> runCatching { view.seekTo(target.toInt()) } }
                        positionMs = target
                    }
                },
                modifier = Modifier.padding(horizontal = 12.dp),
            )

            ScrubberTimeRow(
                positionMs = displayPositionMs,
                durationMs = duration,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            VideoTransportControls(
                isPlaying = isPlaying,
                durationMs = durationMs,
                positionOf = {
                    videoView?.let { view ->
                        runCatching { view.currentPosition.toLong() }.getOrDefault(0L)
                    } ?: 0L
                },
                onSeekTo = { target ->
                    videoView?.let { view -> runCatching { view.seekTo(target.toInt()) } }
                    positionMs = target
                },
                onToggle = {
                    val view = videoView ?: return@VideoTransportControls
                    if (view.isPlaying) {
                        view.pause()
                        isPlaying = false
                    } else {
                        // Restart after completion instead of staying at the end.
                        if (durationMs > 0 && positionMs >= durationMs - 250) {
                            view.seekTo(0)
                            positionMs = 0
                        }
                        view.start()
                        isPlaying = true
                    }
                },
            )
        }
    }

    // Closing the popup must also release the decoder, otherwise it keeps the
    // video surface alive in the background.
    DisposableEffect(Unit) {
        onDispose {
            videoView?.let { view -> runCatching { view.stopPlayback() } }
            videoView = null
        }
    }
}

/** Title row with the channel name and the close button. */
@Composable
private fun VideoPopupHeader(
    request: VideoPlaybackController.Request,
    onDismiss: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = request.title,
                color = TextHigh,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            request.channel?.takeIf { it.isNotBlank() }?.let { channel ->
                Text(
                    text = channel,
                    color = TextSoft,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Outlined.Close, contentDescription = "Close video", tint = TextSoft)
        }
    }
}

/**
 * The video surface itself.
 *
 * `AndroidView` reuses one [android.widget.VideoView]; the callbacks are wired in
 * [factory] because that is where the view is created, and every listener is
 * attached before `setVideoPath` so a fast local failure cannot arrive before the
 * error handler exists.
 */
@Composable
private fun VideoSurface(
    streamUrl: String,
    isBuffering: Boolean,
    failed: Boolean,
    onPrepared: (android.widget.VideoView) -> Unit,
    onCompletion: () -> Unit,
    onError: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { context ->
                android.widget.VideoView(context).apply {
                    val controller = MediaController(context)
                    controller.setAnchorView(this)
                    setMediaController(controller)

                    setOnPreparedListener { player ->
                        // VideoView does not auto-start after prepare.
                        runCatching { player.start() }
                        onPrepared(this)
                    }
                    setOnCompletionListener {
                        controller.show()
                        onCompletion()
                    }
                    setOnErrorListener { _, _, _ ->
                        onError()
                        true
                    }
                    setVideoPath(streamUrl)
                    requestFocus()
                }
            },
            onRelease = { view ->
                runCatching { if (view.isPlaying) view.stopPlayback() }
            },
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
        )

        if (isBuffering && !failed) {
            CircularProgressIndicator(color = Aqua, strokeWidth = 2.dp)
        }
        if (failed) {
            Text(
                text = "This video could not be played here. It may be a live stream or " +
                        "premium content.",
                color = TextSoft,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

/**
 * Rewind / play-pause / forward row.
 *
 * [positionOf] is read lazily at click time rather than passed in, so a tap
 * always acts on the live playhead instead of a value captured during the last
 * recomposition a second ago.
 */
@Composable
private fun VideoTransportControls(
    isPlaying: Boolean,
    durationMs: Long,
    positionOf: () -> Long,
    onSeekTo: (Long) -> Unit,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = {
                onSeekTo((positionOf() - AppMediaPlayer.SKIP_STEP_MS).coerceAtLeast(0L))
            },
        ) {
            Icon(
                Icons.Outlined.FastRewind,
                contentDescription = "Rewind 10 seconds",
                tint = TextHigh,
                modifier = Modifier.size(28.dp),
            )
        }

        IconButton(onClick = onToggle, modifier = Modifier.size(56.dp)) {
            Icon(
                if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Aqua,
                modifier = Modifier.size(40.dp),
            )
        }

        IconButton(
            onClick = {
                val target = positionOf() + AppMediaPlayer.SKIP_STEP_MS
                onSeekTo(if (durationMs > 0L) target.coerceAtMost(durationMs) else target)
            },
        ) {
            Icon(
                Icons.Outlined.FastForward,
                contentDescription = "Forward 10 seconds",
                tint = TextHigh,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}


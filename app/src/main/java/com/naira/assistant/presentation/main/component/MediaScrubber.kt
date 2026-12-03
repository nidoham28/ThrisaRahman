package com.naira.assistant.presentation.main.component

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.core.util.formatDurationMs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** Vertical space that accepts the gesture; the visible track is much thinner. */
private val ScrubberTouchHeight = 32.dp

/** Track thickness, matching the platform media controllers. */
private val ScrubberTrackHeight = 4.dp

/** Thumb radius while idle and while the user is dragging it. */
private val ThumbRadiusIdle = 5.dp
private val ThumbRadiusDragging = 8.dp

/**
 * Duration of the fill interpolation. It matches the 1 s position tick of the
 * players, so the bar advances steadily over data that is genuinely arriving
 * instead of jumping once a second.
 */
private const val FillInterpolationMs = 1_000

/** Portion of the stream already downloaded, drawn beneath the played part. */
private val BufferedTrack = Color(0xFF33506B)

/**
 * How long a committed seek stays pinned to the finger position while the player
 * catches up. Long enough to cover a slow decoder flush, short enough that a
 * rejected seek cannot leave the bar lying for long.
 */
private const val CommitSettleMs = 600L

/** Progress within this distance of a commit counts as the player having caught up. */
private const val CommitSettleTolerance = 0.008f

/**
 * Seek bar shared by the in-app media popups.
 *
 * Unlike a plain progress indicator this is a real control: pressing anywhere on
 * the track seeks there (the behaviour Android users expect from every media
 * controller), dragging scrubs, and the thumb grows under the finger for
 * feedback. The value is committed to the player once, when the gesture ends, so
 * a drag produces a single seek instead of dozens of decoder flushes.
 *
 * [onScrubChange] reports the in-flight fraction, and `null` when the gesture
 * ends, so callers can show a live time preview instead of the stale position.
 *
 * @param progress current position as a 0..1 fraction; NaN and out-of-range
 *   values are clamped so a missing duration cannot paint a broken bar.
 * @param bufferedProgress optional downloaded fraction. Omitted when the player
 *   cannot report it, because inventing one would be a fake affordance.
 * @param label content description announced by screen readers.
 */
@Composable
fun MediaScrubber(
    progress: Float,
    enabled: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    bufferedProgress: Float? = null,
    label: String = "Playback position",
    onScrubChange: (Float?) -> Unit = {},
    activeColor: Color = Aqua,
    trackColor: Color = CardStroke,
    thumbBorderColor: Color = Color(0xFF111E2C),
) {
    val safeProgress = progress.toFraction()
    val safeBuffered = bufferedProgress?.toFraction()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    var scrubFraction by remember { mutableStateOf<Float?>(null) }

    // Set right after a seek is committed. While the player is still reporting
    // the pre-seek position this keeps the bar where the user dropped it, so it
    // does not visibly snap back and then jump forward again.
    var pendingSeek by remember { mutableStateOf<Float?>(null) }
    val liveProgress by rememberUpdatedState(safeProgress)
    LaunchedEffect(pendingSeek) {
        val pending = pendingSeek ?: return@LaunchedEffect
        // Release as soon as the player reports the requested position, or after
        // a timeout if it never does (rejected seek, ended stream).
        withTimeoutOrNull(CommitSettleMs) {
            snapshotFlow { liveProgress }.first { abs(it - pending) <= CommitSettleTolerance }
        }
        if (pendingSeek == pending) pendingSeek = null
    }

    // While pinned the bar holds still instead of interpolating towards the
    // stale value it is deliberately ignoring.
    val displayProgress = scrubFraction ?: pendingSeek ?: safeProgress

    // The gesture node is keyed on `enabled` only; reading the latest lambdas
    // through state keeps it alive across recompositions.
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnScrubChange by rememberUpdatedState(onScrubChange)

    // Read in the draw scope below, so a moving playhead repaints the bar
    // without recomposing this composable on every frame.
    val animatedProgress = animateFloatAsState(
        targetValue = displayProgress,
        animationSpec = scrubberSpec(
            scrubbing = scrubFraction != null || pendingSeek != null,
        ),
        label = "mediaScrubberFill",
    )
    val thumbEmphasis = animateFloatAsState(
        targetValue = if (scrubFraction != null) 1f else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "mediaScrubberThumb",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(ScrubberTouchHeight)
            .semantics {
                contentDescription = label
                if (enabled) {
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = displayProgress,
                        range = 0f..1f,
                    )
                    // Lets TalkBack swipe-to-adjust seek without a drag gesture.
                    setProgress { target ->
                        currentOnSeek(target.toFraction())
                        true
                    }
                }
            }
            .pointerInput(enabled, isRtl) {
                if (!enabled) return@pointerInput
                // The thumb is inset by its dragged radius so it is never
                // clipped; touch mapping and drawing share that inset.
                val inset = ThumbRadiusDragging.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var fraction = fractionAt(
                        x = down.position.x,
                        inset = inset,
                        width = size.width.toFloat(),
                        isRtl = isRtl,
                    )
                    down.consume()
                    scrubFraction = fraction
                    currentOnScrubChange(fraction)

                    while (true) {
                        val change = awaitPointerEvent().changes
                            .firstOrNull { it.id == down.id }
                            ?: break
                        if (!change.pressed) break
                        fraction = fractionAt(
                            x = change.position.x,
                            inset = inset,
                            width = size.width.toFloat(),
                            isRtl = isRtl,
                        )
                        change.consume()
                        scrubFraction = fraction
                        currentOnScrubChange(fraction)
                    }

                    scrubFraction = null
                    currentOnScrubChange(null)
                    pendingSeek = fraction
                    currentOnSeek(fraction)
                }
            },
    ) {

        val fraction = animatedProgress.value.toFraction()
        val emphasis = thumbEmphasis.value.coerceIn(0f, 1f)
        val inset = ThumbRadiusDragging.toPx()
        val stroke = ScrubberTrackHeight.toPx()
        val centerY = size.height / 2f
        val startX = inset
        val endX = size.width - inset
        val span = (endX - startX).coerceAtLeast(0f)

        drawLine(
            color = trackColor,
            start = Offset(startX, centerY),
            end = Offset(endX, centerY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )

        // Downloaded range sits behind the played range.
        safeBuffered?.let { buffered ->
            val bufferedWidth = span * buffered
            if (bufferedWidth > 0f) {
                drawLine(
                    color = BufferedTrack,
                    start = Offset(if (isRtl) endX else startX, centerY),
                    end = Offset(
                        if (isRtl) endX - bufferedWidth else startX + bufferedWidth,
                        centerY,
                    ),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }

        val playedWidth = span * fraction
        val headX = if (isRtl) endX - playedWidth else startX + playedWidth
        if (playedWidth > 0f) {
            drawLine(
                color = if (enabled) activeColor else activeColor.copy(alpha = 0.35f),
                start = Offset(if (isRtl) endX else startX, centerY),
                end = Offset(headX, centerY),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }

        // No thumb when the length is unknown: it could not be dragged to a
        // meaningful place, and offering one would be misleading.
        if (enabled) {
            val radius = ThumbRadiusIdle.toPx() +
                (ThumbRadiusDragging.toPx() - ThumbRadiusIdle.toPx()) * emphasis
            if (emphasis > 0f) {
                drawCircle(
                    color = thumbBorderColor,
                    radius = radius + 2.dp.toPx(),
                    center = Offset(headX, centerY),
                )
            }
            drawCircle(color = activeColor, radius = radius, center = Offset(headX, centerY))
        }
    }
}

/** Position and duration labels placed under a [MediaScrubber]. */
@Composable
fun ScrubberTimeRow(
    positionMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        ScrubberTimeText(formatDurationMs(positionMs))
        ScrubberTimeText(formatDurationMs(durationMs))
    }
}

@Composable
private fun ScrubberTimeText(text: String) {
    Text(
        text = text,
        color = TextSoft,
        fontSize = 11.sp,
        // Tabular figures stop the clock from shifting width as digits change.
        style = TextStyle(fontFeatureSettings = "tnum"),
    )
}

/** Scrubbing must track the finger exactly; playback glides to the next tick. */
private fun scrubberSpec(scrubbing: Boolean): AnimationSpec<Float> =
    if (scrubbing) snap() else tween(durationMillis = FillInterpolationMs, easing = LinearEasing)

/** Clamps any player-reported value into 0..1, absorbing NaN and infinity. */
private fun Float.toFraction(): Float = if (isFinite()) coerceIn(0f, 1f) else 0f

/** Maps a touch `x` to a 0..1 fraction, mirrored for right-to-left layouts. */
private fun fractionAt(x: Float, inset: Float, width: Float, isRtl: Boolean): Float {
    val span = (width - inset * 2f).coerceAtLeast(1f)
    val raw = ((x - inset) / span).coerceIn(0f, 1f)
    return if (isRtl) 1f - raw else raw
}

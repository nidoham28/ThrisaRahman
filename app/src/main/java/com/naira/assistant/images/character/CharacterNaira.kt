package com.naira.assistant.images.character

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil3.compose.AsyncImage
import com.naira.assistant.R
import com.naira.assistant.core.sound.VoiceState
import kotlinx.coroutines.delay
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

class CharacterNaira(
    private val frames: NairaFrames = NairaFrames.Default,
    private val timing: NairaTiming = NairaTiming(),
) {

    @Composable
    fun Content(
        mood: NairaMood,
        modifier: Modifier = Modifier,
        level: Float? = null,
    ) {
        val currentMood by rememberUpdatedState(mood)
        val currentLevel by rememberUpdatedState(level)

        val eyeFrames = listOf(frames.eyesOpen, frames.eyesHalf, frames.eyesClosed)
        val mouthFrames = listOf(
            frames.mouthClosed, frames.mouthSmall, frames.mouthMid, frames.mouthWide,
        )

        // ── Natural blinking ──
        var eyeIndex by remember { mutableIntStateOf(EYE_OPEN) }
        LaunchedEffect(Unit) {
            while (true) {
                val speed = if (currentMood == NairaMood.Thinking) timing.thinkingBlinkScale else 1f
                val min = (timing.blinkMinGapMs * speed).toLong().coerceAtLeast(400L)
                val max = (timing.blinkMaxGapMs * speed).toLong().coerceAtLeast(min + 1)
                delay(Random.nextLong(min, max).milliseconds)

                val blinks = if (Random.nextFloat() < timing.doubleBlinkChance) 2 else 1
                repeat(blinks) { n ->
                    if (n > 0) delay(timing.doubleBlinkGapMs.milliseconds)
                    eyeIndex = EYE_HALF;   delay(timing.blinkHalfMs.milliseconds)
                    eyeIndex = EYE_CLOSED; delay(timing.blinkClosedMs.milliseconds)
                    eyeIndex = EYE_HALF;   delay(timing.blinkHalfMs.milliseconds)
                    eyeIndex = EYE_OPEN
                }
            }
        }

        // ── Lip-sync ──
        var mouthIndex by remember { mutableIntStateOf(MOUTH_CLOSED) }
        LaunchedEffect(mood) {
            if (mood != NairaMood.Speaking) {
                mouthIndex = MOUTH_CLOSED
                return@LaunchedEffect
            }
            var last = MOUTH_CLOSED
            while (true) {
                val lv = currentLevel
                val next = if (lv != null) levelToMouth(lv) else nextSyntheticMouth(last)
                mouthIndex = next
                last = next
                delay(
                    (if (lv != null) timing.mouthLevelHoldMs
                    else Random.nextLong(timing.mouthMinHoldMs, timing.mouthMaxHoldMs)).milliseconds
                )
            }
        }

        // ── Breathing ──
        val breathe = rememberInfiniteTransition(label = "naira-breathe")
        val breath by breathe.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(timing.breathPeriodMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "naira-breath",
        )

        val description = when (mood) {
            NairaMood.Idle -> "Assistant idle"
            NairaMood.Listening -> "Assistant listening"
            NairaMood.Thinking -> "Assistant thinking"
            NairaMood.Speaking -> "Assistant speaking"
        }

        BoxWithConstraints(
            modifier = modifier
                .semantics { contentDescription = description }
                .graphicsLayer {
                    val s = 1f + timing.breathAmount * breath
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.5f, 1f)
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            val imageRatio = NAIRA_IMAGE_WIDTH / NAIRA_IMAGE_HEIGHT

            val boxRatio = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else imageRatio
            val (fitW, fitH) = if (boxRatio > imageRatio) {
                (maxHeight * imageRatio) to maxHeight
            } else {
                maxWidth to (maxWidth / imageRatio)
            }

            Box(modifier = Modifier.size(fitW, fitH)) {
                // Mouth assets are complete portrait frames, not transparent
                // mouth cutouts. Render the chosen frame in full to avoid a
                // visible patch from cropping one portrait over another.
                val faceFrame = if (mood == NairaMood.Speaking) {
                    mouthFrames[mouthIndex]
                } else {
                    frames.base
                }
                Layer(faceFrame)

                if (eyeIndex != EYE_OPEN) {
                    Layer(
                        imageRes = eyeFrames[eyeIndex],
                        modifier = Modifier.clipToNormalizedRect(
                            left = 0.34f, top = 0.23f, right = 0.66f, bottom = 0.34f
                        ),
                    )
                }
            }
        }
    }

    @Composable
    private fun Layer(
        @DrawableRes imageRes: Int,
        modifier: Modifier = Modifier,
    ) {
        AsyncImage(
            model = imageRes,
            contentDescription = null,
            contentScale = ContentScale.Inside,
            modifier = modifier.fillMaxSize(),
        )
    }

    private fun Modifier.clipToNormalizedRect(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ): Modifier = drawWithContent {
        clipRect(
            left = size.width * left,
            top = size.height * top,
            right = size.width * right,
            bottom = size.height * bottom,
        ) {
            this@drawWithContent.drawContent()
        }
    }

    private fun levelToMouth(level: Float): Int = when {
        level < 0.05f -> MOUTH_CLOSED
        level < 0.20f -> MOUTH_SMALL
        level < 0.48f -> MOUTH_MID
        else -> MOUTH_WIDE
    }

    private fun nextSyntheticMouth(previous: Int): Int {
        if (Random.nextFloat() < 0.12f) return MOUTH_CLOSED
        var next: Int
        do {
            next = Random.nextInt(MOUTH_SMALL, MOUTH_WIDE + 1)
        } while (next == previous)
        return next
    }

    private companion object {
        const val NAIRA_IMAGE_WIDTH = 935f
        const val NAIRA_IMAGE_HEIGHT = 1024f

        const val EYE_OPEN = 0
        const val EYE_HALF = 1
        const val EYE_CLOSED = 2

        const val MOUTH_CLOSED = 0
        const val MOUTH_SMALL = 1
        const val MOUTH_MID = 2
        const val MOUTH_WIDE = 3
    }
}

enum class NairaMood { Idle, Listening, Thinking, Speaking }

fun VoiceState.toNairaMood(): NairaMood = when (this) {
    is VoiceState.Preparing -> NairaMood.Thinking
    is VoiceState.WakeWordListening -> NairaMood.Listening
    is VoiceState.Listening -> NairaMood.Listening
    is VoiceState.Transcribing -> NairaMood.Thinking
    is VoiceState.Thinking -> NairaMood.Thinking
    is VoiceState.Speaking -> NairaMood.Speaking
    is VoiceState.Idle,
    is VoiceState.Error -> NairaMood.Idle
}

data class NairaFrames(
    @DrawableRes val base: Int,
    @DrawableRes val eyesOpen: Int,
    @DrawableRes val eyesHalf: Int,
    @DrawableRes val eyesClosed: Int,
    @DrawableRes val mouthClosed: Int,
    @DrawableRes val mouthSmall: Int,
    @DrawableRes val mouthMid: Int,
    @DrawableRes val mouthWide: Int,
) {
    companion object {
        val Default = NairaFrames(
            base = R.drawable.naira_base,
            eyesOpen = R.drawable.naira_eyes_open,
            eyesHalf = R.drawable.naira_eyes_half,
            eyesClosed = R.drawable.naira_eyes_closed,
            mouthClosed = R.drawable.naira_mouth_closed,
            mouthSmall = R.drawable.naira_mouth_small,
            mouthMid = R.drawable.naira_mouth_mid,
            mouthWide = R.drawable.naira_mouth_wide,
        )
    }
}

data class NairaTiming(
    val blinkMinGapMs: Long = 2_800L,
    val blinkMaxGapMs: Long = 6_000L,
    val blinkHalfMs: Long = 55L,
    val blinkClosedMs: Long = 95L,
    val doubleBlinkChance: Float = 0.14f,
    val doubleBlinkGapMs: Long = 130L,
    val thinkingBlinkScale: Float = 0.65f,

    val mouthLevelHoldMs: Long = 280L,
    val mouthMinHoldMs: Long = 240L,
    val mouthMaxHoldMs: Long = 380L,

    val breathPeriodMs: Int = 3_600,
    val breathAmount: Float = 0.012f,
)

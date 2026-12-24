package com.naira.assistant.presentation.main.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.naira.assistant.core.theme.DefaultSpaceColors
import com.naira.assistant.core.theme.SpaceColors
import kotlin.math.hypot

/**
 * Root container with a calm animated space backdrop.
 *
 * Paints a deep gradient, two slowly drifting nebula glows, a sparse field of
 * twinkling stars, and one comet that crosses the whole sky on a long diagonal
 * once every ~30 seconds.
 *
 * Usage:
 * ```
 * SpaceContainer(Modifier.fillMaxSize()) {
 *     Scaffold(containerColor = Color.Transparent) { ... }
 * }
 * ```
 *
 * Pass `animate = false` for static previews/tests and `colors` to retheme.
 */
@Composable
fun SpaceContainer(
    modifier: Modifier = Modifier,
    colors: SpaceColors = DefaultSpaceColors,
    animate: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        SpaceBackground(
            modifier = Modifier.matchParentSize(),
            colors = colors,
            animate = animate,
        )
        content()
    }
}

@Composable
internal fun SpaceBackground(
    modifier: Modifier = Modifier,
    colors: SpaceColors = DefaultSpaceColors,
    animate: Boolean = true,
) {
    // Generated once; coordinates are normalized so the field scales with the canvas.
    val stars = remember { generateSpaceStars() }

    val twinkle: State<Float>
    val drift: State<Float>
    val comet: State<Float>
    if (animate) {
        val transition = rememberInfiniteTransition(label = "space-backdrop")
        twinkle = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 11_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "star-twinkle",
        )
        drift = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 24_000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "nebula-drift",
        )
        comet = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = COMET_CYCLE_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "comet-pass",
        )
    } else {
        val still = remember { mutableFloatStateOf(0f) }
        twinkle = still
        drift = still
        comet = still
    }

    Canvas(modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height
        if (width <= 0f || height <= 0f) return@Canvas

        val driftValue = drift.value
        val twinklePhase = twinkle.value

        // Base sky gradient.
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(colors.deepSpace, colors.midSpace, colors.horizon),
                startY = 0f,
                endY = height,
            ),
        )

        // Nebula blooms: teal upper-left and violet lower-right drifting in opposite arcs.
        val tealCenter = Offset(
            x = width * (0.16f + 0.06f * driftValue),
            y = height * (0.20f - 0.04f * driftValue),
        )
        val tealRadius = maxOf(width, height) * 0.72f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.nebulaTeal.copy(alpha = 0.34f), Color.Transparent),
                center = tealCenter,
                radius = tealRadius,
            ),
            radius = tealRadius,
            center = tealCenter,
        )

        val violetCenter = Offset(
            x = width * (0.86f - 0.07f * driftValue),
            y = height * (0.82f + 0.05f * driftValue),
        )
        val violetRadius = maxOf(width, height) * 0.80f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.nebulaViolet.copy(alpha = 0.42f), Color.Transparent),
                center = violetCenter,
                radius = violetRadius,
            ),
            radius = violetRadius,
            center = violetCenter,
        )

        // Sparse stars.
        stars.forEach { star ->
            val center = Offset(star.x * width, star.y * height)
            val alpha = starAlpha(star, twinklePhase)
            val tint = when (star.tintIndex) {
                1 -> colors.starLilac
                2 -> colors.starAqua
                else -> colors.starCool
            }
            val radius = star.radiusDp.dp.toPx()
            // Soft halo on the few brighter stars.
            if (star.radiusDp >= 1.4f) {
                drawCircle(
                    color = tint.copy(alpha = alpha * 0.16f),
                    radius = radius * 2.8f,
                    center = center,
                )
            }
            drawCircle(
                color = tint.copy(alpha = alpha),
                radius = radius,
                center = center,
            )
        }

        // Rare long-distance comet.
        val sample = cometSample(comet.value)
        if (sample.visible) {
            val headNorm = cometHead(sample.progress)
            val head = Offset(headNorm.x * width, headNorm.y * height)

            // Tail trails along the screen-space travel direction, opposite to velocity.
            val dx = (COMET_END_X - COMET_START_X) * width
            val dy = (COMET_END_Y - COMET_START_Y) * height
            val travel = hypot(dx, dy)
            val tailLength = minOf(width, height) * 0.42f
            val tail = if (travel > 0f) {
                Offset(
                    x = head.x - (dx / travel) * tailLength,
                    y = head.y - (dy / travel) * tailLength,
                )
            } else {
                head
            }
            val fade = sample.alpha

            // Wide, faint outer tail.
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        colors.cometCore.copy(alpha = 0.20f * fade),
                        colors.cometGlow.copy(alpha = 0.09f * fade),
                        Color.Transparent,
                    ),
                    start = head,
                    end = tail,
                ),
                start = head,
                end = tail,
                strokeWidth = 6.dp.toPx(),
                cap = StrokeCap.Round,
            )
            // Bright inner tail.
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        colors.cometCore.copy(alpha = 0.92f * fade),
                        colors.cometGlow.copy(alpha = 0.36f * fade),
                        colors.cometTail.copy(alpha = 0.08f * fade),
                        Color.Transparent,
                    ),
                    start = head,
                    end = tail,
                ),
                start = head,
                end = tail,
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Head glow + bright core.
            val glowRadius = 20.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.cometCore.copy(alpha = 0.85f * fade),
                        colors.cometGlow.copy(alpha = 0.30f * fade),
                        Color.Transparent,
                    ),
                    center = head,
                    radius = glowRadius,
                ),
                radius = glowRadius,
                center = head,
            )
            drawCircle(
                color = colors.cometCore.copy(alpha = fade),
                radius = 1.7.dp.toPx(),
                center = head,
            )
        }
    }
}

package com.naira.assistant.presentation.main.component

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * One star in the sparse space sky, stored in normalized 0f..1f coordinates so
 * the same field scales to any canvas size without re-generating.
 */
internal data class SpaceStar(
    val x: Float,
    val y: Float,
    val radiusDp: Float,
    val baseAlpha: Float,
    val twinkleAlpha: Float,
    val phase: Float,
    val tintIndex: Int,
)

/** Normalized point where 0f..1f spans the canvas. */
internal data class SpacePoint(val x: Float, val y: Float)

/** Result of sampling the comet cycle at a point in time. */
internal data class CometSample(
    val visible: Boolean,
    val progress: Float,
    val alpha: Float,
)

/** Deliberately small: the sky should feel sparse, not crowded. */
internal const val SPACE_STAR_COUNT = 32
internal const val SPACE_STAR_SEED = 0x5EEDCAFEL

/** One comet pass every 30 seconds; only ~22% of the cycle is spent traveling. */
internal const val COMET_CYCLE_MS = 30_000
internal const val COMET_TRAVEL_FRACTION = 0.22f

/** Comet enters past the top-right corner and exits past the bottom-left corner. */
internal const val COMET_START_X = 1.18f
internal const val COMET_START_Y = -0.18f
internal const val COMET_END_X = -0.18f
internal const val COMET_END_Y = 1.18f

private const val TWO_PI = (2.0 * PI).toFloat()

/** Deterministic star field: same seed, same sky on every launch. */
internal fun generateSpaceStars(
    count: Int = SPACE_STAR_COUNT,
    seed: Long = SPACE_STAR_SEED,
): List<SpaceStar> {
    val random = Random(seed)
    return List(count) {
        val tintRoll = random.nextFloat()
        SpaceStar(
            x = random.nextFloat(),
            y = random.nextFloat(),
            radiusDp = 0.7f + random.nextFloat() * 0.9f,
            baseAlpha = 0.30f + random.nextFloat() * 0.38f,
            twinkleAlpha = 0.10f + random.nextFloat() * 0.22f,
            phase = random.nextFloat(),
            tintIndex = when {
                tintRoll < 0.72f -> 0
                tintRoll < 0.86f -> 1
                else -> 2
            },
        )
    }
}

/** Twinkling alpha for a star at the given normalized twinkle phase (0f..1f). */
internal fun starAlpha(star: SpaceStar, phase01: Float): Float {
    val wave = sin((phase01 + star.phase) * TWO_PI)
    return (star.baseAlpha + star.twinkleAlpha * wave).coerceIn(0.08f, 1f)
}

/** Samples the repeating comet cycle. Most of the cycle is quiet sky. */
internal fun cometSample(cycle01: Float): CometSample {
    val wrapped = cycle01 - floor(cycle01)
    if (wrapped >= COMET_TRAVEL_FRACTION) {
        return CometSample(visible = false, progress = 0f, alpha = 0f)
    }
    val progress = wrapped / COMET_TRAVEL_FRACTION
    val alpha = cometFade(progress)
    return CometSample(visible = alpha > 0.001f, progress = progress, alpha = alpha)
}

/** Fades the comet in/out at the ends of its pass so it never pops on screen. */
internal fun cometFade(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    return smoothstep(0f, 0.10f, t) * (1f - smoothstep(0.80f, 1f, t))
}

/** Normalized comet head position along its long diagonal pass. */
internal fun cometHead(progress: Float): SpacePoint {
    val t = progress.coerceIn(0f, 1f)
    return SpacePoint(
        x = COMET_START_X + (COMET_END_X - COMET_START_X) * t,
        y = COMET_START_Y + (COMET_END_Y - COMET_START_Y) * t,
    )
}

private fun smoothstep(edge0: Float, edge1: Float, value: Float): Float {
    val t = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

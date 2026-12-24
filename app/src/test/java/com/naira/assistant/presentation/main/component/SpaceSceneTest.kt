package com.naira.assistant.presentation.main.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class SpaceSceneTest {

    @Test
    fun starField_isSparseDeterministicAndInBounds() {
        val first = generateSpaceStars()
        val second = generateSpaceStars()

        assertEquals(first, second)
        assertEquals(SPACE_STAR_COUNT, first.size)
        assertTrue("expected a sparse field", first.size in 24..40)
        assertTrue(first.all { it.x in 0f..1f && it.y in 0f..1f })
        assertTrue(first.all { it.radiusDp > 0f && it.baseAlpha > 0f && it.twinkleAlpha > 0f })
        assertEquals("no two stars share the exact same spot", first.size, first.map { it.x to it.y }.toSet().size)
    }

    @Test
    fun starAlpha_staysVisibleWithinReadableRange() {
        val star = SpaceStar(
            x = 0.5f,
            y = 0.5f,
            radiusDp = 1.2f,
            baseAlpha = 0.5f,
            twinkleAlpha = 0.3f,
            phase = 0.25f,
            tintIndex = 0,
        )
        for (i in 0..20) {
            val alpha = starAlpha(star, i / 20f)
            assertTrue(alpha in 0.08f..1f)
        }
    }

    @Test
    fun comet_isQuietMostOfItsCycle() {
        assertFalse(cometSample(0.30f).visible)
        assertFalse(cometSample(0.55f).visible)
        assertFalse(cometSample(0.95f).visible)
        assertTrue(COMET_TRAVEL_FRACTION < 0.35f)
    }

    @Test
    fun comet_travelsAcrossTheWholeSkyOnALongDiagonal() {
        val start = cometHead(0f)
        val middle = cometHead(0.5f)
        val end = cometHead(1f)

        val distance = hypot(end.x - start.x, end.y - start.y)
        assertTrue("comet should cross well over one screen diagonal, was $distance", distance > 1.5f)

        // Midpoint of the normalized pass is the center of the canvas.
        assertEquals(0.5f, middle.x, 0.001f)
        assertEquals(0.5f, middle.y, 0.001f)
    }

    @Test
    fun cometFade_fadesInAndOutAtTheEdges() {
        assertEquals(0f, cometFade(0f), 0.0001f)
        assertTrue(cometFade(0.5f) > 0.99f)
        assertEquals(0f, cometFade(1f), 0.0001f)
    }
}

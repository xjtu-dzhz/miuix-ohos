// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

import sample.homeRevealWidth
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HomeRevealTest {
    @Test
    fun preservesTheMovingEdgeAndStopsDrawingOnlyAfterFullCoverage() {
        assertEquals(641f, homeRevealWidth(1280f, 2400f, 1280, 2400, 0.5f, false, 0f))
        assertEquals(672f, homeRevealWidth(1280f, 2400f, 1280, 2400, 0.5f, true, 30.8f))
        assertEquals(32f, homeRevealWidth(1280f, 2400f, 1280, 2400, 0.99999f, true, 30.8f))
        assertEquals(0f, homeRevealWidth(1280f, 2400f, 1280, 2400, 1f, true, 30.8f))
    }

    @Test
    fun mirroredSlidesCoverPixelSnappingAndTheEntireCornerTile() {
        for (rtl in listOf(false, true)) {
            for (width in listOf(1, 641, 1280, 2879)) {
                val sign = if (rtl) -1f else 1f
                var previous = width.toFloat()
                for (frame in 1..999) {
                    val d = frame / 1000f
                    val edge = abs((sign * -(d - 1f) * width).roundToInt())
                    val strip = homeRevealWidth(width.toFloat(), 800f, width, 800, d, rtl, 27.5f)
                    assertTrue(strip >= minOf(width.toFloat(), edge + 27.5f))
                    assertTrue(strip <= previous)
                    previous = strip
                }
            }
        }
    }

    @Test
    fun uncertainGeometryAndTheUncoveredPageUseNormalDrawing() {
        for (d in listOf(-1f, 0f, 1.001f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertTrue(homeRevealWidth(800f, 600f, 800, 600, d, false, 0f) < 0f)
        }
        assertTrue(homeRevealWidth(800f, 600f, 0, 0, 0.4f, false, 0f) < 0f)
        assertTrue(homeRevealWidth(799f, 600f, 800, 600, 0.4f, false, 0f) < 0f)
        assertTrue(homeRevealWidth(800f, 601f, 800, 600, 0.4f, false, 0f) < 0f)
        assertTrue(homeRevealWidth(800f, 600f, 800, 600, 0.4f, false, Float.NaN) < 0f)
    }
}

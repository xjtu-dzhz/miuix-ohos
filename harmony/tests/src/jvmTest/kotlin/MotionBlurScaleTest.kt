// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

import top.yukonga.miuix.kmp.blur.motionBlurScale
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MotionBlurScaleTest {
    @Test
    fun keepsSmallBlursAndExactCascadeBoundaries() {
        for (base in listOf(1f, 1.1892071f, 1.4142135f, 1.6817929f, 2f, 4f, 8f, 16f, 20f)) {
            assertEquals(base, motionBlurScale(base))
        }
    }

    @Test
    fun movesOneQuantizedStepAtMostWithoutAddingACascadePass() {
        // Half-size input, then one 4x step where possible, one 2x step and a remainder.
        fun passes(level: Float): Int = when {
            level <= 2.001f -> 1
            level <= 4.001f || kotlin.math.abs(level - 8f) < 0.001f -> 2
            else -> 3
        }
        for (bucket in 0..16) {
            val base = 2f.pow(bucket / 4f)
            val result = motionBlurScale(base)
            val expected = if (bucket <= 4 || bucket % 4 == 0) base else 2f.pow((bucket + 1) / 4f)
            assertEquals(expected, result, 0.00001f)
            assertTrue(result in base..16f)
            assertTrue(passes(result) <= passes(base))
        }
    }
}

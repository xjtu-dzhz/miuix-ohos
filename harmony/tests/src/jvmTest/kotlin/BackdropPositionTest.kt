// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

import top.yukonga.miuix.kmp.blur.HarmonyBackdropPosition
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackdropPositionTest {
    @Test
    fun jointTranslationKeepsSamplingButSubpixelMotionAndResizingInvalidateIt() {
        val position = HarmonyBackdropPosition()
        val source = Any()
        assertTrue(position.update(source, 8f, 12f, 800, 600))
        repeat(120) { frame ->
            val translation = frame * 0.25f
            assertFalse(position.update(source, (translation + 8f) - translation, 12f, 800, 600))
        }
        assertTrue(position.update(source, 8.125f, 12f, 800, 600))
        assertTrue(position.update(source, 8.125f, 11.75f, 800, 600))
        assertTrue(position.update(source, 8.125f, 11.75f, 801, 600))
        assertTrue(position.update(source, 8.125f, 11.75f, 801, 601))
    }

    @Test
    fun sourceReplacementWindowFallbackAndDetachStartFresh() {
        val position = HarmonyBackdropPosition()
        val first = listOf(1)
        val second = listOf(1)
        assertTrue(position.update(first, 0f, 0f, 0, 0))
        assertTrue(position.update(second, 0f, 0f, 0, 0))
        assertTrue(position.update(null, 0f, 0f, 0, 0))
        assertFalse(position.update(null, 0f, 0f, 0, 0))
        assertTrue(position.update(null, 1f, 0f, 0, 0))
        position.clear()
        assertTrue(position.update(null, 1f, 0f, 0, 0))
    }
}

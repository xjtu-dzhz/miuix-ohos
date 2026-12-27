// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

import sample.GlassDemo
import sample.GlassPreview
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GlassPreviewTest {
    @Test
    fun captureCoversOpeningAndExitOnly() {
        assertFalse(GlassPreview().needsBackdrop)
        for (demo in GlassDemo.entries) {
            val open = GlassPreview(demo)
            assertTrue(open.visible && open.needsBackdrop)
            assertSame(open, open.finish(open))
            val closing = open.dismiss(open)
            assertFalse(closing.visible)
            assertTrue(closing.needsBackdrop)
            assertSame(closing, closing.dismiss(open))
            assertFalse(closing.finish(closing).needsBackdrop)
        }
    }

    @Test
    fun staleCallbacksCannotTearDownAReplacement() {
        val first = GlassPreview(GlassDemo.Dialog)
        val exiting = first.dismiss(first)
        for (demo in GlassDemo.entries) {
            val next = GlassPreview(demo)
            assertSame(next, next.dismiss(first))
            assertSame(next, next.finish(exiting))
            val secondExit = next.dismiss(next)
            assertSame(secondExit, secondExit.finish(exiting))
        }
    }
}

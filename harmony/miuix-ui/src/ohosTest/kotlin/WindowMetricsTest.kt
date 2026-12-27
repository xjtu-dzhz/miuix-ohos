// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.utils

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class WindowMetricsTest {
    @Test
    fun handlesUnmeasuredAndResizedSurfaces() {
        val density = Density(3.5f)
        assertEquals(DpSize.Zero, density.resolveBounds(DpSize.Unspecified, IntSize.Zero))
        assertEquals(DpSize(360.dp, 720.dp), density.resolveBounds(DpSize.Zero, IntSize(1260, 2520)))
        assertEquals(DpSize(720.dp, 360.dp), density.resolveBounds(DpSize.Unspecified, IntSize(2520, 1260)))
    }

    @Test
    fun prefersReportedLogicalSize() {
        val reported = DpSize(320.dp, 640.dp)
        assertEquals(reported, Density(2f).resolveBounds(reported, IntSize(1120, 2240)))
    }
}

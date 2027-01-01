// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

import top.yukonga.miuix.kmp.window.MiuixWindowController
import top.yukonga.miuix.kmp.window.MiuixWindowInfo
import top.yukonga.miuix.kmp.window.WindowAction
import top.yukonga.miuix.kmp.window.WindowMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WindowTest {
    @Test
    fun navigationFollowsTheScreenButKeepsTheFloatingWindowRadius() {
        val screen = MiuixWindowInfo(WindowMode.FullScreen, 1080, 2400, cornerRadiusPx = 36f)
        assertEquals(36f, screen.navigationCornerRadiusPx)
        val floating = screen.copy(mode = WindowMode.Floating, cornerRadiusPx = 24f)
        assertEquals(0f, floating.navigationCornerRadiusPx)
        assertEquals(24f, floating.cornerRadiusPx)
        for (mode in WindowMode.entries.filterNot { it == WindowMode.FullScreen }) {
            assertEquals(0f, screen.copy(mode = mode).navigationCornerRadiusPx)
        }
        assertEquals(0f, screen.copy(widthPx = 0).navigationCornerRadiusPx)
        assertEquals(0f, screen.copy(heightPx = 0).navigationCornerRadiusPx)
        for (radius in listOf(0f, -2f, 541f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertEquals(0f, screen.copy(cornerRadiusPx = radius).navigationCornerRadiusPx)
        }
        assertEquals(36f, floating.copy(mode = WindowMode.FullScreen, cornerRadiusPx = 36f).navigationCornerRadiusPx)
    }

    @Test
    fun phoneKeepsSystemWindow() {
        val phone = MiuixWindowInfo(WindowMode.FullScreen, 1080, 2400)
        assertEquals(listOf(WindowAction.FullScreen), WindowAction.entries.filter(phone::supports))
        assertTrue(phone.copy(immersive = true).supports(WindowAction.ExitFullScreen))
        assertFalse(phone.copy(mode = WindowMode.Split).supports(WindowAction.FullScreen))
    }

    @Test
    fun resizeAndStatusChangesAreGuarded() {
        var snapshot = MiuixWindowInfo(WindowMode.Floating, 1200, 800, freeWindow = true)
        val commands = mutableListOf<WindowAction>()
        val controller = MiuixWindowController({ snapshot }) { command, _, _ -> commands.add(command) }
        assertFalse(controller.resize(0, 32))
        assertTrue(controller.resize(800, 600))
        assertTrue(controller.request(WindowAction.Maximize))
        snapshot = snapshot.copy(mode = WindowMode.Maximized)
        assertFalse(controller.request(WindowAction.Move))
        assertTrue(controller.request(WindowAction.Restore))
        snapshot = snapshot.copy(unsupported = 1 shl WindowAction.Restore.code)
        assertFalse(controller.request(WindowAction.Restore))
        assertEquals(listOf(WindowAction.Resize, WindowAction.Maximize, WindowAction.Restore), commands)
    }
}

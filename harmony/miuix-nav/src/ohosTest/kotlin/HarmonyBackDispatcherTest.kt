// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.nav.gesture

import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HarmonyBackDispatcherTest {
    @Test
    fun disposalCancelsOnlyTheActiveGestureAndRejectsLateInput() {
        val host = HarmonyBackDispatcher()
        val events = mutableListOf<String>()
        val handler = object : NavigationEventHandler<NavigationEventInfo>(
            initialInfo = NavigationEventInfo.None,
            isBackEnabled = true,
            isForwardEnabled = false,
        ) {
            override fun onBackStarted(event: NavigationEvent) {
                events.add("start")
            }

            override fun onBackProgressed(event: NavigationEvent) {
                events.add("progress")
            }

            override fun onBackCancelled() {
                events.add("cancel")
                host.cancel()
            }

            override fun onBackCompleted() {
                events.add("complete")
            }
        }
        host.navigationEventDispatcher.addHandler(handler)
        val start = NavigationEvent(progress = 0f)
        val halfway = NavigationEvent(progress = 0.5f)
        host.progress(halfway)
        host.start(start)
        host.start(start)
        host.progress(halfway)
        host.dispose()
        host.dispose()
        host.start(start)
        host.progress(halfway)
        assertFalse(host.complete())
        assertEquals(listOf("start", "progress", "cancel"), events)
    }

    @Test
    fun rootFallsThroughAndReentrantDispatchDoesNotPopTwice() {
        val host = HarmonyBackDispatcher()
        assertFalse(host.complete())
        var pops = 0
        val handler = object : NavigationEventHandler<NavigationEventInfo>(
            initialInfo = NavigationEventInfo.None,
            isBackEnabled = true,
            isForwardEnabled = false,
        ) {
            override fun onBackCompleted() {
                pops++
                assertTrue(host.complete())
            }
        }
        host.navigationEventDispatcher.addHandler(handler)
        host.start(NavigationEvent(progress = 0f))
        host.progress(NavigationEvent(progress = 0.5f))
        host.cancel()
        assertEquals(0, pops)
        assertTrue(host.complete())
        assertEquals(1, pops)
        handler.remove()
        assertFalse(host.complete())
        host.dispose()
    }
}

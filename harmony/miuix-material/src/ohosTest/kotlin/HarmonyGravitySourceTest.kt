// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.material.sensor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HarmonyGravitySourceTest {
    @Test
    fun sharesOneSubscriptionAndClearsStaleSamples() {
        val demand = mutableListOf<Boolean>()
        val source = HarmonyGravitySource { demand.add(it) }
        val sample = GravitySample(0f, 1f, 2f)
        source.acquire()
        source.acquire()
        source.update(sample)
        source.release()
        assertEquals(listOf(true), demand)
        assertEquals(sample, source.value)
        source.release()
        assertNull(source.value)
        source.update(sample)
        source.acquire()
        assertNull(source.value)
        source.release()
        assertEquals(listOf(true, false, true, false), demand)
    }
}

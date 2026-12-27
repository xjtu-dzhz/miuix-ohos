// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

import com.materialkolor.dynamiccolor.DynamicColor
import com.materialkolor.hct.Hct
import com.materialkolor.hct.ViewingConditions
import com.materialkolor.palettes.TonalPalette
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotSame

class KolorTest {
    @Test
    fun viewingConditionsCompareByContent() {
        val a = ViewingConditions.defaultWithBackgroundLstar(50.0)
        val b = ViewingConditions.defaultWithBackgroundLstar(50.0)
        assertNotSame(a, b)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, ViewingConditions.defaultWithBackgroundLstar(60.0))
    }

    @Test
    fun copyPreservesFunctionsAndDefaults() {
        val color = DynamicColor("accent", palette = { TonalPalette.fromInt(0xff1266cc.toInt()) }, tone = { 60.0 })
        val copy = color.copy()
        assertEquals(color, copy)
        assertEquals(color.hashCode(), copy.hashCode())
        assertNotEquals(color, copy.copy(name = "other"))
    }

    @Test
    fun roundTripSeedColors() {
        for (rgb in listOf(0xff000000, 0xffffffff, 0xff6750a4, 0xff00ff00)) {
            assertEquals(rgb.toInt(), Hct.fromInt(rgb.toInt()).toInt())
        }
    }
}

// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.blur

/**
 * Compares placement notifications only. Drawing still reads the live backdrop, including
 * changes to the captured content, effects and transforms. A null source denotes window space.
 */
internal class HarmonyBackdropPosition {
    private var source: Any? = null
    private var x = Float.NaN
    private var y = Float.NaN
    private var width = 0
    private var height = 0

    fun update(source: Any?, x: Float, y: Float, width: Int, height: Int): Boolean {
        // The capture's extent affects the blur padding, even at a fixed sample origin.
        if (this.source === source && this.x == x && this.y == y && this.width == width && this.height == height) {
            return false
        }
        this.source = source
        this.x = x
        this.y = y
        this.width = width
        this.height = height
        return true
    }

    fun clear() {
        source = null
        x = Float.NaN
        y = Float.NaN
    }
}

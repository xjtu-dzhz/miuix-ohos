// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.window

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** UI-thread adapter for MiuixWindow.ets. No native handles are retained here. */
class HarmonyWindowState(dispatch: (WindowAction, Int, Int) -> Unit) {
    var info by mutableStateOf(MiuixWindowInfo())
        private set

    val controller = MiuixWindowController({ info }, dispatch)

    fun update(values: IntArray) {
        require(values.size == 13)
        info = MiuixWindowInfo(
            mode = WindowMode.entries.getOrNull(values[0]) ?: WindowMode.Unknown,
            widthPx = values[1],
            heightPx = values[2],
            focused = values[3] != 0,
            freeWindow = values[4] != 0,
            customCaption = values[5] != 0,
            immersive = values[6] != 0,
            safeArea = WindowInsetsPx(values[7], values[8], values[9], values[10]),
            cornerRadiusPx = values[11].coerceAtLeast(0).toFloat(),
            unsupported = values[12],
        )
    }
}

// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.window

enum class WindowMode { Unknown, FullScreen, Maximized, Minimized, Floating, Split }

enum class WindowAction(val code: Int) {
    Move(1),
    Minimize(2),
    Maximize(3),
    Restore(4),
    Close(5),
    Resize(6),
    FullScreen(7),
    ExitFullScreen(8),
    SetCornerRadius(9),
}

data class WindowInsetsPx(val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0)

data class MiuixWindowInfo(
    val mode: WindowMode = WindowMode.Unknown,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val focused: Boolean = false,
    val freeWindow: Boolean = false,
    val customCaption: Boolean = false,
    val immersive: Boolean = false,
    val safeArea: WindowInsetsPx = WindowInsetsPx(),
    val cornerRadiusPx: Float = 0f,
    val unsupported: Int = 0,
) {
    /** The host reports the screen radius only for a window covering its entire display.
     * Floating windows keep their own [cornerRadiusPx] for controls, never for page transitions.
     */
    val navigationCornerRadiusPx: Float
        get() = if (mode == WindowMode.FullScreen && cornerRadiusPx > 0f &&
            cornerRadiusPx <= minOf(widthPx, heightPx) / 2f
        ) cornerRadiusPx else 0f

    fun supports(action: WindowAction): Boolean {
        if (unsupported and (1 shl action.code) != 0) return false
        if (widthPx <= 0 || heightPx <= 0 || mode == WindowMode.Minimized) return false
        return when (action) {
            WindowAction.FullScreen -> !immersive && mode != WindowMode.Split
            WindowAction.ExitFullScreen -> immersive
            WindowAction.Close -> freeWindow
            WindowAction.Minimize -> freeWindow && !immersive
            WindowAction.Restore -> freeWindow && mode == WindowMode.Maximized
            else -> freeWindow && mode == WindowMode.Floating && !immersive
        }
    }
}

/** Commands are requests. The host reports the resulting state asynchronously. */
class MiuixWindowController(
    private val current: () -> MiuixWindowInfo,
    private val dispatch: (WindowAction, Int, Int) -> Unit,
) {
    val info: MiuixWindowInfo get() = current()

    fun request(action: WindowAction, first: Int = 0, second: Int = 0): Boolean {
        if (!info.supports(action)) return false
        if (action == WindowAction.Resize && (first <= 0 || second <= 0)) return false
        if (action == WindowAction.SetCornerRadius && first < 0) return false
        dispatch(action, first, second)
        return true
    }

    fun resize(widthPx: Int, heightPx: Int) = request(WindowAction.Resize, widthPx, heightPx)

    fun toggleFullScreen() = request(if (info.immersive) WindowAction.ExitFullScreen else WindowAction.FullScreen)
}

// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package sample

import kotlin.math.ceil
import kotlin.math.roundToInt

/** Width in host pixels, before Home's parallax translation. Negative means draw normally. */
internal fun homeRevealWidth(
    width: Float,
    height: Float,
    hostWidth: Int,
    hostHeight: Int,
    depth: Float,
    rtl: Boolean,
    cornerSpan: Float,
): Float {
    if (hostWidth <= 0 || hostHeight <= 0 || width != hostWidth.toFloat() || height != hostHeight.toFloat() ||
        !depth.isFinite() || depth <= 0f || depth > 1f || !cornerSpan.isFinite() || cornerSpan < 0f
    ) return -1f
    // NavDisplay removes the moving corner clip at rest.
    if (depth == 1f) return 0f
    // MiuixDefault snaps the signed translation to device pixels. Preserve the entire
    // leading corner tile plus a pixel for edge antialiasing and half-pixel ties.
    val offset = (1f - depth) * width
    val edge = if (rtl) -(-offset).roundToInt() else offset.roundToInt()
    return minOf(width, edge + ceil(cornerSpan) + 1f)
}

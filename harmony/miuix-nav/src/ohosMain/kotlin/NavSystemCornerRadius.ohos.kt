// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.nav.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.utils.getRoundedCorner

/** Supply the full-screen radius in pixels, or zero outside full screen.
 * Hosts that only provide the original window radius keep their previous behaviour.
 */
val LocalNavSystemCornerRadiusPx = compositionLocalOf<Float?> { null }

@Composable
actual fun rememberNavSystemCornerRadius(): Dp {
    val px = LocalNavSystemCornerRadiusPx.current ?: return getRoundedCorner()
    return if (px.isFinite() && px > 0f) with(LocalDensity.current) { px.toDp() } else 0.dp
}

// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.toSize

/** CPF 1.12 may publish surface size in px before it has usable dp bounds. */
internal fun Density.resolveBounds(reported: DpSize, pixels: IntSize): DpSize = when {
    reported.isSpecified && reported.width > 0.dp && reported.height > 0.dp -> reported
    pixels.width > 0 && pixels.height > 0 -> pixels.toSize().toDpSize()
    else -> DpSize.Zero
}

@Composable
@ReadOnlyComposable
internal fun currentWindowBounds(): DpSize {
    val window = LocalWindowInfo.current
    return LocalDensity.current.resolveBounds(window.containerDpSize, window.containerSize)
}

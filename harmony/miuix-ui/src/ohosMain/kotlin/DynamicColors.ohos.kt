// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

/** Supply the current ArkUI theme brand, or null when the resource is unavailable. */
val LocalHarmonyBrand = compositionLocalOf<Color?> { null }

@Composable
actual fun platformDynamicColors(dark: Boolean): Colors {
    val brand = LocalHarmonyBrand.current
    return remember(brand, dark) {
        if (brand == null) monetSystemColors(dark)
        else colorsFromSeed(brand, ThemeColorSpec.Spec2021, ThemePaletteStyle.TonalSpot, dark)
    }
}

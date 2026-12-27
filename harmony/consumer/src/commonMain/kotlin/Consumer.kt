// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package smoke

import androidx.compose.runtime.Composable
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AccessControl
import top.yukonga.miuix.kmp.material.GlassCapsule
import top.yukonga.miuix.kmp.nav.core.NavController
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.navBackStackOf
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.utils.platform
import top.yukonga.miuix.kmp.window.MiuixWindowInfo

private object Home : NavKey

@Composable
fun Consumer(window: MiuixWindowInfo) {
    val stack = NavController(navBackStackOf(Home))
    val layer = rememberLayerBackdrop()
    GlassCard {
        TextButton(text = platform().name, onClick = { stack.pop() })
        SwitchPreference(
            checked = window.focused,
            onCheckedChange = { stack.push(Home) },
            title = "${MiuixIcons.Symbol.AccessControl.name} / $layer / $GlassCapsule",
        )
    }
}

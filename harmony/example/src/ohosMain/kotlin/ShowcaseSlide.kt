// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package sample

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.unit.LayoutDirection
import top.yukonga.miuix.kmp.nav.core.NavCornerClipMode
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitionScope
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.squircle.SquircleDefaults

/**
 * Only Controls and Overlays opt in. Their full-size backgrounds precede IME padding and
 * remain opaque even while a dialog is visible. Other entries keep the normal transition.
 */
internal fun showcaseSlide(home: NavKey, surface: Color, effects: NavDisplayEffects): NavTransition {
    val normal = NavTransitions.MiuixDefault
    if (!surface.isSpecified || surface.alpha != 1f || effects.backdropColor.isSpecified ||
        effects.cornerClipMode != NavCornerClipMode.Leading
    ) return normal
    return object : NavTransition by normal {
        // Home draws the dim with its exposed strip. Keep the host scrim for any other stack.
        override fun scrimFraction(scope: NavTransitionScope): Float =
            if (scope.entryKey == home) 0f else normal.scrimFraction(scope)

        override fun Modifier.transformEntry(scope: NavTransitionScope): Modifier {
            if (scope.entryKey != home) return with(normal) { transformEntry(scope) }
            val rtl = scope.layoutDirection == LayoutDirection.Rtl
            val corner = if (effects.enableCornerClip) {
                with(scope.density) { effects.cornerClipRadius.toPx() } * SquircleDefaults.Extension
            } else {
                0f
            }
            // The clip is outside the translating layer. It is expressed in host space,
            // keeps the retained Home drawing intact and never crops a backdrop's input.
            return drawWithContent {
                val host = scope.layoutSize
                val d = scope.relativeDepth
                val width = homeRevealWidth(size.width, size.height, host.width, host.height, d, rtl, corner)
                val dim = effects.dimAmount * normal.scrimFraction(scope)
                if (width < 0f) {
                    drawContent()
                    if (dim > 0f) drawRect(Color.Black, alpha = dim)
                } else if (width > 0f) {
                    val left = if (rtl) size.width - width else 0f
                    clipRect(left, 0f, left + width, size.height) {
                        this@drawWithContent.drawContent()
                        // Fading the opaque page over Scaffold's surface is equivalent to
                        // tinting it with that same surface, without a group-alpha texture.
                        drawRect(surface, alpha = 0.1f * d)
                        if (dim > 0f) drawRect(Color.Black, alpha = dim)
                    }
                }
            }.graphicsLayer {
                val host = scope.layoutSize
                val d = scope.relativeDepth
                val progress = d.coerceIn(0f, 1f)
                translationX = (if (rtl) 1f else -1f) * progress * host.width * 0.25f
                val fallback = homeRevealWidth(size.width, size.height, host.width, host.height, d, rtl, corner) < 0f
                alpha = if (fallback) 1f - 0.1f * progress else 1f
            }
        }
    }
}

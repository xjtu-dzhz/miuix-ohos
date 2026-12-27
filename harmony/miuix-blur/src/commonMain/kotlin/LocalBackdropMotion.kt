// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.blur

import androidx.compose.runtime.compositionLocalOf

/**
 * An opt-in signal for moving surfaces. Set it for the duration of the transition, including
 * settling. The draw node observes the two state changes, never the per-frame progress.
 * Existing consumers retain their normal sampling when no signal is supplied.
 */
val LocalBackdropMotion = compositionLocalOf { false }

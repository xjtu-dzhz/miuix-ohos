// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.blur

// The input is an upstream quantized level. A single quarter octave reduces the final
// texture area by ~29%. Keep the exact 2/4/8 levels: leaving them would add a filter pass.
// The blur still recomputes kernel variance and padding from the original radius.
internal fun motionBlurScale(stationary: Float): Float = when {
    stationary <= 2f || stationary == 4f || stationary == 8f || stationary >= 16f -> stationary
    else -> (stationary * 1.1892071f).coerceAtMost(16f)
}

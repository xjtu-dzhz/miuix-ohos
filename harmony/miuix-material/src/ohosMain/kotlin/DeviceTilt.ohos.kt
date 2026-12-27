// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.material.sensor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlin.math.atan2
import kotlin.math.hypot

/** Bind the host gravity sensor while the UI is visible. Null means unavailable. */
val LocalDeviceGravity = compositionLocalOf<State<GravitySample?>?> { null }

data class GravitySample(val x: Float, val y: Float, val z: Float)

internal fun GravitySample.tilt(previous: DeviceTilt, alpha: Float): DeviceTilt {
    val length = hypot(hypot(x, y), z)
    if (!length.isFinite() || length < 0.01f) return previous
    fun smooth(last: Float, value: Float) = last + (value - last) * alpha
    val gx = smooth(previous.gravityX, x / length)
    val gy = smooth(previous.gravityY, y / length)
    return DeviceTilt(
        pitch = atan2(-gy, hypot(gx, z / length)),
        roll = atan2(gx, hypot(gy, z / length)),
        gravityX = gx,
        gravityY = gy,
    )
}

@Composable
actual fun rememberDeviceTilt(smoothing: Float): State<DeviceTilt> {
    val source = LocalDeviceGravity.current
    val result = remember(source) { mutableStateOf(DeviceTilt.Zero) }
    LaunchedEffect(source, smoothing) {
        val alpha = if (smoothing.isFinite()) smoothing.coerceIn(0.001f, 1f) else 0.15f
        snapshotFlow { source?.value }.collect {
            result.value = it?.tilt(result.value, alpha) ?: DeviceTilt.Zero
        }
    }
    return result
}

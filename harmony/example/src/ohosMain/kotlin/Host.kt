// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(
    kotlin.experimental.ExperimentalNativeApi::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
    kotlinx.coroutines.InternalCoroutinesApi::class,
)

package sample

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.window.ComposeArkUIViewController
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.get
import kotlinx.cinterop.invoke
import kotlinx.coroutines.initMainHandler
import platform.ArkTS.ArkTS_Napi_NativeModule.napi_env
import platform.ArkTS.ArkTS_Napi_NativeModule.napi_value
import top.yukonga.miuix.kmp.material.sensor.GravitySample
import top.yukonga.miuix.kmp.material.sensor.HarmonyGravitySource
import top.yukonga.miuix.kmp.material.sensor.LocalDeviceGravity
import top.yukonga.miuix.kmp.nav.core.LocalNavSystemCornerRadiusPx
import top.yukonga.miuix.kmp.nav.gesture.HarmonyBackDispatcher
import top.yukonga.miuix.kmp.theme.LocalHarmonyBrand
import top.yukonga.miuix.kmp.utils.LocalSystemCornerRadiusPx
import top.yukonga.miuix.kmp.window.HarmonyWindowState

// The sample uses a singleton Ability. The N-API module calls these functions on its UI thread.
private class Host(send: CPointer<CFunction<(Int, Int, Int) -> Unit>>) {
    // WindowState copies primitive fields synchronously, never retaining this scratch buffer.
    val windowValues = IntArray(13)
    val back = HarmonyBackDispatcher()
    val window = HarmonyWindowState { action, x, y ->
        if (active === this) send(action.code, x, y)
    }
    // Command zero is reserved for sensor demand. WindowAction codes start at one.
    val gravity = HarmonyGravitySource { needed ->
        if (active === this) send(0, if (needed) 1 else 0, 0)
    }
    val brand = mutableStateOf<Color?>(null)
}

private var active: Host? = null

private object SilentHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

@CName("MiuixCreate")
fun create(env: napi_env, send: CPointer<CFunction<(Int, Int, Int) -> Unit>>, haptics: Int): napi_value {
    // The very first onPageShow launches on the OHOS main dispatcher.
    initMainHandler(env)
    val host = Host(send)
    active = host
    return ComposeArkUIViewController(env) {
        DisposableEffect(host) {
            onDispose {
                if (active === host) active = null
                host.back.dispose()
            }
        }
        CompositionLocalProvider(
            LocalNavigationEventDispatcherOwner provides host.back,
            LocalHapticFeedback provides if (haptics != 0) LocalHapticFeedback.current else SilentHaptics,
            LocalDeviceGravity provides host.gravity,
            LocalHarmonyBrand provides host.brand.value,
            LocalSystemCornerRadiusPx provides host.window.info.cornerRadiusPx,
            LocalNavSystemCornerRadiusPx provides host.window.info.navigationCornerRadiusPx,
        ) {
            Showcase(host.window.controller)
        }
    }
}

@CName("MiuixBrand")
fun brand(rgb: Int) {
    active?.brand?.value = if (rgb in 0..0xffffff) Color(rgb or 0xff000000.toInt()) else null
}

@CName("MiuixWindowUpdate")
fun windowUpdate(values: CPointer<IntVar>?) {
    val host = active ?: return
    if (values == null) return
    for (i in host.windowValues.indices) host.windowValues[i] = values[i]
    host.window.update(host.windowValues)
}

@CName("MiuixGravity")
fun gravity(x: Float, y: Float, z: Float) {
    active?.gravity?.update(if (x == 0f && y == 0f && z == 0f) null else GravitySample(x, y, z))
}

@CName("MiuixBack")
fun back(): Int = runCatching { if (active?.back?.complete() == true) 1 else 0 }.getOrDefault(0)

@CName("MiuixRelease")
fun releaseHost() {
    // ArkUI can tear down a page before its first composition or after onDispose.
    val host = active ?: return
    active = null
    // A cancellation callback must not propagate an exception across the C entry point.
    runCatching { host.back.dispose() }.onFailure { println("Miuix: Back handler failed during release") }
}

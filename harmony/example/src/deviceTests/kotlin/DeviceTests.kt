// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class)

package sample

import kotlin.native.internal.test.GeneratedSuites
import kotlin.native.internal.test.testLauncherEntryPoint
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi

@CName("MiuixRunTests")
fun runTests() {
    val suites = GeneratedSuites.suites
    val count = suites.sumOf { it.testCases.size }
    val ignored = suites.sumOf { suite -> suite.testCases.values.count { it.ignored || suite.ignored } }
    val status = if (count == 0 || ignored > 0) -1 else testLauncherEntryPoint(emptyArray())
    println("MiuixNativeTests status=$status tests=$count ignored=$ignored suites=${suites.size}")
}

private var lastEpoch = -1L

// Test HAP only. Observe the most recent collection without triggering one or polling.
@OptIn(NativeRuntimeApi::class, ExperimentalStdlibApi::class)
@CName("MiuixSampleGC")
fun sampleGC() {
    val info = GC.lastGCInfo ?: return
    if (info.epoch == lastEpoch) return
    lastEpoch = info.epoch
    val first = info.firstPauseEndTimeNs - info.firstPauseStartTimeNs
    val secondStart = info.secondPauseStartTimeNs
    val secondEnd = info.secondPauseEndTimeNs
    val second = if (secondStart != null && secondEnd != null) secondEnd - secondStart else 0L
    val heap = info.memoryUsageAfter["heap"]?.totalObjectsSizeBytes ?: -1L
    println("MiuixGC epoch=${info.epoch} heapBytes=$heap pauseNs=${first + second} stableRefs=${info.rootSet.stableReferences}")
}

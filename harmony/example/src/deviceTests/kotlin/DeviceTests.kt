// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class)

package sample

import kotlin.native.internal.test.GeneratedSuites
import kotlin.native.internal.test.testLauncherEntryPoint

@CName("MiuixRunTests")
fun runTests() {
    val suites = GeneratedSuites.suites
    val count = suites.sumOf { it.testCases.size }
    val ignored = suites.sumOf { suite -> suite.testCases.values.count { it.ignored || suite.ignored } }
    val status = if (count == 0 || ignored > 0) -1 else testLauncherEntryPoint(emptyArray())
    println("MiuixNativeTests status=$status tests=$count ignored=$ignored suites=${suites.size}")
}

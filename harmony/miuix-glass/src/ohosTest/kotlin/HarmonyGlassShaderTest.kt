// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.glass.internal

import top.yukonga.miuix.kmp.material.RuntimeShader
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import kotlin.test.Test
import kotlin.test.assertFailsWith

class HarmonyGlassShaderTest {
    @Test
    fun verifiesGlassProgramsOrUnsupportedBackend() {
        if (!isRuntimeShaderSupported()) {
            assertFailsWith<UnsupportedOperationException> { RuntimeShader(GLASS_SHADER) }
            return
        }
        // Use the same Skiko compiler and uniform binding as the production pipeline.
        RuntimeShader(GLASS_SHADER)
        for (program in listOf(GLASS_COLOR_BLEND_SHADER, GLASS_STACKED_BLEND_SHADER)) {
            val shader = RuntimeShader(program)
            for (slot in listOf("0", "1", "2", "Mode")) {
                shader.setFloatUniform("in_blend$slot", 0f, 0f, 0f, 0f)
                if (program == GLASS_STACKED_BLEND_SHADER) {
                    shader.setFloatUniform("in_base$slot", 0f, 0f, 0f, 0f)
                }
            }
        }
    }
}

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
        RuntimeShader(GLASS_SHADER_DITHER).setFloatUniform("noise_coeff", 0.5f)
        for (program in BlendProgram.entries) {
            for (dither in listOf(false, true)) {
                val shader = RuntimeShader(if (dither) program.dithered else program.plain)
                for (slot in 0..2) {
                    shader.setFloatUniform("in_blend$slot", 0f, 0f, 0f, 0f)
                }
                when (program) {
                    BlendProgram.Light -> shader.setFloatUniform("in_hasUnderlay", 1f)
                    BlendProgram.Dark -> {
                        shader.setFloatUniform("in_hasUnderlay", 1f)
                        shader.setFloatUniform("in_finishMode", 0f)
                    }
                    BlendProgram.Three -> shader.setFloatUniform("in_blendMode", 0f, 0f, 0f, 3f)
                }
                if (dither) shader.setFloatUniform("noise_coeff", 0.5f)
            }
        }
    }
}

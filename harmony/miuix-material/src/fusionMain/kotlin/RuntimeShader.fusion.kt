// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.material

import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import org.jetbrains.skia.RuntimeShaderBuilder

// CPF Skiko 0.150.1-0.1.0 Fusion does not implement RuntimeEffect or
// RuntimeShaderBuilder. Calling either native entry point can crash the process.
actual fun isRuntimeShaderSupported(): Boolean = false

actual fun isRuntimeShaderBrushImmutable(): Boolean = false

actual fun RuntimeShader(shaderString: String): RuntimeShader = unsupportedShader()

actual fun RuntimeShader.asComposeShader(): Shader = unsupportedShader()

actual fun RuntimeShader.asBrush(): ShaderBrush = unsupportedShader()

fun RuntimeShader.asSkikoRuntimeShader(): RuntimeShaderBuilder = unsupportedShader()

private fun unsupportedShader(): Nothing =
    throw UnsupportedOperationException("Fusion Renderer lacks SkSL runtime shaders. Check isRuntimeShaderSupported() first.")

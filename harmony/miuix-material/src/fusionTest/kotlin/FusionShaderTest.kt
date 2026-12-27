// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

package top.yukonga.miuix.kmp.material

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class FusionShaderTest {
    @Test
    fun rejectsShadersBeforeEnteringSkiko() {
        assertFalse(isRuntimeShaderSupported())
        assertFailsWith<UnsupportedOperationException> {
            RuntimeShader("half4 main(float2 p) { return half4(1.0); }")
        }
    }
}

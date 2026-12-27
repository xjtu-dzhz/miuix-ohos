// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

dependencies {
    add("commonMainApi", "org.jetbrains.androidx.lifecycle:lifecycle-runtime:2.11.0-0.1.0")
}

// The Fusion overlay exposes the Skiko API but omits the native SkSL compiler.
// Select the implementation at compile time, before any native call can occur.
if (providers.gradleProperty("rendererBackend").orNull == "fusion-renderer") {
    extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
        sourceSets.getByName("skikoMain").kotlin.apply {
            exclude("**/RuntimeShader.skiko.kt")
            srcDir("src/fusionMain/kotlin")
        }
        sourceSets.getByName("ohosTest").kotlin.srcDir("src/fusionTest/kotlin")
    }
}

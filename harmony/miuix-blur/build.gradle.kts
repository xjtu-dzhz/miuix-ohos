// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

dependencies {
    add("commonMainApi", project(":miuix-material"))
}

// Reuse the portable implementation only, without importing other platform sources.
extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
    sourceSets.getByName("ohosMain").kotlin.srcDir(
        rootProject.file("../miuix-blur/src/darwinMain/kotlin"),
    )
}


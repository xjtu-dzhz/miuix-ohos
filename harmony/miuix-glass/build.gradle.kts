// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

dependencies {
    add("commonMainApi", project(":miuix-blur"))
    add("commonMainApi", project(":miuix-material"))
    add("commonMainApi", project(":miuix-ui"))
    add("commonMainImplementation", project(":miuix-icons-symbol"))
    add("commonMainApi", "org.jetbrains.androidx.navigationevent:navigationevent-compose:1.12.0-0.1.0")
}

// Reuse the portable implementation only, without importing other platform sources.
extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
    sourceSets.getByName("ohosMain").kotlin.srcDir(
        rootProject.file("../miuix-glass/src/desktopMain/kotlin"),
    )
}


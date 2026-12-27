// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

plugins {
    kotlin("multiplatform") version "2.4.21-0.1.0"
    kotlin("plugin.compose") version "2.4.21-0.1.0"
    id("org.jetbrains.compose") version "1.12.0-0.1.0"
}

val release = providers.gradleProperty("miuixVersion").orElse("0.9.5-ohos.1-SNAPSHOT")
kotlin {
    ohosArm64()
    ohosX64()
    sourceSets.commonMain.dependencies {
        for (module in listOf("nav", "glass", "preference", "window", "icons-symbol")) {
            implementation("io.github.jimmywang0417:miuix-$module:${release.get()}")
        }
    }
}

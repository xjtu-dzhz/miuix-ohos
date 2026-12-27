// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

plugins {
    kotlin("multiplatform") version "2.4.20"
}

kotlin {
    jvm()
    sourceSets {
        jvmMain {
            val kolor = file("../miuix-ui/build/generated/kolor/commonMain")
            check(kolor.isDirectory) { "Run :miuix-ui:adaptKolor before the host tests" }
            kotlin.srcDir(kolor)
            kotlin.srcDir("../miuix-blur/src/commonMain/kotlin")
            kotlin.exclude("**/LocalBackdropMotion.kt")
            kotlin.srcDir("../miuix-window/src/commonMain/kotlin")
            kotlin.srcDir("../example/src/commonMain/kotlin")
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

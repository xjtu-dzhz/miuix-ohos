// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

plugins {
    kotlin("multiplatform") version "2.4.21-0.1.0" apply false
    kotlin("plugin.compose") version "2.4.21-0.1.0" apply false
    kotlin("plugin.serialization") version "2.4.21-0.1.0" apply false
    id("org.jetbrains.compose") version "1.12.0-0.1.0" apply false
}

val repo = rootDir.parentFile
val python = providers.gradleProperty("python").orElse("python3")
val overlay = layout.buildDirectory.dir("compat")
val sources = file("patches.json")
val patchedPaths = sources.readLines().mapNotNull { line ->
    Regex(""""([^"]+\.kt)"""").find(line)?.groupValues?.get(1)
}.map { repo.resolve(it) }.toSet()

val checkSources = tasks.register<Exec>("checkSources") {
    inputs.files(sources, file("tools/adapt.py"), repo.resolve("gradle/libs.versions.toml"))
    inputs.files(patchedPaths)
    outputs.dir(overlay)
    commandLine(python.get(), "tools/adapt.py", "sources", overlay.get().asFile)
}

subprojects {
    group = "io.github.jimmywang0417"
    version = rootProject.property("miuixVersion").toString()
    apply(plugin = "org.jetbrains.kotlin.multiplatform")
    apply(plugin = "org.jetbrains.kotlin.plugin.compose")
    apply(plugin = "org.jetbrains.compose")
    if (name == "miuix-nav") apply(plugin = "org.jetbrains.kotlin.plugin.serialization")
    val module = name
    val upstream = repo.resolve(module).resolve("src")
    extensions.configure<KotlinMultiplatformExtension> {
        ohosArm64()
        ohosX64()
        withSourcesJar()
        sourceSets {
            val common = getByName("commonMain")
            val skiko = create("skikoMain") { dependsOn(common) }
            if (module == "miuix-material") skiko.kotlin.exclude("**/DeviceTilt.skiko.kt")
            if (module == "miuix-nav") skiko.kotlin.exclude("**/NavSystemCornerRadius.skiko.kt")
            val ohos = maybeCreate("ohosMain")
            getByName("ohosArm64Main").dependsOn(ohos)
            getByName("ohosX64Main").dependsOn(ohos)
            getByName("ohosArm64Test").dependsOn(getByName("commonTest"))
            getByName("ohosX64Test").dependsOn(getByName("commonTest"))
            ohos.dependsOn(skiko)
            for (source in listOf(common, skiko)) {
                val path = "$module/src/${source.name}/kotlin"
                source.kotlin.srcDir(repo.resolve(path))
                source.kotlin.srcDir(checkSources.map { overlay.get().dir(path) })
                source.kotlin.exclude { it.file in patchedPaths }
            }
            getByName("commonTest").apply {
                kotlin.srcDir(upstream.resolve("commonTest/kotlin"))
                dependencies { implementation(kotlin("test")) }
            }
            common.dependencies {
                api("org.jetbrains.compose.foundation:foundation:1.12.0-0.1.0")
            }
        }
    }
}


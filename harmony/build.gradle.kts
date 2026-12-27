// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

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
val patchedPaths = (JsonSlurper().parse(sources) as Map<*, *>).keys.map { repo.resolve(it as String) }.toSet()

val checkSources = tasks.register<Exec>("checkSources") {
    inputs.files(sources, file("tools/adapt.py"), fileTree("tools") { include("*_patch.py") },
        repo.resolve("gradle/libs.versions.toml"))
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
    if (module.startsWith("miuix-")) {
        apply(plugin = "maven-publish")
        extensions.configure<PublishingExtension> {
            publications.withType<MavenPublication>().configureEach {
                pom {
                    name.set(module)
                    description.set("Miuix for OpenHarmony and HarmonyOS NEXT ($module)")
                    url.set("https://github.com/xjtu-dzhz/miuix-ohos")
                    licenses {
                        license {
                            name.set("Apache License, Version 2.0")
                            url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                        }
                    }
                    scm { url.set("https://github.com/xjtu-dzhz/miuix-ohos") }
                }
            }
            if (providers.gradleProperty("enableGitHubPackages").orNull == "true") {
                repositories.maven {
                    name = "GitHubPackages"
                    url = uri("https://maven.pkg.github.com/xjtu-dzhz/miuix-ohos")
                    credentials(PasswordCredentials::class)
                }
            }
        }
        tasks.withType<org.gradle.jvm.tasks.Jar>().configureEach {
            from(listOf(repo.resolve("LICENSE"), rootProject.file("NOTICE.md"))) { into("META-INF") }
            from(rootProject.file("licenses")) { into("META-INF/licenses") }
        }
    }
    val upstream = repo.resolve(module).resolve("src")
    extensions.configure<KotlinMultiplatformExtension> {
        ohosArm64()
        ohosX64()
        withSourcesJar()
        targets.withType<KotlinNativeTarget>().configureEach {
            // Only the shared-library backend emits the Compose ArkUI C exports. The
            // standalone native test runner resolves those symbols from the gallery.
            val targetName = name
            val shared = rootProject.file("example/build/bin/$targetName/debugShared/libkn.so")
            val abi = if (targetName == "ohosArm64") "arm64-v8a" else "x86_64"
            val bridge = rootProject.file(
                "example/build/host/$targetName/entry/oh_modules/@cpf-kmp-cmp/compose/libs/$abi/libskikobridge.so",
            )
            binaries.getTest("DEBUG").apply {
                linkerOpts("-lrawfile.z", "-lGLESv2", "-lohresmgr", "-lnative_vsync", shared.absolutePath, bridge.absolutePath)
                linkTaskProvider.configure {
                    dependsOn(":example:linkDebugShared${targetName.replaceFirstChar(Char::uppercaseChar)}")
                    inputs.files(shared, bridge)
                    doFirst { check(bridge.isFile) { "First run python3 tools/hap.py $abi to install the Compose HAR" } }
                }
            }
        }
        sourceSets {
            val common = getByName("commonMain")
            val skiko = create("skikoMain") { dependsOn(common) }
            if (module == "miuix-material") skiko.kotlin.exclude("**/DeviceTilt.skiko.kt")
            if (module == "miuix-nav") skiko.kotlin.exclude("**/NavSystemCornerRadius.skiko.kt")
            if (module == "miuix-ui") skiko.kotlin.exclude("**/DynamicColors.skiko.kt")
            val ohos = maybeCreate("ohosMain")
            getByName("ohosArm64Main").dependsOn(ohos)
            getByName("ohosX64Main").dependsOn(ohos)
            val ohosTest = maybeCreate("ohosTest")
            ohosTest.dependsOn(getByName("commonTest"))
            getByName("ohosArm64Test").dependsOn(ohosTest)
            getByName("ohosX64Test").dependsOn(ohosTest)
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

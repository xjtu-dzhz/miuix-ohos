// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

dependencies {
    add("commonMainApi", project(":miuix-core"))
    add("commonMainApi", project(":miuix-squircle"))
    add("commonMainImplementation", project(":miuix-icons-symbol"))
    add("commonMainApi", "org.jetbrains.androidx.navigationevent:navigationevent-compose:1.12.0-0.1.0")
}

val kolorSources = configurations.create("kolorSources") {
    isCanBeConsumed = false
    isTransitive = false
}

dependencies {
    add(kolorSources.name, "com.materialkolor:material-color-utilities:6.1.0:sources@jar")
}

val destination = layout.buildDirectory.dir("generated/kolor")
val adapter = rootProject.file("tools/adapt.py")
val python = providers.gradleProperty("python").orElse("python3")
val adaptKolor = tasks.register<Exec>("adaptKolor") {
    inputs.files(kolorSources, adapter)
    outputs.dir(destination)
    doFirst { commandLine(python.get(), adapter, "kolor", destination.get().asFile, kolorSources.singleFile) }
}

extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
    sourceSets.getByName("commonMain").kotlin.srcDir(adaptKolor.map { destination.get().dir("commonMain") })
}

// Reuse the portable implementation only, without importing other platform sources.
extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
    sourceSets.getByName("ohosMain").kotlin.srcDir(
        rootProject.file("../miuix-ui/src/iosMain/kotlin"),
    )
}


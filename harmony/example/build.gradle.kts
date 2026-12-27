// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

apply(plugin = "org.jetbrains.kotlin.plugin.serialization")

val composeExport = "org.jetbrains.compose.export:export:1.12.0-0.1.0"
val instrumented = providers.gradleProperty("deviceTests").orNull == "true"
val fusion = providers.gradleProperty("rendererBackend").orNull == "fusion-renderer"
val demos = tasks.register<Sync>("officialDemos") {
    from(rootProject.file("../example/shared/src/commonMain/kotlin/component")) {
        include("GlassBottomSheetDemo.kt", "GlassDialogDemo.kt")
        for (section in listOf("Button", "Switch", "Slider", "Checkbox", "RadioButton",
            "Dialog", "DropdownPopup", "BottomSheet", "SearchBar")) {
            include("${section}Section.kt")
        }
    }
    from(rootProject.tasks.named("checkSources")) {
        include("**/TextFieldSection.kt", "**/GroupedCardItems.kt")
    }
    into(layout.buildDirectory.dir("generated/officialDemos"))
    doLast { check(destinationDir.walk().count { it.extension == "kt" } == 13) { "Review upstream Example section names" } }
}

extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
    sourceSets.getByName("ohosMain").apply {
        if (instrumented) kotlin.srcDir("src/deviceTests/kotlin")
        kotlin.srcDir(demos)
        dependencies {
            api(composeExport)
            implementation(project(":miuix-window"))
            implementation(project(":miuix-nav"))
            implementation(project(":miuix-preference"))
            implementation(project(":miuix-glass"))
            implementation(project(":miuix-icons-symbol"))
        }
    }
    targets.withType<KotlinNativeTarget>().configureEach {
        val platform = name
        binaries.sharedLib {
            baseName = "kn"
            linkerOpts("-lrawfile.z", "-lGLESv2", "-lohresmgr")
            if (fusion) linkerOpts("-limage_packer")
            export(composeExport)
            freeCompilerArgs += "-Xbinary=cExportEntryPointsPath=${file("exports.txt").absolutePath}"
            if (instrumented && buildType.name == "DEBUG") {
                freeCompilerArgs += "-generate-no-exit-test-runner"
                for (module in listOf("miuix-glass", "miuix-icons-symbol", "miuix-material", "miuix-nav", "miuix-ui")) {
                    val tests = rootProject.file("$module/build/classes/kotlin/$platform/test/klib/${module}_test")
                    freeCompilerArgs += "-Xinclude=${tests.absolutePath}"
                    linkTaskProvider.configure {
                        dependsOn(":$module:compileTestKotlin${platform.replaceFirstChar(Char::uppercaseChar)}")
                        inputs.dir(tests)
                    }
                }
            }
        }
    }
}

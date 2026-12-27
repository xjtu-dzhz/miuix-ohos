// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

apply(plugin = "org.jetbrains.kotlin.plugin.serialization")

val composeExport = "org.jetbrains.compose.export:export:1.12.0-0.1.0"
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
        binaries.sharedLib {
            baseName = "kn"
            linkerOpts("-lrawfile.z", "-lGLESv2", "-lohresmgr")
            export(composeExport)
            freeCompilerArgs += "-Xbinary=cExportEntryPointsPath=${file("exports.txt").absolutePath}"
        }
    }
}

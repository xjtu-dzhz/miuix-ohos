// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

dependencies {
    add("commonMainApi", project(":miuix-ui"))
}

tasks.withType<org.gradle.jvm.tasks.Jar>().matching { it.name.contains("sources", ignoreCase = true) }.configureEach {
    from("src/ohosMain/ets") { into("ohosMain/ets") }
}

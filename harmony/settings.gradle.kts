// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

pluginManagement {
    repositories {
        maven("https://maven.eazytec-cloud.com/nexus/repository/maven-public/")
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        maven("https://maven.eazytec-cloud.com/nexus/repository/maven-public/")
        mavenCentral()
    }
}

rootProject.name = "miuix-harmony"
include(":miuix-core", ":miuix-material", ":miuix-squircle", ":miuix-icons-symbol")
include(":miuix-ui", ":miuix-preference", ":miuix-blur", ":miuix-glass", ":miuix-nav")
include(":miuix-window")
include(":example")

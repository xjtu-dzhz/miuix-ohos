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
        exclusiveContent {
            forRepository { mavenLocal() }
            filter { includeGroup("io.github.jimmywang0417") }
        }
        maven("https://maven.eazytec-cloud.com/nexus/repository/maven-public/")
        mavenCentral()
    }
}
rootProject.name = "miuix-external-consumer"

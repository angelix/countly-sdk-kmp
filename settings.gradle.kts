// Gradle settings for the Countly Kotlin Multiplatform SDK: plugin and dependency repositories,
// JDK toolchain resolution and the modules that make up the build.

pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    // Downloads a JDK matching the toolchain when none is installed locally.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "countly-sdk-kmp"

include(":sdk")
include(":swift-package")
include(":end-to-end-tests")

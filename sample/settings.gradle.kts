// Gradle settings for the sample app: a build of its own that includes the SDK's build, so the
// sample's dependency on ly.count.kmp:sdk resolves to the SDK project without publishing it.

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

rootProject.name = "countly-sdk-kmp-sample"

// The SDK's build: Gradle puts its :sdk project in place of ly.count.kmp:sdk.
includeBuild("..")

include(":shared")
include(":desktopApp")
include(":androidApp")

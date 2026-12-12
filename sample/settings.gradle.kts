// Gradle settings for the sample app: a build of its own that includes the SDK's build, so the
// sample's dependency on io.github.angelix:countly-sdk-kmp resolves to the SDK project without publishing it.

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

// The SDK's build: its :sdk project stands in for io.github.angelix:countly-sdk-kmp. Gradle finds a project by its
// name only, and the SDK is published under another, so the substitution is spelled out.
includeBuild("..") {
    dependencySubstitution {
        substitute(module("io.github.angelix:countly-sdk-kmp")).using(project(":sdk"))
    }
}

include(":shared")
include(":desktopApp")
include(":androidApp")

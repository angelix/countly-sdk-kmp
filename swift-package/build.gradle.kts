// Builds the Swift package of the SDK with Kotlin's Swift export: the SDK's API as the Swift module Countly, for apps
// written in Swift. The module has no API of its own. The SDK is exported through it, and not by itself, so that the
// libraries in the SDK's API are exported only as far as that API uses them.
// ./gradlew :swift-package:exportReleaseSwiftPackage writes the package to SwiftPackage/Release.
// ./gradlew :swift-package:check exports the debug package and checks that its Swift API holds the SDK's functions.
// run-swift-tests.sh runs the Swift tests of SwiftTests against the debug package, on the simulator that
// test-simulator.sh prints when none is named, and publish-package-branch.sh publishes the release package as a branch
// of a git repository.

import org.jetbrains.kotlin.gradle.swiftexport.ExperimentalSwiftExportDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
}

kotlin {
    iosArm64()
    iosSimulatorArm64()

    export {
        @OptIn(ExperimentalSwiftExportDsl::class)
        swift {
            moduleName = "CountlySDK"
            swiftPackageIntegration {}
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":sdk"))
        }
    }
}

// Compares the SDK's ABI dump with the Swift API of the debug package, by the count of functions of each name: a
// function of the SDK that Swift export left out fails the build, and so does one it generated as unavailable.
val checkSwiftApi by tasks.registering {
    group = "verification"
    description = "Checks that the Swift API of the debug package holds every function of the SDK's ABI dump."
    dependsOn("exportDebugSwiftPackage")
    val abiDump = rootProject.file("sdk/api/sdk.klib.api")
    val swiftApi = layout.projectDirectory.file("SwiftPackage/Debug/Sources/Countly/Countly.swift").asFile
    inputs.file(abiDump)
    doLast {
        val abiFunction = Regex(
            """^\s*(?:final|open|abstract)\s+(?:suspend\s+)?(?:inline\s+)?fun\s+(?:<[^>]*>\s+)?(?:\([^)]*\)\.)?([A-Za-z_][A-Za-z0-9_]*)\(([^)]*)\)""",
        )
        val swiftFunction = Regex("""^\s*(?:public|open)\s+(?:final\s+|override\s+|static\s+)*func\s+`?([A-Za-z_][A-Za-z0-9_]*)`?\(""")
        //what every Kotlin class has, and what a Swift enum has its own form of
        val notExported = Regex("""equals|hashCode|toString|valueOf|values|component\d+""")
        val expected = abiDump.readLines()
            .mapNotNull { abiFunction.find(it) }
            .filterNot { notExported.matches(it.groupValues[1]) }
            //Swift export leaves out a function that takes an Array; each of the SDK's has a form that takes a list
            .filterNot { "kotlin/Array<" in it.groupValues[2] }
            .groupingBy { it.groupValues[1] }
            .eachCount()
        require(expected.isNotEmpty()) { "No functions were read from $abiDump" }
        val swiftLines = swiftApi.readLines()
        val generated = swiftLines.mapNotNull { swiftFunction.find(it)?.groupValues?.get(1) }.groupingBy { it }.eachCount()
        val missing = expected.filter { (name, count) -> (generated[name] ?: 0) < count }
            .map { (name, count) -> "$name: $count in the ABI dump, ${generated[name] ?: 0} in the Swift API" }
        val unavailable = swiftLines.count { "unavailable" in it }
        if (missing.isNotEmpty() || unavailable > 0) {
            throw GradleException(
                "The Swift API lacks functions of the SDK: $missing; declarations marked unavailable: $unavailable. " +
                    "See $swiftApi",
            )
        }
    }
}

tasks.named("check") {
    dependsOn(checkSwiftApi)
}

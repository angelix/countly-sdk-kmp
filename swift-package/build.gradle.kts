// Builds the Swift package of the SDK with Kotlin's Swift export: the SDK's API as the Swift module Countly, for apps
// written in Swift. The module has no API of its own. The SDK is exported through it, and not by itself, so that the
// libraries in the SDK's API are exported only as far as that API uses them.
// ./gradlew :swift-package:exportReleaseSwiftPackage writes the package to SwiftPackage/Release.

import org.jetbrains.kotlin.gradle.plugin.mpp.export.SwiftExportVisibility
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
            swiftPackageIntegration {
                // atomicfu's compiler plugin rejects the bridges Swift export generates for the atomicfu module
                configure("org.jetbrains.kotlinx:atomicfu:${libs.versions.kotlinx.atomicfu.get()}", SwiftExportVisibility.HIDDEN)
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":sdk"))
        }
    }
}

// Builds the Swift package of the SDK with Kotlin's Swift export: the SDK's API as the Swift module Countly, for apps
// written in Swift. The SDK is exported through this module, and not by itself, so that the libraries in the SDK's API are
// exported only as far as that API uses them. The module has no Kotlin API of its own. What it adds is in Sources: the
// Swift file SwiftCalls.swift, which becomes part of the Swift module Countly.
// ./gradlew :swift-package:exportReleaseSwiftPackage writes the package to SwiftPackage/Release.
// Both packages carry PrivacyInfo.xcprivacy, the SDK's privacy manifest, as a resource, and the Swift file of
// notification-service-ios as a product of its own, which an app's notification service extension links without the SDK.
// ./gradlew :swift-package:check exports the debug package and checks that its Swift API holds the SDK's functions, and
// that the privacy manifest gives a reason for each of the system's APIs its library uses and Apple asks a reason for.
// run-swift-tests.sh runs the Swift tests of SwiftTests against the debug package, on the simulator that
// test-simulator.sh prints when none is named, publish-package-branch.sh publishes the release package as a branch of a
// git repository, and publish-package-version.sh as a version that apps name.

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

// Swift export writes a package of the SDK alone, so the export puts the Swift file of Sources and the privacy manifest
// beside the sources of the target Countly and the notification service file beside the other targets. The manifest and
// the notification service file it names in Package.swift.
tasks.withType<Sync>().matching { it.name == "exportDebugSwiftPackage" || it.name == "exportReleaseSwiftPackage" }.configureEach {
    from("Sources") { into("Sources") }
    from("PrivacyInfo.xcprivacy") { into("Sources/Countly") }
    from(rootProject.file("notification-service-ios/Sources")) { into("Sources") }
    doLast {
        val packageManifest = destinationDir.resolve("Package.swift")
        var content = packageManifest.readText()
        fun addAfter(place: Regex, addition: String) {
            val match = requireNotNull(place.findAll(content).singleOrNull()) { "Not a single match of $place in $packageManifest" }
            content = content.replaceRange(match.range, match.value + addition)
        }
        addAfter(Regex("""name: "Countly",\s*dependencies: \[[^]]*]"""), """,
            resources: [.copy("PrivacyInfo.xcprivacy")]""")
        addAfter(Regex("""(?m)^    products: \[$"""), """
        .library(name: "CountlyNotificationService", targets: ["CountlyNotificationService"]),""")
        addAfter(Regex("""(?m)^    targets: \[$"""), """
        .target(name: "CountlyNotificationService"),""")
        packageManifest.writeText(content)
    }
}

// Compares the system's APIs that the library of the debug package refers to with the privacy manifest: App Store Connect
// refuses an app that uses one of Apple's required reason APIs without a reason for its category.
val checkPrivacyManifest = tasks.register("checkPrivacyManifest") {
    group = "verification"
    description = "Checks that the privacy manifest covers the required reason APIs that the debug package's library uses."
    dependsOn("exportDebugSwiftPackage")
    val privacyManifest = layout.projectDirectory.file("PrivacyInfo.xcprivacy").asFile
    val library = layout.projectDirectory.file("SwiftPackage/Debug/CountlySDKKotlin.xcframework/ios-arm64/libCountlySDKKotlin.a").asFile
    inputs.file(privacyManifest)
    doLast {
        //Apple's list of each category: functions, constants and classes as the linker names them, then method names
        val requiredReasonApis = mapOf(
            "FileTimestamp" to setOf(
                "_getattrlist", "_getattrlistbulk", "_fgetattrlist", "_getattrlistat", "_stat", "_fstat", "_fstatat", "_lstat",
                "_NSFileCreationDate", "_NSFileModificationDate", "_NSURLContentModificationDateKey", "_NSURLCreationDateKey",
                "fileCreationDate", "fileModificationDate", "creationDate", "modificationDate",
            ),
            "SystemBootTime" to setOf("_mach_absolute_time", "systemUptime"),
            "DiskSpace" to setOf(
                "_statfs", "_statvfs", "_fstatfs", "_fstatvfs", "_NSFileSystemFreeSize", "_NSFileSystemSize",
                "_NSURLVolumeAvailableCapacityKey", "_NSURLVolumeAvailableCapacityForImportantUsageKey",
                "_NSURLVolumeAvailableCapacityForOpportunisticUsageKey", "_NSURLVolumeTotalCapacityKey",
            ),
            "ActiveKeyboards" to setOf("activeInputModes"),
            "UserDefaults" to setOf("_OBJC_CLASS_\$_NSUserDefaults"),
        )
        fun lastWords(vararg command: String): Set<String> {
            val process = ProcessBuilder(*command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            val words = process.inputStream.bufferedReader().useLines { lines -> lines.map { it.trim().substringAfterLast(' ') }.toSet() }
            require(process.waitFor() == 0 && words.isNotEmpty()) { "${command.first()} read nothing from $library" }
            return words
        }
        val used = lastWords("nm", "-u", library.path) + lastWords("otool", "-v", "-s", "__TEXT", "__objc_methname", library.path)
        val declared = Regex("NSPrivacyAccessedAPICategory(\\w+)").findAll(privacyManifest.readText()).map { it.groupValues[1] }.toSet()
        val usedApis = requiredReasonApis.mapValues { (_, apis) -> apis intersect used }.filterValues { it.isNotEmpty() }
        val undeclared = usedApis - declared
        val unused = declared - usedApis.keys
        if (undeclared.isNotEmpty() || unused.isNotEmpty()) {
            throw GradleException(
                "$privacyManifest does not match the library: without a reason $undeclared; with a reason but not used $unused",
            )
        }
    }
}

// Compares the SDK's ABI dump with the Swift API of the debug package, by the count of functions of each name: a
// function of the SDK that Swift export left out fails the build, and so does one it generated as unavailable.
val checkSwiftApi = tasks.register("checkSwiftApi") {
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
    dependsOn(checkSwiftApi, checkPrivacyManifest)
}

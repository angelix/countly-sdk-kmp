// Build script for the Countly Kotlin Multiplatform SDK library: its Android, JVM and iOS targets,
// source sets and dependencies, public ABI validation, API documentation and publishing.

import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation
import org.jetbrains.kotlin.gradle.swiftexport.ExperimentalSwiftExportDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.kotlinxSerialization)
    alias(libs.plugins.dokka)
    alias(libs.plugins.atomicfu)
    alias(libs.plugins.mavenPublish)
}

// The SDK's version, which SdkIdentity.kt reports to the server. A build is a snapshot of it, unless the release
// workflow names it as the release with -PreleaseVersion, which has to be this version.
val sdkVersion = "0.1.0"
val releaseVersion = providers.gradleProperty("releaseVersion").orNull
require(releaseVersion == null || releaseVersion == sdkVersion) {
    "The release is named $releaseVersion and the SDK's version is $sdkVersion"
}

// The coordinates the library is published under: io.github.angelix:countly-sdk-kmp, with a variant per target.
group = "io.github.angelix"
version = if (releaseVersion == null) "$sdkVersion-SNAPSHOT" else sdkVersion

// Maven Central takes the release, with every file signed, and its snapshot repository takes the snapshots.
mavenPublishing {
    publishToMavenCentral()
    signAllPublications()
    coordinates(group.toString(), "countly-sdk-kmp", version.toString())

    pom {
        name.set("Countly SDK for Kotlin Multiplatform")
        description.set("A Kotlin Multiplatform SDK for Countly: a port of the Countly Android SDK for Android, iOS and the JVM.")
        url.set("https://github.com/angelix/countly-sdk-kmp")
        licenses {
            license {
                name.set("MIT License")
                url.set("https://github.com/angelix/countly-sdk-kmp/blob/main/LICENSE")
            }
        }
        developers {
            developer {
                id.set("angelix")
                name.set("Angelos Veglektsis")
                url.set("https://github.com/angelix")
            }
        }
        scm {
            url.set("https://github.com/angelix/countly-sdk-kmp")
            connection.set("scm:git:https://github.com/angelix/countly-sdk-kmp.git")
            developerConnection.set("scm:git:ssh://git@github.com/angelix/countly-sdk-kmp.git")
        }
    }
}

kotlin {
    jvmToolchain(libs.versions.jvm.toolchain.get().toInt())

    android {
        namespace = "ly.count.kmp.sdk"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        // The SDK reads time zones through kotlinx-datetime, which needs java.time, and Android has that from 8.0
        // on. Built with core library desugaring, the SDK asks it of its apps: one that has not turned it on fails
        // to build, where it would end on Android 7 otherwise.
        enableCoreLibraryDesugaring = true

        // Common tests also run as Android host tests, where android.jar methods such as
        // android.util.Log are stubs; returning default values lets them run without a device.
        withHostTest {
            isReturnDefaultValues = true
        }

        compilerOptions {
            // Interface methods with a body compile to JVM default methods only; the library has
            // no callers built against a Kotlin version that needs DefaultImpls classes.
            jvmDefault.set(JvmDefaultMode.NO_COMPATIBILITY)
        }
    }

    jvm {
        compilerOptions {
            jvmDefault.set(JvmDefaultMode.NO_COMPATIBILITY)
        }
    }
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        // The Objective-C code of src/nativeInterop/cinterop/viewControllers.def, which names the app's view
        // controllers for automatic view tracking.
        target.compilations.getByName("main").cinterops.create("viewControllers")
    }

    compilerOptions {
        // Platform types such as PlatformLog and PlatformContext are expect/actual classes.
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()

    // The names the SDK has in a Swift API that Kotlin's Swift export generates from it: the module an app imports,
    // and the package its names are not prefixed with.
    export {
        @OptIn(ExperimentalSwiftExportDsl::class)
        swift {
            moduleName = "Countly"
            rootPackage = "ly.count.kmp.sdk"
        }
    }

    sourceSets {
        all {
            languageSettings.optIn("kotlin.uuid.ExperimentalUuidApi")
            languageSettings.optIn("kotlin.time.ExperimentalTime")
        }
        matching { it.name.startsWith("ios") }.configureEach {
            languageSettings.optIn("kotlinx.cinterop.ExperimentalForeignApi")
        }
        matching { it.name.endsWith("Test") }.configureEach {
            languageSettings.optIn("kotlinx.coroutines.ExperimentalCoroutinesApi")
        }

        // Code shared by the Android and JVM targets. Kotlin has no source set shared between
        // a JVM and an Android target, so the directory is compiled into both of them.
        androidMain { kotlin.srcDir("src/jvmAndAndroidMain/kotlin") }
        jvmMain { kotlin.srcDir("src/jvmAndAndroidMain/kotlin") }
        getByName("androidHostTest") { kotlin.srcDir("src/jvmAndAndroidTest/kotlin") }
        jvmTest { kotlin.srcDir("src/jvmAndAndroidTest/kotlin") }

        commonMain.dependencies {
            // The SDK's API has their types, its flows and JSON objects, so apps compile against them.
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
            implementation(libs.multiplatform.settings)
            implementation(libs.okio)
            implementation(libs.kotlinx.datetime)
            implementation(libs.ktor.client.core)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.androidx.lifecycle.process)
        }
        jvmMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.ktor.network)
        }
        // Ktor logs through SLF4J on the JVM. The tests choose its no-op provider, as an app chooses its
        // own, so SLF4J does not warn on stderr that it found none.
        jvmTest.dependencies {
            runtimeOnly(libs.slf4j.nop)
            implementation(libs.okhttp.mockwebserver3)
            implementation(libs.okhttp.tls)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.robolectric)
            implementation(libs.junit)
            runtimeOnly(libs.slf4j.nop)
            implementation(libs.okhttp.mockwebserver3)
            implementation(libs.okhttp.tls)
        }
    }
}

dependencies {
    // The library that core library desugaring takes java.time from. An app has to use this version or a later one.
    coreLibraryDesugaring(libs.desugar.jdk.libs)
}

tasks.named<Test>("jvmTest") {
    // PublishedVersionTest holds the version the SDK reports against this one.
    systemProperty("countly.sdkVersion", sdkVersion)
    // DocumentationSnippetsTest reads the documentation and the sample files of every test source set, so a change to
    // them runs the JVM tests again instead of reusing their last result.
    inputs.files(
        rootProject.file("README.md"),
        fileTree(rootProject.file("docs")) { include("*.md") },
        fileTree("src") { include("*Test/**/ReadmeSamples*.kt") },
        rootProject.file("swift-package/SwiftTests/Sources/GuideSamples/GuideSamples.swift"),
    ).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("documentation")
    // JavaVisibilityTest reads the JVM API dump, so a change to it runs the JVM tests again.
    inputs.file("api/jvm/sdk.api").withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("jvmApiDump")
}

tasks.withType<Test>().matching { it.name == "testAndroidHostTest" }.configureEach {
    // CountlyPushActivityTest reads the SDK's manifest, which the Android host tests run without, so a change to it
    // runs them again instead of reusing their last result.
    inputs.file("src/androidMain/AndroidManifest.xml").withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("sdkManifest")
}

// The API reference documents every public declaration: an undocumented one is a warning, and a warning fails it.
dokka {
    dokkaPublications.html {
        failOnWarning.set(true)
    }
    dokkaSourceSets.configureEach {
        reportUndocumented.set(true)
    }
    // Dokka refuses a directory shared by two source sets, and jvmAndAndroidMain is compiled into both the JVM and the
    // Android targets. It declares nothing public, so the JVM source set alone analyses it.
    dokkaSourceSets.named("androidMain") {
        val sharedWithJvm = file("src/jvmAndAndroidMain/kotlin")
        sourceRoots.setFrom(kotlin.sourceSets.getByName("androidMain").kotlin.sourceDirectories.filter { it != sharedWithJvm })
    }
}

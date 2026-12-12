// Build script of the sample's shared module: the Compose UI and the SDK wiring in common code,
// for the Android, desktop and iOS apps. The iOS app takes it as the static framework Shared.

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(libs.versions.jvm.toolchain.get().toInt())

    android {
        namespace = "ly.count.kmp.sample.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        // Common tests also run as Android host tests.
        withHostTest {}
    }

    jvm("desktop")

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
            // The sample's API carries SDK types, such as CountlyConfig; exporting the SDK puts the classes
            // that enclose them in the header too, so Swift sees every type the header names.
            export(libs.countly.sdk)
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.countly.sdk)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.multiplatform.settings)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.multiplatform.settings.test)
        }
        androidMain.dependencies {
            // The push section asks for the notification permission and shows a dialog over the activity.
            implementation(libs.androidx.activity.compose)
            // The crashes section ends the app with the test crash of Countly's native library.
            implementation(libs.countly.sdk.native)
        }
        getByName("desktopTest").dependencies {
            implementation(libs.kotlinx.coroutines.test)
            // Ktor logs through SLF4J on the JVM; the tests discard its lines.
            runtimeOnly(libs.slf4j.nop)
        }
    }
}

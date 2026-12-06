// Build script of the sample's Android app: an application showing the shared screen, built with
// ./gradlew -p sample :androidApp:assembleDebug. AGP compiles its Kotlin itself.

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

android {
    namespace = "ly.count.kmp.sample.android"
    // androidx Compose 1.13 asks apps to compile against the 37.1 minor release or later.
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "ly.count.kmp.sample"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    jvmToolchain(libs.versions.jvm.toolchain.get().toInt())
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.countly.sdk)
    implementation(libs.androidx.activity.compose)
    implementation(libs.multiplatform.settings)
}

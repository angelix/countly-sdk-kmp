// Build script of the sample's Android app: an application showing the shared screen, built with
// ./gradlew -p sample :androidApp:assembleDebug. AGP compiles its Kotlin itself. With a google-services.json beside
// this file, the app also registers with Firebase Cloud Messaging and takes its messages.

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

// Firebase's settings for the app, which a developer downloads from a Firebase project of their own; git ignores
// the file. Without it the push section still shows the messages of its own field.
val firebaseIsSetUp = file("google-services.json").exists()
if (firebaseIsSetUp) {
    apply(plugin = libs.plugins.googleServices.get().pluginId)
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

    compileOptions {
        // The SDK reads time zones through java.time, which Android has from 8.0 on: below it, this brings it along.
        isCoreLibraryDesugaringEnabled = true
    }

    if (firebaseIsSetUp) {
        sourceSets {
            getByName("main").kotlin.directories += "src/firebase/kotlin"
            // A source set has one manifest, so the messaging service's entry comes in as each build type's manifest.
            getByName("debug").manifest.srcFile("src/firebase/AndroidManifest.xml")
            getByName("release").manifest.srcFile("src/firebase/AndroidManifest.xml")
        }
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
    // Countly's catcher of native crashes, whose dumps the SDK reports.
    implementation(libs.countly.sdk.native)
    // Always there: the SDK's push code finds its provider by Firebase's classes, with or without a Firebase project.
    implementation(libs.firebase.messaging)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
}

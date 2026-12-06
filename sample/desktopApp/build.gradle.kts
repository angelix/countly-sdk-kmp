// Build script of the sample's desktop app: a Compose Desktop application showing the shared screen,
// run with ./gradlew -p sample :desktopApp:run.

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(libs.versions.jvm.toolchain.get().toInt())
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.countly.sdk)
    // Compose's desktop artifacts carry the binaries of every desktop OS; packaging keeps the target's.
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.multiplatform.settings)
    // Ktor logs through SLF4J on the JVM; the sample discards its lines.
    runtimeOnly(libs.slf4j.nop)

    testImplementation(kotlin("test"))
}

compose.desktop {
    application {
        mainClass = "ly.count.kmp.sample.desktop.MainKt"
        // Skia's native library loads through System.load, which from JDK 24 on (JEP 472) prints a warning unless
        // native access is enabled for the caller.
        jvmArgs += "--enable-native-access=ALL-UNNAMED"
    }
}

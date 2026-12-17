// The end-to-end tests on the JVM: Gradle names the server, and each app key keeps its data in the module's build directory.
package ly.count.kmp.endtoend

import ly.count.kmp.sdk.CountlyConfig
import ly.count.kmp.sdk.setStorageDirectory

actual val countlyServerUrl: String =
    checkNotNull(System.getProperty("countly.serverUrl")) { "Run the tests with ./gradlew :end-to-end-tests:jvmTest" }

actual fun platformConfig(appKey: String, serverUrl: String): CountlyConfig =
    CountlyConfig(appKey, serverUrl).setStorageDirectory("build/countly-storage/$appKey")

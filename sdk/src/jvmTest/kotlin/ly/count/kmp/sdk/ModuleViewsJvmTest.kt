// Tests for views on the JVM, which names no screens: automatic view tracking is not supported, and the app records
// its views through its own calls.
package ly.count.kmp.sdk

import kotlin.test.Test

class ModuleViewsJvmTest {
    @Test
    fun automaticTrackingWarnsOnUnsupportedPlatform() = runCountlyTest {
        ModuleViewsTests.validateAutomaticTrackingIsUnsupported(testScheduler)
    }
}

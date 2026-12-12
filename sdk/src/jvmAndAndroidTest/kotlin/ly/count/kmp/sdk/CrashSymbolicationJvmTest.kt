// Tests that crash reports on the JVM and Android carry nothing for the server to turn addresses into names: their
// stack traces name their frames.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class CrashSymbolicationJvmTest {
    @Test
    fun stackTrace_hasNoSymbolicationFields() {
        assertEquals(emptyMap(), crashSymbolicationFields(crashStackTrace(RuntimeException("A failure"))))
    }

    @Test
    fun recordedCrash_carriesNoSymbolicationFields() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.crashes().recordHandledException(RuntimeException("A failure"))

        val report = JSONObject(TestUtils.getCurrentRQ(countly).single().getValue("crash"))
        for (key in listOf("_binary_images", "_build_uuid", "_executable_name", "_architecture")) {
            assertFalse(report.has(key), "a crash report carries no [$key]")
        }
        countly.halt()
    }
}

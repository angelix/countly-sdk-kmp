// Tests for what an iOS crash report carries for the server to turn the addresses of its stack trace into names: the
// binary images of the trace, each with its load address and build UUID, and the app's executable and architecture,
// as the Countly iOS SDK sends them. The executable of the test process is test.kexe.
package ly.count.kmp.sdk

import kotlinx.cinterop.toLong
import ly.count.kmp.sdk.internal.json.JSONObject
import platform.posix.RTLD_DEFAULT
import platform.posix.RTLD_MAIN_ONLY
import platform.posix.dlsym
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CrashSymbolicationIosTest {
    private val uuidText = Regex("[0-9A-F]{8}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{12}")

    /** The address the test process's executable is loaded at, as a crash report writes addresses. */
    private val executableLoadAddress: String =
        "0x" + dlsym(RTLD_MAIN_ONLY, "_mh_execute_header").toLong().toString(16).uppercase()

    /** The binary images among [fields], by name. */
    @Suppress("UNCHECKED_CAST")
    private fun images(fields: Map<String, Any>): Map<String, Map<String, String>> =
        fields.getValue("_binary_images") as Map<String, Map<String, String>>

    @Test
    fun traceOfAKotlinException_namesTheBinaryItsFramesAreIn() {
        val fields = crashSymbolicationFields(crashStackTrace(RuntimeException("A failure")))

        val image = assertNotNull(images(fields)["test.kexe"])
        assertEquals(setOf("la", "id"), image.keys)
        assertEquals(executableLoadAddress, image["la"])
        assertTrue(uuidText.matches(image.getValue("id")), "the build UUID is written as NSUUID writes it: [${image["id"]}]")
    }

    @Test
    fun traceOfAnObjectiveCException_namesTheBinaryItsFramesAreIn() {
        val address = dlsym(RTLD_DEFAULT, "malloc").toLong()
        val frame = "0   libsystem_malloc.dylib              0x${address.toString(16).padStart(16, '0')} malloc + 0"

        val fields = crashSymbolicationFields(crashStackTrace(ObjectiveCException("NSGenericException", "A failure", listOf(frame))))

        val name = images(fields).keys.single()
        assertTrue(name.startsWith("libsystem_malloc"), "the image of malloc's address: [$name]")
        assertTrue(uuidText.matches(images(fields).getValue(name).getValue("id")))
    }

    @Test
    fun executable_isTheAppsOwn_whateverTheTraceHolds() {
        val ofATrace = crashSymbolicationFields(crashStackTrace(RuntimeException("A failure")))
        val ofNoFrames = crashSymbolicationFields("NSGenericException: A failure")

        for (fields in listOf(ofATrace, ofNoFrames)) {
            assertEquals("test.kexe", fields["_executable_name"])
            assertEquals(images(ofATrace).getValue("test.kexe")["id"], fields["_build_uuid"])
            assertEquals("arm64", fields["_architecture"])
        }
    }

    @Test
    fun traceWithoutAddresses_hasNoImages() {
        assertEquals(emptyMap(), images(crashSymbolicationFields("NSGenericException: A failure")))
    }

    /** An address that no image holds, here one in the page nothing is ever loaded at, is left out. */
    @Test
    fun addressOfNoImage_isLeftOut() {
        assertEquals(emptyMap(), images(crashSymbolicationFields("0   ???                                 0x0000000000000010 0x0 + 16")))
    }

    @Test
    fun recordedCrash_carriesTheFields() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.crashes().recordHandledException(RuntimeException("A failure"))

        val report = JSONObject(TestUtils.getCurrentRQ(countly).single().getValue("crash"))
        val image = report.getJSONObject("_binary_images").getJSONObject("test.kexe")
        assertEquals(executableLoadAddress, image.getString("la"))
        assertEquals(image.getString("id"), report.getString("_build_uuid"))
        assertEquals("test.kexe", report.getString("_executable_name"))
        assertEquals("arm64", report.getString("_architecture"))
        //the fields are no change of the app's crash filter to the report
        assertEquals(0, report.getInt("_ob"))
        assertFalse(report.has("_native_cpp"))
        countly.halt()
    }
}

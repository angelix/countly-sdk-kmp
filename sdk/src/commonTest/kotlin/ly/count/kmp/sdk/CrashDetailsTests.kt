// Tests for the crash parameter of a crash report: the stack trace, whether the crash was fatal, the device metrics of
// a regular or a native crash, and the crash segmentation. Ported from the Countly Android SDK's CrashDetailsTests;
// its crashMetrics_override case is DeviceInfoTests' crashMetrics_takeOnlyTheCommonOverrides.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrashDetailsTests {
    private val regularDeviceInfo = DeviceInfo(null, TestMetricProvider())

    @Test
    fun simpleCrashDetails_1() {
        val errorText = "SomeError"
        val nonfatal = false
        val isNativeCrash = false
        val cData = regularDeviceInfo.getCrashDataJSON(createCrashData(errorText, nonfatal, LinkedHashMap(), isNativeCrash), isNativeCrash).toString()
        assertCrashData(cData, errorText, nonfatal, isNativeCrash)
    }

    @Test
    fun simpleCrashDetails_2() {
        val errorText = "SomeError!@##"
        val nonfatal = true
        val isNativeCrash = false
        val cData = regularDeviceInfo.getCrashDataJSON(createCrashData(errorText, nonfatal, LinkedHashMap(), isNativeCrash), isNativeCrash).toString()
        assertCrashData(cData, errorText, nonfatal, isNativeCrash)
    }

    @Test
    fun simpleCrashDetails_3() {
        val errorText = "SomeError65756"
        val nonfatal = true
        val isNativeCrash = true
        val cData = regularDeviceInfo.getCrashDataJSON(createCrashData(errorText, nonfatal, LinkedHashMap(), isNativeCrash), isNativeCrash).toString()
        assertCrashData(cData, errorText, nonfatal, isNativeCrash)
    }

    @Test
    fun simpleCrashDetails_4() {
        val errorText = "SomeErrorsh454353"
        val nonfatal = false
        val isNativeCrash = true
        val cData = regularDeviceInfo.getCrashDataJSON(createCrashData(errorText, nonfatal, LinkedHashMap(), isNativeCrash), isNativeCrash).toString()
        assertCrashData(cData, errorText, nonfatal, isNativeCrash)
    }

    @Test
    fun testCustomSegments() {
        val errorText = "SomeError!@##"
        val nonfatal = true
        val isNativeCrash = false
        val cSeg = createMapString(5)

        val cData = regularDeviceInfo.getCrashDataJSON(createCrashData(errorText, nonfatal, cSeg, isNativeCrash), isNativeCrash).toString()
        assertCrashData(cData, errorText, nonfatal, isNativeCrash)

        val custom = JSONObject(cData).getJSONObject("_custom")
        assertEquals<Map<String, Any?>>(cSeg, custom.keys().asSequence().associateWith { custom.get(it) })
    }

    /** The breadcrumbs of a regular crash are its "_logs", one per line; a native crash carries none. */
    @Test
    fun breadcrumbs_areTheLogsOfARegularCrashOnly() {
        val regular = regularDeviceInfo.getCrashDataJSON(CrashData("e", LinkedHashMap(), mutableListOf("a", "b"), metrics(false), true), false)
        val native = regularDeviceInfo.getCrashDataJSON(CrashData("e", LinkedHashMap(), mutableListOf("a", "b"), metrics(true), true), true)

        assertEquals("a\nb\n", regular.getString("_logs"))
        assertFalse(native.has("_logs"))
    }

    private fun metrics(isNativeCrash: Boolean): MutableMap<String, Any?> = LinkedHashMap(regularDeviceInfo.getCrashMetrics(isNativeCrash, null))

    private fun createCrashData(errorText: String, nonfatal: Boolean, crashSegmentation: MutableMap<String, Any?>, isNativeCrash: Boolean): CrashData =
        CrashData(errorText, crashSegmentation, ArrayList(), metrics(isNativeCrash), !nonfatal)

    /** A map of [count] random keys to random values, as text. */
    private fun createMapString(count: Int): MutableMap<String, Any?> {
        val result = LinkedHashMap<String, Any?>()
        while (result.size < count) {
            result[Random.nextInt().toString()] = Random.nextInt().toString()
        }
        return result
    }

    private fun assertCrashData(cData: String, error: String, nonfatal: Boolean, isNativeCrash: Boolean) {
        val crash = JSONObject(cData)
        assertEquals(error, crash.getString("_error"))
        assertEquals(nonfatal.toString(), crash.getString("_nonfatal"))
        assertEquals("A", crash.getString("_os"))
        assertEquals("C", crash.getString("_device"))
        assertEquals("B", crash.getString("_os_version"))
        assertEquals("E", crash.getString("_resolution"))
        assertEquals("D", crash.getString("_manufacturer"))
        assertEquals("N", crash.getString("_cpu"))
        assertEquals("O", crash.getString("_opengl"))
        assertEquals("T", crash.getString("_root"))
        assertEquals("48", crash.getString("_ram_total"))
        assertEquals("45", crash.getString("_disk_total"))

        if (isNativeCrash) {
            assertTrue(cData.contains("\"_native_cpp\":true"))
            assertFalse(crash.has("_ram_current"))
        } else {
            assertFalse(crash.has("_native_cpp"))
            assertEquals("12", crash.getString("_ram_current"))
            assertEquals("23", crash.getString("_disk_current"))
            assertEquals("6", crash.getString("_bat"))
            assertEquals("88", crash.getString("_run"))
            assertEquals("S", crash.getString("_orientation"))
            assertEquals("V", crash.getString("_muted"))
            assertEquals("true", crash.getString("_background"))
        }
    }
}

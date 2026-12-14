// Tests for Utils: string helpers, joining stored values, request age checks, time difference text,
// request parameter splitting and joining, and the random value used for request salts.
package ly.count.kmp.sdk

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UtilsTests {
    private val log = ModuleLog()

    @AfterTest
    fun tearDown() = restoreSystemTime()

    @Test
    fun isEmpty() {
        assertTrue(Utils.isNullOrEmpty(""))
        assertTrue(Utils.isNullOrEmpty(null))
        assertFalse(Utils.isNullOrEmpty("aa"))
        assertFalse(Utils.isNullOrEmpty("1123āšē"))
    }

    @Test
    fun isNotEmpty() {
        assertFalse(Utils.isNotNullOrEmpty(""))
        assertFalse(Utils.isNotNullOrEmpty(null))
        assertTrue(Utils.isNotNullOrEmpty("aa"))
        assertTrue(Utils.isNotNullOrEmpty("1123āšē"))
    }

    /** A simple verification that 'joinCountlyStore' is performing as expected. */
    @Test
    fun joinCountlyStore() {
        assertEquals("a;11b;cd22", Utils.joinCountlyStore(listOf("a", "11b", "cd22"), ";"))
        assertEquals("", Utils.joinCountlyStore(emptyList(), ";"))
        assertEquals("one", Utils.joinCountlyStore(listOf("one"), ";"))
    }

    /** For verifying if formatTimeDifference returns correct time information from milliseconds. */
    @Test
    fun timeFormatterTests() {
        assertEquals("-1 millisecond(s)", Utils.formatTimeDifference(-1))
        assertEquals("0 millisecond(s)", Utils.formatTimeDifference(0))
        assertEquals("5 millisecond(s)", Utils.formatTimeDifference(5))
        assertEquals("1 second(s)", Utils.formatTimeDifference(1000))
        assertEquals("2 second(s)", Utils.formatTimeDifference(2000))
        assertEquals("1 minute(s)", Utils.formatTimeDifference(60_000))
        assertEquals("20 minute(s)", Utils.formatTimeDifference(1_200_000))
        assertEquals("1 hour(s)", Utils.formatTimeDifference(3_600_000))
        assertEquals("2 hour(s)", Utils.formatTimeDifference(9_600_000)) // instead of ~2.5
        assertEquals("1 day(s) and 0 hour(s)", Utils.formatTimeDifference(86_400_000))
        assertEquals("9 day(s) and 7 hour(s)", Utils.formatTimeDifference(804_000_000))
        assertEquals("1 month(s) and 0 day(s)", Utils.formatTimeDifference(2_592_000_000L))
        assertEquals("2 month(s) and 27 day(s)", Utils.formatTimeDifference(7_522_090_000L))
    }

    /** Verifying if the isRequestTooOld works correctly if a request has a timestamp. */
    @Test
    fun isRequestTooOld_validRequest() {
        assertTrue(Utils.isRequestTooOld("request&timestamp=1692963331000", 1, UtilsTime.wallClockMs(), "Test", log))
    }

    @Test
    fun isRequestTooOld_recentRequest() {
        TestClock(1_692_963_331_000L + 30 * 60_000L).install()
        assertFalse(Utils.isRequestTooOld("request&timestamp=1692963331000", 1, UtilsTime.wallClockMs(), "Test", log))
    }

    /** Checking the age of requests draws no timestamp, so however many are checked, the next timestamp is the next one. */
    @Test
    fun isRequestTooOld_drawsNoTimestamp() {
        TestClock(1_692_963_331_000L).install()
        val before = UtilsTime.currentTimestampMs()

        repeat(1_000) { Utils.isRequestTooOld("request&timestamp=1692963331000", 1, UtilsTime.wallClockMs(), "Test", log) }

        assertEquals(before + 1, UtilsTime.currentTimestampMs())
    }

    /** Verifying if the isRequestTooOld works correctly if a request does not have a timestamp. */
    @Test
    fun isRequestTooOld_noTimestampInRequest() {
        assertFalse(Utils.isRequestTooOld("request", 1, UtilsTime.wallClockMs(), "Test", log))
    }

    /** Verifying if the isRequestTooOld works correctly if a negative dropAge provided. */
    @Test
    fun isRequestTooOld_negativeZeroDropAge() {
        assertFalse(Utils.isRequestTooOld("request&timestamp=1692963331000", -1, UtilsTime.wallClockMs(), "Test", log))
        assertFalse(Utils.isRequestTooOld("request&timestamp=1692963331000", 0, UtilsTime.wallClockMs(), "Test", log))
    }

    /** Verifying if the isRequestTooOld works correctly if the request has an invalid timestamp. */
    @Test
    fun isRequestTooOld_invalidTimestamp() {
        assertFalse(Utils.isRequestTooOld("request&timestamp=invalid_timestamp", 1, UtilsTime.wallClockMs(), "Test", log))
    }

    /** A timestamp shorter than thirteen digits at the end of the request is not a valid timestamp. */
    @Test
    fun isRequestTooOld_shortTimestamp() {
        assertFalse(Utils.isRequestTooOld("request&timestamp=123", 1, UtilsTime.wallClockMs(), "Test", log))
    }

    /** Verify if the extractValueFromString works correctly with different requests. */
    @Test
    fun extractValuesFromString() {
        // extraction part is at the center
        var extractResult = Utils.extractValueFromString("sth&new_end_point=o/sdk&sthelse", "&new_end_point=", "&")
        assertEquals("sth&sthelse", extractResult.first)
        assertEquals("o/sdk", extractResult.second)

        // extraction part is at the center with double ending string
        extractResult = Utils.extractValueFromString("sth&new_end_point=o/sdk&sthelse&", "&new_end_point=", "&")
        assertEquals("sth&sthelse&", extractResult.first)
        assertEquals("o/sdk", extractResult.second)

        // extraction part does not exist
        extractResult = Utils.extractValueFromString("sth&", "&new_end_point=", "&")
        assertEquals("sth&", extractResult.first)
        assertNull(extractResult.second)

        // only starting string
        extractResult = Utils.extractValueFromString("&new_end_point=", "&new_end_point=", "&")
        assertEquals("", extractResult.first)
        assertEquals("", extractResult.second)
    }

    /** "splitIntoParams" with null, empty, and junk values. Returned maps should be empty. */
    @Test
    fun splitIntoParams_badValues() {
        assertTrue(Utils.splitIntoParams(null, log).isEmpty())
        assertTrue(Utils.splitIntoParams("", log).isEmpty())
        assertTrue(Utils.splitIntoParams(" ", log).isEmpty())
    }

    /** "splitIntoParams" with garbage params. Returned maps should contain only valid params. */
    @Test
    fun splitIntoParams_junkValues() {
        assertTrue(Utils.splitIntoParams("aa,bbb", log).isEmpty())
        assertTrue(Utils.splitIntoParams("aaa=", log).isEmpty())
        assertTrue(Utils.splitIntoParams("bbb&", log).isEmpty())

        val result = Utils.splitIntoParams("aaa=bbb=ccc&ddd=eee", log)
        assertEquals(1, result.size)
        assertEquals("eee", result["ddd"])
    }

    /** "splitIntoParams" with valid params. Returned maps should contain all expected params. */
    @Test
    fun splitIntoParams_validValues() {
        var result = Utils.splitIntoParams("aaa=bbb", log)
        assertEquals(1, result.size)
        assertEquals("bbb", result["aaa"])

        result = Utils.splitIntoParams("aaa=bbb&ccc=ddd", log)
        assertEquals(2, result.size)
        assertEquals("bbb", result["aaa"])
        assertEquals("ddd", result["ccc"])
    }

    /** "combineParamsIntoRequest" with empty map. Returned string should be empty. */
    @Test
    fun combineParamsIntoRequest_badValues() {
        assertTrue(Utils.combineParamsIntoRequest(emptyMap()).isEmpty())
    }

    /** "combineParamsIntoRequest" with valid maps. Returned string should be constructed as expected. */
    @Test
    fun combineParamsIntoRequest_validValues() {
        assertEquals("aaa=bbb", Utils.combineParamsIntoRequest(mapOf("aaa" to "bbb")))
        assertEquals("aaa=bbb&ccc=ddd", Utils.combineParamsIntoRequest(mapOf("aaa" to "bbb", "ccc" to "ddd")))
    }

    /** The value is eight base64 characters of random bytes followed by the millisecond timestamp it is given. */
    @Test
    fun safeRandomValFormat() {
        val value = Utils.safeRandomVal(1_700_000_000_123L)
        assertEquals(21, value.length)
        assertTrue(value.take(8).all { it.isLetterOrDigit() || it == '+' || it == '/' }, value)
        assertEquals("1700000000123", value.drop(8))
    }

    @Test
    fun safeRandomValDiffersBetweenCalls() {
        assertNotEquals(Utils.safeRandomVal(1_700_000_000_123L).take(8), Utils.safeRandomVal(1_700_000_000_123L).take(8))
    }
}

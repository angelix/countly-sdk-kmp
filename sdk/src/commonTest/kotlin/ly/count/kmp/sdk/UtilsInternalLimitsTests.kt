// Tests for UtilsInternalLimits: truncating keys, values and stack trace lines, limiting the number
// of segmentation entries and breadcrumbs, removing reserved keys and unsupported value types, and
// the health check log codes each of those records.
package ly.count.kmp.sdk

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import ly.count.kmp.sdk.internal.json.JSONArray
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class UtilsInternalLimitsTests {
    private val log = ModuleLog()

    /** A logger that keeps every line it is given, with its level. */
    private class RecordingLog {
        val lines = mutableListOf<Pair<ModuleLog.LogLevel, String>>()
        val log = ModuleLog().apply { SetListener { message, level -> lines += level to message } }
    }

    /** A map that, unlike the maps Kotlin creates, holds a null key, as a map from Java code can. */
    @Suppress("UNCHECKED_CAST")
    private fun javaMap(vararg entries: Pair<String?, Any?>): MutableMap<String, Any?> =
        mutableMapOf(*entries) as MutableMap<String, Any?>

    /**
     * "truncateKeyLength"
     * Test that the key (test) is truncated to the limit (2)
     * Expected result: "te"
     */
    @Test
    fun truncateKeyLength() {
        assertEquals("te", UtilsInternalLimits.truncateKeyLength("test", 2, log, "tag"))
    }

    /**
     * "truncateKeyLength"
     * Test that the key (empty) is not truncated
     * Expected result: empty string
     * Validate empty check log is called
     */
    @Test
    fun truncateKeyLength_empty() {
        val recording = RecordingLog()
        assertEquals("", UtilsInternalLimits.truncateKeyLength("", 4, recording.log, "tag"))
        assertEquals(
            listOf(ModuleLog.LogLevel.Debug to "tag: [UtilsSdkInternalLimits] truncateKeyLength, value is empty, returning"),
            recording.lines,
        )
    }

    /**
     * "truncateKeyLength"
     * Limit is 4
     * Test that the first key (test_test) is truncated
     * Expected result: "test"
     * Test that the second key (test) is not truncated
     * Expected result: "test"
     */
    @Test
    fun truncateKeyLength_multiple() {
        assertEquals("test", UtilsInternalLimits.truncateKeyLength("test_test", 4, log, "tag"))
        assertEquals("test", UtilsInternalLimits.truncateKeyLength("test", 4, log, "tag"))
    }

    /**
     * Truncation counts UTF-16 code units, as java.lang.String.substring does. 128, the default key
     * length, is even, so a key made of emoji keeps 64 whole ones.
     */
    @Test
    fun keepsUnicodeKeysWhenTruncating() {
        val key = "😀".repeat(150)
        assertEquals(300, key.length)
        assertEquals("😀".repeat(64), UtilsInternalLimits.truncateKeyLength(key, 128, log, "tag"))
    }

    @Test
    fun truncateKeyLength_warnsAndRecordsLogCode() {
        val recording = RecordingLog()
        UtilsInternalLimits.truncateKeyLength("test_test", 4, recording.log, "tag")
        assertEquals(
            listOf(
                ModuleLog.LogLevel.Warning to "tag: [UtilsSdkInternalLimits] truncateKeyLength, Value length exceeds limit of 4 characters. Truncating value to 4 characters. Truncated to test",
            ),
            recording.lines,
        )
        assertEquals(mapOf("w201" to 1), recording.log.pendingLogCodes())
    }

    @Test
    fun truncateKeyLength_recordsNothingWhenKeyFits() {
        UtilsInternalLimits.truncateKeyLength("test", 4, log, "tag")
        assertEquals(emptyMap<String, Int>(), log.pendingLogCodes())
    }

    /**
     * "truncateSegmentationKeys"
     * Limit is 5
     * Test that the first key (test_test) is truncated
     * Expected result: "test_", Expected value: "value1"
     * Test that the second key (test) is not truncated
     * Expected result: "test", Expected value: "value2"
     */
    @Test
    fun truncateSegmentationKeys() {
        val map = mutableMapOf("test_test" to "value1", "test" to "value2")
        UtilsInternalLimits.truncateSegmentationKeys(map, 5, log, "tag")
        assertEquals(mapOf("test_" to "value1", "test" to "value2"), map)
    }

    /** "truncateSegmentationKeys" with null map. Validate null check log is called. */
    @Test
    fun truncateSegmentationKeys_null() {
        val recording = RecordingLog()
        UtilsInternalLimits.truncateSegmentationKeys<String>(null, 5, recording.log, "tag")
        assertEquals(
            listOf(ModuleLog.LogLevel.Debug to "tag: [UtilsSdkInternalLimits] truncateMapKeys, map is null, returning"),
            recording.lines,
        )
    }

    /** "truncateSegmentationKeys" with empty map. Validate map is empty. */
    @Test
    fun truncateSegmentationKeys_empty() {
        val map = mutableMapOf<String, String>()
        UtilsInternalLimits.truncateSegmentationKeys(map, 5, log, "tag")
        assertEquals(0, map.size)
    }

    /**
     * "truncateSegmentationKeys" with same base keys
     * Limit is 4
     * Map has keys "test1", "test2", "test3", "test4", "test5"
     * Resulting map will have only one key, and it is "test"
     * Its value is the one of the last clashing key in the map's order
     */
    @Test
    fun truncateSegmentationKeys_inconsistentKeys() {
        val map = mutableMapOf(
            "test1" to "eventKey1",
            "test2" to "eventKey2",
            "test3" to "eventKey3",
            "test4" to "eventKey4",
            "test5" to "eventKey5",
        )
        UtilsInternalLimits.truncateSegmentationKeys(map, 4, log, "tag")
        assertEquals(mapOf("test" to "eventKey5"), map)
    }

    /** Make sure that nothing bad happens when providing empty segmentation. */
    @Test
    fun truncateSegmentationValues_empty() {
        val values = mutableMapOf<String, Any?>()
        UtilsInternalLimits.truncateSegmentationValues(values, 10, "someTag", log)
        assertTrue(values.isEmpty())
        assertEquals(emptyMap<String, Int>(), log.pendingLogCodes())
    }

    /** Make sure that nothing bad happens when providing segmentation with values under limit. */
    @Test
    fun truncateSegmentationValues_underLimit() {
        val values = mutableMapOf<String, Any?>("a1" to "1", "a2" to "2", "a3" to "3", "a4" to "4")
        UtilsInternalLimits.truncateSegmentationValues(values, 6, "someTag", log)
        assertEquals(mapOf<String, Any?>("a1" to "1", "a2" to "2", "a3" to "3", "a4" to "4"), values)
        assertEquals(emptyMap<String, Int>(), log.pendingLogCodes())
    }

    /** Values over the limit are dropped from the front of the map's order, recording w203 once. */
    @Test
    fun truncateSegmentationValues_aboveLimit() {
        val values = mutableMapOf<String, Any?>("a1" to "1", "a2" to "2", "a3" to "3", "a4" to "4")
        UtilsInternalLimits.truncateSegmentationValues(values, 2, "someTag", log)
        assertEquals(mapOf<String, Any?>("a3" to "3", "a4" to "4"), values)
        assertEquals(mapOf("w203" to 1), log.pendingLogCodes())
    }

    @Test
    fun removeReservedKeysFromSegmentation() {
        val values = mutableMapOf<String, Any?>()
        UtilsInternalLimits.removeReservedKeysFromSegmentation(values, arrayOf(), "", log)
        assertEquals(0, values.size)

        UtilsInternalLimits.removeReservedKeysFromSegmentation(values, arrayOf("a", "", null), "", log)
        assertEquals(0, values.size)

        values["b"] = 1
        assertEquals(1, values.size)
        UtilsInternalLimits.removeReservedKeysFromSegmentation(values, arrayOf("a", "a1", "", null), "", log)
        assertEquals(1, values.size)
        assertTrue(values.containsKey("b"))

        values["a"] = 2
        assertEquals(2, values.size)
        UtilsInternalLimits.removeReservedKeysFromSegmentation(values, arrayOf("a", "a1", "", null), "", log)
        assertEquals(1, values.size)
        assertTrue(values.containsKey("b"))

        values["a"] = 2
        values["c"] = 3
        assertEquals(3, values.size)
        UtilsInternalLimits.removeReservedKeysFromSegmentation(values, arrayOf("a", "a1", "", null), "", log)
        assertEquals(2, values.size)
        assertTrue(values.containsKey("b"))
        assertTrue(values.containsKey("c"))

        assertEquals(mapOf("w700" to 2), log.pendingLogCodes())
    }

    @Test
    fun removeUnsupportedDataTypes() {
        val intArray = intArrayOf(1, 2)
        val segm = mutableMapOf<String, Any?>(
            "aa" to "dd",
            "aa1" to "dda",
            "1" to 1234,
            "2" to 1234.55,
            "3" to true,
            "4" to 45.4f,
            "long" to 123L,
            "41" to Any(),
            "42" to intArray,
        )
        assertTrue(UtilsInternalLimits.removeUnsupportedDataTypes(segm, log))
        assertEquals(setOf("aa", "aa1", "1", "2", "3", "4", "long", "42"), segm.keys)
        assertSame(intArray, segm["42"])
        assertEquals(mapOf("w206" to 1), log.pendingLogCodes())
    }

    @Test
    fun removeUnsupportedDataTypes2() {
        val segm = javaMap("" to "dd", null to "dda", "aa" to null)
        assertEquals(3, segm.size)
        assertTrue(UtilsInternalLimits.removeUnsupportedDataTypes(segm, log))
        assertEquals(0, segm.size)
        // an empty or null key records w700, a null value w206
        assertEquals(mapOf("w700" to 2, "w206" to 1), log.pendingLogCodes())

        val aa1 = arrayOf("ff", "33")
        val segm2 = javaMap(
            null to null,
            "1" to "dd",
            "2" to 123,
            "" to null,
            "3" to 345.33,
            "4" to false,
            "aa1" to aa1,
        )
        assertEquals(7, segm2.size)
        assertTrue(UtilsInternalLimits.removeUnsupportedDataTypes(segm2, log))
        assertEquals(5, segm2.size)
        assertEquals("dd", segm2["1"])
        assertEquals(123, segm2["2"])
        assertEquals(345.33, segm2["3"])
        assertEquals(false, segm2["4"])
        assertSame(aa1, segm2["aa1"])
    }

    @Test
    fun removeUnsupportedDataTypes_arrays() {
        val aa1 = arrayOf("ff", "33")
        val aa2 = arrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val aa3 = arrayOf(1.1, 2.2, 3.3, 4.4, 5.5)
        val aa4 = arrayOf(true, false, true, false)
        val aa5 = arrayOf(1.1f, 2.2f, 3.3f, 4.4f, 5.5f)
        val aa6 = arrayOf(1L, 2L, 3L, 4L, 5L)
        val aa7 = arrayOf<Any>(1, 2, "ABC", true, 3.3, 4.4f, 5L, Any())
        val segmentation = mutableMapOf<String, Any?>(
            "aa1" to aa1, "aa2" to aa2, "aa3" to aa3, "aa4" to aa4, "aa5" to aa5, "aa6" to aa6, "aa7" to aa7,
        )
        assertEquals(7, segmentation.size)
        assertTrue(UtilsInternalLimits.removeUnsupportedDataTypes(segmentation, log))
        assertEquals(6, segmentation.size)
        assertSame(aa1, segmentation["aa1"])
        assertSame(aa2, segmentation["aa2"])
        assertSame(aa3, segmentation["aa3"])
        assertSame(aa4, segmentation["aa4"])
        assertSame(aa5, segmentation["aa5"])
        assertSame(aa6, segmentation["aa6"])
    }

    /** An array of supported values may hold nulls, which stay. */
    @Test
    fun removeUnsupportedDataTypes_arrayWithNulls() {
        val names = arrayOf("a", null)
        val segmentation = mutableMapOf<String, Any?>("names" to names)
        assertFalse(UtilsInternalLimits.removeUnsupportedDataTypes(segmentation, log))
        assertSame(names, segmentation["names"])
    }

    @Test
    fun removeUnsupportedDataTypes_lists() {
        val aa1 = listOf("ff", "33")
        val aa2 = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val aa3 = listOf(1.1, 2.2, 3.3, 4.4, 5.5)
        val aa4 = listOf(true, false, true, false)
        val aa5 = listOf(1.1f, 2.2f, 3.3f, 4.4f, 5.5f)
        val aa6 = listOf(1L, 2L, 3L, 4L, 5L)
        val aa7 = listOf<Any>(1, 2, "ABC", true, 3.3, 4.4f, 5L, Any())
        val aa8 = listOf(listOf(1, 2), listOf(3, 4), listOf(5, 6))
        val aa9 = listOf(listOf("a", "b"), listOf("c", "d"), listOf("e", "f"))
        val segmentation = mutableMapOf<String, Any?>(
            "aa1" to aa1, "aa2" to aa2, "aa3" to aa3, "aa4" to aa4, "aa5" to aa5,
            "aa6" to aa6, "aa7" to aa7, "aa8" to aa8, "aa9" to aa9,
        )
        assertEquals(9, segmentation.size)
        assertTrue(UtilsInternalLimits.removeUnsupportedDataTypes(segmentation, log))
        assertEquals(9, segmentation.size)
        assertEquals(aa1, segmentation["aa1"])
        assertEquals(aa2, segmentation["aa2"])
        assertEquals(aa3, segmentation["aa3"])
        assertEquals(aa4, segmentation["aa4"])
        assertEquals(aa5, segmentation["aa5"])
        assertEquals(aa6, segmentation["aa6"])
        assertEquals(listOf<Any>(1, 2, "ABC", true, 3.3, 4.4f, 5L), segmentation["aa7"])
        assertEquals(emptyList<Any>(), segmentation["aa8"])
        assertEquals(emptyList<Any>(), segmentation["aa9"])
        // one unsupported element in aa7 and three in each of aa8 and aa9
        assertEquals(mapOf("w206" to 7), log.pendingLogCodes())
    }

    @Test
    fun removeUnsupportedDataTypes_listsEmpty() {
        val aa1 = mutableListOf<String>()
        val aa2 = ArrayList<Int>()
        val segmentation = mutableMapOf<String, Any?>("aa1" to aa1, "aa2" to aa2)
        assertEquals(2, segmentation.size)
        assertFalse(UtilsInternalLimits.removeUnsupportedDataTypes(segmentation, log))
        assertEquals(2, segmentation.size)
        assertEquals(aa1, segmentation["aa1"])
        assertEquals(aa2, segmentation["aa2"])
    }

    /**
     * Empty arrays have no unsupported element, so every one stays. Kotlin/Native keeps no element
     * type for arrays at runtime, so an array is judged by its elements, and an empty Array<Any> stays
     * too.
     */
    @Test
    fun removeUnsupportedDataTypes_arraysEmpty() {
        val segmentation = mutableMapOf<String, Any?>(
            "aa1" to arrayOf<String>(),
            "aa2" to intArrayOf(),
            "aa3" to doubleArrayOf(),
            "aa4" to floatArrayOf(),
            "aa5" to longArrayOf(),
            "aa6" to booleanArrayOf(),
            "aa7" to arrayOf<Any>(),
            "aa8" to arrayOf<Int>(),
            "aa9" to arrayOf<Double>(),
            "aa10" to arrayOf<Float>(),
            "aa11" to arrayOf<Long>(),
            "aa12" to arrayOf<Boolean>(),
        )
        val before = segmentation.toMap()
        assertEquals(12, segmentation.size)
        assertFalse(UtilsInternalLimits.removeUnsupportedDataTypes(segmentation, log))
        assertEquals(12, segmentation.size)
        for ((key, value) in before) {
            assertSame(value, segmentation[key], key)
        }
    }

    /** Arrays of element types the SDK does not send are removed. */
    @Test
    fun removeUnsupportedDataTypes_unsupportedPrimitiveArrays() {
        val segmentation = mutableMapOf<String, Any?>(
            "shorts" to shortArrayOf(1),
            "bytes" to byteArrayOf(1),
            "chars" to charArrayOf('a'),
            "ints" to intArrayOf(1),
        )
        assertTrue(UtilsInternalLimits.removeUnsupportedDataTypes(segmentation, log))
        assertEquals(setOf("ints"), segmentation.keys)
    }

    @Test
    fun removeUnsupportedDataTypes_jsonArray() {
        val empty = JSONArray()
        val arrInt = JSONArray(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10))
        val arrStr = JSONArray(listOf("ff", "33"))
        val arrDouble = JSONArray(listOf(1.1, 2.2, 3.3, 4.4, 5.5))
        val arrBool = JSONArray(listOf(true, false, true, false))
        val arrFloat = JSONArray(listOf(1.1f, 2.2f, 3.3f, 4.4f, 5.5f))
        val arrLong = JSONArray(listOf(1L, 2L, 3L, 4L, 5L))
        val arrObj = JSONArray(listOf<Any>(1, 2, "ABC", true, 3.3, 4.4f, 5L))
        val arrObjUltra = JSONArray(listOf(HashMap<String, Any>(), ArrayList<Any>(), empty))
        val segmentation = mutableMapOf<String, Any?>(
            "empty" to empty, "arrInt" to arrInt, "arrStr" to arrStr, "arrDouble" to arrDouble,
            "arrBool" to arrBool, "arrFloat" to arrFloat, "arrLong" to arrLong, "arrObj" to arrObj,
            "arrObjUltra" to arrObjUltra,
        )
        assertEquals(9, segmentation.size)
        assertTrue(UtilsInternalLimits.removeUnsupportedDataTypes(segmentation, log))
        assertEquals(9, segmentation.size)
        assertEquals(empty, segmentation["empty"])
        assertEquals(arrInt, segmentation["arrInt"])
        assertEquals(arrStr, segmentation["arrStr"])
        assertEquals(arrDouble, segmentation["arrDouble"])
        assertEquals(arrBool, segmentation["arrBool"])
        assertEquals(arrFloat, segmentation["arrFloat"])
        assertEquals(arrLong, segmentation["arrLong"])
        assertEquals(arrObj, segmentation["arrObj"])
        assertEquals(JSONArray(), segmentation["arrObjUltra"])
    }

    @Test
    fun isSupportedDataType() {
        assertTrue(UtilsInternalLimits.isSupportedDataType("string"))
        assertTrue(UtilsInternalLimits.isSupportedDataType(123))
        assertTrue(UtilsInternalLimits.isSupportedDataType(123.33))
        assertTrue(UtilsInternalLimits.isSupportedDataType(123.33f))
        assertTrue(UtilsInternalLimits.isSupportedDataType(true))
        assertTrue(UtilsInternalLimits.isSupportedDataType(false))
        assertTrue(UtilsInternalLimits.isSupportedDataType(123L))
        assertFalse(UtilsInternalLimits.isSupportedDataType(Any()))
        assertTrue(UtilsInternalLimits.isSupportedDataType(intArrayOf(1, 2)))
        assertFalse(UtilsInternalLimits.isSupportedDataType(null))
        assertFalse(UtilsInternalLimits.isSupportedDataType(1.toShort()))
        assertFalse(UtilsInternalLimits.isSupportedDataType(mapOf("a" to 1)))
    }

    /** JSON holds no NaN or infinite number: a value is unsupported when it is one, or a list or array holds one. */
    @Test
    fun isSupportedDataType_nonFiniteNumbers() {
        val unsupported = listOf<Any>(
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY,
            Float.NaN,
            Float.POSITIVE_INFINITY,
            arrayOf(1.0, Double.NaN),
            doubleArrayOf(1.0, Double.POSITIVE_INFINITY),
            floatArrayOf(Float.NEGATIVE_INFINITY),
            listOf(1.5, Double.NaN),
        )
        for (value in unsupported) {
            assertFalse(UtilsInternalLimits.isSupportedDataType(value), "$value")
        }
        assertTrue(UtilsInternalLimits.isSupportedDataType(doubleArrayOf(-0.0, Double.MAX_VALUE)))
        assertTrue(UtilsInternalLimits.isSupportedDataType(floatArrayOf(Float.MIN_VALUE)))
        assertTrue(UtilsInternalLimits.isSupportedDataType(listOf(1.5, 2)))
    }

    /** A kotlinx JsonArray, as remote config values hold arrays, stays a JSON array, without its unsupported elements. */
    @Test
    fun removeUnsupportedDataTypes_kotlinxJsonArray() {
        val segm = mutableMapOf<String, Any?>("array" to Json.parseToJsonElement("""[1, "a", {"k": "v"}]""").jsonArray)

        assertTrue(UtilsInternalLimits.removeUnsupportedDataTypes(segm, log))
        assertEquals(mapOf<String, Any?>("array" to JSONArray(listOf(1, "a"))), segm)
        assertEquals(mapOf("w206" to 1), log.pendingLogCodes())
    }

    /** A NaN or infinite number, or a list holding one, is removed from the segmentation, which keeps its other values. */
    @Test
    fun removeUnsupportedDataTypes_nonFiniteNumbers() {
        val segm = mutableMapOf<String, Any?>("a" to 1, "nan" to Double.NaN, "list" to listOf(1.5, Float.POSITIVE_INFINITY))

        assertTrue(UtilsInternalLimits.removeUnsupportedDataTypes(segm, log))
        assertEquals(mapOf<String, Any?>("a" to 1), segm)
        assertEquals(mapOf("w206" to 2), log.pendingLogCodes())
    }

    @Test
    fun truncateValueSize() {
        assertEquals("te", UtilsInternalLimits.truncateValueSize("test", 2, log, "tag"))
        assertEquals(mapOf("w202" to 1), log.pendingLogCodes())
    }

    @Test
    fun truncateValueSize_empty() {
        val recording = RecordingLog()
        assertEquals("", UtilsInternalLimits.truncateValueSize("", 4, recording.log, "tag"))
        assertEquals(
            listOf(ModuleLog.LogLevel.Debug to "tag: [UtilsSdkInternalLimits] truncateValueSize, value is empty, returning"),
            recording.lines,
        )
    }

    @Test
    fun truncateValueSize_multiple() {
        assertEquals("test", UtilsInternalLimits.truncateValueSize("test_test", 4, log, "tag"))
        assertEquals("test", UtilsInternalLimits.truncateValueSize("test", 4, log, "tag"))
    }

    /**
     * Keys and values are truncated and unsupported values removed; then entries over the count limit
     * are dropped from the front of the map's order, where entries whose key was truncated now come
     * last.
     */
    @Test
    fun applySdkInternalLimitsToSegmentation() {
        val segmentation = mutableMapOf<String, Any?>(
            "test_test" to "value1",
            "test" to "value2",
            "hobbit" to 456789,
            "map_to" to 45.678f,
            "map_too" to mapOf("a" to 1),
            "abcdefg" to "12345",
        )
        val limitsConfig = ConfigSdkInternalLimits()
            .setMaxKeyLength(5)
            .setMaxValueSize(2)
            .setMaxSegmentationValues(3)

        UtilsInternalLimits.applySdkInternalLimitsToSegmentation(segmentation, limitsConfig, log, "tag")

        assertEquals(mapOf<String, Any?>("hobbi" to 456789, "map_t" to 45.678f, "abcde" to "12"), segmentation)
        // five keys and three values truncated, one unsupported value, one count overflow
        assertEquals(mapOf("w201" to 5, "w202" to 3, "w206" to 1, "w203" to 1), log.pendingLogCodes())
    }

    @Test
    fun applySdkInternalLimitsToSegmentation_removeUnsupportedDataTypes() {
        val aa1 = intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val aa2 = listOf("ff", "33")
        val segmentation = mutableMapOf<String, Any?>("test_test" to aa1, "test" to aa2, "map_too" to mapOf("a" to 1))
        val limitsConfig = ConfigSdkInternalLimits()
            .setMaxKeyLength(10)
            .setMaxValueSize(10)
            .setMaxSegmentationValues(10)

        UtilsInternalLimits.applySdkInternalLimitsToSegmentation(segmentation, limitsConfig, log, "tag")

        assertEquals(2, segmentation.size)
        assertSame(aa1, segmentation["test_test"])
        assertEquals(aa2, segmentation["test"])
    }

    @Test
    fun applySdkInternalLimitsToSegmentation_clipSegmentationValues() {
        val list = mutableListOf<String>()
        val segmentation = mutableMapOf<String, Any?>("test_test" to "value1", "test" to list, "map_too" to mapOf("a" to 1))
        val limitsConfig = ConfigSdkInternalLimits()
            .setMaxKeyLength(20)
            .setMaxValueSize(1)
            .setMaxSegmentationValues(10)

        UtilsInternalLimits.applySdkInternalLimitsToSegmentation(segmentation, limitsConfig, log, "tag")

        assertEquals(2, segmentation.size)
        assertEquals("v", segmentation["test_test"])
        assertEquals(list, segmentation["test"])
    }

    @Test
    fun applySdkInternalLimitsToSegmentation_empty() {
        val segmentation = mutableMapOf<String, Any?>()
        val limitsConfig = ConfigSdkInternalLimits()
            .setMaxKeyLength(5)
            .setMaxValueSize(2)
            .setMaxSegmentationValues(3)

        UtilsInternalLimits.applySdkInternalLimitsToSegmentation(segmentation, limitsConfig, log, "tag")

        assertEquals(0, segmentation.size)
    }

    @Test
    fun applySdkInternalLimitsToBreadcrumbs_valueSize() {
        val limitsConfig = ConfigSdkInternalLimits()
        limitsConfig.setMaxBreadcrumbCount(3).setMaxValueSize(2)
        val breadcrumbs = mutableListOf("test_test", "test", "hobbit")

        UtilsInternalLimits.applyInternalLimitsToBreadcrumbs(breadcrumbs, limitsConfig, log, "tag")

        assertEquals(listOf("te", "te", "ho"), breadcrumbs)
    }

    @Test
    fun applySdkInternalLimitsToBreadcrumb_breadcrumbCount() {
        val limitsConfig = ConfigSdkInternalLimits()
        limitsConfig.setMaxBreadcrumbCount(3).setMaxValueSize(2)
        val breadcrumbs = mutableListOf("mikasa", "eren", "jinwoo", "sung", "sasuke", "itachi", "madara", "jiraiya")

        UtilsInternalLimits.applyInternalLimitsToBreadcrumbs(breadcrumbs, limitsConfig, log, "tag")

        assertEquals(listOf("it", "ma", "ji"), breadcrumbs)
    }

    /**
     * "applySdkInternalLimitsToSegmentation" with key length limit and value size of 2
     * Validate that clipped values clash with the same keys and override each other:
     * the "bb" key gets the value of the last clashing key in the map's order, "bbe"
     */
    @Test
    fun applySdkInternalLimitsToSegmentation_clashingKeys() {
        val limitsConfig = ConfigSdkInternalLimits()
        limitsConfig.setMaxValueSize(2).setMaxKeyLength(2).setMaxSegmentationValues(10)
        val segmentation = mutableMapOf<String, Any?>("a" to 1, "bbb" to "bbb", "bbc" to "ccc", "bbd" to "ddd", "bbe" to "eee")

        UtilsInternalLimits.applySdkInternalLimitsToSegmentation(segmentation, limitsConfig, log, "tag")

        assertEquals(mapOf<String, Any?>("a" to 1, "bb" to "ee"), segmentation)
    }

    @Test
    fun applyInternalLimitsToStackTraces() {
        val stackTrace = "java.lang.Exception: test\n" +
            "at ly.count.android.sdk.UtilsInternalLimitsTests.applyInternalLimitsToStackTraces(UtilsInternalLimitsTests.java:1)\n" +
            "at ly.count.android.sdk.UtilsInternalLimitsTests.applyInternalLimitsToStackTraces(UtilsInternalLimitsTests.java:2)\n" +
            "at ly.count.android.sdk.UtilsInternalLimitsTests.applyInternalLimitsToStackTraces(UtilsInternalLimitsTests.java:3)\n"

        val truncatedStackTrace = UtilsInternalLimits.applyInternalLimitsToStackTraces(stackTrace, 2, "tag", log)

        assertEquals("ja\nat\nat\nat", truncatedStackTrace)
        // one code for the whole stack trace, none per line
        assertEquals(mapOf("w205" to 1), log.pendingLogCodes())
    }

    /** A stack trace with lines cut logs one warning for the whole trace, not one per line. */
    @Test
    fun applyInternalLimitsToStackTraces_warnsOncePerTrace() {
        val recording = RecordingLog()

        UtilsInternalLimits.applyInternalLimitsToStackTraces("first line\nsecond line\nthird line", 2, "tag", recording.log)

        assertEquals(1, recording.lines.count { it.first == ModuleLog.LogLevel.Warning })
    }

    @Test
    fun applyInternalLimitsToStackTraces_empty() {
        assertTrue(UtilsInternalLimits.applyInternalLimitsToStackTraces("", 2, "tag", log).isEmpty())
        assertEquals(emptyMap<String, Int>(), log.pendingLogCodes())
    }

    /** Lines that fit are kept whole, and empty lines inside the trace are kept. */
    @Test
    fun applyInternalLimitsToStackTraces_keepsShortAndEmptyLines() {
        assertEquals("ab\n\ncd", UtilsInternalLimits.applyInternalLimitsToStackTraces("ab\n\ncd", 2, "tag", log))
        assertNull(log.pendingLogCodes()["w205"])
    }

    @Test
    fun breadcrumbsUnderTheLimitsStayAsTheyAre() {
        val limitsConfig = ConfigSdkInternalLimits().setMaxBreadcrumbCount(3).setMaxValueSize(10)
        val breadcrumbs = mutableListOf("one", "two")
        UtilsInternalLimits.applyInternalLimitsToBreadcrumbs(breadcrumbs, limitsConfig, log, "tag")
        assertContentEquals(listOf("one", "two"), breadcrumbs)
    }
}

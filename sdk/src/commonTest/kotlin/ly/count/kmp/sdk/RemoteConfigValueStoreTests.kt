// Tests for the stored remote config values: reading them from and writing them to their stored text, merging
// downloaded values in, marking them as cached or clearing them, and the values the getters hand out. Ported from
// the Countly Android SDK's RemoteConfigValueStoreTests; its helpers for writing stored entries are shared with the
// module's tests.
package ly.count.kmp.sdk

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import ly.count.kmp.sdk.internal.RemoteConfigHelper
import ly.count.kmp.sdk.internal.RemoteConfigValueStore
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemoteConfigValueStoreTests {
    /** Basic serialization / deserialization test */
    @Test
    fun rcvsSerializeDeserialize() {
        val remoteConfigValueStore = RemoteConfigValueStore.dataFromString(null, false, ModuleLog())

        remoteConfigValueStore.values.put("fd", 12)
        remoteConfigValueStore.values.put("2fd", 142)
        remoteConfigValueStore.values.put("f3d", 123)

        val restored = RemoteConfigValueStore.dataFromString(remoteConfigValueStore.dataToString(), false, ModuleLog())
        assertEquals(listOf("fd", "2fd", "f3d"), restored.values.keys().asSequence().toList())
        assertEquals(142, restored.values.get("2fd"))
    }

    /** Validating regressive cases for "dataFromString" */
    @Test
    fun rcvsDataFromStringNullEmpty() {
        val rcvs1 = RemoteConfigValueStore.dataFromString(null, false, ModuleLog())
        assertNotNull(rcvs1)
        assertNotNull(rcvs1.values)
        assertEquals(0, rcvs1.values.length())

        val rcvs2 = RemoteConfigValueStore.dataFromString("", false, ModuleLog())
        assertNotNull(rcvs2)
        assertNotNull(rcvs2.values)
        assertEquals(0, rcvs2.values.length())
    }

    /** Stored text that is not JSON gives an empty store, and the instance's log says it could not be read. */
    @Test
    fun rcvsDataFromStringInvalid_isEmpty() {
        val log = ModuleLog()
        val recorder = LogRecorder()
        log.SetListener(recorder)

        val rcvs = RemoteConfigValueStore.dataFromString("{not json", false, log)

        assertEquals(0, rcvs.values.length())
        val errors = recorder.messages(ModuleLog.LogLevel.Error)
        assertTrue(errors.any { it.startsWith("[RemoteConfigValueStore] Couldn't decode RemoteConfigValueStore successfully") }, "$errors")
    }

    /** A simple "dataFromString" test case */
    @Test
    fun rcvsDataFromStringSamples_1() {
        val rcArr = arrayOf(rcEStr("a", 123, false), rcEStr("b", "fg", false))
        val rcvs = RemoteConfigValueStore.dataFromString(rcArrIntoJSON(rcArr), true, ModuleLog())
        assertNotNull(rcvs)
        assertNotNull(rcvs.values)
        assertEquals(2, rcvs.values.length())

        assertEquals(123, rcvs.getValue("a").value)
        assertEquals("fg", rcvs.getValue("b").value)
        assertFalse(rcvs.getValue("a").isCurrentUsersData)
        assertFalse(rcvs.getValue("b").isCurrentUsersData)
    }

    /**
     * A more complicated "dataFromString" test case
     * It also validates serialization and getAllValues call
     */
    @Test
    fun rcvsDataFromStringSamples_2() {
        val jArrI = JSONArray("[3,\"44\",5.1,7.7]")
        val jObjI = JSONObject("{\"q\":6,\"w\":\"op\"}")

        val rcArr = arrayOf(rcEStr("321", 123, false), rcEStr("😀", "😁"), rcEStr("c", jArrI), rcEStr("d", 6.5), rcEStr("e", jObjI))
        val rcvs = RemoteConfigValueStore.dataFromString(rcArrIntoJSON(rcArr), true, ModuleLog())
        assertNotNull(rcvs)
        assertNotNull(rcvs.values)

        //validate values while using "get"
        assertEquals(5, rcvs.values.length())

        assertEquals(123, rcvs.getValue("321").value)
        assertEquals("😁", rcvs.getValue("😀").value)
        assertEquals(6.5, rcvs.getValue("d").value)

        assertArrayValue(rcvs.getValue("c").value)
        assertObjectValue(rcvs.getValue("e").value)

        //validate that all of the values are the same when returned with getAllValues
        val allVals = rcvs.getAllValues()

        assertEquals(5, allVals.size)

        assertEquals(123, allVals.getValue("321").value)
        assertEquals("😁", allVals.getValue("😀").value)
        assertEquals(6.5, allVals.getValue("d").value)

        assertArrayValue(allVals.getValue("c").value)
        assertObjectValue(allVals.getValue("e").value)
    }

    private fun assertArrayValue(value: Any?) {
        val jArr = value as JsonArray
        assertEquals(4, jArr.size)
        assertEquals(3, jArr[0].jsonPrimitive.int)
        assertEquals("44", jArr[1].jsonPrimitive.content)
        assertEquals(5.1, jArr[2].jsonPrimitive.double, 0.000_001)
        assertEquals(7.7, jArr[3].jsonPrimitive.double)
    }

    private fun assertObjectValue(value: Any?) {
        val jObj = value as JsonObject
        assertEquals(2, jObj.size)
        assertEquals(6, jObj.getValue("q").jsonPrimitive.int)
        assertEquals("op", jObj.getValue("w").jsonPrimitive.content)
    }

    @Test
    fun dataFromString_CurrentStructure() {
        val rcArr = arrayOf(rcEStr("a", 123), rcEStr("b", "ccx", false))
        val rcvs = RemoteConfigValueStore.dataFromString(rcArrIntoJSON(rcArr), false, ModuleLog())

        assertEquals(123, rcvs.getValue("a").value)
        assertTrue(rcvs.getValue("a").isCurrentUsersData)

        assertEquals("ccx", rcvs.getValue("b").value)
        assertFalse(rcvs.getValue("b").isCurrentUsersData)
    }

    /** A key with no stored value reads as a null value of the current user. */
    @Test
    fun getValue_missingKey_isNullOfTheCurrentUser() {
        val rcvs = RemoteConfigValueStore.dataFromString(rcArrIntoJSON(arrayOf(rcEStr("a", 123, false))), true, ModuleLog())

        val value = rcvs.getValue("b")

        assertNull(value.value)
        assertTrue(value.isCurrentUsersData)
    }

    /** A value the server sent as JSON null reads as [JsonNull], as the stored JSON holds it. */
    @Test
    fun getValue_jsonNull_isJsonNull() {
        val rcvs = RemoteConfigValueStore.dataFromString(null, false, ModuleLog())
        rcvs.mergeValues(RemoteConfigHelper.DownloadedValuesIntoMap(JSONObject("{\"a\":null}"), ModuleLog()), false)

        assertEquals(JsonNull, rcvs.getValue("a").value)
        assertEquals(JsonNull, rcvs.getAllValues().getValue("a").value)
        assertEquals("{\"a\":{\"v\":null,\"c\":1}}", rcvs.dataToString())
    }

    /** Simple test for value merging */
    @Test
    fun rcvsMergeValues_1() {
        val rcArr = arrayOf(rcEStr("a", 123), rcEStr("b", "fg"))
        val rcvs = RemoteConfigValueStore.dataFromString(rcArrIntoJSON(rcArr), false, ModuleLog())
        val obj = JSONObject("{\"b\": 123.3,\"c\": \"uio\"}")

        val newRC = RemoteConfigHelper.DownloadedValuesIntoMap(obj, ModuleLog())
        rcvs.mergeValues(newRC, false)

        assertEquals(3, rcvs.values.length())

        assertEquals(123, rcvs.getValue("a").value)
        assertEquals(123.3, rcvs.getValue("b").value)
        assertEquals("uio", rcvs.getValue("c").value)
    }

    /** A full update replaces the stored values with the downloaded ones, which belong to the current user. */
    @Test
    fun rcvsMergeValues_fullUpdate_replacesTheValues() {
        val rcvs = RemoteConfigValueStore.dataFromString(rcArrIntoJSON(arrayOf(rcEStr("a", 123, false), rcEStr("b", "fg", false))), true, ModuleLog())

        rcvs.mergeValues(RemoteConfigHelper.DownloadedValuesIntoMap(JSONObject("{\"b\":{\"x\":[1]}}"), ModuleLog()), true)

        assertEquals(listOf("b"), rcvs.getAllValues().keys.toList())
        assertEquals("{\"x\":[1]}", rcvs.getValue("b").value.toString())
        assertTrue(rcvs.getValue("b").isCurrentUsersData)
        assertEquals("{\"b\":{\"v\":{\"x\":[1]},\"c\":1}}", rcvs.dataToString())
    }

    /** With caching, a cache clear keeps the values and marks them as another user's. */
    @Test
    fun cacheClearValues_withCaching_marksTheValuesCached() {
        val rcvs = RemoteConfigValueStore.dataFromString(rcArrIntoJSON(arrayOf(rcEStr("a", 123), rcEStr("b", "fg"))), true, ModuleLog())

        rcvs.cacheClearValues()

        assertEquals(2, rcvs.getAllValues().size)
        assertEquals(123, rcvs.getValue("a").value)
        assertFalse(rcvs.getValue("a").isCurrentUsersData)
        assertFalse(rcvs.getValue("b").isCurrentUsersData)
    }

    /** Without caching, a cache clear removes the values. */
    @Test
    fun cacheClearValues_withoutCaching_clearsTheValues() {
        val rcvs = RemoteConfigValueStore.dataFromString(rcArrIntoJSON(arrayOf(rcEStr("a", 123), rcEStr("b", "fg"))), false, ModuleLog())

        rcvs.cacheClearValues()

        assertEquals(0, rcvs.values.length())
        assertEquals("{}", rcvs.dataToString())
    }

    /** A stored entry that is not an entry object is left as it is by a cache clear, with a warning, and skipped by the getters. */
    @Test
    fun cacheClearValues_entryThatIsNotAnObject_isLeftAndSkipped() {
        val log = ModuleLog()
        val recorder = LogRecorder()
        log.SetListener(recorder)
        val rcvs = RemoteConfigValueStore.dataFromString("{\"bad\":5," + rcEStr("a", 123) + "}", true, log)

        rcvs.cacheClearValues()

        assertEquals(5, rcvs.values.get("bad"))
        assertFalse(rcvs.getValue("a").isCurrentUsersData)
        assertEquals(listOf("a"), rcvs.getAllValues().keys.toList())
        assertTrue(recorder.has(ModuleLog.LogLevel.Warning, "[RemoteConfigValueStore] cacheClearValues, stored entry was not a JSON object, key:[bad] value:[5]"), "${recorder.lines}")
    }

    companion object {
        /** Create a remote config entry string */
        fun rcEStr(key: String, value: Any, isCurrentUser: Boolean = true): String {
            val ret = StringBuilder()
            ret.append("\"").append(key).append("\":{\"")
            ret.append(RemoteConfigValueStore.keyValue)
            ret.append("\":")

            if (value is String) {
                ret.append("\"")
                ret.append(value)
                ret.append("\"")
            } else {
                ret.append(value)
            }

            ret.append(",\"")
            ret.append(RemoteConfigValueStore.keyCacheFlag)
            ret.append("\":")

            ret.append(if (isCurrentUser) RemoteConfigValueStore.cacheValFresh else RemoteConfigValueStore.cacheValCached)

            ret.append("}")

            return ret.toString()
        }

        fun rcArrIntoJSON(arr: Array<String>): String = arr.joinToString(separator = ",", prefix = "{", postfix = "}")
    }
}

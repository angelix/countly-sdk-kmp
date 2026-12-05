// Tests for events: their default values, equality and hash code, and reading and writing their JSON
// form. Ported from the Countly Android SDK's EventTests.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EventTests {
    /**
     * By default all values should be either 'null' or
     * have their default value in case of value types
     */
    @Test
    fun basicConstructorDefaultValues() {
        val event = Event()
        assertNull(event.key)
        assertNull(event.segmentation)
        assertNull(event.id)
        assertNull(event.cvid)
        assertNull(event.peid)
        assertNull(event.pvid)
        assertEquals(0, event.count)
        assertEquals(0.0, event.sum, 0.000_000_1)
        assertEquals(0.0, event.dur, 0.000_000_1)
        assertEquals(0L, event.timestamp)
        assertEquals(0, event.hour)
        assertEquals(0, event.dow)
    }

    /**
     * All values except the key, timestamp, hour, dow should have their default and null values
     */
    @Test
    fun KeyConstructorDefaultValues() {
        val event = Event("abc", 123L, 5, 7)
        assertEquals("abc", event.key)
        assertNull(event.segmentation)
        assertNull(event.id)
        assertNull(event.cvid)
        assertNull(event.peid)
        assertNull(event.pvid)
        assertEquals(0, event.count)
        assertEquals(0.0, event.sum, 0.000_000_1)
        assertEquals(0.0, event.dur, 0.000_000_1)
        assertEquals(123L, event.timestamp)
        assertEquals(5, event.hour)
        assertEquals(7, event.dow)
    }

    private fun TestEventComparer(event1: Event, event2: Event, interpretedAsEqual: Boolean) {
        if (interpretedAsEqual) {
            assertEquals(event1, event2)
            assertEquals(event2, event1)
            assertEquals(event1.hashCode(), event2.hashCode())
        } else {
            assertNotEquals(event1, event2)
            assertNotEquals(event2, event1)
            assertTrue(event1.hashCode() != event2.hashCode())
        }
    }

    /**
     * Validate how setting different fields would affect equality and hash code
     */
    @Test
    fun equalsAndHashCodeValidation() {
        val event1 = Event()
        val event2 = Event()
        assertNotEquals<Any?>(null, event1)
        assertNotEquals<Any>(event1, Any())
        TestEventComparer(event1, event2, true)

        event1.key = "eventKey"
        TestEventComparer(event1, event2, false)
        event2.key = "eventKey"
        TestEventComparer(event1, event2, true)

        event1.timestamp = 1234
        TestEventComparer(event1, event2, false)
        event2.timestamp = 1234
        TestEventComparer(event1, event2, true)

        event1.segmentation = HashMap()
        TestEventComparer(event1, event2, false)
        event2.segmentation = HashMap()
        TestEventComparer(event1, event2, true)

        event1.segmentation!!["segkey"] = "segvalue"
        TestEventComparer(event1, event2, false)
        event2.segmentation!!["segkey"] = "segvalue"
        TestEventComparer(event1, event2, true)

        event1.sum = 3.2
        event2.count = 42
        TestEventComparer(event1, event2, true) //todo it's unclear why both should be treated as equal

        event1.cvid = "cvid"
        TestEventComparer(event1, event2, false)
        event2.cvid = "cvid"
        TestEventComparer(event1, event2, true)

        event1.peid = "peid"
        TestEventComparer(event1, event2, false)
        event2.peid = "peid"
        TestEventComparer(event1, event2, true)

        event1.pvid = "pvid"
        TestEventComparer(event1, event2, false)
        event2.pvid = "pvid"
        TestEventComparer(event1, event2, true)

        event1.id = "id"
        TestEventComparer(event1, event2, false)
        event2.id = "id"
        TestEventComparer(event1, event2, true)
    }

    /**
     * We perform some validation
     * We return parsed object for additional checks afterwards
     */
    private fun fromJSON_CompareExpectedToParsed(jsonObj: JSONObject, expectedEvent: Event) {
        //validate events as they are parsed
        val parsedEvent = Event.fromJSON(jsonObj, ModuleLog())!!

        if (!jsonObj.isNull(Event.KEY_KEY)) {
            assertEquals(expectedEvent.key, parsedEvent.key)
        }
        if (!jsonObj.isNull(Event.TIMESTAMP_KEY)) {
            assertEquals(expectedEvent.timestamp, parsedEvent.timestamp)
        }
        if (!jsonObj.isNull(Event.DAY_OF_WEEK_KEY)) {
            assertEquals(expectedEvent.dow, parsedEvent.dow)
        }
        if (!jsonObj.isNull(Event.HOUR_KEY)) {
            assertEquals(expectedEvent.hour, parsedEvent.hour)
        }
        if (!jsonObj.isNull(Event.DUR_KEY)) {
            assertEquals(expectedEvent.dur, parsedEvent.dur, 0.000_001)
        }
        if (!jsonObj.isNull(Event.COUNT_KEY)) {
            assertEquals(expectedEvent.count, parsedEvent.count)
        }
        if (!jsonObj.isNull(Event.SUM_KEY)) {
            assertEquals(expectedEvent.sum, parsedEvent.sum, 0.000_001)
        }
        if (!jsonObj.isNull(Event.ID_KEY)) {
            assertEquals(expectedEvent.id, parsedEvent.id)
        }
        if (!jsonObj.isNull(Event.PV_ID_KEY)) {
            assertEquals(expectedEvent.pvid, parsedEvent.pvid)
        }
        if (!jsonObj.isNull(Event.CV_ID_KEY)) {
            assertEquals(expectedEvent.cvid, parsedEvent.cvid)
        }
        if (!jsonObj.isNull(Event.PE_ID_KEY)) {
            assertEquals(expectedEvent.peid, parsedEvent.peid)
        }
        if (!jsonObj.isNull(Event.SEGMENTATION_KEY)) {
            assertEquals(expectedEvent.segmentation, parsedEvent.segmentation)
        }

        //finally compare to the given expected event
        assertEquals(expectedEvent, parsedEvent)
        assertEquals(expectedEvent.count, parsedEvent.count)
        assertEquals(expectedEvent.sum, parsedEvent.sum, 0.000_000_1)
    }

    /**
     * Values not provided are not set
     */
    private fun CreateEvent(eventKey: String): Event = Event().apply { key = eventKey }

    /**
     * @param segmentation - it is "Any?" so to support null
     */
    private fun CreateEventJsonObj(key: String, segmentation: Any?): JSONObject {
        val jsonObj = JSONObject()
        jsonObj.put(Event.KEY_KEY, key)
        if (segmentation != null) {
            jsonObj.put(Event.SEGMENTATION_KEY, segmentation)
        }
        return jsonObj
    }

    /**
     * Validating the 'fromJSON' call
     * Testing how parsing works with a empty json object
     * Since the event does not have a key, it should be parsed to 'null'
     */
    @Test
    fun fromJSON_noKeyCausesJSONException() {
        val jsonObj = JSONObject()
        assertNull(Event.fromJSON(jsonObj, ModuleLog()))
    }

    /**
     * Validating the 'fromJSON' call
     * JSONObject does have a key set
     * But since the event does not have a valid (it's null) key, it should be parsed to 'null'
     */
    @Test
    fun fromJSON_KeyNull() {
        val jsonObj = JSONObject()
        jsonObj.put(Event.KEY_KEY, JSONObject.NULL)
        assertNull(Event.fromJSON(jsonObj, ModuleLog()))
    }

    /**
     * Validating the 'fromJSON' call
     * JSONObject does have a key set
     * Since the event does not have a valid (it's empty string) key, it should be parsed to 'null'
     */
    @Test
    fun fromJSON_KeyEmpty() {
        val jsonObj = CreateEventJsonObj("", null)
        assertNull(Event.fromJSON(jsonObj, ModuleLog()))
    }

    /**
     * Validating the 'fromJSON' call
     * Basic event with only a key set
     * JSON obj with only key set
     * Both should be equal after parsing the JSON
     */
    @Test
    fun fromJSON_KeyOnly() {
        val expected = CreateEvent("eventKey")
        val jsonObj = CreateEventJsonObj(expected.key!!, null)
        fromJSON_CompareExpectedToParsed(jsonObj, expected)
    }

    /**
     * Validating the 'fromJSON' call
     * If JSON has other values set to 'null' and only the event key is set
     * then that should behave the same as only the event key is set
     */
    @Test
    fun fromJSON_KeyOnlyAllOtherNull() {
        val expected = CreateEvent("eventKey")
        val jsonObj = CreateEventJsonObj(expected.key!!, JSONObject.NULL)
        jsonObj.put(Event.TIMESTAMP_KEY, JSONObject.NULL)
        jsonObj.put(Event.DAY_OF_WEEK_KEY, JSONObject.NULL)
        jsonObj.put(Event.HOUR_KEY, JSONObject.NULL)
        jsonObj.put(Event.DUR_KEY, JSONObject.NULL)
        jsonObj.put(Event.COUNT_KEY, JSONObject.NULL)
        jsonObj.put(Event.SUM_KEY, JSONObject.NULL)
        jsonObj.put(Event.ID_KEY, JSONObject.NULL)
        jsonObj.put(Event.PV_ID_KEY, JSONObject.NULL)
        jsonObj.put(Event.CV_ID_KEY, JSONObject.NULL)
        fromJSON_CompareExpectedToParsed(jsonObj, expected)
    }

    /**
     * Validating the 'fromJSON' call
     * Checking if all fields except segmentation are parsing correctly
     */
    @Test
    fun fromJSON_AllFieldsExceptnoSegmentation() {
        val expected = Event()
        expected.key = "eventKey"
        expected.timestamp = 1234
        expected.dow = 55
        expected.hour = 89
        expected.dur = 5.0
        expected.count = 42
        expected.sum = 3.2
        expected.id = "id"
        expected.cvid = "cvid"
        expected.peid = "peid"
        expected.pvid = "pvid"
        val jsonObj = CreateEventJsonObj(expected.key!!, null)
        jsonObj.put(Event.TIMESTAMP_KEY, expected.timestamp)
        jsonObj.put(Event.DAY_OF_WEEK_KEY, expected.dow)
        jsonObj.put(Event.HOUR_KEY, expected.hour)
        jsonObj.put(Event.DUR_KEY, expected.dur)
        jsonObj.put(Event.COUNT_KEY, expected.count)
        jsonObj.put(Event.SUM_KEY, expected.sum)
        jsonObj.put(Event.ID_KEY, expected.id)
        jsonObj.put(Event.PV_ID_KEY, expected.pvid)
        jsonObj.put(Event.CV_ID_KEY, expected.cvid)
        jsonObj.put(Event.PE_ID_KEY, expected.peid)
        fromJSON_CompareExpectedToParsed(jsonObj, expected)
    }

    /**
     * Validating the 'fromJSON' call
     * Checking specifically segmentation parsing
     * Validating when segmentation JSON would be 'null'
     */
    @Test
    fun testFromJSON_nullSegmentation() {
        val expected = Event()
        expected.key = "eventKey"
        val jsonObj = CreateEventJsonObj(expected.key!!, JSONObject.NULL)
        fromJSON_CompareExpectedToParsed(jsonObj, expected)
    }

    /**
     * Validating the 'fromJSON' call
     * Checking specifically segmentation parsing
     * Validating when segmentation JSON would be another data type
     * Looks like we want to fail parsing and return 'null'
     */
    @Test
    fun fromJSON_segmentationNotADictionary() {
        val expected = Event()
        expected.key = "eventKey"
        val jsonObj = CreateEventJsonObj(expected.key!!, 1234)
        assertNull(Event.fromJSON(jsonObj, ModuleLog()))
    }

    /**
     * Validating the 'fromJSON' call
     * Checking specifically segmentation parsing
     * Validating when segmentation JSON would be empty object
     */
    @Test
    fun fromJSON_emptySegmentation() {
        val expected = Event()
        expected.key = "eventKey"
        val jsonObj = CreateEventJsonObj(expected.key!!, JSONObject(HashMap<String, Any?>()))
        fromJSON_CompareExpectedToParsed(jsonObj, expected)
    }

    /**
     * Validating the 'fromJSON' call
     * Checking specifically segmentation parsing
     * Validating when segmentation JSON would contain all data types
     */
    @Test
    fun fromJSON_withSegmentation_nonStringValues() {
        val expected = Event()
        expected.key = "eventKey"
        expected.segmentation = HashMap<String, Any>().apply {
            put("sk1", "vall")
            put("sk2", 334.33)
            put("segkey", 1234)
            put("sk3", true)
        }

        val valueMap = HashMap<String, Any?>()
        valueMap["segkey"] = 1234
        valueMap["sk1"] = "vall"
        valueMap["sk2"] = 334.33
        valueMap["sk3"] = true
        valueMap["sk4"] = JSONObject() // this should be ignored

        val jsonObj = CreateEventJsonObj(expected.key!!, JSONObject(valueMap))
        fromJSON_CompareExpectedToParsed(jsonObj, expected)
    }

    /**
     * Validating the 'fromJSON' call
     * Events read back from their JSON text carry the same segmentation, with whole numbers as Int
     */
    @Test
    fun fromJSON_segmentationFromText() {
        val event = Event.fromJSON(JSONObject("""{"key":"k","segmentation":{"a":1,"b":2.5,"c":"x","d":false}}"""), ModuleLog())!!
        assertEquals<Map<String, Any>?>(mapOf("a" to 1, "b" to 2.5, "c" to "x", "d" to false), event.segmentation)
    }

    /**
     * Validating the 'toJSON' call
     * Checking specifically segmentation handling
     * Validating when segmentation map's are 'null'
     * No segmentation values are written in JSON
     */
    @Test
    fun toJSON_nullSegmentation() {
        val event = Event()
        event.key = "eventKey"
        val jsonObj = event.toJSON(ModuleLog())
        assertNull(event.segmentation)
        assertEquals(6, jsonObj.length())
        assertEquals(event.key, jsonObj.getString(Event.KEY_KEY))
        assertEquals(event.count, jsonObj.getInt(Event.COUNT_KEY))
        assertEquals(event.sum, jsonObj.getInt(Event.SUM_KEY).toDouble(), 0.000001)
        assertEquals(event.timestamp, jsonObj.getLong(Event.TIMESTAMP_KEY))
        assertEquals(event.hour, jsonObj.getInt(Event.HOUR_KEY))
        assertEquals(event.dow, jsonObj.getInt(Event.DAY_OF_WEEK_KEY))
        assertTrue(jsonObj.isNull(Event.SEGMENTATION_KEY))
    }

    /**
     * Validating the 'toJSON' call
     * Checking specifically segmentation handling
     * Validating when segmentation map's are set to empty collections
     * No segmentation values are written in JSON
     */
    @Test
    fun toJSON_emptySegmentation() {
        val event = Event()
        event.key = "eventKey"
        event.segmentation = HashMap()
        val jsonObj = event.toJSON(ModuleLog())
        assertEquals(6, jsonObj.length())
        assertEquals(event.key, jsonObj.getString(Event.KEY_KEY))
        assertEquals(event.count, jsonObj.getInt(Event.COUNT_KEY))
        assertEquals(event.sum, jsonObj.getInt(Event.SUM_KEY).toDouble(), 0.000001)
        assertEquals(event.timestamp, jsonObj.getLong(Event.TIMESTAMP_KEY))
        assertEquals(event.hour, jsonObj.getInt(Event.HOUR_KEY))
        assertEquals(event.dow, jsonObj.getInt(Event.DAY_OF_WEEK_KEY))
        assertTrue(jsonObj.isNull(Event.SEGMENTATION_KEY))
    }

    /**
     * Validating the 'toJSON' call
     * Serializing all values
     */
    @Test
    fun toJSON_FullWithSegmentation() {
        val event = Event()
        event.key = "eventKey"
        event.timestamp = 1234
        event.dow = 67
        event.hour = 89
        event.count = 42
        event.sum = 3.2
        event.id = "id"
        event.pvid = "pvid"
        event.cvid = "cvid"
        event.peid = "peid"
        event.segmentation = HashMap<String, Any>().apply {
            put("segkey", "segvalue")
            put("segkey1", 123)
            put("segkey2", 544.43)
            put("segkey3", true)
        }
        val jsonObj = event.toJSON(ModuleLog())
        assertEquals(11, jsonObj.length())
        assertEquals(event.key, jsonObj.getString(Event.KEY_KEY))
        assertEquals(event.timestamp, jsonObj.getInt(Event.TIMESTAMP_KEY).toLong())
        assertEquals(event.dow, jsonObj.getInt(Event.DAY_OF_WEEK_KEY))
        assertEquals(event.hour, jsonObj.getInt(Event.HOUR_KEY))
        assertEquals(event.count, jsonObj.getInt(Event.COUNT_KEY))
        assertEquals(event.sum, jsonObj.getDouble(Event.SUM_KEY), 0.0000001)
        assertEquals(4, jsonObj.getJSONObject(Event.SEGMENTATION_KEY).length())
        assertEquals(event.segmentation!!["segkey"], jsonObj.getJSONObject(Event.SEGMENTATION_KEY).getString("segkey"))
        assertEquals(event.segmentation!!["segkey1"], jsonObj.getJSONObject(Event.SEGMENTATION_KEY).get("segkey1"))
        assertEquals(event.segmentation!!["segkey2"] as Double, jsonObj.getJSONObject(Event.SEGMENTATION_KEY).getDouble("segkey2"), 0.0001)
        assertEquals(event.segmentation!!["segkey3"], jsonObj.getJSONObject(Event.SEGMENTATION_KEY).getBoolean("segkey3"))
        assertEquals(event.id, jsonObj.getString(Event.ID_KEY))
        assertEquals(event.pvid, jsonObj.getString(Event.PV_ID_KEY))
        assertEquals(event.cvid, jsonObj.getString(Event.CV_ID_KEY))
        assertEquals(event.peid, jsonObj.getString(Event.PE_ID_KEY))
    }

    /**
     * Validating the 'toJSON' call
     * Arrays and lists in the segmentation are written as JSON arrays
     */
    @Test
    fun toJSON_arraySegmentation() {
        val event = Event()
        event.key = "eventKey"
        event.segmentation = LinkedHashMap<String, Any>().apply {
            put("ints", intArrayOf(1, 2))
            put("strings", arrayOf("a", "b"))
            put("list", listOf(true, false))
        }
        val segmentation = event.toJSON(ModuleLog()).getJSONObject(Event.SEGMENTATION_KEY)
        assertEquals("""{"ints":[1,2],"strings":["a","b"],"list":[true,false]}""", segmentation.toString())
    }

    /**
     * Validating the 'toJSON' call
     * Showing that the sum field will be excluded from the serialized result if it was a NaN
     */
    @Test
    fun toJSON_sumNaNCausesJSONException() {
        val lines = mutableListOf<Pair<ModuleLog.LogLevel, String>>()
        val log = ModuleLog().apply { SetListener { message, level -> lines += level to message } }
        val event = Event()
        event.key = "eventKey"
        event.sum = Double.NaN
        val jsonObj = event.toJSON(log)
        assertEquals(5, jsonObj.length())
        assertEquals(event.key, jsonObj.getString(Event.KEY_KEY))
        assertEquals(event.count, jsonObj.getInt(Event.COUNT_KEY))
        assertEquals(event.timestamp, jsonObj.getLong(Event.TIMESTAMP_KEY))
        assertEquals(event.hour, jsonObj.getInt(Event.HOUR_KEY))
        assertEquals(event.dow, jsonObj.getInt(Event.DAY_OF_WEEK_KEY))
        assertTrue(jsonObj.isNull(Event.SUM_KEY)) //this is 'null' because it was not added due to it being NaN
        assertEquals(ModuleLog.LogLevel.Warning, lines.single().first)
        assertTrue(lines.single().second.startsWith("Got exception converting an Event to JSON"), lines.single().second)
    }
}

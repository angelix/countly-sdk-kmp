// Request scenario tests: in each scenario the SDK queues the requests its record in RequestRecords keeps, with the
// values that change from run to run masked. The scenarios make the calls the other Countly SDKs make in their own
// request tests, and the records are the Countly Android SDK's, so the requests of every platform are checked against
// the Android SDK's. Ported from the Countly Android SDK's scRQ_RequestScenarioTests, with a test clock in place of
// sleeps: what the calls queue is in the queue at once, and the time a session lasts is moved forward by the test.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class scRQ_RequestScenarioTests {
    private val clock = TestClock(1_700_000_000_000L)

    @AfterTest
    fun restoreTime() {
        restoreSystemTime()
    }

    @Test
    fun parity() = runCountlyTest {
        assertRequests(RequestRecords.parity, config()) { countly ->
            countly.sessions().beginSession()
            countly.events().recordEvent("purchase", paritySegmentation(), 2, 9.99, 5.0)
            val properties = mapOf<String, Any?>(
                "name" to "John Doe",
                "username" to "john_d",
                "email" to "john@example.com",
                "organization" to "Countly",
                "phone" to "1234567890",
                "picture" to "https://example.com/picture.jpg",
                "gender" to "M",
                "byear" to 1980,
                "tier" to "gold",
                "age" to 30,
            )
            countly.userProfile().setProperties(properties)
            countly.userProfile().save()
            // a session update reports elapsed seconds, so at least one has to pass for it to be sent
            clock.advanceBy(1100)
            countly.sessions().updateSession()
            countly.sessions().endSession()
        }
    }

    @Test
    fun views() = runCountlyTest {
        assertRequests(RequestRecords.views, config()) { countly ->
            countly.sessions().beginSession()
            countly.views().startView("Home", mapOf("source" to "scenario"))
            countly.views().stopViewWithName("Home")
            countly.views().startView("Settings")
            countly.sessions().endSession()
        }
    }

    @Test
    fun crash() = runCountlyTest {
        assertRequests(RequestRecords.crash, config()) { countly ->
            countly.crashes().addCrashBreadcrumb("breadcrumb one")
            countly.crashes().recordHandledException(Exception("parity crash"), mapOf("tier" to "gold"))
        }
    }

    @Test
    fun consent() = runCountlyTest {
        assertRequests(RequestRecords.consent, config().setRequiresConsent(true)) { countly ->
            countly.consent().giveConsent(arrayOf("sessions", "events"))
            countly.sessions().beginSession()
            countly.events().recordEvent("consented")
            settle(countly)
            countly.consent().removeConsent(arrayOf("events"))
            countly.events().recordEvent("not_consented")
            countly.sessions().endSession()
        }
    }

    @Test
    fun deviceId() = runCountlyTest {
        assertRequests(RequestRecords.deviceId, config()) { countly ->
            countly.sessions().beginSession()
            countly.deviceId().changeWithMerge("parity-device-002")
            countly.events().recordEvent("after_merge")
            settle(countly)
            countly.deviceId().changeWithoutMerge("parity-device-003")
            countly.events().recordEvent("after_new_id")
            countly.sessions().endSession()
        }
    }

    /** The init config every scenario starts from: manual sessions, the parity device ID and the test metrics. */
    private fun TestScope.config(): CountlyConfig =
        TestUtils.createBaseConfig(testScheduler, deviceId = "parity-device-001")
            .setAppKey("parity-app-key")
            .setServerURL("https://parity.example")
            .enableManualSessionControl()
            .setTrackOrientationChanges(false)

    /** The event segmentation of the parity scenario, with one value of every type. */
    private fun paritySegmentation(): Map<String, Any?> = mapOf(
        "nar" to "uto",
        "sasuke" to MAX_INT,
        "sakura" to false,
        "itachi" to Double.MAX_VALUE,
        "kakaski" to Double.MIN_VALUE,
        "hashirama" to -MAX_INT,
        "tobi" to mapOf("obito" to "uchiha", "zetsu" to "white"),
        "stringList" to listOf("value1", "value2", "value3"),
        "intList" to listOf(1, 2, 3),
        "doubleList" to listOf(1.1, 2.2, 3.3),
        "boolList" to listOf(true, false, true),
        "mixedList" to listOf("value1", 2, 3.3, true),
        "mapList" to (1..3).map { mapOf("key1" to "value$it", "key2" to it + 1) },
    )

    /**
     * Moves the recorded events into the request queue, so that what the calls before queued stays apart from what
     * follows, and lets a second pass, as the wait for the queue to settle does on a device.
     */
    private fun settle(countly: Countly) {
        countly.moduleRequestQueue!!.sendEventsIfNeeded(true)
        clock.advanceBy(1000)
    }

    /** Runs [scenario] on a new instance from [config] and compares the requests it queued with [record]. */
    private fun assertRequests(record: String, config: CountlyConfig, scenario: (Countly) -> Unit) {
        clock.install()
        val countly = Countly().init(config)
        scenario(countly)
        settle(countly)
        assertEquals(record, report(TestUtils.getCurrentRQ(countly)), "the queued requests differ from the scenario's record")
    }

    /**
     * The record of queued [requests]: each with its path and its parameters, the values that change from run to run
     * masked, the JSON parameters parsed and the keys of every object sorted.
     */
    private fun report(requests: List<Map<String, String>>): String {
        val out = StringBuilder("[")
        for ((index, request) in requests.withIndex()) {
            val params = JSONObject()
            for ((name, text) in request) {
                val value: Any = when {
                    name in MASKED_PARAMS -> MASK
                    name in JSON_PARAMS && text.isNotEmpty() -> maskedJson(name, parse(text))
                    else -> text
                }
                params.put(name, value)
            }
            out.append(if (index == 0) "\n" else ",\n").append("  {\n    \"path\": \"/i\",\n    \"params\": ")
            write(out, params, "    ")
            out.append("\n  }")
        }
        return out.append(if (requests.isEmpty()) "]\n" else "\n]\n").toString()
    }

    /** The JSON value [text] holds: an object, an array, or the text itself. */
    private fun parse(text: String): Any = when (text.first()) {
        '{' -> JSONObject(text)
        '[' -> JSONArray(text)
        else -> text
    }

    /** The value of the JSON parameter [name] with the values that change from run to run masked. */
    private fun maskedJson(name: String, value: Any): Any {
        if ((name == "metrics" || name == "hc") && value is JSONObject) {
            return masked(value, keys(value))
        }
        if (name == "events" && value is JSONArray) {
            val result = JSONArray()
            for (index in 0 until value.length()) {
                val event = value.getJSONObject(index)
                val fields = MASKED_EVENT_FIELDS.toMutableList()
                if (event.optString("key") == "[CLY]_view") {
                    fields += "dur"
                }
                result.put(masked(event, fields))
            }
            return result
        }
        if (name == "crash" && value is JSONObject) {
            val crash = masked(value, MASKED_CRASH_FIELDS)
            //the record is the Android SDK's, whose crash reports carry nothing for the server to turn addresses into
            //names; what a platform adds for that is left out here and has its own tests
            for (field in crashSymbolicationFields("").keys) {
                crash.put(field, null)
            }
            return crash
        }
        return value
    }

    /** A copy of [value] with the values of [fields] masked. */
    private fun masked(value: JSONObject, fields: List<String>): JSONObject {
        val copy = JSONObject()
        for (key in keys(value)) {
            copy.put(key, if (key in fields) MASK else value.get(key))
        }
        return copy
    }

    /** The keys of [value], sorted. */
    private fun keys(value: JSONObject): List<String> = value.keys().asSequence().sorted().toList()

    /** Writes the JSON [value] with two-space indentation and sorted object keys, escaping only what JSON requires. */
    private fun write(out: StringBuilder, value: Any?, indent: String) {
        when {
            value is JSONObject -> {
                val keys = keys(value)
                if (keys.isEmpty()) {
                    out.append("{}")
                    return
                }
                out.append("{")
                for ((index, key) in keys.withIndex()) {
                    out.append(if (index == 0) "\n" else ",\n").append(indent).append("  ")
                    string(out, key)
                    out.append(": ")
                    write(out, value.get(key), "$indent  ")
                }
                out.append("\n").append(indent).append("}")
            }
            value is JSONArray -> {
                if (value.length() == 0) {
                    out.append("[]")
                    return
                }
                out.append("[")
                for (index in 0 until value.length()) {
                    out.append(if (index == 0) "\n" else ",\n").append(indent).append("  ")
                    write(out, value.get(index), "$indent  ")
                }
                out.append("\n").append(indent).append("]")
            }
            value is String -> string(out, value)
            value == null || value == JSONObject.NULL -> out.append("null")
            else -> out.append(value)
        }
    }

    /** Writes the JSON string [value], escaping quotes, backslashes and control characters. */
    private fun string(out: StringBuilder, value: String) {
        out.append('"')
        for (c in value) {
            when {
                c == '"' || c == '\\' -> out.append('\\').append(c)
                c == '\n' -> out.append("\\n")
                c == '\r' -> out.append("\\r")
                c == '\t' -> out.append("\\t")
                c < ' ' -> out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                else -> out.append(c)
            }
        }
        out.append('"')
    }

    private companion object {
        const val MASK = "<masked>"
        const val MAX_INT = 2147483647
        val MASKED_PARAMS = listOf("timestamp", "hour", "dow", "tz", "sdk_version", "av", "rr", "checksum", "checksum256", "session_duration")
        val JSON_PARAMS = listOf("events", "metrics", "user_details", "crash", "consent", "hc")
        val MASKED_EVENT_FIELDS = listOf("timestamp", "hour", "dow", "id", "pvid", "cvid", "peid")
        val MASKED_CRASH_FIELDS = listOf(
            "_error", "_run", "_os", "_os_version", "_resolution", "_density", "_locale", "_device", "_device_type", "_manufacturer", "_cpu", "_opengl",
            "_ram_current", "_ram_total", "_disk_current", "_disk_total", "_bat", "_orientation", "_root", "_online", "_muted", "_background",
        )
    }
}

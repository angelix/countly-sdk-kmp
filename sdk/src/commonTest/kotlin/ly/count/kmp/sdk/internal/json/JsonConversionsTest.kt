// Tests for the conversions between the SDK's org.json-compatible values and kotlinx.serialization
// JSON elements, which the public API uses.
package ly.count.kmp.sdk.internal.json

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame

class JsonConversionsTest {
    private fun sample(): JSONObject = JSONObject()
        .put("i", 1)
        .put("l", Long.MAX_VALUE)
        .put("w", 2.0)
        .put("d", 2.5)
        .put("b", true)
        .put("s", "a/b")
        .put("n", JSONObject.NULL)
        .put("o", JSONObject().put("k", "v"))
        .put("a", JSONArray().put(1).put("x").put(JSONObject.NULL))

    @Test
    fun toJsonObjectProducesMatchingElements() = assertEquals(
        buildJsonObject {
            put("i", 1)
            put("l", Long.MAX_VALUE)
            put("w", 2.0)
            put("d", 2.5)
            put("b", true)
            put("s", "a/b")
            put("n", JsonNull)
            putJsonObject("o") { put("k", "v") }
            putJsonArray("a") {
                add(1)
                add("x")
                add(JsonNull)
            }
        },
        sample().toJsonObject(),
    )

    @Test
    fun conversionsRoundTrip() {
        val original = sample()
        val copy = original.toJsonObject().toJSONObject()
        assertEquals(original.toString(), copy.toString())
        assertEquals(listOf("i", "l", "w", "d", "b", "s", "n", "o", "a"), copy.keys().asSequence().toList())
        assertIs<Int>(copy.opt("i"))
        assertIs<Long>(copy.opt("l"))
        assertIs<Double>(copy.opt("w"))
        assertIs<Double>(copy.opt("d"))
        assertIs<Boolean>(copy.opt("b"))
        assertSame(JSONObject.NULL, copy.opt("n"))
        assertIs<JSONObject>(copy.opt("o"))
        assertIs<JSONArray>(copy.opt("a"))
    }

    @Test
    fun jsonArrayRoundTrip() {
        val element = buildJsonArray {
            add(1)
            add(JsonPrimitive("x"))
            add(buildJsonObject { put("k", 1.5) })
            add(JsonNull)
        }
        val array = element.toJSONArray()
        assertEquals("""[1,"x",{"k":1.5},null]""", array.toString())
        assertEquals(element, array.toJsonArray())
    }

    @Test
    fun charBecomesString() = assertEquals(
        JsonPrimitive("c"),
        JSONObject(mapOf("c" to 'c')).toJsonObject()["c"],
    )

    /** A kotlinx JSON number that is NaN or infinite has no JSON value, alone as inside an array. */
    @Test
    fun nonFiniteNumberHasNoJSONValue() {
        assertFailsWith<JSONException> { JsonPrimitive(Double.NaN).toJSONValue() }
        assertFailsWith<JSONException> { JsonPrimitive(Float.POSITIVE_INFINITY).toJSONValue() }
        assertFailsWith<JSONException> { buildJsonArray { add(Double.NEGATIVE_INFINITY) }.toJSONValue() }
        assertNull(JSONObject.wrap(JsonPrimitive(Double.NaN)))
    }

    @Test
    fun emptyValuesConvert() {
        assertEquals("{}", buildJsonObject { }.toJSONObject().toString())
        assertEquals(JsonArray(emptyList()), JSONArray().toJsonArray())
    }
}

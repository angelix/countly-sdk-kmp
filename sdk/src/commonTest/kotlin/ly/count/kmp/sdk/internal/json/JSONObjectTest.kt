// Tests for JSONObject: the JSON text it writes and the way it reads, coerces and stores values,
// which must match Android's org.json so that requests and stored data are identical on the wire.
package ly.count.kmp.sdk.internal.json

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class JSONObjectTest {
    @Test
    fun keepsInsertionOrder() = assertEquals("""{"b":1,"a":2}""", JSONObject().put("b", 1).put("a", 2).toString())

    @Test
    fun escapesSlash() = assertEquals("""{"u":"a\/b"}""", JSONObject().put("u", "a/b").toString())

    @Test
    fun escapesQuotesBackslashesAndControlCharacters() = assertEquals(
        """{"s":"q\"b\\t\tn\nr\rf\fb\bc\u0001"}""",
        JSONObject().put("s", "q\"b\\t\tn\nr\rf\u000Cb\bc\u0001").toString(),
    )

    @Test
    fun writesNonAsciiCharactersUnescaped() = assertEquals("""{"s":"ünï € 😀"}""", JSONObject().put("s", "ünï € 😀").toString())

    @Test
    fun wholeDoublePrintsAsInteger() = assertEquals("""{"a":1,"b":1.5}""", JSONObject().put("a", 1.0).put("b", 1.5).toString())

    @Test
    fun negativeZeroPrintsAsMinusZero() = assertEquals("""{"a":-0}""", JSONObject().put("a", -0.0).toString())

    @Test
    fun fractionalDoublesPrintLikeJava() = assertEquals(
        """{"a":0.1,"b":1.0E-5,"c":1.0E20,"d":1.23456785E7,"e":-2.5}""",
        JSONObject().put("a", 0.1).put("b", 1.0E-5).put("c", 1.0E20).put("d", 12345678.5).put("e", -2.5).toString(),
    )

    @Test
    fun longsPrintExactly() = assertEquals(
        """{"max":9223372036854775807,"big":9007199254740993}""",
        JSONObject().put("max", Long.MAX_VALUE).put("big", 9007199254740993L).toString(),
    )

    @Test
    fun floatPrintsItsOwnText() = assertEquals("""{"f":1.5}""", JSONObject().put("f", 1.5f).toString())

    @Test
    fun putNullRemoves() = assertFalse(JSONObject().put("a", 1).put("a", null).has("a"))

    @Test
    fun putJsonNullKeepsKey() {
        val json = JSONObject().put("a", JSONObject.NULL)
        assertTrue(json.has("a"))
        assertTrue(json.isNull("a"))
        assertEquals("""{"a":null}""", json.toString())
    }

    @Test
    fun isNullForMissingKey() = assertTrue(JSONObject().isNull("x"))

    @Test
    fun nanThrows() {
        assertFailsWith<JSONException> { JSONObject().put("a", Double.NaN) }
    }

    @Test
    fun infinityThrows() {
        assertFailsWith<JSONException> { JSONObject().put("a", Double.POSITIVE_INFINITY) }
    }

    @Test
    fun putOptSkipsNull() {
        val json = JSONObject().putOpt("a", null).putOpt("b", 1)
        assertEquals("""{"b":1}""", json.toString())
    }

    @Test
    fun accumulateCollectsValuesIntoArray() {
        val json = JSONObject()
        json.accumulate("k", 1)
        assertEquals("""{"k":1}""", json.toString())
        json.accumulate("k", "two")
        assertEquals("""{"k":[1,"two"]}""", json.toString())
        json.accumulate("k", 3)
        assertEquals("""{"k":[1,"two",3]}""", json.toString())
    }

    @Test
    fun optIntCoercesString() = assertEquals(12, JSONObject("""{"a":"12"}""").optInt("a"))

    @Test
    fun optIntTruncatesDouble() = assertEquals(1, JSONObject("""{"a":1.9}""").optInt("a"))

    @Test
    fun optIntFallsBack() {
        val json = JSONObject("""{"t":"abc"}""")
        assertEquals(0, json.optInt("missing"))
        assertEquals(7, json.optInt("missing", 7))
        assertEquals(7, json.optInt("t", 7))
    }

    @Test
    fun optLongCoercesDecimalString() = assertEquals(12L, JSONObject("""{"a":"12.7"}""").optLong("a"))

    @Test
    fun optDoubleMissingIsNaN() = assertTrue(JSONObject().optDouble("a").isNaN())

    @Test
    fun optDoubleCoercesString() = assertEquals(2.5, JSONObject("""{"a":"2.5"}""").optDouble("a"))

    @Test
    fun optBooleanCoercesStringIgnoringCase() {
        val json = JSONObject("""{"a":"TRUE","b":"yes","c":false}""")
        assertTrue(json.optBoolean("a"))
        assertFalse(json.optBoolean("b"))
        assertTrue(json.optBoolean("b", true))
        assertFalse(json.optBoolean("c", true))
    }

    @Test
    fun getStringOfNumber() = assertEquals("5", JSONObject("""{"a":5}""").getString("a"))

    @Test
    fun optStringMissingIsEmpty() = assertEquals("", JSONObject().optString("a"))

    @Test
    fun optStringOfJsonNullIsNullText() = assertEquals("null", JSONObject("""{"a":null}""").optString("a"))

    @Test
    fun getMissingThrows() {
        val error = assertFailsWith<JSONException> { JSONObject().getString("x") }
        assertEquals("No value for x", error.message)
    }

    @Test
    fun getIntOfTextThrows() {
        assertFailsWith<JSONException> { JSONObject("""{"a":"abc"}""").getInt("a") }
    }

    @Test
    fun typedGettersCoerce() {
        val json = JSONObject("""{"i":"3","l":"4","d":"1.5","b":"false"}""")
        assertEquals(3, json.getInt("i"))
        assertEquals(4L, json.getLong("l"))
        assertEquals(1.5, json.getDouble("d"))
        assertFalse(json.getBoolean("b"))
    }

    @Test
    fun nestedGetters() {
        val json = JSONObject("""{"o":{"k":1},"a":[1],"s":"x"}""")
        assertEquals(1, json.getJSONObject("o").getInt("k"))
        assertEquals(1, json.getJSONArray("a").length())
        assertNull(json.optJSONObject("s"))
        assertNull(json.optJSONArray("s"))
        assertNull(json.optJSONObject("missing"))
        assertFailsWith<JSONException> { json.getJSONObject("s") }
        assertFailsWith<JSONException> { json.getJSONArray("o") }
    }

    @Test
    fun removeReturnsValue() {
        val json = JSONObject().put("a", 1)
        assertEquals(1, json.remove("a"))
        assertNull(json.remove("a"))
        assertEquals(0, json.length())
    }

    @Test
    fun keysIterateInInsertionOrder() {
        val json = JSONObject().put("z", 1).put("a", 2).put("m", 3)
        assertEquals(listOf("z", "a", "m"), json.keys().asSequence().toList())
        assertEquals("""["z","a","m"]""", json.names().toString())
    }

    @Test
    fun namesOfEmptyObjectIsNull() = assertNull(JSONObject().names())

    @Test
    fun mapConstructorWrapsNestedValues() = assertEquals(
        """{"a":[1,"x"],"m":{"k":true},"n":null,"c":"q"}""",
        JSONObject(mapOf("a" to listOf(1, "x"), "m" to mapOf("k" to true), "n" to null, "c" to 'q')).toString(),
    )

    @Test
    fun parseRoundTrip() {
        val text = """{"a":{"b":[1,2.5,"x\"y",true,null]},"u":"ünï € 😀","s":"a\/b","e":{},"l":[]}"""
        assertEquals(text, JSONObject(text).toString())
    }

    @Test
    fun parseDecodesEscapes() = assertEquals("a/bé\n", JSONObject("""{"s":"a\/bé\n"}""").getString("s"))

    @Test
    fun parseKeepsNumberTypes() {
        val json = JSONObject("""{"i":5,"l":9223372036854775807,"d":5.0,"e":1e3,"n":-0,"big":12345678901234567890}""")
        assertEquals(5, assertIs<Int>(json.opt("i")))
        assertEquals(Long.MAX_VALUE, assertIs<Long>(json.opt("l")))
        assertEquals(5.0, assertIs<Double>(json.opt("d")))
        assertEquals(1000.0, assertIs<Double>(json.opt("e")))
        assertEquals(0, assertIs<Int>(json.opt("n")))
        assertEquals(1.2345678901234567E19, assertIs<Double>(json.opt("big")))
    }

    @Test
    fun parseJsonNullIsNullMarker() = assertSame(JSONObject.NULL, JSONObject("""{"a":null}""").opt("a"))

    @Test
    fun parseInvalidTextThrows() {
        assertFailsWith<JSONException> { JSONObject("{bad") }
        assertFailsWith<JSONException> { JSONObject("") }
    }

    @Test
    fun parseArrayAsObjectThrows() {
        assertFailsWith<JSONException> { JSONObject("[1]") }
    }

    @Test
    fun quoteEscapes() {
        assertEquals("\"a\\/b\\\"\"", JSONObject.quote("a/b\""))
        assertEquals("\"\"", JSONObject.quote(null))
    }

    @Test
    fun unwritableNumberMakesTextNull() = assertEquals("null", JSONObject(mapOf("a" to Double.NaN)).toString())
}

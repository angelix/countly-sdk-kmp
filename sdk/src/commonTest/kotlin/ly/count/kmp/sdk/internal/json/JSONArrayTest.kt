// Tests for JSONArray: the JSON text it writes and the way it reads, coerces and stores values,
// which must match Android's org.json.
package ly.count.kmp.sdk.internal.json

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JSONArrayTest {
    @Test
    fun putAndPrint() = assertEquals(
        """[1,"a\/b",true,null,null,2.5]""",
        JSONArray().put(1).put("a/b").put(true).put(null).put(JSONObject.NULL).put(2.5).toString(),
    )

    @Test
    fun putNaNThrows() {
        assertFailsWith<JSONException> { JSONArray().put(Double.NaN) }
    }

    @Test
    fun collectionConstructorWrapsElements() = assertEquals(
        """[1,[2],{"k":"v"},null]""",
        JSONArray(listOf(1, listOf(2), mapOf("k" to "v"), null)).toString(),
    )

    @Test
    fun arrayConstructorAcceptsKotlinArrays() {
        assertEquals("""[1,2]""", JSONArray(intArrayOf(1, 2)).toString())
        assertEquals("""[3,4]""", JSONArray(longArrayOf(3L, 4L)).toString())
        assertEquals("""[1.5,2]""", JSONArray(doubleArrayOf(1.5, 2.0)).toString())
        assertEquals("""[0.5]""", JSONArray(floatArrayOf(0.5f)).toString())
        assertEquals("""[true,false]""", JSONArray(booleanArrayOf(true, false)).toString())
        assertEquals("""["a","b"]""", JSONArray(arrayOf("a", "b")).toString())
    }

    @Test
    fun arrayConstructorRejectsNonArray() {
        assertFailsWith<JSONException> { JSONArray(5 as Any) }
    }

    @Test
    fun parseRoundTrip() {
        val text = """[1,"x",{"a":2},[],null,1.5]"""
        assertEquals(text, JSONArray(text).toString())
    }

    @Test
    fun parseObjectAsArrayThrows() {
        assertFailsWith<JSONException> { JSONArray("{}") }
    }

    @Test
    fun getOutOfRangeThrows() {
        val error = assertFailsWith<JSONException> { JSONArray().put(1).get(1) }
        assertEquals("Index 1 out of range [0..1)", error.message)
    }

    @Test
    fun getStoredNullThrows() {
        val error = assertFailsWith<JSONException> { JSONArray().put(null).get(0) }
        assertEquals("Value at 0 is null.", error.message)
    }

    @Test
    fun optOutOfRangeFallsBack() {
        val array = JSONArray()
        assertNull(array.opt(0))
        assertNull(array.opt(-1))
        assertEquals("", array.optString(0))
        assertEquals(0, array.optInt(0))
        assertEquals(9, array.optInt(0, 9))
        assertEquals(0L, array.optLong(0))
        assertTrue(array.optDouble(0).isNaN())
        assertEquals(false, array.optBoolean(0))
        assertNull(array.optJSONObject(0))
        assertNull(array.optJSONArray(0))
    }

    @Test
    fun typedGettersCoerce() {
        val array = JSONArray("""["3",2.9,"true",{"k":1},[1]]""")
        assertEquals(3, array.getInt(0))
        assertEquals(2, array.getInt(1))
        assertEquals(2L, array.getLong(1))
        assertEquals(2.9, array.getDouble(1))
        assertEquals(true, array.getBoolean(2))
        assertEquals("2.9", array.getString(1))
        assertEquals(1, array.getJSONObject(3).getInt("k"))
        assertEquals(1, array.getJSONArray(4).length())
        assertFailsWith<JSONException> { array.getJSONObject(0) }
        assertFailsWith<JSONException> { array.getBoolean(1) }
    }

    @Test
    fun isNullForStoredNullAndJsonNull() {
        val array = JSONArray("[null]").put(null)
        assertTrue(array.isNull(0))
        assertTrue(array.isNull(1))
        assertTrue(array.isNull(5))
    }

    /** Arrays are equal when their values are, as in Android's org.json. */
    @Test
    fun equalityFollowsValues() {
        assertEquals(JSONArray(), JSONArray())
        assertEquals(JSONArray().put(1).put("a"), JSONArray(listOf(1, "a")))
        assertEquals(JSONArray().put(1).put("a").hashCode(), JSONArray(listOf(1, "a")).hashCode())
        assertNotEquals(JSONArray().put(1), JSONArray().put(2))
        assertNotEquals(JSONArray().put(1), JSONArray().put(1).put(1))
    }

    @Test
    fun removeReturnsValue() {
        val array = JSONArray().put("a").put("b")
        assertEquals("a", array.remove(0))
        assertNull(array.remove(5))
        assertEquals("""["b"]""", array.toString())
    }
}

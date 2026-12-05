// A mutable JSON array that behaves like Android's org.json.JSONArray: typed getters coerce values
// the same way and toString() writes identical text.
package ly.count.kmp.sdk.internal.json

import kotlinx.serialization.json.JsonArray

/**
 * A JSON array. Values are [String], [Boolean], numbers, [JSONObject], [JSONArray], [JSONObject.NULL]
 * or null.
 */
internal class JSONArray() {
    private val values = mutableListOf<Any?>()

    /** Parses [json], which must hold a JSON array. Throws [JSONException] otherwise. */
    constructor(json: String) : this() {
        val element = parseJsonElement(json)
        if (element !is JsonArray) throw JSONException("Value $json cannot be converted to JSONArray")
        element.putAllInto(this)
    }

    /** Copies [collection], wrapping each element with [JSONObject.wrap]. */
    constructor(collection: Collection<*>) : this() {
        for (element in collection) values.add(JSONObject.wrap(element))
    }

    /**
     * Copies the elements of [array], which must be a Kotlin array or primitive array, wrapping each
     * one with [JSONObject.wrap]. Throws [JSONException] for any other value.
     */
    constructor(array: Any) : this() {
        val elements: List<Any?> = when (array) {
            is Array<*> -> array.asList()
            is IntArray -> array.asList()
            is LongArray -> array.asList()
            is DoubleArray -> array.asList()
            is FloatArray -> array.asList()
            is BooleanArray -> array.asList()
            is ShortArray -> array.asList()
            is ByteArray -> array.asList()
            is CharArray -> array.asList()
            else -> throw JSONException("Not a primitive array: ${array::class.simpleName}")
        }
        for (element in elements) values.add(JSONObject.wrap(element))
    }

    /** The number of values. */
    fun length(): Int = values.size

    /** Appends [value]. Throws [JSONException] for a number that is NaN or infinite. */
    fun put(value: Any?): JSONArray {
        JsonCoercion.checkNumber(value)
        values.add(value)
        return this
    }

    /** Removes and returns the value at [index], or null if [index] is out of range. */
    fun remove(index: Int): Any? = if (index in values.indices) values.removeAt(index) else null

    /** True when [index] is out of range or holds null or [JSONObject.NULL]. */
    fun isNull(index: Int): Boolean {
        val value = opt(index)
        return value == null || value === JSONObject.NULL
    }

    /** The value at [index]. Throws [JSONException] if [index] is out of range or holds null. */
    fun get(index: Int): Any {
        if (index !in values.indices) throw JSONException("Index $index out of range [0..${values.size})")
        return values[index] ?: throw JSONException("Value at $index is null.")
    }

    /** The value at [index], or null if [index] is out of range. */
    fun opt(index: Int): Any? = values.getOrNull(index)

    /** The value at [index] as a Boolean, accepting the text "true"/"false" in any case. */
    fun getBoolean(index: Int): Boolean = JsonCoercion.requireBoolean(index, get(index))

    /** The value at [index] as a Boolean, or [fallback] if it is missing or not a boolean. */
    fun optBoolean(index: Int, fallback: Boolean = false): Boolean = JsonCoercion.toBoolean(opt(index)) ?: fallback

    /** The value at [index] as a Double, accepting numeric text. */
    fun getDouble(index: Int): Double = JsonCoercion.requireDouble(index, get(index))

    /** The value at [index] as a Double, or [fallback] if it is missing or not numeric. */
    fun optDouble(index: Int, fallback: Double = Double.NaN): Double = JsonCoercion.toDouble(opt(index)) ?: fallback

    /** The value at [index] as an Int, truncating fractions and accepting numeric text. */
    fun getInt(index: Int): Int = JsonCoercion.requireInteger(index, get(index))

    /** The value at [index] as an Int, or [fallback] if it is missing or not numeric. */
    fun optInt(index: Int, fallback: Int = 0): Int = JsonCoercion.toInteger(opt(index)) ?: fallback

    /** The value at [index] as a Long, truncating fractions and accepting numeric text. */
    fun getLong(index: Int): Long = JsonCoercion.requireLong(index, get(index))

    /** The value at [index] as a Long, or [fallback] if it is missing or not numeric. */
    fun optLong(index: Int, fallback: Long = 0L): Long = JsonCoercion.toLong(opt(index)) ?: fallback

    /** The value at [index] as text; numbers and other values are converted with `toString()`. */
    fun getString(index: Int): String = JsonCoercion.requireText(index, get(index))

    /** The value at [index] as text, or [fallback] if it is missing. A [JSONObject.NULL] value reads as "null". */
    fun optString(index: Int, fallback: String = ""): String = JsonCoercion.toText(opt(index)) ?: fallback

    /** The value at [index] as a [JSONArray]. Throws [JSONException] for any other value. */
    fun getJSONArray(index: Int): JSONArray = JsonCoercion.requireArray(index, get(index))

    /** The value at [index] if it is a [JSONArray], otherwise null. */
    fun optJSONArray(index: Int): JSONArray? = opt(index) as? JSONArray

    /** The value at [index] as a [JSONObject]. Throws [JSONException] for any other value. */
    fun getJSONObject(index: Int): JSONObject = JsonCoercion.requireObject(index, get(index))

    /** The value at [index] if it is a [JSONObject], otherwise null. */
    fun optJSONObject(index: Int): JSONObject? = opt(index) as? JSONObject

    /** The values in order, for reading. */
    internal fun asList(): List<Any?> = values

    /**
     * The array as compact JSON text. Returns "null" when it holds a number that is NaN or
     * infinite, which only values copied in through the collection or array constructors can contain.
     */
    override fun toString(): String = JsonTextWriter.write(this) ?: "null"

    /** Arrays are equal when they hold equal values in the same order, as in Android's org.json. */
    override fun equals(other: Any?): Boolean = other is JSONArray && other.values == values

    override fun hashCode(): Int = values.hashCode()
}

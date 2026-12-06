// A mutable JSON object that behaves like Android's org.json.JSONObject: keys keep their insertion
// order, typed getters coerce values the same way, and toString() writes identical text. The SDK
// builds requests and stored data with it so that they match the Android SDK byte for byte.
package ly.count.kmp.sdk.internal.json

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * A JSON object with insertion-ordered keys. Values are [String], [Boolean], numbers,
 * [JSONObject], [JSONArray] or [NULL].
 */
internal class JSONObject() {
    private val nameValuePairs = LinkedHashMap<String, Any?>()

    /** Parses [json], which must hold a JSON object. Throws [JSONException] otherwise. */
    constructor(json: String) : this() {
        val element = parseJsonElement(json)
        if (element !is JsonObject) throw JSONException("Value $json cannot be converted to JSONObject")
        element.putAllInto(this)
    }

    /**
     * Copies [map], wrapping each value with [wrap]: collections and arrays become [JSONArray],
     * maps become [JSONObject] and null becomes [NULL]. Throws [JSONException] for a key that is
     * not a String.
     */
    constructor(map: Map<*, *>) : this() {
        for ((key, value) in map) {
            if (key !is String) throw JSONException("Map key is not a String: $key")
            nameValuePairs[key] = wrap(value)
        }
    }

    /** The number of name/value pairs. */
    fun length(): Int = nameValuePairs.size

    /**
     * Maps [name] to [value], replacing any existing value. A null [value] removes the mapping.
     * Throws [JSONException] for a number that is NaN or infinite.
     */
    fun put(name: String, value: Any?): JSONObject {
        if (value == null) {
            nameValuePairs.remove(name)
            return this
        }
        JsonCoercion.checkNumber(value)
        nameValuePairs[name] = value
        return this
    }

    /** Like [put], but does nothing when [name] or [value] is null. */
    fun putOpt(name: String?, value: Any?): JSONObject {
        if (name == null || value == null) return this
        return put(name, value)
    }

    /**
     * Adds [value] under [name]. A first value is stored as is; further values turn the mapping
     * into a [JSONArray] holding all of them in order.
     */
    fun accumulate(name: String, value: Any?): JSONObject {
        val current = nameValuePairs[name] ?: return put(name, value)
        if (current is JSONArray) {
            current.put(value)
        } else {
            nameValuePairs[name] = JSONArray().put(current).put(value)
        }
        return this
    }

    /** Removes [name] and returns its value, or null if there was none. */
    fun remove(name: String): Any? = nameValuePairs.remove(name)

    /** True when [name] has no value or its value is [NULL]. */
    fun isNull(name: String): Boolean {
        val value = nameValuePairs[name]
        return value == null || value === NULL
    }

    /** True when [name] has a value, including [NULL]. */
    fun has(name: String): Boolean = nameValuePairs.containsKey(name)

    /** The value of [name]. Throws [JSONException] if there is none. */
    fun get(name: String): Any = nameValuePairs[name] ?: throw JSONException("No value for $name")

    /** The value of [name], or null if there is none. */
    fun opt(name: String): Any? = nameValuePairs[name]

    /** The value of [name] as a Boolean, accepting the text "true"/"false" in any case. */
    fun getBoolean(name: String): Boolean = JsonCoercion.requireBoolean(name, get(name))

    /** The value of [name] as a Boolean, or [fallback] if it is missing or not a boolean. */
    fun optBoolean(name: String, fallback: Boolean = false): Boolean = JsonCoercion.toBoolean(opt(name)) ?: fallback

    /** The value of [name] as a Double, accepting numeric text. */
    fun getDouble(name: String): Double = JsonCoercion.requireDouble(name, get(name))

    /** The value of [name] as a Double, or [fallback] if it is missing or not numeric. */
    fun optDouble(name: String, fallback: Double = Double.NaN): Double = JsonCoercion.toDouble(opt(name)) ?: fallback

    /** The value of [name] as an Int, truncating fractions and accepting numeric text. */
    fun getInt(name: String): Int = JsonCoercion.requireInteger(name, get(name))

    /** The value of [name] as an Int, or [fallback] if it is missing or not numeric. */
    fun optInt(name: String, fallback: Int = 0): Int = JsonCoercion.toInteger(opt(name)) ?: fallback

    /** The value of [name] as a Long, truncating fractions and accepting numeric text. */
    fun getLong(name: String): Long = JsonCoercion.requireLong(name, get(name))

    /** The value of [name] as a Long, or [fallback] if it is missing or not numeric. */
    fun optLong(name: String, fallback: Long = 0L): Long = JsonCoercion.toLong(opt(name)) ?: fallback

    /** The value of [name] as text; numbers and other values are converted with `toString()`. */
    fun getString(name: String): String = JsonCoercion.requireText(name, get(name))

    /** The value of [name] as text, or [fallback] if it is missing. A [NULL] value reads as "null". */
    fun optString(name: String, fallback: String = ""): String = JsonCoercion.toText(opt(name)) ?: fallback

    /** The value of [name] as a [JSONArray]. Throws [JSONException] for any other value. */
    fun getJSONArray(name: String): JSONArray = JsonCoercion.requireArray(name, get(name))

    /** The value of [name] if it is a [JSONArray], otherwise null. */
    fun optJSONArray(name: String): JSONArray? = opt(name) as? JSONArray

    /** The value of [name] as a [JSONObject]. Throws [JSONException] for any other value. */
    fun getJSONObject(name: String): JSONObject = JsonCoercion.requireObject(name, get(name))

    /** The value of [name] if it is a [JSONObject], otherwise null. */
    fun optJSONObject(name: String): JSONObject? = opt(name) as? JSONObject

    /** The names in insertion order. */
    fun keys(): Iterator<String> = nameValuePairs.keys.iterator()

    /** The names in insertion order, or null when the object is empty. */
    fun names(): JSONArray? = if (nameValuePairs.isEmpty()) null else JSONArray(nameValuePairs.keys.toList())

    /** The name/value pairs in insertion order, for reading. */
    internal fun asMap(): Map<String, Any?> = nameValuePairs

    /**
     * The object as compact JSON text. Returns "null" when it holds a number that is NaN or
     * infinite, which only values copied in through the map constructor can contain.
     */
    override fun toString(): String = JsonTextWriter.write(this) ?: "null"

    companion object {
        /** The JSON null value. It equals itself and Kotlin's null, and prints as "null". */
        val NULL: Any = object {
            override fun equals(other: Any?): Boolean = other === this || other == null

            override fun hashCode(): Int = 0

            override fun toString(): String = "null"
        }

        private val NEGATIVE_ZERO_BITS = (-0.0).toRawBits()

        /** Returns [data] as a quoted, escaped JSON string; null becomes `""`. */
        fun quote(data: String?): String = if (data == null) "\"\"" else JsonTextWriter.quote(data)

        /**
         * Returns [number] as JSON text: whole values without a fraction, negative zero as "-0" and
         * other values in Java's notation. Throws [JSONException] for NaN and infinite values.
         */
        fun numberToString(number: Number): String {
            val doubleValue = JsonCoercion.checkDouble(number.toDouble())
            if (number is Double && number.toRawBits() == NEGATIVE_ZERO_BITS) return "-0"
            val longValue = number.toLong()
            if (doubleValue == longValue.toDouble()) return longValue.toString()
            return number.toString()
        }

        /**
         * Returns [value] in a form a JSON object or array can hold: null becomes [NULL],
         * kotlinx JSON elements become the values org.json holds for them, collections and arrays
         * become [JSONArray], maps become [JSONObject], and strings, numbers, booleans and
         * characters stay as they are. Returns null for any other value.
         */
        fun wrap(value: Any?): Any? = when {
            value == null -> NULL
            value is JSONObject || value is JSONArray || value === NULL -> value
            value is JsonElement -> try {
                value.toJSONValue()
            } catch (e: JSONException) {
                null
            }
            value is Collection<*> -> JSONArray(value)
            value is Map<*, *> -> try {
                JSONObject(value)
            } catch (e: JSONException) {
                null
            }
            value is String || value is Boolean || value is Number || value is Char -> value
            else -> try {
                JSONArray(array = value)
            } catch (e: JSONException) {
                null
            }
        }
    }
}

// Value rules shared by JSONObject and JSONArray: the number check every stored number passes, the
// coercions the typed getters apply (the text "12" read as an Int, a number read as text) and the
// error raised when a value cannot be read as the requested type. They follow Android's org.json.
package ly.count.kmp.sdk.internal.json

internal object JsonCoercion {
    /** Returns [value], or throws [JSONException] when it is NaN or infinite. */
    fun checkDouble(value: Double): Double {
        if (value.isNaN() || value.isInfinite()) throw JSONException("Forbidden numeric value: $value")
        return value
    }

    /** Throws [JSONException] when [value] is a number that is NaN or infinite. */
    fun checkNumber(value: Any?) {
        if (value is Number) checkDouble(value.toDouble())
    }

    /** Reads a Boolean, or the text "true"/"false" in any case; null for anything else. */
    fun toBoolean(value: Any?): Boolean? = when {
        value is Boolean -> value
        value is String && value.equals("true", ignoreCase = true) -> true
        value is String && value.equals("false", ignoreCase = true) -> false
        else -> null
    }

    /** Reads a number, or text holding a number; null for anything else. */
    fun toDouble(value: Any?): Double? = when (value) {
        is Number -> value.toDouble()
        is String -> value.trim().toDoubleOrNull()
        else -> null
    }

    /** Reads a number, or text holding a number, truncated to an Int; null for anything else. */
    fun toInteger(value: Any?): Int? = when (value) {
        is Number -> value.toInt()
        is String -> value.trim().toDoubleOrNull()?.toInt()
        else -> null
    }

    /** Reads a number, or text holding a number, truncated to a Long; null for anything else. */
    fun toLong(value: Any?): Long? = when (value) {
        is Number -> value.toLong()
        is String -> value.trim().toDoubleOrNull()?.toLong()
        else -> null
    }

    /** Reads any non-null value as text: strings as they are, everything else through `toString()`. */
    fun toText(value: Any?): String? = value?.toString()

    fun requireBoolean(indexOrName: Any, value: Any?): Boolean =
        toBoolean(value) ?: throw typeMismatch(indexOrName, value, "boolean")

    fun requireDouble(indexOrName: Any, value: Any?): Double =
        toDouble(value) ?: throw typeMismatch(indexOrName, value, "double")

    fun requireInteger(indexOrName: Any, value: Any?): Int =
        toInteger(value) ?: throw typeMismatch(indexOrName, value, "int")

    fun requireLong(indexOrName: Any, value: Any?): Long =
        toLong(value) ?: throw typeMismatch(indexOrName, value, "long")

    fun requireText(indexOrName: Any, value: Any?): String =
        toText(value) ?: throw typeMismatch(indexOrName, value, "String")

    fun requireObject(indexOrName: Any, value: Any?): JSONObject =
        value as? JSONObject ?: throw typeMismatch(indexOrName, value, "JSONObject")

    fun requireArray(indexOrName: Any, value: Any?): JSONArray =
        value as? JSONArray ?: throw typeMismatch(indexOrName, value, "JSONArray")

    /** The error for a value at [indexOrName] that cannot be read as [requiredType]. */
    fun typeMismatch(indexOrName: Any, actual: Any?, requiredType: String): JSONException =
        if (actual == null) {
            JSONException("Value at $indexOrName is null.")
        } else {
            JSONException("Value $actual at $indexOrName of type ${actual::class.simpleName} cannot be converted to $requiredType")
        }
}

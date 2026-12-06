// Conversions between the SDK's org.json-compatible values and kotlinx.serialization JSON elements.
// The public API exposes kotlinx JsonObject/JsonArray; the SDK's internals work with JSONObject and
// JSONArray, and these functions cross that boundary keeping key order and number types. Parsing of
// JSON text also lives here: kotlinx reads the text, and literals become the values Android's
// org.json would produce (Int when the number fits, else Long, else Double).
package ly.count.kmp.sdk.internal.json

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Converts this object and everything it holds to a kotlinx [JsonObject], keeping key order. */
internal fun JSONObject.toJsonObject(): JsonObject = JsonObject(asMap().mapValues { (_, value) -> value.toJsonElement() })

/** Converts this array and everything it holds to a kotlinx [JsonArray]. */
internal fun JSONArray.toJsonArray(): JsonArray = JsonArray(asList().map { it.toJsonElement() })

/** Converts this kotlinx [JsonObject] to a [JSONObject], keeping key order. */
internal fun JsonObject.toJSONObject(): JSONObject = JSONObject().also { putAllInto(it) }

/** Converts this kotlinx [JsonArray] to a [JSONArray]. */
internal fun JsonArray.toJSONArray(): JSONArray = JSONArray().also { putAllInto(it) }

/**
 * [text] as a quoted JSON string, escaping only what JSON needs escaped: quotes, backslashes and control characters.
 * A '/' stays as it is, where [JSONObject.quote] writes "\/".
 */
internal fun jsonString(text: String): String = JsonPrimitive(text).toString()

/** Parses [text] into a kotlinx [JsonElement]. Throws [JSONException] when it is not valid JSON. */
internal fun parseJsonElement(text: String): JsonElement = try {
    Json.parseToJsonElement(text)
} catch (e: SerializationException) {
    throw JSONException("Invalid JSON text: ${e.message}", e)
}

internal fun JsonObject.putAllInto(target: JSONObject) {
    for ((name, element) in this) target.put(name, element.toJSONValue())
}

internal fun JsonArray.putAllInto(target: JSONArray) {
    for (element in this) target.put(element.toJSONValue())
}

private fun Any?.toJsonElement(): JsonElement = when {
    this == null || this === JSONObject.NULL -> JsonNull
    this is JSONObject -> toJsonObject()
    this is JSONArray -> toJsonArray()
    this is Boolean -> JsonPrimitive(this)
    this is Number -> JsonPrimitive(this)
    else -> JsonPrimitive(toString())
}

/**
 * This element as the value Android's org.json holds for it. Throws [JSONException] for a number that is NaN or
 * infinite.
 */
internal fun JsonElement.toJSONValue(): Any = when (this) {
    is JsonNull -> JSONObject.NULL
    is JsonObject -> toJSONObject()
    is JsonArray -> toJSONArray()
    is JsonPrimitive -> if (isString) content else literalValue(content).also(JsonCoercion::checkNumber)
}

private fun literalValue(literal: String): Any {
    if (literal.equals("true", ignoreCase = true)) return true
    if (literal.equals("false", ignoreCase = true)) return false
    if ('.' !in literal) {
        val longValue = literal.toLongOrNull()
        if (longValue != null) {
            return if (longValue in Int.MIN_VALUE..Int.MAX_VALUE) longValue.toInt() else longValue
        }
    }
    return literal.toDoubleOrNull() ?: literal
}

// Writes JSONObject and JSONArray values as compact JSON text, character for character the way
// Android's org.json does: `/` escaped as `\/`, control characters as `\uXXXX`, whole numbers
// without a fraction and other numbers in Java's notation.
package ly.count.kmp.sdk.internal.json

internal class JsonTextWriter private constructor() {
    private val out = StringBuilder()

    private fun writeValue(value: Any?) {
        when {
            value is JSONObject -> {
                out.append('{')
                var first = true
                for ((name, item) in value.asMap()) {
                    if (!first) out.append(',')
                    first = false
                    writeString(name)
                    out.append(':')
                    writeValue(item)
                }
                out.append('}')
            }
            value is JSONArray -> {
                out.append('[')
                value.asList().forEachIndexed { index, item ->
                    if (index > 0) out.append(',')
                    writeValue(item)
                }
                out.append(']')
            }
            value == null || value is Boolean || value === JSONObject.NULL -> out.append(value.toString())
            value is Number -> out.append(JSONObject.numberToString(value))
            else -> writeString(value.toString())
        }
    }

    private fun writeString(text: String) {
        out.append('"')
        for (c in text) {
            when (c) {
                '"', '\\', '/' -> out.append('\\').append(c)
                '\t' -> out.append("\\t")
                '\b' -> out.append("\\b")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\u000C' -> out.append("\\f")
                else -> if (c.code <= 0x1F) {
                    out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                } else {
                    out.append(c)
                }
            }
        }
        out.append('"')
    }

    companion object {
        /** Returns [value] as JSON text, or null when it contains a number that is NaN or infinite. */
        fun write(value: Any?): String? = try {
            JsonTextWriter().apply { writeValue(value) }.out.toString()
        } catch (e: JSONException) {
            null
        }

        /** Returns [text] as a quoted, escaped JSON string. */
        fun quote(text: String): String = JsonTextWriter().apply { writeString(text) }.out.toString()
    }
}

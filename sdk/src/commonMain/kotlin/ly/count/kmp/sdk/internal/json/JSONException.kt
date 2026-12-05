// The error the SDK's JSON values throw when text cannot be parsed, a value is missing or has the
// wrong type, or a number is NaN or infinite.
package ly.count.kmp.sdk.internal.json

/** Thrown by [JSONObject] and [JSONArray] for unparsable text, missing values, type mismatches and non-finite numbers. */
internal class JSONException(message: String, cause: Throwable? = null) : Exception(message, cause)

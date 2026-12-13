// General helpers for the SDK: string checks, joining stored values, checking whether a stored
// request is too old to send, describing time differences, splitting and joining request
// parameters, and the random value used for request salts.
package ly.count.kmp.sdk

import kotlin.io.encoding.Base64
import kotlin.uuid.Uuid

internal object Utils {
    /** Joins all the strings in [collection] into a single string, separated by [delimiter]. */
    fun joinCountlyStore(collection: List<String>, delimiter: String): String = collection.joinToString(delimiter)

    /** True if [str] is null or an empty string. */
    fun isNullOrEmpty(str: String?): Boolean = str == null || str == ""

    /** True if [str] is neither null nor an empty string. */
    fun isNotNullOrEmpty(str: String?): Boolean = !isNullOrEmpty(str)

    /**
     * A random value: eight base64 characters of six crypto-safe random bytes, followed by [timestamp], the
     * current time in milliseconds as the instance the value is for reports it.
     */
    fun safeRandomVal(timestamp: Long): String {
        // The first six bytes of a random UUID are all random, drawn from the platform's secure generator.
        val value = Uuid.random().toByteArray().copyOf(6)
        return Base64.Default.encode(value) + timestamp
    }

    /**
     * True if [request] carries a timestamp older than [dropAgeHours] hours at [nowMs], the current time as the
     * instance that stamped the request reports it. A request without a readable timestamp, or a drop age that
     * is not positive, never counts as too old.
     */
    fun isRequestTooOld(request: String, dropAgeHours: Int, nowMs: Long, messagePrefix: String, L: ModuleLog): Boolean {
        if (dropAgeHours <= 0) {
            L.v("$messagePrefix isRequestTooOld, No request drop age set. Request will bypass age checks")
            return false
        }

        // starting index
        val timestampStartIndex = request.indexOf("&timestamp=")
        if (timestampStartIndex == -1) {
            L.w("$messagePrefix isRequestTooOld, No timestamp in request")
            return false
        }

        // starting index +11 gets to the end of the tag and then +13 to get timestamp
        val timestampText = request.substring(timestampStartIndex + 11, minOf(timestampStartIndex + 24, request.length))
        val requestTimestampMs = timestampText.takeIf { it.length == 13 }?.toLongOrNull()
        if (requestTimestampMs == null) {
            L.w("$messagePrefix isRequestTooOld, Timestamp is not long")
            return false
        }

        // calculate the threshold timestamp by subtracting dropAgeHours from the current time
        val thresholdTimestampMs = nowMs - dropAgeHours * 3_600_000L // 1 hour = 3600000 milliseconds

        // check if the request's timestamp is older than the threshold
        val result = requestTimestampMs < thresholdTimestampMs
        if (result) {
            val message = formatTimeDifference(thresholdTimestampMs - requestTimestampMs)
            L.v("$messagePrefix isRequestTooOld, This request is $message older than acceptable time frame")
        }
        return result
    }

    /** Describes [differenceMs] in its largest whole unit, from months down to milliseconds. */
    fun formatTimeDifference(differenceMs: Long): String {
        val seconds = differenceMs / 1000
        val minutes = seconds / 60
        val hours = minutes / 60
        val days = hours / 24
        val months = days / 30

        return when {
            months > 0 -> "$months month(s) and ${days % 30} day(s)"
            days > 0 -> "$days day(s) and ${hours % 24} hour(s)"
            hours > 0 -> "$hours hour(s)"
            minutes > 0 -> "$minutes minute(s)"
            seconds > 0 -> "$seconds second(s)"
            else -> "$differenceMs millisecond(s)"
        }
    }

    /**
     * Takes the value between [startStr] and the next [endStr] out of [data]. For example
     * `extractValueFromString("hey&a=b&c", "&a=", "&")` returns `("hey&c", "b")`.
     *
     * @return [data] without [startStr] and the value, paired with the value; or [data] paired with
     *   null when [startStr] does not occur in it
     */
    fun extractValueFromString(data: String, startStr: String, endStr: String): Pair<String, String?> {
        var startingIndex = data.indexOf(startStr)
        if (startingIndex == -1) {
            return data to null
        }

        // capture first part without starting str
        val initialPart = data.substring(0, startingIndex)
        // end of starting string
        startingIndex += startStr.length
        // check if ending string exists
        val endingStrIndex = data.indexOf(endStr, startingIndex)

        // the string we are looking for is at the end
        if (endingStrIndex == -1) {
            return initialPart to data.substring(startingIndex)
        }
        return initialPart + data.substring(endingStrIndex) to data.substring(startingIndex, endingStrIndex)
    }

    /**
     * Splits [request] into its `key=value` parameters, in their order. Entries that are not
     * exactly one key and one value are skipped with a warning.
     */
    fun splitIntoParams(request: String?, L: ModuleLog): Map<String, String> {
        val params = LinkedHashMap<String, String>()
        if (request.isNullOrEmpty()) {
            return params
        }
        for (entry in request.splitDroppingTrailingEmpty("&")) {
            val parts = entry.splitDroppingTrailingEmpty("=")
            if (parts.size != 2) {
                L.w("splitIntoParams, Param entry can't be split: [$entry]")
                continue
            }
            params[parts[0]] = parts[1]
        }
        return params
    }

    /** Joins [params] into a request string, the reverse of [splitIntoParams]. */
    fun combineParamsIntoRequest(params: Map<String, String>): String =
        params.entries.joinToString("&") { it.key + "=" + it.value }
}

/** Splits as java.lang.String.split does: empty strings at the end are left out. */
internal fun String.splitDroppingTrailingEmpty(delimiter: String): List<String> =
    split(delimiter).dropLastWhile { it.isEmpty() }

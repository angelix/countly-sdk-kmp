// Applies the SDK's internal limits to recorded data: truncates keys, values and stack trace lines,
// limits the number of segmentation entries and breadcrumbs, and removes reserved keys and values of
// types the SDK does not send. Each cut records its health check log code.
package ly.count.kmp.sdk

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject

internal object UtilsInternalLimits {
    /**
     * This function is intended to be used to truncate the length of a key to a certain limit.
     * It is used to ensure that the key length does not exceed the limit set by the SDK.
     * If the key length exceeds the limit, the key is truncated to the limit.
     * If the key length is less than or equal to the limit, the key is returned as is.
     * Used truncate method is substring. from 0 to limit.
     * ```
     * Intended to be used for those:
     * - event names
     * - view names
     * - custom trace key name (APM)
     * - custom metric key (APM)
     * - segmentation key (for all features)
     * - custom user property
     * - custom user property keys that are used for property modifiers (mul, push, pull, set, increment, etc)
     * ```
     *
     * @param key to truncate
     * @param limit to truncate to
     * @param L logger
     * @return truncated key
     */
    fun truncateKeyLength(key: String, limit: Int, L: ModuleLog, tag: String): String =
        truncateString(key, limit, L, "$tag: [UtilsSdkInternalLimits] truncateKeyLength", "w201")

    /**
     * Limits the size of all values in our key-value pairs.
     * "Value" fields include:
     * ```
     * - segmentation value in case of strings (for all features)
     * - custom user property string value
     * - user profile named key (username, email, etc) string values. Except the "picture" field, which has a limit of 4096 chars
     * - custom user property modifier string values. For example, for modifiers like "push," "pull," "setOnce", etc.
     * - breadcrumb text
     * - manual feedback widget reporting fields (reported as an event)
     * - rating widget response (reported as an event)
     * ```
     *
     * @param value to truncate
     * @param limit to truncate to
     * @param L logger
     * @return truncated value
     */
    fun truncateValueSize(value: String, limit: Int, L: ModuleLog, tag: String): String =
        truncateString(value, limit, L, "$tag: [UtilsSdkInternalLimits] truncateValueSize", "w202")

    /**
     * Cuts a string to the limit with a warning, and records the given health check log code when it was cut.
     *
     * @param value the string to cut
     * @param limit the maximum length
     * @param L logger
     * @param tag tag to use in logs
     * @param logCode the log code of the cut, or null to record none
     * @return the string, cut to the limit when it was longer
     */
    private fun truncateString(value: String, limit: Int, L: ModuleLog, tag: String, logCode: String?): String {
        if (value.isEmpty()) {
            L.d("$tag, value is empty, returning")
            return value
        }

        if (value.length > limit) {
            val truncatedValue = value.substring(0, limit)
            L.w("$tag, Value length exceeds limit of $limit characters. Truncating value to $limit characters. Truncated to $truncatedValue")
            if (logCode != null) {
                L.trackLogCode(logCode)
            }
            return truncatedValue
        }
        return value
    }

    /**
     * This function is intended to be used with truncating map keys
     * Uses truncateKeyLength to truncate keys in a map to a certain limit.
     *
     * @param map to truncate keys
     * @param limit to truncate keys to
     * @param L logger
     * @param T type of map value
     */
    fun <T> truncateSegmentationKeys(map: MutableMap<String, T>?, limit: Int, L: ModuleLog, tag: String) {
        if (map == null) {
            L.d("$tag: [UtilsSdkInternalLimits] truncateMapKeys, map is null, returning")
            return
        }

        if (map.isEmpty()) {
            L.d("$tag: [UtilsSdkInternalLimits] truncateMapKeys, map is empty, returning")
            return
        }

        L.v("$tag: [UtilsSdkInternalLimits] truncateMapKeys, map:[$map]")

        // Replacing keys in a map is not safe, so we create a new map and put them after
        val gonnaReplace = LinkedHashMap<String, T>()
        val gonnaRemove = ArrayList<String>()

        for ((key, value) in map) {
            val truncatedKey = truncateKeyLength(key, limit, L, tag)
            if (truncatedKey != key) {
                // add truncated key
                gonnaReplace[truncatedKey] = value
                // remove not truncated key
                gonnaRemove.add(key)
            }
        }

        for (key in gonnaRemove) {
            map.remove(key)
        }

        map.putAll(gonnaReplace)
    }

    /**
     * Truncates the keys and the string values of [segmentation] to the limits of [limitsConfig],
     * and removes values of types the SDK does not send. Entries whose key was truncated move to the
     * end of the map.
     */
    fun truncateSegmentationKeysValues(segmentation: MutableMap<String, Any?>, limitsConfig: ConfigSdkInternalLimits, L: ModuleLog, tag: String) {
        L.v("$tag: [UtilsSdkInternalLimits] truncateMapKeys, segmentation:[$segmentation]")
        // Replacing keys in a map is not safe, so we create a new map and put them after
        val iterator = segmentation.entries.iterator()
        val gonnaReplace = LinkedHashMap<String, Any?>()

        while (iterator.hasNext()) {
            val entry = iterator.next()
            val truncatedKey = truncateKeyLength(entry.key, limitsConfig.maxKeyLength!!, L, tag)
            var value = entry.value

            if (!isSupportedDataType(value)) {
                L.w("$tag: [UtilsSdkInternalLimits] truncateSegmentationKeysValues, removing the value of an unsupported type, key:[${entry.key}] type:[${typeName(value)}]")
                L.trackLogCode("w206")
                iterator.remove()
                continue
            }

            if (value is String) {
                value = truncateValueSize(value, limitsConfig.maxValueSize!!, L, tag)
            }

            if (truncatedKey != entry.key) {
                iterator.remove() // Removes the current entry from the original map
                gonnaReplace[truncatedKey] = value // Store the new entry to be replaced later
            } else if (value is String && value != entry.value) {
                entry.setValue(value) // Update value directly
            }
        }

        segmentation.putAll(gonnaReplace)
    }

    /**
     * Removes unsupported data types and applies following internal limits to the provided segmentation map:
     * - max key length
     * - max value size
     * - max number of keys
     *
     * The limits of [limitsConfig] must be set, as they are once the SDK is initialized.
     *
     * @param segmentation segmentation map to apply limits to
     * @param limitsConfig limits configuration
     * @param L logger
     * @param tag tag to use in logs
     */
    fun applySdkInternalLimitsToSegmentation(segmentation: MutableMap<String, Any?>, limitsConfig: ConfigSdkInternalLimits, L: ModuleLog, tag: String) {
        if (segmentation.isEmpty()) {
            L.d("$tag: [UtilsSdkInternalLimits] applySdkInternalLimitsToSegmentation, map is empty, returning")
            return
        }

        truncateSegmentationKeysValues(segmentation, limitsConfig, L, tag)
        truncateSegmentationValues(segmentation, limitsConfig.maxSegmentationValues!!, tag, L)
    }

    /**
     * Applies the following internal limits to the provided breadcrumbs:
     * - max value size
     * - max number of breadcrumbs
     *
     * @param breadcrumbs breadcrumbs to apply limits to, oldest first
     * @param limitsConfig limits configuration
     * @param L logger
     * @param tag tag to use in logs
     */
    fun applyInternalLimitsToBreadcrumbs(breadcrumbs: MutableList<String>, limitsConfig: ConfigSdkInternalLimits, L: ModuleLog, tag: String) {
        if (breadcrumbs.isEmpty()) {
            L.d("$tag: [UtilsSdkInternalLimits] applyInternalLimitsToBreadcrumbs, breadcrumbs is empty, returning")
            return
        }

        val maxBreadcrumbCount = limitsConfig.maxBreadcrumbCount!!
        while (breadcrumbs.size > maxBreadcrumbCount) {
            val breadcrumb = breadcrumbs.removeAt(0)
            L.d("$tag: [UtilsSdkInternalLimits] applyInternalLimitsToBreadcrumbs, the breadcrumb buffer is full, dropping the oldest breadcrumb:[$breadcrumb]")
        }

        for (i in breadcrumbs.indices) {
            val breadcrumb = breadcrumbs[i]
            val truncatedBreadcrumb = truncateValueSize(breadcrumb, limitsConfig.maxValueSize!!, L, tag)
            if (truncatedBreadcrumb != breadcrumb) {
                breadcrumbs[i] = truncatedBreadcrumb
            }
        }
    }

    /**
     * Checks and transforms the provided Object if it does not
     * comply with the key count limit.
     *
     * @param segmentation segmentation that will be checked; entries over the limit are dropped from the front
     * @param maxCount max number of keys allowed
     * @param messagePrefix name of the module this function was called
     * @param L logger
     */
    fun <T> truncateSegmentationValues(segmentation: MutableMap<String, T>, maxCount: Int, messagePrefix: String, L: ModuleLog) {
        if (segmentation.size > maxCount) {
            L.trackLogCode("w203")
        }

        val iterator = segmentation.entries.iterator()
        while (iterator.hasNext() && segmentation.size > maxCount) {
            val key = iterator.next().key
            L.w("$messagePrefix, Value exceeded the maximum segmentation count key:[$key]")
            iterator.remove()
        }
    }

    /**
     * Used to remove reserved keys from segmentation map
     *
     * @param segmentation the map to remove the keys from
     * @param reservedKeys the keys the SDK uses itself
     * @param messagePrefix name of the module this function was called
     * @param L logger
     */
    fun removeReservedKeysFromSegmentation(segmentation: MutableMap<String, Any?>, reservedKeys: Array<String?>, messagePrefix: String, L: ModuleLog) {
        for (rKey in reservedKeys) {
            if (rKey != null && segmentation.containsKey(rKey)) {
                L.w("$messagePrefix provided segmentation contains protected key [$rKey]")
                L.trackLogCode("w700")
                segmentation.remove(rKey)
            }
        }
    }

    /**
     * Removes entries with an empty key or a value of an unsupported type, and the unsupported
     * elements of list and JSON array values.
     *
     * @param data the map to clean
     * @param L logger
     * @return returns true if any entry had been removed
     */
    fun removeUnsupportedDataTypes(data: MutableMap<String, Any?>, L: ModuleLog): Boolean {
        val removedKeys = StringBuilder()
        val gonnaReplace = LinkedHashMap<String, Any?>()

        val iterator = data.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            // a map from Java code can hold a null key
            val key: String? = entry.key
            // a remote config array reaches the app as a kotlinx JsonArray: it goes as the JSON array it holds
            val value = entry.value.let { if (it is JsonArray) JSONObject.wrap(it) else it }

            if (key.isNullOrEmpty() || !isSupportedDataType(value)) {
                // found unsupported data type or null key or value, removing
                iterator.remove()
                L.trackLogCode(if (key.isNullOrEmpty()) "w700" else "w206")
                removedKeys.append("key:[").append(key).append("] value:[").append(value).append("] type:[").append(typeName(value)).append("] ,")
            } else if (value is List<*>) {
                val list = ArrayList(value)
                var i = 0
                while (i < list.size) {
                    val element = list[i]
                    if (!isSupportedDataTypeBasic(element)) {
                        removedKeys.append("from_list").append(list).append("index:[").append(i).append("] value:[").append(element).append("] type:[").append(typeName(element)).append("] ,")
                        L.trackLogCode("w206")
                        list.removeAt(i)
                    } else {
                        i++
                    }
                }
                gonnaReplace[key] = list
            } else if (value is JSONArray) {
                var i = 0
                while (i < value.length()) {
                    val element = value.opt(i)
                    if (!isSupportedDataTypeBasic(element)) {
                        removedKeys.append("from_list").append(value).append("index:[").append(i).append("] value:[").append(element).append("] type:[").append(typeName(element)).append("] ,")
                        L.trackLogCode("w206")
                        value.remove(i)
                    } else {
                        i++
                    }
                }
                gonnaReplace[key] = value
            }
        }

        val removedKeysStr = removedKeys.toString()
        data.putAll(gonnaReplace)
        if (removedKeysStr.isNotEmpty()) {
            L.w("[UtilsInternalLimits] removeUnsupportedDataTypes, removed $removedKeysStr from the provided data map.")
        }

        return removedKeysStr.isNotEmpty()
    }

    /**
     * Truncates the provided stack trace to the specified limit per line and returns the truncated stack trace.
     *
     * @param stackTrace the stack trace to truncate
     * @param maxStackTraceLineLength the maximum length of each line in the stack trace
     * @param tag the tag to use in logs
     * @param L the logger
     * @return the truncated stack trace
     */
    fun applyInternalLimitsToStackTraces(stackTrace: String, maxStackTraceLineLength: Int, tag: String, L: ModuleLog): String {
        val sb = StringBuilder(stackTrace.length)
        var cutLineCount = 0
        val stackTraceLines = stackTrace.splitDroppingTrailingEmpty("\n")

        for (i in stackTraceLines.indices) {
            val truncatedLine = stackTraceLines[i].take(maxStackTraceLineLength)
            if (i != 0) {
                sb.append('\n')
            }
            sb.append(truncatedLine)
            if (truncatedLine.length != stackTraceLines[i].length) {
                cutLineCount++
            }
        }

        //one warning for the whole trace, as a trace may hold hundreds of long lines
        if (cutLineCount > 0) {
            L.w("$tag, $cutLineCount stack trace lines exceed the limit of $maxStackTraceLineLength characters. Truncating them to $maxStackTraceLineLength characters.")
            L.trackLogCode("w205")
        }

        return sb.toString()
    }

    private fun isSupportedDataTypeBasic(value: Any?): Boolean =
        (value is String || value is Int || value is Double || value is Boolean || value is Float || value is Long) && !isNonFiniteNumber(value)

    /** Whether [value] is a NaN or infinite number, which JSON can not hold: a Double, a Float or a kotlinx JSON number. */
    private fun isNonFiniteNumber(value: Any?): Boolean = when (value) {
        is Double -> !value.isFinite()
        is Float -> !value.isFinite()
        is JsonPrimitive -> !value.isString && value.doubleOrNull?.isFinite() == false
        else -> false
    }

    /**
     * This function currently validates below segmentations:
     * - Event segmentations (custom ones not internal keys)
     * - Crash segmentations
     * - View segmentations
     * - User profile custom properties
     * - User profile custom properties modifiers
     * - Feedback widgets' results
     * This function also removes unsupported data types inside the collections
     *
     * An array is supported when it is an IntArray, LongArray, DoubleArray, FloatArray or BooleanArray,
     * or an Array whose elements are all null or of a supported basic type.
     * A NaN or infinite number, which JSON can not hold, is not supported, nor is an array or a list holding one.
     *
     * @param value to check
     * @return true if the value is a supported data type
     */
    fun isSupportedDataType(value: Any?): Boolean = when (value) {
        is IntArray, is LongArray, is BooleanArray -> true
        is DoubleArray -> value.all { it.isFinite() }
        is FloatArray -> value.all { it.isFinite() }
        is Array<*> -> value.all { it == null || isSupportedDataTypeBasic(it) }
        is List<*> -> value.none(::isNonFiniteNumber)
        is JSONArray -> true
        else -> isSupportedDataTypeBasic(value)
    }

    private fun typeName(value: Any?): String = if (value == null) "null" else value::class.simpleName ?: "unknown"
}

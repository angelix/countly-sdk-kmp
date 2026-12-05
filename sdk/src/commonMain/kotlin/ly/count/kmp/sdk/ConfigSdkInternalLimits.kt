// The limits the SDK applies to the data it records: key and value lengths, the number of
// segmentation entries and breadcrumbs, and the size of stack traces. Part of the SDK's config.
package ly.count.kmp.sdk

/**
 * Limits the SDK applies to recorded data. Data over a limit is truncated or dropped, as each setter
 * describes. A limit that is not set uses the SDK's default.
 */
public class ConfigSdkInternalLimits {
    // SDK internal limits. Null means the SDK default applies.
    internal var maxKeyLength: Int? = null
    internal var maxValueSize: Int? = null
    internal var maxValueSizePicture: Int = 4096
    internal var maxSegmentationValues: Int? = null
    internal var maxBreadcrumbCount: Int? = null
    internal var maxStackTraceLinesPerThread: Int? = null
    internal var maxStackTraceLineLength: Int? = null
    internal var maxStackTraceThreadCount: Int = 50

    /**
     * Copies every limit onto this object. Each Countly instance keeps its own limits, seeded from
     * the developer's config, because the server behaviour settings resolve these values per instance
     * and two instances may be configured from one CountlyConfig.
     *
     * ADDING A FIELD ABOVE MEANS ADDING IT HERE. `ConfigSdkInternalLimitsFieldsTests` reflects over the
     * declared fields and fails if one is missed, so a forgotten field cannot ship silently.
     */
    internal fun copyFrom(other: ConfigSdkInternalLimits) {
        maxKeyLength = other.maxKeyLength
        maxValueSize = other.maxValueSize
        maxValueSizePicture = other.maxValueSizePicture
        maxSegmentationValues = other.maxSegmentationValues
        maxBreadcrumbCount = other.maxBreadcrumbCount
        maxStackTraceLinesPerThread = other.maxStackTraceLinesPerThread
        maxStackTraceLineLength = other.maxStackTraceLineLength
        maxStackTraceThreadCount = other.maxStackTraceThreadCount
    }

    /**
     * Raises any set limit below 1 to 1. Called after the server behaviour settings have been applied,
     * so a server sending a nonsensical limit can not make the SDK truncate everything to nothing. A
     * limit that was never set stays unset, because null means "use the SDK default", not "clamp me to 1".
     */
    internal fun clampToMinimums() {
        maxKeyLength = maxKeyLength?.coerceAtLeast(1)
        maxValueSize = maxValueSize?.coerceAtLeast(1)
        maxSegmentationValues = maxSegmentationValues?.coerceAtLeast(1)
        maxBreadcrumbCount = maxBreadcrumbCount?.coerceAtLeast(1)
        maxStackTraceLinesPerThread = maxStackTraceLinesPerThread?.coerceAtLeast(1)
        maxStackTraceLineLength = maxStackTraceLineLength?.coerceAtLeast(1)
        maxValueSizePicture = maxValueSizePicture.coerceAtLeast(1)
    }

    /**
     * Sets how many segmentation values can be recorded when recording an event or view.
     * Values exceeding this count will be ignored. The default value is 100 developer entries.
     *
     * @param maxSegmentationValues to set
     * @return Returns the same config object for convenient linking
     */
    public fun setMaxSegmentationValues(maxSegmentationValues: Int): ConfigSdkInternalLimits {
        this.maxSegmentationValues = maxSegmentationValues
        return this
    }

    /**
     * Set the maximum amount of breadcrumbs that can be recorded.
     * After exceeding the limit, the oldest values will be removed.
     * Default value is 100.
     *
     * @param maxBreadcrumbCount to set
     * @return Returns the same config object for convenient linking
     */
    public fun setMaxBreadcrumbCount(maxBreadcrumbCount: Int): ConfigSdkInternalLimits {
        this.maxBreadcrumbCount = maxBreadcrumbCount
        return this
    }

    /**
     * Set the maximum key length for keys used internally. This affects things like: event names, view names,
     * custom trace key name (APM), custom metric key (APM), segmentation keys, custom user property keys, custom user property keys
     * that are used for property modifiers (mul, push, pull, set, increment, etc)
     * Default value is 128.
     *
     * @param maxKeyLength to set
     * @return Returns the same config object for convenient linking
     */
    public fun setMaxKeyLength(maxKeyLength: Int): ConfigSdkInternalLimits {
        this.maxKeyLength = maxKeyLength
        return this
    }

    /**
     * Set the maximum value size for values used internally.
     * - segmentation value in case of strings (for all features)
     * - custom user property string value
     * - user profile named key (username, email, etc) string values. Except "picture" field, that has a limit of 4096 chars
     * - custom user property modifier string values. For example, for modifiers like "push", "pull", "setOnce", etc.
     * - breadcrumb text
     * - manual feedback widget reporting fields (reported as event)
     * - rating widget response (reported as event)
     * Default value is 256.
     * If those values exceed the set limit, they will be truncated.
     *
     * @param maxValueSize to set
     * @return Returns the same config object for convenient linking
     */
    public fun setMaxValueSize(maxValueSize: Int): ConfigSdkInternalLimits {
        this.maxValueSize = maxValueSize
        return this
    }

    /**
     * Set the maximum size of the user profile picture URL or path, which is not covered by
     * [setMaxValueSize] because a picture URL is regularly longer than any other value.
     * Default value is 4096.
     * If the picture value exceeds the set limit, it will be truncated.
     *
     * @param maxValueSizePicture to set
     * @return Returns the same config object for convenient linking
     */
    public fun setMaxValueSizePicture(maxValueSizePicture: Int): ConfigSdkInternalLimits {
        this.maxValueSizePicture = maxValueSizePicture
        return this
    }

    /**
     * Set the maximum amount of stack trace lines that can be recorded per thread.
     * Default value is 30.
     *
     * @param maxStackTraceLinesPerThread to set
     * @return Returns the same config object for convenient linking
     */
    public fun setMaxStackTraceLinesPerThread(maxStackTraceLinesPerThread: Int): ConfigSdkInternalLimits {
        this.maxStackTraceLinesPerThread = maxStackTraceLinesPerThread
        return this
    }

    /**
     * Set the maximum length of a stack trace line. Longer lines are truncated.
     * Default value is 200.
     *
     * @param maxStackTraceLineLength to set
     * @return Returns the same config object for convenient linking
     */
    public fun setMaxStackTraceLineLength(maxStackTraceLineLength: Int): ConfigSdkInternalLimits {
        this.maxStackTraceLineLength = maxStackTraceLineLength
        return this
    }
}

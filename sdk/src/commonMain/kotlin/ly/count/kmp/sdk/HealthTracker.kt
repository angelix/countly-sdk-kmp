// What the SDK reports to the health check: warnings and errors it logged, the last failed request,
// request queue backoffs, method usage and log codes.
package ly.count.kmp.sdk

/** Counts what the next health check reports. */
internal interface HealthTracker {
    fun logWarning()

    fun logError()

    /** Keeps [statusCode] and [errorResponse] as the last failed request. */
    fun logFailedNetworkRequest(statusCode: Int, errorResponse: String?)

    /** Counts a backoff of the request queue and extends the current run of backoffs in a row. */
    fun logBackoffRequest()

    /** Ends the current run of backoffs in a row. */
    fun logConsecutiveBackoffRequest()

    /**
     * Counts one call of a method for the health check "fu" map, under its feature area ("sessions",
     * "events", "views", "crashes") and method name. A call the SDK made by itself carries the ":a"
     * suffix, for example "begin:a". Nothing is counted while consent is required and the area's
     * feature has no consent, or while an automatic crash is reported.
     */
    fun recordUsage(area: String, method: String)

    /** Counts one occurrence of a log code for the health check "lc" map, a level letter and three digits such as "w740". */
    fun recordLogCode(code: String)

    /**
     * Counts [count] occurrences of a log code at once, for a condition that several items met
     * together, such as requests dropped from the queue in one go.
     */
    fun recordLogCode(code: String, count: Int)

    /**
     * Counts one occurrence of a log code that a public method of a feature [area] records. Like
     * [recordUsage], nothing is counted while consent is required and the area's feature has no consent.
     */
    fun recordLogCode(code: String, area: String)

    /**
     * Makes every counting call ignore its call until crash reporting starts again, so reporting an
     * automatically detected crash never calls into the health check counters.
     */
    fun stopRecordingForCrash()

    /** Sets every counter back and removes the stored counters. */
    fun clearAndSave()

    /** Stores the counters, so the next run reports them if this one does not. */
    fun saveState()
}

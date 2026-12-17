// The data of one crash report: its stack trace, segmentation, breadcrumbs, device metrics and whether it was fatal.
// The global crash filter sees it and may change any of it. The report then tells the server which fields the filter
// changed.
package ly.count.kmp.sdk

/**
 * This class is used to store crash data.
 */
public class CrashData internal constructor(
    private var stackTrace: String,
    private var crashSegmentation: MutableMap<String, Any?>,
    private var breadcrumbs: MutableList<String>,
    private var crashMetrics: MutableMap<String, Any?>,
    private var fatal: Boolean,
) {
    /**
     * 0 - stackTrace
     * 1 - crashSegmentation
     * 2 - breadcrumbs
     * 3 - crashMetrics
     * 4 - fatal
     */
    private val checksums = calculateChecksums()
    private val changedFields = BooleanArray(checksums.size)

    /**
     * Get the stack trace of the crash.
     *
     * @return the stack trace of the crash.
     */
    public fun getStackTrace(): String = stackTrace

    /**
     * Set the stack trace of the crash. A null stack trace is ignored.
     *
     * @param stackTrace the stack trace of the crash.
     */
    public fun setStackTrace(stackTrace: String?) {
        if (stackTrace != null) {
            this.stackTrace = stackTrace
        }
    }

    /**
     * Get metrics of a crash
     *
     * In the Swift API that Kotlin's Swift export generates, calling this ends the app: Swift export can not hand a
     * map that can be changed to Swift. A crash filter written in Swift reads the Swift package's `metrics`, or
     * `crashMetricsKeys` and the `crashMetricsValue` of each.
     *
     * @return the metrics of the crash, which can be changed in place
     */
    public fun getCrashMetrics(): MutableMap<String, Any?> = crashMetrics

    /**
     * Set metrics of a crash. Null metrics are ignored.
     *
     * @param crashMetrics of a crash, which are copied
     */
    public fun setCrashMetrics(crashMetrics: Map<String, Any?>?) {
        if (crashMetrics != null) {
            this.crashMetrics = crashMetrics.toMutableMap()
        }
    }

    /**
     * Get whether crash is fatal
     *
     * @return fatal info of a crash
     */
    public fun getFatal(): Boolean = fatal

    /**
     * Set whether crash is fatal
     *
     * @param fatal info
     */
    public fun setFatal(fatal: Boolean) {
        this.fatal = fatal
    }

    /**
     * Get the breadcrumbs of the crash.
     *
     * @return the breadcrumbs of the crash, each followed by a new line.
     */
    internal fun getBreadcrumbsAsString(): String {
        val breadcrumbsString = StringBuilder()

        for (breadcrumb in breadcrumbs) {
            breadcrumbsString.append(breadcrumb).append("\n")
        }

        return breadcrumbsString.toString()
    }

    /**
     * Get the segmentation of the crash.
     *
     * In the Swift API that Kotlin's Swift export generates, calling this ends the app: Swift export can not hand a
     * map that can be changed to Swift. A crash filter written in Swift reads the Swift package's `segmentation`, or
     * `crashSegmentationKeys` and the `crashSegmentationValue` of each.
     *
     * @return the segmentation of the crash, which can be changed in place
     */
    public fun getCrashSegmentation(): MutableMap<String, Any?> = crashSegmentation

    /**
     * Set the segmentation of the crash. A null segmentation is ignored.
     *
     * @param crashSegmentation the segmentation of the crash, which is copied.
     */
    public fun setCrashSegmentation(crashSegmentation: Map<String, Any?>?) {
        if (crashSegmentation != null) {
            this.crashSegmentation = crashSegmentation.toMutableMap()
        }
    }

    /**
     * Get the breadcrumbs of the crash.
     *
     * In the Swift API that Kotlin's Swift export generates, calling this ends the app: Swift export can not hand a
     * list that can be changed to Swift. A crash filter written in Swift reads the Swift package's `breadcrumbs`, or
     * `breadcrumbList`.
     *
     * @return the breadcrumbs of the crash, oldest first, which can be changed in place
     */
    public fun getBreadcrumbs(): MutableList<String> = breadcrumbs

    /**
     * Set the breadcrumbs of the crash. Null breadcrumbs are ignored.
     *
     * @param breadcrumbs the breadcrumbs of the crash, which are copied.
     */
    public fun setBreadcrumbs(breadcrumbs: List<String>?) {
        if (breadcrumbs == null) {
            return
        }

        this.breadcrumbs = breadcrumbs.toMutableList()
    }

    /** Compares each field with the one this crash data was made with, and keeps which of them changed. */
    internal fun calculateChangedFields() {
        val checksumsNew = calculateChecksums()

        for (i in checksums.indices) {
            changedFields[i] = checksums[i] != checksumsNew[i]
        }
    }

    /**
     * The fields [calculateChangedFields] found changed, as a number: the stack trace is the highest of the five bits,
     * the fatal flag the lowest.
     */
    internal fun getChangedFieldsAsInt(): Int {
        var result = 0
        for (i in changedFields.indices.reversed()) {
            if (changedFields[i]) {
                result = result or (1 shl (changedFields.size - 1 - i))
            }
        }
        return result
    }

    private fun calculateChecksums(): Array<String> {
        // crash data belongs to no SDK instance, so its hashing logs to a silent logger
        val L = ModuleLog()
        return arrayOf(
            UtilsNetworking.sha256Hash(stackTrace, L),
            UtilsNetworking.sha256Hash(crashSegmentation.toString(), L),
            UtilsNetworking.sha256Hash(breadcrumbs.toString(), L),
            UtilsNetworking.sha256Hash(crashMetrics.toString(), L),
            UtilsNetworking.sha256Hash(fatal.toString(), L),
        )
    }
}

// The breadcrumbs an SDK instance keeps for its crash reports: the app's latest log-like records, each cut to the value
// size limit, the oldest dropped once there are as many as the breadcrumb limit allows.
package ly.count.kmp.sdk

internal class BreadcrumbHelper(private val L: ModuleLog) {
    private val logs = ArrayDeque<String>()

    /**
     * Adds [breadcrumb], cut to [valueSize] characters, dropping the oldest breadcrumbs first while there are already
     * [maxBreadcrumbs] or more. An empty breadcrumb is not added.
     */
    fun addBreadcrumb(breadcrumb: String, valueSize: Int, maxBreadcrumbs: Int) {
        if (breadcrumb.isEmpty()) {
            L.e("[BreadcrumbHelper] addBreadcrumb, Can't add a null or empty crash breadcrumb")
            return
        }

        val truncatedBreadcrumb = UtilsInternalLimits.truncateValueSize(breadcrumb, valueSize, L, "[BreadcrumbHelper] addBreadcrumb")

        //a limit lowered since the last breadcrumb drops every oldest one beyond it
        while (logs.size >= maxBreadcrumbs) {
            L.d("[BreadcrumbHelper] addBreadcrumb, Breadcrumb amount limit exceeded, deleting the oldest one")
            logs.removeFirst()
        }
        logs.addLast(truncatedBreadcrumb)
    }

    /** The breadcrumbs, oldest first. */
    fun getBreadcrumbs(): List<String> = logs

    fun clearBreadcrumbs() {
        logs.clear()
    }
}

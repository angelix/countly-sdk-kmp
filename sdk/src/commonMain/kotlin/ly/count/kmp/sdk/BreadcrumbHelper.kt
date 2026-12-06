// The breadcrumbs an SDK instance keeps for its crash reports: the app's latest log-like records, each cut to the value
// size limit, the oldest dropped once there are as many as the breadcrumb limit allows.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

internal class BreadcrumbHelper(private val L: ModuleLog) {
    //a crash report copies the breadcrumbs on the crashing thread, while the app may be adding one on another
    private val lock = SynchronizedObject()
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

        var dropped = 0
        synchronized(lock) {
            //a limit lowered since the last breadcrumb drops every oldest one beyond it
            while (logs.size >= maxBreadcrumbs) {
                logs.removeFirst()
                dropped++
            }
            logs.addLast(truncatedBreadcrumb)
        }
        repeat(dropped) {
            L.d("[BreadcrumbHelper] addBreadcrumb, Breadcrumb amount limit exceeded, deleting the oldest one")
        }
    }

    /** A copy of the breadcrumbs, oldest first. */
    fun getBreadcrumbs(): List<String> = synchronized(lock) { logs.toList() }

    fun clearBreadcrumbs() {
        synchronized(lock) {
            logs.clear()
        }
    }
}

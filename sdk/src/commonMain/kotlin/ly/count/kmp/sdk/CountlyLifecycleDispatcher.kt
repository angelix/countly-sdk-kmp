// The single process-wide bridge between the platform's lifecycle and the SDK's instances. The platform reports the
// app's screens starting, resuming, stopping and going away, and the device's orientation changing; the dispatcher
// passes each report to every instance that joined it. It also counts the started screens, so that an instance
// joining while the app is in the foreground starts from the right count.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.concurrent.Volatile

/**
 * Passes the platform's lifecycle reports to the instances that joined. The instance list is replaced as a whole,
 * never changed in place, so a report reaches the instances of one snapshot however a teardown on another thread
 * changes the list meanwhile. Each instance decides under its own lock whether it still takes reports, so a report
 * never reaches an instance in the middle of its teardown. A start or stop carries the joining it was counted for:
 * an instance that left and joined again in between started from a count that holds it already, and drops it.
 */
internal object CountlyLifecycleDispatcher {
    /**
     * Makes each change of the screen count atomic with taking the snapshot of the instances to report it to, and
     * an instance joining atomic with reading the count: an instance either is in the snapshot and hears the report,
     * or has the report in the count it started from, never both and never neither. Held only for the count and the
     * list, never while an instance hears a report.
     */
    private val stateLock = SynchronizedObject()

    @Volatile
    private var instances: List<Countly> = emptyList()

    /** How many screens are started; guarded by [stateLock]. */
    private var startedScreenCount = 0

    /**
     * True when the platform reports the lifecycle from before any screen could have started, so that
     * [startedScreenCount] is the exact number of started screens. A late start of the reports has missed screens.
     */
    @Volatile
    private var countExact = false

    /**
     * Counts the started screens from zero again, as the platform starts reporting the lifecycle. [exact] when no
     * screen can have started before the reports did.
     */
    fun restartCount(exact: Boolean) {
        synchronized(stateLock) {
            startedScreenCount = 0
            countExact = exact
        }
    }

    /**
     * Adds [cly] to the instances that hear the reports. When the count is exact, the instance's own count starts from
     * it, in the same step as joining: a stop reported right after joining then finds the screen it stops counted.
     * Joining again changes nothing.
     *
     * @return the number of started screens, or -1 when the count is not exact
     */
    fun register(cly: Countly): Int = synchronized(stateLock) {
        if (cly !in instances) {
            instances = instances + cly
            cly.lifecycleRegistration = Any()
            if (countExact) {
                cly.seedActivityCount(startedScreenCount)
            }
        }
        if (countExact) startedScreenCount else -1
    }

    /** Takes [cly] out of the instances that hear the reports. */
    fun deregister(cly: Countly) {
        synchronized(stateLock) {
            instances = instances - cly
            cly.lifecycleRegistration = null
        }
    }

    /** Reports that [screen] started; null when the platform has no name for the app's screens. */
    fun screenStarted(screen: AppScreen?) {
        val toNotify = synchronized(stateLock) {
            startedScreenCount++
            registrations()
        }
        for ((cly, registration) in toNotify) {
            cly.dispatchScreenStarted(screen, registration)
        }
    }

    /** Each instance with the joining a report counted now is for. Call while holding [stateLock]. */
    private fun registrations(): List<Pair<Countly, Any?>> = instances.map { it to it.lifecycleRegistration }

    /** Reports that [screen] came to the front. */
    fun screenResumed(screen: AppScreen) {
        for (cly in instances) {
            cly.dispatchScreenResumed(screen)
        }
    }

    /** Reports that [screen] stopped; null when the platform has no name for the app's screens. */
    fun screenStopped(screen: AppScreen?) {
        val toNotify = synchronized(stateLock) {
            if (startedScreenCount > 0) {
                startedScreenCount--
            }
            registrations()
        }
        for ((cly, registration) in toNotify) {
            cly.dispatchScreenStopped(screen, registration)
        }
    }

    /** Reports that [screen] went away. */
    fun screenDestroyed(screen: AppScreen) {
        for (cly in instances) {
            cly.dispatchScreenDestroyed(screen)
        }
    }

    /** Reports that the device's orientation changed to [orientation]: 1 for portrait, 2 for landscape, as Android's. */
    fun orientationChanged(orientation: Int) {
        for (cly in instances) {
            cly.dispatchOrientationChanged(orientation)
        }
    }
}

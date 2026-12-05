// Feeds the lifecycle dispatcher from Android: the Application's activity callbacks and its configuration changes,
// through one registration for the whole process. It also keeps the activity the lifecycle last reported, which init
// hands to the modules when the app gives no initial activity.
package ly.count.kmp.sdk

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks
import android.content.res.Configuration
import android.os.Bundle
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import java.lang.ref.WeakReference
import kotlin.concurrent.Volatile

internal object AndroidLifecycleBridge : Application.ActivityLifecycleCallbacks, ComponentCallbacks {
    private val registrationLock = SynchronizedObject()

    /** The Application the callbacks are registered on; a test framework may create a new one for each test. */
    @Volatile
    private var registeredApplication: Application? = null

    @Volatile
    private var currentActivity: WeakReference<Activity>? = null

    /**
     * Registers the callbacks on [application] once. Later calls with the same Application change nothing, and a
     * different Application takes the registration over. [fromProvider] when the init provider registers, before any
     * activity can have started, which makes the dispatcher's count of started activities exact.
     */
    fun register(application: Application, fromProvider: Boolean) {
        if (registeredApplication === application) {
            return
        }
        synchronized(registrationLock) {
            if (registeredApplication === application) {
                return
            }
            registeredApplication?.let { previous ->
                previous.unregisterActivityLifecycleCallbacks(this)
                previous.unregisterComponentCallbacks(this)
            }
            application.registerActivityLifecycleCallbacks(this)
            application.registerComponentCallbacks(this)
            registeredApplication = application
            CountlyLifecycleDispatcher.restartCount(exact = fromProvider)
        }
    }

    /** The activity the lifecycle last reported, while it is alive. */
    fun currentActivity(): Activity? = currentActivity?.get()

    private fun setCurrentActivity(activity: Activity) {
        if (currentActivity?.get() !== activity) {
            currentActivity = WeakReference(activity)
        }
    }

    private fun clearCurrentActivity(activity: Activity) {
        //a later activity replaced it already
        if (currentActivity?.get().let { it != null && it !== activity }) {
            return
        }
        currentActivity = null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        setCurrentActivity(activity)
    }

    override fun onActivityStarted(activity: Activity) {
        setCurrentActivity(activity)
        CountlyLifecycleDispatcher.screenStarted(appScreenOf(activity))
    }

    override fun onActivityResumed(activity: Activity) {
        setCurrentActivity(activity)
        CountlyLifecycleDispatcher.screenResumed(appScreenOf(activity))
    }

    //no module hears an activity pausing or saving its state
    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityStopped(activity: Activity) {
        CountlyLifecycleDispatcher.screenStopped(appScreenOf(activity))
    }

    override fun onActivityDestroyed(activity: Activity) {
        clearCurrentActivity(activity)
        CountlyLifecycleDispatcher.screenDestroyed(appScreenOf(activity))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        CountlyLifecycleDispatcher.orientationChanged(newConfig.orientation)
    }

    //no module hears the system running low on memory; ComponentCallbacks still requires the deprecated callback
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onLowMemory() = Unit
}

/**
 * The screen [activity] is to the SDK: its class name, and its simple name as the short name. It is shown in the
 * orientation of the activity's configuration, and stands for the same screen as another screen of the same activity.
 */
internal fun appScreenOf(activity: Activity): AppScreen = ActivityScreen(activity)

/** An activity as a screen; it holds the activity weakly, so that a screen the SDK keeps lets a closed activity go. */
private class ActivityScreen(activity: Activity) : AppScreen(activity.javaClass.name, activity.javaClass.simpleName) {
    private val activity = WeakReference(activity)

    override val orientation: Int?
        get() = activity.get()?.resources?.configuration?.orientation

    override fun sameScreenAs(other: AppScreen): Boolean {
        val shown = activity.get()
        return shown != null && other is ActivityScreen && other.activity.get() === shown
    }
}

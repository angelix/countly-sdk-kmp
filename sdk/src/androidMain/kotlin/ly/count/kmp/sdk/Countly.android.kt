// Android's lifecycle calls on an SDK instance. When the config gives the Application, the SDK hears the activities
// by itself and ignores these calls; without it, the app reports each activity's start and stop, and the
// configuration changes.
package ly.count.kmp.sdk

import android.app.Activity
import android.content.res.Configuration

/**
 * Tells the Countly SDK that an Activity has started. Since Android does not have an
 * easy way to determine when an application instance starts and stops, you must call this
 * method from every one of your Activity's onStart methods for accurate application
 * session tracking. Ignored when the config gives the Application: the SDK then hears the activities by itself.
 */
public fun Countly.onStart(activity: Activity?) {
    onStartFromApp(activity?.let { appScreenOf(it) })
}

/**
 * Tells the Countly SDK that an Activity has stopped. Since Android does not have an
 * easy way to determine when an application instance starts and stops, you must call this
 * method from every one of your Activity's onStop methods for accurate application
 * session tracking. Unbalanced calls to onStart/onStop are detected. Ignored when the config gives the Application.
 */
public fun Countly.onStop() {
    onStopFromApp()
}

/**
 * Tells the SDK that the device's configuration changed, such as its orientation. Ignored when the config gives the
 * Application.
 */
public fun Countly.onConfigurationChanged(newConfig: Configuration) {
    onConfigurationChangedFromApp(newConfig.orientation)
}

/** Does nothing: the SDK's init provider registers the lifecycle callbacks before Application.onCreate runs. */
public fun Countly.Companion.applicationOnCreate() {
}

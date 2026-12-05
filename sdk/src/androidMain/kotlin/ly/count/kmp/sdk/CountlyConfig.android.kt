// Android settings of the SDK's config: the constructors and setters that give the SDK the app's
// Context, its Application, or the activity already started when the SDK is initialised, and the activities
// automatic view tracking leaves out.
package ly.count.kmp.sdk

import android.app.Activity
import android.app.Application
import android.content.Context

/**
 * Creates a config for the app with [appKey] on the Countly server at [serverURL], reaching the app
 * through [context].
 *
 * @param context the app's Context
 * @param appKey app key for the application being tracked
 * @param serverURL URL of the Countly server to submit data to
 */
public fun CountlyConfig(context: Context, appKey: String, serverURL: String): CountlyConfig =
    CountlyConfig(appKey, serverURL).setContext(context)

/**
 * Creates a config for the app with [appKey] on the Countly server at [serverURL], reaching the app
 * through its [application].
 *
 * @param application the app's Application
 * @param appKey app key for the application being tracked
 * @param serverURL URL of the Countly server to submit data to
 */
public fun CountlyConfig(application: Application, appKey: String, serverURL: String): CountlyConfig =
    CountlyConfig(appKey, serverURL).setApplication(application)

/**
 * Android context.
 * Mandatory field, unless the application is set, in which case the application is the context.
 *
 * @return Returns the same config object for convenient linking
 */
public fun CountlyConfig.setContext(context: Context): CountlyConfig {
    platformContext = PlatformContext(context, platformContext?.application)
    return this
}

/**
 * Set the link to the application class
 *
 * @return Returns the same config object for convenient linking
 */
public fun CountlyConfig.setApplication(application: Application): CountlyConfig {
    platformContext = PlatformContext(platformContext?.explicitContext, application)
    return this
}

/**
 * Set the initial activity reference for SDK initialization.
 * This is needed for frameworks like Flutter and React Native where the host activity
 * is already started before the SDK registers its lifecycle callbacks.
 * Init hands it to the modules unless it is finishing, and clears it from the config.
 *
 * @param activity the current foreground activity
 * @return Returns the same config object for convenient linking
 */
public fun CountlyConfig.setInitialActivity(activity: Activity): CountlyConfig {
    initialScreen = InitialScreen(activity)
    return this
}

/**
 * Set which activities should be excluded from automatic view tracking
 *
 * @param exclusions activities which should be ignored
 * @return Returns the same config object for convenient linking
 * @throws IllegalArgumentException when one of the activities is null
 */
public fun CountlyConfig.setAutomaticViewTrackingExclusions(exclusions: Array<out Class<*>?>?): CountlyConfig {
    //an activity's screen is named by its class name, so the exclusions are kept by name
    automaticViewTrackingExceptions = exclusions?.map { requireNotNull(it) { "setAutomaticViewTrackingExclusions(...) does not accept 'null' activities" }.name }?.toTypedArray()
    return this
}

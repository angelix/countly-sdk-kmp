// Android settings of the SDK's config: the constructors and setters that give the SDK the app's
// Context or its Application.
package ly.count.kmp.sdk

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

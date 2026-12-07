// The configuration of push on Android, which the app gives to CountlyPush.init: the push provider it prefers, what a
// tapped notification may open, and its own handler of notification links. Ported from the Countly Android SDK's
// CountlyConfigPush.
package ly.count.kmp.sdk.messaging

import android.app.Application
import ly.count.kmp.sdk.Countly

/**
 * The configuration of push notifications, which an app gives to [CountlyPush.init]: the push provider to use, what a
 * tapped notification may start and open, and the app's own handler of notification links.
 */
public class CountlyConfigPush(internal val application: Application) {
    internal var provider: Countly.CountlyMessagingProvider? = null
    internal var allowedIntentClassNames: Set<String> = HashSet()
    internal var allowedIntentPackageNames: Set<String> = HashSet()
    internal var allowedIntentSchemes: Set<String> = HashSet()
    internal var useAdditionalIntentRedirectionChecks: Boolean = false

    internal var notificationButtonURLHandler: CountlyNotificationButtonURLHandler? = null

    /**
     * set preferred push provider
     *
     * @param provider
     * @return Returns the same push config object for convenient linking
     */
    @Synchronized
    public fun setProvider(provider: Countly.CountlyMessagingProvider?): CountlyConfigPush {
        this.provider = provider
        return this
    }

    /**
     * set allowed intent class names
     *
     * @param allowedIntentClassNames
     * @return Returns the same push config object for convenient linking
     */
    @Synchronized
    public fun setAllowedIntentClassNames(allowedIntentClassNames: List<String>): CountlyConfigPush {
        this.allowedIntentClassNames = HashSet(allowedIntentClassNames)
        return this
    }

    /**
     * set allowed intent package names
     *
     * @param allowedIntentPackageNames
     * @return Returns the same push config object for convenient linking
     */
    @Synchronized
    public fun setAllowedIntentPackageNames(allowedIntentPackageNames: List<String>): CountlyConfigPush {
        this.allowedIntentPackageNames = HashSet(allowedIntentPackageNames)
        return this
    }

    /**
     * Enable additional intent redirection checks for notification clicks. When enabled, the
     * intent's target component must match the allowed package and class names exactly (see
     * [setAllowedIntentClassNames] and [setAllowedIntentPackageNames])
     * before the notification action is dispatched. Disabled by default.
     *
     * The target class must be allow-listed explicitly even when it is in the app's own package, so
     * when this is enabled you must add each launchable target class via
     * [setAllowedIntentClassNames] (otherwise matching notification clicks are rejected).
     *
     * @return Returns the same push config object for convenient linking
     */
    @Synchronized
    public fun enableAdditionalIntentRedirectionChecks(): CountlyConfigPush {
        this.useAdditionalIntentRedirectionChecks = true
        return this
    }

    /**
     * Applies the recommended push security hardening in a single call: enables the additional
     * intent redirection checks ([enableAdditionalIntentRedirectionChecks]) and allow-lists
     * the given target activity classes ([setAllowedIntentClassNames]). Provide every
     * activity your notifications may open (fully-qualified class names); otherwise those clicks are
     * rejected. Notification links are already restricted to safe schemes by default; use
     * [setAllowedIntentSchemes] to tighten that further.
     *
     * @param allowedIntentClassNames fully-qualified activity class names the notifications may open
     * @return Returns the same push config object for convenient linking
     */
    @Synchronized
    public fun enableRecommendedSecuritySettings(allowedIntentClassNames: List<String>): CountlyConfigPush {
        enableAdditionalIntentRedirectionChecks()
        setAllowedIntentClassNames(allowedIntentClassNames)
        if (allowedIntentClassNames.isEmpty()) {
            Countly.sharedInstance().L.w("[CountlyConfigPush] enableRecommendedSecuritySettings was given an empty class allow-list; every notification click will be rejected until you provide the activities your notifications open")
        }
        return this
    }

    /**
     * Set the URI schemes that notification links are allowed to open via ACTION_VIEW. When a
     * non-empty list is provided, only links whose scheme is in the list are opened. When left
     * empty (the default), any scheme except known-dangerous ones ("file", "content", "javascript",
     * "jar", "zip", "intent", "data") is allowed, so http(s) and deep links keep working. Matched
     * case-insensitively.
     *
     * @param allowedIntentSchemes the URI schemes permitted for notification links, for example ["https", "myapp"]
     * @return Returns the same push config object for convenient linking
     */
    @Synchronized
    public fun setAllowedIntentSchemes(allowedIntentSchemes: List<String>?): CountlyConfigPush {
        this.allowedIntentSchemes = allowedIntentSchemes.orEmpty().mapTo(HashSet()) { it.lowercase() }
        return this
    }

    /**
     * set notification button URL handler
     *
     * @param notificationButtonURLHandler for handling notification button click
     * @return Returns the same push config object for convenient linking
     */
    @Synchronized
    public fun setNotificationButtonURLHandler(notificationButtonURLHandler: CountlyNotificationButtonURLHandler?): CountlyConfigPush {
        this.notificationButtonURLHandler = notificationButtonURLHandler
        return this
    }
}

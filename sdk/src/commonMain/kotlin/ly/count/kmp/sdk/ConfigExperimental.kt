// Experimental settings of the SDK's config: recording view names on views and events, and whether
// the app was visible when they were recorded.
package ly.count.kmp.sdk

/**
 * Experimental settings, reached through [CountlyConfig.experimental].
 *
 * This is an EXPERIMENTAL feature, and it can have breaking changes.
 */
public class ConfigExperimental {
    internal var viewNameRecordingEnabled: Boolean = false
    internal var visibilityTrackingEnabled: Boolean = false

    /**
     * This will enabled view name recording for previous view name for views
     * and current view name for events.
     *
     * This is an EXPERIMENTAL feature, and it can have breaking changes.
     *
     * @return ConfigExperimental instance for chaining
     */
    public fun enablePreviousNameRecording(): ConfigExperimental {
        viewNameRecordingEnabled = true
        return this
    }

    /**
     * This will enable visibility tracking for events and views.
     * This will track at the view or event creation time, if the app is in the foreground or background.
     *
     * This is an EXPERIMENTAL feature, and it can have breaking changes.
     *
     * @return ConfigExperimental instance for chaining
     */
    public fun enableVisibilityTracking(): ConfigExperimental {
        visibilityTrackingEnabled = true
        return this
    }
}

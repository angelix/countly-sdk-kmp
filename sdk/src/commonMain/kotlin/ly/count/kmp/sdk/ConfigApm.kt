// The performance monitoring options of the SDK's config: whether the app start time and the time the app spends in
// the foreground and in the background are recorded, whether the app says itself when it finished loading, and the
// time the app start is measured from when the app knows it better than the SDK.
package ly.count.kmp.sdk

/** Performance monitoring options, set through [CountlyConfig.apm]. */
public class ConfigApm {
    /** Whether to track the app start time */
    internal var trackAppStartTime: Boolean = false

    /** Whether to track the app foreground / background state */
    internal var trackForegroundBackground: Boolean = false

    /** Whether the app reports itself when it finished loading, through [ModuleAPM.Apm.setAppIsLoaded] */
    internal var appLoadedManualTrigger: Boolean = false

    /** The timestamp in milliseconds the app start is measured from, in place of the time the app's process started */
    internal var appStartTimestampOverride: Long? = null

    /**
     * Enable the recording of the app start time
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableAppStartTimeTracking(): ConfigApm {
        trackAppStartTime = true
        return this
    }

    /**
     * Enable the recording of the app foreground / background state
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableForegroundBackgroundTracking(): ConfigApm {
        trackForegroundBackground = true
        return this
    }

    /**
     * Set to manually trigger the moment when the app has finished loading
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableManualAppLoadedTrigger(): ConfigApm {
        appLoadedManualTrigger = true
        return this
    }

    /**
     * Override the app start timestamp in case you have a more precise way to measure it. The timestamp is a time
     * of the device's clock: with a timestamp offset set, it is sent moved back by the offset, as the SDK's own
     * times are.
     *
     * @param appStartTimestampOverride The timestamp to use as the app start timestamp
     * @return Returns the same config object for convenient linking
     */
    public fun setAppStartTimestampOverride(appStartTimestampOverride: Long): ConfigApm {
        this.appStartTimestampOverride = appStartTimestampOverride
        return this
    }
}

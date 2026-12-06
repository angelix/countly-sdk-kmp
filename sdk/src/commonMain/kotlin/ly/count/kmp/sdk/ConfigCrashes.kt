// The crash reporting options of the SDK's config: the global crash filter, the segmentation every crash carries,
// whether a crash report carries every thread's stack trace, and whether uncaught exceptions are reported.
package ly.count.kmp.sdk

/** Crash reporting options, set through [CountlyConfig.crashes]. */
public class ConfigCrashes {
    internal var globalCrashFilterCallback: GlobalCrashFilterCallback? = null
    internal var customCrashSegment: Map<String, Any?>? = null
    internal var recordAllThreadsWithCrash: Boolean = false
    internal var enableUnhandledCrashReporting: Boolean = false

    /**
     * @param callback the callback that will be called for each crash, allowing you to filter it
     * @return Returns the same config object for convenient linking
     */
    public fun setGlobalCrashFilterCallback(callback: GlobalCrashFilterCallback?): ConfigCrashes {
        globalCrashFilterCallback = callback
        return this
    }

    /**
     * Set custom crash segmentation which will be added to all recorded crashes
     *
     * @param crashSegment segmentation information. Accepted values are "Integer", "String", "Double", "Boolean"
     * @return Returns the same config object for convenient linking
     */
    public fun setCustomCrashSegmentation(crashSegment: Map<String, Any?>?): ConfigCrashes {
        customCrashSegment = crashSegment
        return this
    }

    /**
     * Makes every crash report carry the stack traces of the app's other threads too. Only the JVM and Android can
     * read them; on iOS a crash report carries the crashing thread's stack trace alone.
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableRecordAllThreadsWithCrash(): ConfigCrashes {
        recordAllThreadsWithCrash = true
        return this
    }

    /**
     * Call to enable uncaught crash reporting
     *
     * @return Returns the same config object for convenient linking
     */
    public fun enableCrashReporting(): ConfigCrashes {
        this.enableUnhandledCrashReporting = true
        return this
    }
}

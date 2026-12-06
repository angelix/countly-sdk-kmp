// A callback for filtering crashes by their text. No SDK call takes it: the SDK calls the global crash filter.
package ly.count.kmp.sdk

/**
 * callback for filtering crashes
 */
@Deprecated("No SDK call takes this callback. Filter crashes with GlobalCrashFilterCallback, through ConfigCrashes.setGlobalCrashFilterCallback.")
public fun interface CrashFilterCallback {
    /**
     * Callback for filtering the crash
     *
     * @param crash the crash's text
     * @return return true if the crash should not be sent to the server
     */
    public fun filterCrash(crash: String?): Boolean
}

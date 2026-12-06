// The callback through which the app sees every crash before it is reported, and can change it or keep it from being
// sent.
package ly.count.kmp.sdk

/** Sees every crash before it is reported, and can change it or keep it from being sent. */
public fun interface GlobalCrashFilterCallback {
    /**
     * Callback for filtering the crash
     *
     * @param crash happened
     * @return true if the crash should not be sent to the server
     */
    public fun filterCrash(crash: CrashData): Boolean
}

// A callback for the result of a remote config update. No SDK call takes it: the downloads report to RCDownloadCallback.
package ly.count.kmp.sdk

/** Hears the result of a remote config update. */
@Deprecated("No SDK call takes this callback any more. Use RCDownloadCallback with the remote config download calls, or register it with CountlyConfig.RemoteConfigRegisterGlobalCallback.")
public fun interface RemoteConfigCallback {
    /**
     * Called after receiving remote config update result
     *
     * @param error if is null, it means that no errors were encountered
     */
    public fun callback(error: String?)
}

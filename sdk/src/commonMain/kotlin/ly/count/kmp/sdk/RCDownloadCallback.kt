// The callback a remote config download reports its result to.
package ly.count.kmp.sdk

/** Hears how a remote config download ended. On Android and iOS it is called on the main thread. */
public fun interface RCDownloadCallback {
    /**
     * Called after a remote config download finished
     *
     * @param downloadResult provides an enum for the result of the download request
     * @param error provides an error string if it exists
     * @param fullValueUpdate true when every key was downloaded, which replaced the stored values; false when some
     * keys were asked for or omitted
     * @param downloadedValues the values the download brought, null when it brought none
     */
    public fun callback(downloadResult: RequestResult, error: String?, fullValueUpdate: Boolean, downloadedValues: Map<String, RCData>?)
}

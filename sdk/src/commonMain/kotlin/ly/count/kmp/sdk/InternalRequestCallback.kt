// Callbacks for the SDK's own modules on how a queued request ended and when the queue was emptied.
package ly.count.kmp.sdk

/**
 * Internal callback interface for tracking request completion and queue status. Both methods do
 * nothing by default, so an implementation overrides only the ones it needs.
 */
internal interface InternalRequestCallback {
    /**
     * Called when a request completes processing:
     * - Success: response=null, success=true - Request was successfully sent to server
     * - Failure: response=errorMessage, success=false - Server returned an error or request failed
     * - Dropped: response=reason, success=false - Request was dropped (too old or from crawler)
     * - Exception: response=exceptionMessage, success=false - An exception occurred during processing
     *
     * After this callback is invoked, the callback is removed from the map of callbacks and will
     * not be called again.
     *
     * @param response The server response (null on success, error message on failure)
     * @param success true if the request was successfully sent and acknowledged, false otherwise
     */
    fun onRequestCompleted(response: String?, success: Boolean) {}

    /**
     * Called when the request queue finishes processing and is empty. Used by the global callback,
     * registered under [GLOBAL_RC_CALLBACK], to run the actions waiting for the queue to empty.
     */
    fun onRQFinished() {}

    companion object {
        /** The key of the callback that hears when the request queue was emptied. */
        const val GLOBAL_RC_CALLBACK: String = "global_request_callback"
    }
}

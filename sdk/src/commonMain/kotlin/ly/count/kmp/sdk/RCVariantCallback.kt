// The callback the A/B testing calls meant for testing experiments report their result to.
package ly.count.kmp.sdk

/** Hears how an A/B test variant or experiment download, or an enrollment into a variant, ended. */
public fun interface RCVariantCallback {
    /**
     * Called after fetching A/B test variants (can be used while fetching the experiment information too)
     *
     * @param rResult provides an enum for the result of the download request
     * @param error provides an error string if it exists
     */
    public fun callback(rResult: RequestResult, error: String?)
}

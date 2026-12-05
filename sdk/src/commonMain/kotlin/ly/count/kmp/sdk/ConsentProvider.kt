// Consent as the SDK's internals read it: whether a feature may be used.
package ly.count.kmp.sdk

/** Answers whether the SDK may use a feature. */
internal interface ConsentProvider {
    /** True when consent is not required or is given for [featureName]. Logs the answer. */
    fun getConsent(featureName: String): Boolean

    /**
     * Reads a feature's consent without the log line [getConsent] writes, for callers that run inside
     * a log call. True when consent is not required or is given for [featureName].
     */
    fun getConsentSilently(featureName: String): Boolean

    /** True when consent is not required or is given for at least one feature. */
    fun anyConsentGiven(): Boolean
}

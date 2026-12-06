// What an A/B testing call meant for testing experiments ended with, as the suspend counterparts return it.
package ly.count.kmp.sdk

/**
 * The result of an A/B test variant or experiment download, or of an enrollment into a variant, with what
 * [RCVariantCallback] hears.
 *
 * @property requestResult how the call ended
 * @property error why the call failed, null when it did not
 */
public data class RCVariantResult(val requestResult: RequestResult, val error: String?)

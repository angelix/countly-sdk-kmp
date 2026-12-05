// Fixed-value implementations of the SDK's provider interfaces, for tests that need a provider whose
// answers they set.
package ly.count.kmp.sdk

/** Consent given for every feature while [allGiven], otherwise only for the features in [given]. */
internal class FixedConsentProvider(var allGiven: Boolean = true) : ConsentProvider {
    val given: MutableSet<String> = mutableSetOf()

    override fun getConsent(featureName: String): Boolean = allGiven || featureName in given

    override fun getConsentSilently(featureName: String): Boolean = getConsent(featureName)

    override fun anyConsentGiven(): Boolean = allGiven || given.isNotEmpty()
}

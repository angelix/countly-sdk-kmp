// The keys of the user IDs an app gives for indirect attribution.
package ly.count.kmp.sdk

/** The keys of the user IDs given for indirect attribution, as in [ModuleAttribution.Attribution.recordIndirectAttribution]. */
public object AttributionIndirectKey {
    /** The key of the user's advertising ID. */
    public const val AdvertisingID: String = "adid"
}

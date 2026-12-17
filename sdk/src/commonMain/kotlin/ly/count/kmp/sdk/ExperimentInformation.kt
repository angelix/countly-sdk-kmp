// The information of an A/B testing experiment, as the experiment information download gives it.
package ly.count.kmp.sdk

/**
 * An A/B testing experiment.
 *
 * @property experimentID the ID of the experiment
 * @property experimentName the name of the experiment
 * @property experimentDescription the description of the experiment
 * @property currentVariant the variant the user is in, empty when the server named none
 * @property variants the values of each variant's keys, by the variant's name; objects and arrays are kotlinx
 * `JsonObject` and `JsonArray`. In the Swift API that Kotlin's Swift export generates, reading it ends the app when a
 * variant holds a string: Swift export can not turn such a map into a Swift dictionary. An app written in Swift reads the
 * Swift package's `variantValues`, or `variantNames` and the `variantKeys` and `variantValue` of each
 */
public class ExperimentInformation(
    public var experimentID: String,
    public var experimentName: String,
    public var experimentDescription: String,
    public var currentVariant: String,
    public var variants: Map<String, Map<String, Any?>>,
)

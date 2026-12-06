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
 * `JsonObject` and `JsonArray`
 */
public class ExperimentInformation(
    public var experimentID: String,
    public var experimentName: String,
    public var experimentDescription: String,
    public var currentVariant: String,
    public var variants: Map<String, Map<String, Any?>>,
)

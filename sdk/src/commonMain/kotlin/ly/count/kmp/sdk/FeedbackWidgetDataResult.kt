// The result of retrieving a feedback widget's data, returned by the suspend counterpart of the data's callback call.
package ly.count.kmp.sdk

import kotlinx.serialization.json.JsonObject

/**
 * The result of retrieving a feedback widget's data, with what [ModuleFeedback.RetrieveFeedbackWidgetData] hears.
 *
 * @property data the widget's data, as the server answered with it, null when it could not be retrieved
 * @property error why the data could not be retrieved, null when it was
 */
public data class FeedbackWidgetDataResult(val data: JsonObject?, val error: String?)

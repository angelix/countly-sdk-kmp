// The result of retrieving the feedback widget list, returned by the suspend counterpart of the list's callback call.
package ly.count.kmp.sdk

/**
 * The result of retrieving the feedback widget list, with what [ModuleFeedback.RetrieveFeedbackWidgets] hears.
 *
 * @property widgets the widgets available for this device ID, null when the list could not be retrieved
 * @property error why the list could not be retrieved, null when it was
 */
public data class FeedbackWidgetsResult(val widgets: List<ModuleFeedback.CountlyFeedbackWidget>?, val error: String?)

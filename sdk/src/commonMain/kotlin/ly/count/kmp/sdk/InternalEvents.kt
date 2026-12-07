// The keys of the events the SDK records for its own features, such as views and ratings, and the consent each one is
// recorded under. Log gathering reads them too, so that a line about an internal event needs that event's consent.
package ly.count.kmp.sdk

internal object InternalEvents {
    /** Every internal event key starts with it. */
    const val keyPrefix = "[CLY]_"

    const val npsEventKey = "[CLY]_nps"
    const val surveyEventKey = "[CLY]_survey"
    const val ratingEventKey = "[CLY]_star_rating"
    const val viewEventKey = "[CLY]_view"
    const val orientationEventKey = "[CLY]_orientation"
    const val pushActionEventKey = "[CLY]_push_action"
    const val actionEventKey = "[CLY]_action"

    //the segmentation of a push action event: where the notification was shown, the message's ID, and the index of
    //what was acted on, 0 for the notification itself and from 1 for its buttons
    const val pushActionPlatformKey = "p"
    const val pushActionPlatformAndroid = "a"
    const val pushActionPlatformIos = "i"
    const val pushActionIdKey = "i"
    const val pushActionIndexKey = "b"

    /** The consents each internal event is recorded under; any one of them is enough. */
    val consents: Map<String, Array<String>> = mapOf(
        npsEventKey to arrayOf(Countly.CountlyFeatureNames.feedback),
        surveyEventKey to arrayOf(Countly.CountlyFeatureNames.feedback),
        //these events can be reported from a lot of sources, therefore multiple consents could apply
        ratingEventKey to arrayOf(Countly.CountlyFeatureNames.starRating, Countly.CountlyFeatureNames.feedback),
        viewEventKey to arrayOf(Countly.CountlyFeatureNames.views),
        orientationEventKey to arrayOf(Countly.CountlyFeatureNames.users),
        pushActionEventKey to arrayOf(Countly.CountlyFeatureNames.push),
        actionEventKey to arrayOf(Countly.CountlyFeatureNames.clicks, Countly.CountlyFeatureNames.scrolls),
    )
}

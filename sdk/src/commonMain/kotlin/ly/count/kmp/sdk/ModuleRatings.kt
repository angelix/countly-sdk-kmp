// Rating widgets an app shows with its own interface: recording a rating widget's result, the rating kept within 1 to
// 5 and the email and comment cut to the value size limit, as the star rating event the dashboard reads.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.synchronized

/** The ratings of an SDK instance; the app reaches them through [Ratings]. */
public class ModuleRatings internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    //interface for SDK users
    internal val ratingsInterface: Ratings

    init {
        L.v("[ModuleRatings] Initialising")

        ratingsInterface = Ratings()
    }

    internal fun recordManualRatingInternal(widgetId: String?, rating: Int, email: String?, comment: String?, userCanBeContacted: Boolean) {
        L.d("[ModuleRatings] Calling recordManualRatingInternal")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.starRating)) {
            return
        }

        if (widgetId == null) {
            L.w("[ModuleRatings] recordManualRatingInternal, provided widget ID is null, returning")
            healthTracker.recordLogCode("w700")
            return
        }

        if (widgetId.isEmpty()) {
            L.w("[ModuleRatings] recordManualRatingInternal, provided widget ID is empty, returning")
            healthTracker.recordLogCode("w700")
            return
        }

        var keptRating = rating

        if (keptRating < 1) {
            keptRating = 1

            L.d("[ModuleRatings] recordManualRatingInternal, given rating too low, defaulting to 1")
        }

        if (keptRating > 5) {
            keptRating = 5

            L.d("[ModuleRatings] recordManualRatingInternal, given rating too high, defaulting to 5")
        }

        val maxValueSize = _cly.sdkInternalLimits.maxValueSize!!
        val truncatedEmail = email?.let { UtilsInternalLimits.truncateValueSize(it, maxValueSize, L, "[ModuleRatings] recordManualRatingInternal") }
        val truncatedComment = comment?.let { UtilsInternalLimits.truncateValueSize(it, maxValueSize, L, "[ModuleRatings] recordManualRatingInternal") }

        val segm = LinkedHashMap<String, Any?>()
        segm["platform"] = WIDGET_PLATFORM
        segm["app_version"] = deviceInfo.appVersion()
        segm["rating"] = keptRating.toString()
        segm["widget_id"] = widgetId
        segm["contactMe"] = userCanBeContacted

        if (!truncatedEmail.isNullOrEmpty()) {
            segm["email"] = truncatedEmail
        }

        if (!truncatedComment.isNullOrEmpty()) {
            segm["comment"] = truncatedComment
        }

        eventProvider.recordEventInternal(InternalEvents.ratingEventKey, segm, 1, 0.0, 0.0, null, null)
    }

    //the module holds nothing that outlives its instance's run
    override fun halt() {
    }

    /** Recording the results of rating widgets the app shows with its own interface. */
    public inner class Ratings internal constructor() {
        /**
         * Record user rating widget manually without showing any message dialog.
         *
         * @param widgetId widget ID to which this rating will be tied. You get it from the dashboard
         * @param rating value from 1 to 5 that will be set as the rating value
         * @param email email of the user
         * @param comment comment set by the user
         * @param userCanBeContacted set true if the user wants you to contact them
         * @throws IllegalStateException when [widgetId] is null or empty
         */
        public fun recordRatingWidgetWithID(widgetId: String?, rating: Int, email: String?, comment: String?, userCanBeContacted: Boolean) {
            synchronized(_cly.lock) {
                L.i("[Ratings] Calling recordRatingWidgetWithID")
                if (!isLiveHandle("[Ratings] recordRatingWidgetWithID")) {
                    return
                }

                if (widgetId.isNullOrEmpty()) {
                    throw IllegalStateException("A valid widgetID must be provided. The current one is either null or empty")
                }

                recordManualRatingInternal(widgetId, rating, email, comment, userCanBeContacted)
            }
        }
    }
}

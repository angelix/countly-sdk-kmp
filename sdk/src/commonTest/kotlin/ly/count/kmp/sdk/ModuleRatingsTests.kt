// Tests for recording a rating widget's result manually: the event it records, the rating kept within 1 to 5, the
// email and comment cut to the value size limit or left out when empty, the widget ID it needs, the star rating
// consent it is recorded under, and the module's accessor. Ported from the data-only cases of the Countly Android
// SDK's ModuleRatingsTests, without its star rating dialog and session counting cases; where upstream verifies the
// calls a mocked event provider receives, these read the events the real queues hold.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.ModuleEventsTests.Companion.validateEventInEQ
import ly.count.kmp.sdk.ModuleEventsTests.Companion.validateEventInRQ
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ModuleRatingsTests {
    /** An instance from the base config, changed by [configure]. */
    private fun TestScope.initCountly(configure: CountlyConfig.() -> Unit = {}): Countly {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.configure()
        return Countly().init(config)
    }

    @Test
    fun recordRatingWidgetWithID() = runCountlyTest {
        val mCountly = initCountly()

        val vals = arrayOf("aa", "bb", "cc")
        mCountly.ratings().recordRatingWidgetWithID(vals[0], 3, vals[1], vals[2], true)

        val segm = LinkedHashMap<String, Any?>()
        segm["platform"] = WIDGET_PLATFORM
        segm["app_version"] = "1.0"
        segm["rating"] = "" + 3
        segm["widget_id"] = vals[0]
        segm["email"] = vals[1]
        segm["comment"] = vals[2]
        segm["contactMe"] = true

        validateEventInEQ(mCountly, InternalEvents.ratingEventKey, segm, idx = 0, eventCount = 1)

        //validate lower bound
        mCountly.ratings().recordRatingWidgetWithID(vals[0], -12, vals[1], vals[2], true)
        segm["rating"] = "" + 1
        validateEventInEQ(mCountly, InternalEvents.ratingEventKey, segm, idx = 1, eventCount = 2)

        //validate upper bound
        mCountly.ratings().recordRatingWidgetWithID(vals[0], 12, vals[1], vals[2], true)
        segm["rating"] = "" + 5
        validateEventInEQ(mCountly, InternalEvents.ratingEventKey, segm, idx = 2, eventCount = 3)

        mCountly.moduleRatings!!.recordManualRatingInternal(null, 12, vals[1], vals[2], true)
        mCountly.moduleRatings!!.recordManualRatingInternal("", 12, vals[1], vals[2], true)
        assertEquals(3, mCountly.countlyStore!!.getEventQueueSize())
        assertEquals(2, TestUtils.logCode(mCountly, "w700"))
        mCountly.halt()
    }

    @Test
    fun recordRatingWidgetWithIDNullID() = runCountlyTest {
        val mCountly = initCountly()

        val ex = assertFailsWith<IllegalStateException> { mCountly.ratings().recordRatingWidgetWithID(null, 3, "ss", "qq", true) }
        assertEquals("A valid widgetID must be provided. The current one is either null or empty", ex.message)
        mCountly.halt()
    }

    @Test
    fun recordRatingWidgetWithIDEmptyID() = runCountlyTest {
        val mCountly = initCountly()

        assertFailsWith<IllegalStateException> { mCountly.ratings().recordRatingWidgetWithID("", 3, "ss", "qq", true) }
        assertEquals(0, mCountly.countlyStore!!.getEventQueueSize())
        mCountly.halt()
    }

    /**
     * Value size limit is applied to the email and the comment of the manual rating
     * "recordRatingWidgetWithID" is tested
     * Validate that events exist and contains the truncated values of the email and the comment
     */
    @Test
    fun internalLimits_recordManualRating_maxValueSize() = runCountlyTest {
        val countly = initCountly {
            sdkInternalLimits.setMaxValueSize(1)
            setEventQueueSizeToSend(1)
        }

        recordsTheRatingsCutToOneCharacter(countly)
        countly.halt()
    }

    /**
     * Value size limit is applied to the email and the comment of the manual rating with server config provided
     * "recordRatingWidgetWithID" is tested
     * Validate that events exist and contains the truncated values of the email and the comment
     */
    @Test
    fun serverConfig_recordManualRating_maxValueSize() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().valueSizeLimit(1).build())
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).setEventQueueSizeToSend(1))
        runCurrent()

        recordsTheRatingsCutToOneCharacter(countly)
        countly.halt()
    }

    /** Records two ratings on [countly], whose value size limit is 1, and checks their cut email and comment. */
    private fun recordsTheRatingsCutToOneCharacter(countly: Countly) {
        countly.ratings().recordRatingWidgetWithID("A", 3, "email", "comment", true)

        var ratingSegmentation = prepareRatingSegmentation("3", "A", "e", "c", true)
        validateEventInRQ(countly, InternalEvents.ratingEventKey, ratingSegmentation, idx = 0)

        countly.ratings().recordRatingWidgetWithID("B", 5, "aaa@bbb.com", "very_good", false)

        ratingSegmentation = prepareRatingSegmentation("5", "B", "a", "v", false)
        validateEventInRQ(countly, InternalEvents.ratingEventKey, ratingSegmentation, idx = 1)
    }

    /** The ratings just outside 1 to 5 are brought to its ends, and its ends are kept. */
    @Test
    fun recordRatingWidgetWithID_atAndJustOutsideTheRange() = runCountlyTest {
        val countly = initCountly()

        for (rating in listOf(0, 1, 5, 6)) {
            countly.ratings().recordRatingWidgetWithID("A", rating, null, null, false)
        }

        val ratings = countly.countlyStore!!.getEvents().map { JSONObject(it).getJSONObject(Event.SEGMENTATION_KEY).getString("rating") }
        assertEquals(listOf("1", "1", "5", "5"), ratings)
        countly.halt()
    }

    /** An empty or null email or comment is left out of the rating. */
    @Test
    fun recordRatingWidgetWithID_withoutEmailOrComment_leavesThemOut() = runCountlyTest {
        val countly = initCountly()

        countly.ratings().recordRatingWidgetWithID("A", 2, "", null, false)
        countly.ratings().recordRatingWidgetWithID("B", 4, null, "", true)

        validateEventInEQ(countly, InternalEvents.ratingEventKey, prepareRatingSegmentation("2", "A", null, null, false), idx = 0, eventCount = 2)
        validateEventInEQ(countly, InternalEvents.ratingEventKey, prepareRatingSegmentation("4", "B", null, null, true), idx = 1, eventCount = 2)
        countly.halt()
    }

    /** A rating is recorded under the star rating consent: the feedback consent alone records nothing. */
    @Test
    fun recordRatingWidgetWithID_needsTheStarRatingConsent() = runCountlyTest {
        val feedbackOnly = initCountly { setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.feedback)) }
        feedbackOnly.ratings().recordRatingWidgetWithID("A", 3, "e", "c", true)
        assertEquals(0, feedbackOnly.countlyStore!!.getEventQueueSize())
        feedbackOnly.halt()

        val starRating = initCountly { setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.starRating)) }
        starRating.ratings().recordRatingWidgetWithID("A", 3, "e", "c", true)
        validateEventInEQ(starRating, InternalEvents.ratingEventKey, prepareRatingSegmentation("3", "A", "e", "c", true), idx = 0, eventCount = 1)
        starRating.halt()
    }

    /** The ratings stay reachable through the module the instance holds until halt. */
    @Test
    fun ratings_reachesTheModulesInterface() = runCountlyTest {
        val countly = initCountly()
        val module = countly.moduleRatings!!

        assertTrue(countly.ratings() === module.ratingsInterface)
        countly.halt()
        assertTrue(countly.moduleRatings == null)
    }

    private fun prepareRatingSegmentation(rating: String, widgetId: String, email: String?, comment: String?, userCanBeContacted: Boolean): Map<String, Any?> {
        val segm = LinkedHashMap<String, Any?>()
        segm["platform"] = WIDGET_PLATFORM
        segm["app_version"] = "1.0"
        segm["rating"] = rating
        segm["widget_id"] = widgetId
        segm["contactMe"] = userCanBeContacted

        if (!email.isNullOrEmpty()) {
            segm["email"] = email
        }

        if (!comment.isNullOrEmpty()) {
            segm["comment"] = comment
        }
        return segm
    }
}

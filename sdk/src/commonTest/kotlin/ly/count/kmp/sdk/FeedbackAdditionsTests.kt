// Tests for what the feedback calls offer beyond upstream's: the suspend counterparts of the widget list and widget
// data retrieval, which return what the callbacks hear, also when a call is refused or still on its way at halt.
package ly.count.kmp.sdk

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget
import ly.count.kmp.sdk.ModuleFeedback.FeedbackWidgetType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class FeedbackAdditionsTests {
    private var testServer: TestServer? = null

    /** The answer to the widget list requests; null fails them, as a server that can not be reached. */
    private var listAnswer: String? = "{\"result\":[{\"_id\":\"a\",\"type\":\"nps\",\"name\":\"n\",\"tg\":[\"t\"]},{\"_id\":\"b\",\"type\":\"rating\",\"name\":\"r\",\"tg\":[],\"wv\":\"3\"}]}"

    /** The answer to the widget data requests; null fails them, as a server that can not be reached. */
    private var dataAnswer: String? = "{\"_id\":\"a\",\"type\":\"nps\",\"msg\":{\"mainQuestion\":\"How likely?\"}}"

    /** This test's server, answering the widget list and widget data requests and the rest with success. */
    private fun TestScope.server(): TestServer = testServer ?: TestServer(StandardTestDispatcher(testScheduler)).also { server ->
        server.route = { request ->
            val isList = request.params["method"] == "feedback"
            if (isList || request.path.startsWith("/o/surveys/")) {
                val answer = if (isList) listAnswer else dataAnswer
                if (answer == null) respond("", HttpStatusCode.InternalServerError) else respond(answer)
            } else {
                null
            }
        }
        testServer = server
    }

    private fun TestScope.config(): CountlyConfig = TestUtils.createBaseConfig(testScheduler, server())

    /** The suspend widget list returns what the callback hears, for an answer and for a server that can not be reached. */
    @Test
    fun suspendListMatchesCallback() = runCountlyTest {
        val countly = Countly().init(config())
        val feedback = countly.feedback()

        for (answer in listOf(listAnswer, null)) {
            listAnswer = answer
            val heard = mutableListOf<FeedbackWidgetsResult>()
            feedback.getAvailableFeedbackWidgets { widgets, error -> heard += FeedbackWidgetsResult(widgets, error) }
            runCurrent()

            assertEquals(heard.single(), feedback.getAvailableFeedbackWidgets())
        }
        countly.halt()
    }

    /** The suspend widget data returns what the callback hears, for an answer and for a server that can not be reached. */
    @Test
    fun suspendDataMatchesCallback() = runCountlyTest {
        val countly = Countly().init(config())
        val feedback = countly.feedback()
        val widget = CountlyFeedbackWidget("a", FeedbackWidgetType.nps, "n", listOf("t"))

        val returned = mutableListOf<FeedbackWidgetDataResult>()
        for (answer in listOf(dataAnswer, null)) {
            dataAnswer = answer
            val heard = mutableListOf<FeedbackWidgetDataResult>()
            feedback.getFeedbackWidgetData(widget) { data, error -> heard += FeedbackWidgetDataResult(data, error) }
            runCurrent()

            returned += feedback.getFeedbackWidgetData(widget)
            assertEquals(heard.single(), returned.last())
        }
        assertNotNull(returned.first().data)
        assertNotNull(returned.last().error)
        countly.halt()
    }

    /** The widgets the suspend list returns are those the server answered with. */
    @Test
    fun suspendList_returnsTheParsedWidgets() = runCountlyTest {
        val countly = Countly().init(config())

        val expected = listOf(
            CountlyFeedbackWidget("a", FeedbackWidgetType.nps, "n", listOf("t"), null),
            CountlyFeedbackWidget("b", FeedbackWidgetType.rating, "r", emptyList(), "3"),
        )
        assertEquals(FeedbackWidgetsResult(expected, null), countly.feedback().getAvailableFeedbackWidgets())
        countly.halt()
    }

    /** Refused calls return the errors their callbacks hear; data for a null widget, which no callback hears, an error. */
    @Test
    fun suspendCalls_refused_returnErrors() = runCountlyTest {
        val withoutConsent = Countly().init(config().setRequiresConsent(true))
        val widget = CountlyFeedbackWidget("a", FeedbackWidgetType.nps, "n", emptyList())

        assertEquals(FeedbackWidgetsResult(null, "Consent is not granted"), withoutConsent.feedback().getAvailableFeedbackWidgets())
        assertEquals(FeedbackWidgetDataResult(null, "Consent is not granted"), withoutConsent.feedback().getFeedbackWidgetData(widget))
        withoutConsent.halt()

        val countly = Countly().init(config())
        assertEquals(FeedbackWidgetDataResult(null, "Feedback widget data can't be retrieved for a 'null' widget"), countly.feedback().getFeedbackWidgetData(null))
        assertEquals(1, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** Suspend calls still on their way at halt return the errors halt reports. */
    @Test
    fun suspendCalls_inFlightAtHalt_returnErrors() = runCountlyTest {
        val release = CompletableDeferred<Unit>()
        server().onRequest = { if (it.params["method"] == "feedback" || it.path.startsWith("/o/surveys/")) release.await() }
        val countly = Countly().init(config())

        val list = async { countly.feedback().getAvailableFeedbackWidgets() }
        val data = async { countly.feedback().getFeedbackWidgetData(CountlyFeedbackWidget("a", FeedbackWidgetType.survey, "s", emptyList())) }
        runCurrent()
        countly.halt()

        assertEquals(FeedbackWidgetsResult(null, "The instance was stopped before the widget list arrived"), list.await())
        assertEquals(FeedbackWidgetDataResult(null, "The instance was stopped before the widget data arrived"), data.await())
        release.complete(Unit)
    }
}

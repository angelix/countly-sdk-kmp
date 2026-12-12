// Tests for the data-only feedback calls: parsing the widget list the server answers with, retrieving the list and a
// widget's data, what each answers without a callback or consent, in temporary device ID mode, without an answer and
// at halt, and reporting a widget's result manually, with the checks on the result, the limits and the data types it
// keeps. Ported from the Countly Android SDK's ModuleFeedbackTests, without its cases about presenting widgets; where
// upstream verifies the calls a mocked event provider receives, these read the events the real queues hold.
package ly.count.kmp.sdk

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import ly.count.kmp.sdk.ModuleEventsTests.Companion.validateEventInEQ
import ly.count.kmp.sdk.ModuleEventsTests.Companion.validateEventInRQ
import ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget
import ly.count.kmp.sdk.ModuleFeedback.FeedbackWidgetType
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleFeedbackTests {
    private var testServer: TestServer? = null

    /** The answer to the widget list requests; null fails them, as a server that can not be reached. */
    private var listAnswer: String? = null

    /** The answer to the widget data requests; null fails them, as a server that can not be reached. */
    private var dataAnswer: String? = null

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

    /** An instance on this test's server, changed by [configure]. */
    private fun TestScope.initCountly(configure: CountlyConfig.() -> Unit = {}): Countly {
        val config = TestUtils.createBaseConfig(testScheduler, server())
        config.configure()
        return Countly().init(config)
    }

    /** The widget list requests the server received. */
    private fun TestScope.listRequests(): List<ReceivedRequest> = server().received.filter { it.params["method"] == "feedback" }

    /** The widget data requests the server received. */
    private fun TestScope.dataRequests(): List<ReceivedRequest> = server().received.filter { it.path.startsWith("/o/surveys/") }

    @Test
    fun parseFeedbackList_null() {
        val ret = ModuleFeedback.parseFeedbackList(null, ModuleLog())
        assertEquals(0, ret.size)
    }

    @Test
    fun parseFeedbackList_oneGoodWithGarbage() {
        val requestJson =
            "{\"result\":[{\"_id\":\"asd\",\"type\":\"qwe\",\"name\":\"zxc\",\"tg\":[]},{\"_id\":\"5f97284635935cc338e78200\",\"type\":\"nps\",\"name\":\"fsdfsdf\",\"tg\":[\"/\"]},{\"g4id\":\"asd1\",\"t4type\":\"432\",\"nagdfgme\":\"zxct\",\"tgm\":[\"/\"]}]}"

        val ret = ModuleFeedback.parseFeedbackList(JSONObject(requestJson), ModuleLog())
        assertEquals(listOf(widget(FeedbackWidgetType.nps, "fsdfsdf", "5f97284635935cc338e78200", listOf("/"))), ret)
    }

    @Test
    fun parseFeedbackList() {
        val requestJson =
            "{\"result\":[{\"_id\":\"5f8c6f959627f99e8e7de746\",\"type\":\"survey\",\"exitPolicy\":\"onAbandon\",\"appearance\":{\"show\":\"uSubmit\",\"position\":\"bLeft\",\"color\":\"#2eb52b\"},\"name\":\"sdfsdfdsf\",\"tg\":[\"/\"]},{\"_id\":\"5f8c6fd81ac8659e8846acf4\",\"type\":\"nps\",\"name\":\"fdsfsd\",\"tg\":[\"a\",\"0\"]},{\"_id\":\"5f97284635935cc338e78200\",\"type\":\"nps\",\"name\":\"fsdfsdf\",\"tg\":[]},{\"_id\":\"614871419f030e44be07d82f\",\"type\":\"rating\",\"appearance\":{\"position\":\"mleft\",\"bg_color\":\"#fff\",\"text_color\":\"#ddd\",\"text\":\"Feedback\"},\"tg\":[\"\\/\"],\"name\":\"ratingName1\"}]}"

        val ret = ModuleFeedback.parseFeedbackList(JSONObject(requestJson), ModuleLog())

        assertEquals(
            listOf(
                widget(FeedbackWidgetType.survey, "sdfsdfdsf", "5f8c6f959627f99e8e7de746", listOf("/")),
                widget(FeedbackWidgetType.nps, "fdsfsd", "5f8c6fd81ac8659e8846acf4", listOf("a", "0")),
                widget(FeedbackWidgetType.nps, "fsdfsdf", "5f97284635935cc338e78200", emptyList()),
                widget(FeedbackWidgetType.rating, "ratingName1", "614871419f030e44be07d82f", listOf("/")),
            ),
            ret,
        )
    }

    @Test
    fun parseFaultyFeedbackList() {
        // 9 widgets (3 from each)
        // First variation => no 'tg' key
        // Second variation => no 'name' key
        // First variation => no '_id' key
        val requestJson =
            "{\"result\":[" +
                "{\"_id\":\"survID1\",\"type\":\"survey\",\"exitPolicy\":\"onAbandon\",\"appearance\":{\"show\":\"uSubmit\",\"position\":\"bLeft\",\"color\":\"#2eb52b\"},\"name\":\"surv1\"}," +
                "{\"_id\":\"survID2\",\"type\":\"survey\",\"exitPolicy\":\"onAbandon\",\"appearance\":{\"show\":\"uSubmit\",\"position\":\"bLeft\",\"color\":\"#2eb52b\"},\"tg\":[\"/\"]}," +
                "{\"type\":\"survey\",\"exitPolicy\":\"onAbandon\",\"appearance\":{\"show\":\"uSubmit\",\"position\":\"bLeft\",\"color\":\"#2eb52b\"},\"name\":\"surv3\",\"tg\":[\"/\"]}," +
                "{\"_id\":\"npsID1\",\"type\":\"nps\",\"name\":\"nps1\"}," +
                "{\"_id\":\"npsID2\",\"type\":\"nps\",\"tg\":[]}," +
                "{\"type\":\"nps\",\"name\":\"nps3\",\"tg\":[]}," +
                "{\"_id\":\"ratingID1\",\"type\":\"rating\",\"appearance\":{\"position\":\"mleft\",\"bg_color\":\"#fff\",\"text_color\":\"#ddd\",\"text\":\"Feedback\"},\"name\":\"rating1\"}," +
                "{\"_id\":\"ratingID2\",\"type\":\"rating\",\"appearance\":{\"position\":\"mleft\",\"bg_color\":\"#fff\",\"text_color\":\"#ddd\",\"text\":\"Feedback\"},\"tg\":[\"\\/\"]}," +
                "{\"type\":\"rating\",\"appearance\":{\"position\":\"mleft\",\"bg_color\":\"#fff\",\"text_color\":\"#ddd\",\"text\":\"Feedback\"},\"tg\":[\"\\/\"],\"name\":\"rating3\"}" +
                "]}"

        val ret = ModuleFeedback.parseFeedbackList(JSONObject(requestJson), ModuleLog())

        assertEquals(
            listOf(
                widget(FeedbackWidgetType.survey, "surv1", "survID1", emptyList()),
                widget(FeedbackWidgetType.survey, "", "survID2", listOf("/")),
                widget(FeedbackWidgetType.nps, "nps1", "npsID1", emptyList()),
                widget(FeedbackWidgetType.nps, "", "npsID2", emptyList()),
                widget(FeedbackWidgetType.rating, "rating1", "ratingID1", emptyList()),
                widget(FeedbackWidgetType.rating, "", "ratingID2", listOf("/")),
            ),
            ret,
        )
    }

    /** A widget's version is kept, and a null version is read as none; an empty type drops the widget. */
    @Test
    fun parseFeedbackList_widgetVersionAndEmptyType() {
        val requestJson = "{\"result\":[{\"_id\":\"a\",\"type\":\"nps\",\"name\":\"n\",\"tg\":[],\"wv\":\"2\"}," +
            "{\"_id\":\"b\",\"type\":\"survey\",\"name\":\"s\",\"tg\":[],\"wv\":null},{\"_id\":\"c\",\"type\":\"\",\"name\":\"e\",\"tg\":[]}]}"
        val log = LogRecorder()
        val L = ModuleLog().also { it.SetListener(log) }

        val ret = ModuleFeedback.parseFeedbackList(JSONObject(requestJson), L)

        assertEquals(
            listOf(
                CountlyFeedbackWidget("a", FeedbackWidgetType.nps, "n", emptyList(), "2"),
                CountlyFeedbackWidget("b", FeedbackWidgetType.survey, "s", emptyList(), null),
            ),
            ret,
        )
        assertTrue(log.has(ModuleLog.LogLevel.Error, "[ModuleFeedback] parseFeedbackList, retrieved invalid entry with null or empty widget type, dropping"))
    }

    /** An answer without a "result" array holds no widgets. */
    @Test
    fun parseFeedbackList_withoutResult_holdsNoWidgets() {
        val log = LogRecorder()
        val L = ModuleLog().also { it.SetListener(log) }

        assertEquals(emptyList(), ModuleFeedback.parseFeedbackList(JSONObject("{\"result\":\"none\"}"), L))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleFeedback] parseFeedbackList, response does not have a valid 'result' entry. No widgets retrieved."))
    }

    /** A widget without tags is kept with none, and the missing tags are warned about. */
    @Test
    fun parseFeedbackList_withoutTags_warnsAndKeepsTheWidget() {
        val log = LogRecorder()
        val L = ModuleLog().also { it.SetListener(log) }

        val ret = ModuleFeedback.parseFeedbackList(JSONObject("{\"result\":[{\"_id\":\"a\",\"type\":\"survey\",\"name\":\"s\"}]}"), L)

        assertEquals(listOf(widget(FeedbackWidgetType.survey, "s", "a", emptyList())), ret)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleFeedback] parseFeedbackList, no tags received"))
    }

    /** An entry that is no object is skipped with an error, and the entries after it are still read. */
    @Test
    fun parseFeedbackList_entryThatIsNoObject_isSkipped() {
        val log = LogRecorder()
        val L = ModuleLog().also { it.SetListener(log) }

        val ret = ModuleFeedback.parseFeedbackList(JSONObject("{\"result\":[\"text\",{\"_id\":\"a\",\"type\":\"nps\",\"name\":\"n\",\"tg\":[]}]}"), L)

        assertEquals(listOf(widget(FeedbackWidgetType.nps, "n", "a", emptyList())), ret)
        assertEquals(1, log.messages(ModuleLog.LogLevel.Error).count { it.startsWith("[ModuleFeedback] parseFeedbackList, failed to parse json, [") })
    }

    @Test
    fun reportFeedbackWidgetManuallyNPSReported() = runCountlyTest {
        val countly = initCountly()
        val widgetInfo = createFeedbackWidget(FeedbackWidgetType.nps)

        val segmRes = LinkedHashMap<String, Any?>()
        segmRes["rating"] = 4
        segmRes["comment"] = "123456"

        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, segmRes)
        validateEventInRQ(countly, InternalEvents.npsEventKey, widgetSegmentation(TestUtils.map("rating", 4, "comment", "123456")), idx = 0)

        //report without a "null" comment
        segmRes["rating"] = 10
        segmRes["comment"] = null

        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, segmRes)
        validateEventInRQ(countly, InternalEvents.npsEventKey, widgetSegmentation(TestUtils.map("rating", 10)), idx = 1)
        countly.halt()
    }

    @Test
    fun reportFeedbackWidgetManuallyRatingReported() = runCountlyTest {
        val countly = initCountly()
        val widgetInfo = createFeedbackWidget(FeedbackWidgetType.rating)

        val segmRes = LinkedHashMap<String, Any?>()
        segmRes["rating"] = 4
        segmRes["comment"] = "123456"
        segmRes["email"] = "123456"
        segmRes["contactMe"] = true

        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, segmRes)
        val segm = TestUtils.map("rating", 4, "comment", "123456", "email", "123456", "contactMe", true)
        validateEventInEQ(countly, InternalEvents.ratingEventKey, widgetSegmentation(segm), idx = 0, eventCount = 1)

        //report without a "null" comment
        segmRes["rating"] = 2
        segmRes["comment"] = null

        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, segmRes)
        val segm2 = TestUtils.map("rating", 2, "email", "123456", "contactMe", true)
        validateEventInEQ(countly, InternalEvents.ratingEventKey, widgetSegmentation(segm2), idx = 1, eventCount = 2)
        countly.halt()
    }

    @Test
    fun reportFeedbackWidgetManuallyNPSClosed() = runCountlyTest {
        val countly = initCountly()

        countly.feedback().reportFeedbackWidgetManually(createFeedbackWidget(FeedbackWidgetType.nps), null, null)

        validateEventInRQ(countly, InternalEvents.npsEventKey, widgetSegmentation(TestUtils.map("closed", "1")), idx = 0)
        countly.halt()
    }

    @Test
    fun reportFeedbackWidgetManuallyRatingClosed() = runCountlyTest {
        val countly = initCountly()

        countly.feedback().reportFeedbackWidgetManually(createFeedbackWidget(FeedbackWidgetType.rating), null, null)

        validateEventInEQ(countly, InternalEvents.ratingEventKey, widgetSegmentation(TestUtils.map("closed", "1")), idx = 0, eventCount = 1)
        countly.halt()
    }

    @Test
    fun reportFeedbackWidgetManuallyNPSBadResult_1() = runCountlyTest {
        reportsNothingForResultsWithoutRating(FeedbackWidgetType.nps)
    }

    @Test
    fun reportFeedbackWidgetManuallyRatingBadResult_1() = runCountlyTest {
        reportsNothingForResultsWithoutRating(FeedbackWidgetType.rating)
    }

    /** A widget of [type] whose result has no rating records nothing: an empty result, or one of unrelated fields. */
    private fun TestScope.reportsNothingForResultsWithoutRating(type: FeedbackWidgetType) {
        val countly = initCountly()
        val widgetInfo = createFeedbackWidget(type)

        //just an empty result map
        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, LinkedHashMap())
        TestUtils.assertQueueSizes(0, 0, countly)

        //result map with unrelated fields
        val segmRes = javaMap("bla", "gg", "11", null, null, "gf")
        countly.feedback().reportFeedbackWidgetManually(widgetInfo, JsonObject(emptyMap()), segmRes)
        TestUtils.assertQueueSizes(0, 0, countly)
        countly.halt()
    }

    @Test
    fun reportFeedbackWidgetManuallyNPSBadResult_2() = runCountlyTest {
        reportsNothingForRatingsThatAreNoIntegers(FeedbackWidgetType.nps)
    }

    @Test
    fun reportFeedbackWidgetManuallyRatingBadResult_2() = runCountlyTest {
        reportsNothingForRatingsThatAreNoIntegers(FeedbackWidgetType.rating)
    }

    /** A widget of [type] whose rating is not an integer records nothing. */
    private fun TestScope.reportsNothingForRatingsThatAreNoIntegers(type: FeedbackWidgetType) {
        val countly = initCountly()
        val widgetInfo = createFeedbackWidget(type)
        val segmRes = LinkedHashMap<String, Any?>()

        //result map with unrelated fields
        segmRes["rating"] = "gg"
        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, segmRes)
        TestUtils.assertQueueSizes(0, 0, countly)

        segmRes["rating"] = ""
        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, segmRes)
        TestUtils.assertQueueSizes(0, 0, countly)

        segmRes["rating"] = null
        segmRes["comment"] = "123456"
        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, segmRes)
        TestUtils.assertQueueSizes(0, 0, countly)

        val emptyJObj = JsonObject(emptyMap())
        for (rating in listOf("5.5", "6.0", "0.0", "10.0f")) {
            segmRes["rating"] = rating
            countly.feedback().reportFeedbackWidgetManually(widgetInfo, emptyJObj, segmRes)
            TestUtils.assertQueueSizes(0, 0, countly)
        }
        countly.halt()
    }

    @Test
    fun reportFeedbackWidgetManuallySurveyClosed() = runCountlyTest {
        val countly = initCountly()

        countly.feedback().reportFeedbackWidgetManually(createFeedbackWidget(FeedbackWidgetType.survey), null, null)

        validateEventInRQ(countly, InternalEvents.surveyEventKey, widgetSegmentation(TestUtils.map("closed", "1")), idx = 0)
        countly.halt()
    }

    /**
     * Test that the internal limit for key length is working
     * And validate while reporting a survey widget manually, key and segmentation is not truncated
     */
    @Test
    fun internalLimit_reportFeedbackWidgetManuallySurvey() = runCountlyTest {
        val countly = initCountly { sdkInternalLimits.setMaxKeyLength(2) }

        val widgetInfo = createFeedbackWidget(FeedbackWidgetType.survey)
        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, TestUtils.map("key1", "value1", "key2", "value2", "key3", "value3"))

        val segm = TestUtils.map("key1", "value1", "key2", "value2", "key3", "value3")
        validateEventInRQ(countly, InternalEvents.surveyEventKey, widgetSegmentation(segm), idx = 0)
        countly.halt()
    }

    /**
     * Test that the internal limit for key length is working
     * And validate while reporting a rating widget manually, key and segmentation is not truncated
     */
    @Test
    fun internalLimit_reportFeedbackWidgetManuallyRating() = runCountlyTest {
        val countly = initCountly {
            sdkInternalLimits.setMaxKeyLength(2)
            setEventQueueSizeToSend(1)
        }

        val widgetInfo = createFeedbackWidget(FeedbackWidgetType.rating)
        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, TestUtils.map("rating", 10))

        validateEventInRQ(countly, InternalEvents.ratingEventKey, widgetSegmentation(TestUtils.map("rating", 10)), idx = 0)
        countly.halt()
    }

    /**
     * Test that the internal limit for key length is working
     * And validate while reporting a nps widget manually, key and segmentation is not truncated
     */
    @Test
    fun internalLimit_reportFeedbackWidgetManuallyNPS() = runCountlyTest {
        val countly = initCountly {
            sdkInternalLimits.setMaxKeyLength(2)
            setEventQueueSizeToSend(1)
        }

        val widgetInfo = createFeedbackWidget(FeedbackWidgetType.nps)
        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, TestUtils.map("rating", 10, "comment", "huhu"))

        validateEventInRQ(countly, InternalEvents.npsEventKey, widgetSegmentation(TestUtils.map("rating", 10, "comment", "huhu")), idx = 0)
        countly.halt()
    }

    /**
     * Value size limit is applied to the all string values of widget results
     * And validate while reporting a survey widget manually, value is truncated to the limit
     * And unsupported types are removed
     * All types of feedback widgets are tested NPS, RATING, SURVEY
     */
    @Test
    fun internalLimit_reportFeedbackWidgetManually_setMaxValueSize() = runCountlyTest {
        val countly = initCountly {
            sdkInternalLimits.setMaxValueSize(2)
            setEventQueueSizeToSend(1)
        }

        //NPS
        var widgetInfo = createFeedbackWidget(FeedbackWidgetType.nps)
        countly.feedback().reportFeedbackWidgetManually(
            widgetInfo,
            null,
            TestUtils.map("rating", 10, "comment", "huhu", "extras", "sure_go_on", "map", TestUtils.map("key1", "value1", "key2", "value2"), "omg", Double.MAX_VALUE),
        )

        var segm = TestUtils.map("rating", 10, "comment", "hu", "extras", "su", "omg", Double.MAX_VALUE)
        validateEventInRQ(countly, InternalEvents.npsEventKey, widgetSegmentation(segm), idx = 0)

        //RATING
        widgetInfo = createFeedbackWidget(FeedbackWidgetType.rating)
        countly.feedback().reportFeedbackWidgetManually(
            widgetInfo,
            null,
            TestUtils.map("rating", 10, "comment", "zoomzoom", "map", TestUtils.map("key1", "value1", "key2", "value2"), "omg", Double.MIN_VALUE),
        )

        segm = TestUtils.map("rating", 10, "comment", "zo", "omg", Double.MIN_VALUE)
        validateEventInRQ(countly, InternalEvents.ratingEventKey, widgetSegmentation(segm), idx = 1)

        //SURVEY
        widgetInfo = createFeedbackWidget(FeedbackWidgetType.survey)
        countly.feedback().reportFeedbackWidgetManually(
            widgetInfo,
            null,
            TestUtils.map("key1", "value1", "key2", "value2", "key3", "value3", "map", TestUtils.map("key1", "value1", "key2", "value2"), "int", Int.MAX_VALUE),
        )

        segm = TestUtils.map("key1", "va", "key2", "va", "key3", "va", "int", Int.MAX_VALUE)
        validateEventInRQ(countly, InternalEvents.surveyEventKey, widgetSegmentation(segm), idx = 2)
        countly.halt()
    }

    /**
     * "reportFeedbackWidgetManually" with Array segmentations
     * Validate that all primitive types arrays are successfully recorded,
     * and so are arrays of objects whose values are only primitive types
     */
    @Test
    fun reportFeedbackWidgetManually_validateSupportedArrays() = runCountlyTest {
        val arr = intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val arrB = booleanArrayOf(true, false, true, false, true, false, true, false, true, false)
        val arrS = arrayOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10")
        val arrL = longArrayOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrD = doubleArrayOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrLO = arrayOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrDO = arrayOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrBO = arrayOf(true, false)
        val arrIO = arrayOf(Int.MAX_VALUE, Int.MIN_VALUE)
        val arrObj = arrayOf<Any>("1", 1, 1.1, true, 1.1f, Long.MAX_VALUE)
        val arrObjStr = arrayOf<Any>("1", "1", "1.1d", "true", "1.1f", "Long.MAX_VALUE")

        val countly = initCountly { setEventQueueSizeToSend(1) }

        val segmentation = TestUtils.map(
            "arr", arr,
            "arrB", arrB,
            "arrS", arrS,
            "arrL", arrL,
            "arrD", arrD,
            "arrLO", arrLO,
            "arrDO", arrDO,
            "arrBO", arrBO,
            "arrIO", arrIO,
            "arrObj", arrObj,
            "arrObjStr", arrObjStr, "rating", 10, "comment", "huhu",
        )

        val widgetInfo = createFeedbackWidget(FeedbackWidgetType.nps)
        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, segmentation)

        val expectedSegmentation = TestUtils.map(
            "arr", JSONArray(array = arr),
            "arrB", JSONArray(array = arrB),
            "arrS", JSONArray(array = arrS),
            "arrL", JSONArray(array = arrL),
            "arrD", JSONArray(array = arrD),
            "arrLO", JSONArray(array = arrLO),
            "arrDO", JSONArray(array = arrDO),
            "arrBO", JSONArray(array = arrBO),
            "arrIO", JSONArray(array = arrIO),
            //the float is read back as the double it prints as
            "arrObj", JSONArray(listOf("1", 1, 1.1, true, 1.1, Long.MAX_VALUE)),
            "arrObjStr", JSONArray(array = arrObjStr), "rating", 10, "comment", "huhu",
        )

        validateEventInRQ(countly, InternalEvents.npsEventKey, widgetSegmentation(expectedSegmentation), idx = 0)
        countly.halt()
    }

    /**
     * "reportFeedbackWidgetManually" with List segmentations
     * Validate that all primitive types Lists are successfully recorded
     * And that a List of Objects whose values are only primitive types is recorded too
     */
    @Test
    fun reportFeedbackWidgetManually_validateSupportedLists() = runCountlyTest {
        val arr = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val arrB = listOf(true, false, true, false, true, false, true, false, true, false)
        val arrS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10")
        val arrLO = listOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrDO = listOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrBO = listOf(true, false)
        val arrIO = listOf(Int.MAX_VALUE, Int.MIN_VALUE)
        val arrObj = listOf<Any>("1", 1, 1.1, true, Long.MAX_VALUE)
        val arrObjStr = listOf<Any>("1", "1", "1.1d", "true", "Long.MAX_VALUE")

        val countly = initCountly { setEventQueueSizeToSend(1) }

        val segmentation = TestUtils.map(
            "arr", arr,
            "arrB", arrB,
            "arrS", arrS,
            "arrLO", arrLO,
            "arrDO", arrDO,
            "arrBO", arrBO,
            "arrIO", arrIO,
            "arrObj", arrObj,
            "arrObjStr", arrObjStr, "rating", 10, "comment", "huhu",
        )

        val widgetInfo = createFeedbackWidget(FeedbackWidgetType.nps)
        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, segmentation)

        val expectedSegmentation = TestUtils.map(
            "arr", JSONArray(arr),
            "arrB", JSONArray(arrB),
            "arrS", JSONArray(arrS),
            "arrLO", JSONArray(arrLO),
            "arrDO", JSONArray(arrDO),
            "arrBO", JSONArray(arrBO),
            "arrIO", JSONArray(arrIO),
            "arrObj", JSONArray(arrObj),
            "arrObjStr", JSONArray(arrObjStr), "rating", 10, "comment", "huhu",
        )

        validateEventInRQ(countly, InternalEvents.npsEventKey, widgetSegmentation(expectedSegmentation), idx = 0)
        countly.halt()
    }

    /**
     * "reportFeedbackWidgetManually" with JSONArray segmentations
     * Validate that all primitive types JSONArrays are successfully recorded
     */
    @Test
    fun reportFeedbackWidgetManually_validateSupportedJSONArrays() = runCountlyTest {
        val arr = JSONArray(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10))
        val arrB = JSONArray(listOf(true, false, true, false, true, false, true, false, true, false))
        val arrS = JSONArray(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10"))
        val arrL = JSONArray(listOf(Long.MAX_VALUE, Long.MIN_VALUE))
        val arrD = JSONArray(listOf(Double.MAX_VALUE, Double.MIN_VALUE))
        val arrBO = JSONArray(listOf(true, false))
        val arrIO = JSONArray(listOf(Int.MAX_VALUE, Int.MIN_VALUE))
        val arrObj = JSONArray(listOf("1", 1, 1.1, true, Long.MAX_VALUE))

        val countly = initCountly { setEventQueueSizeToSend(1) }

        val segmentation = TestUtils.map(
            "arr", arr,
            "arrB", arrB,
            "arrS", arrS,
            "arrL", arrL,
            "arrD", arrD,
            "arrBO", arrBO,
            "arrIO", arrIO,
            "arrObj", arrObj, "rating", 10, "comment", "huhu",
        )

        val widgetInfo = createFeedbackWidget(FeedbackWidgetType.nps)
        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, segmentation)

        validateEventInRQ(countly, InternalEvents.npsEventKey, widgetSegmentation(segmentation), idx = 0)
        countly.halt()
    }

    /**
     * "reportFeedbackWidgetManually" with invalid data types
     * Validate that unsupported data types are not recorded
     */
    @Test
    fun reportFeedbackWidgetManually_unsupportedDataTypesSegmentation() = runCountlyTest {
        val countly = initCountly { setEventQueueSizeToSend(1) }

        val segmentation = TestUtils.map(
            "a", TestUtils.map(),
            "b", JSONObject(),
            "c", Any(),
            "d", emptySet<Any>(),
            "e", ModuleLog(), "rating", 10, "comment", "huhu",
        )

        val widgetInfo = createFeedbackWidget(FeedbackWidgetType.nps)
        countly.feedback().reportFeedbackWidgetManually(widgetInfo, null, segmentation)

        validateEventInRQ(countly, InternalEvents.npsEventKey, widgetSegmentation(TestUtils.map("rating", 10, "comment", "huhu")), idx = 0)
        countly.halt()
    }

    /** The result map the app hands over stays as the app made it, while its broken entries are left out of the event. */
    @Test
    fun reportFeedbackWidgetManually_leavesTheAppsMap() = runCountlyTest {
        val countly = initCountly { sdkInternalLimits.setMaxValueSize(2) }
        val result = linkedMapOf<String, Any?>("rating" to 7, "comment" to "long comment", "gone" to null)

        countly.feedback().reportFeedbackWidgetManually(createFeedbackWidget(FeedbackWidgetType.nps), null, result)

        assertEquals(linkedMapOf<String, Any?>("rating" to 7, "comment" to "long comment", "gone" to null), result)
        validateEventInRQ(countly, InternalEvents.npsEventKey, widgetSegmentation(TestUtils.map("rating", 7, "comment", "lo")), idx = 0)
        countly.halt()
    }

    /** The result's null values are dropped before the checks: a null rating is a missing one, a null comment none. */
    @Test
    fun reportFeedbackWidgetManually_nullValues_areDroppedBeforeTheChecks() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly { setLogListener(log) }
        val nps = createFeedbackWidget(FeedbackWidgetType.nps)

        countly.feedback().reportFeedbackWidgetManually(nps, null, TestUtils.map("rating", null, "comment", "c"))
        countly.feedback().reportFeedbackWidgetManually(nps, null, TestUtils.map("rating", 5, "comment", null))

        assertEquals(
            listOf(
                "Provided NPS widget result does not have a 'rating' field, result can't be reported",
                "Provided NPS widget result does not have a 'comment' field",
            ),
            log.messages(ModuleLog.LogLevel.Warning).filter { it.startsWith("Provided") },
        )
        validateEventInRQ(countly, InternalEvents.npsEventKey, widgetSegmentation(TestUtils.map("rating", 5)), idx = 0)
        countly.halt()
    }

    /** A null widget is reported with a warning and records nothing. */
    @Test
    fun reportFeedbackWidgetManually_nullWidget_warnsAndRecordsNothing() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly { setLogListener(log) }

        countly.feedback().reportFeedbackWidgetManually(null, null, TestUtils.map("rating", 3))

        TestUtils.assertQueueSizes(0, 0, countly)
        assertEquals(1, TestUtils.logCode(countly, "w700"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleFeedback] Can't report feedback widget data manually with 'null' widget info"))
        countly.halt()
    }

    /** Without the feedback consent a widget's result records nothing. */
    @Test
    fun reportFeedbackWidgetManually_withoutConsent_recordsNothing() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly { setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.starRating)).setLogListener(log) }

        countly.feedback().reportFeedbackWidgetManually(createFeedbackWidget(FeedbackWidgetType.rating), null, TestUtils.map("rating", 3))

        assertEquals(0, countly.countlyStore!!.getEventQueueSize())
        assertTrue(TestUtils.getCurrentRQ(countly).none { "events" in it })
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleFeedback] Can't report feedback widget data, consent is not granted"))
        countly.halt()
    }

    /** In temporary device ID mode a widget's result records nothing. */
    @Test
    fun reportFeedbackWidgetManually_inTemporaryDeviceIdMode_recordsNothing() = runCountlyTest {
        val log = LogRecorder()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server(), null).enableTemporaryDeviceIdMode().setLogListener(log))

        countly.feedback().reportFeedbackWidgetManually(createFeedbackWidget(FeedbackWidgetType.nps), null, null)

        assertEquals(0, countly.countlyStore!!.getEventQueueSize())
        assertTrue(TestUtils.getCurrentRQ(countly).none { "events" in it })
        assertTrue(log.has(ModuleLog.LogLevel.Error, "[ModuleFeedback] feedback widget result can't be reported when in temporary device ID mode"))
        countly.halt()
    }

    /** A result without a rating, or with one that is no integer, is refused with a warning for each type that needs one. */
    @Test
    fun reportFeedbackWidgetManually_badRatings_warn() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly { setLogListener(log) }
        val nps = createFeedbackWidget(FeedbackWidgetType.nps)
        val rating = createFeedbackWidget(FeedbackWidgetType.rating)

        countly.feedback().reportFeedbackWidgetManually(nps, null, TestUtils.map("comment", "c"))
        countly.feedback().reportFeedbackWidgetManually(nps, null, TestUtils.map("rating", "5"))
        countly.feedback().reportFeedbackWidgetManually(rating, null, TestUtils.map("comment", "c"))
        countly.feedback().reportFeedbackWidgetManually(rating, null, TestUtils.map("rating", 4.5))

        TestUtils.assertQueueSizes(0, 0, countly)
        assertEquals(4, TestUtils.logCode(countly, "w700"))
        assertEquals(
            listOf(
                "Provided NPS widget result does not have a 'rating' field, result can't be reported",
                "Provided NPS widget 'rating' field is not an integer, result can't be reported",
                "Provided Rating widget result does not have a 'rating' field, result can't be reported",
                "Provided Rating widget 'rating' field is not an integer, result can't be reported",
            ),
            log.messages(ModuleLog.LogLevel.Warning).filter { it.startsWith("Provided") },
        )
        countly.halt()
    }

    /**
     * A rating that is a whole number of another type is reported as the integer it stands for: a number written out
     * in Swift arrives as a Double.
     */
    @Test
    fun reportFeedbackWidgetManually_wholeNumberRatingsOfAnyType_areReportedAsIntegers() = runCountlyTest {
        val countly = initCountly()
        val nps = createFeedbackWidget(FeedbackWidgetType.nps)
        val rating = createFeedbackWidget(FeedbackWidgetType.rating)

        countly.feedback().reportFeedbackWidgetManually(nps, null, TestUtils.map("rating", 9.0, "comment", "c"))
        countly.feedback().reportFeedbackWidgetManually(rating, null, TestUtils.map("rating", 4L))

        validateEventInRQ(countly, InternalEvents.npsEventKey, widgetSegmentation(TestUtils.map("rating", 9, "comment", "c")), idx = 0)
        validateEventInEQ(countly, InternalEvents.ratingEventKey, widgetSegmentation(TestUtils.map("rating", 4)), idx = 0, eventCount = 1)
        assertEquals(0, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** A whole number that an Int can not hold is no rating, and neither is a number that is not one. */
    @Test
    fun reportFeedbackWidgetManually_numbersThatStandForNoInteger_areRefused() = runCountlyTest {
        val countly = initCountly()
        val nps = createFeedbackWidget(FeedbackWidgetType.nps)

        countly.feedback().reportFeedbackWidgetManually(nps, null, TestUtils.map("rating", 5_000_000_000L))
        countly.feedback().reportFeedbackWidgetManually(nps, null, TestUtils.map("rating", 1e12))
        countly.feedback().reportFeedbackWidgetManually(nps, null, TestUtils.map("rating", Double.NaN))
        countly.feedback().reportFeedbackWidgetManually(nps, null, TestUtils.map("rating", Double.POSITIVE_INFINITY))

        TestUtils.assertQueueSizes(0, 0, countly)
        countly.halt()
    }

    /** A rating out of its type's range is reported with a warning; an NPS result without a comment only warns. */
    @Test
    fun reportFeedbackWidgetManually_ratingsOutOfRange_warnAndRecord() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly {
            setEventQueueSizeToSend(1)
            setLogListener(log)
        }
        val nps = createFeedbackWidget(FeedbackWidgetType.nps)
        val rating = createFeedbackWidget(FeedbackWidgetType.rating)

        countly.feedback().reportFeedbackWidgetManually(nps, null, TestUtils.map("rating", -1))
        countly.feedback().reportFeedbackWidgetManually(nps, null, TestUtils.map("rating", 11, "comment", "c"))
        countly.feedback().reportFeedbackWidgetManually(nps, null, TestUtils.map("rating", 0, "comment", "c"))
        countly.feedback().reportFeedbackWidgetManually(nps, null, TestUtils.map("rating", 10, "comment", "c"))
        countly.feedback().reportFeedbackWidgetManually(rating, null, TestUtils.map("rating", 0))
        countly.feedback().reportFeedbackWidgetManually(rating, null, TestUtils.map("rating", 6))
        countly.feedback().reportFeedbackWidgetManually(rating, null, TestUtils.map("rating", 1))
        countly.feedback().reportFeedbackWidgetManually(rating, null, TestUtils.map("rating", 5))

        assertEquals(8, TestUtils.getCurrentRQ(countly).size)
        assertEquals(4, TestUtils.logCode(countly, "w700"))
        val warnings = log.messages(ModuleLog.LogLevel.Warning).filter { it.startsWith("Provided") }
        assertEquals(
            listOf(
                "Provided NPS widget 'rating' value is out of bounds of the required value '[0;10]', it is probably an error",
                "Provided NPS widget result does not have a 'comment' field",
                "Provided NPS widget 'rating' value is out of bounds of the required value '[0;10]', it is probably an error",
                "Provided Rating widget 'rating' value is out of bounds of the required value '[1;5]', it is probably an error",
                "Provided Rating widget 'rating' value is out of bounds of the required value '[1;5]', it is probably an error",
            ),
            warnings,
        )
        validateEventInRQ(countly, InternalEvents.npsEventKey, widgetSegmentation(TestUtils.map("rating", -1)), idx = 0, rqCount = 8)
        validateEventInRQ(countly, InternalEvents.ratingEventKey, widgetSegmentation(TestUtils.map("rating", 6)), idx = 5, rqCount = 8)
        countly.halt()
    }

    /** Widget data that names another widget or type only warns; the result is reported. */
    @Test
    fun reportFeedbackWidgetManually_mismatchedWidgetData_warnsAndRecords() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly { setLogListener(log) }
        val mismatched = buildJsonObject {
            put("_id", "other")
            put("type", "rating")
        }

        countly.feedback().reportFeedbackWidgetManually(createFeedbackWidget(FeedbackWidgetType.nps), mismatched, null)
        countly.feedback().reportFeedbackWidgetManually(createFeedbackWidget(FeedbackWidgetType.survey), mismatched, null)
        countly.feedback().reportFeedbackWidgetManually(createFeedbackWidget(FeedbackWidgetType.rating), buildJsonObject { put("_id", "1234") }, null)
        countly.feedback().reportFeedbackWidgetManually(createFeedbackWidget(FeedbackWidgetType.nps), buildJsonObject { put("_id", "1234"); put("type", "nps") }, null)

        assertEquals(
            listOf(
                "[ModuleFeedback] id in widget info does not match the id in widget data",
                "[ModuleFeedback] type in widget data [rating] does not match the type in widget info [nps]",
                "[ModuleFeedback] id in widget info does not match the id in widget data",
                "[ModuleFeedback] type in widget data [rating] does not match the type in widget info [survey]",
                "[ModuleFeedback] type in widget data [] does not match the type in widget info [rating]",
            ),
            log.messages(ModuleLog.LogLevel.Warning).filter { it.startsWith("[ModuleFeedback]") },
        )
        assertEquals(0, TestUtils.logCode(countly, "w700"))
        validateEventInRQ(countly, InternalEvents.surveyEventKey, widgetSegmentation(TestUtils.map("closed", "1")), idx = 1, rqCount = 3)
        countly.halt()
    }

    /** The widget list is asked from the server with the SDK's request, and its answer parsed into the widgets. */
    @Test
    fun getAvailableFeedbackWidgets_asksTheServerAndParsesTheAnswer() = runCountlyTest {
        listAnswer = "{\"result\":[{\"_id\":\"a\",\"type\":\"nps\",\"name\":\"n\",\"tg\":[\"t\"]},{\"_id\":\"b\",\"type\":\"survey\",\"name\":\"s\",\"tg\":[]}]}"
        val countly = initCountly()

        val heard = mutableListOf<Pair<List<CountlyFeedbackWidget>?, String?>>()
        countly.feedback().getAvailableFeedbackWidgets { widgets, error -> heard += widgets to error }
        runCurrent()

        val request = listRequests().single()
        assertEquals("/o/sdk", request.path)
        TestUtils.validateRequiredParams(request.params)
        assertEquals(
            listOf<Pair<List<CountlyFeedbackWidget>?, String?>>(
                listOf(widget(FeedbackWidgetType.nps, "n", "a", listOf("t")), widget(FeedbackWidgetType.survey, "s", "b", emptyList())) to null,
            ),
            heard,
        )
        countly.halt()
    }

    /** Without a callback the widget list is not asked for. */
    @Test
    fun getAvailableFeedbackWidgets_withoutCallback_warns() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly { setLogListener(log) }

        countly.feedback().getAvailableFeedbackWidgets(null)
        runCurrent()

        assertTrue(listRequests().isEmpty())
        assertEquals(1, TestUtils.logCode(countly, "w700"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleFeedback] available feedback widget list can't be retrieved without a callback"))
        countly.halt()
    }

    /** Without the feedback consent the callback hears the consent error and nothing is asked. */
    @Test
    fun getAvailableFeedbackWidgets_withoutConsent_answersWithAnError() = runCountlyTest {
        val countly = initCountly { setRequiresConsent(true) }

        val heard = mutableListOf<Pair<List<CountlyFeedbackWidget>?, String?>>()
        countly.feedback().getAvailableFeedbackWidgets { widgets, error -> heard += widgets to error }
        runCurrent()

        assertEquals(listOf<Pair<List<CountlyFeedbackWidget>?, String?>>(null to "Consent is not granted"), heard)
        assertTrue(listRequests().isEmpty())
        countly.halt()
    }

    /** In temporary device ID mode the callback hears why and nothing is asked. */
    @Test
    fun getAvailableFeedbackWidgets_inTemporaryDeviceIdMode_answersWithAnError() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server(), null).enableTemporaryDeviceIdMode())

        val heard = mutableListOf<Pair<List<CountlyFeedbackWidget>?, String?>>()
        countly.feedback().getAvailableFeedbackWidgets { widgets, error -> heard += widgets to error }
        runCurrent()

        val error = "[ModuleFeedback] available feedback widget list can't be retrieved when in temporary device ID mode"
        assertEquals(listOf<Pair<List<CountlyFeedbackWidget>?, String?>>(null to error), heard)
        assertTrue(listRequests().isEmpty())
        countly.halt()
    }

    /** When the server can not be reached the callback hears the connection error. */
    @Test
    fun getAvailableFeedbackWidgets_withoutAnAnswer_answersWithAnError() = runCountlyTest {
        listAnswer = null
        val countly = initCountly()

        val heard = mutableListOf<Pair<List<CountlyFeedbackWidget>?, String?>>()
        countly.feedback().getAvailableFeedbackWidgets { widgets, error -> heard += widgets to error }
        runCurrent()

        val error = "Not possible to retrieve widget list. Probably due to lack of connection to the server"
        assertEquals(listOf<Pair<List<CountlyFeedbackWidget>?, String?>>(null to error), heard)
        countly.halt()
    }

    /** A list still on its way at halt is reported as stopped, once: its answer, arriving later, is dropped. */
    @Test
    fun getAvailableFeedbackWidgets_inFlightAtHalt_answersWithAnError() = runCountlyTest {
        val release = CompletableDeferred<Unit>()
        server().onRequest = { if (it.params["method"] == "feedback") release.await() }
        listAnswer = "{\"result\":[]}"
        val countly = initCountly()

        val heard = mutableListOf<Pair<List<CountlyFeedbackWidget>?, String?>>()
        countly.feedback().getAvailableFeedbackWidgets { widgets, error -> heard += widgets to error }
        runCurrent()
        assertEquals(1, listRequests().size, "the list must still be in flight")
        assertTrue(heard.isEmpty())

        countly.halt()
        release.complete(Unit)
        runCurrent()

        assertEquals(listOf<Pair<List<CountlyFeedbackWidget>?, String?>>(null to "The instance was stopped before the widget list arrived"), heard)
    }

    /** A widget list asked through a feedback handle kept past halt is answered at once with an error. */
    @Test
    fun getAvailableFeedbackWidgets_afterHalt_answersWithAnError() = runCountlyTest {
        val countly = initCountly()
        val feedback = countly.feedback()
        countly.halt()

        val heard = mutableListOf<Pair<List<CountlyFeedbackWidget>?, String?>>()
        feedback.getAvailableFeedbackWidgets { widgets, error -> heard += widgets to error }

        assertEquals(listOf<Pair<List<CountlyFeedbackWidget>?, String?>>(null to notLiveHandleError), heard)
    }

    /**
     * A widget list whose answer arrives after halt is dropped: halt told the callback already. The module is halted
     * on its own here, as the teardown that halts it also stops the answer arriving.
     */
    @Test
    fun getAvailableFeedbackWidgets_answerAfterHalt_isDropped() = runCountlyTest {
        val release = CompletableDeferred<Unit>()
        server().onRequest = { if (it.params["method"] == "feedback") release.await() }
        listAnswer = "{\"result\":[{\"_id\":\"a\",\"type\":\"nps\",\"name\":\"n\",\"tg\":[]}]}"
        val countly = initCountly()

        val heard = mutableListOf<Pair<List<CountlyFeedbackWidget>?, String?>>()
        countly.feedback().getAvailableFeedbackWidgets { widgets, error -> heard += widgets to error }
        runCurrent()
        assertEquals(1, listRequests().size, "the list must still be in flight")

        countly.moduleFeedback!!.halt()
        release.complete(Unit)
        runCurrent()

        assertEquals(listOf<Pair<List<CountlyFeedbackWidget>?, String?>>(null to "The instance was stopped before the widget list arrived"), heard)
        countly.halt()
    }

    /** A widget's data is asked from its type's endpoint with the widget's parameters, and handed over as JSON. */
    @Test
    fun getFeedbackWidgetData_asksTheTypesEndpoint() = runCountlyTest {
        dataAnswer = "{\"_id\":\"a b&c\",\"type\":\"nps\",\"msg\":{\"mainQuestion\":\"How likely?\"},\"tg\":[\"/\"],\"version\":2}"
        val countly = initCountly()

        val heard = mutableListOf<Pair<JsonObject?, String?>>()
        for (type in FeedbackWidgetType.entries) {
            countly.feedback().getFeedbackWidgetData(CountlyFeedbackWidget("a b&c", type, "name", emptyList())) { data, error -> heard += data to error }
            runCurrent()
        }

        assertEquals(listOf("/o/surveys/survey/widget", "/o/surveys/nps/widget", "/o/surveys/rating/widget"), dataRequests().map { it.path })
        for (request in dataRequests()) {
            //the connection adds the checksum to every request it sends
            assertEquals(
                mapOf(
                    "widget_id" to "a b&c",
                    "shown" to "1",
                    "sdk_version" to SDK_VERSION,
                    "sdk_name" to SDK_NAME,
                    "platform" to WIDGET_PLATFORM,
                    "app_version" to "1.0",
                ),
                request.params - ModuleRequestQueue.CHECKSUM_256_KEY,
            )
        }
        val expected = Json.parseToJsonElement(dataAnswer!!).jsonObject
        assertEquals(List<Pair<JsonObject?, String?>>(3) { expected to null }, heard)
        countly.halt()
    }

    /** Without a callback or a widget, a widget's data is not asked for. */
    @Test
    fun getFeedbackWidgetData_withoutCallbackOrWidget_warns() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly { setLogListener(log) }

        var heard = 0
        countly.feedback().getFeedbackWidgetData(createFeedbackWidget(FeedbackWidgetType.nps), null)
        countly.feedback().getFeedbackWidgetData(null) { _, _ -> heard++ }
        runCurrent()

        assertTrue(dataRequests().isEmpty())
        assertEquals(0, heard)
        assertEquals(2, TestUtils.logCode(countly, "w700"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleFeedback] Feedback widget data can't be retrieved without a callback"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleFeedback] Feedback widget data if provided widget is 'null'"))
        countly.halt()
    }

    /** Without the feedback consent, or in temporary device ID mode, the callback hears why and nothing is asked. */
    @Test
    fun getFeedbackWidgetData_withoutConsentOrInTemporaryDeviceIdMode_answersWithAnError() = runCountlyTest {
        val withoutConsent = initCountly { setRequiresConsent(true) }
        val heard = mutableListOf<Pair<JsonObject?, String?>>()
        withoutConsent.feedback().getFeedbackWidgetData(createFeedbackWidget(FeedbackWidgetType.nps)) { data, error -> heard += data to error }
        withoutConsent.halt()

        val temporary = Countly().init(TestUtils.createBaseConfig(testScheduler, server(), null).enableTemporaryDeviceIdMode())
        temporary.feedback().getFeedbackWidgetData(createFeedbackWidget(FeedbackWidgetType.nps)) { data, error -> heard += data to error }
        runCurrent()

        assertEquals(
            listOf<Pair<JsonObject?, String?>>(
                null to "Consent is not granted",
                null to "[ModuleFeedback] Feedback widget data can't be retrieved when in temporary device ID mode",
            ),
            heard,
        )
        assertTrue(dataRequests().isEmpty())
        temporary.halt()
    }

    /** When the server can not be reached the callback hears the connection error. */
    @Test
    fun getFeedbackWidgetData_withoutAnAnswer_answersWithAnError() = runCountlyTest {
        dataAnswer = null
        val countly = initCountly()

        val heard = mutableListOf<Pair<JsonObject?, String?>>()
        countly.feedback().getFeedbackWidgetData(createFeedbackWidget(FeedbackWidgetType.survey)) { data, error -> heard += data to error }
        runCurrent()

        val error = "Not possible to retrieve widget data. Probably due to lack of connection to the server"
        assertEquals(listOf<Pair<JsonObject?, String?>>(null to error), heard)
        countly.halt()
    }

    /** A widget's data still on its way at halt is reported as stopped, once: its answer, arriving later, is dropped. */
    @Test
    fun getFeedbackWidgetData_inFlightAtHalt_answersWithAnError() = runCountlyTest {
        val release = CompletableDeferred<Unit>()
        server().onRequest = { if (it.path.startsWith("/o/surveys/")) release.await() }
        dataAnswer = "{\"_id\":\"1234\"}"
        val countly = initCountly()

        val heard = mutableListOf<Pair<JsonObject?, String?>>()
        countly.feedback().getFeedbackWidgetData(createFeedbackWidget(FeedbackWidgetType.rating)) { data, error -> heard += data to error }
        runCurrent()
        assertEquals(1, dataRequests().size, "the data must still be in flight")
        assertTrue(heard.isEmpty())

        countly.halt()
        release.complete(Unit)
        runCurrent()

        assertEquals(listOf<Pair<JsonObject?, String?>>(null to "The instance was stopped before the widget data arrived"), heard)
    }

    /**
     * A widget's data whose answer arrives after halt is dropped: halt told the callback already. The module is halted
     * on its own here, as the teardown that halts it also stops the answer arriving.
     */
    @Test
    fun getFeedbackWidgetData_answerAfterHalt_isDropped() = runCountlyTest {
        val release = CompletableDeferred<Unit>()
        server().onRequest = { if (it.path.startsWith("/o/surveys/")) release.await() }
        dataAnswer = "{\"_id\":\"1234\"}"
        val countly = initCountly()

        val heard = mutableListOf<Pair<JsonObject?, String?>>()
        countly.feedback().getFeedbackWidgetData(createFeedbackWidget(FeedbackWidgetType.nps)) { data, error -> heard += data to error }
        runCurrent()
        assertEquals(1, dataRequests().size, "the data must still be in flight")

        countly.moduleFeedback!!.halt()
        release.complete(Unit)
        runCurrent()

        assertEquals(listOf<Pair<JsonObject?, String?>>(null to "The instance was stopped before the widget data arrived"), heard)
        countly.halt()
    }

    /** Halt lets go of the interface the app reaches the module through. */
    @Test
    fun halt_dropsTheInterface() = runCountlyTest {
        val countly = initCountly()
        val module = countly.moduleFeedback!!

        countly.halt()

        assertNull(module.feedbackInterface)
        assertNull(countly.moduleFeedback)
    }

    /** The feedback widget upstream's tests build: "1234" of [type], named "someName", without tags. */
    private fun createFeedbackWidget(type: FeedbackWidgetType): CountlyFeedbackWidget = CountlyFeedbackWidget("1234", type, "someName", emptyList())

    /** A widget as the list parses it, without a version. */
    private fun widget(type: FeedbackWidgetType, name: String, id: String, tags: List<String>): CountlyFeedbackWidget =
        CountlyFeedbackWidget(id, type, name, tags, null)

    /** [segmentation] with the platform, app version and widget ID every feedback widget event carries. */
    private fun widgetSegmentation(segmentation: Map<String, Any?>, widgetId: String = "1234"): Map<String, Any?> =
        segmentation + mapOf("platform" to WIDGET_PLATFORM, "app_version" to "1.0", "widget_id" to widgetId)

    /** A map of the alternating keys and values in [pairs] as Java code can build it, with a null key among them. */
    @Suppress("UNCHECKED_CAST")
    private fun javaMap(vararg pairs: Any?): MutableMap<String, Any?> {
        val values = LinkedHashMap<String?, Any?>()
        for (index in pairs.indices step 2) {
            values[pairs[index] as String?] = pairs[index + 1]
        }
        return values as MutableMap<String, Any?>
    }
}

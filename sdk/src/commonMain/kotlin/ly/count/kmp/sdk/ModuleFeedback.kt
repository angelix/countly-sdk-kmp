// The feedback widgets an app shows with its own interface: retrieving the widgets available for the device ID and a
// widget's data from the server, and reporting a widget's result, or its closing, as the event the dashboard reads.
// Each retrieval tells its callback once, also when it is refused or the instance halts before the server answers,
// and has a suspend counterpart returning what the callback hears.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.JsonObject
import ly.count.kmp.sdk.internal.json.JSONObject
import ly.count.kmp.sdk.internal.json.toJSONObject
import ly.count.kmp.sdk.internal.json.toJsonObject
import kotlin.coroutines.resume
import kotlin.jvm.JvmSynthetic

/** The feedback widgets of an SDK instance; the app reaches them through [Feedback]. */
public class ModuleFeedback internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    /** The kinds of feedback widget, named as the server names them. */
    public enum class FeedbackWidgetType { survey, nps, rating }

    /**
     * A feedback widget, as the widget list describes it.
     *
     * @property widgetId the widget's ID
     * @property type the widget's kind
     * @property name the widget's name, empty when the server gave none
     * @property tags the widget's tags
     * @property widgetVersion the widget's version, null when the server gave none
     */
    public data class CountlyFeedbackWidget(
        val widgetId: String,
        val type: FeedbackWidgetType,
        val name: String,
        val tags: List<String>,
        val widgetVersion: String? = null,
    )

    /**
     * Hears the feedback widgets available for the device ID, or why they could not be retrieved. On Android and
     * iOS it is called on the main thread.
     */
    public fun interface RetrieveFeedbackWidgets {
        /**
         * Called once, when the widget list is retrieved or could not be.
         *
         * @param retrievedWidgets the widgets, null when they could not be retrieved
         * @param error why they could not be retrieved, null when they were
         */
        public fun onFinished(retrievedWidgets: List<CountlyFeedbackWidget>?, error: String?)
    }

    /**
     * Hears a feedback widget's data, or why it could not be retrieved. On Android and iOS it is called on the main
     * thread.
     */
    public fun interface RetrieveFeedbackWidgetData {
        /**
         * Called once, when the widget's data is retrieved or could not be.
         *
         * @param retrievedWidgetData the widget's data, as the server answered with it, null when it could not be retrieved
         * @param error why it could not be retrieved, null when it was
         */
        public fun onFinished(retrievedWidgetData: JsonObject?, error: String?)
    }

    internal val cachedAppVersion: String = deviceInfo.appVersion()
    private val iRGenerator: ImmediateRequestGenerator = config.immediateRequestGenerator!!

    //the callbacks waiting for a widget list or a widget's data; halt tells them, as no answer arrives after it
    private val waitingCallbacks = WaitingCallbacks()

    //interface for SDK users
    internal var feedbackInterface: Feedback? = null

    init {
        L.v("[ModuleFeedback] Initialising")

        feedbackInterface = Feedback()
    }

    internal fun getAvailableFeedbackWidgetsInternal(devCallback: RetrieveFeedbackWidgets?) {
        L.d("[ModuleFeedback] calling 'getAvailableFeedbackWidgetsInternal', callback set:[${devCallback != null}]")

        if (devCallback == null) {
            L.w("[ModuleFeedback] available feedback widget list can't be retrieved without a callback")
            healthTracker.recordLogCode("w700")
            return
        }

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.feedback)) {
            report(devCallback, null, "Consent is not granted")
            return
        }

        if (deviceIdProvider.isTemporaryIdEnabled()) {
            L.e("[ModuleFeedback] available feedback widget list can't be retrieved when in temporary device ID mode")
            report(devCallback, null, "[ModuleFeedback] available feedback widget list can't be retrieved when in temporary device ID mode")
            return
        }

        val cp = requestQueueProvider.createConnectionProcessor()
        val networkingIsEnabled = cp.configProvider.getNetworkingEnabled()

        val requestData = requestQueueProvider.prepareFeedbackListRequest()

        val waiting = waitingCallbacks.await { report(devCallback, null, listStoppedError) } ?: return

        iRGenerator.CreateImmediateRequestMaker().doWork(requestData, "/o/sdk", cp, false, networkingIsEnabled, { checkResponse ->
            if (!waiting.take()) {
                L.d("[ModuleFeedback] the instance was halted before the widget list arrived, dropping it")
                return@doWork
            }

            if (checkResponse == null) {
                L.d("[ModuleFeedback] Not possible to retrieve widget list. Probably due to lack of connection to the server")
                report(devCallback, null, "Not possible to retrieve widget list. Probably due to lack of connection to the server")
                return@doWork
            }

            L.d("[ModuleFeedback] Retrieved request: [$checkResponse]")

            val feedbackEntries = parseFeedbackList(checkResponse, L)

            report(devCallback, feedbackEntries, null)
        }, L)
    }

    /**
     * Retrieves the data of [widgetInfo] for [devCallback], which hears it once, or why it could not be retrieved.
     *
     * @return false when [devCallback] is not told: without a callback or a widget nothing is retrieved
     */
    internal fun getFeedbackWidgetDataInternal(widgetInfo: CountlyFeedbackWidget?, devCallback: RetrieveFeedbackWidgetData?): Boolean {
        L.d("[ModuleFeedback] calling 'getFeedbackWidgetDataInternal', callback set:[${devCallback != null}]")

        if (devCallback == null) {
            L.w("[ModuleFeedback] Feedback widget data can't be retrieved without a callback")
            healthTracker.recordLogCode("w700")
            return false
        }

        if (widgetInfo == null) {
            L.w("[ModuleFeedback] Feedback widget data if provided widget is 'null'")
            healthTracker.recordLogCode("w700")
            return false
        }

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.feedback)) {
            report(devCallback, null, "Consent is not granted")
            return true
        }

        if (deviceIdProvider.isTemporaryIdEnabled()) {
            L.e("[ModuleFeedback] Feedback widget data can't be retrieved when in temporary device ID mode")
            report(devCallback, null, "[ModuleFeedback] Feedback widget data can't be retrieved when in temporary device ID mode")
            return true
        }

        val widgetDataEndpoint = when (widgetInfo.type) {
            //https://xxxx.count.ly/o/surveys/survey/widget?widget_id=601345cf5e313f74&shown=1platform=Android&app_version=7
            FeedbackWidgetType.survey -> "/o/surveys/survey/widget"
            //https://xxxx.count.ly/o/surveys/nps/widget?widget_id=601345cf5e313f74&shown=1platform=Android&app_version=7
            FeedbackWidgetType.nps -> "/o/surveys/nps/widget"
            FeedbackWidgetType.rating -> "/o/surveys/rating/widget"
        }

        val requestData = buildString {
            append("widget_id=")
            append(UtilsNetworking.urlEncodeString(widgetInfo.widgetId))
            append("&shown=1")
            append("&sdk_version=")
            append(UtilsNetworking.urlEncodeString(_cly.COUNTLY_SDK_VERSION_STRING))
            append("&sdk_name=")
            append(UtilsNetworking.urlEncodeString(_cly.COUNTLY_SDK_NAME))
            append("&platform=")
            append(WIDGET_PLATFORM)
            append("&app_version=")
            append(UtilsNetworking.urlEncodeString(cachedAppVersion))
        }

        val cp = requestQueueProvider.createConnectionProcessor()
        val networkingIsEnabled = cp.configProvider.getNetworkingEnabled()

        L.d("[ModuleFeedback] Using following request params for retrieving widget data:[$requestData]")

        val waiting = waitingCallbacks.await { report(devCallback, null, dataStoppedError) } ?: return true

        iRGenerator.CreateImmediateRequestMaker().doWork(requestData, widgetDataEndpoint, cp, false, networkingIsEnabled, { checkResponse ->
            if (!waiting.take()) {
                L.d("[ModuleFeedback] the instance was halted before the widget data arrived, dropping it")
                return@doWork
            }

            if (checkResponse == null) {
                L.d("[ModuleFeedback] Not possible to retrieve widget data. Probably due to lack of connection to the server")
                report(devCallback, null, "Not possible to retrieve widget data. Probably due to lack of connection to the server")
                return@doWork
            }

            L.d("[ModuleFeedback] Retrieved widget data request: [$checkResponse]")

            report(devCallback, checkResponse.toJsonObject(), null)
        }, L)
        return true
    }

    /**
     * Report widget info and do data validation
     *
     * @param widgetInfo identifies the specific widget for which the feedback is filled out
     * @param widgetData widget data for this specific widget
     * @param widgetResult segmentation of the filled out feedback. If this segmentation is null, it will be assumed that the survey was closed before completion and mark it appropriately
     */
    internal fun reportFeedbackWidgetManuallyInternal(widgetInfo: CountlyFeedbackWidget?, widgetData: JSONObject?, widgetResult: Map<String, Any?>?) {
        if (widgetInfo == null) {
            L.w("[ModuleFeedback] Can't report feedback widget data manually with 'null' widget info")
            healthTracker.recordLogCode("w700")
            return
        }

        L.d("[ModuleFeedback] reportFeedbackWidgetManuallyInternal, widgetData set:[${widgetData != null}, widget id:[${widgetInfo.widgetId}], widget type:[${widgetInfo.type}], widget result set:[${widgetResult != null}]")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.feedback)) {
            L.w("[ModuleFeedback] Can't report feedback widget data, consent is not granted")
            return
        }

        if (deviceIdProvider.isTemporaryIdEnabled()) {
            L.e("[ModuleFeedback] feedback widget result can't be reported when in temporary device ID mode")
            return
        }

        //a copy, so that the app's map stays as the app made it
        val result = widgetResult?.let { LinkedHashMap(it) }

        if (result != null) {
            //removing broken values first, the entries with a null or empty key or a null value among them
            UtilsInternalLimits.removeUnsupportedDataTypes(result, L)

            for (entry in result.entries) {
                val value = entry.value
                if (value is String) {
                    // TODO, if applicable think about applying key and segmentation count limit for the widget result
                    val truncatedValue = UtilsInternalLimits.truncateValueSize(value, _cly.sdkInternalLimits.maxValueSize!!, L, "[ModuleFeedback] reportFeedbackWidgetManuallyInternal")
                    if (truncatedValue != value) {
                        entry.setValue(truncatedValue)
                    }
                }
            }

            when (widgetInfo.type) {
                FeedbackWidgetType.nps -> {
                    //in case a nps widget was completed
                    if (!result.containsKey("rating")) {
                        L.w("Provided NPS widget result does not have a 'rating' field, result can't be reported")
                        healthTracker.recordLogCode("w700")
                        return
                    }

                    //check rating data type
                    val ratingValue = integerOf(result["rating"])
                    if (ratingValue == null) {
                        L.w("Provided NPS widget 'rating' field is not an integer, result can't be reported")
                        healthTracker.recordLogCode("w700")
                        return
                    }
                    result["rating"] = ratingValue

                    //check rating value range
                    if (ratingValue < 0 || ratingValue > 10) {
                        L.w("Provided NPS widget 'rating' value is out of bounds of the required value '[0;10]', it is probably an error")
                        healthTracker.recordLogCode("w700")
                    }

                    if (!result.containsKey("comment")) {
                        L.w("Provided NPS widget result does not have a 'comment' field")
                    }
                }

                FeedbackWidgetType.survey -> {
                    //in case a survey widget was completed
                }

                FeedbackWidgetType.rating -> {
                    //in case a rating widget was completed
                    if (!result.containsKey("rating")) {
                        L.w("Provided Rating widget result does not have a 'rating' field, result can't be reported")
                        healthTracker.recordLogCode("w700")
                        return
                    }

                    //check rating data type
                    val ratingValue = integerOf(result["rating"])
                    if (ratingValue == null) {
                        L.w("Provided Rating widget 'rating' field is not an integer, result can't be reported")
                        healthTracker.recordLogCode("w700")
                        return
                    }
                    result["rating"] = ratingValue

                    //check rating value range
                    if (ratingValue < 1 || ratingValue > 5) {
                        L.w("Provided Rating widget 'rating' value is out of bounds of the required value '[1;5]', it is probably an error")
                        healthTracker.recordLogCode("w700")
                    }
                }
            }
        }

        if (widgetData == null) {
            L.d("[ModuleFeedback] reportFeedbackWidgetManuallyInternal, widgetData is 'null', no validation will be done")
        } else {
            //perform data validation

            val idInData = widgetData.optString("_id")

            if (widgetInfo.widgetId != idInData) {
                L.w("[ModuleFeedback] id in widget info does not match the id in widget data")
            }

            //the type names are the server's names of the types
            val typeInData = widgetData.optString("type")

            if (widgetInfo.type.name != typeInData) {
                L.w("[ModuleFeedback] type in widget data [$typeInData] does not match the type in widget info [${widgetInfo.type}]")
            }
        }

        val usedEventKey = when (widgetInfo.type) {
            //event when closed
            //{"key":"[CLY]_nps","segmentation":{"widget_id":"600e9d2e563e892016316339","platform":"android","app_version":"0.0","closed":1},"timestamp":1611570486021,"hour":15,"dow":1}

            //event when answered
            //{"key":"[CLY]_nps","segmentation":{"widget_id":"600e9b24563e89201631631f","platform":"android","app_version":"0.0","rating":10,"comment":"Thanks"},"timestamp":1611570182023,"hour":15,"dow":1}
            FeedbackWidgetType.nps -> InternalEvents.npsEventKey

            //event when closed
            //{"key":"[CLY]_survey","segmentation":{"widget_id":"600e9e0b563e89201631633e","platform":"android","app_version":"0.0","closed":1},"timestamp":1611570709449,"hour":16,"dow":1}

            //event when answered
            //{"key":"[CLY]_survey","segmentation":{"widget_id":"600e9e0b563e89201631633e","platform":"android","app_version":"0.0","answ-1611570700-0":"ch1611570700-0"},"timestamp":1611570895465,"hour":16,"dow":1}
            FeedbackWidgetType.survey -> InternalEvents.surveyEventKey

            //event when closed
            // {"key":"[CLY]_star_rating","count":1,"timestamp":1671783040088,"hour":11,"dow":5,"segmentation":{"app_version":"1.0","widget_id":"614871419f030e44be07d82f","closed":"1","platform":"android"}

            //event when answered
            //{"key":"[CLY]_star_rating","count":1,"segmentation":{"widget_id":"614871419f030e44be07d82f","contactMe":false,"platform":"android","app_version":"1","platform_version_rate":"","rating":4,"email":"","comment":""}
            FeedbackWidgetType.rating -> InternalEvents.ratingEventKey
        }

        val segm = LinkedHashMap<String, Any?>()
        segm["platform"] = WIDGET_PLATFORM
        segm["app_version"] = cachedAppVersion
        segm["widget_id"] = widgetInfo.widgetId

        if (result == null) {
            //mark as closed
            segm["closed"] = "1"
        } else {
            //widget was filled out
            //merge given segmentation
            segm.putAll(result)
        }

        eventProvider.recordEventInternal(usedEventKey, segm, 1, 0.0, 0.0, null, null)
    }

    /**
     * The integer [value] stands for: an Int, or a number of another type without a fraction that an Int can hold, as
     * a number an app written in Swift writes out reaches the SDK as a Double. Null for anything else.
     */
    private fun integerOf(value: Any?): Int? {
        if (value is Int) {
            return value
        }
        val number = (value as? Number)?.toDouble() ?: return null
        return if (number % 1.0 == 0.0 && number >= Int.MIN_VALUE && number <= Int.MAX_VALUE) number.toInt() else null
    }

    /** Tells the app's widget list [callback] the widgets, or why they could not be retrieved, as [callApp] says. */
    private fun report(callback: RetrieveFeedbackWidgets, widgets: List<CountlyFeedbackWidget>?, error: String?) {
        callApp(callback, "A feedback callback") { it.onFinished(widgets, error) }
    }

    /** Tells the app's widget data [callback] the data, or why it could not be retrieved, as [callApp] says. */
    private fun report(callback: RetrieveFeedbackWidgetData, data: JsonObject?, error: String?) {
        callApp(callback, "A feedback callback") { it.onFinished(data, error) }
    }

    override fun halt() {
        feedbackInterface = null

        waitingCallbacks.halt { ex -> L.e("[ModuleFeedback] halt, a callback waiting for an answer failed, [$ex]") }
    }

    /** Retrieving the feedback widgets and their data for the app's own interface, and reporting their results. */
    public inner class Feedback internal constructor() {
        /**
         * Get a list of available feedback widgets for this device ID
         *
         * @param callback hears the widgets, or why they could not be retrieved
         */
        public fun getAvailableFeedbackWidgets(callback: RetrieveFeedbackWidgets?) {
            synchronized(_cly.lock) {
                L.i("[Feedback] Trying to retrieve feedback widget list")
                if (!isLiveHandle("[Feedback] getAvailableFeedbackWidgets")) {
                    callback?.let { report(it, null, notLiveHandleError) }
                    return
                }

                getAvailableFeedbackWidgetsInternal(callback)
            }
        }

        /**
         * Get a list of available feedback widgets for this device ID, and return what [RetrieveFeedbackWidgets]
         * would hear: the widgets, or why they could not be retrieved.
         */
        @JvmSynthetic
        public suspend fun getAvailableFeedbackWidgets(): FeedbackWidgetsResult = suspendCancellableCoroutine { continuation ->
            getAvailableFeedbackWidgets(
                object : RetrieveFeedbackWidgets, ResumesACoroutine {
                    override fun onFinished(retrievedWidgets: List<CountlyFeedbackWidget>?, error: String?) {
                        continuation.resume(FeedbackWidgetsResult(retrievedWidgets, error))
                    }
                },
            )
        }

        /**
         * Download data for a specific widget so that it can be displayed with a custom UI
         * When requesting this data, it will count as a shown widget (will increment that "shown" count in the dashboard)
         *
         * @param widgetInfo the widget, as the widget list gave it
         * @param callback hears the widget's data, or why it could not be retrieved
         */
        public fun getFeedbackWidgetData(widgetInfo: CountlyFeedbackWidget?, callback: RetrieveFeedbackWidgetData?) {
            retrieveWidgetData(widgetInfo, callback)
        }

        /**
         * Download data for a specific widget so that it can be displayed with a custom UI, and return what
         * [RetrieveFeedbackWidgetData] would hear: the data, or why it could not be retrieved, also for a null widget.
         * When requesting this data, it will count as a shown widget (will increment that "shown" count in the dashboard)
         *
         * @param widgetInfo the widget, as the widget list gave it
         */
        @JvmSynthetic
        public suspend fun getFeedbackWidgetData(widgetInfo: CountlyFeedbackWidget?): FeedbackWidgetDataResult = suspendCancellableCoroutine { continuation ->
            val told = retrieveWidgetData(
                widgetInfo,
                object : RetrieveFeedbackWidgetData, ResumesACoroutine {
                    override fun onFinished(retrievedWidgetData: JsonObject?, error: String?) {
                        continuation.resume(FeedbackWidgetDataResult(retrievedWidgetData, error))
                    }
                },
            )
            if (!told) {
                continuation.resume(FeedbackWidgetDataResult(null, nullWidgetError))
            }
        }

        /** Retrieves the data of [widgetInfo] for [callback]; false when [callback] is not told. */
        private fun retrieveWidgetData(widgetInfo: CountlyFeedbackWidget?, callback: RetrieveFeedbackWidgetData?): Boolean {
            synchronized(_cly.lock) {
                L.i("[Feedback] Trying to retrieve feedback widget data")
                if (!isLiveHandle("[Feedback] getFeedbackWidgetData")) {
                    callback?.let { report(it, null, notLiveHandleError) }
                    return callback != null
                }

                return getFeedbackWidgetDataInternal(widgetInfo, callback)
            }
        }

        /**
         * Manually report a feedback widget in case a custom interface was used
         * In case widgetResult is passed as "null", it would be assumed that the widget was cancelled
         *
         * @param widgetInfo the widget, as the widget list gave it
         * @param widgetData the widget's data, as [getFeedbackWidgetData] gave it, to check the widget against
         * @param widgetResult the widget's result: a "rating" for an NPS or rating widget, which is an integer or a
         * whole number of another type, and the answers
         */
        public fun reportFeedbackWidgetManually(widgetInfo: CountlyFeedbackWidget?, widgetData: JsonObject?, widgetResult: Map<String, Any?>?) {
            synchronized(_cly.lock) {
                L.i("[Feedback] Trying to report feedback widget manually")
                if (!isLiveHandle("[Feedback] reportFeedbackWidgetManually")) {
                    return
                }

                reportFeedbackWidgetManuallyInternal(widgetInfo, widgetData?.toJSONObject(), widgetResult)
            }
        }
    }

    internal companion object {
        private const val listStoppedError = "The instance was stopped before the widget list arrived"
        private const val dataStoppedError = "The instance was stopped before the widget data arrived"
        private const val nullWidgetError = "Feedback widget data can't be retrieved for a 'null' widget"

        /**
         * Reads the widgets out of the widget list the server answered with, dropping each entry without an ID or a
         * known type.
         *
         * @param L logger of the instance that requested this widget list, so widget ids, types and tags are
         * reported to that instance's log listener rather than the default instance's
         */
        internal fun parseFeedbackList(requestResponse: JSONObject?, L: ModuleLog): List<CountlyFeedbackWidget> {
            L.d("[ModuleFeedback] calling 'parseFeedbackList'")

            val parsedRes = ArrayList<CountlyFeedbackWidget>()
            try {
                if (requestResponse != null) {
                    val jArray = requestResponse.optJSONArray("result")

                    if (jArray == null) {
                        L.w("[ModuleFeedback] parseFeedbackList, response does not have a valid 'result' entry. No widgets retrieved.")
                        return parsedRes
                    }

                    for (a in 0 until jArray.length()) {
                        try {
                            val jObj = jArray.getJSONObject(a)

                            val valId = jObj.optString("_id", "")
                            val valType = jObj.optString("type", "")
                            val valName = jObj.optString("name", "")
                            val widgetVersion = if (jObj.isNull("wv")) null else jObj.optString("wv")
                            val valTagsArr = ArrayList<String>()

                            val jTagArr = jObj.optJSONArray("tg")
                            if (jTagArr == null) {
                                L.w("[ModuleFeedback] parseFeedbackList, no tags received")
                            } else {
                                for (tagIndex in 0 until jTagArr.length()) {
                                    valTagsArr.add(jTagArr.getString(tagIndex))
                                }
                            }

                            if (valId.isEmpty()) {
                                L.e("[ModuleFeedback] parseFeedbackList, retrieved invalid entry with null or empty widget id, dropping")
                                continue
                            }

                            if (valType.isEmpty()) {
                                L.e("[ModuleFeedback] parseFeedbackList, retrieved invalid entry with null or empty widget type, dropping")
                                continue
                            }

                            val plannedType = when (valType) {
                                "survey" -> FeedbackWidgetType.survey
                                "nps" -> FeedbackWidgetType.nps
                                "rating" -> FeedbackWidgetType.rating
                                else -> {
                                    L.e("[ModuleFeedback] parseFeedbackList, retrieved unknown widget type, dropping")
                                    continue
                                }
                            }

                            parsedRes.add(CountlyFeedbackWidget(valId, plannedType, valName, valTagsArr, widgetVersion))
                        } catch (ex: Exception) {
                            L.e("[ModuleFeedback] parseFeedbackList, failed to parse json, [$ex]")
                        }
                    }
                }
            } catch (ex: Exception) {
                L.e("[ModuleFeedback] parseFeedbackList, Encountered exception while parsing feedback list, [$ex]")
            }

            return parsedRes
        }
    }
}

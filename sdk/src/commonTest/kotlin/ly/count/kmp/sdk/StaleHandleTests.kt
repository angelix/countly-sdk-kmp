// Tests for the module handles an app keeps from before a stop. After the next init they belong to modules the
// instance no longer runs, whose consent and state are not the running instance's, while their storage is the one the
// instance sends from. Every call through them that changes something is ignored with a w101, nothing reaches the
// instance's queues, and a call that answers through a callback answers with an error.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.JsonObject
import ly.count.kmp.sdk.RemoteConfigValueStoreTests.Companion.rcArrIntoJSON
import ly.count.kmp.sdk.RemoteConfigValueStoreTests.Companion.rcEStr
import ly.count.kmp.sdk.internal.RemoteConfigValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class StaleHandleTests {
    private val widget = ModuleFeedback.CountlyFeedbackWidget("widget_id", ModuleFeedback.FeedbackWidgetType.survey, "a survey", emptyList())

    /** A config that needs no consent and leaves sessions to the app, so every call through a live handle has an effect. */
    private fun TestScope.config(): CountlyConfig = TestUtils.createBaseConfig(testScheduler).enableManualSessionControl()

    /**
     * An instance that was initialised, gave [keep] its handles, was stopped and was initialised again over the same
     * storage, as an app's next init opens the storage of the same name again.
     */
    private fun TestScope.reinitialised(keep: (Countly) -> Unit): Countly {
        val storage = InMemoryKeyValueStorage()
        val countly = Countly().init(config().apply { storageOverride = storage })
        keep(countly)
        countly.stop()
        countly.init(config().apply { storageOverride = storage })
        runCurrent()
        return countly
    }

    /** Runs [calls], [callCount] calls through stale handles, and checks that each was ignored and changed no queue. */
    private suspend fun TestScope.assertIgnored(countly: Countly, callCount: Int, calls: suspend () -> Unit) {
        val requests = TestUtils.getCurrentRQ(countly)
        val events = countly.countlyStore!!.getEvents().toList()
        val w101Before = TestUtils.logCode(countly, "w101")

        calls()
        runCurrent()

        assertEquals(requests, TestUtils.getCurrentRQ(countly))
        assertEquals(events, countly.countlyStore!!.getEvents().toList())
        assertEquals(w101Before + callCount, TestUtils.logCode(countly, "w101"))
        countly.halt()
    }

    @Test
    fun events() = runCountlyTest {
        lateinit var events: ModuleEvents.Events
        val countly = reinitialised { events = it.events() }

        assertIgnored(countly, 13) {
            events.recordEvent("a")
            events.recordEvent("a", 2)
            events.recordEvent("a", 2, 3.0)
            events.recordEvent("a", mapOf("k" to "v"))
            events.recordEvent("a", mapOf("k" to "v"), 2)
            events.recordEvent("a", mapOf("k" to "v"), 2, 3.0)
            events.recordEvent("a", mapOf("k" to "v"), 2, 3.0, 4.0)
            events.recordPastEvent("a", null, 1_000L)
            events.recordPastEvent("a", null, 2, 3.0, 4.0, 1_000L)
            events.startEvent("timed")
            events.endEvent("timed")
            events.endEvent("timed", null, 1, 0.0)
            events.cancelEvent("timed")
        }
    }

    @Test
    fun views() = runCountlyTest {
        lateinit var views: ModuleViews.Views
        val countly = reinitialised { views = it.views() }

        assertIgnored(countly, 15) {
            views.startView("a")
            views.startView("a", mapOf("k" to "v"))
            views.startAutoStoppedView("a")
            views.startAutoStoppedView("a", mapOf("k" to "v"))
            views.addSegmentationToViewWithID("id", mapOf("k" to "v"))
            views.addSegmentationToViewWithName("a", mapOf("k" to "v"))
            views.stopViewWithName("a")
            views.stopViewWithName("a", mapOf("k" to "v"))
            views.stopViewWithID("id")
            views.stopViewWithID("id", mapOf("k" to "v"))
            views.pauseViewWithID("id")
            views.resumeViewWithID("id")
            views.setGlobalViewSegmentation(mapOf("k" to "v"))
            views.updateGlobalViewSegmentation(mapOf("k" to "v"))
            views.stopAllViews(null)
        }
    }

    @Test
    fun userProfile() = runCountlyTest {
        lateinit var profile: ModuleUserProfile.UserProfile
        val countly = reinitialised { profile = it.userProfile() }

        assertIgnored(countly, 13) {
            profile.increment("a")
            profile.incrementBy("a", 2)
            profile.multiply("a", 2)
            profile.saveMax("a", 2)
            profile.saveMin("a", 2)
            profile.setOnce("b", "v")
            profile.push("c", "v")
            profile.pushUnique("c", "v")
            profile.pull("c", "v")
            profile.setProperty("name", "a name")
            profile.setProperties(mapOf("d" to "v"))
            profile.save()
            profile.clear()
        }
    }

    @Test
    fun crashes() = runCountlyTest {
        lateinit var crashes: ModuleCrash.Crashes
        val countly = reinitialised { crashes = it.crashes() }

        assertIgnored(countly, 5) {
            crashes.addCrashBreadcrumb("a breadcrumb")
            crashes.recordHandledException(Exception("a"))
            crashes.recordUnhandledException(Exception("a"))
            crashes.recordHandledException(Exception("a"), mapOf("k" to "v"))
            crashes.recordUnhandledException(Exception("a"), mapOf("k" to "v"))
        }
    }

    @Test
    fun apm() = runCountlyTest {
        lateinit var apm: ModuleAPM.Apm
        val countly = reinitialised { apm = it.apm() }

        assertIgnored(countly, 8) {
            apm.startTrace("a")
            apm.endTrace("a", null)
            apm.cancelTrace("a")
            apm.cancelAllTraces()
            apm.startNetworkRequest("n", "1")
            apm.endNetworkRequest("n", "1", 200, 10, 10)
            apm.recordNetworkTrace("n", 200, 10, 10, 1_000L, 2_000L)
            apm.setAppIsLoaded()
        }
    }

    @Test
    fun sessionsLocationAttributionAndRatings() = runCountlyTest {
        lateinit var sessions: ModuleSessions.Sessions
        lateinit var location: ModuleLocation.Location
        lateinit var attribution: ModuleAttribution.Attribution
        lateinit var ratings: ModuleRatings.Ratings
        val countly = reinitialised {
            sessions = it.sessions()
            location = it.location()
            attribution = it.attribution()
            ratings = it.ratings()
        }

        assertIgnored(countly, 8) {
            sessions.beginSession()
            sessions.updateSession()
            sessions.endSession()
            location.setLocation("gr", "Athens", "37.98,23.73", null)
            location.disableLocation()
            attribution.recordDirectAttribution("countly", "{\"cid\":\"c\"}")
            attribution.recordIndirectAttribution(mapOf(AttributionIndirectKey.AdvertisingID to "ad"))
            ratings.recordRatingWidgetWithID("widget_id", 3, null, null, false)
        }
    }

    @Test
    fun consent() = runCountlyTest {
        lateinit var consent: ModuleConsent.Consent
        val countly = reinitialised { consent = it.consent() }

        assertIgnored(countly, 7) {
            consent.createFeatureGroup("group", arrayOf(Countly.CountlyFeatureNames.events))
            consent.setConsentFeatureGroup("group", true)
            consent.giveConsent(arrayOf(Countly.CountlyFeatureNames.events))
            consent.giveConsentAll()
            consent.removeConsent(arrayOf(Countly.CountlyFeatureNames.events))
            consent.removeConsentAll()
            consent.setConsent(arrayOf(Countly.CountlyFeatureNames.events), true)
        }
    }

    @Test
    fun feedback() = runCountlyTest {
        lateinit var feedback: ModuleFeedback.Feedback
        val countly = reinitialised { feedback = it.feedback() }
        val errors = mutableListOf<String?>()

        assertIgnored(countly, 3) {
            feedback.getAvailableFeedbackWidgets { _, error -> errors += error }
            feedback.getFeedbackWidgetData(widget) { _, error -> errors += error }
            feedback.reportFeedbackWidgetManually(widget, JsonObject(emptyMap()), mapOf("rating" to 3))
        }
        assertEquals(2, errors.size)
        errors.forEach { assertNotNull(it) }
    }

    @Test
    fun remoteConfig() = runCountlyTest {
        lateinit var remoteConfig: ModuleRemoteConfig.RemoteConfig
        val countly = reinitialised { remoteConfig = it.remoteConfig() }
        //a stored value, so that the getters that enroll do enroll
        countly.countlyStore!!.setRemoteConfigValues(RemoteConfigValueStore.dataFromString(rcArrIntoJSON(arrayOf(rcEStr("a", 1))), false, ModuleLog()).dataToString())
        val results = mutableListOf<RequestResult>()
        val callback = RCDownloadCallback { result, _, _, _ -> results += result }
        val variantCallback = RCVariantCallback { result, _ -> results += result }

        assertIgnored(countly, 13) {
            remoteConfig.downloadAllKeys(callback)
            remoteConfig.downloadSpecificKeys(arrayOf("a"), callback)
            remoteConfig.downloadOmittingKeys(arrayOf("a"), callback)
            //the values are read, and only the enrollment is ignored
            assertEquals(1, remoteConfig.getAllValuesAndEnroll()["a"]?.value)
            assertEquals(1, remoteConfig.getValueAndEnroll("a").value)
            remoteConfig.enrollIntoABTestsForKeys(arrayOf("a"))
            remoteConfig.exitABTestsForKeys(arrayOf("a"))
            remoteConfig.registerDownloadCallback(callback)
            remoteConfig.removeDownloadCallback(callback)
            remoteConfig.clearAll()
            remoteConfig.testingDownloadVariantInformation(variantCallback)
            remoteConfig.testingDownloadExperimentInformation(variantCallback)
            remoteConfig.testingEnrollIntoVariant("a", "variant", variantCallback)
        }
        //the variant callbacks hear nothing, as when the consent is not given
        assertEquals(List(3) { RequestResult.Error }, results)
    }

    @Test
    fun suspendCalls_resumeWithAnError() = runCountlyTest {
        lateinit var remoteConfig: ModuleRemoteConfig.RemoteConfig
        lateinit var feedback: ModuleFeedback.Feedback
        val countly = reinitialised {
            remoteConfig = it.remoteConfig()
            feedback = it.feedback()
        }
        val results = mutableListOf<RequestResult>()
        val errors = mutableListOf<String?>()

        assertIgnored(countly, 6) {
            results += remoteConfig.downloadAllKeys().requestResult
            results += remoteConfig.testingDownloadVariantInformation().requestResult
            results += remoteConfig.testingDownloadExperimentInformation().requestResult
            results += remoteConfig.testingEnrollIntoVariant("a", "variant").requestResult
            errors += feedback.getAvailableFeedbackWidgets().error
            errors += feedback.getFeedbackWidgetData(widget).error
        }
        assertEquals(List(4) { RequestResult.Error }, results)
        assertEquals(2, errors.size)
        errors.forEach { assertNotNull(it) }
    }

    @Test
    fun deviceIdAndRequestQueue() = runCountlyTest {
        lateinit var deviceId: ModuleDeviceId.DeviceId
        lateinit var requestQueue: ModuleRequestQueue.RequestQueue
        val countly = reinitialised {
            deviceId = it.deviceId()
            requestQueue = it.requestQueue()
        }

        assertIgnored(countly, 18) {
            deviceId.changeWithoutMerge("other")
            deviceId.changeWithoutMerge("other", 5L)
            deviceId.changeWithMerge("other")
            deviceId.setID("other")
            deviceId.enableTemporaryIdMode()
            requestQueue.addDirectRequest(mapOf("k" to "v"))
            requestQueue.recordMetrics(mapOf("_os" to "an os"))
            requestQueue.addCustomNetworkRequestHeaders(mapOf("header" to "value"))
            requestQueue.flushQueues()
            requestQueue.attemptToSendStoredRequests()
            requestQueue.overwriteAppKeys()
            requestQueue.eraseWrongAppKeyRequests()
            requestQueue.esWriteCachesToPersistence()
            requestQueue.esWriteCachesToPersistence(null)
            requestQueue.changeServerUrl("https://other.count.ly")
            requestQueue.changeAppKey("other_app_key")
            requestQueue.setProxy("socks5://127.0.0.1:9050")
            requestQueue.setProxy("socks5://127.0.0.1:9050", useOnionUrl = true)
            assertNull(countly.requestQueue().getProxy())
            assertEquals(TestUtils.commonDeviceId, countly.deviceId().getID())
            assertEquals(0L, countly.reportedTime.offsetMs)
        }
    }
}

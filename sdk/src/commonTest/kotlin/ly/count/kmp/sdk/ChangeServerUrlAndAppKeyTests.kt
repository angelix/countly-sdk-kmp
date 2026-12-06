// Tests for changing the server URL and the app key while the SDK runs: where queued, running and retried
// requests go, which values are refused, the catch up a change starts, the remote config downloads around a change,
// the queue helpers for requests of another app key, and stale handles. Ported from the Countly Android SDK's ChangeServerUrlAndAppKeyTests,
// with direct requests standing in for the requests of modules that come later. The case of automatic views needs the
// activities' names, which only Android reports, so it is AutomaticViewTrackingTest's; the companion's checks of the
// queued requests are shared with it.
package ly.count.kmp.sdk

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.internal.json.JSONArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChangeServerUrlAndAppKeyTests {
    private val newAppKey = "new_app_key"
    private val serverB = "https://b.count.ly"
    private val serverC = "https://c.count.ly"

    private fun TestScope.server(): TestServer = TestServer(StandardTestDispatcher(testScheduler))

    /** Queues a direct request that carries the given marker. */
    private fun addMarker(countly: Countly, marker: String) {
        countly.requestQueue().addDirectRequest(mapOf("marker" to marker))
    }

    /** The behavior settings requests this server received. */
    private fun TestServer.settingsRequests(): List<ReceivedRequest> = received.filter { it.params["method"] == "sc" }

    /** The remote config downloads this server received. */
    private fun TestServer.remoteConfigDownloads(): List<ReceivedRequest> = received.filter { it.params["method"] == "rc" }

    /** Answers this server's remote config downloads with what [answer] gives for each, failing those it gives null for. */
    private fun TestServer.answerDownloads(answer: (ReceivedRequest) -> String?) {
        route = { request ->
            if (request.params["method"] == "rc") {
                val body = answer(request)
                if (body == null) respond("", HttpStatusCode.InternalServerError) else respond(body)
            } else {
                null
            }
        }
    }

    /** True when this request carries [marker]. */
    private fun ReceivedRequest.isMarker(marker: String): Boolean = params["marker"] == marker

    /**
     * A request queued while the first server fails goes to the new server after the change, and so do the requests
     * queued later and the behavior settings fetch. Trailing "/" characters are removed, so paths are not doubled.
     */
    @Test
    fun changeServerUrl_queuedAndLaterRequestsGoToTheNewServer() = runCountlyTest {
        val server = server()
        server.respond("/i", status = 503)
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))
        addMarker(countly, "first")
        runCurrent()
        assertEquals(1, TestUtils.getCurrentRQ(countly).size)

        server.respond("/i")
        countly.requestQueue().changeServerUrl("$serverB///")
        assertEquals(serverB, countly.moduleRequestQueue!!.getServerURL())
        addMarker(countly, "after_change")
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()

        val atB = server.received.filter { it.server == serverB && it.path == "/i" }
        assertEquals(listOf("first", "after_change"), atB.map { it.params["marker"] })
        assertTrue(atB.all { it.params["app_key"] == TestUtils.commonAppKey })
        assertTrue(TestUtils.getCurrentRQ(countly).isEmpty())
        assertEquals(1, server.settingsRequests().count { it.server == serverB })
        assertEquals(0, TestUtils.logCode(countly, "e102"))
        countly.halt()
    }

    /**
     * A processor that is already draining the queue sends the next request to the new server, and a request that is
     * on its way when the URL changes finishes at the old server, while its retry goes to the new one.
     */
    @Test
    fun changeServerUrl_runningDrainAndRetriesFollowTheChange() = runCountlyTest {
        val server = server()
        val firstGate = CompletableDeferred<Unit>()
        server.onRequest = { if (it.isMarker("first")) firstGate.await() }
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))
        addMarker(countly, "first")
        addMarker(countly, "queued_behind")
        runCurrent()

        countly.requestQueue().changeServerUrl(serverB)
        firstGate.complete(Unit)
        runCurrent()

        //the queue's requests, without the behavior settings and health check requests init makes
        assertEquals(listOf(TestUtils.commonURL, serverB), server.received.filter { it.params.containsKey("marker") }.map { it.server })
        assertTrue(TestUtils.getCurrentRQ(countly).isEmpty())

        val inFlightGate = CompletableDeferred<Unit>()
        server.onRequest = { if (it.isMarker("in_flight")) inFlightGate.await() }
        server.respond("/i", status = 503)
        countly.requestQueue().changeServerUrl(serverC)
        addMarker(countly, "in_flight")
        runCurrent()
        countly.requestQueue().changeServerUrl(serverB)
        server.respond("/i")
        inFlightGate.complete(Unit)
        runCurrent()
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()

        assertEquals(listOf(serverC, serverB), server.received.filter { it.isMarker("in_flight") }.map { it.server })
        assertTrue(TestUtils.getCurrentRQ(countly).isEmpty())
        countly.halt()
    }

    /** Null, empty, relative, non http(s) and host-less URLs are ignored with an e102 each and the URL stays. */
    @Test
    fun changeServerUrl_invalidUrlsAreIgnored() = runCountlyTest {
        val log = LogRecorder()
        val server = server()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).setLogListener(log))
        val invalidUrls = listOf(null, "", "not a url", "ftp://x", "http://", "http:///", "/")

        for (invalidUrl in invalidUrls) {
            countly.requestQueue().changeServerUrl(invalidUrl)
            assertEquals(TestUtils.commonURL, countly.moduleRequestQueue!!.getServerURL())
        }

        assertEquals(invalidUrls.size, TestUtils.logCode(countly, "e102"))
        assertTrue(log.has(ModuleLog.LogLevel.Error, "[ModuleRequestQueue] changeServerUrl, the server URL [ftp://x] is ignored, its scheme is not http or https"))
        assertTrue(log.has(ModuleLog.LogLevel.Error, "[ModuleRequestQueue] changeServerUrl, the server URL [http://] is ignored, it has no host"))
        assertTrue(log.has(ModuleLog.LogLevel.Error, "[ModuleRequestQueue] changeServerUrl, the server URL [not a url] is ignored, it is not a valid URL"))
        assertTrue(log.has(ModuleLog.LogLevel.Error, "[ModuleRequestQueue] changeServerUrl, the server URL [null] is ignored, it is null or empty"))
        runCurrent()
        assertEquals(1, server.settingsRequests().size, "only init asks for the settings")
        countly.halt()
    }

    /** With certificate or public key pins, only a URL starting with "https" is taken. */
    @Test
    fun changeServerUrl_withPinning_needsAnHttpsUrl() = runCountlyTest {
        for (pinning in listOf<CountlyConfig.() -> Unit>({ enableCertificatePinning(arrayOf(TestCertificates.SERVER)) }, { enablePublicKeyPinning(arrayOf(TestCertificates.SERVER)) })) {
            val log = LogRecorder()
            val config = TestUtils.createBaseConfig(testScheduler, server()).setServerURL("https://test.count.ly").setLogListener(log)
            config.pinning()
            val pinned = Countly().init(config)

            pinned.requestQueue().changeServerUrl("http://other.count.ly")
            assertEquals("https://test.count.ly", pinned.moduleRequestQueue!!.getServerURL())
            assertEquals(1, TestUtils.logCode(pinned, "e102"))
            assertTrue(log.has(ModuleLog.LogLevel.Error, "[ModuleRequestQueue] changeServerUrl, the server URL [http://other.count.ly] is ignored, certificate or public key pinning is configured, which needs an https URL"))

            pinned.requestQueue().changeServerUrl("https://other.count.ly/")
            assertEquals("https://other.count.ly", pinned.moduleRequestQueue!!.getServerURL())
            assertEquals(1, TestUtils.logCode(pinned, "e102"))
            pinned.halt()
        }
    }

    /** After the change, the new server gets the consent state, under the current app key, and is asked for the behavior settings. */
    @Test
    fun changeServerUrl_catchesTheNewServerUp() = runCountlyTest {
        val server = server()
        val config = TestUtils.createBaseConfig(testScheduler, server).setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.sessions))
        val countly = Countly().init(config)
        assertEquals(1, TestUtils.getCurrentRQ(countly, "consent=").size)

        countly.requestQueue().changeServerUrl("https://new.count.ly")

        val consentRequests = TestUtils.getCurrentRQ(countly, "consent=")
        assertEquals(2, consentRequests.size)
        val consentRequest = consentRequests.last()
        assertEquals(TestUtils.commonAppKey, consentRequest["app_key"])
        assertEquals(true, TestUtils.consentOf(consentRequest)[Countly.CountlyFeatureNames.sessions])
        assertEquals(false, TestUtils.consentOf(consentRequest)[Countly.CountlyFeatureNames.events])
        runCurrent()
        //init's request is sent after the change too, so it also reaches the new server
        assertEquals(2, server.settingsRequests().size)
        assertEquals("https://new.count.ly", server.settingsRequests().last().server)
        countly.halt()
    }

    /** After the change, the catch up downloads the remote config from the new server. Stored values stay when that download fails. */
    @Test
    fun changeServerUrl_downloadsTheRemoteConfigFromTheNewServer() = runCountlyTest {
        val server = server()
        var rcAnswer: String? = """{"stored_key":"stored_value"}"""
        server.answerDownloads { rcAnswer }
        val config = TestUtils.createBaseConfig(testScheduler, server).setRequiresConsent(true)
            .setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.sessions, Countly.CountlyFeatureNames.remoteConfig))
            .enableRemoteConfigAutomaticTriggers()
        val countly = Countly().init(config)
        runCurrent()
        assertEquals("stored_value", countly.remoteConfig().getValue("stored_key").value)

        rcAnswer = null
        countly.requestQueue().changeServerUrl("https://new.count.ly")
        runCurrent()

        val downloads = server.remoteConfigDownloads()
        assertEquals(2, downloads.size)
        assertEquals("https://new.count.ly", downloads.last().server)
        assertEquals("stored_value", countly.remoteConfig().getValue("stored_key").value)
        countly.halt()
    }

    /**
     * The view, the events and the user profile changes recorded before the change, and the end of the session, go
     * with the old key; the new session, the restarted view and the events recorded after it go with the new key. The
     * device ID stays. Setting a user property packs the events recorded before it, and recording the view end saves
     * the pending property first.
     */
    @Test
    fun changeAppKey_closesTheOldAppAndBeginsTheNewOne() = runCountlyTest {
        val server = server()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).enableManualSessionControl())
        countly.sessions().beginSession()
        countly.views().startView("view_a")
        countly.events().recordEvent("before_change")
        countly.userProfile().setProperty("name", "Old App User")

        countly.requestQueue().changeAppKey(newAppKey)
        assertEquals(newAppKey, countly.moduleRequestQueue!!.getAppKey())

        countly.events().recordEvent("after_change")
        countly.moduleRequestQueue!!.sendEventsIfNeeded(true)

        val rq = TestUtils.getCurrentRQ(countly)
        assertEquals(7, rq.size, rq.toString())
        assertRequest(rq[0], TestUtils.commonAppKey, "begin_session")
        assertEvents(rq[1], TestUtils.commonAppKey, "+view_a start", "before_change")
        assertRequest(rq[2], TestUtils.commonAppKey, "user_details")
        assertEvents(rq[3], TestUtils.commonAppKey, "-view_a")
        assertRequest(rq[4], TestUtils.commonAppKey, "end_session")
        assertRequest(rq[5], newAppKey, "begin_session")
        assertEvents(rq[6], newAppKey, "+view_a start", "after_change")
        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        runCurrent()
        assertEquals(1, server.settingsRequests().count { it.params["app_key"] == newAppKey })
        countly.halt()
    }

    /** User profile changes still pending when the app key changes belong to the app of the old key. */
    @Test
    fun changeAppKey_savesThePendingUserProfileUnderTheOldKey() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server()).enableManualSessionControl())
        countly.userProfile().setProperty("name", "Old App User")

        countly.requestQueue().changeAppKey(newAppKey)

        val rq = TestUtils.getCurrentRQ(countly)
        assertEquals(1, rq.size, rq.toString())
        assertRequest(rq[0], TestUtils.commonAppKey, "user_details")
        countly.halt()
    }

    /**
     * When the views the app starts are not started again after the background, a change of the app key ends them
     * under the old key and does not start them under the new one.
     */
    @Test
    fun changeAppKey_withoutTheRestartOfManualViews_theViewsEndForGood() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler, server()).enableManualSessionControl().disableViewRestartForManualRecording()
        val countly = Countly().init(config)
        countly.sessions().beginSession()
        countly.views().startView("view_a")

        countly.requestQueue().changeAppKey(newAppKey)
        countly.moduleRequestQueue!!.sendEventsIfNeeded(true)

        val rq = TestUtils.getCurrentRQ(countly)
        assertEquals(4, rq.size, rq.toString())
        assertRequest(rq[0], TestUtils.commonAppKey, "begin_session")
        assertEvents(rq[1], TestUtils.commonAppKey, "+view_a start", "-view_a")
        assertRequest(rq[2], TestUtils.commonAppKey, "end_session")
        assertRequest(rq[3], newAppKey, "begin_session")
        assertTrue(countly.moduleViews!!.viewDataMap.isEmpty())
        countly.halt()
    }

    /**
     * In the background, a view stopped for the background is not ended a second time: its end goes with the old key,
     * and it starts again under the new key when the app comes back, together with the new session.
     */
    @Test
    fun changeAppKey_inTheBackgroundViewsStartAgainWithTheForeground() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server()))
        val screen = AppScreen("ly.count.kmp.sdk.Activity2", "Activity2")
        countly.dispatchScreenStarted(screen)
        countly.views().startView("manual_view")
        countly.dispatchScreenStopped(screen)

        countly.requestQueue().changeAppKey(newAppKey)
        countly.dispatchScreenStarted(screen)
        countly.moduleRequestQueue!!.sendEventsIfNeeded(true)

        val rq = TestUtils.getCurrentRQ(countly)
        assertEquals(6, rq.size, rq.toString())
        assertRequest(rq[0], TestUtils.commonAppKey, "begin_session")
        assertEvents(rq[1], TestUtils.commonAppKey, "+manual_view start")
        assertRequest(rq[2], TestUtils.commonAppKey, "end_session")
        assertEvents(rq[3], TestUtils.commonAppKey, "-manual_view")
        assertRequest(rq[4], newAppKey, "begin_session")
        assertEvents(rq[5], newAppKey, "+manual_view start")
        countly.halt()
    }

    /** With no session running, changing the app key begins none. */
    @Test
    fun changeAppKey_withoutASession_beginsNone() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).enableManualSessionControl())

        countly.requestQueue().changeAppKey(newAppKey)

        assertFalse(countly.moduleSessions!!.sessionIsRunning())
        assertTrue(TestUtils.getCurrentRQ(countly, "begin_session").isEmpty())
        countly.halt()
    }

    /** Null, empty and placeholder keys are ignored with an e103 each; the current key is ignored without one. */
    @Test
    fun changeAppKey_invalidPlaceholderAndSameKeysAreIgnored() = runCountlyTest {
        val log = LogRecorder()
        val server = server()
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).setLogListener(log))
        val invalidKeys = listOf(null, "", "YOUR_APP_KEY")

        for (invalidKey in invalidKeys) {
            countly.requestQueue().changeAppKey(invalidKey)
            assertEquals(TestUtils.commonAppKey, countly.moduleRequestQueue!!.getAppKey())
        }
        assertEquals(invalidKeys.size, TestUtils.logCode(countly, "e103"))

        countly.requestQueue().changeAppKey(TestUtils.commonAppKey)
        assertEquals(invalidKeys.size, TestUtils.logCode(countly, "e103"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleRequestQueue] changeAppKey, the provided app key is the current one, the call is ignored"))
        runCurrent()
        assertEquals(1, server.settingsRequests().size, "only init asks for the settings")
        countly.halt()
    }

    /**
     * Queued requests keep the key they were created with. "overwriteAppKeys" moves them to the current key and
     * "eraseWrongAppKeyRequests" drops the ones with another key.
     */
    @Test
    fun changeAppKey_queuedRequestsKeepTheirKeyUntilTheQueueHelpers() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        addMarker(countly, "first")
        countly.requestQueue().changeAppKey(newAppKey)
        addMarker(countly, "second")

        var rq = TestUtils.getCurrentRQ(countly)
        assertEquals(listOf(TestUtils.commonAppKey, newAppKey), rq.map { it["app_key"] })

        countly.requestQueue().overwriteAppKeys()
        rq = TestUtils.getCurrentRQ(countly)
        assertEquals(listOf(newAppKey, newAppKey), rq.map { it["app_key"] })

        countly.requestQueue().changeAppKey("third_app_key")
        addMarker(countly, "third")
        countly.requestQueue().eraseWrongAppKeyRequests()
        rq = TestUtils.getCurrentRQ(countly)
        assertEquals(listOf("third_app_key"), rq.map { it["app_key"] })
        assertEquals("third", rq.single()["marker"])
        countly.halt()
    }

    /**
     * "overwriteAppKeys" while a request of the old key is on its way gives the stored copy the new key; the answer to
     * the request removes that copy, so the request reaches only the old key's app, once.
     */
    @Test
    fun overwriteAppKeys_whileARequestIsOnItsWay_theRequestIsSentOnce() = runCountlyTest {
        val server = server()
        val gate = CompletableDeferred<Unit>()
        server.onRequest = { if (it.isMarker("on_its_way")) gate.await() }
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))
        addMarker(countly, "on_its_way")
        runCurrent()

        countly.requestQueue().changeAppKey(newAppKey)
        countly.requestQueue().overwriteAppKeys()
        gate.complete(Unit)
        runCurrent()
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()

        assertEquals(listOf(TestUtils.commonAppKey), server.received.filter { it.isMarker("on_its_way") }.map { it.params["app_key"] })
        assertTrue(TestUtils.getCurrentRQ(countly).isEmpty())
        countly.halt()
    }

    /** After the change, the new app gets the consent state, and its behavior settings are fetched, with the new key. */
    @Test
    fun changeAppKey_catchesTheNewAppUp() = runCountlyTest {
        val server = server()
        val config = TestUtils.createBaseConfig(testScheduler, server).setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.remoteConfig))
        val countly = Countly().init(config)

        countly.requestQueue().changeAppKey(newAppKey)

        val consentRequest = TestUtils.getCurrentRQ(countly, "consent=").last()
        assertEquals(newAppKey, consentRequest["app_key"])
        assertEquals(true, TestUtils.consentOf(consentRequest)[Countly.CountlyFeatureNames.remoteConfig])
        runCurrent()
        assertEquals(1, server.settingsRequests().count { it.path == "/o/sdk" && it.params["app_key"] == newAppKey })
        countly.halt()
    }

    /**
     * After the change, the remote config values of the old app are cleared before the new app's values are downloaded
     * with the new key. The download fails here, so only the clear can empty the store. With value caching, the old
     * values are kept but marked as cached.
     */
    @Test
    fun changeAppKey_clearsTheRemoteConfigAndDownloadsItForTheNewApp() = runCountlyTest {
        val server = server()
        var rcAnswer: String? = """{"old_key":"old_value"}"""
        server.answerDownloads { rcAnswer }
        val config = TestUtils.createBaseConfig(testScheduler, server).enableManualSessionControl().setRequiresConsent(true)
            .setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.sessions, Countly.CountlyFeatureNames.remoteConfig))
            .enableRemoteConfigAutomaticTriggers()
        val countly = Countly().init(config)
        runCurrent()
        assertEquals("old_value", countly.remoteConfig().getValue("old_key").value)

        rcAnswer = null
        countly.requestQueue().changeAppKey(newAppKey)
        runCurrent()

        assertEquals(1, server.remoteConfigDownloads().count { it.path == "/o/sdk" && it.params["app_key"] == newAppKey })
        assertTrue(countly.remoteConfig().getValues().isEmpty())
        countly.halt()

        rcAnswer = """{"old_key":"old_value"}"""
        val caching = Countly().init(TestUtils.createBaseConfig(testScheduler, server).enableRemoteConfigValueCaching())
        caching.remoteConfig().downloadAllKeys(null)
        runCurrent()
        assertTrue(caching.remoteConfig().getValue("old_key").isCurrentUsersData)

        caching.requestQueue().changeAppKey(newAppKey)
        val cachedValue = caching.remoteConfig().getValue("old_key")
        assertEquals("old_value", cachedValue.value)
        assertFalse(cachedValue.isCurrentUsersData)
        caching.halt()
    }

    /**
     * A remote config answer to a download asked for before the app key or the server URL changed is not applied: the
     * values the change's own download brings stay, and nothing of the earlier answer is stored.
     */
    @Test
    fun remoteConfigAnswersRequestedBeforeAChange_areNotApplied() = runCountlyTest {
        val server = server()
        val oldKeyRelease = CompletableDeferred<Unit>()
        val oldUrlRelease = CompletableDeferred<Unit>()
        var holdAtTheOldUrl = false
        var newKeyAnswer = """{"new_key":"new_value"}"""
        server.onRequest = { request ->
            if (request.params["method"] == "rc" && request.server == TestUtils.commonURL) {
                if (request.params["app_key"] == TestUtils.commonAppKey) {
                    oldKeyRelease.await()
                } else if (holdAtTheOldUrl) {
                    oldUrlRelease.await()
                }
            }
        }
        server.answerDownloads { request ->
            when {
                request.server != TestUtils.commonURL -> """{"url_key":"url_value"}"""
                request.params["app_key"] == TestUtils.commonAppKey -> """{"old_key":"old_value"}"""
                else -> newKeyAnswer
            }
        }
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).enableRemoteConfigAutomaticTriggers())
        runCurrent()

        countly.requestQueue().changeAppKey(newAppKey)
        runCurrent()
        assertEquals("new_value", countly.remoteConfig().getValue("new_key").value)
        oldKeyRelease.complete(Unit)
        runCurrent()
        assertEquals(1, countly.remoteConfig().getValues().size)
        assertNull(countly.remoteConfig().getValue("old_key").value)

        holdAtTheOldUrl = true
        countly.remoteConfig().downloadAllKeys(null)
        runCurrent()
        holdAtTheOldUrl = false
        countly.requestQueue().changeServerUrl("https://new.count.ly")
        runCurrent()
        newKeyAnswer = """{"old_key":"old_value"}"""
        oldUrlRelease.complete(Unit)
        runCurrent()
        assertEquals("url_value", countly.remoteConfig().getValue("url_key").value)
        assertNull(countly.remoteConfig().getValue("old_key").value)
        countly.halt()
    }

    /**
     * A handle kept from before a halt is ignored with a w101, and the next init uses the URL and key of the config
     * again, as neither change is stored.
     */
    @Test
    fun notInitializedStaleHandleAndNextInit() = runCountlyTest {
        val countly = Countly()
        countly.init(TestUtils.createBaseConfig(testScheduler))
        val handle = countly.requestQueue()
        handle.changeServerUrl("https://new.count.ly")
        handle.changeAppKey(newAppKey)
        assertEquals("https://new.count.ly", countly.moduleRequestQueue!!.getServerURL())
        assertEquals(newAppKey, countly.moduleRequestQueue!!.getAppKey())

        countly.halt()
        handle.changeAppKey("ignored_app_key")
        handle.changeServerUrl("https://ignored.count.ly")
        countly.init(TestUtils.createBaseConfig(testScheduler))
        assertEquals(TestUtils.commonURL, countly.moduleRequestQueue!!.getServerURL())
        assertEquals(TestUtils.commonAppKey, countly.moduleRequestQueue!!.getAppKey())

        val w101Before = TestUtils.logCode(countly, "w101")
        handle.changeAppKey("ignored_app_key")
        handle.changeServerUrl("https://ignored.count.ly")
        assertEquals(w101Before + 2, TestUtils.logCode(countly, "w101"))
        assertEquals(TestUtils.commonURL, countly.moduleRequestQueue!!.getServerURL())
        assertEquals(TestUtils.commonAppKey, countly.moduleRequestQueue!!.getAppKey())
        countly.halt()
    }

    /**
     * Queue helpers called while a request is on its way: the request is not stopped, and nothing else that was queued
     * before is sent after "flushQueues", or after "eraseWrongAppKeyRequests" dropped it for its old key.
     */
    @Test
    fun queueHelpersWhileARequestIsOnItsWay() = runCountlyTest {
        val server = server()
        val gate = CompletableDeferred<Unit>()
        server.onRequest = { if (it.isMarker("on_its_way")) gate.await() }
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))
        addMarker(countly, "on_its_way")
        addMarker(countly, "flushed")
        runCurrent()

        countly.requestQueue().flushQueues()
        gate.complete(Unit)
        runCurrent()
        addMarker(countly, "after_flush")
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()

        val inFlightGate = CompletableDeferred<Unit>()
        server.onRequest = { if (it.isMarker("in_flight")) inFlightGate.await() }
        addMarker(countly, "in_flight")
        addMarker(countly, "old_key")
        runCurrent()
        countly.requestQueue().changeAppKey(newAppKey)
        countly.requestQueue().eraseWrongAppKeyRequests()
        inFlightGate.complete(Unit)
        runCurrent()

        val markers = server.received.mapNotNull { it.params["marker"] }
        assertEquals(listOf("on_its_way", "after_flush", "in_flight"), markers)
        assertFalse(markers.contains("flushed"))
        assertTrue(TestUtils.getCurrentRQ(countly).isEmpty())
        countly.halt()
    }

    internal companion object {
        /** Checks that [request] carries [appKey], the device ID of the base config, and the parameter [param]. */
        fun assertRequest(request: Map<String, String>, appKey: String, param: String) {
            assertEquals(appKey, request["app_key"])
            assertEquals(TestUtils.commonDeviceId, request["device_id"])
            assertTrue(request.containsKey(param), "missing $param in $request")
        }

        /**
         * Checks an events request as [assertRequest] does, and its [events] as [eventSummary] gives them, in any
         * order: a request lists its events by timestamp, and more than ten timestamps taken within one millisecond
         * can give a later event an earlier timestamp.
         */
        fun assertEvents(request: Map<String, String>, appKey: String, vararg events: String) {
            assertRequest(request, appKey, "events")
            assertEquals(events.sorted(), eventSummary(request).sorted())
        }

        /**
         * The events of a request: "+name" for a view start, with " start" for the first view of a session, "-name"
         * for a view end and the key for any other event.
         */
        fun eventSummary(request: Map<String, String>): List<String> {
            val events = JSONArray(request.getValue("events"))
            return (0 until events.length()).map { events.getJSONObject(it) }.map { event ->
                val key = event.getString(Event.KEY_KEY)
                if (key != InternalEvents.viewEventKey) {
                    key
                } else {
                    val segmentation = event.getJSONObject(Event.SEGMENTATION_KEY)
                    if (segmentation.has("visit")) {
                        "+" + segmentation.getString("name") + if (segmentation.has("start")) " start" else ""
                    } else {
                        "-" + segmentation.getString("name")
                    }
                }
            }
        }
    }
}

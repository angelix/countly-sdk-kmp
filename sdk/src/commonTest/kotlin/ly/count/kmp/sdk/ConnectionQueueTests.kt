// Tests for the request queue: the request each of its methods queues, the parameters every request
// carries, the consent each one needs, and how tick() starts the processor that sends the queue, backs
// off a slow server, and hands the storage over to a later queue. Ported from the Countly Android SDK's
// ConnectionQueueTests onto a real store and a stand-in server.
package ly.count.kmp.sdk

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import ly.count.kmp.sdk.QueueTestEnvironment.Companion.APP_KEY
import ly.count.kmp.sdk.QueueTestEnvironment.Companion.DEVICE_ID
import ly.count.kmp.sdk.QueueTestEnvironment.Companion.SERVER_URL
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConnectionQueueTests {
    private val env = QueueTestEnvironment()

    @AfterTest
    fun tearDown() {
        env.close()
        restoreSystemTime()
    }

    /** The parameters of the only stored request. */
    private fun singleStoredParams(): Map<String, String> = env.storedParams().single()

    /** Checks the parameters every request carries; the short form has no hour, day of week or time zone. */
    private fun assertCommonParams(params: Map<String, String>, short: Boolean = false, deviceId: String = DEVICE_ID) {
        assertEquals(APP_KEY, params["app_key"])
        assertEquals(deviceId, params["device_id"])
        assertTrue(params.getValue("timestamp").toLong() > 0)
        assertEquals(SDK_VERSION, params["sdk_version"])
        assertEquals(SDK_NAME, params["sdk_name"])
        assertEquals(DeviceInfo.DEFAULT_APP_VERSION, params["av"])
        if (short) {
            assertFalse("hour" in params || "dow" in params || "tz" in params, params.toString())
        } else {
            val instant = UtilsTime.Instant.get(params.getValue("timestamp").toLong())
            assertEquals(instant.hour.toString(), params["hour"])
            assertEquals(instant.dow.toString(), params["dow"])
            assertEquals("66", params["tz"])
        }
    }

    private fun logged(level: ModuleLog.LogLevel, line: String): Boolean = env.logLines.contains(level to line)

    /** A queue that is not set up refuses requests, and says what it is missing. */
    @Test
    fun checkInternalState_refusesAQueueThatIsNotSetUp() = runTest(env.dispatcher) {
        val queue = ConnectionQueue(env.scope, env.httpClient).apply { L = env.log }

        assertFalse(queue.checkInternalState())
        queue.baseInfoProvider = FixedBaseInfoProvider("", SERVER_URL)
        assertFalse(queue.checkInternalState())
        queue.baseInfoProvider = FixedBaseInfoProvider(APP_KEY, SERVER_URL)
        assertFalse(queue.checkInternalState())
        queue.storageProvider = env.store
        queue.baseInfoProvider = FixedBaseInfoProvider(APP_KEY, "blahblahblah.com")
        assertFalse(queue.checkInternalState())
        queue.baseInfoProvider = FixedBaseInfoProvider(APP_KEY, SERVER_URL)
        assertTrue(queue.checkInternalState())
        queue.tearDown()
        assertFalse(queue.checkInternalState())

        val errors = env.logLines.filter { it.first == ModuleLog.LogLevel.Error }.map { it.second }
        assertEquals(
            listOf(
                "[Connection Queue] app key has not been set",
                "[Connection Queue] app key has not been set",
                "[Connection Queue] countly storage provider has not been set",
                "[Connection Queue] server URL is not valid",
                "[Connection Queue] this queue was torn down",
            ),
            errors,
        )
    }

    /** With certificate or public key pins the server URL has to start with "https", as changing the server URL asks. */
    @Test
    fun checkInternalState_pinsNeedAnHttpsServer() = runTest(env.dispatcher) {
        val queue = ConnectionQueue(env.scope, env.httpClient).apply {
            L = env.log
            storageProvider = env.store
            baseInfoProvider = FixedBaseInfoProvider(APP_KEY, "http://server.count.ly")
        }

        queue.certificatePinCertificates = arrayOf(TestCertificates.SERVER)
        assertFalse(queue.checkInternalState())
        queue.certificatePinCertificates = null
        queue.publicKeyPinCertificates = arrayOf(TestCertificates.SERVER)
        assertFalse(queue.checkInternalState())
        queue.certificatePinCertificates = arrayOf(TestCertificates.SERVER)
        queue.baseInfoProvider = FixedBaseInfoProvider(APP_KEY, "https://server.count.ly")
        assertTrue(queue.checkInternalState())

        val errors = env.logLines.filter { it.first == ModuleLog.LogLevel.Error }.map { it.second }
        assertEquals(
            listOf(
                "[Connection Queue] server must start with https once you specified certificates",
                "[Connection Queue] server must start with https once you specified public keys",
            ),
            errors,
        )
        queue.tearDown()
    }

    /** After its SDK instance tore it down, a queue queues none of the requests it is asked for. */
    @Test
    fun tornDownQueue_queuesNothing() = runTest(env.dispatcher) {
        val queue = env.queue()
        queue.tearDown()

        queue.beginSession(false, null, null, null, null, "m")
        queue.updateSession(5)
        queue.endSession(5)
        queue.changeDeviceId("new", DEVICE_ID)
        queue.sendLocation(false, "GR", null, null, null)
        queue.sendUserData("&user_details=%7B%7D")
        queue.sendIndirectAttribution("x")
        queue.sendDirectAttributionTest("x")
        queue.sendDirectAttributionCampaign("x", "y")
        queue.sendCrashReport("x", true)
        queue.recordEvents("x")
        queue.sendConsentChanges("x")
        queue.sendAPMCustomTrace("x", 1, 2, 3, "")
        queue.sendAPMNetworkTrace("x", 1, 200, 1, 1, 2, 3)
        queue.sendAPMAppStart(1, 2, 3)
        queue.sendAPMScreenTime(true, 1, 2, 3)
        queue.sendDirectRequest(mapOf("a" to "b"))
        queue.sendMetricsRequest("m")
        queue.enrollToKeys(arrayOf("k"))
        queue.exitForKeys(arrayOf("k"))
        advanceUntilIdle()

        assertTrue(env.store.getRequests().isEmpty())
        assertTrue(env.server.received.isEmpty())
    }

    /** Requests carry the app key of the base info and go to its server URL. */
    @Test
    fun appKeyAndServerUrl_comeFromTheBaseInfo() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.updateSession(5)
        advanceUntilIdle()

        val request = env.server.received.single()
        assertEquals("/i", request.path)
        assertEquals(APP_KEY, request.params["app_key"])
        assertEquals(SERVER_URL, queue.createConnectionProcessor().getServerURL())
    }

    /**
     * Every request carries the app key, device ID, time, the hour and day of week it was made, the time zone,
     * the app version and the SDK's name and version, which the app can change on its instance.
     */
    @Test
    fun commonRequestData_carriesTheInstanceIdentityAndTheTime() = runTest(env.dispatcher) {
        val clock = TestClock(1_700_000_000_000L).also { it.install() }
        val queue = env.queue()

        val params = TestUtils.requestParams(queue.prepareCommonRequestData())

        assertEquals(listOf("app_key", "device_id", "timestamp", "sdk_version", "sdk_name", "av", "hour", "dow", "tz"), params.keys.toList())
        assertCommonParams(params)
        assertTrue(params.getValue("timestamp").toLong() in clock.nowMs..clock.nowMs + 10)

        env.instanceState.sdkName = "someBigNew123-+name"
        env.instanceState.sdkVersion = "123sdf.v-213"
        val changed = TestUtils.requestParams(queue.prepareCommonRequestData())
        assertEquals("someBigNew123-+name", changed["sdk_name"])
        assertEquals("123sdf.v-213", changed["sdk_version"])
    }

    /** The common data can name another device ID, as the request that changes it does. */
    @Test
    fun commonRequestData_forAnotherDeviceId() = runTest(env.dispatcher) {
        val queue = env.queue()
        assertCommonParams(TestUtils.requestParams(queue.prepareCommonRequestData("id&=+ü")), deviceId = "id&=+ü")
    }

    /** The app version can be overridden, and the queue logs the overrides it is given. */
    @Test
    fun metricOverride_setsTheAppVersion() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.setMetricOverride(mapOf("_app_version" to "9.9", "_os" to "x"))
        assertEquals("9.9", TestUtils.requestParams(queue.prepareCommonRequestData())["av"])
        queue.setMetricOverride(null)
        assertEquals(DeviceInfo.DEFAULT_APP_VERSION, TestUtils.requestParams(queue.prepareCommonRequestData())["av"])

        assertTrue(logged(ModuleLog.LogLevel.Debug, "[Connection Queue] The following metric overrides are set:"))
        assertTrue(logged(ModuleLog.LogLevel.Debug, "[Connection Queue] key[_app_version] val[9.9]"))
        assertTrue(logged(ModuleLog.LogLevel.Debug, "[Connection Queue] key[_os] val[x]"))
        assertTrue(logged(ModuleLog.LogLevel.Debug, "[Connection Queue] No metric override is provided"))
    }

    @Test
    fun beginSession_queuesTheMetricsAndMarksTheSessionBegun() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.beginSession(false, null, null, null, null, UtilsNetworking.urlEncodeString("""{"_os":"Android"}"""))

        val params = singleStoredParams()
        assertCommonParams(params)
        assertEquals("1", params["begin_session"])
        assertEquals("""{"_os":"Android"}""", params["metrics"])
        assertFalse("location" in params)
        assertTrue(env.instanceState.beginSessionSent)
    }

    @Test
    fun beginSession_carriesTheLocation() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.beginSession(false, "GR", "Athens & Piraeus", "37.9,23.7", "1.2.3.4", "m")

        val params = singleStoredParams()
        assertEquals("37.9,23.7", params["location"])
        assertEquals("Athens & Piraeus", params["city"])
        assertEquals("GR", params["country_code"])
        assertEquals("1.2.3.4", params["ip"])
    }

    /** With location disabled, or without location consent, the session start clears the location on the server. */
    @Test
    fun beginSession_locationDisabledOrNotConsented_clearsTheLocation() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.beginSession(true, "GR", "Athens", "37.9,23.7", "1.2.3.4", "m")
        env.consent.allGiven = false
        env.consent.given += "sessions"
        queue.beginSession(false, "GR", "Athens", "37.9,23.7", "1.2.3.4", "m")

        for (params in env.storedParams()) {
            assertEquals("", params["location"])
            assertFalse("city" in params || "country_code" in params || "ip" in params, params.toString())
        }
    }

    /** Without location tracking, the session start says nothing about the location. */
    @Test
    fun beginSession_locationTrackingOff_sendsNoLocation() = runTest(env.dispatcher) {
        env.configProvider.locationTrackingEnabled = false
        val queue = env.queue()

        queue.beginSession(true, "GR", "Athens", "37.9,23.7", "1.2.3.4", "m")

        assertFalse("location" in singleStoredParams())
    }

    @Test
    fun beginSession_withoutSessionConsent_queuesNothing() = runTest(env.dispatcher) {
        env.consent.allGiven = false
        val queue = env.queue()

        queue.beginSession(false, null, null, null, null, "m")

        assertTrue(env.store.getRequests().isEmpty())
        assertFalse(env.instanceState.beginSessionSent)
        assertTrue(logged(ModuleLog.LogLevel.Debug, "[Connection Queue] request ignored, 'sessions' consent not given"))
    }

    @Test
    fun updateSession_queuesTheDuration() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.updateSession(60)

        val params = singleStoredParams()
        assertCommonParams(params)
        assertEquals("60", params["session_duration"])
    }

    @Test
    fun updateSession_zeroOrNegativeDuration_queuesNothing() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.updateSession(0)
        queue.updateSession(-1)
        advanceUntilIdle()

        assertTrue(env.store.getRequests().isEmpty())
        assertTrue(env.server.received.isEmpty())
    }

    /** The session end carries the duration only when it is more than zero. */
    @Test
    fun endSession_carriesAPositiveDuration() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.endSession(0)
        queue.endSession(-1)
        queue.endSession(15)

        val (zero, negative, positive) = env.storedParams()
        for (params in listOf(zero, negative, positive)) {
            assertCommonParams(params)
            assertEquals("1", params["end_session"])
        }
        assertFalse("session_duration" in zero)
        assertFalse("session_duration" in negative)
        assertEquals("15", positive["session_duration"])
    }

    /** The device ID change is filed under the new ID and names the old one. */
    @Test
    fun changeDeviceId_namesTheOldId() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.changeDeviceId("new id", "old&id")

        val params = singleStoredParams()
        assertCommonParams(params, deviceId = "new id")
        assertEquals("old&id", params["old_device_id"])
    }

    @Test
    fun sendLocation_queuesTheLocationThatIsSet() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.sendLocation(false, "GR", null, "", "1.2.3.4")
        queue.sendLocation(true, "GR", "Athens", "37.9,23.7", "1.2.3.4")

        val (located, cleared) = env.storedParams()
        assertCommonParams(located)
        assertEquals("GR", located["country_code"])
        assertEquals("1.2.3.4", located["ip"])
        assertFalse("location" in located || "city" in located, located.toString())
        assertEquals("", cleared["location"])
        assertFalse("country_code" in cleared)
    }

    @Test
    fun sendUserData_appendsTheUserDetails() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.sendUserData("&user_details=" + UtilsNetworking.urlEncodeString("""{"name":"A&B"}"""))

        val params = singleStoredParams()
        assertCommonParams(params)
        assertEquals("""{"name":"A&B"}""", params["user_details"])
    }

    @Test
    fun attribution_queuesTheGivenValues() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.sendIndirectAttribution("""{"adid":"a&b"}""")
        queue.sendDirectAttributionTest("""{"c":"d"}""")
        queue.sendDirectAttributionCampaign("camp&1", "user=2")
        queue.sendDirectAttributionCampaign("camp", null)

        val (indirect, direct, campaign, campaignOnly) = env.storedParams()
        assertEquals("""{"adid":"a&b"}""", indirect["aid"])
        assertEquals("""{"c":"d"}""", direct["attribution_data"])
        assertEquals("camp&1", campaign["campaign_id"])
        assertEquals("user=2", campaign["campaign_user"])
        assertEquals("camp", campaignOnly["campaign_id"])
        assertFalse("campaign_user" in campaignOnly)
        assertCommonParams(indirect)
    }

    /** Attribution without a value is not queued, and the queue says why. */
    @Test
    fun attribution_withoutAValue_queuesNothing() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.sendIndirectAttribution("")
        queue.sendDirectAttributionTest("")
        queue.sendDirectAttributionCampaign("", null)
        queue.sendDirectAttributionCampaign("", "")

        assertTrue(env.store.getRequests().isEmpty())
        assertTrue(logged(ModuleLog.LogLevel.Error, "[Connection Queue] provided attribution ID is not valid, aborting"))
        assertTrue(logged(ModuleLog.LogLevel.Warning, "[Connection Queue] sendDirectAttributionTest, attribution not sent, data is empty"))
        assertEquals(
            2,
            env.logLines.count { it == ModuleLog.LogLevel.Warning to "[Connection Queue] sendDirectAttributionCampaign, attribution not sent, both campaign ID and user ID are either null or empty" },
        )
    }

    /** A fatal crash is written to storage at once, as the app is about to end; a non-fatal one is not. */
    @Test
    fun sendCrashReport_writesAFatalCrashAtOnce() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.sendCrashReport("""{"_error":"a&b"}""", true)
        assertEquals(0, env.storage.flushCount)
        queue.sendCrashReport("""{"_error":"c"}""", false)
        assertEquals(1, env.storage.flushCount)

        val (nonFatal, fatal) = env.storedParams()
        assertCommonParams(nonFatal)
        assertEquals("""{"_error":"a&b"}""", nonFatal["crash"])
        assertEquals("""{"_error":"c"}""", fatal["crash"])
    }

    /** A direct request carries each given parameter, encoded, after the common ones and "dr=1". */
    @Test
    fun sendDirectRequest_carriesTheGivenParameters() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.sendDirectRequest(linkedMapOf("a&b" to "c=d", "e" to "f g"))

        val request = env.store.getRequests().single()
        assertTrue(request.endsWith("&dr=1&a%26b=c%3Dd&e=f+g"), request)
        val params = TestUtils.requestParams(request)
        assertCommonParams(params)
        assertEquals("c=d", params["a&b"])
        assertEquals("f g", params["e"])
    }

    @Test
    fun sendDirectRequest_withoutAnyConsent_queuesNothing() = runTest(env.dispatcher) {
        env.consent.allGiven = false
        val queue = env.queue()

        queue.sendDirectRequest(mapOf("a" to "b"))
        assertTrue(env.store.getRequests().isEmpty())
        assertTrue(logged(ModuleLog.LogLevel.Debug, "[Connection Queue] request ignored, no consent given"))

        env.consent.given += "push"
        queue.sendDirectRequest(mapOf("a" to "b"))
        assertEquals("b", singleStoredParams()["a"])
    }

    @Test
    fun metricsEventsAndConsentChanges_areQueued() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.sendMetricsRequest(UtilsNetworking.urlEncodeString("""{"_os":"iOS"}"""))
        queue.recordEvents(UtilsNetworking.urlEncodeString("""[{"key":"a"}]"""))
        queue.sendConsentChanges("""{"sessions":true}""")

        val (metrics, events, consentChanges) = env.storedParams()
        assertCommonParams(metrics)
        assertEquals("""{"_os":"iOS"}""", metrics["metrics"])
        assertEquals("""[{"key":"a"}]""", events["events"])
        assertEquals("""{"sessions":true}""", consentChanges["consent"])
    }

    /** Requests that do not depend on a feature's consent are queued without any consent. */
    @Test
    fun requestsWithoutAConsentGate_areQueuedWithoutConsent() = runTest(env.dispatcher) {
        env.consent.allGiven = false
        val queue = env.queue()

        queue.endSession(5)
        queue.changeDeviceId("new", DEVICE_ID)
        queue.sendLocation(true, null, null, null, null)
        queue.recordEvents("e")
        queue.sendConsentChanges("c")
        queue.sendMetricsRequest("m")

        assertEquals(6, env.store.getRequests().size)
    }

    /** A request whose events wait for their result names its callback, which hears the result once it is sent. */
    @Test
    fun recordEvents_withACallback_hearsTheResult() = runTest(env.dispatcher) {
        val queue = env.queue()
        val results = mutableListOf<Pair<String?, Boolean>>()

        queue.recordEvents("e", object : InternalRequestCallback {
            override fun onRequestCompleted(response: String?, success: Boolean) {
                results += response to success
            }
        })

        assertTrue(singleStoredParams().getValue("callback_id").isNotEmpty())
        advanceUntilIdle()
        assertEquals(listOf<Pair<String?, Boolean>>(null to true), results)
        assertFalse("callback_id" in env.server.received.single().params)
    }

    /** Each request that needs a feature's consent is queued only with it, and the queue says when it is missing. */
    @Test
    fun consentGatedRequests_needTheirFeaturesConsent() = runTest(env.dispatcher) {
        val queue = env.queue()
        val gated: List<Pair<String, () -> Unit>> = listOf(
            "sessions" to { queue.beginSession(false, null, null, null, null, "m") },
            "sessions" to { queue.updateSession(5) },
            "remote-config" to { queue.enrollToKeys(arrayOf("k")) },
            "remote-config" to { queue.exitForKeys(arrayOf("k")) },
            "users" to { queue.sendUserData("&user_details=x") },
            "attribution" to { queue.sendIndirectAttribution("x") },
            "attribution" to { queue.sendDirectAttributionTest("x") },
            "attribution" to { queue.sendDirectAttributionCampaign("x", null) },
            "crashes" to { queue.sendCrashReport("x", true) },
            "apm" to { queue.sendAPMCustomTrace("x", 1, 2, 3, "") },
            "apm" to { queue.sendAPMNetworkTrace("x", 1, 200, 1, 1, 2, 3) },
            "apm" to { queue.sendAPMAppStart(1, 2, 3) },
            "apm" to { queue.sendAPMScreenTime(true, 1, 2, 3) },
        )

        for ((feature, request) in gated) {
            env.consent.allGiven = false
            env.consent.given.clear()
            request()
            assertTrue(env.store.getRequests().isEmpty(), feature)
            assertTrue(logged(ModuleLog.LogLevel.Debug, "[Connection Queue] request ignored, '$feature' consent not given"), feature)

            env.consent.given += feature
            request()
            assertEquals(1, env.store.getRequests().size, feature)
            env.store.replaceRequestList(emptyList())
        }
    }

    /** The performance monitoring requests carry their trace as the JSON the server reads, counted once. */
    @Test
    fun apmRequests_carryTheirTrace() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.sendAPMCustomTrace("trace", 10, 100, 110, """, "memory": 5""")
        queue.sendAPMNetworkTrace("/count.ly/about", 1330, 300, 70, 120, 100, 1430)
        queue.sendAPMAppStart(15000, 100, 15100)
        queue.sendAPMScreenTime(true, 20, 100, 120)
        queue.sendAPMScreenTime(false, 30, 200, 230)

        val apm = env.storedParams()
        for (params in apm) {
            assertCommonParams(params)
            assertEquals("1", params["count"])
        }
        assertEquals(
            listOf(
                """{"type":"device","name":"trace", "apm_metrics":{"duration": 10, "memory": 5}, "stz": 100, "etz": 110}""",
                """{"type":"network","name":"/count.ly/about", "apm_metrics":{"response_time": 1330, "response_payload_size":120, "response_code":300, "request_payload_size":70}, "stz": 100, "etz": 1430}""",
                """{"type":"device","name":"app_start", "apm_metrics":{"duration": 15000}, "stz": 100, "etz": 15100}""",
                """{"type":"device","name":"app_in_foreground", "apm_metrics":{"duration": 20}, "stz": 100, "etz": 120}""",
                """{"type":"device","name":"app_in_background", "apm_metrics":{"duration": 30}, "stz": 200, "etz": 230}""",
            ),
            apm.map { it["apm"] },
        )
    }

    /**
     * A/B test enrollment goes to "/o/sdk" with the short common data; leaving them names keys only when given. Keys
     * with characters that mean something in a query string arrive intact.
     */
    @Test
    fun abTestEnrollment_queuesTheKeys() = runTest(env.dispatcher) {
        val queue = env.queue()

        queue.enrollToKeys(arrayOf("a&b", "c"))
        queue.exitForKeys(arrayOf())
        queue.exitForKeys(arrayOf("d"))

        val (enroll, exitAll, exitSome) = env.storedParams()
        assertCommonParams(enroll, short = true)
        assertEquals("ab", enroll["method"])
        assertEquals("""["a&b", "c"]""", enroll["keys"])
        assertEquals("ab_opt_out", exitAll["method"])
        assertFalse("keys" in exitAll)
        assertEquals("""["d"]""", exitSome["keys"])

        advanceUntilIdle()
        assertEquals(listOf("/o/sdk", "/i", "/i"), env.server.received.map { it.path })
    }

    @Test
    fun remoteConfigRequest_carriesTheKeyFiltersAndMetrics() = runTest(env.dispatcher) {
        val queue = env.queue()

        val include = TestUtils.requestParams(queue.prepareRemoteConfigRequest("[\"a\"]", "[\"b\"]", "m", true))
        val exclude = TestUtils.requestParams(queue.prepareRemoteConfigRequest(null, "[\"b\"]", "m", false))
        env.consent.allGiven = false
        val noSessionConsent = TestUtils.requestParams(queue.prepareRemoteConfigRequest(null, null, "m", false))

        assertCommonParams(include)
        assertEquals("rc", include["method"])
        assertEquals("m", include["metrics"])
        assertEquals("[\"a\"]", include["keys"])
        assertFalse("omit_keys" in include)
        assertEquals("1", include["oi"])
        assertEquals("[\"b\"]", exclude["omit_keys"])
        assertFalse("keys" in exclude || "oi" in exclude, exclude.toString())
        assertFalse("metrics" in noSessionConsent || "keys" in noSessionConsent || "omit_keys" in noSessionConsent, noSessionConsent.toString())
    }

    /** The device metrics go with a remote config request under the consent for sessions or the one for metrics. */
    @Test
    fun remoteConfigRequest_metricsFollowSessionsOrMetricsConsent() = runTest(env.dispatcher) {
        val queue = env.queue()
        env.consent.allGiven = false

        val withNeither = TestUtils.requestParams(queue.prepareRemoteConfigRequest(null, null, "m", false))
        env.consent.given += "metrics"
        val withMetrics = TestUtils.requestParams(queue.prepareRemoteConfigRequest(null, null, "m", false))
        env.consent.given.clear()
        env.consent.given += "sessions"
        val withSessions = TestUtils.requestParams(queue.prepareRemoteConfigRequest(null, null, "m", false))

        assertFalse("metrics" in withNeither, withNeither.toString())
        assertEquals("m", withMetrics["metrics"])
        assertEquals("m", withSessions["metrics"])
    }

    @Test
    fun requestBuilders_nameTheirMethod() = runTest(env.dispatcher) {
        val queue = env.queue()

        val variants = TestUtils.requestParams(queue.prepareFetchAllVariants())
        val experiments = TestUtils.requestParams(queue.prepareFetchAllExperiments())
        val enroll = TestUtils.requestParams(queue.prepareEnrollVariant("k&1", "v=2"))
        val serverConfig = TestUtils.requestParams(queue.prepareServerConfigRequest())
        val rating = TestUtils.requestParams(queue.prepareRatingWidgetRequest("w&1"))
        val feedback = TestUtils.requestParams(queue.prepareFeedbackListRequest())
        val healthCheck = TestUtils.requestParams(queue.prepareHealthCheckRequest(null))
        val healthCheckWithMetrics = TestUtils.requestParams(queue.prepareHealthCheckRequest("m"))

        for (params in listOf(variants, experiments, enroll, serverConfig)) {
            assertCommonParams(params, short = true)
        }
        for (params in listOf(rating, feedback, healthCheck, healthCheckWithMetrics)) {
            assertCommonParams(params)
        }
        assertEquals("ab_fetch_variants", variants["method"])
        assertEquals("ab_fetch_experiments", experiments["method"])
        assertEquals("ab_enroll_variant", enroll["method"])
        assertEquals("k&1", enroll["key"])
        assertEquals("v=2", enroll["variant"])
        assertEquals("sc", serverConfig["method"])
        assertEquals("w&1", rating["widget_id"])
        assertEquals("feedback", feedback["method"])
        assertFalse("metrics" in healthCheck)
        assertEquals("m", healthCheckWithMetrics["metrics"])
    }

    /**
     * The theme ("th") parameter belongs on the URLs a web view loads, not on the feedback list request. Ported
     * from upstream's testThemeParam_notOnFeedbackListNorFetchContents; content requests are not in this SDK.
     */
    @Test
    fun themeParam_notOnTheFeedbackList() = runTest(env.dispatcher) {
        assertFalse(env.queue().prepareFeedbackListRequest().contains("th="))
    }

    @Test
    fun queueContents_areReported() = runTest(env.dispatcher) {
        val queue = env.queue()
        assertTrue(queue.isRequestQueueEmpty())
        assertFalse(queue.queueContainsTemporaryIdItems())

        queue.addRequestToQueue("app_key=a&device_id=1&x=1", false, null)
        assertFalse(queue.isRequestQueueEmpty())
        assertFalse(queue.queueContainsTemporaryIdItems())

        queue.addRequestToQueue("app_key=a&device_id=${DeviceId.temporaryCountlyDeviceId}&x=1", false, null)
        assertTrue(queue.queueContainsTemporaryIdItems())
    }

    /** A tick starts a processor that sends the whole queue, in order. */
    @Test
    fun tick_startsTheProcessor() = runTest(env.dispatcher) {
        val queue = env.queue()
        queue.addRequestToQueue("a=1", false, null)
        queue.addRequestToQueue("b=2", false, null)

        queue.tick()
        assertTrue(env.server.received.isEmpty())
        advanceUntilIdle()

        assertEquals(listOf("a=1", "b=2"), env.server.received.map { it.query.substringBefore("&rr=") })
        assertTrue(env.store.getRequests().isEmpty())
        assertTrue(logged(ModuleLog.LogLevel.Debug, "[ConnectionQueue] tick, Starting ConnectionProcessor"))
    }

    /** While a processor sends, a tick starts no other one; the running one sends what was queued meanwhile. */
    @Test
    fun tick_whileAProcessorRuns_startsNoOther() = runTest(env.dispatcher) {
        val queue = env.queue()
        val release = CompletableDeferred<Unit>()
        env.server.onRequest = { release.await() }
        queue.addRequestToQueue("a=1", false, null)
        queue.tick()
        runCurrent()
        assertEquals(1, env.server.received.size)

        queue.addRequestToQueue("b=2", false, null)
        queue.tick()
        runCurrent()
        release.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("a=1", "b=2"), env.server.received.map { it.query.substringBefore("&rr=") })
        assertEquals(1, env.logLines.count { it.second == "[ConnectionQueue] tick, Starting ConnectionProcessor" })
        assertTrue(logged(ModuleLog.LogLevel.Verbose, "[ConnectionQueue] tick, IsRQEmpty:[false], HasOngoingProcess:[true], OngoingProcess_Done:[false]"))
    }

    /** Once a processor finished, the next tick starts another. */
    @Test
    fun tick_afterTheProcessorFinished_startsAnother() = runTest(env.dispatcher) {
        val queue = env.queue()
        queue.addRequestToQueue("a=1", false, null)
        queue.tick()
        advanceUntilIdle()

        queue.addRequestToQueue("b=2", false, null)
        queue.tick()
        advanceUntilIdle()

        assertEquals(2, env.server.received.size)
        assertEquals(2, env.logLines.count { it.second == "[ConnectionQueue] tick, Starting ConnectionProcessor" })
    }

    @Test
    fun tick_beforeTheSdkIsInitialized_sendsNothing() = runTest(env.dispatcher) {
        env.instanceState.initialized = false
        val queue = env.queue()

        queue.updateSession(5)
        advanceUntilIdle()

        assertTrue(env.server.received.isEmpty())
        assertEquals(1, env.store.getRequests().size)
        assertTrue(logged(ModuleLog.LogLevel.Error, "[ConnectionQueue] tick, SDK is not initialized"))
    }

    @Test
    fun tick_ofATornDownQueue_sendsNothing() = runTest(env.dispatcher) {
        val queue = env.queue()
        queue.addRequestToQueue("a=1", false, null)

        queue.tearDown()
        queue.tick()
        advanceUntilIdle()

        assertTrue(env.server.received.isEmpty())
        assertTrue(logged(ModuleLog.LogLevel.Debug, "[ConnectionQueue] tick, this queue was torn down, skipping tick"))
    }

    /** A slow answer backs the queue off: ticks are skipped until the backoff duration passed, then the queue goes on by itself. */
    @Test
    fun slowAnswer_backsOffUntilTheBackoffDurationPassed() = runTest(env.dispatcher) {
        val clock = TestClock(1_700_000_000_000L).also { it.install() }
        env.server.onRequest = { if (env.server.received.size == 1) clock.advanceBy(10_000) }
        val queue = env.queue()
        queue.updateSession(1)
        queue.updateSession(2)
        runCurrent()
        assertEquals(1, env.server.received.size)
        assertEquals(1, env.store.getRequests().size)

        queue.tick()
        assertTrue(logged(ModuleLog.LogLevel.Info, "[ConnectionQueue] tick, currently backed off, skipping tick"))
        assertTrue(logged(ModuleLog.LogLevel.Debug, "[ConnectionQueue] createConnectionProcessor:run, backed off, countdown started for ${env.configProvider.bomDuration} seconds"))
        advanceTimeBy(env.configProvider.bomDuration * 1000L - 1)
        runCurrent()
        assertEquals(1, env.server.received.size)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf("1", "2"), env.server.received.map { it.params["session_duration"] })
        assertTrue(env.store.getRequests().isEmpty())
    }

    /** Tearing the queue down cancels a backoff that has not ended: its retry never runs, and the discarded queue sends nothing more. */
    @Test
    fun tearDown_cancelsTheBackoffRetry() = runTest(env.dispatcher) {
        val clock = TestClock(1_700_000_000_000L).also { it.install() }
        env.server.onRequest = { clock.advanceBy(10_000) }
        val queue = env.queue()
        queue.updateSession(1)
        queue.updateSession(2)
        runCurrent()

        queue.tearDown()
        advanceUntilIdle()

        assertEquals(1, env.server.received.size)
        assertEquals(1, env.store.getRequests().size)
        assertFalse(env.logLines.any { (_, line) -> line.startsWith("[ConnectionQueue] createConnectionProcessor:run, countdown finished") })
    }

    /** An error that stops the processor is logged, and the next tick sends the queue. */
    @Test
    fun processorError_isLoggedAndTheNextTickSendsTheQueue() = runTest(env.dispatcher) {
        var failing = true
        val queue = env.queue()
        queue.requestInfoProvider = object : RequestInfoProvider by env.requestInfo {
            override fun getRequestDropAgeHours(): Int = if (failing) throw IllegalStateException("drop age unreadable") else 0
        }
        queue.addRequestToQueue("a=1", false, null)

        queue.tick()
        advanceUntilIdle()
        assertTrue(env.server.received.isEmpty())
        assertTrue(
            env.logLines.any { (level, line) ->
                level == ModuleLog.LogLevel.Error && line.startsWith("[ConnectionQueue] The request queue stopped on an error, the next tick tries again") && line.contains("drop age unreadable")
            },
        )

        failing = false
        queue.tick()
        advanceUntilIdle()
        assertEquals(1, env.server.received.size)
    }

    /**
     * A queue that takes over a storage namespace stops the processor an earlier queue may still be sending it with,
     * and only that one: another namespace's processor and its own keep going. Until then a stopped instance's
     * processor sends what its teardown queued.
     */
    @Test
    fun claimStorage_stopsOnlyTheProcessorOfTheQueueItTakesOverFrom() = runTest(env.dispatcher) {
        val stopped = env.queue()
        val successor = env.queue()
        val otherInstance = env.queue()

        stopped.claimStorage("claimTest")
        otherInstance.claimStorage("claimTestOther")
        stopped.tearDown()
        assertFalse(stopped.processorStopRequested, "a teardown alone lets the processor finish the queue")

        successor.claimStorage("claimTest")
        assertTrue(stopped.processorStopRequested)
        assertFalse(successor.processorStopRequested)
        assertFalse(otherInstance.processorStopRequested)

        successor.claimStorage("claimTest")
        assertFalse(successor.processorStopRequested, "claiming again must not stop the claimer itself")
    }

    /** A torn down queue's running processor finishes the queue, unless a later queue claims the storage. */
    @Test
    fun claimStorage_theEarlierProcessorStopsBeforeItsNextRequest() = runTest(env.dispatcher) {
        for (claimed in listOf(false, true)) {
            val namespace = "claimRun$claimed"
            val earlier = env.queue()
            earlier.claimStorage(namespace)
            val release = CompletableDeferred<Unit>()
            env.server.onRequest = { release.await() }
            earlier.addRequestToQueue("a=1", false, null)
            earlier.addRequestToQueue("b=2", false, null)
            earlier.tick()
            runCurrent()

            earlier.tearDown()
            if (claimed) {
                env.queue().claimStorage(namespace)
            }
            release.complete(Unit)
            advanceUntilIdle()

            if (claimed) {
                assertEquals(listOf("b=2"), env.store.getRequests().toList())
                assertTrue(logged(ModuleLog.LogLevel.Debug, "[ConnectionProcessor] run, asked to stop, leaving the remaining requests to the queue that took over"))
            } else {
                assertTrue(env.store.getRequests().isEmpty())
            }
            env.store.replaceRequestList(emptyList())
        }
        assertEquals(3, env.server.received.size)
    }

    /**
     * A queue that takes over the storage while the earlier queue's processor is sending a request starts its own
     * processor after that one ended, so the request on its way is sent once and the rest by the queue that took over.
     */
    @Test
    fun claimStorage_theRequestOnItsWayIsSentOnce() = runTest(env.dispatcher) {
        val namespace = "claimOnItsWay"
        val earlier = env.queue()
        earlier.claimStorage(namespace)
        val release = CompletableDeferred<Unit>()
        env.server.onRequest = { release.await() }
        earlier.addRequestToQueue("a=1", false, null)
        earlier.addRequestToQueue("b=2", false, null)
        earlier.tick()
        runCurrent()
        earlier.tearDown()

        val successor = env.queue()
        successor.claimStorage(namespace)
        successor.tick()
        runCurrent()
        release.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), env.server.received.map { it.params.keys.first { key -> key == "a" || key == "b" } })
        assertTrue(env.store.getRequests().isEmpty())
    }

    /**
     * The same when a queue between the two took the storage over and was torn down before it started a processor: the
     * third queue's processor still starts after the first one's, which is sending.
     */
    @Test
    fun claimStorage_theRequestOnItsWayIsSentOnce_afterAQueueBetweenThatStartedNoProcessor() = runTest(env.dispatcher) {
        val namespace = "claimOnItsWayThroughAQueueBetween"
        val earlier = env.queue()
        earlier.claimStorage(namespace)
        val release = CompletableDeferred<Unit>()
        env.server.onRequest = { release.await() }
        earlier.addRequestToQueue("a=1", false, null)
        earlier.addRequestToQueue("b=2", false, null)
        earlier.tick()
        runCurrent()
        earlier.tearDown()
        val between = env.queue()
        between.claimStorage(namespace)
        between.tearDown()

        val successor = env.queue()
        successor.claimStorage(namespace)
        successor.tick()
        runCurrent()
        release.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), env.server.received.map { it.params.keys.first { key -> key == "a" || key == "b" } })
        assertTrue(env.store.getRequests().isEmpty())
    }

    /** Stopping the processor makes it leave the queue before its next request. */
    @Test
    fun stopProcessor_stopsBeforeTheNextRequest() = runTest(env.dispatcher) {
        val queue = env.queue()
        val release = CompletableDeferred<Unit>()
        env.server.onRequest = { release.await() }
        queue.addRequestToQueue("a=1", false, null)
        queue.addRequestToQueue("b=2", false, null)
        queue.tick()
        runCurrent()

        queue.stopProcessor()
        release.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, env.server.received.size)
        assertEquals(listOf("b=2"), env.store.getRequests().toList())
        assertTrue(queue.processorStopRequested)
    }
}

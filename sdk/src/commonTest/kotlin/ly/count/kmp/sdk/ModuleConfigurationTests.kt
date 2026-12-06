// Tests for the SDK behavior settings: the defaults, the settings given through CountlyConfig.setSDKBehaviorSettings,
// the settings stored by an earlier run, the settings the server answers the settings request with, their validation,
// the listing filters, and when the settings are fetched again. Ported from the Countly Android SDK's
// ModuleConfigurationTests; the content cases come with content. The automatic view tracking cases need the activities' names, which only Android reports, so they are
// AutomaticViewTrackingTest's.
package ly.count.kmp.sdk

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleConfigurationTests {
    private val storage = InMemoryKeyValueStorage()
    private val store = CountlyStore(storage, ModuleLog())
    private var testServer: TestServer? = null
    private val screen = AppScreen("ly.count.kmp.sdk.Activity2", "Activity2")

    @AfterTest
    fun restoreTime() {
        restoreSystemTime()
    }

    /** This test's server, answering on the test scheduler. */
    private fun TestScope.server(): TestServer = testServer ?: TestServer(StandardTestDispatcher(testScheduler)).also { testServer = it }

    /** A config on this test's storage and server, so settings stored by one init are read by the next. */
    private fun TestScope.config(): CountlyConfig = TestUtils.createBaseConfig(testScheduler, server()).also { it.storageOverride = storage }

    /** Settings with the version and timestamp around the inner [inner] object. */
    private fun settings(inner: String): String = """{"v":1,"t":2,"c":$inner}"""

    /** Answers the next settings request with [answer]; null leaves the server unreachable for it. */
    private fun TestScope.answerSettings(answer: String?) {
        if (answer == null) {
            server().fail("/o/sdk", IllegalStateException("the server can not be reached"))
        } else {
            server().respond("/o/sdk", body = answer)
        }
    }

    /** Asks the server for the settings again, and lets its answer arrive. */
    private fun TestScope.fetchSettings(countly: Countly, config: CountlyConfig) {
        countly.moduleConfiguration!!.fetchConfigFromServer(config)
        runCurrent()
    }

    /** The settings requests the server received, in order. */
    private fun TestScope.settingsRequests(): List<ReceivedRequest> = server().received.filter { it.params["method"] == "sc" }

    /**
     * Settings with a value other than the default for every setting, as upstream's initServerConfigWithValues sends,
     * except logging, which stays off: logging on would print the instance's every later line to the console.
     */
    private fun allValuesSettings(): ServerConfigBuilder = ServerConfigBuilder()
        .tracking(false)
        .networking(false)
        .crashReporting(false)
        .viewTracking(false)
        .sessionTracking(false)
        .customEventTracking(false)
        .contentZone(true)
        .locationTracking(false)
        .refreshContentZone(false)
        .serverConfigUpdateInterval(8)
        .requestQueueSize(2000)
        .eventQueueSize(200)
        .logging(false)
        .sessionUpdateInterval(120)
        .contentZoneInterval(60)
        .consentRequired(true)
        .dropOldRequestTime(1)
        .keyLengthLimit(89)
        .valueSizeLimit(43)
        .segmentationValuesLimit(25)
        .breadcrumbLimit(90)
        .traceLengthLimit(78)
        .traceLinesLimit(89)
        .userPropertyCacheLimit(67)
        .eventFilterList(HashSet(), false)
        .userPropertyFilterList(HashSet(), false)
        .segmentationFilterList(HashSet(), false)
        .eventSegmentationFilterMap(HashMap(), false)
        .journeyTriggerEvents(HashSet())
        .journeyTriggerViews(HashSet())

    private fun assertDefaultConfigValues(countly: Countly) {
        val mc = countly.moduleConfiguration!!
        assertTrue(mc.getNetworkingEnabled())
        assertTrue(mc.getTrackingEnabled())
        assertTrue(mc.getCrashReportingEnabled())
    }

    /** Without stored or given settings every setting has its default. */
    @Test
    fun defaultConfig_WhenStorageEmpty() = runCountlyTest {
        val countly = Countly().init(config())
        val mc = countly.moduleConfiguration!!

        assertNull(store.getServerConfig())
        assertDefaultConfigValues(countly)
        assertTrue(mc.getSessionTrackingEnabled())
        assertTrue(mc.getViewTrackingEnabled())
        assertTrue(mc.getCustomEventTrackingEnabled())
        assertTrue(mc.getLocationTrackingEnabled())
        assertTrue(mc.getAutomaticSessionTrackingEnabled())
        assertFalse(mc.getAutomaticViewTrackingEnabled())
        assertFalse(mc.getAutomaticCrashReportingEnabled())
        assertTrue(mc.getBOMEnabled())
        assertEquals(10, mc.getBOMAcceptedTimeoutSeconds())
        assertEquals(0.5, mc.getBOMRQPercentage())
        assertEquals(24, mc.getBOMRequestAge())
        assertEquals(60, mc.getBOMDuration())
        assertEquals(30_000, mc.getRequestTimeoutDurationMillis())
        assertEquals(100, mc.getUserPropertyCacheLimit())
        assertEquals(4, mc.serverConfigUpdateInterval)
        assertEquals(1000, mc.currentVMaxRequestQueueSize)
        assertNull(mc.currentVEventQueueSizeThreshold)
        assertEquals(100, countly.EVENT_QUEUE_SIZE_THRESHOLD)
        assertFalse(mc.currentVLoggingEnabled)
        assertNull(mc.currentVSessionUpdateTimerDelay)
        assertFalse(mc.currentVRequiresConsent)
        assertEquals(0, mc.currentVDropAgeHours)
        assertTrue(mc.getEventFilterList().filterList.isEmpty())
        assertFalse(mc.getEventFilterList().isWhitelist)
        assertTrue(mc.getEventSegmentationFilterList().filterList.isEmpty())
        countly.halt()
    }

    /** Stored settings that allow everything leave the defaults. */
    @Test
    fun storedConfig_allowingValues() = runCountlyTest {
        store.setServerConfig(settings("""{"tracking":true,"networking":true,"crt":true}"""))

        val countly = Countly().init(config())

        assertDefaultConfigValues(countly)
        countly.halt()
    }

    /** Stored settings that forbid apply at init. */
    @Test
    fun storedConfig_forbiddingValues() = runCountlyTest {
        store.setServerConfig(settings("""{"tracking":false,"networking":false,"crt":false}"""))

        val countly = Countly().init(config())
        val mc = countly.moduleConfiguration!!

        assertFalse(mc.getNetworkingEnabled())
        assertFalse(mc.getTrackingEnabled())
        assertFalse(mc.getCrashReportingEnabled())
        countly.halt()
    }

    /** Settings given at init apply to every value they carry, and are stored. */
    @Test
    fun providedValues_areAppliedAndStored() = runCountlyTest {
        val provided = settings(
            """{"tracking":false,"networking":false,"crt":false,"vt":false,"st":false,"cet":false,"lt":false,""" +
                """"scui":8,"rqs":2000,"eqs":200,"sui":120,"cr":true,"dort":1,""" +
                """"lkl":89,"lvs":43,"lsv":25,"lbc":90,"ltl":78,"ltlpt":89,"upcl":67,""" +
                """"bom":false,"bom_at":7,"bom_rqp":0.25,"bom_ra":12,"bom_d":30,"ast":false,"avt":true,"acr":true}""",
        )

        val countly = Countly().init(config().setSDKBehaviorSettings(provided))
        val mc = countly.moduleConfiguration!!

        assertFalse(mc.getTrackingEnabled())
        assertFalse(mc.getNetworkingEnabled())
        assertFalse(mc.getCrashReportingEnabled())
        assertFalse(mc.getViewTrackingEnabled())
        assertFalse(mc.getSessionTrackingEnabled())
        assertFalse(mc.getCustomEventTrackingEnabled())
        assertFalse(mc.getLocationTrackingEnabled())
        assertEquals(8, mc.serverConfigUpdateInterval)
        assertEquals(2000, mc.currentVMaxRequestQueueSize)
        assertEquals(2000, countly.countlyStore!!.maxRequestQueueSize)
        assertEquals(200, countly.EVENT_QUEUE_SIZE_THRESHOLD)
        assertEquals(120, mc.currentVSessionUpdateTimerDelay)
        assertEquals(120_000, countly.timerPeriodMs)
        assertTrue(mc.currentVRequiresConsent)
        assertEquals(1, mc.currentVDropAgeHours)
        assertEquals(89, countly.sdkInternalLimits.maxKeyLength)
        assertEquals(43, countly.sdkInternalLimits.maxValueSize)
        assertEquals(25, countly.sdkInternalLimits.maxSegmentationValues)
        assertEquals(90, countly.sdkInternalLimits.maxBreadcrumbCount)
        assertEquals(78, countly.sdkInternalLimits.maxStackTraceLineLength)
        assertEquals(89, countly.sdkInternalLimits.maxStackTraceLinesPerThread)
        assertEquals(67, mc.getUserPropertyCacheLimit())
        assertFalse(mc.getBOMEnabled())
        assertEquals(7, mc.getBOMAcceptedTimeoutSeconds())
        assertEquals(0.25, mc.getBOMRQPercentage())
        assertEquals(12, mc.getBOMRequestAge())
        assertEquals(30, mc.getBOMDuration())
        assertFalse(mc.getAutomaticSessionTrackingEnabled())
        assertTrue(mc.getAutomaticViewTrackingEnabled())
        assertTrue(mc.getAutomaticCrashReportingEnabled())
        assertEquals(JSONObject(provided).toString(), store.getServerConfig())
        countly.halt()
    }

    /** A consent requirement in the settings applies to the consent module, over the developer's choice. */
    @Test
    fun providedConsentRequirement_appliesToConsent() = runCountlyTest {
        val countly = Countly().init(config().setSDKBehaviorSettings(settings("""{"cr":true}""")))

        assertFalse(countly.consent().getConsent(Countly.CountlyFeatureNames.events))
        countly.halt()
    }

    /** Stored settings win over the settings given at init. */
    @Test
    fun storedSettings_winOverProvidedSettings() = runCountlyTest {
        store.setServerConfig(settings("""{"tracking":false}"""))

        val countly = Countly().init(config().setSDKBehaviorSettings(settings("""{"tracking":true,"networking":false}""")))

        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())
        assertTrue(countly.moduleConfiguration!!.getNetworkingEnabled())
        countly.halt()
    }

    /** Settings stored by one init apply to the next one, until other stored settings replace them. */
    @Test
    fun configurationPersistence_AcrossMultipleInits() = runCountlyTest {
        assertNull(store.getServerConfig())

        var countly = Countly().init(config())
        assertDefaultConfigValues(countly)
        countly.stop()

        countly = Countly().init(config().setSDKBehaviorSettings(settings("""{"tracking":false,"networking":false}""")))
        assertFalse(countly.moduleConfiguration!!.getNetworkingEnabled())
        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())
        countly.stop()

        countly = Countly().init(config())
        assertFalse(countly.moduleConfiguration!!.getNetworkingEnabled())
        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())
        countly.stop()

        store.setServerConfig(settings("""{"tracking":true,"networking":false}"""))
        countly = Countly().init(config())
        assertFalse(countly.moduleConfiguration!!.getNetworkingEnabled())
        assertTrue(countly.moduleConfiguration!!.getTrackingEnabled())
        countly.halt()
    }

    /** Settings without the version, the timestamp or an inner object are rejected: nothing is stored or applied. */
    @Test
    fun invalidSettings_areRejected() = runCountlyTest {
        val invalid = listOf(
            """{"t":2,"c":{"tracking":false}}""",
            """{"v":1,"c":{"tracking":false}}""",
        )

        for (provided in invalid) {
            val log = LogRecorder()
            val countly = Countly().init(config().setSDKBehaviorSettings(provided).setLogListener(log))

            assertNull(store.getServerConfig())
            assertDefaultConfigValues(countly)
            assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleConfiguration] saveAndStoreDownloadedConfig, Retrieved configuration is not valid, ignoring it."))
            assertEquals(1, TestUtils.logCode(countly, "w121"))
            countly.halt()
        }
    }

    /** Settings that can not be read, or whose inner object is missing or not an object, are dropped with an e503. */
    @Test
    fun unreadableSettings_areDropped() = runCountlyTest {
        val unreadable = listOf(
            "not json",
            "{}",
            """{"v":1,"t":2}""",
            """{"v":1,"t":2,"c":123}""",
            """{"v":1,"t":2,"c":false}""",
            """{"v":1,"t":2,"c":"fdf"}""",
        )

        for (provided in unreadable) {
            val countly = Countly().init(config().setSDKBehaviorSettings(provided))

            assertNull(store.getServerConfig())
            assertDefaultConfigValues(countly)
            assertEquals(1, TestUtils.logCode(countly, "e503"))
            countly.halt()
        }
    }

    /**
     * Unknown keys are dropped quietly and values of the wrong type or out of range with a w121 each; the rest of the
     * settings applies, and only the supported top level keys are stored.
     */
    @Test
    fun unsupportedKeysAndValues_areRemoved() = runCountlyTest {
        val log = LogRecorder()
        val provided = """{"v":1,"t":2,"lg":{"e":false},"zz":5,"c":{"tracking":false,"rqs":"abc","bom_rqp":1.5,"czi":10,"unknown":1,"eb":"x"}}"""

        val countly = Countly().init(config().setSDKBehaviorSettings(provided).setLogListener(log))

        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())
        assertEquals(1000, countly.moduleConfiguration!!.currentVMaxRequestQueueSize)
        assertEquals(0.5, countly.moduleConfiguration!!.getBOMRQPercentage())
        assertEquals(4, TestUtils.logCode(countly, "w121"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleConfiguration] removeUnsupportedKeys, Invalid value for key: [rqs], removing it. value: [abc]"))
        assertTrue(log.has(ModuleLog.LogLevel.Debug, "[ModuleConfiguration] removeUnsupportedKeys, Unknown key: [unknown], removing it. value: [1]"))
        assertTrue(log.has(ModuleLog.LogLevel.Debug, "[ModuleConfiguration] saveAndStoreDownloadedConfig, ignoring unsupported top level keys: [zz]"))
        val stored = JSONObject(store.getServerConfig()!!)
        assertEquals(setOf("v", "t", "lg", "c"), stored.keys().asSequence().toSet())
        assertEquals("""{"tracking":false}""", stored.getJSONObject("c").toString())
        countly.halt()
    }

    /** Each listing filter is read, as a blacklist or a whitelist. */
    @Test
    fun filterConfigParsing_allFiltersCorrectlyParsed() = runCountlyTest {
        val provided = settings(
            """{"eb":["blocked_event"],"upb":["blocked_prop"],"sb":["blocked_seg"],"esb":{"specific_event":["specific_key"]},"upcl":200}""",
        )

        val countly = Countly().init(config().setSDKBehaviorSettings(provided))
        val mc = countly.moduleConfiguration!!

        assertFalse(mc.getEventFilterList().isWhitelist)
        assertEquals(setOf("blocked_event"), mc.getEventFilterList().filterList)
        assertFalse(mc.getUserPropertyFilterList().isWhitelist)
        assertEquals(setOf("blocked_prop"), mc.getUserPropertyFilterList().filterList)
        assertFalse(mc.getSegmentationFilterList().isWhitelist)
        assertEquals(setOf("blocked_seg"), mc.getSegmentationFilterList().filterList)
        assertFalse(mc.getEventSegmentationFilterList().isWhitelist)
        assertEquals(mapOf("specific_event" to setOf("specific_key")), mc.getEventSegmentationFilterList().filterList)
        assertEquals(200, mc.getUserPropertyCacheLimit())
        countly.halt()
    }

    @Test
    fun filterConfigParsing_blacklistModeSet() = runCountlyTest {
        val countly = Countly().init(config().setSDKBehaviorSettings(settings("""{"eb":["blocked_event"]}""")))

        assertFalse(countly.moduleConfiguration!!.getEventFilterList().isWhitelist)
        assertEquals(setOf("blocked_event"), countly.moduleConfiguration!!.getEventFilterList().filterList)
        countly.halt()
    }

    @Test
    fun filterConfigParsing_whitelistModeSet() = runCountlyTest {
        val provided = settings("""{"ew":["allowed_event"],"upw":["allowed_prop"],"sw":["allowed_seg"],"esw":{"e":["k1","k2"]}}""")

        val countly = Countly().init(config().setSDKBehaviorSettings(provided))
        val mc = countly.moduleConfiguration!!

        assertTrue(mc.getEventFilterList().isWhitelist)
        assertEquals(setOf("allowed_event"), mc.getEventFilterList().filterList)
        assertTrue(mc.getUserPropertyFilterList().isWhitelist)
        assertTrue(mc.getSegmentationFilterList().isWhitelist)
        assertTrue(mc.getEventSegmentationFilterList().isWhitelist)
        assertEquals(mapOf("e" to setOf("k1", "k2")), mc.getEventSegmentationFilterList().filterList)
        countly.halt()
    }

    /** With both a blacklist and a whitelist the blacklist applies; null entries are skipped. */
    @Test
    fun filterConfigParsing_blacklistWinsAndNullEntriesAreSkipped() = runCountlyTest {
        val countly = Countly().init(config().setSDKBehaviorSettings(settings("""{"eb":["a",null,"b"],"ew":["c"]}""")))

        assertFalse(countly.moduleConfiguration!!.getEventFilterList().isWhitelist)
        assertEquals(setOf("a", "b"), countly.moduleConfiguration!!.getEventFilterList().filterList)
        countly.halt()
    }

    /** The automatic tracking flags of the settings apply over the developer config. */
    @Test
    fun automaticTrackingFlags_parsedAndExposed() = runCountlyTest {
        val countly = Countly().init(config().setSDKBehaviorSettings(settings("""{"ast":false,"avt":true,"acr":true}""")))
        val mc = countly.moduleConfiguration!!

        assertFalse(mc.getAutomaticSessionTrackingEnabled())
        assertTrue(mc.getAutomaticViewTrackingEnabled())
        assertTrue(mc.getAutomaticCrashReportingEnabled())
        countly.halt()
    }

    /** Settings silent on the automatic tracking flags leave the developer config's values. */
    @Test
    fun automaticTrackingFlags_silentSettings_fallBackToLocalConfig() = runCountlyTest {
        val countly = Countly().init(config().enableManualSessionControl().setSDKBehaviorSettings(settings("""{"tracking":true}""")))
        val mc = countly.moduleConfiguration!!

        assertFalse(mc.getAutomaticSessionTrackingEnabled())
        assertFalse(mc.getAutomaticViewTrackingEnabled())
        assertFalse(mc.getAutomaticCrashReportingEnabled())
        countly.halt()
    }

    /** With tracking, networking and crash reporting off in the stored settings, nothing reaches the queues. */
    @Test
    fun trackingDisabled_NoQueueWrites() = runCountlyTest {
        store.setServerConfig(settings("""{"tracking":false,"networking":false,"crt":false}"""))
        val countly = Countly().init(config())
        val mc = countly.moduleConfiguration!!

        assertFalse(mc.getNetworkingEnabled())
        assertFalse(mc.getTrackingEnabled())
        assertFalse(mc.getCrashReportingEnabled())

        countly.events().recordEvent("d")
        countly.events().recordEvent("1")
        countly.crashes().recordHandledException(Exception())
        countly.requestQueue().addDirectRequest(emptyMap())
        countly.requestQueue().attemptToSendStoredRequests()

        TestUtils.assertQueueSizes(0, 0, countly)
        countly.halt()
    }

    /**
     * The server can turn automatic crash reporting on when the config did not, and the handler of uncaught exceptions
     * is then put in place.
     */
    @Test
    fun automaticCrashReporting_serverEnables_installsHandler() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults().automaticCrashReporting(true).build())
        val countly = Countly().init(config().enableManualSessionControl())

        try {
            assertFalse(countly.moduleCrash!!.unhandledCrashHandlerInstalled)
            runCurrent()

            assertTrue(countly.moduleConfiguration!!.getAutomaticCrashReportingEnabled())
            assertTrue(countly.moduleCrash!!.unhandledCrashHandlerInstalled)
        } finally {
            countly.halt()
        }
    }

    /**
     * When neither the config nor the server turns automatic crash reporting on, no handler of uncaught exceptions is put
     * in place, so the SDK stays out of the way of the app's other crash tools.
     */
    @Test
    fun automaticCrashReporting_devDisabledServerSilent_noHandler() = runCountlyTest {
        answerSettings(ServerConfigBuilder().tracking(true).build())
        val countly = Countly().init(config().enableManualSessionControl())
        runCurrent()

        assertFalse(countly.moduleConfiguration!!.getAutomaticCrashReportingEnabled())
        assertFalse(countly.moduleCrash!!.unhandledCrashHandlerInstalled)
        countly.halt()
    }

    /**
     * While the settings turn crash reporting off, no handler of uncaught exceptions is put in place, even when they turn
     * automatic crash reporting on.
     */
    @Test
    fun automaticCrashReporting_crashReportingOff_noHandler() = runCountlyTest {
        answerSettings(ServerConfigBuilder().crashReporting(false).automaticCrashReporting(true).build())
        val countly = Countly().init(config().enableManualSessionControl())

        try {
            runCurrent()

            assertTrue(countly.moduleConfiguration!!.getAutomaticCrashReportingEnabled())
            assertFalse(countly.moduleCrash!!.unhandledCrashHandlerInstalled)
        } finally {
            countly.halt()
        }
    }

    /**
     * Automatic crash reporting follows the config while the settings are silent on it, follows the settings once they
     * carry it, and goes back to the config's choice once the server removes it.
     */
    @Test
    fun automaticCrashReporting_followsTheConfigWhereTheSettingsAreSilent() = runCountlyTest {
        val config = config().enableManualSessionControl()
        config.crashes.enableCrashReporting()
        answerSettings(ServerConfigBuilder().tracking(true).build())
        val countly = Countly().init(config)

        try {
            runCurrent()
            assertTrue(countly.moduleConfiguration!!.getAutomaticCrashReportingEnabled())

            answerSettings(ServerConfigBuilder().automaticCrashReporting(false).build())
            fetchSettings(countly, config)
            assertFalse(countly.moduleConfiguration!!.getAutomaticCrashReportingEnabled())

            answerSettings(ServerConfigBuilder().tracking(true).build())
            fetchSettings(countly, config)
            assertTrue(countly.moduleConfiguration!!.getAutomaticCrashReportingEnabled())
        } finally {
            countly.halt()
        }
    }

    /** Settings silent on a value leave the developer's value: the backoff switch and the event queue size here. */
    @Test
    fun silentSettings_keepTheDeveloperValues() = runCountlyTest {
        val config = config().disableBackoffMechanism().setEventQueueSizeToSend(5).setSDKBehaviorSettings(settings("""{"tracking":true}"""))

        val countly = Countly().init(config)

        assertFalse(countly.moduleConfiguration!!.getBOMEnabled())
        assertEquals(5, countly.EVENT_QUEUE_SIZE_THRESHOLD)
        countly.halt()
    }

    /** The settings resolve onto the instance, never onto the config, so a second instance built from it starts clean. */
    @Test
    fun resolvedSettings_doNotLeakIntoTheConfig() = runCountlyTest {
        val config = config().setSDKBehaviorSettings(settings("""{"rqs":5,"lkl":7,"cr":true}"""))
        val countly = Countly().init(config)

        assertEquals(1000, config.maxRequestQueueSize)
        assertFalse(config.shouldRequireConsent)
        assertEquals(128, config.sdkInternalLimits.maxKeyLength)
        assertEquals(7, countly.sdkInternalLimits.maxKeyLength)
        countly.halt()
    }

    /** Init asks the server for the settings; a server that can not be reached leaves the defaults and stores nothing. */
    @Test
    fun defaultConfig_WhenServerConfigEnabledAndStorageEmpty() = runCountlyTest {
        answerSettings(null)

        val countly = Countly().init(config())
        runCurrent()

        assertEquals(1, settingsRequests().size)
        assertNull(store.getServerConfig())
        assertDefaultConfigValues(countly)
        countly.halt()
    }

    /** With the settings requests disabled, neither init nor the refresh timer asks the server for settings. */
    @Test
    fun defaultConfig_WhenServerConfigDisabledAndStorageEmpty() = runCountlyTest {
        answerSettings(ServerConfigBuilder().tracking(false).build())

        val countly = Countly().init(config().disableSDKBehaviorSettingsUpdates())
        runCurrent()
        advanceTimeBy(5 * HOUR_MS)
        runCurrent()

        assertTrue(settingsRequests().isEmpty())
        assertNull(store.getServerConfig())
        assertDefaultConfigValues(countly)
        assertEquals(0L, countly.moduleConfiguration!!.serverConfigUpdateTimer.periodMs)
        countly.halt()
    }

    /** Without settings from anywhere, every setting has its default. */
    @Test
    fun serverConfig_DefaultValues() = runCountlyTest {
        answerSettings(null)

        val countly = Countly().init(config())
        runCurrent()

        ServerConfigBuilder().defaults().validateAgainst(countly)
        countly.halt()
    }

    /** Settings given at init apply every value they carry. */
    @Test
    fun serverConfig_ProvidedValues() = runCountlyTest {
        answerSettings(null)
        val builder = allValuesSettings()

        val countly = Countly().init(config().setSDKBehaviorSettings(builder.build()))
        runCurrent()

        builder.validateAgainst(countly)
        countly.halt()
    }

    /** The settings the server answers with apply every value they carry, and are stored. */
    @Test
    fun serverConfig_ValuesFromTheServerAnswer() = runCountlyTest {
        val builder = allValuesSettings()
        answerSettings(builder.build())

        val countly = Countly().init(config())
        runCurrent()

        builder.validateAgainst(countly)
        assertEquals(builder.buildJson().getJSONObject("c").toString(), JSONObject(store.getServerConfig()!!).getJSONObject("c").toString())
        countly.halt()
    }

    /**
     * A server answer without the version, the timestamp or an inner object, one that is not JSON, or no answer at
     * all, is rejected: nothing is stored and the defaults stay.
     */
    @Test
    fun invalidConfigResponses_AreRejected() = runCountlyTest {
        val invalid = listOf(
            null,
            "not json",
            "{}",
            """{"t":2,"c":{"aa":"bb"}}""",
            """{"v":1,"c":{"aa":"bb"}}""",
            """{"v":1,"t":2}""",
            """{"v":1,"t":2,"c":123}""",
            """{"v":1,"t":2,"c":false}""",
            """{"v":1,"t":2,"c":"fdf"}""",
        )

        for (answer in invalid) {
            answerSettings(answer)
            val countly = Countly().init(config())
            runCurrent()

            assertNull(store.getServerConfig(), "answer: $answer")
            assertDefaultConfigValues(countly)
            countly.halt()
        }
        assertEquals(invalid.size, settingsRequests().size)
    }

    /**
     * The settings can raise a limit the developer set, not only lower it: the settings win in either direction,
     * and the developer's config keeps its value.
     */
    @Test
    fun internalLimits_serverCanRaiseTheDeveloperLimit() = runCountlyTest {
        store.setServerConfig(ServerConfigBuilder().defaults().keyLengthLimit(500).build())
        answerSettings(null)
        val config = config()
        config.sdkInternalLimits.setMaxKeyLength(10)

        val countly = Countly().init(config)
        runCurrent()

        assertEquals(500, countly.sdkInternalLimits.maxKeyLength)
        assertEquals(10, config.sdkInternalLimits.maxKeyLength)
        countly.halt()
    }

    /**
     * The settings are fetched again every interval the server gives, in hours: the timer's period is that interval,
     * a new interval restarts the timer with it, and halt stops it.
     */
    @Test
    fun serverConfigRefresh_repeatsEveryIntervalInHours() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults().serverConfigUpdateInterval(4).build())
        val config = config()
        val countly = Countly().init(config)
        runCurrent()
        val timer = countly.moduleConfiguration!!.serverConfigUpdateTimer
        assertEquals(4 * HOUR_MS, timer.periodMs)

        advanceTimeBy(4 * HOUR_MS - 1)
        runCurrent()
        assertEquals(1, settingsRequests().size)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, settingsRequests().size)

        answerSettings(ServerConfigBuilder().defaults().serverConfigUpdateInterval(1).build())
        fetchSettings(countly, config)
        assertEquals(1, countly.moduleConfiguration!!.currentServerConfigUpdateInterval)
        assertEquals(HOUR_MS, timer.periodMs)
        advanceTimeBy(HOUR_MS)
        runCurrent()
        assertEquals(4, settingsRequests().size)

        countly.halt()
        assertEquals(0L, timer.periodMs)
    }

    /**
     * The update interval of stored settings runs the refresh timer from init on, also when the server's answer
     * carries the same interval and so changes nothing.
     */
    @Test
    fun storedUpdateInterval_runsTheTimerFromInit() = runCountlyTest {
        val settings = ServerConfigBuilder().serverConfigUpdateInterval(8).build()
        store.setServerConfig(settings)
        answerSettings(settings)

        val countly = Countly().init(config())
        runCurrent()

        assertEquals(8 * HOUR_MS, countly.moduleConfiguration!!.serverConfigUpdateTimer.periodMs)
        countly.halt()
    }

    /**
     * A developer who turns the backoff mechanism off has it off from the very start, before any settings are
     * stored, and keeps it off while the settings say nothing about it; settings that turn it on still win. A
     * developer who leaves it alone has it on from the start.
     */
    @Test
    fun backoffMechanism_developerChoiceHoldsBeforeAnySettingsArrive() = runCountlyTest {
        answerSettings(null)
        val config = config().disableBackoffMechanism()
        val countly = Countly().init(config)
        runCurrent()
        assertNull(store.getServerConfig())
        assertFalse(countly.moduleConfiguration!!.getBOMEnabled())

        answerSettings(ServerConfigBuilder().defaults().build())
        fetchSettings(countly, config)
        assertNotNull(store.getServerConfig())
        assertFalse(countly.moduleConfiguration!!.getBOMEnabled())

        answerSettings(ServerConfigBuilder().defaults().backoffMechanism(true).build())
        fetchSettings(countly, config)
        assertTrue(countly.moduleConfiguration!!.getBOMEnabled())
        countly.halt()

        answerSettings(null)
        val second = Countly().init(config())
        runCurrent()
        assertTrue(second.moduleConfiguration!!.getBOMEnabled())
        second.halt()
    }

    @Test
    fun userPropertyCacheLimit_defaultValue() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults().build())

        val countly = Countly().init(config().enableManualSessionControl())
        runCurrent()

        assertEquals(100, countly.moduleConfiguration!!.getUserPropertyCacheLimit())
        countly.halt()
    }

    @Test
    fun userPropertyCacheLimit_serverConfigUpdate() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults().userPropertyCacheLimit(50).build())

        val countly = Countly().init(config().enableManualSessionControl())
        runCurrent()

        assertEquals(50, countly.moduleConfiguration!!.getUserPropertyCacheLimit())
        countly.halt()
    }

    @Test
    fun userPropertyCacheLimit_configuredViaSdkBehaviorSettings() = runCountlyTest {
        answerSettings(null)
        val provided = ServerConfigBuilder().defaults().userPropertyCacheLimit(75).build()

        val countly = Countly().init(config().enableManualSessionControl().setSDKBehaviorSettings(provided))
        runCurrent()

        assertEquals(75, countly.moduleConfiguration!!.getUserPropertyCacheLimit())
        countly.halt()
    }

    /**
     * Each settings answer replaces the stored settings. A setting the server stops sending goes back to the
     * developer's value, or to the SDK default when the developer set none, instead of keeping the last server value.
     */
    @Test
    fun removedSetting_goesBackToTheDeveloperValue() = runCountlyTest {
        val config = config().setEventQueueSizeToSend(7)
        config.sdkInternalLimits.setMaxKeyLength(40)
        answerSettings(ServerConfigBuilder().tracking(false).eventQueueSize(3).keyLengthLimit(20).build())
        val countly = Countly().init(config)
        runCurrent()
        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())
        assertEquals(3, countly.moduleConfiguration!!.currentVEventQueueSizeThreshold)
        assertEquals(20, countly.sdkInternalLimits.maxKeyLength)

        answerSettings(ServerConfigBuilder().networking(true).build())
        fetchSettings(countly, config)

        assertTrue(countly.moduleConfiguration!!.getTrackingEnabled(), "tracking was removed and goes back to the default")
        assertEquals(7, countly.moduleConfiguration!!.currentVEventQueueSizeThreshold, "the event queue size goes back to the developer's value")
        assertEquals(40, countly.sdkInternalLimits.maxKeyLength, "the key length limit goes back to the developer's value")
        val stored = JSONObject(store.getServerConfig()!!).getJSONObject(ModuleConfiguration.keyRConfig)
        assertEquals(1, stored.length(), "the stored settings are replaced, not merged")
        assertTrue(stored.getBoolean(ModuleConfiguration.keyRNetworking))
        countly.halt()
    }

    /**
     * An answer with no settings, which the server sends once every setting is removed from SDK Manager, brings back
     * all developer values: the server no longer requires consent, and tracking and the queue size are the developer's.
     */
    @Test
    fun emptySettings_bringBackAllDeveloperValues() = runCountlyTest {
        val config = config().setMaxRequestQueueSize(500)
        answerSettings(ServerConfigBuilder().tracking(false).consentRequired(true).requestQueueSize(50).build())
        val countly = Countly().init(config)
        runCurrent()
        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())
        assertTrue(countly.moduleConfiguration!!.currentVRequiresConsent)
        assertEquals(50, countly.moduleConfiguration!!.currentVMaxRequestQueueSize)

        answerSettings(ServerConfigBuilder().build())
        fetchSettings(countly, config)

        assertTrue(countly.moduleConfiguration!!.getTrackingEnabled())
        assertFalse(countly.moduleConfiguration!!.currentVRequiresConsent)
        assertEquals(500, countly.moduleConfiguration!!.currentVMaxRequestQueueSize)
        assertEquals(0, JSONObject(store.getServerConfig()!!).getJSONObject(ModuleConfiguration.keyRConfig).length())
        countly.halt()
    }

    /**
     * A request age limit the server stops sending is turned off everywhere it is used: when sending, and when the
     * full queue drops its oldest requests.
     */
    @Test
    fun removedRequestAgeLimit_isTurnedOffInTheStoreToo() = runCountlyTest {
        val config = config()
        answerSettings(ServerConfigBuilder().dropOldRequestTime(2).build())
        val countly = Countly().init(config)
        runCurrent()
        assertEquals(2, countly.moduleConfiguration!!.currentVDropAgeHours)
        assertEquals(2, countly.countlyStore!!.dropAgeHours)

        answerSettings(ServerConfigBuilder().tracking(true).build())
        fetchSettings(countly, config)

        assertEquals(0, countly.moduleConfiguration!!.currentVDropAgeHours)
        assertEquals(0, countly.countlyStore!!.dropAgeHours, "the store keeps no age limit of its own")
        countly.halt()
    }

    /** An unusable answer replaces nothing: the settings in use and the stored settings stay as they were. */
    @Test
    fun unusableAnswer_keepsTheSettingsInUse() = runCountlyTest {
        val config = config()
        answerSettings(ServerConfigBuilder().tracking(false).build())
        val countly = Countly().init(config)
        runCurrent()
        val storedBefore = store.getServerConfig()
        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())

        answerSettings("""{"v":1,"t":2}""")
        fetchSettings(countly, config)

        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())
        assertEquals(storedBefore, store.getServerConfig())
        countly.halt()
    }

    /**
     * An app that never set an event queue size goes back to the SDK default as soon as the server stops sending
     * one, not only at the next start.
     */
    @Test
    fun removedEventQueueSize_withoutDeveloperValue_goesBackToTheSdkDefault() = runCountlyTest {
        val config = config()
        answerSettings(ServerConfigBuilder().eventQueueSize(3).build())
        val countly = Countly().init(config)
        runCurrent()
        assertEquals(3, countly.moduleConfiguration!!.currentVEventQueueSizeThreshold)
        assertEquals(3, countly.EVENT_QUEUE_SIZE_THRESHOLD)

        answerSettings(ServerConfigBuilder().tracking(true).build())
        fetchSettings(countly, config)

        assertEquals(Countly.EVENT_QUEUE_SIZE_THRESHOLD_DEFAULT, countly.moduleConfiguration!!.currentVEventQueueSizeThreshold)
        assertEquals(Countly.EVENT_QUEUE_SIZE_THRESHOLD_DEFAULT, countly.EVENT_QUEUE_SIZE_THRESHOLD)
        countly.halt()
    }

    /**
     * Settings a CountlyConfig option sets go back to that option, not to the SDK default, once the server stops
     * sending them: automatic view tracking, the backoff mechanism, the session update interval and the request age
     * limit.
     */
    @Test
    fun removedSettings_goBackToTheDeveloperChoices() = runCountlyTest {
        val config = config().enableAutomaticViewTracking().disableBackoffMechanism().setUpdateSessionTimerDelay(30).setRequestDropAgeHours(5)
        answerSettings(ServerConfigBuilder().automaticViewTracking(false).backoffMechanism(true).sessionUpdateInterval(90).dropOldRequestTime(10).build())
        val countly = Countly().init(config)
        runCurrent()
        val configuration = countly.moduleConfiguration!!
        assertFalse(configuration.getAutomaticViewTrackingEnabled())
        assertTrue(configuration.getBOMEnabled())
        assertEquals(90, configuration.currentVSessionUpdateTimerDelay)
        assertEquals(10, configuration.currentVDropAgeHours)

        answerSettings(ServerConfigBuilder().build())
        fetchSettings(countly, config)

        assertTrue(configuration.getAutomaticViewTrackingEnabled())
        assertFalse(configuration.getBOMEnabled())
        assertEquals(30, configuration.currentVSessionUpdateTimerDelay)
        assertEquals(5, configuration.currentVDropAgeHours)
        assertEquals(5, countly.countlyStore!!.dropAgeHours)
        countly.halt()
    }

    /**
     * Settings given with setSDKBehaviorSettings stand in for the server's until its first answer arrives. That
     * answer replaces them, so a setting it does not carry goes back to the CountlyConfig value or the SDK default.
     */
    @Test
    fun providedSettings_applyUntilTheFirstServerAnswer() = runCountlyTest {
        val config = config().setSDKBehaviorSettings(ServerConfigBuilder().tracking(false).eventQueueSize(7).build())
        answerSettings(null)
        val countly = Countly().init(config)
        runCurrent()
        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())
        assertEquals(7, countly.moduleConfiguration!!.currentVEventQueueSizeThreshold)

        answerSettings(ServerConfigBuilder().requestQueueSize(500).build())
        fetchSettings(countly, config)

        assertTrue(countly.moduleConfiguration!!.getTrackingEnabled())
        assertEquals(Countly.EVENT_QUEUE_SIZE_THRESHOLD_DEFAULT, countly.moduleConfiguration!!.currentVEventQueueSizeThreshold)
        assertEquals(500, countly.moduleConfiguration!!.currentVMaxRequestQueueSize)
        val stored = JSONObject(store.getServerConfig()!!).getJSONObject(ModuleConfiguration.keyRConfig)
        assertEquals(1, stored.length(), "only the server's answer is stored")
        countly.halt()
    }

    /**
     * One unusable value does not throw away the rest of a valid answer: that setting goes back to the developer's
     * value and every other setting the answer carries is applied.
     */
    @Test
    fun unusableValue_goesBackToTheDeveloperValue_andTheRestOfTheAnswerApplies() = runCountlyTest {
        val config = config()
        answerSettings(ServerConfigBuilder().requestQueueSize(50).build())
        val countly = Countly().init(config)
        runCurrent()
        assertEquals(50, countly.moduleConfiguration!!.currentVMaxRequestQueueSize)

        answerSettings("""{"v":1,"t":2,"c":{"rqs":"abc","tracking":false}}""")
        fetchSettings(countly, config)

        assertEquals(1000, countly.moduleConfiguration!!.currentVMaxRequestQueueSize)
        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())
        countly.halt()
    }

    /**
     * A request queue limit below 1 is rejected with a w121 and the developer's limit stays, in the module and in the
     * store, whose oldest-request cleanup needs room for at least one request.
     */
    @Test
    fun requestQueueSizeBelowOne_isRejected() = runCountlyTest {
        val config = config().setMaxRequestQueueSize(300)
        answerSettings(ServerConfigBuilder().requestQueueSize(0).build())
        val countly = Countly().init(config)
        runCurrent()

        assertEquals(300, countly.moduleConfiguration!!.currentVMaxRequestQueueSize)
        assertEquals(300, countly.countlyStore!!.maxRequestQueueSize)
        assertEquals(1, TestUtils.logCode(countly, "w121"))

        answerSettings(ServerConfigBuilder().requestQueueSize(-5).build())
        fetchSettings(countly, config)

        assertEquals(300, countly.moduleConfiguration!!.currentVMaxRequestQueueSize)
        assertEquals(300, countly.countlyStore!!.maxRequestQueueSize)
        assertEquals(2, TestUtils.logCode(countly, "w121"))
        countly.halt()
    }

    /**
     * A filter that the latest answer turns from a whitelist into a blacklist, or back, filters with the list that
     * answer carries and nothing else.
     */
    @Test
    fun filterType_followsTheLatestAnswer() = runCountlyTest {
        val allowed = setOf("allowed_event")
        val blocked = setOf("blocked_event")
        val config = config()
        answerSettings(ServerConfigBuilder().eventFilterList(allowed, true).build())
        val countly = Countly().init(config)
        runCurrent()
        assertTrue(countly.moduleConfiguration!!.getEventFilterList().isWhitelist)
        assertEquals(allowed, countly.moduleConfiguration!!.getEventFilterList().filterList)

        answerSettings(ServerConfigBuilder().eventFilterList(blocked, false).build())
        fetchSettings(countly, config)
        assertFalse(countly.moduleConfiguration!!.getEventFilterList().isWhitelist)
        assertEquals(blocked, countly.moduleConfiguration!!.getEventFilterList().filterList)

        answerSettings(ServerConfigBuilder().eventFilterList(allowed, true).build())
        fetchSettings(countly, config)
        assertTrue(countly.moduleConfiguration!!.getEventFilterList().isWhitelist)
        assertEquals(allowed, countly.moduleConfiguration!!.getEventFilterList().filterList)
        countly.halt()
    }

    /**
     * An answer that arrives after halt, which cleared what the instance stored, is not applied and stores nothing, so
     * the next init starts without it.
     */
    @Test
    fun answerAfterHalt_isNotAppliedOrStored() = runCountlyTest {
        val release = CompletableDeferred<Unit>()
        server().onRequest = { if (it.params["method"] == "sc") release.await() }
        answerSettings(ServerConfigBuilder().defaults().requestQueueSize(1500).build())
        val countly = Countly().init(config())
        runCurrent()

        countly.halt()
        release.complete(Unit)
        runCurrent()

        assertTrue(store.getServerConfig().isNullOrEmpty(), store.getServerConfig())
    }

    /**
     * A filter handed out keeps its list and its type through a later answer, which hands out a filter of its own, so
     * a thread filtering while the answer arrives never filters with the list of one and the type of the other.
     */
    @Test
    fun filterHandedOut_keepsItsListAndTypeThroughALaterAnswer() = runCountlyTest {
        val config = config()
        answerSettings(ServerConfigBuilder().eventFilterList(setOf("allowed_event"), true).segmentationFilterList(setOf("allowed_key"), true).build())
        val countly = Countly().init(config)
        runCurrent()
        val configuration = countly.moduleConfiguration!!
        val eventFilter = configuration.getEventFilterList()
        val userPropertyFilter = configuration.getUserPropertyFilterList()
        val segmentationFilter = configuration.getSegmentationFilterList()
        val eventSegmentationFilter = configuration.getEventSegmentationFilterList()

        answerSettings(
            ServerConfigBuilder().eventFilterList(setOf("blocked_event"), false).userPropertyFilterList(setOf("blocked_property"), false)
                .segmentationFilterList(setOf("blocked_key"), false).eventSegmentationFilterMap(mapOf("e" to setOf("k")), true).build(),
        )
        fetchSettings(countly, config)

        assertEquals(setOf("allowed_event") to true, eventFilter.filterList to eventFilter.isWhitelist)
        assertEquals(emptySet<String>() to false, userPropertyFilter.filterList to userPropertyFilter.isWhitelist)
        assertEquals(setOf("allowed_key") to true, segmentationFilter.filterList to segmentationFilter.isWhitelist)
        assertEquals(emptyMap<String, Set<String>>() to false, eventSegmentationFilter.filterList to eventSegmentationFilter.isWhitelist)
        assertEquals(setOf("blocked_event") to false, configuration.getEventFilterList().let { it.filterList to it.isWhitelist })
        assertEquals(mapOf("e" to setOf("k")) to true, configuration.getEventSegmentationFilterList().let { it.filterList to it.isWhitelist })
        countly.halt()
    }

    /**
     * Starting with stored settings that match what the developer configured, and getting the same answer again, is
     * not a configuration change: the event queue size and the session update interval the developer left unset
     * resolve to the SDK defaults the SDK already uses.
     */
    @Test
    fun unchangedSettings_areNotReportedAsAChange() = runCountlyTest {
        val settings = ServerConfigBuilder().tracking(true).build()
        store.setServerConfig(settings)
        val log = LogRecorder()
        answerSettings(settings)

        val countly = Countly().init(config().setLogListener(log))
        runCurrent()

        assertEquals(1, settingsRequests().size)
        assertEquals(Countly.EVENT_QUEUE_SIZE_THRESHOLD_DEFAULT, countly.moduleConfiguration!!.currentVEventQueueSizeThreshold)
        assertEquals(emptyList(), log.messages(ModuleLog.LogLevel.Info).filter { "SDK configuration has changed" in it })
        countly.halt()
    }

    /**
     * The content settings in an answer are accepted and have no effect here: they log no warning or error, take no
     * health check code, and the rest of the answer applies.
     */
    @Test
    fun contentKeysAreIgnored() = runCountlyTest {
        val log = LogRecorder()
        answerSettings(
            ServerConfigBuilder().contentZone(true).refreshContentZone(false).contentZoneInterval(60)
                .journeyTriggerEvents(setOf("purchase")).journeyTriggerViews(setOf("checkout"))
                .topLevelKey(ModuleConfiguration.keyRContentTriggers, JSONObject("""{"e":["purchase"]}"""))
                .tracking(false).requestQueueSize(300)
                .build(),
        )

        val countly = Countly().init(config().setLogListener(log))
        runCurrent()

        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())
        assertEquals(300, countly.moduleConfiguration!!.currentVMaxRequestQueueSize)
        //Android warns at init that the test gives no application class
        val warnings = log.messages(ModuleLog.LogLevel.Warning).filterNot { it.startsWith("[Init] Initialising the SDK without providing the application class") }
        assertEquals(emptyList(), warnings)
        assertEquals(emptyList(), log.messages(ModuleLog.LogLevel.Error))
        assertEquals(0, TestUtils.logCode(countly, "w121"))
        countly.halt()
    }

    /**
     * The first screen started after the update interval has passed since the last fetch asks for the settings
     * again; an earlier start, or a start while a screen is already started, does not.
     */
    @Test
    fun firstScreenStart_afterTheInterval_fetchesTheSettings() = runCountlyTest {
        val clock = TestClock(1_000_000_000L).also { it.install() }
        answerSettings(null)
        val countly = Countly().init(config())
        CountlyLifecycleDispatcher.register(countly)
        runCurrent()
        assertEquals(1, settingsRequests().size)

        clock.advanceBy(4 * HOUR_MS - MINUTE_MS)
        CountlyLifecycleDispatcher.screenStarted(null)
        runCurrent()
        CountlyLifecycleDispatcher.screenStopped(null)
        assertEquals(1, settingsRequests().size, "the interval has not passed yet")

        clock.advanceBy(2 * MINUTE_MS)
        CountlyLifecycleDispatcher.screenStarted(null)
        runCurrent()
        assertEquals(2, settingsRequests().size)

        clock.advanceBy(5 * HOUR_MS)
        CountlyLifecycleDispatcher.screenStarted(null)
        runCurrent()
        assertEquals(2, settingsRequests().size, "a second started screen is not a first start")

        CountlyLifecycleDispatcher.screenStopped(null)
        CountlyLifecycleDispatcher.screenStopped(null)
        countly.halt()
    }

    /**
     * Whether the update interval has passed goes by the clock. The timestamps of a burst within one millisecond run
     * ahead of the clock, and the time of a fetch is not one of them.
     */
    @Test
    fun firstScreenStart_afterTheIntervalOnTheClock_fetchesTheSettingsAfterABurstOfTimestamps() = runCountlyTest {
        val clock = TestClock(1_000_000_000L).also { it.install() }
        answerSettings(null)
        val config = config()
        val countly = Countly().init(config)
        CountlyLifecycleDispatcher.register(countly)
        runCurrent()
        repeat(MINUTE_MS.toInt()) { UtilsTime.currentTimestampMs() }
        fetchSettings(countly, config)
        assertEquals(2, settingsRequests().size)

        clock.advanceBy(4 * HOUR_MS + 1)
        CountlyLifecycleDispatcher.screenStarted(null)
        runCurrent()

        assertEquals(3, settingsRequests().size)
        CountlyLifecycleDispatcher.screenStopped(null)
        countly.halt()
    }

    /** Checking whether a settings fetch is due draws no timestamp. */
    @Test
    fun settingsFetchDueCheck_drawsNoTimestamp() = runCountlyTest {
        TestClock(1_000_000_000L).install()
        answerSettings(null)
        val countly = Countly().init(config())
        runCurrent()
        val before = UtilsTime.currentTimestampMs()

        repeat(100) { countly.moduleConfiguration!!.fetchIfTimeIsUpForFetchingServerConfig() }

        assertEquals(before + 1, UtilsTime.currentTimestampMs())
        assertEquals(1, settingsRequests().size)
        countly.halt()
    }

    /** Networking turned off by the settings does not stop the settings requests, so the server can turn it on again. */
    @Test
    fun networkingDisabled_settingsAreStillFetched() = runCountlyTest {
        store.setServerConfig(ServerConfigBuilder().networking(false).build())
        answerSettings(ServerConfigBuilder().networking(true).build())

        val countly = Countly().init(config())
        assertFalse(countly.moduleConfiguration!!.getNetworkingEnabled())
        runCurrent()

        assertEquals(1, settingsRequests().size)
        assertTrue(countly.moduleConfiguration!!.getNetworkingEnabled())
        countly.halt()
    }

    /** In temporary device ID mode the server is not asked for the settings. */
    @Test
    fun temporaryDeviceId_settingsAreNotFetched() = runCountlyTest {
        answerSettings(ServerConfigBuilder().tracking(false).build())
        //temporary device ID mode applies only when no device ID is given
        val config = TestUtils.createBaseConfig(testScheduler, server(), deviceId = null).enableTemporaryDeviceIdMode()

        val countly = Countly().init(config)
        runCurrent()

        assertTrue(countly.moduleDeviceId!!.isTemporaryIdEnabled())
        assertTrue(settingsRequests().isEmpty())
        assertTrue(countly.moduleConfiguration!!.getTrackingEnabled())
        countly.halt()
    }

    /** An answer to a request made before the app key changed is not applied or stored; the change's own request is. */
    @Test
    fun answerAfterAnAppKeyChange_isIgnored() = runCountlyTest {
        assertAnswerRequestedBeforeTheChangeIsIgnored { it.requestQueue().changeAppKey("another_app_key") }
        assertEquals("another_app_key", settingsRequests().last().params["app_key"])
    }

    /** An answer to a request made before the server URL changed is not applied or stored; the change's own request is. */
    @Test
    fun answerAfterAServerUrlChange_isIgnored() = runCountlyTest {
        assertAnswerRequestedBeforeTheChangeIsIgnored { it.requestQueue().changeServerUrl("https://another.server") }
        assertEquals("https://another.server", settingsRequests().last().server)
    }

    /**
     * Holds the settings request init makes until [change] has made its own, which is answered with empty settings,
     * then answers the held one with tracking off: tracking stays on and only the empty settings are stored.
     */
    private fun TestScope.assertAnswerRequestedBeforeTheChangeIsIgnored(change: (Countly) -> Unit) {
        val release = CompletableDeferred<Unit>()
        server().onRequest = {
            if (it.params["method"] == "sc" && it.params["app_key"] == TestUtils.commonAppKey && it.server == TestUtils.commonURL) {
                release.await()
            }
        }
        answerSettings(ServerConfigBuilder().build())
        answerSettings(ServerConfigBuilder().tracking(false).build())
        val countly = Countly().init(config())
        runCurrent()

        change(countly)
        runCurrent()
        release.complete(Unit)
        runCurrent()

        assertEquals(2, settingsRequests().size)
        assertTrue(countly.moduleConfiguration!!.getTrackingEnabled())
        assertFalse(JSONObject(assertNotNull(store.getServerConfig())).getJSONObject("c").has(ModuleConfiguration.keyRTracking))
        countly.halt()
    }

    /** Leaving temporary device ID mode asks the server for the settings under the device ID it was left with. */
    @Test
    fun exitingTemporaryIdMode_fetchesTheSettings() = runCountlyTest {
        answerSettings(ServerConfigBuilder().tracking(false).build())
        val config = TestUtils.createBaseConfig(testScheduler, server(), deviceId = null).enableTemporaryDeviceIdMode()
        val countly = Countly().init(config)
        runCurrent()
        assertTrue(settingsRequests().isEmpty())

        countly.deviceId().changeWithoutMerge("real_device_id")
        runCurrent()

        assertEquals("real_device_id", settingsRequests().single().params["device_id"])
        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())
        countly.halt()
    }

    /** With the settings requests disabled, neither leaving temporary ID mode nor an app key or URL change asks for them. */
    @Test
    fun settingsRequestsDisabled_changesDoNotFetchThem() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler, server(), deviceId = null).enableTemporaryDeviceIdMode()
            .disableSDKBehaviorSettingsUpdates()
        val countly = Countly().init(config)
        runCurrent()

        countly.deviceId().changeWithoutMerge("real_device_id")
        countly.requestQueue().changeAppKey("another_app_key")
        countly.requestQueue().changeServerUrl("https://another.server")
        runCurrent()

        assertTrue(settingsRequests().isEmpty())
        countly.halt()
    }

    /** An answer that arrives after halt neither applies nor stores anything. */
    @Test
    fun answerAfterHalt_isDropped() = runCountlyTest {
        answerSettings(ServerConfigBuilder().tracking(false).build())
        val countly = Countly().init(config())

        countly.halt()
        runCurrent()

        assertNull(store.getServerConfig())
    }

    // ================ Events ================

    /** Initialises an instance with sessions left to the test, with the server's [settings] in use. */
    private fun TestScope.initWithSettings(settings: ServerConfigBuilder): Countly {
        answerSettings(settings.build())
        val countly = Countly().init(config().enableManualSessionControl())
        runCurrent()
        return countly
    }

    private fun validateEventInRQ(countly: Countly, eventName: String, segmentation: Map<String, Any?>, idx: Int, rqCount: Int, eventIdx: Int, eventCount: Int) {
        ModuleEventsTests.validateEventInRQ(countly, eventName, segmentation, idx = idx, rqCount = rqCount, eventIdx = eventIdx, eventCount = eventCount)
    }

    /** Order-independent variant: asserts the event is in the request's batch, whatever slot it occupies. */
    private fun validateEventInRQByKey(countly: Countly, eventName: String, segmentation: Map<String, Any?>, idx: Int, rqCount: Int, eventCount: Int) {
        ModuleEventsTests.validateEventInRQByKey(countly, eventName, segmentation, idx = idx, rqCount = rqCount, eventCount = eventCount)
    }

    /**
     * Tests that the event queue size limit is properly enforced.
     * Verifies that:
     * 1. Events are queued until the size limit is reached
     * 2. When limit is reached, events sent in a batch
     * 3. New events queued after the batch sent
     */
    @Test
    fun eventQueueSize() = runCountlyTest {
        val countly = initWithSettings(ServerConfigBuilder().eventQueueSize(3))
        TestUtils.assertQueueSizes(0, 0, countly)

        countly.events().recordEvent("test_event")
        TestUtils.assertQueueSizes(0, 1, countly)

        countly.events().recordEvent("test_event_1")
        TestUtils.assertQueueSizes(0, 2, countly)

        countly.events().recordEvent("test_event_2")
        TestUtils.assertQueueSizes(1, 0, countly)

        countly.events().recordEvent("test_event_3")
        TestUtils.assertQueueSizes(1, 1, countly)

        validateEventInRQByKey(countly, "test_event", TestUtils.map(), 0, 1, 3)
        validateEventInRQByKey(countly, "test_event_1", TestUtils.map(), 0, 1, 3)
        validateEventInRQByKey(countly, "test_event_2", TestUtils.map(), 0, 1, 3)
        countly.halt()
    }

    /**
     * Tests that event blacklist properly blocks filtered events.
     * Events in the blacklist should not be recorded.
     */
    @Test
    fun eventFilter_blacklist_blocksFilteredEvents() = runCountlyTest {
        val countly = initWithSettings(ServerConfigBuilder().defaults().eventFilterList(setOf("blocked_event", "another_blocked"), false))

        // Record a blocked event - should not be recorded
        countly.events().recordEvent("blocked_event")
        assertEquals(0, store.getEventQueueSize())

        // Record another blocked event - should not be recorded
        countly.events().recordEvent("another_blocked")
        assertEquals(0, store.getEventQueueSize())

        // Record an allowed event - should be recorded
        countly.events().recordEvent("allowed_event")
        assertEquals(1, store.getEventQueueSize())
        assertTrue(store.getEvents()[0].contains("allowed_event"))

        // Verify the filter state
        assertFalse(countly.moduleConfiguration!!.getEventFilterList().isWhitelist)
        assertTrue(countly.moduleConfiguration!!.getEventFilterList().filterList.contains("blocked_event"))
        countly.halt()
    }

    /**
     * Tests that event whitelist only allows specified events.
     * Only events in the whitelist should be recorded.
     */
    @Test
    fun eventFilter_whitelist_onlyAllowsSpecifiedEvents() = runCountlyTest {
        val countly = initWithSettings(ServerConfigBuilder().defaults().eventFilterList(setOf("allowed_event", "another_allowed"), true))

        // Record an allowed event - should be recorded
        countly.events().recordEvent("allowed_event")
        assertEquals(1, store.getEventQueueSize())

        // Record another allowed event - should be recorded
        countly.events().recordEvent("another_allowed")
        assertEquals(2, store.getEventQueueSize())

        // Record an event not in whitelist - should not be recorded
        countly.events().recordEvent("not_in_whitelist")
        assertEquals(2, store.getEventQueueSize())

        assertFalse(store.getEvents()[0].contains("not_in_whitelist"))
        assertFalse(store.getEvents()[1].contains("not_in_whitelist"))

        // Verify the filter state
        assertTrue(countly.moduleConfiguration!!.getEventFilterList().isWhitelist)
        assertTrue(countly.moduleConfiguration!!.getEventFilterList().filterList.contains("allowed_event"))
        countly.halt()
    }

    /**
     * Tests that an empty event filter allows all events.
     * When no filter rules are defined, all events should pass through.
     */
    @Test
    fun eventFilter_emptyFilter_allowsAllEvents() = runCountlyTest {
        val countly = initWithSettings(ServerConfigBuilder().defaults().eventFilterList(emptySet(), false))

        // All events should be recorded with empty filter
        countly.events().recordEvent("event_1")
        assertEquals(1, store.getEventQueueSize())

        countly.events().recordEvent("event_2")
        assertEquals(2, store.getEventQueueSize())

        countly.events().recordEvent("any_event")
        assertEquals(3, store.getEventQueueSize())
        countly.halt()
    }

    /**
     * Tests that internal events bypass event filters.
     * Internal SDK events like views should not be affected by event filters.
     */
    @Test
    fun eventFilter_internalEventsNotAffected() = runCountlyTest {
        val countly = initWithSettings(ServerConfigBuilder().defaults().eventFilterList(setOf("[CLY]_view", "test_blocked"), false))

        val initialQueueSize = store.getEventQueueSize()

        // View events should still be recorded (internal events bypass filters)
        countly.views().startView("test_view")
        assertEquals(initialQueueSize + 1, store.getEventQueueSize())

        // Custom blocked event should be blocked
        countly.events().recordEvent("test_blocked")
        assertEquals(initialQueueSize + 1, store.getEventQueueSize()) // Still same, blocked

        assertTrue(store.getEvents()[initialQueueSize].contains("[CLY]_view"))
        countly.halt()
    }

    /** Tests that segmentation blacklist removes filtered keys from event segmentation. */
    @Test
    fun segmentationFilter_blacklist_removesFilteredKeys() = runCountlyTest {
        val countly = initWithSettings(ServerConfigBuilder().defaults().segmentationFilterList(setOf("blocked_key", "another_blocked"), false).eventQueueSize(1))

        countly.events().recordEvent("test_event", TestUtils.map("blocked_key", "value1", "another_blocked", "value2", "allowed_key", "value3"))

        // Verify only allowed_key is in the recorded event
        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        validateEventInRQ(countly, "test_event", TestUtils.map("allowed_key", "value3"), 0, 1, 0, 1)
        countly.halt()
    }

    /** Tests that segmentation whitelist only keeps specified keys. */
    @Test
    fun segmentationFilter_whitelist_onlyKeepsSpecifiedKeys() = runCountlyTest {
        val countly = initWithSettings(ServerConfigBuilder().defaults().segmentationFilterList(setOf("allowed_key"), true).eventQueueSize(1))

        countly.events().recordEvent("test_event", TestUtils.map("allowed_key", "value1", "not_allowed_1", "value2", "not_allowed_2", "value3"))

        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        validateEventInRQ(countly, "test_event", TestUtils.map("allowed_key", "value1"), 0, 1, 0, 1)
        countly.halt()
    }

    /** Tests that empty segmentation filter allows all keys. */
    @Test
    fun segmentationFilter_emptyFilter_allowsAllKeys() = runCountlyTest {
        val countly = initWithSettings(ServerConfigBuilder().defaults().segmentationFilterList(emptySet(), false).eventQueueSize(1))

        countly.events().recordEvent("test_event", TestUtils.map("key1", "value1", "key2", "value2"))

        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        validateEventInRQ(countly, "test_event", TestUtils.map("key1", "value1", "key2", "value2"), 0, 1, 0, 1)
        countly.halt()
    }

    /** Tests that event-specific segmentation blacklist only affects specified events. */
    @Test
    fun eventSegmentationFilter_blacklist_affectsSpecificEvents() = runCountlyTest {
        val filterMap = mapOf("event1" to setOf("blocked_for_event1"))
        val countly = initWithSettings(ServerConfigBuilder().defaults().eventSegmentationFilterMap(filterMap, false).eventQueueSize(1))

        // For event1, blocked_for_event1 should be removed
        countly.events().recordEvent("event1", TestUtils.map("blocked_for_event1", "value1", "allowed_key", "value2"))

        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        validateEventInRQ(countly, "event1", TestUtils.map("allowed_key", "value2"), 0, 1, 0, 1)

        // For event2, blocked_for_event1 should NOT be removed (filter only applies to event1)
        countly.events().recordEvent("event2", TestUtils.map("blocked_for_event1", "value1", "other_key", "value2"))

        assertEquals(2, TestUtils.getCurrentRQ(countly).size)
        validateEventInRQ(countly, "event2", TestUtils.map("blocked_for_event1", "value1", "other_key", "value2"), 1, 2, 0, 1)
        countly.halt()
    }

    /** Tests that event-specific segmentation whitelist only keeps specified keys for that event. */
    @Test
    fun eventSegmentationFilter_whitelist_onlyKeepsSpecifiedKeysForEvent() = runCountlyTest {
        val filterMap = mapOf("event1" to setOf("allowed_for_event1"))
        val countly = initWithSettings(ServerConfigBuilder().defaults().eventSegmentationFilterMap(filterMap, true).eventQueueSize(1))

        // For event1, only allowed_for_event1 should remain
        countly.events().recordEvent("event1", TestUtils.map("allowed_for_event1", "value1", "not_allowed", "value2"))

        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        validateEventInRQ(countly, "event1", TestUtils.map("allowed_for_event1", "value1"), 0, 1, 0, 1)
        countly.halt()
    }

    /** Tests that events without specific rules pass all segmentation. */
    @Test
    fun eventSegmentationFilter_noRulesForEvent_allowsAllSegmentation() = runCountlyTest {
        val filterMap = mapOf("event1" to setOf("some_key"))
        val countly = initWithSettings(ServerConfigBuilder().defaults().eventSegmentationFilterMap(filterMap, false).eventQueueSize(1))

        // event2 has no rules, so all segmentation should pass
        countly.events().recordEvent("event2", TestUtils.map("any_key", "value1", "any_other_key", "value2"))

        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        validateEventInRQ(countly, "event2", TestUtils.map("any_key", "value1", "any_other_key", "value2"), 0, 1, 0, 1)
        countly.halt()
    }

    /** Tests that both general segmentation filter and event-specific filter are applied. */
    @Test
    fun segmentationFilters_combined_bothFiltersApplied() = runCountlyTest {
        val countly = initWithSettings(
            ServerConfigBuilder().defaults()
                .segmentationFilterList(setOf("general_blocked"), false)
                .eventSegmentationFilterMap(mapOf("test_event" to setOf("event_specific_blocked")), false)
                .eventQueueSize(1),
        )

        countly.events().recordEvent("test_event", TestUtils.map("general_blocked", "value1", "event_specific_blocked", "value2", "allowed_key", "value3"))

        // Both general and event-specific blocked keys should be removed
        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        validateEventInRQ(countly, "test_event", TestUtils.map("allowed_key", "value3"), 0, 1, 0, 1)
        countly.halt()
    }

    /** Tests filter behavior with special characters in event names. */
    @Test
    fun edgeCase_specialCharactersInEventName() = runCountlyTest {
        val countly = initWithSettings(
            ServerConfigBuilder().defaults().eventFilterList(setOf("event with spaces", "event-with-dashes", "event_with_underscores"), false),
        )

        // All should be blocked
        countly.events().recordEvent("event with spaces")
        assertEquals(0, store.getEventQueueSize())

        countly.events().recordEvent("event-with-dashes")
        assertEquals(0, store.getEventQueueSize())

        countly.events().recordEvent("event_with_underscores")
        assertEquals(0, store.getEventQueueSize())

        // This should pass
        countly.events().recordEvent("normal_event")
        assertEquals(1, store.getEventQueueSize())
        countly.halt()
    }

    /** Tests filter behavior with empty segmentation map. */
    @Test
    fun edgeCase_emptySegmentationMap() = runCountlyTest {
        val countly = initWithSettings(ServerConfigBuilder().defaults().segmentationFilterList(setOf("some_key"), false).eventQueueSize(1))

        // Record event with empty segmentation - should work fine
        countly.events().recordEvent("test_event", TestUtils.map())
        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        countly.halt()
    }

    /** Tests filter behavior with null segmentation. */
    @Test
    fun edgeCase_nullSegmentation() = runCountlyTest {
        val countly = initWithSettings(ServerConfigBuilder().defaults().segmentationFilterList(setOf("some_key"), false).eventQueueSize(1))

        // Record event with null segmentation - should work fine
        countly.events().recordEvent("test_event")
        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        countly.halt()
    }

    /** Tests that filter configuration update works during runtime. */
    @Test
    fun edgeCase_filterConfigurationRuntimeUpdate() = runCountlyTest {
        // Start with no filters
        var countly = initWithSettings(ServerConfigBuilder().defaults().eventFilterList(emptySet(), false))

        // Events should be allowed
        countly.events().recordEvent("test_event")
        assertEquals(1, store.getEventQueueSize())

        // Reinitialize with filter
        countly.halt()
        store.clear() // Clear storage for fresh start

        countly = initWithSettings(ServerConfigBuilder().defaults().eventFilterList(setOf("test_event"), false))

        // Now event should be blocked
        countly.events().recordEvent("test_event")
        assertEquals(0, store.getEventQueueSize()) // 0 because blocked

        // Different event should pass
        countly.events().recordEvent("other_event")
        assertEquals(1, store.getEventQueueSize())
        countly.halt()
    }

    /** Tests multiple events with different filter rules applied correctly. */
    @Test
    fun edgeCase_multipleEventsWithDifferentFilters() = runCountlyTest {
        val filterMap = mapOf("event1" to setOf("key_a"), "event2" to setOf("key_b"))
        val countly = initWithSettings(ServerConfigBuilder().defaults().eventSegmentationFilterMap(filterMap, false).eventQueueSize(1))

        // event1: key_a should be blocked, key_b allowed
        countly.events().recordEvent("event1", TestUtils.map("key_a", "value", "key_b", "value"))

        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        validateEventInRQ(countly, "event1", TestUtils.map("key_b", "value"), 0, 1, 0, 1)

        // event2: key_b should be blocked, key_a allowed
        countly.events().recordEvent("event2", TestUtils.map("key_a", "value", "key_b", "value"))

        assertEquals(2, TestUtils.getCurrentRQ(countly).size)
        validateEventInRQ(countly, "event2", TestUtils.map("key_a", "value"), 1, 2, 0, 1)
        countly.halt()
    }

    /** A filter the server stops sending is turned off, instead of filtering with the last list. */
    @Test
    fun removedFilter_isTurnedOff() = runCountlyTest {
        val config = config().enableManualSessionControl()
        answerSettings(ServerConfigBuilder().eventFilterList(setOf("blocked_event"), false).build())
        val countly = Countly().init(config)
        runCurrent()
        countly.events().recordEvent("blocked_event")
        assertEquals(0, store.getEventQueueSize())

        answerSettings(ServerConfigBuilder().tracking(true).build())
        fetchSettings(countly, config)
        countly.events().recordEvent("blocked_event")
        assertEquals(1, store.getEventQueueSize())
        countly.halt()
    }

    /**
     * Test a complete scenario where custom events are enabled first but disabled later. Views are not custom events
     * and are recorded either way.
     */
    @Test
    fun scenario_customEventTrackingDisabled() = runCountlyTest {
        val settings = ServerConfigBuilder().defaults()
        var countly = initWithSettings(settings)

        // Verify initial state
        assertTrue(countly.moduleConfiguration!!.getCustomEventTrackingEnabled())

        // Record some events to verify tracking
        countly.events().recordEvent("test_event")
        assertEquals(1, store.getEventQueueSize())

        // Record some views to verify view tracking is not blocked by custom event tracking
        countly.views().startAutoStoppedView("test_view")
        assertEquals(2, store.getEventQueueSize()) // 1 event + 1 auto stopped view start

        // Update configuration to disable custom event tracking; stopping ends the open view and keeps the stored
        // events for the next init
        countly.stop()
        assertEquals(3, store.getEventQueueSize()) // 1 event + the auto stopped view's start and end
        countly = initWithSettings(settings.customEventTracking(false))

        // Verify custom event tracking is disabled
        assertFalse(countly.moduleConfiguration!!.getCustomEventTrackingEnabled())

        // Try to record events - should be blocked
        countly.events().recordEvent("blocked_event")
        assertEquals(3, store.getEventQueueSize()) // no new events

        countly.views().startAutoStoppedView("test_view_1")
        assertEquals(4, store.getEventQueueSize())
        countly.halt()
    }

    /**
     * Test that view tracking is properly disabled when configured
     * View tracking is independent of custom event tracking
     */
    @Test
    fun scenario_viewTrackingDisabled() = runCountlyTest {
        // Initial setup with all features enabled
        val settings = ServerConfigBuilder().defaults()
        var countly = initWithSettings(settings)

        // Verify initial state
        assertTrue(countly.moduleConfiguration!!.getCustomEventTrackingEnabled())

        // Record some events to verify tracking
        countly.events().recordEvent("test_event")
        assertEquals(1, store.getEventQueueSize())

        // Record some views to verify view tracking is not blocked by custom event tracking
        countly.views().startAutoStoppedView("test_view")
        assertEquals(2, store.getEventQueueSize()) // 1 event + 1 auto stopped view start

        // Update configuration to disable view tracking; stopping ends the open view and keeps the stored events for
        // the next init
        countly.stop()
        assertEquals(3, store.getEventQueueSize()) // 1 event + the auto stopped view's start and end
        countly = initWithSettings(settings.viewTracking(false))

        // Verify view tracking is disabled
        assertFalse(countly.moduleConfiguration!!.getViewTrackingEnabled())

        // Try to record views - should be blocked
        countly.views().startAutoStoppedView("test_view_1")
        assertEquals(3, store.getEventQueueSize()) // no new views

        // Custom events are still recorded
        countly.events().recordEvent("test_event_1")
        assertEquals(4, store.getEventQueueSize())
        countly.halt()
    }

    /**
     * A view stopped while view tracking is off ends without an event, so once the server turns view tracking back on
     * no later stop ends it with the time in between.
     */
    @Test
    fun viewStoppedWhileViewTrackingIsOff_endsWithoutAnEvent() = runCountlyTest {
        val clock = TestClock(1_000_000_000L).also { it.install() }
        val countly = initWithSettings(ServerConfigBuilder().defaults())
        countly.views().startView("a")

        answerSettings(ServerConfigBuilder().defaults().viewTracking(false).build())
        fetchSettings(countly, countly.config!!)
        clock.advanceBy(20_000)
        countly.views().stopViewWithName("a")

        clock.advanceBy(3_600_000)
        answerSettings(ServerConfigBuilder().defaults().build())
        fetchSettings(countly, countly.config!!)
        countly.views().stopAllViews(null)

        val viewEvents = store.getEvents().filter { it.contains("[CLY]_view") }
        assertEquals(1, viewEvents.size, viewEvents.toString())
        assertTrue(viewEvents.single().contains("\"visit\":\"1\""), viewEvents.single())
        countly.halt()
    }

    /** With tracking disabled, the store takes no event in, and counts w505. */
    @Test
    fun scenario_trackingDisabled() = runCountlyTest {
        // Initial setup with all features enabled
        val settings = ServerConfigBuilder().defaults()
        var countly = initWithSettings(settings)

        // Verify initial state
        assertTrue(countly.moduleConfiguration!!.getTrackingEnabled())
        countly.events().recordEvent("test_event")
        assertEquals(1, store.getEventQueueSize())

        // Properly cleanup before reinitializing with different config
        countly.halt()
        store.clear()

        countly = initWithSettings(settings.tracking(false))
        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())
        countly.events().recordEvent("test_event")
        assertEquals(0, store.getEventQueueSize()) // assert that no event is added when tracking disabled
        assertEquals(1, TestUtils.logCode(countly, "w505"))
        countly.halt()
    }

    // ================ User profile ================

    /** Initialises an instance with sessions left to the test, with the server's [settings] in use. */
    private fun TestScope.initWithUserProfileSettings(settings: ServerConfigBuilder): Countly {
        answerSettings(settings.build())
        val countly = Countly().init(config().enableManualSessionControl())
        runCurrent()
        return countly
    }

    /**
     * Tests that an empty user property filter allows all properties.
     * When no filter rules are defined, all properties should pass through.
     */
    @Test
    fun userPropertyFilter_emptyFilter_allowsAllProperties() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyFilterList(emptySet(), false))

        // All properties should be allowed with empty filter
        countly.userProfile().setProperties(TestUtils.map("prop1", "value1", "prop2", "value2", "any_prop", "value3"))

        val custom = countly.moduleUserProfile!!.custom!!
        assertEquals(3, custom.size)
        assertTrue(custom.containsKey("prop1"))
        assertTrue(custom.containsKey("prop2"))
        assertTrue(custom.containsKey("any_prop"))

        countly.userProfile().save()
        ModuleUserProfileTests.validateUserProfileRequest(countly, 0, 1, TestUtils.map(), TestUtils.map("prop1", "value1", "prop2", "value2", "any_prop", "value3"))
        countly.halt()
    }

    /**
     * Tests that user property blacklist properly blocks filtered properties.
     * Properties in the blacklist should not be recorded.
     */
    @Test
    fun userPropertyFilter_blacklist_blocksFilteredProperties() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyFilterList(setOf("blocked_prop", "another_blocked"), false))

        // Set properties - blocked ones should be filtered
        countly.userProfile().setProperties(TestUtils.map("blocked_prop", "value1", "another_blocked", "value2", "allowed_prop", "value3"))

        // Only allowed_prop should be set in custom properties
        val custom = countly.moduleUserProfile!!.custom
        assertNotNull(custom)
        assertTrue(custom.containsKey("allowed_prop"))
        assertFalse(custom.containsKey("blocked_prop"))
        assertFalse(custom.containsKey("another_blocked"))

        // Save and verify request only contains allowed property
        countly.userProfile().save()
        ModuleUserProfileTests.validateUserProfileRequest(countly, 0, 1, TestUtils.map(), TestUtils.map("allowed_prop", "value3"))
        countly.halt()
    }

    /**
     * Tests that user property whitelist only allows specified properties.
     */
    @Test
    fun userPropertyFilter_whitelist_onlyAllowsSpecifiedProperties() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyFilterList(setOf("allowed_prop"), true))

        countly.userProfile().setProperties(TestUtils.map("allowed_prop", "value1", "not_allowed", "value2"))

        val custom = countly.moduleUserProfile!!.custom
        assertNotNull(custom)
        assertTrue(custom.containsKey("allowed_prop"))
        assertFalse(custom.containsKey("not_allowed"))

        // Save and verify request only contains allowed property
        countly.userProfile().save()
        ModuleUserProfileTests.validateUserProfileRequest(countly, 0, 1, TestUtils.map(), TestUtils.map("allowed_prop", "value1"))
        countly.halt()
    }

    /**
     * Tests that named user properties bypass filters.
     * Named properties like name, email, username should not be filtered.
     */
    @Test
    fun userPropertyFilter_namedPropertiesBypassFilter() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyFilterList(setOf("name", "email", "custom_blocked"), false))

        countly.userProfile().setProperties(TestUtils.map("name", "John Doe", "email", "john@example.com", "custom_blocked", "blocked_value"))

        // Named properties should be set despite being in blacklist
        assertEquals("John Doe", countly.moduleUserProfile!!.name)
        assertEquals("john@example.com", countly.moduleUserProfile!!.email)

        // Save and verify named properties are in request but custom_blocked is not
        countly.userProfile().save()
        ModuleUserProfileTests.validateUserProfileRequest(countly, 0, 1, TestUtils.map("name", "John Doe", "email", "john@example.com"), TestUtils.map())
        countly.halt()
    }

    /**
     * Tests that modifyCustomData respects user property filters.
     */
    @Test
    fun userPropertyFilter_modifyCustomData_respectsFilter() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyFilterList(setOf("blocked_prop"), false))

        // Try to increment a blocked property - should be ignored
        countly.userProfile().incrementBy("blocked_prop", 5)
        assertNull(countly.moduleUserProfile!!.customMods)

        // Increment an allowed property - should work
        countly.userProfile().incrementBy("allowed_prop", 5)
        val customMods = countly.moduleUserProfile!!.customMods
        assertNotNull(customMods)
        assertTrue(customMods.containsKey("allowed_prop"))

        // Save and verify request only contains allowed property with increment
        countly.userProfile().save()
        ModuleUserProfileTests.validateUserProfileRequest(countly, 0, 1, TestUtils.map(), TestUtils.map("allowed_prop", JSONObject().put("\$inc", 5)))
        countly.halt()
    }

    /**
     * Tests that user property cache limit enforcement removes oldest properties when exceeded.
     * When more custom properties are set than the limit, oldest ones should be removed.
     */
    @Test
    fun userPropertyCacheLimit_enforcesLimitOnSetProperties() = runCountlyTest {
        // Set a small cache limit
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyCacheLimit(3))

        assertEquals(3, countly.moduleConfiguration!!.getUserPropertyCacheLimit())

        // Set more properties than the limit
        countly.userProfile().setProperties(TestUtils.map("prop1", "value1", "prop2", "value2", "prop3", "value3", "prop4", "value4", "prop5", "value5"))

        // Only the 3 properties set last remain
        assertEquals(listOf("prop3", "prop4", "prop5"), countly.moduleUserProfile!!.custom!!.keys.toList())
        countly.halt()
    }

    /**
     * Tests that user property cache limit does not affect properties when under limit.
     */
    @Test
    fun userPropertyCacheLimit_allowsPropertiesUnderLimit() = runCountlyTest {
        // Set a cache limit higher than properties we'll add
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyCacheLimit(10))

        // Set fewer properties than the limit
        countly.userProfile().setProperties(TestUtils.map("prop1", "value1", "prop2", "value2", "prop3", "value3"))

        // All properties should remain
        val custom = countly.moduleUserProfile!!.custom!!
        assertEquals(3, custom.size)
        assertTrue(custom.containsKey("prop1"))
        assertTrue(custom.containsKey("prop2"))
        assertTrue(custom.containsKey("prop3"))
        countly.halt()
    }

    /**
     * Tests that named properties are not affected by user property cache limit.
     * Named properties (name, email, etc.) should be separate from custom properties limit.
     */
    @Test
    fun userPropertyCacheLimit_namedPropertiesNotAffected() = runCountlyTest {
        // Set a small cache limit for custom properties
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyCacheLimit(2))

        // Set named properties plus custom properties exceeding limit
        countly.userProfile().setProperties(
            TestUtils.map(
                "name", "John Doe",
                "email", "john@example.com",
                "username", "johndoe",
                "custom1", "value1",
                "custom2", "value2",
                "custom3", "value3",
            ),
        )

        // Named properties should be set regardless of limit
        assertEquals("John Doe", countly.moduleUserProfile!!.name)
        assertEquals("john@example.com", countly.moduleUserProfile!!.email)
        assertEquals("johndoe", countly.moduleUserProfile!!.username)

        // Custom properties should be limited to 2
        assertEquals(2, countly.moduleUserProfile!!.custom!!.size)
        countly.halt()
    }

    /**
     * Tests that cache limit enforcement works across multiple setProperties calls.
     */
    @Test
    fun userPropertyCacheLimit_enforcesAcrossMultipleCalls() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyCacheLimit(3))

        // First call - add 2 properties
        countly.userProfile().setProperties(TestUtils.map("prop1", "value1", "prop2", "value2"))

        assertEquals(2, countly.moduleUserProfile!!.custom!!.size)

        // Second call - add 2 more (total 4, but limit is 3)
        countly.userProfile().setProperties(TestUtils.map("prop3", "value3", "prop4", "value4"))

        // Should be limited to 3, the oldest is dropped
        assertEquals(listOf("prop2", "prop3", "prop4"), countly.moduleUserProfile!!.custom!!.keys.toList())
        countly.halt()
    }

    /**
     * Tests that cache limit of 1 only keeps one property.
     */
    @Test
    fun userPropertyCacheLimit_limitOfOne() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyCacheLimit(1))

        countly.userProfile().setProperties(TestUtils.map("prop1", "value1", "prop2", "value2", "prop3", "value3"))

        // Only 1 property should remain
        assertEquals(1, countly.moduleUserProfile!!.custom!!.size)
        countly.halt()
    }

    /**
     * Tests that cache limit of 0 is treated as invalid and the default limit (100) is used.
     * The SDK validation requires values > 0, so 0 is rejected.
     */
    @Test
    fun userPropertyCacheLimit_limitOfZero_usesDefault() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyCacheLimit(0))

        countly.userProfile().setProperties(TestUtils.map("prop1", "value1", "prop2", "value2"))

        // Limit of 0 is invalid (SDK requires > 0), so default (100) is used
        // Both properties should be stored
        assertEquals(2, countly.moduleUserProfile!!.custom!!.size)

        // Verify default limit is applied
        assertEquals(100, countly.moduleConfiguration!!.getUserPropertyCacheLimit())
        countly.halt()
    }

    /**
     * Tests that cache limit is enforced on modification operations (incrementBy).
     * When using incrementBy on multiple properties exceeding the limit, oldest should be removed.
     */
    @Test
    fun userPropertyCacheLimit_enforcesOnIncrementBy() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyCacheLimit(2))

        // Add multiple increment operations exceeding the limit
        countly.userProfile().incrementBy("counter1", 1)
        assertEquals(1, countly.moduleUserProfile!!.customMods!!.size)

        countly.userProfile().incrementBy("counter2", 2)
        assertEquals(2, countly.moduleUserProfile!!.customMods!!.size)

        countly.userProfile().incrementBy("counter3", 3)
        // Should be limited to 2
        assertEquals(2, countly.moduleUserProfile!!.customMods!!.size)

        countly.userProfile().incrementBy("counter4", 4)
        // Still limited to 2, the oldest are dropped
        assertEquals(listOf("counter3", "counter4"), countly.moduleUserProfile!!.customMods!!.keys.toList())
        countly.halt()
    }

    /**
     * Tests that cache limit is enforced on multiply operations.
     */
    @Test
    fun userPropertyCacheLimit_enforcesOnMultiply() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyCacheLimit(2))

        countly.userProfile().multiply("value1", 2)
        countly.userProfile().multiply("value2", 3)
        countly.userProfile().multiply("value3", 4)

        // Should be limited to 2
        assertEquals(2, countly.moduleUserProfile!!.customMods!!.size)
        countly.halt()
    }

    /**
     * Tests that cache limit is enforced on push operations.
     */
    @Test
    fun userPropertyCacheLimit_enforcesOnPush() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyCacheLimit(2))

        countly.userProfile().push("array1", "item1")
        countly.userProfile().push("array2", "item2")
        countly.userProfile().push("array3", "item3")

        // Should be limited to 2
        assertEquals(2, countly.moduleUserProfile!!.customMods!!.size)
        countly.halt()
    }

    /**
     * Tests that cache limit is enforced on mixed modification operations.
     */
    @Test
    fun userPropertyCacheLimit_enforcesOnMixedMods() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyCacheLimit(3))

        countly.userProfile().incrementBy("counter", 1)
        countly.userProfile().multiply("multiplier", 2)
        countly.userProfile().push("array", "item")
        countly.userProfile().saveMax("maxValue", 100)
        countly.userProfile().saveMin("minValue", 1)

        // Should be limited to 3
        assertEquals(3, countly.moduleUserProfile!!.customMods!!.size)
        countly.halt()
    }

    /**
     * Tests that updating the same property doesn't increase count.
     */
    @Test
    fun userPropertyCacheLimit_samePropertyUpdateDoesNotIncreaseCount() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyCacheLimit(2))

        // Increment same property multiple times
        countly.userProfile().incrementBy("counter", 1)
        assertEquals(1, countly.moduleUserProfile!!.customMods!!.size)

        countly.userProfile().incrementBy("counter", 2)
        assertEquals(1, countly.moduleUserProfile!!.customMods!!.size)

        countly.userProfile().incrementBy("counter", 3)
        assertEquals(1, countly.moduleUserProfile!!.customMods!!.size)

        // Add a different property
        countly.userProfile().incrementBy("otherCounter", 1)
        assertEquals(2, countly.moduleUserProfile!!.customMods!!.size)
        countly.halt()
    }

    /**
     * Tests that custom properties and customMods have separate limits.
     * Both should respect the same cache limit independently.
     */
    @Test
    fun userPropertyCacheLimit_separateLimitsForCustomAndMods() = runCountlyTest {
        val countly = initWithUserProfileSettings(ServerConfigBuilder().defaults().userPropertyCacheLimit(2))

        // Add properties via setProperties
        countly.userProfile().setProperties(TestUtils.map("prop1", "value1", "prop2", "value2", "prop3", "value3"))

        // Custom should be limited to 2
        assertEquals(2, countly.moduleUserProfile!!.custom!!.size)

        // Add modifications
        countly.userProfile().incrementBy("counter1", 1)
        countly.userProfile().incrementBy("counter2", 2)
        countly.userProfile().incrementBy("counter3", 3)

        // CustomMods should also be limited to 2
        assertEquals(2, countly.moduleUserProfile!!.customMods!!.size)

        // Both limits are independent
        assertEquals(2, countly.moduleUserProfile!!.custom!!.size)
        assertEquals(2, countly.moduleUserProfile!!.customMods!!.size)
        countly.halt()
    }

    // ================ Sessions ================

    /** The session requests of [countly], those the server received and then those still queued, in order. */
    private fun TestScope.sessionRequests(countly: Countly): List<Map<String, String>> =
        (server().received.map { it.params } + TestUtils.getCurrentRQ(countly))
            .filter { it.containsKey("begin_session") || it.containsKey("end_session") || it.containsKey("session_duration") }

    /** Initialises an instance with automatic session tracking, with the server's [settings] in use. */
    private fun TestScope.initWithAutomaticSessions(settings: ServerConfigBuilder): Countly {
        answerSettings(settings.build())
        val countly = Countly().init(config())
        runCurrent()
        return countly
    }

    // ================ Location ================

    /**
     * Test that location tracking is properly disabled when configured
     * Location updates are blocked when tracking is disabled
     * Location updates include city, country, GPS coordinates and IP
     */
    @Test
    fun scenario_locationTrackingDisabled() = runCountlyTest {
        // the server can not be reached, so the requests the settings change ticks the queue with stay in it
        server().fail("/i", IllegalStateException("the server can not be reached"))
        // Initial setup with all features enabled
        val settings = ServerConfigBuilder().defaults()
        var countly = initWithAutomaticSessions(settings)
        countly.dispatchScreenStarted(screen)
        // Verify initial state
        assertTrue(countly.moduleConfiguration!!.getLocationTrackingEnabled())
        settings.validateAgainst(countly)
        assertEquals(1, store.getRequests().size) // session request

        countly.location().setLocation("country", "city", "gps", "ip")
        assertEquals(2, store.getRequests().size) // location request
        assertTrue(TestUtils.getCurrentRQ(countly)[1].containsKey("location"))

        countly.dispatchScreenStopped(screen)
        // stopping keeps the stored requests for the next init
        countly.stop()

        countly = initWithAutomaticSessions(settings.locationTracking(false))
        countly.dispatchScreenStarted(screen)
        assertFalse(countly.moduleConfiguration!!.getLocationTrackingEnabled())
        settings.validateAgainst(countly)

        assertEquals(5, store.getRequests().size)

        countly.location().setLocation("country1", "city1", "gps1", "ip1")
        countly.location().disableLocation()
        countly.location().setLocation("country2", "city2", "gps2", "ip2")

        val requests = TestUtils.getCurrentRQ(countly)
        assertEquals(mapOf("location" to ""), requests[3].filterKeys { it in setOf("location", "city", "country_code", "ip") }) // this will be from server config
        assertEquals(mapOf("location" to ""), requests[5].filterKeys { it in setOf("location", "city", "country_code", "ip") }) // this is from disable location

        // first begin session + location request + first end session + location reset + second begin session + location reset
        assertEquals(6, requests.size)
        countly.halt()
    }

    // ================ Request queue ================

    /**
     * Test that request queue size limit is properly enforced
     * 1. Requests are added until the limit is reached
     * 2. When limit is reached, first item removed
     * 3. Different types of requests (sessions, attribution, location) are counted towards the limit
     */
    @Test
    fun requestQueueSize() = runCountlyTest {
        val countly = initWithSettings(ServerConfigBuilder().requestQueueSize(3))

        countly.sessions().beginSession()
        ModuleSessionsTests.validateSessionBeginRequest(countly, 0)

        countly.attribution().recordDirectAttribution("_special_test", "_special_test")
        assertEquals(2, store.getRequests().size)

        countly.location().setLocation("country", "city", "gps", "ip")
        assertEquals(3, store.getRequests().size)

        countly.requestQueue().addDirectRequest(mapOf("key" to "value"))

        val requests = TestUtils.getCurrentRQ(countly)
        assertEquals(3, requests.size)
        assertFalse(requests[0].containsKey("begin_session")) // the oldest request made room for the newest
        assertEquals("_special_test", requests[0]["attribution_data"])
        assertEquals("value", requests[2]["key"])
        countly.halt()
    }

    /**
     * Test that session tracking is properly disabled when configured
     * When session tracking is disabled, no new session requests should be generated
     */
    @Test
    fun scenario_sessionTrackingDisabled() = runCountlyTest {
        val clock = TestClock(1_000_000_000L).also { it.install() }
        // Initial setup with all features enabled
        val settings = ServerConfigBuilder().defaults()
        var countly = initWithAutomaticSessions(settings)
        countly.dispatchScreenStarted(screen)

        // Verify initial state
        assertTrue(countly.moduleConfiguration!!.getSessionTrackingEnabled())
        clock.advanceBy(1000)

        assertEquals(1, store.getRequests().size) // begin session request
        ModuleSessionsTests.validateSessionBeginRequest(countly, 0)

        countly.dispatchScreenStopped(screen)
        assertEquals(2, store.getRequests().size) //first begin + first end session

        // stopping keeps the stored requests for the next init
        countly.stop()
        countly = initWithAutomaticSessions(settings.sessionTracking(false))
        countly.dispatchScreenStarted(screen)
        clock.advanceBy(1000)
        assertFalse(countly.moduleConfiguration!!.getSessionTrackingEnabled())

        assertEquals(2, store.getRequests().size) // same request count because no session request generated
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /**
     * Test that session tracking is properly disabled when configured with manual session control
     * Manual session control allows explicit session management
     */
    @Test
    fun scenario_sessionTrackingDisabled_manualSessions() = runCountlyTest {
        val clock = TestClock(1_000_000_000L).also { it.install() }
        // Initial setup with all features enabled
        val settings = ServerConfigBuilder().defaults()
        var countly = initWithSettings(settings)
        countly.dispatchScreenStarted(screen)

        // Verify initial state
        assertTrue(countly.moduleConfiguration!!.getSessionTrackingEnabled())
        settings.validateAgainst(countly)
        assertEquals(0, store.getRequests().size) // no session request

        countly.sessions().beginSession()
        assertEquals(1, store.getRequests().size) // begin session request
        ModuleSessionsTests.validateSessionBeginRequest(countly, 0)

        clock.advanceBy(1000)
        countly.sessions().endSession()
        assertEquals(2, store.getRequests().size) // begin session request + end session request

        ModuleSessionsTests.validateSessionEndRequest(countly, 1, 1)

        countly.dispatchScreenStopped(screen)
        assertEquals(2, store.getRequests().size) // same request count

        countly.stop()
        countly = initWithSettings(settings.sessionTracking(false))
        countly.dispatchScreenStarted(screen)
        clock.advanceBy(1000)
        assertFalse(countly.moduleConfiguration!!.getSessionTrackingEnabled())
        settings.validateAgainst(countly)

        assertFalse(countly.moduleSessions!!.sessionIsRunning())
        countly.sessions().beginSession()
        assertFalse(countly.moduleSessions!!.sessionIsRunning())

        clock.advanceBy(1000)
        countly.sessions().updateSession()

        clock.advanceBy(1000)
        assertFalse(countly.moduleSessions!!.sessionIsRunning())
        countly.sessions().endSession()
        assertFalse(countly.moduleSessions!!.sessionIsRunning())

        assertEquals(2, store.getRequests().size) // same request count
        //nothing can be tracked, so the calls are not out of order either
        assertEquals(0, TestUtils.logCode(countly, "w760"))
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /**
     * Tests the precedence "Server SBS > Developer config" for sessions: the developer enables manual
     * session control, but the server sends ast=true. The SDK resolves to automatic session tracking -
     * the manual session API is ignored and the lifecycle starts a session.
     */
    @Test
    fun automaticSessionTracking_serverOverridesManualSessionControl() = runCountlyTest {
        val countly = initWithSettings(ServerConfigBuilder().defaults().automaticSessionTracking(true))

        // server precedence: automatic session tracking is active despite the local manual session control
        assertTrue(countly.moduleSessions!!.automaticSessionTrackingEnabled())

        // the manual session API is ignored while automatic tracking is active
        assertFalse(countly.moduleSessions!!.sessionIsRunning())
        countly.sessions().beginSession()
        assertFalse(countly.moduleSessions!!.sessionIsRunning())

        // the automatic lifecycle path starts a session
        countly.dispatchScreenStarted(screen)
        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /**
     * The server can turn on automatic session tracking while a session the app began runs: the app's next start
     * keeps that session instead of beginning a second one.
     */
    @Test
    fun automaticSessionTracking_turnedOnByTheServer_keepsTheRunningSession() = runCountlyTest {
        val clock = TestClock(1_000_000_000L).also { it.install() }
        answerSettings(ServerConfigBuilder().defaults().automaticSessionTracking(true).build())
        val countly = Countly().init(config().enableManualSessionControl())
        countly.sessions().beginSession()
        runCurrent()
        assertTrue(countly.moduleSessions!!.automaticSessionTrackingEnabled())

        //in the background the timer leaves the session alone, as it does every automatic session
        clock.advanceBy(60_000)
        countly.onTimer()
        countly.dispatchScreenStarted(screen)

        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        assertEquals("1", sessionRequests(countly).single()["begin_session"], sessionRequests(countly).toString())
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /**
     * The server can turn on automatic session tracking while the app is in the foreground without a session: no
     * session begins until the next start, so the timer, a device ID merge and the stop send no session request.
     */
    @Test
    fun automaticSessionTracking_turnedOnByTheServerInTheForeground_waitsForTheNextStart() = runCountlyTest {
        val clock = TestClock(1_000_000_000L).also { it.install() }
        answerSettings(ServerConfigBuilder().defaults().automaticSessionTracking(true).build())
        val countly = Countly().init(config().enableManualSessionControl())
        countly.dispatchScreenStarted(screen)
        runCurrent()
        assertTrue(countly.moduleSessions!!.automaticSessionTrackingEnabled())

        clock.advanceBy(60_000)
        countly.onTimer()
        countly.deviceId().changeWithMerge("newID")
        countly.dispatchScreenStopped(screen)
        runCurrent()
        assertEquals(emptyList(), sessionRequests(countly))

        countly.dispatchScreenStarted(screen)
        assertEquals("1", sessionRequests(countly).single()["begin_session"])
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /**
     * A device ID change without merge ends a session that began automatically, also once the server turned automatic
     * session tracking off: the session ends under the device ID it ran for, and the next stop ends none under the
     * next device ID.
     */
    @Test
    fun automaticSessionTracking_turnedOffByTheServer_deviceIdChangeWithoutMergeEndsTheSession() = runCountlyTest {
        val countly = initWithAutomaticSessions(ServerConfigBuilder().defaults())
        countly.dispatchScreenStarted(screen)
        answerSettings(ServerConfigBuilder().defaults().automaticSessionTracking(false).build())
        fetchSettings(countly, countly.config!!)
        assertTrue(countly.moduleSessions!!.sessionIsRunning())

        countly.deviceId().changeWithoutMerge("next_user")
        countly.dispatchScreenStopped(screen)
        runCurrent()

        val sessionEnds = sessionRequests(countly).filter { it.containsKey("end_session") }
        assertEquals(listOf<String?>(TestUtils.commonDeviceId), sessionEnds.map { it["device_id"] })
        countly.halt()
    }

    /**
     * Consent the settings stop requiring is gained as by a consent call: with the automatic triggers on, the remote
     * config values the init could not download without consent are downloaded.
     */
    @Test
    fun consentNoLongerRequiredByTheServer_downloadsTheRemoteConfig() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults().consentRequired(true).build())
        val countly = Countly().init(config().setRequiresConsent(true).enableRemoteConfigAutomaticTriggers())
        runCurrent()
        assertEquals(0, server().received.count { it.params["method"] == "rc" })

        answerSettings(ServerConfigBuilder().defaults().consentRequired(false).build())
        fetchSettings(countly, countly.config!!)

        assertEquals(1, server().received.count { it.params["method"] == "rc" })
        countly.halt()
    }

    /**
     * Removing the sessions consent while session tracking is off leaves the session unended; once tracking is back
     * the end still needs the consent, so nothing goes out without it.
     */
    @Test
    fun sessionsConsentRemovedWhileTrackingIsOff_noEndGoesOutWithoutConsent() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults().consentRequired(true).build())
        val countly = Countly().init(config().setRequiresConsent(true).setConsentEnabled(arrayOf("sessions")))
        runCurrent()
        countly.dispatchScreenStarted(screen)

        answerSettings(ServerConfigBuilder().defaults().consentRequired(true).sessionTracking(false).build())
        fetchSettings(countly, countly.config!!)
        countly.consent().removeConsent(arrayOf("sessions"))
        answerSettings(ServerConfigBuilder().defaults().consentRequired(true).build())
        fetchSettings(countly, countly.config!!)
        assertTrue(countly.moduleConfiguration!!.getSessionTrackingEnabled())

        countly.dispatchScreenStopped(screen)
        runCurrent()
        assertEquals(1, sessionRequests(countly).size, sessionRequests(countly).toString())
        assertEquals("1", sessionRequests(countly).single()["begin_session"])
        countly.halt()
    }

    /**
     * With session tracking turned off by the server while the app's session runs, the app's calls are ignored without
     * the w760 an out of order call counts, as nothing can be tracked.
     */
    @Test
    fun sessionTrackingDisabled_whileAManualSessionRuns_countsNoW760() = runCountlyTest {
        val countly = initWithSettings(ServerConfigBuilder().defaults())
        countly.sessions().beginSession()

        answerSettings(ServerConfigBuilder().defaults().sessionTracking(false).build())
        fetchSettings(countly, countly.config!!)
        countly.sessions().beginSession()

        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        assertEquals(0, TestUtils.logCode(countly, "w760"))
        countly.halt()
    }

    /**
     * Consent required by the server while a session runs takes the consent of every feature the user did not give it
     * to, as removing it does: the session ends, and the consent state goes to the server, as at an init requiring it.
     */
    @Test
    fun consentRequiredByTheServer_whileASessionRuns_endsTheSession() = runCountlyTest {
        val countly = initWithAutomaticSessions(ServerConfigBuilder().defaults())
        countly.dispatchScreenStarted(screen)

        answerSettings(ServerConfigBuilder().defaults().consentRequired(true).build())
        fetchSettings(countly, countly.config!!)

        assertFalse(countly.moduleSessions!!.sessionIsRunning())
        assertEquals(listOf(true, false), sessionRequests(countly).map { it.containsKey("begin_session") })
        assertEquals("1", sessionRequests(countly).last()["end_session"])
        val consentStates = (server().received.map { it.params } + TestUtils.getCurrentRQ(countly)).mapNotNull { it["consent"] }
        assertEquals(1, consentStates.size, consentStates.toString())
        assertEquals(ModuleConsent.validFeatureNames.toSet(), JSONObject(consentStates.single()).keys().asSequence().toSet())
        assertTrue(JSONObject(consentStates.single()).asMap().values.all { it == false })
        countly.halt()
    }

    /**
     * The consents the config gives hold once the server requires consent, though the settings the SDK started with
     * did not require it: the session goes on, and the consent state sent to the server holds them.
     */
    @Test
    fun consentRequiredByTheServer_keepsTheConsentsTheConfigGave() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults().consentRequired(true).build())
        val countly = Countly().init(config().setSDKBehaviorSettings(settings("""{"cr":false}""")).setRequiresConsent(true).giveAllConsents())
        countly.dispatchScreenStarted(screen)
        assertTrue(countly.moduleSessions!!.sessionIsRunning())

        runCurrent()

        assertTrue(countly.moduleConfiguration!!.currentVRequiresConsent)
        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        assertTrue(ModuleConsent.validFeatureNames.all { countly.consent().getConsent(it) })
        val consentStates = (server().received.map { it.params } + TestUtils.getCurrentRQ(countly)).mapNotNull { it["consent"] }
        assertEquals(1, consentStates.size, consentStates.toString())
        assertTrue(JSONObject(consentStates.single()).asMap().values.all { it == true }, consentStates.single())
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /**
     * What the user chose while consent was not required counts once the server requires it: consent removed then is
     * not given back by the config's consents, so the session ends and the consent state sent holds no feature.
     */
    @Test
    fun consentRequiredByTheServer_afterTheUserRemovedConsent_leavesItRemoved() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults().consentRequired(true).build())
        val countly = Countly().init(config().setSDKBehaviorSettings(settings("""{"cr":false}""")).setRequiresConsent(true).giveAllConsents())
        countly.dispatchScreenStarted(screen)
        countly.consent().removeConsentAll()
        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        assertTrue(ModuleConsent.validFeatureNames.all { countly.consent().getConsent(it) })

        runCurrent()

        assertTrue(countly.moduleConfiguration!!.currentVRequiresConsent)
        assertFalse(countly.moduleSessions!!.sessionIsRunning())
        assertEquals(emptyList(), ModuleConsent.validFeatureNames.filter { countly.consent().getConsent(it) })
        val consentStates = (server().received.map { it.params } + TestUtils.getCurrentRQ(countly)).mapNotNull { it["consent"] }
        assertEquals(1, consentStates.size, consentStates.toString())
        assertTrue(JSONObject(consentStates.single()).asMap().values.all { it == false }, consentStates.single())
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /** Consent the user gave while it was not required holds once the server requires it. */
    @Test
    fun consentRequiredByTheServer_afterTheUserGaveConsent_keepsIt() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults().consentRequired(true).build())
        val countly = Countly().init(config().setSDKBehaviorSettings(settings("""{"cr":false}""")).setRequiresConsent(true))
        val given = arrayOf(Countly.CountlyFeatureNames.sessions, Countly.CountlyFeatureNames.events)
        countly.consent().giveConsent(given)

        runCurrent()

        assertTrue(countly.moduleConfiguration!!.currentVRequiresConsent)
        assertEquals(given.toSet(), ModuleConsent.validFeatureNames.filter { countly.consent().getConsent(it) }.toSet())
        countly.halt()
    }

    /**
     * A device ID change without merge while consent was not required leaves the next user without the consents of
     * the one before, as it does while consent is required.
     */
    @Test
    fun consentRequiredByTheServer_afterADeviceIdChangeWithoutMerge_givesTheNextUserNoConsent() = runCountlyTest {
        val countly = Countly().init(config().setSDKBehaviorSettings(settings("""{"cr":false}""")).setRequiresConsent(true).giveAllConsents())
        runCurrent()
        countly.deviceId().changeWithoutMerge("the next user")
        runCurrent()

        answerSettings(ServerConfigBuilder().defaults().consentRequired(true).build())
        fetchSettings(countly, countly.config!!)

        assertTrue(countly.moduleConfiguration!!.currentVRequiresConsent)
        assertEquals(emptyList(), ModuleConsent.validFeatureNames.filter { countly.consent().getConsent(it) })
        countly.halt()
    }

    /**
     * Consent no longer required by the server gives every feature its consent, as giving it does: in the foreground,
     * the automatic session begins.
     */
    @Test
    fun consentNoLongerRequiredByTheServer_inTheForeground_beginsTheSession() = runCountlyTest {
        val countly = initWithAutomaticSessions(ServerConfigBuilder().defaults().consentRequired(true))
        countly.dispatchScreenStarted(screen)
        assertTrue(sessionRequests(countly).isEmpty())

        answerSettings(ServerConfigBuilder().defaults().build())
        fetchSettings(countly, countly.config!!)

        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        assertEquals("1", sessionRequests(countly).single()["begin_session"])
        countly.halt()
    }

    /** Session tracking turned off by the server while a session runs: no update or end goes out after it. */
    @Test
    fun sessionTrackingDisabled_whileASessionRuns_sendsNoMoreSessionRequests() = runCountlyTest {
        val clock = TestClock(1_000_000_000L).also { it.install() }
        val countly = initWithAutomaticSessions(ServerConfigBuilder().defaults())
        countly.dispatchScreenStarted(screen)

        answerSettings(ServerConfigBuilder().defaults().sessionTracking(false).build())
        fetchSettings(countly, countly.config!!)
        assertFalse(countly.moduleConfiguration!!.getSessionTrackingEnabled())
        clock.advanceBy(60_000)
        countly.onTimer()
        countly.dispatchScreenStopped(screen)
        runCurrent()

        assertEquals(1, sessionRequests(countly).size, sessionRequests(countly).toString())
        assertEquals("1", sessionRequests(countly).single()["begin_session"])
        countly.halt()
    }

    /**
     * A session ended while session tracking is off ends without a request; once the server turns tracking back on, the
     * next foreground begins a session anew, whose duration counts from that begin.
     */
    @Test
    fun sessionTrackingBackOn_afterASessionEndedWhileItWasOff_beginsANewSession() = runCountlyTest {
        val clock = TestClock(1_000_000_000L).also { it.install() }
        val countly = initWithAutomaticSessions(ServerConfigBuilder().defaults())
        countly.dispatchScreenStarted(screen)

        answerSettings(ServerConfigBuilder().defaults().sessionTracking(false).build())
        fetchSettings(countly, countly.config!!)
        countly.dispatchScreenStopped(screen)
        assertFalse(countly.moduleSessions!!.sessionIsRunning())

        clock.advanceBy(3_600_000)
        answerSettings(ServerConfigBuilder().defaults().build())
        fetchSettings(countly, countly.config!!)
        countly.dispatchScreenStarted(screen)
        clock.advanceBy(10_000)
        countly.dispatchScreenStopped(screen)
        runCurrent()

        val requests = sessionRequests(countly)
        assertEquals(listOf("1", "1", null), requests.map { it["begin_session"] }, requests.toString())
        assertEquals("1", requests.last()["end_session"])
        assertEquals("10", requests.last()["session_duration"])
        countly.halt()
    }

    /**
     * Tests that the server can disable automatic session tracking the developer relied on:
     * with ast=false the lifecycle does not start a session.
     */
    @Test
    fun automaticSessionTracking_serverDisablesAutomaticSessions() = runCountlyTest {
        val countly = initWithAutomaticSessions(ServerConfigBuilder().defaults().automaticSessionTracking(false))

        assertFalse(countly.moduleSessions!!.automaticSessionTrackingEnabled())

        countly.dispatchScreenStarted(screen)

        // server disabled automatic session tracking -> the lifecycle does not begin a session
        assertFalse(countly.moduleSessions!!.sessionIsRunning())
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /**
     * A session the SDK began automatically ends when the app leaves the foreground, also once the server has turned
     * automatic session tracking off meanwhile, so that once it is back on the next foreground begins a session anew.
     */
    @Test
    fun automaticSessionTrackingTurnedOff_whileAnAutomaticSessionRuns_endsItWhenTheAppLeaves() = runCountlyTest {
        val clock = TestClock(1_000_000_000L).also { it.install() }
        val countly = initWithAutomaticSessions(ServerConfigBuilder().defaults())
        countly.dispatchScreenStarted(screen)

        answerSettings(ServerConfigBuilder().defaults().automaticSessionTracking(false).build())
        fetchSettings(countly, countly.config!!)
        clock.advanceBy(20_000)
        countly.dispatchScreenStopped(screen)
        assertFalse(countly.moduleSessions!!.sessionIsRunning())

        clock.advanceBy(3_600_000)
        answerSettings(ServerConfigBuilder().defaults().build())
        fetchSettings(countly, countly.config!!)
        countly.dispatchScreenStarted(screen)
        clock.advanceBy(10_000)
        countly.dispatchScreenStopped(screen)
        runCurrent()

        val requests = sessionRequests(countly)
        assertEquals(listOf("1", null, "1", null), requests.map { it["begin_session"] }, requests.toString())
        assertEquals(listOf("20", "10"), requests.filter { it.containsKey("end_session") }.map { it["session_duration"] })
        countly.halt()
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
    }
}

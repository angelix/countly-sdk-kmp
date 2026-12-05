// Tests for the SDK behavior settings the SDK applies without asking the server: the defaults, the settings given
// through CountlyConfig.setSDKBehaviorSettings, the settings stored by an earlier run, their validation, and the
// listing filters. Ported from the Countly Android SDK's ModuleConfigurationTests, with settings given at init or
// stored where upstream answered its settings request; the server cases come with the settings request.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleConfigurationTests {
    private val storage = InMemoryKeyValueStorage()
    private val store = CountlyStore(storage, ModuleLog())

    /** A config on this test's storage, so settings stored by one init are read by the next. */
    private fun TestScope.config(): CountlyConfig = TestUtils.createBaseConfig(testScheduler).also { it.storageOverride = storage }

    /** Settings with the version and timestamp around the inner [inner] object. */
    private fun settings(inner: String): String = """{"v":1,"t":2,"c":$inner}"""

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
}

// Tests for CountlyConfig: the value each setter stores, the defaults of a fresh config, the
// constructor that takes the app key and server URL, and the experimental settings.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CountlyConfigTests {
    @Test
    fun constructor() {
        val config = CountlyConfig("Som345345", "fsdf7349374")

        assertEquals("Som345345", config.appKey)
        assertEquals("fsdf7349374", config.serverURL)

        assertDefaultValues(config, includeConstructorValues = false)
    }

    @Test
    fun settingAllValues() {
        val s = arrayOf("4234234234ff", "sssa2323", "sds", "sdfsdf232", "aa22", "xvcx", "hghn", "0gifg", "kfkfdd")
        val config = CountlyConfig()
        val cs = CountlyStore(InMemoryKeyValueStorage(), ModuleLog())
        val hv = mapOf("11" to "22", "1331" to "2332")
        val fn = arrayOf("ds dsd", "434f", "ngfhg")
        val appCrawlerNames = arrayOf("Some", "Crazy", "name")
        val metricOverride = mapOf<String, String?>("SomeKey" to "123", "_Carrier" to "BoneyK")
        val userProperties = mapOf<String, Any?>("ss" to "fdf", "s22s" to 2323, "s44s" to 33_434.33, "dds44s" to true)
        val metricProvider = TestMetricProvider()
        val logCallback = ModuleLog.LogCallback { _, _ -> }
        val vs = mapOf<String, Any?>("ss" to "fdf", "s22s" to 2323)
        val rcc2 = RCDownloadCallback { _, _, _, _ -> }
        val publicKeyPins = arrayOf(TestCertificates.SERVER)
        val certificatePins = arrayOf(TestCertificates.ROOT)

        assertDefaultValues(config, includeConstructorValues = true)

        val returned = config
            .setServerURL(s[0])
            .setAppKey(s[1])
            .setCountlyStore(cs)
            .setDeviceId(s[2])
            .enableTemporaryDeviceIdMode()
            .enableClearStoredDeviceId()
            .setLoggingEnabled(true)
            .disableSDKLoggingInProduction()
            .setLogListener(logCallback)
            .setMaxRequestQueueSize(1336)
            .disableGradualRequestCleaner()
            .setEventQueueSizeToSend(1337)
            .setUpdateSessionTimerDelay(137)
            .enableManualSessionControl()
            .enableManualSessionControlHybridMode()
            .setDisableUpdateSessionRequests(true)
            .setRequiresConsent(true)
            .setConsentEnabled(fn)
            .giveAllConsents()
            .disableStoringDefaultPushConsent()
            .setHttpPostForced(true)
            .setParameterTamperingProtectionSalt(s[6])
            .addCustomNetworkRequestHeaders(hv)
            .setShouldIgnoreAppCrawlers(true)
            .setAppCrawlerNames(appCrawlerNames)
            .setRequestDropAgeHours(12)
            .setRequestTimeoutDuration(45)
            .setUseSerialExecutor(true)
            .disableBackoffMechanism()
            .enableRequestCompression()
            .enableExplicitStorageMode()
            .disableHealthCheck()
            .setSDKBehaviorSettings(s[7])
            .disableSDKBehaviorSettingsUpdates()
            .setMetricProvider(metricProvider)
            .setMetricOverride(metricOverride)
            .setDisableLocation()
            .setLocation("CC", "city", "loc", "ip")
            .setDirectAttribution("countly", "{\"cid\":\"abc\"}")
            .setIndirectAttribution(mapOf(AttributionIndirectKey.AdvertisingID to "id"))
            .setUserProperties(userProperties)
            .enableAutomaticViewTracking()
            .enableAutomaticViewShortNames()
            .setGlobalViewSegmentation(vs)
            .setTrackOrientationChanges(false)
            .enablePublicKeyPinning(publicKeyPins)
            .enableCertificatePinning(certificatePins)
            .disableViewRestartForManualRecording()
            .enableRemoteConfigAutomaticTriggers()
            .enrollABOnRCDownload()
            .enableRemoteConfigValueCaching()
            .RemoteConfigRegisterGlobalCallback(rcc2)
        config.apm.enableAppStartTimeTracking()
        config.apm.setAppStartTimestampOverride(123L)
        config.apm.enableManualAppLoadedTrigger()
        config.apm.enableForegroundBackgroundTracking()

        assertSame(config, returned)
        assertEquals(s[0], config.serverURL)
        assertEquals(s[1], config.appKey)
        assertSame(cs, config.countlyStore)
        assertEquals(s[2], config.deviceID)
        assertTrue(config.temporaryDeviceIdEnabled)
        assertTrue(config.clearStoredDeviceId)
        assertTrue(config.loggingEnabled)
        assertTrue(config.disableSDKLoggingInProduction)
        assertSame(logCallback, config.providedLogCallback)
        assertEquals(1336, config.maxRequestQueueSize)
        assertTrue(config.disableGradualRequestCleaner)
        assertEquals(1337, config.eventQueueSizeThreshold)
        assertEquals(137, config.sessionUpdateTimerDelay)
        assertTrue(config.manualSessionControlEnabled)
        assertTrue(config.manualSessionControlHybridModeEnabled)
        assertTrue(config.disableUpdateSessionRequests)
        assertTrue(config.shouldRequireConsent)
        assertContentEquals(fn, config.enabledFeatureNames)
        assertTrue(config.enableAllConsents)
        assertTrue(config.disableStoringDefaultPushConsent)
        assertTrue(config.httpPostForced)
        assertEquals(s[6], config.tamperingProtectionSalt)
        assertEquals(hv, config.customNetworkRequestHeaders)
        assertTrue(config.shouldIgnoreAppCrawlers)
        assertContentEquals(appCrawlerNames, config.appCrawlerNames)
        assertEquals(12, config.dropAgeHours)
        assertEquals(45, config.requestTimeoutDuration)
        assertTrue(config.useSerialExecutor)
        assertFalse(config.backOffMechanismEnabled)
        assertTrue(config.requestCompressionEnabled)
        assertTrue(config.explicitStorageModeEnabled)
        assertFalse(config.healthCheckEnabled)
        assertEquals(s[7], config.sdkBehaviorSettings)
        assertTrue(config.sdkBehaviorSettingsRequestsDisabled)
        assertSame(metricProvider, config.metricProviderOverride)
        assertEquals(metricOverride, config.metricOverride)
        assertTrue(config.disableLocation)
        assertEquals("CC", config.locationCountyCode)
        assertEquals("city", config.locationCity)
        assertEquals("loc", config.locationLocation)
        assertEquals("ip", config.locationIpAddress)
        assertEquals("countly", config.daCampaignType)
        assertEquals("{\"cid\":\"abc\"}", config.daCampaignData)
        assertEquals(mapOf<String, String?>("adid" to "id"), config.iaAttributionValues)
        assertEquals(userProperties, config.providedUserProperties)
        assertTrue(config.enableAutomaticViewTracking)
        assertTrue(config.autoTrackingUseShortName)
        assertEquals(vs, config.globalViewSegmentation)
        assertFalse(config.trackOrientationChange)
        assertTrue(publicKeyPins.contentEquals(config.publicKeyPinningCertificates))
        assertTrue(certificatePins.contentEquals(config.certificatePinningCertificates))
        assertTrue(config.disableViewRestartForManualRecording)
        assertTrue(config.enableRemoteConfigAutomaticDownloadTriggers)
        assertTrue(config.enableAutoEnrollFlag)
        assertTrue(config.enableRemoteConfigValueCaching)
        assertEquals(listOf(rcc2), config.remoteConfigGlobalCallbackList)
        assertTrue(config.apm.trackAppStartTime)
        assertEquals(123L, config.apm.appStartTimestampOverride)
        assertTrue(config.apm.appLoadedManualTrigger)
        assertTrue(config.apm.trackForegroundBackground)
    }

    @Test
    fun defaultValues() {
        val config = CountlyConfig()

        assertDefaultValues(config, includeConstructorValues = true)
    }

    /** Null clears what a nullable setter stored, as upstream's setters allow. */
    @Test
    fun settingNull_clearsTheValue() {
        val config = CountlyConfig()
            .setDeviceId("id")
            .setLogListener { _, _ -> }
            .setConsentEnabled(arrayOf("sessions"))
            .setParameterTamperingProtectionSalt("salt")
            .addCustomNetworkRequestHeaders(mapOf("k" to "v"))
            .setAppCrawlerNames(arrayOf("bot"))
            .setSDKBehaviorSettings("{}")
            .setMetricProvider(TestMetricProvider())
            .setMetricOverride(mapOf("k" to "v"))
            .setLocation("CC", "city", "loc", "ip")
            .setUserProperties(mapOf("k" to "v"))
            .enablePublicKeyPinning(arrayOf(TestCertificates.SERVER))
            .enableCertificatePinning(arrayOf(TestCertificates.SERVER))

        config
            .setDeviceId(null)
            .setLogListener(null)
            .setConsentEnabled(null)
            .setParameterTamperingProtectionSalt(null)
            .addCustomNetworkRequestHeaders(null)
            .setAppCrawlerNames(null)
            .setSDKBehaviorSettings(null)
            .setMetricProvider(null)
            .setMetricOverride(null)
            .setLocation(null, null, null, null)
            .setUserProperties(null)
            .enablePublicKeyPinning(null)
            .enableCertificatePinning(null)

        assertDefaultValues(config, includeConstructorValues = true)
    }

    /** The config keeps its own copy of the headers, so changing the given map afterwards changes nothing. */
    @Test
    fun customHeaders_areCopied() {
        val headers = mutableMapOf("Authorization" to "first")
        val config = CountlyConfig().addCustomNetworkRequestHeaders(headers)

        headers["Authorization"] = "second"
        headers["Extra"] = "value"

        assertEquals(mapOf("Authorization" to "first"), config.customNetworkRequestHeaders)
    }

    /** A timeout below one second becomes one second. */
    @Test
    fun requestTimeoutDuration_belowOneSecond_isOneSecond() {
        assertEquals(15, CountlyConfig().setRequestTimeoutDuration(15).requestTimeoutDuration)
        assertEquals(1, CountlyConfig().setRequestTimeoutDuration(1).requestTimeoutDuration)
        assertEquals(1, CountlyConfig().setRequestTimeoutDuration(0).requestTimeoutDuration)
        assertEquals(1, CountlyConfig().setRequestTimeoutDuration(-5).requestTimeoutDuration)
    }

    /**
     * A timeout whose milliseconds do not fit an Int is the longest that does: init succeeds, and the requests wait for
     * their answer that long.
     */
    @Test
    fun requestTimeoutDuration_beyondTheLongestInMilliseconds_isTheLongest() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).setRequestTimeoutDuration(Int.MAX_VALUE))

        assertEquals(Int.MAX_VALUE, countly.moduleConfiguration!!.getRequestTimeoutDurationMillis())
        countly.halt()
    }

    /** The SDK shows no WebView UI, so the recommended settings come down to no console logging in production. */
    @Test
    fun recommendedSecuritySettings_keepConsoleLoggingOffInProduction() {
        val config = CountlyConfig()

        assertSame(config, config.enableRecommendedSecuritySettings())
        assertTrue(config.disableSDKLoggingInProduction)
        assertFalse(config.loggingEnabled)
    }

    @Test
    fun sdkInternalLimits_areTheConfigsOwn() {
        val config = CountlyConfig()
        config.sdkInternalLimits.setMaxKeyLength(12)

        assertEquals(12, config.sdkInternalLimits.maxKeyLength)
        assertNull(CountlyConfig().sdkInternalLimits.maxKeyLength)
    }

    /**
     * "ConfigExperimental"
     * Assert that interface not null and default values are set
     * and using functions will change the values.
     * And using them again will not change the values again.
     */
    @Test
    fun config_testExperimentalInterface() {
        val config = CountlyConfig()
        assertNotNull(config.experimental)

        assertFalse(config.experimental.viewNameRecordingEnabled)
        assertFalse(config.experimental.visibilityTrackingEnabled)

        assertSame(config.experimental, config.experimental.enablePreviousNameRecording())
        assertTrue(config.experimental.viewNameRecordingEnabled)

        assertSame(config.experimental, config.experimental.enableVisibilityTracking())
        assertTrue(config.experimental.visibilityTrackingEnabled)

        config.experimental.enablePreviousNameRecording()
        assertTrue(config.experimental.viewNameRecordingEnabled)

        config.experimental.enableVisibilityTracking()
        assertTrue(config.experimental.visibilityTrackingEnabled)
    }

    private fun assertDefaultValues(config: CountlyConfig, includeConstructorValues: Boolean) {
        if (includeConstructorValues) {
            assertNull(config.serverURL)
            assertNull(config.appKey)
        }

        assertNull(config.countlyStore)
        assertNull(config.deviceID)
        assertFalse(config.temporaryDeviceIdEnabled)
        assertFalse(config.clearStoredDeviceId)
        assertFalse(config.loggingEnabled)
        assertFalse(config.disableSDKLoggingInProduction)
        assertNull(config.providedLogCallback)
        assertEquals(1000, config.maxRequestQueueSize)
        assertFalse(config.disableGradualRequestCleaner)
        assertNull(config.eventQueueSizeThreshold)
        assertNull(config.sessionUpdateTimerDelay)
        assertEquals(manualSessionsByDefault, config.manualSessionControlEnabled)
        assertFalse(config.manualSessionControlHybridModeEnabled)
        assertFalse(config.disableUpdateSessionRequests)
        assertFalse(config.shouldRequireConsent)
        assertNull(config.enabledFeatureNames)
        assertFalse(config.enableAllConsents)
        assertFalse(config.disableStoringDefaultPushConsent)
        assertFalse(config.httpPostForced)
        assertNull(config.tamperingProtectionSalt)
        assertNull(config.customNetworkRequestHeaders)
        assertFalse(config.shouldIgnoreAppCrawlers)
        assertNull(config.appCrawlerNames)
        assertEquals(0, config.dropAgeHours)
        assertEquals(30, config.requestTimeoutDuration)
        assertFalse(config.useSerialExecutor)
        assertTrue(config.backOffMechanismEnabled)
        assertFalse(config.requestCompressionEnabled)
        assertFalse(config.explicitStorageModeEnabled)
        assertTrue(config.healthCheckEnabled)
        assertNull(config.sdkBehaviorSettings)
        assertFalse(config.sdkBehaviorSettingsRequestsDisabled)
        assertNull(config.metricProviderOverride)
        assertNull(config.metricOverride)
        assertFalse(config.disableLocation)
        assertNull(config.locationCountyCode)
        assertNull(config.locationCity)
        assertNull(config.locationLocation)
        assertNull(config.locationIpAddress)
        assertNull(config.daCampaignType)
        assertNull(config.daCampaignData)
        assertNull(config.iaAttributionValues)
        assertNull(config.providedUserProperties)
        assertFalse(config.enableAutomaticViewTracking)
        assertFalse(config.autoTrackingUseShortName)
        assertNull(config.globalViewSegmentation)
        assertNull(config.automaticViewTrackingExceptions)
        assertTrue(config.trackOrientationChange)
        assertNull(config.publicKeyPinningCertificates)
        assertNull(config.certificatePinningCertificates)
        assertFalse(config.disableViewRestartForManualRecording)
        assertFalse(config.enableRemoteConfigAutomaticDownloadTriggers)
        assertFalse(config.enableAutoEnrollFlag)
        assertFalse(config.enableRemoteConfigValueCaching)
        assertTrue(config.remoteConfigGlobalCallbackList.isEmpty())
        assertFalse(config.apm.trackAppStartTime)
        assertNull(config.apm.appStartTimestampOverride)
        assertFalse(config.apm.appLoadedManualTrigger)
        assertFalse(config.apm.trackForegroundBackground)
        assertNull(config.safeViewIDGenerator)
        assertNull(config.orientationOverride)
        assertNull(config.storageProvider)
        assertNull(config.eventQueueProvider)
        assertNull(config.safeEventIDGenerator)
        assertNull(config.healthTracker)
        assertNull(config.deviceInfo)
        assertNull(config.pcc)
        assertNull(config.storageOverride)
        assertNull(config.httpEngineOverride)
        assertNull(config.backgroundDispatcher)
        assertNull(config.consentProvider)
        assertNull(config.eventProvider)
        assertNull(config.deviceIdProvider)
        assertNull(config.baseInfoProvider)
        assertNull(config.viewIdProvider)
        assertNull(config.configProvider)
        assertNull(config.immediateRequestGenerator)
        assertNull(config.requestQueueProvider)
    }
}

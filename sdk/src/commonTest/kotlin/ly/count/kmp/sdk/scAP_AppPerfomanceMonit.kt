// Scenario tests for performance monitoring: what the automatic app start, the manual app loaded trigger, the app
// start override and the foreground and background tracking send through a fixed flow of screens. Ported from the
// Countly Android SDK's scAP_AppPerfomanceMonit, whose AP_202 to AP_206 are empty: here they check what their names
// say. The screens start and stop through the instance's own lifecycle entry points, and a test clock that starts at
// the real time, after the process started, gives exact times.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock

class scAP_AppPerfomanceMonit {
    private val clock = TestClock(Clock.System.now().toEpochMilliseconds())
    private val act = AppScreen("ly.count.kmp.sdk.Activity2", "Activity2")
    private val act2 = AppScreen("ly.count.kmp.sdk.Activity3", "Activity3")

    @AfterTest
    fun restoreTime() {
        restoreSystemTime()
    }

    /** A config that requires consent and gives the APM and location consents, with the test clock in use. */
    private fun TestScope.createAPMConfig(): CountlyConfig {
        clock.install()
        val config = TestUtils.createBaseConfig(testScheduler)
        config.setRequiresConsent(true)
        config.setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.apm, Countly.CountlyFeatureNames.location))
        return config
    }

    /** The APM data of every APM request [countly]'s queue holds, in order. */
    private fun apmRequests(countly: Countly): List<JSONObject> =
        TestUtils.getCurrentRQ(countly, "&apm=").map { JSONObject(it.getValue("apm")) }

    /** Checks that [apm] is a device trace named [name] from [start] to [end]. */
    private fun validateDeviceTrace(apm: JSONObject, name: String, start: Long, end: Long) {
        assertEquals("device", apm.getString("type"))
        assertEquals(name, apm.getString("name"))
        assertEquals(end - start, apm.getJSONObject("apm_metrics").getLong("duration"))
        assertEquals(start, apm.getLong("stz"))
        assertEquals(end, apm.getLong("etz"))
    }

    /**
     * Checks that [apm] is the time named [name] the app spent in the foreground or the background, lasting
     * [duration] and ending at [end]. A timestamp is unique among the SDK's latest ones, so with the clock standing
     * still it may be a few milliseconds past [end].
     */
    private fun validateScreenTime(apm: JSONObject, name: String, duration: Long, end: Long) {
        val sentEnd = apm.getLong("etz")
        assertTrue(sentEnd in end until end + 20, "end timestamp [$sentEnd] for a clock at [$end]")
        validateDeviceTrace(apm, name, sentEnd - duration, sentEnd)
    }

    @Test
    fun AP_200_notEnabledNothingWorking() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.setAppStartTimestampOverride(10_000L)

        val countly = Countly().init(config)

        //enter foreground
        countly.apm().setAppIsLoaded()
        countly.dispatchScreenStarted(act)

        //go to background and back
        countly.dispatchScreenStopped(act)
        countly.dispatchScreenStarted(act2)

        //there is only the consent request
        val req = TestUtils.getCurrentRQ(countly)
        assertEquals(1, req.size)
        assertTrue(req[0].getValue("consent").isNotEmpty())
        countly.halt()
    }

    @Test
    fun AP_201A_automaticAppStart() = runCountlyTest {
        AP_201_automaticAppStart_base(false)
    }

    @Test
    fun AP_201B_automaticAppStart() = runCountlyTest {
        AP_201_automaticAppStart_base(true)
    }

    private fun TestScope.AP_201_automaticAppStart_base(sdkInitsBeforeFirstScreen: Boolean) {
        val config = createAPMConfig()
        config.apm.setAppStartTimestampOverride(10000L)
        config.apm.enableAppStartTimeTracking()

        val countly = Countly()
        if (!sdkInitsBeforeFirstScreen) {
            //a screen of the app is already started when the SDK initialises
            countly.seedActivityCount(1)
        }
        countly.init(config)

        if (sdkInitsBeforeFirstScreen) {
            //enter foreground
            val req = TestUtils.getCurrentRQ(countly)
            assertEquals(1, req.size)
            assertTrue(req[0].getValue("consent").isNotEmpty())
            countly.dispatchScreenStarted(act)
        }

        //the consent request and the app start
        val req = TestUtils.getCurrentRQ(countly)
        assertEquals(2, req.size)
        assertTrue(req[0].getValue("consent").isNotEmpty())
        val apmContent = req[1].getValue("apm")
        assertTrue(apmContent.startsWith("{\"type\":\"device\",\"name\":\"app_start\", \"apm_metrics\":{\"duration\": "), apmContent)
        assertTrue(apmContent.contains("}, \"stz\": 10000, \"etz\":"), apmContent)
        validateDeviceTrace(JSONObject(apmContent), "app_start", 10000L, clock.nowMs)

        //go to background and back
        countly.dispatchScreenStopped(act)
        countly.dispatchScreenStarted(act2)

        countly.apm().setAppIsLoaded()
        countly.apm().setAppIsLoaded()

        assertEquals(2, TestUtils.getCurrentRQ(countly).size)
        countly.halt()
    }

    /**
     * An init after the process's app start was recorded, as one after a halt, records no automatic app start: it
     * would measure from the start to the init's own first screen.
     */
    @Test
    fun automaticAppStart_initAfterTheProcessRecordedIt_recordsNone() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.setAppStartTimestampOverride(10000L)
        config.apm.enableAppStartTimeTracking()
        val first = Countly().init(config)
        first.dispatchScreenStarted(act)
        assertEquals(1, apmRequests(first).size)
        first.halt()

        val laterConfig = createAPMConfig()
        laterConfig.apm.setAppStartTimestampOverride(10000L)
        laterConfig.apm.enableAppStartTimeTracking()
        laterConfig.appStartRecord = config.appStartRecord
        val later = Countly().init(laterConfig)
        later.dispatchScreenStarted(act2)

        assertEquals(emptyList(), apmRequests(later))
        later.halt()
    }

    /**
     * Nor does the app's manual trigger record one at such an init: it would measure from the start to that later
     * call.
     */
    @Test
    fun manualAppStart_initAfterTheProcessRecordedIt_recordsNone() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.setAppStartTimestampOverride(10000L)
        config.apm.enableAppStartTimeTracking().enableManualAppLoadedTrigger()
        val first = Countly().init(config)
        first.apm().setAppIsLoaded()
        assertEquals(1, apmRequests(first).size)
        first.halt()

        val laterConfig = createAPMConfig()
        laterConfig.apm.setAppStartTimestampOverride(10000L)
        laterConfig.apm.enableAppStartTimeTracking().enableManualAppLoadedTrigger()
        laterConfig.appStartRecord = config.appStartRecord
        val later = Countly().init(laterConfig)
        later.apm().setAppIsLoaded()

        assertEquals(emptyList(), apmRequests(later))
        later.halt()
    }

    /** A launch not measured from its process start, as a prewarmed launch on iOS, records no app start. */
    @Test
    fun automaticAppStart_launchNotMeasuredFromTheProcessStart_recordsNone() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.enableAppStartTimeTracking()
        val countly = Countly().init(config)
        countly.moduleAPM!!.launchMeasured = { false }

        countly.dispatchScreenStarted(act)

        assertEquals(emptyList(), apmRequests(countly))
        assertTrue(config.appStartRecord.isRecorded().not())
        countly.halt()
    }

    /** An app start the app gives the start of is recorded however the launch began. */
    @Test
    fun automaticAppStart_givenStart_isRecordedForALaunchNotMeasuredFromTheProcessStart() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.setAppStartTimestampOverride(10000L)
        config.apm.enableAppStartTimeTracking()
        val countly = Countly().init(config)
        countly.moduleAPM!!.launchMeasured = { false }

        countly.dispatchScreenStarted(act)

        validateDeviceTrace(apmRequests(countly).single(), "app_start", 10000L, clock.nowMs)
        countly.halt()
    }

    /** Instances initialised before the process's app start was recorded each record it. */
    @Test
    fun automaticAppStart_instancesInitialisedBeforeItWasRecorded_eachRecordIt() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.setAppStartTimestampOverride(10000L)
        config.apm.enableAppStartTimeTracking()
        val otherConfig = createAPMConfig()
        otherConfig.apm.setAppStartTimestampOverride(10000L)
        otherConfig.apm.enableAppStartTimeTracking()
        otherConfig.appStartRecord = config.appStartRecord
        val first = Countly().init(config)
        val other = Countly().init(otherConfig)

        first.dispatchScreenStarted(act)
        other.dispatchScreenStarted(act)

        assertEquals(1, apmRequests(first).size)
        assertEquals(1, apmRequests(other).size)
        first.halt()
        other.halt()
    }

    /**
     * A first screen more than a minute after the process started, as in a process the system started in the
     * background for a push or a job and the user opened later, records no automatic app start.
     */
    @Test
    fun automaticAppStart_firstScreenOverAMinuteAfterTheProcessStart_recordsNone() = runCountlyTest {
        val processStart = processStartTimestampMs() ?: Countly.applicationStart
        clock.nowMs = processStart + 60_001
        val config = createAPMConfig()
        config.apm.enableAppStartTimeTracking()
        val countly = Countly().init(config)

        countly.dispatchScreenStarted(act)

        assertEquals(emptyList(), apmRequests(countly))
        assertTrue(config.appStartRecord.isRecorded().not())
        countly.halt()
    }

    /** A first screen up to a minute after the process started records the app start from the process start. */
    @Test
    fun automaticAppStart_firstScreenWithinAMinuteOfTheProcessStart_isRecorded() = runCountlyTest {
        val processStart = processStartTimestampMs() ?: Countly.applicationStart
        clock.nowMs = processStart + 60_000
        val config = createAPMConfig()
        config.apm.enableAppStartTimeTracking()
        val countly = Countly().init(config)

        countly.dispatchScreenStarted(act)

        validateDeviceTrace(apmRequests(countly).single(), "app_start", processStart, processStart + 60_000)
        countly.halt()
    }

    /** With the manual app loaded trigger, no screen records the app start, and without setAppIsLoaded nothing does. */
    @Test
    fun AP_202_manualAppStartTrigger_notUsed() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.enableAppStartTimeTracking().enableManualAppLoadedTrigger()
        val countly = Countly().init(config)

        countly.dispatchScreenStarted(act)
        countly.dispatchScreenStopped(act)
        countly.dispatchScreenStarted(act2)

        assertTrue(apmRequests(countly).isEmpty())
        countly.halt()
    }

    /**
     * With the manual app loaded trigger, setAppIsLoaded records the app start once, from the time the app's process
     * started to the call.
     */
    @Test
    fun AP_203_manualAppStartTrigger_correct() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.enableAppStartTimeTracking().enableManualAppLoadedTrigger()
        val countly = Countly().init(config)
        countly.dispatchScreenStarted(act)
        clock.advanceBy(1500)

        countly.apm().setAppIsLoaded()
        val loadedAt = clock.nowMs
        clock.advanceBy(1000)
        countly.apm().setAppIsLoaded()

        val appStart = processStartTimestampMs() ?: Countly.applicationStart
        assertEquals(appStart, countly.moduleAPM!!.appStartTimestamp)
        validateDeviceTrace(apmRequests(countly).single(), "app_start", appStart, loadedAt)
        countly.halt()
    }

    /**
     * With foreground and background tracking, the last screen stopping sends the time the app was in the
     * foreground, and the next screen starting sends the time it was in the background; moving between screens sends
     * nothing.
     */
    @Test
    fun AP_204_FBTrackingEnabled_working() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.enableForegroundBackgroundTracking()
        val countly = Countly().init(config)

        countly.dispatchScreenStarted(act)
        clock.advanceBy(3000)
        countly.dispatchScreenStarted(act2)
        countly.dispatchScreenStopped(act)
        clock.advanceBy(2000)
        countly.dispatchScreenStopped(act2)
        val enteredBackground = clock.nowMs
        clock.advanceBy(4000)
        countly.dispatchScreenStarted(act)

        val apm = apmRequests(countly)
        assertEquals(2, apm.size)
        validateScreenTime(apm[0], "app_in_foreground", 5000, enteredBackground)
        validateScreenTime(apm[1], "app_in_background", 4000, clock.nowMs)
        countly.halt()
    }

    /** The foreground and background tracking works on a platform that reports its screens without names, as iOS. */
    @Test
    fun foregroundBackgroundTracking_screensWithoutNames() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.enableForegroundBackgroundTracking()
        val countly = Countly().init(config)

        countly.dispatchScreenStarted(null)
        clock.advanceBy(3000)
        countly.dispatchScreenStopped(null)
        val enteredBackground = clock.nowMs
        clock.advanceBy(1000)
        countly.dispatchScreenStarted(null)

        val apm = apmRequests(countly)
        assertEquals(2, apm.size)
        validateScreenTime(apm[0], "app_in_foreground", 3000, enteredBackground)
        validateScreenTime(apm[1], "app_in_background", 1000, clock.nowMs)
        countly.halt()
    }

    /** Initialised with a screen already started, the foreground time counts from init. */
    @Test
    fun foregroundBackgroundTracking_initInTheForeground() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.enableForegroundBackgroundTracking()
        val countly = Countly()
        countly.seedActivityCount(1)
        countly.init(config)

        clock.advanceBy(5000)
        countly.dispatchScreenStopped(act)

        validateScreenTime(apmRequests(countly).single(), "app_in_foreground", 5000, clock.nowMs)
        countly.halt()
    }

    /** The app start override is where the automatic app start is measured from. */
    @Test
    fun AP_205_AppStatOverride_automatic() = runCountlyTest {
        val config = createAPMConfig()
        val override = clock.nowMs - 2500
        config.apm.enableAppStartTimeTracking().setAppStartTimestampOverride(override)
        val countly = Countly().init(config)
        clock.advanceBy(500)

        countly.dispatchScreenStarted(act)

        validateDeviceTrace(apmRequests(countly).single(), "app_start", override, clock.nowMs)
        countly.halt()
    }

    /** The app start override is where the app start setAppIsLoaded records is measured from. */
    @Test
    fun AP_206_AppStartOverride_manual() = runCountlyTest {
        val config = createAPMConfig()
        val override = clock.nowMs - 2500
        config.apm.enableAppStartTimeTracking().enableManualAppLoadedTrigger().setAppStartTimestampOverride(override)
        val countly = Countly().init(config)
        countly.dispatchScreenStarted(act)
        clock.advanceBy(700)

        countly.apm().setAppIsLoaded()

        validateDeviceTrace(apmRequests(countly).single(), "app_start", override, clock.nowMs)
        countly.halt()
    }

    /**
     * With the manual app loaded trigger, an init with a screen already started records no app start; setAppIsLoaded
     * does.
     */
    @Test
    fun manualAppStartTrigger_initInTheForeground_waitsForSetAppIsLoaded() = runCountlyTest {
        val config = createAPMConfig()
        val override = clock.nowMs - 1000
        config.apm.enableAppStartTimeTracking().enableManualAppLoadedTrigger().setAppStartTimestampOverride(override)
        val countly = Countly()
        countly.seedActivityCount(1)
        countly.init(config)

        assertTrue(apmRequests(countly).isEmpty())

        clock.advanceBy(500)
        countly.apm().setAppIsLoaded()

        validateDeviceTrace(apmRequests(countly).single(), "app_start", override, clock.nowMs)
        countly.halt()
    }

    /** Without the manual app loaded trigger, setAppIsLoaded records nothing; the first screen records the app start. */
    @Test
    fun setAppIsLoaded_withoutTheManualTrigger_recordsNothing() = runCountlyTest {
        val config = createAPMConfig()
        val override = clock.nowMs - 1000
        config.apm.enableAppStartTimeTracking().setAppStartTimestampOverride(override)
        val countly = Countly().init(config)
        val log = LogRecorder()
        countly.L.SetListener(log)

        countly.apm().setAppIsLoaded()

        assertTrue(apmRequests(countly).isEmpty())
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[Apm] trying to record that app has finished loading without enabling manual trigger"))

        clock.advanceBy(300)
        countly.dispatchScreenStarted(act)

        validateDeviceTrace(apmRequests(countly).single(), "app_start", override, clock.nowMs)
        countly.halt()
    }

    /** An app start that ends at the moment it started is dropped with an error. */
    @Test
    fun appStart_ofNoDuration_isDropped() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.enableAppStartTimeTracking().setAppStartTimestampOverride(clock.nowMs)
        val countly = Countly().init(config)
        val log = LogRecorder()
        countly.L.SetListener(log)

        countly.dispatchScreenStarted(act)

        assertTrue(apmRequests(countly).isEmpty())
        assertTrue(log.has(ModuleLog.LogLevel.Error, "[ModuleAPM] Encountered negative app start duration:[0] dropping app start duration request"))
        countly.halt()
    }

    /** An app start that would end before it started is dropped with an error, and not tried again. */
    @Test
    fun appStart_endingBeforeItsStart_isDropped() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.enableAppStartTimeTracking().setAppStartTimestampOverride(clock.nowMs + 10_000)
        val countly = Countly().init(config)
        val log = LogRecorder()
        countly.L.SetListener(log)

        countly.dispatchScreenStarted(act)
        countly.dispatchScreenStopped(act)
        clock.advanceBy(20_000)
        countly.dispatchScreenStarted(act)

        assertTrue(apmRequests(countly).isEmpty())
        assertTrue(log.has(ModuleLog.LogLevel.Error, "[ModuleAPM] Encountered negative app start duration:[-10000] dropping app start duration request"))
        countly.halt()
    }

    /**
     * The same when the init finds the app in the foreground and drops the app start there: the next first screen
     * start does not try it again.
     */
    @Test
    fun appStart_endingBeforeItsStart_droppedAtAnInitInTheForeground_isNotTriedAgain() = runCountlyTest {
        val config = createAPMConfig()
        config.apm.enableAppStartTimeTracking().setAppStartTimestampOverride(clock.nowMs + 10_000)
        val log = LogRecorder()
        config.setLogListener(log)
        val countly = Countly()
        //a screen of the app is already started when the SDK initialises
        countly.seedActivityCount(1)
        countly.init(config)

        countly.dispatchScreenStopped(act)
        clock.advanceBy(20_000)
        countly.dispatchScreenStarted(act)

        assertTrue(apmRequests(countly).isEmpty())
        assertEquals(listOf("[ModuleAPM] Encountered negative app start duration:[-10000] dropping app start duration request"), log.messages(ModuleLog.LogLevel.Error))
        countly.halt()
    }
}

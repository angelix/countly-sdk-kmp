// Tests for the process-wide lifecycle dispatcher: one report from the platform reaches every instance that joined
// it, each module hears the hooks with the screen count after the start or stop, a halted instance hears nothing,
// and an instance halted while a report is under way does not keep the others from hearing it. Ported in part from
// the Countly Android SDK's ModuleLifecycleDispatchTests; the Android callbacks are tested where Android's are.
//
// The dispatcher's screen count is process-wide: each test stops every screen it starts before it asserts.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CountlyLifecycleDispatcherTests {
    private val main = AppScreen("com.example.MainActivity", "MainActivity")
    private val details = AppScreen("com.example.DetailsActivity", "DetailsActivity")

    /** Inits an instance with [module] as its test module, joined to the dispatcher. */
    private fun TestScope.joinedInstance(module: (Countly, CountlyConfig) -> ModuleBase): Countly {
        val countly = Countly()
        val config = TestUtils.createBaseConfig(testScheduler)
        config.testModuleListener = module(countly, config)
        countly.init(config)
        //where the platform reports the lifecycle by itself, init joined the instance already; joining again changes nothing
        CountlyLifecycleDispatcher.register(countly)
        return countly
    }

    /** The lifecycle hooks [recording] heard, in order. */
    private fun lifecycleCalls(recording: RecordingModule): List<String> =
        recording.calls.filter { it.startsWith("onActivity") || it.startsWith("callbackOnActivity") || it.startsWith("onConfigurationChanged") }

    /**
     * A module only has to override a hook to hear it: every report reaches every module, with the screen count after
     * the start or stop. Once the instance is halted, nothing reaches it.
     */
    @Test
    fun everyModuleHearsTheLifecycleHooksUntilHalt() = runCountlyTest {
        lateinit var recording: RecordingModule
        val countly = joinedInstance { cly, config -> RecordingModule(cly, config).also { recording = it } }

        CountlyLifecycleDispatcher.screenStarted(main)
        CountlyLifecycleDispatcher.screenResumed(main)
        CountlyLifecycleDispatcher.screenStopped(main)
        CountlyLifecycleDispatcher.screenDestroyed(main)
        CountlyLifecycleDispatcher.orientationChanged(2)

        val expected = listOf(
            "onActivityStarted com.example.MainActivity 1",
            "callbackOnActivityResumed com.example.MainActivity",
            "onActivityStopped 0",
            "callbackOnActivityStopped com.example.MainActivity",
            "onActivityDestroyed com.example.MainActivity",
            "onConfigurationChanged 2",
        )
        assertEquals(expected, lifecycleCalls(recording))
        assertTrue(countly.hasBeenCalledOnStart())

        countly.halt()
        CountlyLifecycleDispatcher.screenStarted(main)
        CountlyLifecycleDispatcher.screenResumed(main)
        CountlyLifecycleDispatcher.screenStopped(main)
        CountlyLifecycleDispatcher.screenDestroyed(main)
        CountlyLifecycleDispatcher.orientationChanged(1)

        assertEquals(expected, lifecycleCalls(recording), "a halted instance must hear nothing")
        assertFalse(countly.hasBeenCalledOnStart())
    }

    /**
     * The instance counts the started screens: the app is in the foreground while one is started, and goes to the
     * background with the last stop. A screen the platform reports no name for counts as well.
     */
    @Test
    fun theScreenCountFollowsStartsAndStops() = runCountlyTest {
        lateinit var recording: RecordingModule
        val countly = joinedInstance { cly, config -> RecordingModule(cly, config).also { recording = it } }
        val deviceInfo = countly.config!!.deviceInfo!!
        val background = mutableListOf(deviceInfo.isInBackground())
        val counts = mutableListOf(countly.getActivityCount())

        for (report in listOf<() -> Unit>(
            { CountlyLifecycleDispatcher.screenStarted(main) },
            { CountlyLifecycleDispatcher.screenStarted(null) },
            { CountlyLifecycleDispatcher.screenStopped(main) },
            { CountlyLifecycleDispatcher.screenStopped(null) },
        )) {
            report()
            background += deviceInfo.isInBackground()
            counts += countly.getActivityCount()
        }

        assertEquals(
            listOf("onActivityStarted com.example.MainActivity 1", "onActivityStarted null 2", "onActivityStopped 1", "callbackOnActivityStopped com.example.MainActivity", "onActivityStopped 0"),
            lifecycleCalls(recording),
        )
        assertEquals(listOf(0, 1, 2, 1, 0), counts)
        assertEquals(listOf("true", "false", "false", "false", "true"), background)
        countly.halt()
    }

    /**
     * A stop with no screen started is an unbalanced report: the instance logs it, no module hears a screen count
     * below zero, and the next start counts from zero again. The modules still hear which screen stopped.
     */
    @Test
    fun aStopWithoutAStartIsIgnored() = runCountlyTest {
        val log = LogRecorder()
        lateinit var recording: RecordingModule
        val countly = Countly()
        val config = TestUtils.createBaseConfig(testScheduler).setLogListener(log)
        config.testModuleListener = RecordingModule(countly, config).also { recording = it }
        countly.init(config)
        CountlyLifecycleDispatcher.register(countly)

        CountlyLifecycleDispatcher.screenStopped(details)
        CountlyLifecycleDispatcher.screenStarted(main)
        CountlyLifecycleDispatcher.screenStopped(main)

        assertTrue(log.has(ModuleLog.LogLevel.Error, "must call onStart before onStop"))
        assertEquals(
            listOf(
                "callbackOnActivityStopped com.example.DetailsActivity",
                "onActivityStarted com.example.MainActivity 1",
                "onActivityStopped 0",
                "callbackOnActivityStopped com.example.MainActivity",
            ),
            lifecycleCalls(recording),
        )
        countly.halt()
    }

    /**
     * Two instances hear the same report. When one of them halts the other while hearing it, the halted one hears
     * nothing more, the report and every later one still reach the first, and nothing is thrown.
     */
    @Test
    fun anInstanceHaltedMidDispatchHearsNothingAndTheOtherHearsOn() = runCountlyTest {
        lateinit var haltedRecording: RecordingModule
        val halted = Countly()
        lateinit var survivorModule: HaltOnStart
        val survivor = joinedInstance { cly, config -> HaltOnStart(cly, config, halted).also { survivorModule = it } }
        val haltedConfig = TestUtils.createBaseConfig(testScheduler)
        haltedConfig.testModuleListener = RecordingModule(halted, haltedConfig).also { haltedRecording = it }
        halted.init(haltedConfig)
        CountlyLifecycleDispatcher.register(halted)

        CountlyLifecycleDispatcher.screenStarted(main)
        CountlyLifecycleDispatcher.screenStopped(main)

        assertEquals(listOf("started 1", "stopped 0"), survivorModule.heard)
        assertFalse(halted.isInitialized())
        assertEquals(emptyList(), lifecycleCalls(haltedRecording))
        //the report reached the halted instance's snapshot entry, and the instance took none of it
        assertFalse(halted.hasBeenCalledOnStart())
        assertEquals(0, halted.getActivityCount())
        survivor.halt()
    }

    /** A module that halts [target] when it hears a screen start, and notes the starts and stops it hears. */
    private class HaltOnStart(cly: Countly, config: CountlyConfig, private val target: Countly) : ModuleBase(cly, config) {
        val heard = mutableListOf<String>()

        override fun onActivityStarted(screen: AppScreen?, updatedActivityCount: Int) {
            heard += "started $updatedActivityCount"
            if (target.isInitialized()) {
                target.halt()
            }
        }

        override fun onActivityStopped(updatedActivityCount: Int) {
            heard += "stopped $updatedActivityCount"
        }
    }
}

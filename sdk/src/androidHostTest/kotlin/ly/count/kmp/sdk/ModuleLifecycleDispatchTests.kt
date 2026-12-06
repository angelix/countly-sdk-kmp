// Tests for the lifecycle on Android: the Application's activity and configuration callbacks reach every module of
// every instance through one process-wide registration, a halted instance hears nothing more, an instance that joins
// while activities are started counts them when the init provider registered first and begins a session, the initial or
// current activity seeds the modules at init, and the app's own onStart and onStop calls are ignored while the
// Application reports the lifecycle. Ported from the Countly Android SDK's ModuleLifecycleDispatchTests, with
// Robolectric activities in place of mocked ones.
package ly.count.kmp.sdk

import android.app.Activity
import android.app.Application
import android.content.pm.ProviderInfo
import android.content.res.Configuration
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.test.TestScope
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ModuleLifecycleDispatchTests {
    private val application: Application get() = RuntimeEnvironment.getApplication()

    private val activityName = Activity::class.java.name

    /** A config that gives the SDK the Application, so the SDK hears the activities' callbacks. */
    private fun TestScope.applicationConfig(): CountlyConfig =
        TestUtils.createBaseConfig(testScheduler).setContext(application).setApplication(application)

    /** The instances and created activities of the running test, torn down after it even when it fails. */
    private val instances = mutableListOf<Countly>()
    private val activities = mutableListOf<ActivityController<Activity>>()

    /** Whether the running test moved the process's lifecycle, which outlives the test. */
    private var processLifecycleMoved = false

    /**
     * Halts what the test left initialised and destroys the activities it left alive. The lifecycle is process-wide,
     * and a live activity would be the next test's current activity, seeding its modules.
     */
    @AfterTest
    fun tearDownWhatTheTestLeft() {
        for (countly in instances) {
            if (countly.isInitialized()) {
                countly.halt()
            }
        }
        for (controller in activities) {
            if (!controller.get().isDestroyed) {
                controller.destroy()
            }
        }
        if (processLifecycleMoved) {
            //the next tests find the app stopped
            (ProcessLifecycleOwner.get().lifecycle as LifecycleRegistry).currentState = Lifecycle.State.CREATED
        }
    }

    /** A Robolectric activity, created; destroyed after the test unless the test destroys it. */
    private fun createdActivity(): ActivityController<Activity> =
        Robolectric.buildActivity(Activity::class.java).create().also { activities += it }

    /** Inits an instance from [config]; halted after the test unless the test halts it. */
    private fun initInstance(config: CountlyConfig): Countly = Countly().init(config).also { instances += it }

    /** Inits an instance from [config] with a recording module; halted after the test unless the test halts it. */
    private fun recordedInstance(config: CountlyConfig): Pair<Countly, RecordingModule> {
        val countly = Countly()
        val recording = RecordingModule(countly, config)
        config.testModuleListener = recording
        countly.init(config)
        instances += countly
        return countly to recording
    }

    /** The lifecycle hooks [recording] heard, in order. */
    private fun lifecycleCalls(recording: RecordingModule): List<String> =
        recording.calls.filter { it.startsWith("onActivity") || it.startsWith("callbackOnActivity") || it.startsWith("onConfigurationChanged") || it.startsWith("onInitialActivitySeeded") }

    /** Registers the lifecycle the way the init provider does before the app's first activity. */
    private fun runInitProvider() {
        val info = ProviderInfo().apply { authority = "${application.packageName}.countlykmpinitprovider" }
        Robolectric.buildContentProvider(CountlyInitProvider::class.java).create(info)
    }

    /**
     * Has the process's lifecycle report the app started, as it does for 700 ms after the last activity paused.
     * Robolectric runs no androidx.startup provider, so the process's lifecycle hears no activity by itself.
     */
    private fun processLifecycleReportsStarted() {
        (ProcessLifecycleOwner.get().lifecycle as LifecycleRegistry).currentState = Lifecycle.State.STARTED
        processLifecycleMoved = true
    }

    private fun landscape(): Configuration = Configuration(application.resources.configuration).apply { orientation = Configuration.ORIENTATION_LANDSCAPE }

    /**
     * A module only has to override a hook to hear it: every activity callback reaches every module, with the activity
     * count after the start or stop. Once the instance is halted, nothing reaches it.
     */
    @Test
    fun everyModuleHearsTheLifecycleHooksUntilHalt() = runCountlyTest {
        val (countly, recording) = recordedInstance(applicationConfig())

        createdActivity().start().resume().pause().stop().destroy()
        application.onConfigurationChanged(landscape())

        val expected = listOf(
            "onActivityStarted $activityName 1",
            "callbackOnActivityResumed $activityName",
            "onActivityStopped 0",
            "callbackOnActivityStopped $activityName",
            "onActivityDestroyed $activityName",
            "onConfigurationChanged 2",
        )
        assertEquals(expected, lifecycleCalls(recording))
        assertEquals(0, countly.getActivityCount())

        countly.halt()
        createdActivity().start().resume().pause().stop().destroy()
        application.onConfigurationChanged(landscape())
        assertEquals(expected, lifecycleCalls(recording), "a halted instance must hear nothing")
    }

    /**
     * One registration against the Application feeds every live instance, and a halted instance drops out of it: the
     * callbacks after the halt reach only the other instance, and nothing is thrown.
     */
    @Test
    fun oneRegistrationFansOutToEveryInstanceAndStopsAtTeardown() = runCountlyTest {
        val (first, firstRecording) = recordedInstance(applicationConfig())
        val (second, secondRecording) = recordedInstance(applicationConfig())
        assertFalse(first.hasBeenCalledOnStart())
        assertFalse(second.hasBeenCalledOnStart())

        val controller = createdActivity().start()
        assertTrue(first.hasBeenCalledOnStart())
        assertTrue(second.hasBeenCalledOnStart())

        second.halt()
        assertFalse(second.isInitialized())
        controller.resume().pause().stop().destroy()
        application.onConfigurationChanged(landscape())

        assertEquals(listOf("onActivityStarted $activityName 1"), lifecycleCalls(secondRecording))
        assertEquals(6, lifecycleCalls(firstRecording).size)
        first.halt()
    }

    /**
     * When the init provider registered before the first activity, an instance joining later starts from the number
     * of activities started, and is in the foreground. Joining again changes nothing, and the stops count down to the
     * background.
     */
    @Test
    fun anInstanceJoiningLaterCountsTheStartedActivities() = runCountlyTest {
        runInitProvider()
        val firstActivity = createdActivity().start()
        val secondActivity = createdActivity().start()

        val config = applicationConfig()
        val (countly, recording) = recordedInstance(config)
        assertEquals(2, countly.getActivityCount())
        assertEquals("false", config.deviceInfo!!.isInBackground())
        assertEquals(2, CountlyLifecycleDispatcher.register(countly))
        assertEquals(2, countly.getActivityCount(), "joining again does not count the activities again")

        firstActivity.stop().destroy()
        secondActivity.stop().destroy()
        assertEquals(listOf("onActivityStopped 1", "onActivityStopped 0"), lifecycleCalls(recording).filter { it.startsWith("onActivityStopped") })
        assertEquals("true", config.deviceInfo!!.isInBackground())
        countly.halt()
    }

    /**
     * An init while several activities are started tracks the foreground from then on, and the app goes to the
     * background with the stop of the last of them: the time in the foreground is sent once, then.
     */
    @Test
    fun initWhileSeveralActivitiesAreStarted_theForegroundEndsWithTheLastStop() = runCountlyTest {
        runInitProvider()
        val firstActivity = createdActivity().start()
        val secondActivity = createdActivity().start()
        val config = applicationConfig()
        config.apm.enableForegroundBackgroundTracking()
        val countly = initInstance(config)

        firstActivity.stop().destroy()
        val tracesWhileInFront = foregroundTimeTraces(countly)
        secondActivity.stop().destroy()

        assertEquals(0, tracesWhileInFront)
        assertEquals(1, foregroundTimeTraces(countly))
        countly.halt()
    }

    /** How many traces of the time in the foreground [countly] queued. */
    private fun foregroundTimeTraces(countly: Countly): Int =
        TestUtils.getCurrentRQ(countly, "&apm=").count { it.getValue("apm").contains("\"app_in_foreground\"") }

    /**
     * The stop of an activity that started before the lifecycle was registered counts nothing below zero: an instance
     * joining later counts exactly the activities started since.
     */
    @Test
    fun aStopOfAnActivityStartedBeforeRegistrationCountsNothing() = runCountlyTest {
        val early = createdActivity().start()
        runInitProvider()
        early.stop().destroy()
        val late = createdActivity().start()

        val countly = initInstance(applicationConfig())

        assertEquals(1, countly.getActivityCount())
        late.stop().destroy()
        countly.halt()
    }

    /**
     * With automatic session tracking, an init while an activity is started begins a session at once, and the stop of
     * the last activity ends it.
     */
    @Test
    fun initInTheForegroundBeginsASession() = runCountlyTest {
        runInitProvider()
        val activity = createdActivity().start()

        val countly = initInstance(applicationConfig())
        assertTrue(countly.moduleSessions!!.sessionIsRunning())
        assertEquals("1", TestUtils.getCurrentRQ(countly).single()["begin_session"])

        activity.stop().destroy()
        assertFalse(countly.moduleSessions!!.sessionIsRunning())
        assertEquals("1", TestUtils.getCurrentRQ(countly).last()["end_session"])
        countly.halt()
    }

    /**
     * When the init provider registered before the first activity, the count of started activities decides the
     * foreground: an init just after the last activity stopped begins no session, while the process's lifecycle still
     * reports the app started, as it does for 700 ms after the last activity paused.
     */
    @Test
    fun initRightAfterTheLastActivityStopped_beginsNoSession() = runCountlyTest {
        runInitProvider()
        createdActivity().start().resume().pause().stop()
        processLifecycleReportsStarted()

        val countly = initInstance(applicationConfig())

        assertFalse(countly.moduleSessions!!.sessionIsRunning())
        assertTrue(TestUtils.getCurrentRQ(countly).none { it.containsKey("begin_session") }, "no session begins")
        countly.halt()
    }

    /** Halt leaves the dispatcher, so a later init joins again and counts the activities started by then. */
    @Test
    fun initAfterHaltCountsTheStartedActivitiesAgain() = runCountlyTest {
        runInitProvider()
        val activity = createdActivity().start()
        val countly = initInstance(applicationConfig())
        assertEquals(1, countly.getActivityCount())

        countly.halt()
        assertEquals(0, countly.getActivityCount())
        countly.init(applicationConfig())
        assertEquals(1, countly.getActivityCount())

        activity.stop().destroy()
        assertEquals(0, countly.getActivityCount())
        countly.halt()
    }

    /** The initial activity the config gives seeds the modules at init, and init clears it from the config. */
    @Test
    fun theInitialActivitySeedsTheModules() = runCountlyTest {
        val controller = createdActivity()
        val config = applicationConfig().setInitialActivity(controller.get())

        val (countly, recording) = recordedInstance(config)

        assertEquals(listOf("onInitialActivitySeeded $activityName"), lifecycleCalls(recording))
        assertNull(config.initialScreen)
        countly.halt()
        controller.destroy()
    }

    /** A finishing initial activity seeds nothing, and init clears it from the config all the same. */
    @Test
    fun aFinishingInitialActivityIsNotSeeded() = runCountlyTest {
        val controller = createdActivity()
        controller.get().finish()
        val config = applicationConfig().setInitialActivity(controller.get())

        val (countly, recording) = recordedInstance(config)

        assertEquals(emptyList(), lifecycleCalls(recording))
        assertNull(config.initialScreen)
        countly.halt()
        controller.destroy()
    }

    /** Without an initial activity, the activity the lifecycle last reported seeds the modules at init. */
    @Test
    fun theCurrentActivitySeedsTheModules() = runCountlyTest {
        runInitProvider()
        val controller = createdActivity().start()

        val (countly, recording) = recordedInstance(applicationConfig())

        assertEquals(listOf("onInitialActivitySeeded $activityName"), lifecycleCalls(recording))
        controller.stop().destroy()
        countly.halt()
    }

    /** While the Application reports the lifecycle, the app's own onStart, onStop and onConfigurationChanged are ignored. */
    @Test
    fun manualCallsAreIgnoredWithTheApplication() = runCountlyTest {
        val log = LogRecorder()
        val (countly, recording) = recordedInstance(applicationConfig().setLogListener(log))
        val activity = Robolectric.buildActivity(Activity::class.java).get()

        countly.onStart(activity)
        countly.onStop()
        countly.onConfigurationChanged(landscape())

        assertEquals(emptyList(), lifecycleCalls(recording))
        assertEquals(
            listOf(
                "Manual calls to 'onStart' will be ignored since the application class ir provided. SDK will handle these callbacks automatically",
                "Manual calls to 'onStop' will be ignored since the application class ir provided. SDK will handle these callbacks automatically",
                "Manual calls to 'onConfigurationChanged' will be ignored since the application class ir provided. SDK will handle these callbacks automatically",
            ),
            log.messages(ModuleLog.LogLevel.Warning).filter { it.startsWith("Manual calls") },
        )
        assertEquals(3, TestUtils.logCode(countly, "w740"))
        countly.halt()
    }

    /** Without the Application, the app's own onStart, onConfigurationChanged and onStop reach the modules. */
    @Test
    fun manualCallsReachTheModulesWithoutTheApplication() = runCountlyTest {
        val (countly, recording) = recordedInstance(TestUtils.createBaseConfig(testScheduler).setContext(application))
        val activity = Robolectric.buildActivity(Activity::class.java).get()

        countly.onStart(activity)
        countly.onConfigurationChanged(landscape())
        countly.onStop()

        assertEquals(listOf("onActivityStarted $activityName 1", "onConfigurationChanged 2", "onActivityStopped 0"), lifecycleCalls(recording))
        countly.halt()
    }

    /** Before init, the app's own lifecycle calls are ignored with a warning; applicationOnCreate creates no instance. */
    @Test
    fun manualCallsBeforeInitAreIgnored() {
        val log = LogRecorder()
        val countly = Countly()
        countly.L.SetListener(log)
        val instancesBefore = Countly.listInstances()

        countly.onStart(Robolectric.buildActivity(Activity::class.java).get())
        countly.onStop()
        countly.onConfigurationChanged(landscape())
        Countly.applicationOnCreate()

        assertEquals(
            listOf("init must be called before onStart", "init must be called before onStop", "init must be called before onConfigurationChanged"),
            log.messages(ModuleLog.LogLevel.Warning),
        )
        assertEquals(instancesBefore, Countly.listInstances())
    }
}

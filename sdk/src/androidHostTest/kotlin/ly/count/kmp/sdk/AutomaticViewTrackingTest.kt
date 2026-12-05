// Tests for automatic view tracking on Android, where the activities name the screens: an activity's start records its
// view under its class name or its simple name, unless the activity is excluded; the activities' views end and start
// again as the app moves between them, goes to the background and comes back; the app's own view calls are ignored
// while the SDK tracks the activities; the server can turn the tracking on and off; and the consent, the restart of
// manual views and a change of the app key decide which views come back. Ported from the Countly Android SDK's
// ModuleViewsTests, with the automatic cases of its ModuleConfigurationTests, ScenarioEventIDTests and
// ChangeServerUrlAndAppKeyTests, with Robolectric activities in place of mocked ones, the views read from the event
// and request queues in place of upstream's mocked event provider, and a test clock in place of sleeps.
package ly.count.kmp.sdk

import android.app.Activity
import android.app.Application
import android.content.res.Configuration
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.ModuleEventsTests.Companion.anyGeneratedId
import ly.count.kmp.sdk.ModuleViewsTests.Companion.validateView
import ly.count.kmp.sdk.internal.json.JSONObject
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import kotlin.math.roundToLong
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** An activity of its own class, so that its name differs from [Activity]'s. */
class Activity2 : Activity()

/** An activity of its own class, so that its name differs from [Activity]'s and [Activity2]'s. */
class Activity3 : Activity()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "port")
class AutomaticViewTrackingTest {
    private val application: Application get() = RuntimeEnvironment.getApplication()
    private val clock = TestClock(1_700_000_000_000L)
    private val vals = TestUtils.viewIDVals
    private var idx = 0
    private val safeViewIDGenerator = SafeIDGenerator { vals[idx++] }

    /** The instances and created activities of the running test, torn down after it even when it fails. */
    private val instances = mutableListOf<Countly>()
    private val activities = mutableListOf<ActivityController<*>>()

    @BeforeTest
    fun setUp() {
        clock.install()
    }

    /**
     * Halts what the test left initialised and destroys the activities it left alive. The lifecycle is process-wide,
     * and a live activity would be the next test's current activity.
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
        restoreSystemTime()
    }

    /** A Robolectric activity of [type], created; destroyed after the test. */
    private fun <T : Activity> createdController(type: Class<T>): ActivityController<T> =
        Robolectric.buildActivity(type).create().also { activities += it }

    /** A created Robolectric activity of [type]. */
    private fun <T : Activity> createdActivity(type: Class<T>): T = createdController(type).get()

    /** Inits an instance from [config]; halted after the test unless the test halts it. */
    private fun initInstance(config: CountlyConfig): Countly = Countly().init(config).also { instances += it }

    /** The config of upstream's view tests, reaching the app through the Application as its Context. */
    private fun TestScope.viewConfig(
        orientationTracking: Boolean,
        useShortNames: Boolean,
        automaticViewTracking: Boolean,
        generator: SafeIDGenerator?,
        globalSegm: Map<String, Any?>?,
    ): CountlyConfig = TestUtils.createViewCountlyConfig(testScheduler, orientationTracking, useShortNames, automaticViewTracking, generator, globalSegm).setContext(application)

    /** The base config, reaching the app through the Application as its Context. */
    private fun TestScope.baseConfig(): CountlyConfig = TestUtils.createBaseConfig(testScheduler).setContext(application)

    /** An instance with the server's [settings] in use and the developer's [configure] on top of the base config. */
    private fun TestScope.initWithServerSettings(settings: ServerConfigBuilder, configure: CountlyConfig.() -> Unit = {}): Countly {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = settings.build())
        val config = TestUtils.createBaseConfig(testScheduler, server).setContext(application)
        config.configure()
        val countly = initInstance(config)
        runCurrent()
        return countly
    }

    /** The current and previous view IDs the events of [countly] carry. */
    private fun assertViewIds(countly: Countly, current: String, previous: String) {
        val provider = countly.moduleEvents!!.viewIdProvider
        assertEquals(current, provider.getCurrentViewId())
        assertEquals(previous, provider.getPreviousViewId())
    }

    /** Checks that request [idx] of the [size] requests [countly] queued is a portrait orientation event. */
    private fun validatePortrait(countly: Countly, idx: Int, size: Int) {
        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.orientationEventKey, TestUtils.map("mode", "portrait"), idx = idx, rqCount = size)
    }

    /**
     * The view and custom events in the request queue, in order: "+name" for a view start, "-name=N" for a view end
     * with its duration in seconds, and "key@name" for a custom event with the view it was recorded in
     */
    private fun viewTimeline(countly: Countly): List<String> {
        val viewNamesByID = HashMap<String, String>()
        val timeline = ArrayList<String>()
        for (event in ModuleEventsTests.eventsInRQ(countly)) {
            val key = event.getString(Event.KEY_KEY)
            val segmentation: JSONObject? = event.optJSONObject(Event.SEGMENTATION_KEY)
            if (key == InternalEvents.viewEventKey && segmentation != null) {
                val name = segmentation.getString("name")
                viewNamesByID[event.optString(Event.ID_KEY)] = name
                timeline += if (segmentation.has("visit")) "+$name" else "-$name=${event.optDouble(Event.DUR_KEY, 0.0).roundToLong()}"
            } else if (!key.startsWith("[CLY]_")) {
                timeline += "$key@${viewNamesByID[event.optString(Event.CV_ID_KEY)]}"
            }
        }
        return timeline
    }

    /**
     * Make sure that long names for Activities are recorded when required
     */
    @Test
    fun onActivityStartedViewTrackingLongNames() = runCountlyTest {
        activityStartedViewTrackingBase(false)
    }

    /**
     * Make sure that short names for Activities are recorded when required
     */
    @Test
    fun onActivityStartedViewTrackingShortNames() = runCountlyTest {
        activityStartedViewTrackingBase(true)
    }

    /**
     * The activity's view is recorded first, then the orientation it is shown in, which upstream's mocked activity
     * did not have.
     */
    private fun TestScope.activityStartedViewTrackingBase(shortNames: Boolean) {
        val countly = initInstance(viewConfig(true, shortNames, true, safeViewIDGenerator, null).setEventQueueSizeToSend(1))
        val activity = createdActivity(Activity::class.java)

        countly.moduleViews!!.onActivityStarted(appScreenOf(activity), 1)

        val name = if (shortNames) activity.javaClass.simpleName else activity.javaClass.name
        // start false because session did not start
        validateView(countly, name, 0.0, 0, 2, false, true, null, vals[0], "")
        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.orientationEventKey, TestUtils.map("mode", "portrait"), cvid = vals[0], idx = 1, rqCount = 2)
    }

    /**
     * Make sure that the Activity view exception works with the long view name mode
     */
    @Test
    fun onActivityStartedViewTrackingLongNamesException() = runCountlyTest {
        activityStartedViewTrackingExceptionBase(false)
    }

    /**
     * Make sure that the Activity view exception works with the short view name mode
     */
    @Test
    fun onActivityStartedViewTrackingShortNamesException() = runCountlyTest {
        activityStartedViewTrackingExceptionBase(true)
    }

    private fun TestScope.activityStartedViewTrackingExceptionBase(shortNames: Boolean) {
        val act1 = createdActivity(Activity::class.java)
        val act2 = createdActivity(Activity2::class.java)

        val config = viewConfig(true, shortNames, true, safeViewIDGenerator, null).setEventQueueSizeToSend(1)
        config.setAutomaticViewTrackingExclusions(arrayOf(act1.javaClass))
        val countly = initInstance(config)

        countly.moduleViews!!.onActivityStarted(appScreenOf(act1), 1)

        //the excluded activity records no view, only the orientation it is shown in
        validatePortrait(countly, 0, 1)

        countly.moduleViews!!.onActivityStarted(appScreenOf(act2), 2)

        val name = if (shortNames) act2.javaClass.simpleName else act2.javaClass.name
        // start false because session did not start
        validateView(countly, name, 0.0, 1, 2, false, true, null, vals[0], "")
    }

    @Test
    fun onActivityStartedStopped() = runCountlyTest {
        val globalSegm = TestUtils.map("aa", "11", "aagfg", "1133", "1", 123, "2", 234.0, "3", true)

        val config = viewConfig(false, true, true, safeViewIDGenerator, globalSegm)
        config.setEventQueueSizeToSend(1)
        val countly = initInstance(config)
        val activity = createdActivity(Activity::class.java)

        countly.moduleViews!!.onActivityStarted(appScreenOf(activity), 1) //activity count = 1
        clock.advanceBy(1000)
        countly.moduleViews!!.onActivityStopped(0) //activity count = 0

        // start false because session did not start
        val sentGlobalSegm = TestUtils.map("aa", "11", "aagfg", "1133", "1", 123, "2", 234, "3", true)
        validateView(countly, activity.javaClass.simpleName, 0.0, 0, 2, false, true, sentGlobalSegm, "idv1", "")
        validateView(countly, activity.javaClass.simpleName, 1.0, 1, 2, false, false, sentGlobalSegm, "idv1", "")
    }

    /**
     * Make sure that no view event is created when the app's view calls are made while the SDK tracks the activities
     */
    @Test
    fun recordViewWithoutConsent() = runCountlyTest {
        val countly = initInstance(viewConfig(false, false, true, null, null).setRequiresConsent(false))

        countly.views().startAutoStoppedView(null)

        val segm = TestUtils.map("xxx", "33", "rtt", 2)
        countly.views().startView("aa")
        countly.views().startView("aa", segm)

        countly.views().stopViewWithName("aa")
        countly.views().stopViewWithName("aa", segm)
        TestUtils.assertQueueSizes(0, 0, countly)
    }

    /**
     * Going from one activity to another and then to the background: each activity's view ends when the next one
     * starts, and the last one with the session
     */
    @Test
    fun autoSessionFlow_1() = runCountlyTest {
        val config = viewConfig(false, true, true, safeViewIDGenerator, null)
        config.setEventQueueSizeToSend(1)
        val countly = initInstance(config)

        val act = createdActivity(Activity::class.java)
        val act2 = createdActivity(Activity2::class.java)
        val act3 = createdActivity(Activity3::class.java)

        val viewNames = arrayOf(act.javaClass.simpleName, act2.javaClass.simpleName, act3.javaClass.simpleName)

        TestUtils.assertQueueSizes(0, 0, countly)
        //go from one activity to another in the expected way and then "go to background"
        ///////// 1
        assertViewIds(countly, "", "")
        countly.dispatchScreenStarted(appScreenOf(act))
        assertViewIds(countly, vals[0], "")

        ModuleSessionsTests.validateSessionBeginRequest(countly, 0)

        // there should be the first view start
        validateView(countly, viewNames[0], 0.0, 1, 2, true, true, null, "idv1", "")

        ///////// 2
        clock.advanceBy(1000)
        countly.dispatchScreenStarted(appScreenOf(act2))
        assertViewIds(countly, vals[1], vals[0])

        validateView(countly, viewNames[0], 1.0, 2, 4, false, false, null, "idv1", "") // validate stop event of act1
        validateView(countly, viewNames[1], 0.0, 3, 4, false, true, null, "idv2", "idv1") // validate start event of act2

        countly.dispatchScreenStopped(appScreenOf(act)) // it does not end the view with this call but will end it on next start
        assertViewIds(countly, vals[1], vals[0])

        clock.advanceBy(2000)
        countly.dispatchScreenStarted(appScreenOf(act3))
        assertViewIds(countly, vals[2], vals[1])

        validateView(countly, viewNames[1], 2.0, 4, 6, false, false, null, "idv2", "idv1") // validate stop event of act2
        validateView(countly, viewNames[2], 0.0, 5, 6, false, true, null, "idv3", "idv2") // validate start event of act3

        countly.dispatchScreenStopped(appScreenOf(act2)) // onStop call will not end previous view
        assertViewIds(countly, vals[2], vals[1])

        clock.advanceBy(1000)
        countly.dispatchScreenStopped(appScreenOf(act3)) // but this will end
        assertViewIds(countly, vals[2], vals[1])

        ModuleSessionsTests.validateSessionEndRequest(countly, 6, 4)
        validateView(countly, viewNames[2], 1.0, 7, 8, false, false, null, "idv3", "idv2") // validate stop event of act3

        TestUtils.assertQueueSizes(8, 0, countly)
    }

    /**
     * Making sure that manual view recording calls are ignored when automatic view tracking is enabled
     */
    @Test
    fun manualViewCallsBlocked_autoViewEnabled() = runCountlyTest {
        val countly = initInstance(viewConfig(false, false, true, null, null))

        val segm = TestUtils.map("xxx", "33", "rtt", 2)

        countly.views().startAutoStoppedView("abcd")
        countly.views().startView("aa")
        countly.views().startView("aa", segm)
        countly.views().startAutoStoppedView("bb")
        countly.views().startAutoStoppedView("bb", segm)
        countly.views().addSegmentationToViewWithName("aa", segm)
        countly.views().addSegmentationToViewWithID("aa", segm)

        countly.views().stopViewWithName("aa")
        countly.views().stopViewWithName("aa", segm)

        TestUtils.assertQueueSizes(0, 0, countly)
        assertEquals(7, TestUtils.logCode(countly, "w740"))
    }

    /**
     * When the server turns automatic view tracking on, manual views run next to the activities' views. Coming back from
     * the background restarts the stopped regular view before the activity's view starts. The other order lost the
     * activity's view: restarting the regular view closed it at once.
     */
    @Test
    fun backgroundAndForeground_automaticTracking_keepsTheActivityViewNextToTheRegularOne() = runCountlyTest {
        val config = viewConfig(false, false, false, null, null)
            .setSDKBehaviorSettings(ServerConfigBuilder().defaults().automaticViewTracking(true).build())
        val countly = initInstance(config)
        assertTrue(countly.moduleConfiguration!!.getAutomaticViewTrackingEnabled())
        val activity = createdActivity(Activity::class.java)
        val views = countly.moduleViews!!

        countly.views().startView("regularView")
        views.onActivityStarted(appScreenOf(activity), 1)
        assertEquals(2, views.viewDataMap.size)

        views.onActivityStopped(0)
        views.onActivityStarted(appScreenOf(activity), 1)

        val running = HashSet<String>()
        for (vd in views.viewDataMap.values) {
            assertFalse(vd.willStartAgain, vd.viewName)
            running.add(vd.viewName)
        }
        assertEquals(setOf("regularView", activity.javaClass.name), running)
        assertEquals(activity.javaClass.name, views.currentViewName)
    }

    /**
     * Auto view tracking with consent removal
     * Validate that running view is stopped when the view consent is removed
     */
    @Test
    fun autoViewTracking_consentRemoval() = runCountlyTest {
        val config = baseConfig()
        config.setRequiresConsent(true)
        config.enableAutomaticViewTracking()
        config.giveAllConsents()
        config.setEventQueueSizeToSend(1)

        val countly = initInstance(config)
        val allFeatures = ModuleConsent.validFeatureNames.toSet()

        val activity = createdActivity(Activity::class.java)
        countly.onStart(activity)

        ModuleViewsTests.validateConsentRequest(countly, 0, allFeatures)
        ModuleSessionsTests.validateSessionBeginRequest(countly, 1)
        validatePortrait(countly, 2, 4)

        validateView(countly, activity.javaClass.name, 0.0, 3, 4, true, true, TestUtils.map(), anyGeneratedId, anyGeneratedId)

        val activity2 = createdActivity(Activity::class.java)
        countly.onStart(activity2)
        validateView(countly, activity.javaClass.name, 0.0, 4, 6, false, false, TestUtils.map(), anyGeneratedId, anyGeneratedId)
        validateView(countly, activity2.javaClass.name, 0.0, 5, 6, false, true, TestUtils.map(), anyGeneratedId, anyGeneratedId)

        countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.views))
        validateView(countly, activity2.javaClass.name, 0.0, 6, 8, false, false, TestUtils.map(), anyGeneratedId, anyGeneratedId)
        ModuleViewsTests.validateConsentRequest(countly, 7, allFeatures - Countly.CountlyFeatureNames.views)

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.views))

        ModuleViewsTests.validateConsentRequest(countly, 8, allFeatures)
        TestUtils.assertQueueSizes(9, 0, countly)
    }

    /**
     * Auto view tracking with restart is disabled for manual views
     * Validate that after an auto stopped view is started and app gone to background
     * running view should stop because auto views are not affected by the disabled behavior
     */
    @Test
    fun autoViewTracking_restartDisabledForManualViews() = runCountlyTest {
        val config = baseConfig()
        config.enableAutomaticViewTracking()
        config.disableViewRestartForManualRecording()
        config.setEventQueueSizeToSend(1)

        val countly = initInstance(config)

        val activity = createdActivity(Activity::class.java)
        countly.onStart(activity)

        ModuleSessionsTests.validateSessionBeginRequest(countly, 0)
        validatePortrait(countly, 1, 3)
        validateView(countly, activity.javaClass.name, 0.0, 2, 3, true, true, TestUtils.map(), anyGeneratedId, anyGeneratedId)
        clock.advanceBy(1000)
        countly.onStop()
        ModuleSessionsTests.validateSessionEndRequest(countly, 3, 1)
        validateView(countly, activity.javaClass.name, 1.0, 4, 5, false, false, null, anyGeneratedId, anyGeneratedId)

        countly.onStart(activity)
        clock.advanceBy(1000)
        ModuleSessionsTests.validateSessionBeginRequest(countly, 5)
        validatePortrait(countly, 6, 8)

        validateView(countly, activity.javaClass.name, 0.0, 7, 8, true, true, TestUtils.map(), anyGeneratedId, anyGeneratedId)
        TestUtils.assertQueueSizes(8, 0, countly)
    }

    /**
     * Automatic view tracking: an activity that comes back without being stopped, as after a translucent activity
     * or a quick return, gets its view again, and the activity it left stops counting
     */
    @Test
    fun automaticViews_returnToActivityThatWasNotStopped() = runCountlyTest {
        val config = viewConfig(false, true, true, safeViewIDGenerator, null)
        config.setEventQueueSizeToSend(1)
        val countly = initInstance(config)

        val actA = createdActivity(Activity::class.java)
        val actB = createdActivity(Activity2::class.java)
        val a = actA.javaClass.simpleName
        val b = actB.javaClass.simpleName

        countly.dispatchScreenStarted(appScreenOf(actA))
        countly.dispatchScreenResumed(appScreenOf(actA))
        clock.advanceBy(1000)
        countly.dispatchScreenStarted(appScreenOf(actB))
        countly.dispatchScreenResumed(appScreenOf(actB))
        clock.advanceBy(1000)
        countly.dispatchScreenResumed(appScreenOf(actA))
        countly.dispatchScreenStopped(appScreenOf(actB))
        clock.advanceBy(2000)
        countly.dispatchScreenStopped(appScreenOf(actA))

        assertEquals(listOf("+$a", "-$a=1", "+$b", "-$b=1", "+$a", "-$a=2"), viewTimeline(countly))
    }

    /**
     * Automatic view tracking: an activity that resumes without having left, as after a dialog or the notification
     * shade, keeps its view
     */
    @Test
    fun automaticViews_resumeWithoutLeavingKeepsTheView() = runCountlyTest {
        val config = viewConfig(false, true, true, safeViewIDGenerator, null)
        config.setEventQueueSizeToSend(1)
        val countly = initInstance(config)

        val actA = createdActivity(Activity::class.java)
        val a = actA.javaClass.simpleName

        countly.dispatchScreenStarted(appScreenOf(actA))
        countly.dispatchScreenResumed(appScreenOf(actA))
        clock.advanceBy(1000)
        countly.dispatchScreenResumed(appScreenOf(actA))
        clock.advanceBy(1000)
        countly.dispatchScreenStopped(appScreenOf(actA))

        assertEquals(listOf("+$a", "-$a=2"), viewTimeline(countly))
    }

    /**
     * Automatic view tracking: when an activity excluded from tracking closes, the activity below it keeps its view
     */
    @Test
    fun automaticViews_excludedActivityOnTopKeepsTheViewBelow() = runCountlyTest {
        val config = viewConfig(false, true, true, safeViewIDGenerator, null)
        config.setEventQueueSizeToSend(1)
        config.setAutomaticViewTrackingExclusions(arrayOf(Activity2::class.java))
        val countly = initInstance(config)

        val actA = createdActivity(Activity::class.java)
        val actB = createdActivity(Activity2::class.java)
        val a = actA.javaClass.simpleName

        countly.dispatchScreenStarted(appScreenOf(actA))
        countly.dispatchScreenResumed(appScreenOf(actA))
        clock.advanceBy(1000)
        countly.dispatchScreenStarted(appScreenOf(actB))
        countly.dispatchScreenResumed(appScreenOf(actB))
        clock.advanceBy(1000)
        countly.dispatchScreenResumed(appScreenOf(actA))
        countly.dispatchScreenStopped(appScreenOf(actB))
        clock.advanceBy(1000)
        countly.dispatchScreenStopped(appScreenOf(actA))

        assertEquals(listOf("+$a", "-$a=3"), viewTimeline(countly))
    }

    /**
     * Automatic view tracking: an event recorded after returning to an activity that was not stopped belongs to that
     * activity's view
     */
    @Test
    fun automaticViews_eventAfterReturnBelongsToTheReturnedActivity() = runCountlyTest {
        val config = viewConfig(false, true, true, safeViewIDGenerator, null)
        config.setEventQueueSizeToSend(1)
        val countly = initInstance(config)

        val actA = createdActivity(Activity::class.java)
        val actB = createdActivity(Activity2::class.java)
        val a = actA.javaClass.simpleName

        countly.dispatchScreenStarted(appScreenOf(actA))
        countly.dispatchScreenResumed(appScreenOf(actA))
        countly.dispatchScreenStarted(appScreenOf(actB))
        countly.dispatchScreenResumed(appScreenOf(actB))
        countly.dispatchScreenResumed(appScreenOf(actA))
        countly.dispatchScreenStopped(appScreenOf(actB))
        countly.events().recordEvent("tap")

        val timeline = viewTimeline(countly)
        assertEquals("tap@$a", timeline.last())
    }

    /**
     * The activities reach the views module through the Application's callbacks: an activity's start records its
     * view, and its stop, the last one, ends it. A change of the configuration records the new orientation.
     */
    @Test
    fun automaticViews_throughTheApplicationsCallbacks() = runCountlyTest {
        val config = viewConfig(true, true, true, safeViewIDGenerator, null).setApplication(application)
        config.setEventQueueSizeToSend(1)
        val countly = initInstance(config)
        val controller = createdController(Activity2::class.java)

        controller.start().resume()
        clock.advanceBy(1000)
        application.onConfigurationChanged(Configuration(application.resources.configuration).apply { orientation = Configuration.ORIENTATION_LANDSCAPE })
        controller.pause().stop()

        assertEquals(listOf("+Activity2", "-Activity2=1"), viewTimeline(countly))
        val orientations = ModuleEventsTests.eventsInRQ(countly).filter { it.getString(Event.KEY_KEY) == InternalEvents.orientationEventKey }
        assertEquals(listOf("portrait", "landscape"), orientations.map { it.getJSONObject(Event.SEGMENTATION_KEY).getString("mode") })
    }

    /**
     * Tests that the server can disable automatic view tracking the developer enabled locally:
     * a lifecycle activity start records no view.
     */
    @Test
    fun automaticViewTracking_disabledByServer_noAutoView() = runCountlyTest {
        val countly = initWithServerSettings(ServerConfigBuilder().defaults().automaticViewTracking(false)) {
            enableManualSessionControl()
            enableAutomaticViewTracking()
            setTrackOrientationChanges(false)
        }
        val store = countly.countlyStore!!

        assertFalse(countly.moduleConfiguration!!.getAutomaticViewTrackingEnabled())
        assertEquals(0, store.getEventQueueSize())

        countly.moduleViews!!.onActivityStarted(appScreenOf(createdActivity(Activity::class.java)), 1)

        // server disabled automatic view tracking -> the activity view is not recorded
        assertEquals(0, store.getEventQueueSize())
        assertEquals(0, TestUtils.getCurrentRQ(countly).size)
    }

    /**
     * Tests the precedence "Server SBS > Developer config" for views: the developer does NOT enable
     * automatic view tracking, but the server sends avt=true, so the SDK records the activity view.
     */
    @Test
    fun automaticViewTracking_serverForceEnablesAutoView() = runCountlyTest {
        val countly = initWithServerSettings(ServerConfigBuilder().defaults().automaticViewTracking(true)) {
            enableManualSessionControl()
            setTrackOrientationChanges(false)
        }
        val store = countly.countlyStore!!

        assertTrue(countly.moduleConfiguration!!.getAutomaticViewTrackingEnabled())
        assertEquals(0, store.getEventQueueSize())

        countly.moduleViews!!.onActivityStarted(appScreenOf(createdActivity(Activity::class.java)), 1)

        // server forced automatic view tracking on even though the developer never enabled it
        assertEquals(1, store.getEventQueueSize())
    }

    /**
     * Simulate a 2 automatic activity scenario
     * Making sure that ID's are correct
     */
    @Test
    fun eventIDScenario_automaticViews() = runCountlyTest {
        val idE = TestUtils.eventIDVals
        val eKeys = TestUtils.eKeys
        var idxE = 0
        val config = baseConfig().enableAutomaticViewShortNames().enableAutomaticViewTracking()
        config.safeViewIDGenerator = safeViewIDGenerator
        config.safeEventIDGenerator = SafeIDGenerator { idE[idxE++] }
        val countly = initInstance(config)
        val store = countly.countlyStore!!
        val act = createdActivity(Activity::class.java)
        val act2 = createdActivity(Activity2::class.java)

        //no events initially
        assertEquals(0, store.getEventQueueSize())

        countly.dispatchScreenStarted(appScreenOf(act))
        //the session's begin records the orientation first, so it takes the first event ID
        assertEquals(2, store.getEventQueueSize())
        ScenarioEventIDTests.assertIDs(store, InternalEvents.orientationEventKey, idE[0], "", null, null)
        ScenarioEventIDTests.assertIDs(store, InternalEvents.viewEventKey, vals[0], null, "", null, viewStart = true)

        countly.dispatchScreenStarted(appScreenOf(act2))
        assertEquals(4, store.getEventQueueSize())
        ScenarioEventIDTests.assertIDs(store, InternalEvents.viewEventKey, vals[0], null, "", null, viewStart = false)
        ScenarioEventIDTests.assertIDs(store, InternalEvents.viewEventKey, vals[1], null, vals[0], null, viewStart = true)

        //custom event 1
        countly.events().recordEvent(eKeys[0])
        assertEquals(5, store.getEventQueueSize())
        ScenarioEventIDTests.assertIDs(store, eKeys[0], idE[1], vals[1], null, "")

        countly.dispatchScreenStopped(appScreenOf(act))
        assertEquals(5, store.getEventQueueSize())

        //internal event
        countly.events().recordEvent(InternalEvents.ratingEventKey)
        assertEquals(6, store.getEventQueueSize())
        ScenarioEventIDTests.assertIDs(store, InternalEvents.ratingEventKey, idE[2], vals[1], null, null)

        //the session's end sends the queued events, and the view ends after it
        countly.dispatchScreenStopped(appScreenOf(act2))
        assertEquals(1, store.getEventQueueSize())
        ScenarioEventIDTests.assertIDs(store, InternalEvents.viewEventKey, vals[1], null, vals[0], null, viewStart = false)

        //custom event 2
        countly.events().recordEvent(eKeys[1])
        assertEquals(2, store.getEventQueueSize())
        ScenarioEventIDTests.assertIDs(store, eKeys[1], idE[3], vals[1], null, idE[1])
    }

    /**
     * Automatic view tracking: a start without a screen, which Android's callbacks never report, records the view of
     * a "NULL ACTIVITY"
     */
    @Test
    fun automaticViews_aStartWithoutAScreenRecordsANullActivity() = runCountlyTest {
        val config = viewConfig(false, false, true, safeViewIDGenerator, null).setEventQueueSizeToSend(1)
        val countly = initInstance(config)

        countly.dispatchScreenStarted(null)
        countly.dispatchScreenStopped(null)

        assertEquals(listOf("+NULL ACTIVITY", "-NULL ACTIVITY=0"), viewTimeline(countly))
    }

    /**
     * Automatic view tracking: two activities of one class are two screens, so returning to the one that was not
     * stopped records its view again
     */
    @Test
    fun automaticViews_returnToAnotherActivityOfTheSameClass() = runCountlyTest {
        val config = viewConfig(false, true, true, safeViewIDGenerator, null)
        config.setEventQueueSizeToSend(1)
        val countly = initInstance(config)

        val first = createdActivity(Activity::class.java)
        val second = createdActivity(Activity::class.java)
        val a = first.javaClass.simpleName

        countly.dispatchScreenStarted(appScreenOf(first))
        countly.dispatchScreenResumed(appScreenOf(first))
        clock.advanceBy(1000)
        countly.dispatchScreenStarted(appScreenOf(second))
        countly.dispatchScreenResumed(appScreenOf(second))
        clock.advanceBy(1000)
        countly.dispatchScreenResumed(appScreenOf(first))
        countly.dispatchScreenStopped(appScreenOf(second))
        clock.advanceBy(2000)
        countly.dispatchScreenStopped(appScreenOf(first))

        assertEquals(listOf("+$a", "-$a=1", "+$a", "-$a=1", "+$a", "-$a=2"), viewTimeline(countly))
    }

    /**
     * Automatic view tracking: an activity that resumes before any automatic view started, as one that started before
     * the SDK was initialised, records its view
     */
    @Test
    fun automaticViews_aResumeBeforeAnyAutomaticViewRecordsItsView() = runCountlyTest {
        val config = viewConfig(false, true, true, safeViewIDGenerator, null).setEventQueueSizeToSend(1)
        val countly = initInstance(config)
        val activity = createdActivity(Activity::class.java)

        countly.dispatchScreenResumed(appScreenOf(activity))

        assertEquals(listOf("+${activity.javaClass.simpleName}"), viewTimeline(countly))
    }

    /** Automatic view tracking: each activity's view counts as a view the SDK started, "start:a", not the app's "start" */
    @Test
    fun automaticViews_countAsTheSdksViewStarts() = runCountlyTest {
        val countly = initInstance(viewConfig(false, false, true, safeViewIDGenerator, null))

        countly.dispatchScreenStarted(appScreenOf(createdActivity(Activity::class.java)))
        countly.dispatchScreenStarted(appScreenOf(createdActivity(Activity2::class.java)))

        assertEquals(2, TestUtils.usage(countly, "views", "start:a"))
        assertEquals(0, TestUtils.usage(countly, "views", "start"))
    }

    /**
     * With automatic sessions and views in the foreground, the activity's view and the session end under the old key
     * and start again under the new one.
     */
    @Test
    fun changeAppKey_automaticSessionAndViewStartAgainUnderTheNewKey() = runCountlyTest {
        validateAppKeyChangeStartsTheActivitysViewAgain(baseConfig())
    }

    /**
     * The views the app starts are not started again when the app comes back from the background, but the activity's
     * view is: it ends under the old key and starts again under the new one.
     */
    @Test
    fun changeAppKey_withoutTheRestartOfManualViews_theActivitysViewStartsAgain() = runCountlyTest {
        validateAppKeyChangeStartsTheActivitysViewAgain(baseConfig().disableViewRestartForManualRecording())
    }

    /**
     * Changes the app key of an instance from [config] with an activity in the foreground, and checks that the
     * activity's view and the session end under the old key and start again under the new one.
     */
    private fun validateAppKeyChangeStartsTheActivitysViewAgain(config: CountlyConfig) {
        val newAppKey = "new_app_key"
        val countly = initInstance(config.setTrackOrientationChanges(false).enableAutomaticViewTracking())
        val activity = createdActivity(Activity::class.java)
        val viewName = activity.javaClass.name
        countly.dispatchScreenStarted(appScreenOf(activity))

        countly.requestQueue().changeAppKey(newAppKey)
        countly.moduleRequestQueue!!.sendEventsIfNeeded(true)

        val rq = TestUtils.getCurrentRQ(countly)
        assertEquals(5, rq.size, rq.toString())
        ChangeServerUrlAndAppKeyTests.assertRequest(rq[0], TestUtils.commonAppKey, "begin_session")
        ChangeServerUrlAndAppKeyTests.assertEvents(rq[1], TestUtils.commonAppKey, "+$viewName start", "-$viewName")
        ChangeServerUrlAndAppKeyTests.assertRequest(rq[2], TestUtils.commonAppKey, "end_session")
        ChangeServerUrlAndAppKeyTests.assertRequest(rq[3], newAppKey, "begin_session")
        ChangeServerUrlAndAppKeyTests.assertEvents(rq[4], newAppKey, "+$viewName start")
    }
}

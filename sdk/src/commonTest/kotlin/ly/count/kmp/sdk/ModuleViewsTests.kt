// Tests for view tracking through the app's own calls: starting, pausing, resuming and stopping views by name and by
// ID, their segmentation and its limits, the first view of a session, the views' durations, their stop and restart as
// the app leaves and returns to the foreground, consent, and orientation events. Ported from the Countly Android SDK's
// ModuleViewsTests, with the views read from the event and request queues in place of upstream's mocked event
// provider, and a test clock in place of sleeps. Views are kept in the order they started, where upstream's order
// followed its map's hashing; the expected values follow that order. Automatic view tracking needs the screens' names,
// which only Android reports, so its cases are AutomaticViewTrackingTest's. The companion's check of a view in the
// request queue is shared with the other tests of views.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.math.roundToLong
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleViewsTests {
    private val clock = TestClock(1_700_000_000_000L)
    private val vals = TestUtils.viewIDVals
    private val viewNames = arrayOf("a", "b", "c", "e", "f", "g", "h", "i")
    private var idx = 0
    private val safeViewIDGenerator = SafeIDGenerator { vals[idx++] }

    /** A screen of the app, as the platform reports it when the app comes to the foreground. */
    private val screen = AppScreen("ly.count.kmp.sdk.Activity2", "Activity2")

    /** How many of the event queue's events [newEvents] has handed out. */
    private var readEvents = 0

    @BeforeTest
    fun setUp() {
        clock.install()
    }

    @AfterTest
    fun tearDown() {
        restoreSystemTime()
    }

    private fun TestScope.viewConfig(
        orientationTracking: Boolean,
        useShortNames: Boolean,
        automaticViewTracking: Boolean,
        generator: SafeIDGenerator?,
        globalSegm: Map<String, Any?>?,
    ): CountlyConfig = TestUtils.createViewCountlyConfig(testScheduler, orientationTracking, useShortNames, automaticViewTracking, generator, globalSegm)

    /** An instance whose event queue is sent as one request per event, with the server's [settings] in use. */
    private fun TestScope.initWithServerSettings(settings: ServerConfigBuilder): Countly {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = settings.build())
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).setEventQueueSizeToSend(1))
        runCurrent()
        return countly
    }

    /** The events [countly] queued since the last call, as upstream read them from its mocked event provider. */
    private fun newEvents(countly: Countly): List<JSONObject> {
        val events = countly.countlyStore!!.getEvents().map { JSONObject(it) }
        val fresh = events.drop(readEvents)
        readEvents = events.size
        return fresh
    }

    /** The events of every request [countly] queued, then those still in its event queue. */
    private fun allQueuedEvents(countly: Countly): List<JSONObject> =
        ModuleEventsTests.eventsInRQ(countly) + countly.countlyStore!!.getEvents().map { JSONObject(it) }

    /**
     * Checks that [events] are [size] events, and that the one at [idx] is the view event of the view [id] with
     * [segmentation] and [duration], recorded while [pvid] was the previous view's ID.
     */
    private fun validateViewEvent(events: List<JSONObject>, idx: Int, size: Int, segmentation: Map<String, Any?>, id: String, pvid: String, duration: Double = 0.0) {
        assertEquals(size, events.size, "the events: $events")
        ModuleEventsTests.validateEvent(events[idx], InternalEvents.viewEventKey, segmentation, 1, 0.0, duration, id, pvid, null, null)
    }

    /** Checks that [events] are [size] events, and that the one at [idx] is an orientation event of [mode], recorded in the view [cvid]. */
    private fun validateOrientationEvent(events: List<JSONObject>, idx: Int, size: Int, mode: String, cvid: String) {
        assertEquals(size, events.size, "the events: $events")
        ModuleEventsTests.validateEvent(events[idx], InternalEvents.orientationEventKey, TestUtils.map("mode", mode), 1, 0.0, 0.0, ModuleEventsTests.anyGeneratedId, null, cvid, null)
    }

    /** The segmentation of a view's start: [globalSegmentation], the platform's segment, "start" for the [firstView] of a session, "visit" and the [viewName]. */
    private fun viewStartSegmentation(viewName: String, firstView: Boolean, globalSegmentation: Map<String, Any?>? = null): MutableMap<String, Any?> {
        val segm = LinkedHashMap<String, Any?>()
        globalSegmentation?.let { segm.putAll(it) }
        segm["segment"] = PLATFORM_NAME
        if (firstView) {
            segm["start"] = "1"
        }
        segm["visit"] = "1"
        segm["name"] = viewName
        return segm
    }

    /** The segmentation of a view's end: [globalSegmentation], the platform's segment and the [viewName]. */
    private fun viewEndSegmentation(viewName: String, globalSegmentation: Map<String, Any?>? = null): MutableMap<String, Any?> {
        val segm = LinkedHashMap<String, Any?>()
        globalSegmentation?.let { segm.putAll(it) }
        segm["segment"] = PLATFORM_NAME
        segm["name"] = viewName
        return segm
    }

    /**
     * Make sure the random value generator matches the required pattern
     */
    @Test
    fun testSafeRandomVal() {
        val result1 = Utils.safeRandomVal(UtilsTime.wallClockMs())
        val result2 = Utils.safeRandomVal(UtilsTime.wallClockMs())

        val base64Regex = Regex("^[A-Za-z0-9+/]*={0,2}$")
        assertTrue(base64Regex.matches(result1))
        assertTrue(base64Regex.matches(result2))
        assertEquals(21, result1.length)
        assertEquals(21, result2.length)
        assertNotEquals(result1, result2)
    }

    /**
     * Make sure that no orientation events are recorded when the feature is not enabled
     */
    @Test
    fun onActivityStartedDisabledOrientationView() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, null, null))

        countly.moduleViews!!.onActivityStarted(AppScreen("a", "a", ModuleViews.ORIENTATION_PORTRAIT), 1)

        assertEquals(0, newEvents(countly).size)
        countly.halt()
    }

    /**
     * Validate that the orientation event is recorded correctly when the activity starts
     */
    @Test
    fun onActivityStartedOrientation() = runCountlyTest {
        val countly = Countly().init(viewConfig(true, false, false, null, null))
        val views = countly.moduleViews!!

        assertEquals(-1, views.currentOrientation)

        views.onActivityStarted(AppScreen("a", "a", ModuleViews.ORIENTATION_PORTRAIT), 1)

        validateOrientationEvent(newEvents(countly), 0, 1, "portrait", "")
        assertEquals(ModuleViews.ORIENTATION_PORTRAIT, views.currentOrientation)
        countly.halt()
    }

    /**
     * Validate that no orientation event is recorded with the "onConfigurationChanged" call when orientation tracking is not enabled
     */
    @Test
    fun onConfigurationChangedOrientationDisabled() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, null, null))
        val views = countly.moduleViews!!

        assertEquals(-1, views.currentOrientation)
        views.onConfigurationChanged(ModuleViews.ORIENTATION_LANDSCAPE)

        assertEquals(0, newEvents(countly).size)
        assertEquals(-1, views.currentOrientation)
        countly.halt()
    }

    /**
     * Validate that the correct orientation event is recorded with the "onConfigurationChanged" call when orientation tracking is enabled
     */
    @Test
    fun onConfigurationChangedOrientation() = runCountlyTest {
        val countly = Countly().init(viewConfig(true, true, false, null, null))
        val views = countly.moduleViews!!

        assertEquals(-1, views.currentOrientation)
        views.onConfigurationChanged(ModuleViews.ORIENTATION_LANDSCAPE)

        validateOrientationEvent(newEvents(countly), 0, 1, "landscape", "")
        assertEquals(ModuleViews.ORIENTATION_LANDSCAPE, views.currentOrientation)
        countly.halt()
    }

    /**
     * An orientation the device reports again is not recorded again, and one it changes to is
     */
    @Test
    fun onConfigurationChanged_sameOrientationIsNotRecordedAgain() = runCountlyTest {
        val countly = Countly().init(viewConfig(true, false, false, null, null))

        countly.dispatchOrientationChanged(ModuleViews.ORIENTATION_PORTRAIT)
        countly.dispatchOrientationChanged(ModuleViews.ORIENTATION_PORTRAIT)
        countly.dispatchOrientationChanged(ModuleViews.ORIENTATION_LANDSCAPE)

        val events = newEvents(countly)
        validateOrientationEvent(events, 0, 2, "portrait", "")
        validateOrientationEvent(events, 1, 2, "landscape", "")
        countly.halt()
    }

    /**
     * An orientation event needs the users consent
     */
    @Test
    fun onConfigurationChanged_withoutUsersConsentRecordsNothing() = runCountlyTest {
        val config = viewConfig(true, false, false, null, null).setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.views))
        val countly = Countly().init(config)

        countly.dispatchOrientationChanged(ModuleViews.ORIENTATION_LANDSCAPE)

        assertEquals(0, newEvents(countly).size)
        assertEquals(-1, countly.moduleViews!!.currentOrientation)
        countly.halt()
    }

    /**
     * Verify that when calling "onStop" without calling "onStart", no event is created
     * In either of the degenerate cases, there should be no view duration recorded
     */
    @Test
    fun onActivityStopped() = runCountlyTest {
        val countly = Countly().init(viewConfig(true, true, false, null, null))

        countly.moduleViews!!.onActivityStopped(0)
        countly.moduleViews!!.onActivityStopped(-1)

        assertEquals(0, newEvents(countly).size)
        countly.halt()
    }

    /**
     * Validate pure "startAutoStoppedView" flow without using segmentation
     */
    @Test
    fun recordViewNoSegm() = runCountlyTest {
        val countly = Countly().init(viewConfig(true, true, false, safeViewIDGenerator, null))

        val viewNames = arrayOf("DSD", "32", "DSD")

        countly.views().startAutoStoppedView(viewNames[0])
        // start false because session did not start
        validateViewEvent(newEvents(countly), 0, 1, viewStartSegmentation(viewNames[0], false), vals[0], "")
        clock.advanceBy(1000)

        countly.views().startAutoStoppedView(viewNames[1])
        var events = newEvents(countly)
        validateViewEvent(events, 0, 2, viewEndSegmentation(viewNames[0]), vals[0], "", duration = 1.0)
        validateViewEvent(events, 1, 2, viewStartSegmentation(viewNames[1], false), vals[1], vals[0])

        clock.advanceBy(1000)
        countly.views().startAutoStoppedView(viewNames[2])
        events = newEvents(countly)
        validateViewEvent(events, 0, 2, viewEndSegmentation(viewNames[1]), vals[1], vals[0], duration = 1.0)
        validateViewEvent(events, 1, 2, viewStartSegmentation(viewNames[2], false), vals[2], vals[1])
        countly.halt()
    }

    /**
     * Validate pure "startAutoStoppedView" flow with using segmentation
     */
    @Test
    fun recordViewWithSegm() = runCountlyTest {
        val globalSegm = TestUtils.map("aa", "11", "aagfg", "1133", "1", 123, "2", 234.0, "3", true)
        //234.0 is sent, and read back, as 234
        val sentGlobalSegm = TestUtils.map("aa", "11", "aagfg", "1133", "1", 123, "2", 234, "3", true)

        //{"name", "segment", "visit", "start", "bounce", "exit", "view", "domain", "dur"};
        val cSegm1 = TestUtils.map()
        val cSegm2 = TestUtils.map("name", "33", "segment", "33", "visit", "33", "start", "33", "donker", "mag", "big", 1337, "candy", 954.33, "calling", false)
        val cSegm3 = TestUtils.map("exit", "33", "view", "33", "domain", "33", "dur", "33", "doddnker", "m123ag", "biffg", 132_137, "cannndy", 9_534.33, "calaaling", true)

        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, globalSegm))

        val viewNames = arrayOf("DSD", "32", "DSD")

        countly.views().startAutoStoppedView(viewNames[0], cSegm1)
        // start false because session did not start
        validateViewEvent(newEvents(countly), 0, 1, viewStartSegmentation(viewNames[0], false, sentGlobalSegm), vals[0], "")
        clock.advanceBy(2000)

        countly.views().startAutoStoppedView(viewNames[1], cSegm2)
        var events = newEvents(countly)
        validateViewEvent(events, 0, 2, viewEndSegmentation(viewNames[0], sentGlobalSegm), vals[0], "", duration = 2.0)
        val segm = viewStartSegmentation(viewNames[1], false, sentGlobalSegm)
        segm.putAll(TestUtils.map("donker", "mag", "big", 1337, "candy", 954.33, "calling", false))
        validateViewEvent(events, 1, 2, segm, vals[1], vals[0])

        clock.advanceBy(1000)
        countly.views().startAutoStoppedView(viewNames[2], cSegm3)
        events = newEvents(countly)
        validateViewEvent(events, 0, 2, viewEndSegmentation(viewNames[1], sentGlobalSegm), vals[1], vals[0], duration = 1.0)
        val segm3 = viewStartSegmentation(viewNames[2], false, sentGlobalSegm)
        segm3.putAll(TestUtils.map("doddnker", "m123ag", "exit", "33", "view", "33", "domain", "33", "dur", "33", "biffg", 132_137, "cannndy", 9_534.33, "calaaling", true))
        validateViewEvent(events, 1, 2, segm3, vals[2], vals[1])
        countly.halt()
    }

    /**
     * Validate that "addSegmentationToViewWithName" and "addSegmentationToViewWithID" does not break with wrong inputs
     * Both functions are called with "null" values and "empty string"
     * The SDK should not throw null pointer exceptions
     */
    @Test
    fun addSegmentationToRunningView() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, null))

        countly.views().addSegmentationToViewWithName(null, null)
        countly.views().addSegmentationToViewWithID(null, null)

        countly.views().addSegmentationToViewWithName("", null)
        countly.views().addSegmentationToViewWithID("", null)

        countly.views().startView("a")

        countly.views().addSegmentationToViewWithName(null, null)
        countly.views().addSegmentationToViewWithID(null, null)

        countly.views().addSegmentationToViewWithName("", null)
        countly.views().addSegmentationToViewWithID("", null)

        assertEquals(1, newEvents(countly).size)
        countly.halt()
    }

    /**
     * Test if autoStoppedView segmentation is updated correctly
     */
    @Test
    fun addSegmentationToView() = runCountlyTest {
        val globalSegm = TestUtils.map("aa", "11", "aagfg", "1133")

        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, globalSegm))

        //set segmentation before starting to record the view
        countly.views().addSegmentationToViewWithName(viewNames[0], TestUtils.map("bb", "22"))

        // Start autoStoppedView
        val viewID = countly.views().startAutoStoppedView(viewNames[0])

        //make sure the first view event is recorded correctly
        validateViewEvent(newEvents(countly), 0, 1, viewStartSegmentation(viewNames[0], false, globalSegm), vals[0], "") // First view false because session did not started

        // add segmentation to it by name
        countly.views().addSegmentationToViewWithName(viewNames[0], TestUtils.map("cc1", "12", "cc2", "as"))

        //make sure we can override the previous value
        countly.views().addSegmentationToViewWithID(viewID, TestUtils.map("cc2", "as_new", "dd", "qq"))

        clock.advanceBy(2000)
        countly.views().stopViewWithName(viewNames[0])

        //make sure the second view event is correctly recorded
        val segm = viewEndSegmentation(viewNames[0], globalSegm)
        segm.putAll(TestUtils.map("cc1", "12", "cc2", "as_new", "dd", "qq"))
        validateViewEvent(newEvents(countly), 0, 1, segm, vals[0], "", duration = 2.0)
        countly.halt()
    }

    /**
     * Make sure that, when recording a view with an empty name, no event is created
     */
    @Test
    fun recordViewEmptyViewName() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, null, null))

        countly.views().startAutoStoppedView("")

        assertEquals(0, newEvents(countly).size)
        assertEquals(1, TestUtils.logCode(countly, "w710"))
        countly.halt()
    }

    /**
     * Automatic view tracking is not enabled.
     * Changing screens should not record view events
     */
    @Test
    fun noViewRecordedWithAutomaticTurnedOffActChange() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, null, null))
        val screen2 = AppScreen("ly.count.kmp.sdk.Activity3", "Activity3")

        //go from one screen to another in the expected way and then "go to background"
        countly.dispatchScreenStarted(screen)
        countly.dispatchScreenStarted(screen2)
        countly.dispatchScreenStopped(screen)
        countly.dispatchScreenStopped(screen2)

        assertEquals(0, allQueuedEvents(countly).size)
        countly.halt()
    }

    /**
     * Make sure the screens' starts and stops do not record views if automatic view tracking is disabled
     */
    @Test
    fun recordViewWithActivitiesAfterwardsAutoDisabled() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, null, null))
        val screen2 = AppScreen("ly.count.kmp.sdk.Activity3", "Activity3")

        //record a view manually and validate the it is recorded
        countly.views().startView("abcd")
        assertEquals(InternalEvents.viewEventKey, newEvents(countly).single().getString(Event.KEY_KEY))
        countly.views().stopViewWithName("abcd")
        assertEquals(2, allQueuedEvents(countly).size)

        //go from one screen to another in the expected way and then "go to background"
        countly.dispatchScreenStarted(screen)
        countly.dispatchScreenStarted(screen2)
        countly.dispatchScreenStopped(screen)
        countly.dispatchScreenStopped(screen2)

        //the end of the session sent the two events, and nothing was recorded after them
        assertEquals(2, allQueuedEvents(countly).size)
        countly.halt()
    }

    /**
     * Only single view. Making sure all ways of ending a view work
     */
    @Test
    fun validatingEventCountFromViewCalls() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, null, null))
        val store = countly.countlyStore!!

        val segm = TestUtils.map("xxx", "33", "rtt", 2)

        assertEquals(0, store.getEventQueueSize())

        countly.views().startAutoStoppedView("a") //starting a view
        assertEquals(1, store.getEventQueueSize())

        countly.views().startAutoStoppedView("b", segm) //starting a new view, stopping the previous one
        assertEquals(3, store.getEventQueueSize())

        countly.views().startView("c") //starting a new view, stopping the previous one
        assertEquals(5, store.getEventQueueSize())

        var id = countly.views().startView("d", segm) //starting a new view
        assertEquals(6, store.getEventQueueSize())

        countly.views().stopViewWithID(id)
        assertEquals(7, store.getEventQueueSize())

        id = countly.views().startView("e", segm)
        assertEquals(8, store.getEventQueueSize())

        countly.views().stopViewWithID(id, segm)
        assertEquals(9, store.getEventQueueSize())

        countly.views().startView("f")
        assertEquals(10, store.getEventQueueSize())

        countly.views().stopViewWithName("f")
        assertEquals(11, store.getEventQueueSize())

        countly.views().startView("g")
        assertEquals(12, store.getEventQueueSize())

        countly.views().stopViewWithName("g", segm)
        assertEquals(13, store.getEventQueueSize())
        countly.halt()
    }

    /**
     * Passing bad values and making sure it doesn't crash
     */
    @Test
    fun viewCallsWithBadValues() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, null, null))

        countly.views().startView(null)
        countly.views().startView("")
        countly.views().startView(null, null)
        countly.views().startView("", null)

        countly.views().startAutoStoppedView(null)
        countly.views().startAutoStoppedView("")
        countly.views().startAutoStoppedView(null, null)
        countly.views().startAutoStoppedView("", null)

        countly.views().resumeViewWithID(null)
        countly.views().resumeViewWithID("")
        countly.views().resumeViewWithID("xx")

        countly.views().pauseViewWithID(null)
        countly.views().pauseViewWithID("")
        countly.views().pauseViewWithID("zz")

        countly.views().stopViewWithID(null)
        countly.views().stopViewWithID("")
        countly.views().stopViewWithID("cc")

        countly.views().stopViewWithName(null)
        countly.views().stopViewWithName("")
        countly.views().stopViewWithName("vv")

        countly.views().setGlobalViewSegmentation(null)
        countly.views().updateGlobalViewSegmentation(null)

        assertEquals(0, newEvents(countly).size)
        countly.halt()
    }

    /**
     * Testing the start,pause,resume, stop flow
     * use ID to stop view: yes
     * start view as auto close view: no
     */
    @Test
    fun performFullViewFlowStopWithId_regularStart() = runCountlyTest {
        performFullViewFlowBase(true, false)
    }

    /**
     * Testing the start,pause,resume, stop flow
     * use ID to stop view: no
     * start view as auto close view: no
     */
    @Test
    fun performFullViewFlowStopWithName_regularStart() = runCountlyTest {
        performFullViewFlowBase(false, false)
    }

    /**
     * Coming back to the foreground restarts the views stopped in the background. Starting a view closes the running
     * auto-stopped one, so the auto-stopped view has to come back after the regular ones, or the regular view restarted
     * after it would close it at once and it would stop being tracked.
     */
    @Test
    fun backgroundAndForeground_autoStoppedViewIsRestartedAfterTheRegularOnes() = runCountlyTest {
        val ids = arrayOf("b", "a", "c", "d", "e", "f")
        var next = 0
        val countly = Countly().init(viewConfig(false, false, false, { ids[next++] }, null))
        val views = countly.moduleViews!!

        //a regular view started after an auto-stopped one would close it, so the regular view comes first
        countly.views().startView("regularView")
        countly.views().startAutoStoppedView("autoView")
        assertEquals(2, views.viewDataMap.size)

        views.onActivityStopped(0)
        views.onActivityStarted(null, 1)

        val running = HashSet<String>()
        for (vd in views.viewDataMap.values) {
            assertFalse(vd.willStartAgain, vd.viewName)
            running.add(vd.viewName)
        }
        assertEquals(setOf("autoView", "regularView"), running)
        assertEquals("autoView", views.currentViewName)
        countly.halt()
    }

    /**
     * Testing the start,pause,resume, stop flow
     * use ID to stop view: yes
     * start view as auto close view: yes
     */
    @Test
    fun performFullViewFlowStopWithId_autoCloseStart() = runCountlyTest {
        performFullViewFlowBase(true, true)
    }

    /**
     * Testing the start,pause,resume, stop flow
     * use ID to stop view: no
     * start view as auto close view: yes
     */
    @Test
    fun performFullViewFlowStopWithName_autoCloseStart() = runCountlyTest {
        performFullViewFlowBase(false, true)
    }

    private fun TestScope.performFullViewFlowBase(useID: Boolean, startAutoCloseView: Boolean) {
        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, null))

        assertEquals(0, newEvents(countly).size)

        val viewId = if (startAutoCloseView) {
            countly.views().startAutoStoppedView(viewNames[0])
        } else {
            countly.views().startView(viewNames[0])
        }
        assertEquals(vals[0], viewId)

        // start false because session did not start
        validateViewEvent(newEvents(countly), 0, 1, viewStartSegmentation(viewNames[0], false), vals[0], "")

        clock.advanceBy(1000)

        countly.views().pauseViewWithID(viewId)
        validatePausedViewInFlow(countly, viewNames[0], vals[0], null, 1.0, "")

        clock.advanceBy(1000)

        //double pause to make sure nothing happens
        countly.views().pauseViewWithID(viewId)
        assertEquals(0, newEvents(countly).size)

        countly.views().resumeViewWithID(viewId)
        assertEquals(0, newEvents(countly).size)

        clock.advanceBy(2000)

        //double resume to make sure nothing changes
        countly.views().resumeViewWithID(viewId)
        assertEquals(0, newEvents(countly).size)

        if (useID) {
            countly.views().stopViewWithID(viewId)
        } else {
            countly.views().stopViewWithName(viewNames[0])
        }
        validateViewEvent(newEvents(countly), 0, 1, viewEndSegmentation(viewNames[0]), vals[0], "", duration = 2.0)
        countly.halt()
    }

    /**
     * Test flow when having 3 views in paralell
     * use ID to stop views: no
     */
    @Test
    fun tripleViewWithName() = runCountlyTest {
        tripleViewBase(false)
    }

    /**
     * Test flow when having 3 views in paralell
     * use ID to stop views: yes
     */
    @Test
    fun trippleViewWithId() = runCountlyTest {
        tripleViewBase(true)
    }

    private fun TestScope.tripleViewBase(useID: Boolean) {
        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, null))

        assertEquals(0, newEvents(countly).size)

        // start false because session did not start
        val viewID0 = startViewInFlow(countly, viewNames[0], vals[0], null, null, false, "")

        clock.advanceBy(1000)

        //start second view
        val viewID1 = startViewInFlow(countly, viewNames[1], vals[1], null, null, false, vals[0])

        clock.advanceBy(1000)

        //start third view
        val viewID2 = startViewInFlow(countly, viewNames[2], vals[2], null, null, false, vals[1])

        clock.advanceBy(1000)

        //stop second view
        stopViewInFlow(countly, viewNames[1], viewID1, null, null, 2.0, useID, vals[1])

        //stop first view
        stopViewInFlow(countly, viewNames[0], viewID0, null, null, 3.0, useID, vals[1])

        //stop third view
        stopViewInFlow(countly, viewNames[2], viewID2, null, null, 1.0, useID, vals[1])
        countly.halt()
    }

    /** Starts the view [viewName] with [givenSegm], checks that it got [plannedViewID] and its start event, and returns its ID. */
    private fun startViewInFlow(countly: Countly, viewName: String, plannedViewID: String, givenSegm: Map<String, Any?>?, globalSegm: Map<String, Any?>?, firstView: Boolean, pvid: String): String {
        val returnedID = if (givenSegm != null) {
            countly.views().startView(viewName, givenSegm)
        } else {
            countly.views().startView(viewName)
        }
        assertEquals<String?>(plannedViewID, returnedID)

        val segm = viewStartSegmentation(viewName, firstView, globalSegm)
        if (givenSegm != null) {
            segm.putAll(givenSegm)
        }

        validateViewEvent(newEvents(countly), 0, 1, segm, plannedViewID, pvid)
        return plannedViewID
    }

    /** Checks the end event a pause of the view [viewName] recorded. */
    private fun validatePausedViewInFlow(countly: Countly, viewName: String, plannedViewID: String, globalSegm: Map<String, Any?>?, duration: Double, pvid: String) {
        val segm = viewEndSegmentation(viewName)
        if (globalSegm != null) {
            segm.putAll(globalSegm)
        }

        validateViewEvent(newEvents(countly), 0, 1, segm, plannedViewID, pvid, duration)
    }

    /** Stops the view [viewName] by its ID or by its name, with [givenSegm], and checks its end event. */
    private fun stopViewInFlow(countly: Countly, viewName: String, plannedViewID: String, givenSegm: Map<String, Any?>?, globalSegm: Map<String, Any?>?, duration: Double, stopWithID: Boolean, pvid: String) {
        val segm = viewEndSegmentation(viewName)
        if (globalSegm != null) {
            segm.putAll(globalSegm)
        }
        if (givenSegm != null) {
            segm.putAll(givenSegm)
        }

        if (stopWithID) {
            if (givenSegm != null) {
                countly.views().stopViewWithID(plannedViewID, givenSegm)
            } else {
                countly.views().stopViewWithID(plannedViewID)
            }
        } else {
            if (givenSegm != null) {
                countly.views().stopViewWithName(viewName, givenSegm)
            } else {
                countly.views().stopViewWithName(viewName)
            }
        }
        validateViewEvent(newEvents(countly), 0, 1, segm, plannedViewID, pvid, duration)
    }

    /**
     * Stop a view that has been paused
     * Use ID to stop view: yes
     */
    @Test
    fun stopPausedViewWithID() = runCountlyTest {
        stopPausedViewBase(true)
    }

    /**
     * Stop a view that has been paused
     * Use ID to stop view: no
     */
    @Test
    fun stopPausedViewWithName() = runCountlyTest {
        stopPausedViewBase(false)
    }

    private fun TestScope.stopPausedViewBase(useID: Boolean) {
        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, null))

        assertEquals(0, newEvents(countly).size)

        // start false because session did not start
        val viewID = startViewInFlow(countly, viewNames[0], vals[0], null, null, false, "")

        clock.advanceBy(1000)

        countly.views().pauseViewWithID(viewID)
        validatePausedViewInFlow(countly, viewNames[0], viewID, null, 1.0, "")

        clock.advanceBy(1000)

        stopViewInFlow(countly, viewNames[0], viewID, null, null, 0.0, useID, "")
        countly.halt()
    }

    /**
     * A view's duration is measured on the monotonic clock, which a change of the device clock does not move
     */
    @Test
    fun viewDurationOnMonotonicClock() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, null))

        val viewID = startViewInFlow(countly, viewNames[0], vals[0], null, null, false, "")
        clock.advanceBy(3000)
        //the device clock is set an hour back
        clock.nowMs -= 3_600_000L

        stopViewInFlow(countly, viewNames[0], viewID, null, null, 3.0, true, "")
        countly.halt()
    }

    /**
     * Validate that segmentation can be provided as expected
     * Use ID to stop view: yes
     * Use the "set" and not "update" segmentation call: yes
     */
    @Test
    fun recordViewsWithSegmentationWithID_setSegmentation() = runCountlyTest {
        recordViewsWithSegmentationBase(true, true)
    }

    /**
     * Validate that segmentation can be provided as expected
     * Use ID to stop view: no
     * Use the "set" and not "update" segmentation call: yes
     */
    @Test
    fun recordViewsWithSegmentationWithName_setSegmentation() = runCountlyTest {
        recordViewsWithSegmentationBase(false, true)
    }

    /**
     * Validate that segmentation can be provided as expected
     * Use ID to stop view: yes
     * Use the "set" and not "update" segmentation call: no
     */
    @Test
    fun recordViewsWithSegmentationWithID_updateSegmentation() = runCountlyTest {
        recordViewsWithSegmentationBase(true, false)
    }

    /**
     * Validate that segmentation can be provided as expected
     * Use ID to stop view: no
     * Use the "set" and not "update" segmentation call: no
     */
    @Test
    fun recordViewsWithSegmentationWithName_updateSegmentation() = runCountlyTest {
        recordViewsWithSegmentationBase(false, false)
    }

    private fun TestScope.recordViewsWithSegmentationBase(useID: Boolean, setSegmentation: Boolean) {
        var globalSegm = TestUtils.map("0", 4, "1", "v1", "long", Long.MAX_VALUE)

        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, globalSegm))

        assertEquals(0, newEvents(countly).size)

        val givenStartSegm = TestUtils.map("2", "v2")
        // start false because session did not start
        val viewID = startViewInFlow(countly, viewNames[0], vals[0], givenStartSegm, globalSegm, false, "")

        clock.advanceBy(1000)

        countly.views().pauseViewWithID(viewID)

        validatePausedViewInFlow(countly, viewNames[0], viewID, globalSegm, 1.0, "")

        clock.advanceBy(1000)

        val expectedEndSegm = LinkedHashMap<String, Any?>()

        if (!setSegmentation) {
            expectedEndSegm.putAll(globalSegm)
        }

        globalSegm = TestUtils.map("1", false, "3", 3)

        expectedEndSegm.putAll(globalSegm)

        if (setSegmentation) {
            countly.views().setGlobalViewSegmentation(globalSegm)
        } else {
            countly.views().updateGlobalViewSegmentation(globalSegm)
        }

        val givenEndSegm = TestUtils.map("4", false)

        stopViewInFlow(countly, viewNames[0], viewID, givenEndSegm, expectedEndSegm, 0.0, useID, "")
        countly.halt()
    }

    /**
     * Make sure that an "auto closed view" is closed correctly when starting another view
     */
    @Test
    fun validateStartAutoClosedView() = runCountlyTest {
        val globalSegm = TestUtils.map("0", 4, "1", "v1")

        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, globalSegm))
        val store = countly.countlyStore!!

        assertEquals(0, store.getEventQueueSize())

        countly.views().startView("a", null)

        assertEquals(1, store.getEventQueueSize())

        countly.views().startAutoStoppedView("b", null)

        assertEquals(2, store.getEventQueueSize())

        countly.views().startAutoStoppedView("c", null)

        assertEquals(4, store.getEventQueueSize())

        countly.views().startView("d", null)

        assertEquals(6, store.getEventQueueSize())
        countly.halt()
    }

    /**
     * Validating that the "stopAllViews" stops started views
     */
    @Test
    fun validateStopAllViews() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, null))
        val store = countly.countlyStore!!

        assertEquals(0, store.getEventQueueSize())

        countly.views().startView("a", null)

        assertEquals(1, store.getEventQueueSize())

        countly.views().stopAllViews(null)

        assertEquals(2, store.getEventQueueSize())

        countly.views().startAutoStoppedView("b", null)

        assertEquals(3, store.getEventQueueSize())

        countly.views().stopAllViews(null)

        assertEquals(4, store.getEventQueueSize())

        countly.views().startView("c", null)
        countly.views().startAutoStoppedView("d", null)

        assertEquals(6, store.getEventQueueSize())

        countly.views().stopAllViews(null)

        assertEquals(8, store.getEventQueueSize())
        countly.halt()
    }

    @Test
    fun validateSegmentationPrecedence() = runCountlyTest {
        val globalSegm = TestUtils.map("xx", 1, "yy", 2)

        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, globalSegm))

        val viewSegm = TestUtils.map("yy", 3, "zz", 4)

        countly.views().startView("a", viewSegm)

        // start false because session did not start
        val segm = viewStartSegmentation("a", false)
        segm.putAll(TestUtils.map("xx", 1, "yy", 3, "zz", 4))

        validateViewEvent(newEvents(countly), 0, 1, segm, vals[0], "")

        countly.views().stopViewWithID(vals[0], viewSegm)
        val endSegm = viewEndSegmentation("a")
        endSegm.putAll(TestUtils.map("xx", 1, "yy", 3, "zz", 4))

        validateViewEvent(newEvents(countly), 0, 1, endSegm, vals[0], "")
        countly.halt()
    }

    @Test
    fun overridingViewProtectedSegmentation() = runCountlyTest {
        val globalSegm = TestUtils.map("name", 999, "visit", 999, "start", 999, "segment", 999)

        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, globalSegm))

        countly.views().startView("a", globalSegm)

        // start false because session did not start
        validateViewEvent(newEvents(countly), 0, 1, viewStartSegmentation("a", false), vals[0], "")

        countly.views().startView("b", globalSegm)

        validateViewEvent(newEvents(countly), 0, 1, viewStartSegmentation("b", false), vals[1], vals[0])
        countly.halt()
    }

    private fun TestScope.clearFirstViewFlagSessionEndBase(manualSessions: Boolean) {
        val config = viewConfig(false, false, false, safeViewIDGenerator, null)
        config.setEventQueueSizeToSend(1)
        if (manualSessions) {
            config.enableManualSessionControl()
        }
        val countly = Countly().init(config)
        TestUtils.assertQueueSizes(0, 0, countly)

        countly.views().startView("a", null)
        // start false because session did not start
        validateView(countly, "a", 0.0, 0, 1, false, true, null, vals[0], "")

        if (manualSessions) {
            countly.sessions().beginSession()
        } else {
            countly.dispatchScreenStarted(screen)
        }

        ModuleSessionsTests.validateSessionBeginRequest(countly, 1)

        countly.views().startView("b", null)
        validateView(countly, "b", 0.0, 2, 3, true, true, null, vals[1], vals[0])
        clock.advanceBy(1000)

        var lastViewIdx = 4
        if (manualSessions) {
            countly.sessions().endSession()
        } else {
            countly.dispatchScreenStopped(screen)
            lastViewIdx = 6
            //in this situation we would stop all views, in the order they started
            validateView(countly, "a", 1.0, 4, 6, false, false, null, vals[0], vals[0])
            validateView(countly, "b", 1.0, 5, 6, false, false, null, vals[1], vals[0])
        }

        ModuleSessionsTests.validateSessionEndRequest(countly, 3, 1)
        countly.views().startView("c", null)
        validateView(countly, "c", 0.0, lastViewIdx, lastViewIdx + 1, false, true, null, vals[2], vals[1])
        countly.halt()
    }

    @Test
    fun clearFirstViewFlagSessionEndManual() = runCountlyTest {
        clearFirstViewFlagSessionEndBase(true)
    }

    @Test
    fun clearFirstViewFlagSessionEndAutomatic() = runCountlyTest {
        clearFirstViewFlagSessionEndBase(false)
    }

    @Test
    fun clearFirstViewFlagSessionConsentRemoved() = runCountlyTest {
        val config = viewConfig(false, false, false, safeViewIDGenerator, null)
        config.setRequiresConsent(true)
        config.setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.views))
        config.setEventQueueSizeToSend(1)
        val countly = Countly().init(config)

        countly.views().startView("a", null)

        // 0 is consent request
        validateConsentRequest(countly, 0, setOf(Countly.CountlyFeatureNames.views))
        TestUtils.validateRequest(countly, TestUtils.commonDeviceId, mapOf("location" to ""), 1)
        // start false because session did not start
        validateView(countly, "a", 0.0, 2, 3, false, true, null, vals[0], "")

        //nothing should happen when session consent is given
        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.sessions))
        countly.views().startView("b", null)

        validateConsentRequest(countly, 3, setOf(Countly.CountlyFeatureNames.views, Countly.CountlyFeatureNames.sessions))
        validateView(countly, "b", 0.0, 4, 5, false, true, null, vals[1], vals[0])

        //internal flag should be reset whens session consent is removed
        countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.sessions))
        validateConsentRequest(countly, 5, setOf(Countly.CountlyFeatureNames.views))

        countly.views().startView("c", null)
        // start false because session did not start
        validateView(countly, "c", 0.0, 6, 7, false, true, null, vals[2], vals[1])
        countly.halt()
    }

    /**
     * A removed sessions consent ends the running session, and the next view is the first one of the next session
     */
    @Test
    fun firstViewFlag_sessionsConsentRemovedWhileASessionRuns() = runCountlyTest {
        val config = viewConfig(false, false, false, safeViewIDGenerator, null)
        config.setRequiresConsent(true)
        config.setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.views, Countly.CountlyFeatureNames.sessions))
        config.enableManualSessionControl()
        config.setEventQueueSizeToSend(1)
        val countly = Countly().init(config)

        countly.sessions().beginSession()
        countly.views().startView("a", null)
        validateView(countly, "a", 0.0, 3, 4, true, true, null, vals[0], "")

        countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.sessions))
        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.sessions))
        countly.sessions().beginSession()
        countly.views().startView("b", null)

        val rq = TestUtils.getCurrentRQ(countly)
        validateView(countly, "b", 0.0, rq.size - 1, rq.size, true, true, null, vals[1], vals[0])
        countly.halt()
    }

    /**
     * Validate that max segmentation values clips the last two values of the
     * global segmentation
     */
    @Test
    fun internalLimits_setGlobalSegmentation_maxSegmentationValues() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.sdkInternalLimits.setMaxSegmentationValues(2)
        config.setEventQueueSizeToSend(1)
        config.setGlobalViewSegmentation(TestUtils.map("a", 1, "b", 2, "c", 3, "d", 4, "e", 5))

        val countly = Countly().init(config)
        countly.views().startView("a")
        // start false because session did not start
        val viewStartSegm = viewStartSegmentation("a", false, TestUtils.map("d", 4, "e", 5))
        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.viewEventKey, viewStartSegm, 1, 0.0, 0.0, idx = 0)
        countly.halt()
    }

    /**
     * Validate that max segmentation values clips the first values of the view's segmentation
     */
    @Test
    fun internalLimits_startEvent_maxSegmentationValues() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.sdkInternalLimits.setMaxSegmentationValues(2)
        config.setEventQueueSizeToSend(1)

        val countly = Countly().init(config)
        countly.views().startView("a", TestUtils.map("d", 4, "e", 5, "f", 6))
        // start false because session did not start
        val viewStartSegm = viewStartSegmentation("a", false, TestUtils.map("f", 6, "e", 5))
        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.viewEventKey, viewStartSegm, 1, 0.0, 0.0, idx = 0)
        countly.halt()
    }

    /**
     * Validate that max segmentation values clips the last two values of the
     * global segmentation
     * Also validate that the global segmentation is updated correctly
     * when the view is stopped
     * "setGlobalViewSegmentation" call from the views interface is used
     */
    @Test
    fun internalLimits_setGlobalSegmentation_maxSegmentationValues_interface() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.sdkInternalLimits.setMaxSegmentationValues(2)
        config.setEventQueueSizeToSend(1)

        val countly = Countly().init(config)
        countly.views().startView("a")
        // start false because session did not start
        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.viewEventKey, viewStartSegmentation("a", false), 1, 0.0, 0.0, idx = 0)

        countly.views().setGlobalViewSegmentation(TestUtils.map("a", 1, "b", 2, "c", 3, "d", 4, "e", 5))
        countly.views().stopViewWithName("a")
        val viewEndSegm = viewEndSegmentation("a", TestUtils.map("d", 4, "e", 5))
        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.viewEventKey, viewEndSegm, 1, 0.0, 0.0, idx = 1)
        countly.halt()
    }

    /**
     * Validate that max segmentation values clips the last two values of the
     * global segmentation with server config
     * Also validate that the global segmentation is updated correctly
     * when the view is stopped
     * "setGlobalViewSegmentation" call from the views interface is used
     */
    @Test
    fun serverConfig_setGlobalSegmentation_maxSegmentationValues_interface() = runCountlyTest {
        val countly = initWithServerSettings(ServerConfigBuilder().segmentationValuesLimit(2))

        countly.views().startView("a")
        // start false because session did not start
        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.viewEventKey, viewStartSegmentation("a", false), 1, 0.0, 0.0, idx = 0)

        countly.views().setGlobalViewSegmentation(TestUtils.map("a", 1, "b", 2, "c", 3, "d", 4, "e", 5))
        countly.views().stopViewWithName("a")
        val viewEndSegm = viewEndSegmentation("a", TestUtils.map("d", 4, "e", 5))
        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.viewEventKey, viewEndSegm, 1, 0.0, 0.0, idx = 1)
        countly.halt()
    }

    /**
     * global seg : avu=4, avi=v1 after truncation: av=v1
     * Test the truncation of view name and segmentation keys
     * key length: 2
     * Global view segmentation values will be truncated and merged to one because they have same start
     * View name also will be truncated to expected name "VI"
     * On stop view, global segmentation will not be overridden by the given segmentation after truncation
     * on stop seg: satalite=hoho, avu=25 after truncation: sa=hoho, av=v1
     * None of the countly view segmentation keys will be truncated nor overridden
     */
    @Test
    fun internalLimit_recordViewsWithSegmentation() = runCountlyTest {
        val globalSegm = TestUtils.map("avu", 4, "avi", "v1")

        val config = viewConfig(false, false, false, safeViewIDGenerator, globalSegm)
        config.sdkInternalLimits.setMaxKeyLength(2)
        config.setEventQueueSizeToSend(1)
        val countly = Countly().init(config)

        val viewID = countly.views().startView("VIEW", TestUtils.map("sop", 4))

        // start false because session did not start
        validateView(countly, "VI", 0.0, 0, 1, false, true, TestUtils.map("av", "v1", "so", 4), "idv1", "")

        countly.views().setGlobalViewSegmentation(TestUtils.map("sunburn", true, "sunflower", "huh"))

        countly.views().stopViewWithID(viewID, TestUtils.map("satellite", "hoho", "avu", 25))
        validateView(countly, "VI", 0.0, 1, 2, false, false, TestUtils.map("av", 25, "sa", "hoho", "su", "huh"), "idv1", "")
        countly.halt()
    }

    /**
     * global seg : avu=4, avi=v1 after truncation: av=v1
     * Test the truncation of view name and segmentation keys and values
     * key length: 2
     * value size: 2
     * segment values: 4
     * Keys that truncate to the same key keep the value of the last of them, at the place of the first, and the
     * segment count drops the first entries. At the start the view's own five keys become four, and with the global
     * one in front of them the global one is dropped. At the end the global value is in front of the four given ones
     * and is dropped.
     */
    @Test
    fun internalLimit_recordViewsWithSegmentation_maxValueSize() = runCountlyTest {
        val globalSegm = TestUtils.map("avu", 4, "avi", "v1")

        val config = viewConfig(false, false, false, safeViewIDGenerator, globalSegm)
        config.sdkInternalLimits.setMaxKeyLength(2).setMaxValueSize(2).setMaxSegmentationValues(4)
        config.setEventQueueSizeToSend(1)
        val countly = Countly().init(config)

        val givenStartSegm = TestUtils.map("sop", 4, "sophie", "macaroni", "dont", "give_up", "i_wish", "i_could", "you", "would")
        val viewID = countly.views().startView("VIEW", givenStartSegm)

        // start false because session did not start
        validateView(countly, "VI", 0.0, 0, 1, false, true, TestUtils.map("so", "ma", "do", "gi", "i_", "i_", "yo", "wo"), "idv1", "")

        countly.views().setGlobalViewSegmentation(TestUtils.map("go", 45, "gone", 567.78f))

        val endSegm = TestUtils.map("satellite", "hoho", "avu", 25, "hara", true, "happy_life", false, "nope", 123)
        countly.views().stopViewWithID(viewID, endSegm)

        validateView(countly, "VI", 0.0, 1, 2, false, false, TestUtils.map("sa", "ho", "av", 25, "ha", false, "no", 123), "idv1", "")
        countly.halt()
    }

    /**
     * "startView" with Array segmentations
     * Validate that all primitive types arrays are successfully recorded, and arrays of other values whose elements
     * are all primitive ones too
     */
    @Test
    fun startView_validateSupportedArrays() = runCountlyTest {
        val arr = intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val arrB = booleanArrayOf(true, false, true, false, true, false, true, false, true, false)
        val arrS = arrayOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10")
        val arrL = longArrayOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrD = doubleArrayOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrLO = arrayOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrDO = arrayOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrBO = arrayOf(true, false)
        val arrIO = arrayOf(Int.MAX_VALUE, Int.MIN_VALUE)
        val arrObj = arrayOf<Any>("1", 1, 1.1, true, 1.1f, Long.MAX_VALUE)
        val arrObjStr = arrayOf<Any>("1", "1", "1.1d", "true", "1.1f", "Long.MAX_VALUE")

        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).setEventQueueSizeToSend(1))

        val segmentation = TestUtils.map(
            "arr", arr,
            "arrB", arrB,
            "arrS", arrS,
            "arrL", arrL,
            "arrD", arrD,
            "arrLO", arrLO,
            "arrDO", arrDO,
            "arrBO", arrBO,
            "arrIO", arrIO,
            "arrObj", arrObj,
            "arrObjStr", arrObjStr,
        )

        countly.views().startView("test", segmentation)

        // start false because session did not start
        val expectedSegmentation = viewStartSegmentation("test", false)
        expectedSegmentation.putAll(
            TestUtils.map(
                "arr", JSONArray(array = arr),
                "arrB", JSONArray(array = arrB),
                "arrS", JSONArray(array = arrS),
                "arrL", JSONArray(array = arrL),
                "arrD", JSONArray(array = arrD),
                "arrLO", JSONArray(array = arrLO),
                "arrDO", JSONArray(array = arrDO),
                "arrBO", JSONArray(array = arrBO),
                "arrIO", JSONArray(array = arrIO),
                //the float is read back as the double it prints as
                "arrObj", JSONArray(listOf("1", 1, 1.1, true, 1.1, Long.MAX_VALUE)),
                "arrObjStr", JSONArray(array = arrObjStr),
            ),
        )

        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.viewEventKey, expectedSegmentation, idx = 0)
        countly.halt()
    }

    /**
     * "startView" with List segmentations
     * Validate that all primitive types Lists are successfully recorded
     * And that a List of values which are all primitive ones is recorded too
     */
    @Test
    fun startView_validateSupportedLists() = runCountlyTest {
        val arr = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val arrB = listOf(true, false, true, false, true, false, true, false, true, false)
        val arrS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10")
        val arrLO = listOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrDO = listOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrBO = listOf(true, false)
        val arrIO = listOf(Int.MAX_VALUE, Int.MIN_VALUE)
        val arrObj = listOf<Any>("1", 1, 1.1, true, Long.MAX_VALUE)
        val arrObjStr = listOf<Any>("1", "1", "1.1d", "true", "Long.MAX_VALUE")

        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).setEventQueueSizeToSend(1))

        // Create segmentation using maps with lists
        val segmentation = TestUtils.map(
            "arr", arr,
            "arrB", arrB,
            "arrS", arrS,
            "arrLO", arrLO,
            "arrDO", arrDO,
            "arrBO", arrBO,
            "arrIO", arrIO,
            "arrObj", arrObj,
            "arrObjStr", arrObjStr,
        )

        countly.views().startView("test", segmentation)

        // start false because session did not start
        val expectedSegmentation = viewStartSegmentation("test", false)
        // Prepare expected segmentation with JSONArrays
        expectedSegmentation.putAll(
            TestUtils.map(
                "arr", JSONArray(arr),
                "arrB", JSONArray(arrB),
                "arrS", JSONArray(arrS),
                "arrLO", JSONArray(arrLO),
                "arrDO", JSONArray(arrDO),
                "arrBO", JSONArray(arrBO),
                "arrIO", JSONArray(arrIO),
                "arrObjStr", JSONArray(arrObjStr),
                "arrObj", JSONArray(arrObj),
            ),
        )

        // Validate the recorded event with expected segmentation
        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.viewEventKey, expectedSegmentation, idx = 0)
        countly.halt()
    }

    /**
     * "startView" with JSONArray segmentations
     * Validate that JSONArrays whose values are only primitive types are successfully recorded
     */
    @Test
    fun startView_validateSupportedJSONArrays() = runCountlyTest {
        val arr = JSONArray(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10))
        val arrB = JSONArray(listOf(true, false, true, false, true, false, true, false, true, false))
        val arrS = JSONArray(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10"))
        val arrL = JSONArray(listOf(Long.MAX_VALUE, Long.MIN_VALUE))
        val arrD = JSONArray(listOf(Double.MAX_VALUE, Double.MIN_VALUE))
        val arrBO = JSONArray(listOf(true, false))
        val arrIO = JSONArray(listOf(Int.MAX_VALUE, Int.MIN_VALUE))
        val arrObj = JSONArray(listOf("1", 1, 1.1, true, Long.MAX_VALUE))

        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).setEventQueueSizeToSend(1))

        val segmentation = TestUtils.map(
            "arr", arr,
            "arrB", arrB,
            "arrS", arrS,
            "arrL", arrL,
            "arrD", arrD,
            "arrBO", arrBO,
            "arrIO", arrIO,
            "arrObj", arrObj,
        )

        countly.views().startView("test", segmentation)

        // start false because session did not start
        val expectedSegmentation = viewStartSegmentation("test", false)
        expectedSegmentation.putAll(segmentation)

        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.viewEventKey, expectedSegmentation, idx = 0)
        countly.halt()
    }

    /**
     * "startView" with invalid data types
     * Validate that unsupported data types are not recorded
     */
    @Test
    fun startView_unsupportedDataTypesSegmentation() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.safeViewIDGenerator = TestUtils.incrementalViewIdGenerator()
        config.safeEventIDGenerator = TestUtils.incrementalEventIdGenerator()
        config.setEventQueueSizeToSend(1)
        val countly = Countly().init(config)

        val segmentation = TestUtils.map(
            "a", TestUtils.map(),
            "b", JSONObject(),
            "c", Any(),
            "d", emptySet<Any>(),
            "e", ModuleLog(),
        )

        countly.views().startView("test", segmentation)

        // start false because session did not start
        validateView(countly, "test", 0.0, 0, 1, false, true, null, "idv1", "")
        countly.halt()
    }

    /** The scenario config of upstream's restart cases: incremental view and event IDs, with the app shown in portrait. */
    private fun TestScope.restartScenarioConfig(): CountlyConfig {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.enableAutomaticViewShortNames()
        config.safeViewIDGenerator = TestUtils.incrementalViewIdGenerator()
        config.safeEventIDGenerator = TestUtils.incrementalEventIdGenerator()
        config.orientationOverride = ModuleViews.ORIENTATION_PORTRAIT
        config.setEventQueueSizeToSend(1)
        return config
    }

    /** Checks that request [idx] of the [size] requests [countly] queued is the portrait orientation event [id], recorded in the view [cvid]. */
    private fun validateOrientationRequest(countly: Countly, idx: Int, size: Int, id: String, cvid: String) {
        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.orientationEventKey, TestUtils.map("mode", "portrait"), id = id, cvid = cvid, idx = idx, rqCount = size)
    }

    /**
     * "startView" with bg/fg switch case
     * - Validate that after an auto stopped view is started and app gone to background
     * running view should stop and send a stop view request
     * - After coming from the background to foreground the stopped view should start again
     * - When we stop the view it should be removed from the cached views
     */
    @Test
    fun startView_restartAfterActivityComesFromForeground() = runCountlyTest {
        val config = restartScenarioConfig()
        config.setGlobalViewSegmentation(TestUtils.map("try", "this", "maybe", false))
        val countly = Countly().init(config)

        val segmentation = TestUtils.map(
            "a", "a",
            "b", 55,
            "c", JSONArray(listOf("aa", "asd", "ad8")),
            "d", true,
        )

        TestUtils.assertQueueSizes(0, 0, countly)

        countly.dispatchScreenStarted(screen)
        countly.views().startView("test", segmentation)

        val expectedSegmentation = LinkedHashMap(segmentation)
        expectedSegmentation["try"] = "this"
        expectedSegmentation["maybe"] = false

        ModuleSessionsTests.validateSessionBeginRequest(countly, 0)
        validateOrientationRequest(countly, 1, 3, "ide1", "")
        validateView(countly, "test", 0.0, 2, 3, true, true, expectedSegmentation, "idv1", "")

        clock.advanceBy(1000)

        countly.dispatchScreenStopped(screen)
        ModuleSessionsTests.validateSessionEndRequest(countly, 3, 1)
        validateView(countly, "test", 1.0, 4, 5, false, false, TestUtils.map("try", "this", "maybe", false), "idv1", "")

        countly.dispatchScreenStarted(screen)

        ModuleSessionsTests.validateSessionBeginRequest(countly, 5)
        validateOrientationRequest(countly, 6, 8, "ide2", "idv1")
        validateView(countly, "test", 0.0, 7, 8, true, true, TestUtils.map("try", "this", "maybe", false), "idv2", "idv1")

        clock.advanceBy(1000)

        countly.views().stopViewWithName("test")
        validateView(countly, "test", 1.0, 8, 9, false, false, TestUtils.map("try", "this", "maybe", false), "idv2", "idv1")
        countly.dispatchScreenStopped(screen)

        ModuleSessionsTests.validateSessionEndRequest(countly, 9, 1)
        TestUtils.assertQueueSizes(10, 0, countly)
        countly.halt()
    }

    /**
     * "startView" with bg/fg switch case
     * - Validate that after an auto stopped view is started and app gone to background
     * running view should stop and send a stop view request
     * - After coming from the background to foreground the stopped view should start again,
     * and it should contain the previous segmentation
     * - When we stop the view it should be removed from the cached views
     */
    @Test
    fun startView_restartAfterActivityComesFromForeground_copyPreviousSegmentation() = runCountlyTest {
        val config = restartScenarioConfig()
        config.setGlobalViewSegmentation(TestUtils.map("try", "this", "maybe", false))
        val countly = Countly().init(config)

        val segmentation = TestUtils.map(
            "a", "a",
            "b", 55,
            "c", JSONArray(listOf("aa", "asd", "ad8")),
            "d", true,
        )

        TestUtils.assertQueueSizes(0, 0, countly)

        countly.dispatchScreenStarted(screen)
        countly.views().startView("test", segmentation)

        countly.views().addSegmentationToViewWithName("test", TestUtils.map("yama", "de", "kuda", "sai"))

        val expectedSegmentation = LinkedHashMap(segmentation)
        expectedSegmentation["try"] = "this"
        expectedSegmentation["maybe"] = false

        ModuleSessionsTests.validateSessionBeginRequest(countly, 0)
        validateOrientationRequest(countly, 1, 3, "ide1", "")
        validateView(countly, "test", 0.0, 2, 3, true, true, expectedSegmentation, "idv1", "")

        clock.advanceBy(1000)

        countly.dispatchScreenStopped(screen)
        ModuleSessionsTests.validateSessionEndRequest(countly, 3, 1)
        validateView(countly, "test", 1.0, 4, 5, false, false, TestUtils.map("try", "this", "maybe", false, "yama", "de", "kuda", "sai"), "idv1", "")

        countly.dispatchScreenStarted(screen)

        ModuleSessionsTests.validateSessionBeginRequest(countly, 5)
        validateOrientationRequest(countly, 6, 8, "ide2", "idv1")
        validateView(countly, "test", 0.0, 7, 8, true, true, TestUtils.map("try", "this", "maybe", false, "yama", "de", "kuda", "sai"), "idv2", "idv1")
        TestUtils.assertQueueSizes(8, 0, countly)
        countly.halt()
    }

    /**
     * "startView" with enabled view name recording
     * Validate that the previous view name is recorded when a new view is started
     */
    @Test
    fun recordView_previousViewName() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.experimental.enablePreviousNameRecording()
        config.setEventQueueSizeToSend(1)

        val countly = Countly().init(config)

        countly.views().startView("test")
        // start false because session did not start
        validateView(countly, "test", 0.0, 0, 1, false, true, TestUtils.map(), ModuleEventsTests.anyGeneratedId, ModuleEventsTests.anyGeneratedId, "")

        countly.views().startView("test2")
        validateView(countly, "test2", 0.0, 1, 2, false, true, TestUtils.map(), ModuleEventsTests.anyGeneratedId, ModuleEventsTests.anyGeneratedId, "test")
        countly.halt()
    }

    /**
     * "startView" with consent removal
     * Validate that all running views are stopped when the view consent is removed, in the order they started
     */
    @Test
    fun startView_consentRemoval() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.setRequiresConsent(true)
        config.giveAllConsents()
        config.setEventQueueSizeToSend(1)

        val countly = Countly().init(config)
        val allFeatures = ModuleConsent.validFeatureNames.toSet()
        val anyId = ModuleEventsTests.anyGeneratedId

        countly.views().startView("test")
        validateConsentRequest(countly, 0, allFeatures)
        // start false because session did not start
        validateView(countly, "test", 0.0, 1, 2, false, true, TestUtils.map(), anyId, anyId)

        countly.views().startView("test2")
        validateView(countly, "test2", 0.0, 2, 3, false, true, TestUtils.map(), anyId, anyId)

        countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.views))
        validateView(countly, "test", 0.0, 3, 6, false, false, TestUtils.map(), anyId, anyId)
        validateView(countly, "test2", 0.0, 4, 6, false, false, TestUtils.map(), anyId, anyId)
        validateConsentRequest(countly, 5, allFeatures - Countly.CountlyFeatureNames.views)

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.views))
        validateConsentRequest(countly, 6, allFeatures)
        assertEquals(7, TestUtils.getCurrentRQ(countly).size)
        countly.halt()
    }

    /**
     * "startAutoStoppedView" with consent removal
     * Validate that running view is stopped when the view consent is removed
     */
    @Test
    fun startAutoStoppedView_consentRemoval() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.setRequiresConsent(true)
        config.giveAllConsents()
        config.setEventQueueSizeToSend(1)

        val countly = Countly().init(config)
        val allFeatures = ModuleConsent.validFeatureNames.toSet()
        val anyId = ModuleEventsTests.anyGeneratedId

        countly.views().startAutoStoppedView("test")
        validateConsentRequest(countly, 0, allFeatures)
        // start false because session did not start
        validateView(countly, "test", 0.0, 1, 2, false, true, TestUtils.map(), anyId, anyId)

        countly.views().startAutoStoppedView("test2")
        validateView(countly, "test", 0.0, 2, 4, false, false, TestUtils.map(), anyId, anyId)
        validateView(countly, "test2", 0.0, 3, 4, false, true, TestUtils.map(), anyId, anyId)

        countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.views))
        validateView(countly, "test2", 0.0, 4, 6, false, false, TestUtils.map(), anyId, anyId)
        validateConsentRequest(countly, 5, allFeatures - Countly.CountlyFeatureNames.views)

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.views))
        validateConsentRequest(countly, 6, allFeatures)
        assertEquals(7, TestUtils.getCurrentRQ(countly).size)
        countly.halt()
    }

    /**
     * "startView" and "startAutoStoppedView" with start parameter,
     * start parameter is only added to the first view of a session
     */
    @Test
    fun startView_firstViewsInSessions() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.setTrackOrientationChanges(false)
        config.enableManualSessionControl()
        config.setEventQueueSizeToSend(1)

        val countly = Countly().init(config)
        val anyId = ModuleEventsTests.anyGeneratedId

        countly.views().startAutoStoppedView("test")
        // start false because session did not start
        validateView(countly, "test", 0.0, 0, 1, false, true, TestUtils.map(), anyId, anyId)

        countly.sessions().beginSession()
        clock.advanceBy(2000)

        ModuleSessionsTests.validateSessionBeginRequest(countly, 1)
        countly.views().startAutoStoppedView("test2")
        validateView(countly, "test", 2.0, 2, 4, false, false, TestUtils.map(), anyId, anyId)
        validateView(countly, "test2", 0.0, 3, 4, true, true, TestUtils.map(), anyId, anyId)

        countly.sessions().endSession()
        ModuleSessionsTests.validateSessionEndRequest(countly, 4, 2)

        countly.views().startView("test3")
        validateView(countly, "test2", 0.0, 5, 7, false, false, TestUtils.map(), anyId, anyId)
        validateView(countly, "test3", 0.0, 6, 7, false, true, TestUtils.map(), anyId, anyId)
        countly.sessions().beginSession()
        ModuleSessionsTests.validateSessionBeginRequest(countly, 7)
        countly.views().startAutoStoppedView("test4")
        validateView(countly, "test4", 0.0, 8, 9, true, true, TestUtils.map(), anyId, anyId)
        countly.halt()
    }

    /**
     * "startView" with bg/fg switch case
     * - Validate that after an auto stopped view is started and app gone to background
     * running view should not stop because behavior is disabled
     * - After coming from the background to foreground no view should be started because behavior is disabled
     */
    @Test
    fun startView_restartAfterActivityComesFromForeground_behaviorDisabled() = runCountlyTest {
        val config = restartScenarioConfig()
        config.disableViewRestartForManualRecording()
        val countly = Countly().init(config)

        TestUtils.assertQueueSizes(0, 0, countly)

        countly.dispatchScreenStarted(screen)
        countly.views().startView("test")

        ModuleSessionsTests.validateSessionBeginRequest(countly, 0)
        validateOrientationRequest(countly, 1, 3, "ide1", "")
        validateView(countly, "test", 0.0, 2, 3, true, true, null, "idv1", "")

        clock.advanceBy(1000)

        countly.dispatchScreenStopped(screen)
        ModuleSessionsTests.validateSessionEndRequest(countly, 3, 1)
        clock.advanceBy(1000)
        countly.dispatchScreenStarted(screen)

        ModuleSessionsTests.validateSessionBeginRequest(countly, 4)
        validateOrientationRequest(countly, 5, 6, "ide2", "idv1")

        clock.advanceBy(1000)

        countly.views().stopViewWithName("test")
        validateView(countly, "test", 3.0, 6, 7, false, false, null, "idv1", "")
        countly.dispatchScreenStopped(screen)

        ModuleSessionsTests.validateSessionEndRequest(countly, 7, 1)
        TestUtils.assertQueueSizes(8, 0, countly)
        countly.halt()
    }

    /**
     * "startView" with a bg/fg switch
     * - Validate that the ID returned by "startView" still resolves after the view was closed on background
     * and reopened on foreground under a new ID
     * - Validate that "stopViewWithID" with that ID closes the view instead of being ignored
     * - Validate that no ID of a stopped view is kept around
     */
    @Test
    fun startView_viewIDResolvesAfterBackgroundForeground() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.setEventQueueSizeToSend(1)

        val countly = Countly().init(config)
        val views = countly.moduleViews!!

        countly.dispatchScreenStarted(screen)

        val viewID = countly.views().startView("test")!!
        assertTrue(views.viewDataMap.containsKey(viewID))

        countly.dispatchScreenStopped(screen)
        countly.dispatchScreenStarted(screen)

        val currentViewID = views.currentIDFor(viewID)
        assertNotEquals(viewID, currentViewID)
        assertTrue(views.viewDataMap.containsKey(currentViewID))
        assertFalse(views.viewDataMap.containsKey(viewID))

        countly.views().stopViewWithID(viewID)

        assertTrue(views.viewDataMap.isEmpty())
        assertTrue(views.restartedViewIDs.isEmpty())
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /**
     * An ID handed out before two trips to the background resolves to the view's ID after both
     */
    @Test
    fun startView_viewIDResolvesAfterTwoBackgroundTrips() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.safeViewIDGenerator = TestUtils.incrementalViewIdGenerator()
        val countly = Countly().init(config)
        val views = countly.moduleViews!!

        countly.dispatchScreenStarted(screen)
        val viewID = countly.views().startView("test")!!

        countly.dispatchScreenStopped(screen)
        countly.dispatchScreenStarted(screen)
        countly.dispatchScreenStopped(screen)
        countly.dispatchScreenStarted(screen)

        assertEquals("idv3", views.currentIDFor(viewID))
        assertEquals("idv3", views.currentIDFor("idv2"))
        assertEquals(setOf("idv3"), views.viewDataMap.keys)

        countly.views().stopViewWithID(viewID)
        assertTrue(views.viewDataMap.isEmpty())
        assertTrue(views.restartedViewIDs.isEmpty())
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /**
     * The session's begin records the orientation the app is shown in, even when it did not change, and an
     * unknown orientation records nothing
     */
    @Test
    fun sessionBegin_recordsTheOrientationOfTheApp() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler).enableManualSessionControl().setEventQueueSizeToSend(1)
        config.orientationOverride = ModuleViews.ORIENTATION_LANDSCAPE
        val countly = Countly().init(config)

        countly.sessions().beginSession()
        countly.sessions().endSession()
        countly.sessions().beginSession()

        ModuleSessionsTests.validateSessionBeginRequest(countly, 0)
        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.orientationEventKey, TestUtils.map("mode", "landscape"), cvid = "", idx = 1, rqCount = 5)
        ModuleSessionsTests.validateSessionBeginRequest(countly, 3)
        ModuleEventsTests.validateEventInRQ(countly, InternalEvents.orientationEventKey, TestUtils.map("mode", "landscape"), cvid = "", idx = 4, rqCount = 5)
        countly.halt()
    }

    /**
     * Without orientation tracking the session's begin records no orientation
     */
    @Test
    fun sessionBegin_withoutOrientationTrackingRecordsNoOrientation() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler).enableManualSessionControl().setEventQueueSizeToSend(1).setTrackOrientationChanges(false)
        config.orientationOverride = ModuleViews.ORIENTATION_LANDSCAPE
        val countly = Countly().init(config)

        countly.sessions().beginSession()

        TestUtils.assertQueueSizes(1, 0, countly)
        ModuleSessionsTests.validateSessionBeginRequest(countly, 0)
        countly.halt()
    }

    /**
     * Stopping the instance stops the running views first, so their ends are sent with the end of the session
     */
    @Test
    fun stop_stopsTheRunningViewsBeforeTheSessionEnds() = runCountlyTest {
        val config = viewConfig(false, false, false, safeViewIDGenerator, null).enableManualSessionControl()
        val countly = Countly().init(config)

        countly.sessions().beginSession()
        countly.views().startView("a")
        clock.advanceBy(2000)

        countly.stop()

        //the view's start and end go out in one request before the session's end
        val events = ModuleEventsTests.eventsInRQ(countly)
        validateViewEvent(events, 0, 2, viewStartSegmentation("a", true), vals[0], "")
        validateViewEvent(events, 1, 2, viewEndSegmentation("a"), vals[0], "", duration = 2.0)
        ModuleSessionsTests.validateSessionEndRequest(countly, 2, 2)
        TestUtils.assertQueueSizes(3, 0, countly)
    }

    /**
     * Only the first view of a session carries "start": the views after it in the same session do not
     */
    @Test
    fun startView_onlyTheFirstViewOfASessionCarriesStart() = runCountlyTest {
        val config = viewConfig(false, false, false, safeViewIDGenerator, null).enableManualSessionControl().setEventQueueSizeToSend(1)
        val countly = Countly().init(config)

        countly.sessions().beginSession()
        countly.views().startView("a")
        countly.views().startView("b")

        validateView(countly, "a", 0.0, 1, 3, true, true, null, vals[0], "")
        validateView(countly, "b", 0.0, 2, 3, false, true, null, vals[1], vals[0])
        countly.halt()
    }

    /**
     * Calls with an empty name, ID or segmentation and a null global segmentation count w700, calls for a view that
     * does not run w730, and pausing a paused view or resuming a running one w731
     */
    @Test
    fun invalidCalls_recordTheirLogCodes() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, null))
        val views = countly.views()
        val id = views.startView("a")

        views.stopViewWithName("")
        views.stopViewWithID("")
        views.pauseViewWithID("")
        views.resumeViewWithID("")
        views.addSegmentationToViewWithID(id, emptyMap())
        views.updateGlobalViewSegmentation(null)
        assertEquals(6, TestUtils.logCode(countly, "w700"))

        views.stopViewWithName("missing")
        views.stopViewWithID("missing")
        views.pauseViewWithID("missing")
        views.resumeViewWithID("missing")
        views.addSegmentationToViewWithName("missing", TestUtils.map("k", "v"))
        assertEquals(5, TestUtils.logCode(countly, "w730"))

        views.resumeViewWithID(id)
        views.pauseViewWithID(id)
        views.pauseViewWithID(id)
        assertEquals(2, TestUtils.logCode(countly, "w731"))
        countly.halt()
    }

    /** Each of the app's view calls counts its usage once, whether or not it changes a view */
    @Test
    fun viewCalls_countTheirUsage() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, null))
        val views = countly.views()

        val id = views.startView("a")
        views.startView("b", TestUtils.map("k", "v"))
        views.startAutoStoppedView("c")
        views.startAutoStoppedView("d", null)
        views.pauseViewWithID(id)
        views.resumeViewWithID(id)
        views.stopViewWithID(id)
        views.stopViewWithID("missing", null)
        views.stopViewWithName("b")
        views.stopViewWithName("missing", null)
        views.stopAllViews(null)

        assertEquals(2, TestUtils.usage(countly, "views", "start"))
        assertEquals(2, TestUtils.usage(countly, "views", "startAuto"))
        assertEquals(1, TestUtils.usage(countly, "views", "pause"))
        assertEquals(1, TestUtils.usage(countly, "views", "resume"))
        assertEquals(4, TestUtils.usage(countly, "views", "stop"))
        assertEquals(1, TestUtils.usage(countly, "views", "stopAll"))
        countly.halt()
    }

    /** "stopAllViews" adds its segmentation to the end of every view it stops */
    @Test
    fun stopAllViews_addsTheSegmentationToEachViewsEnd() = runCountlyTest {
        val config = viewConfig(false, false, false, safeViewIDGenerator, null).setEventQueueSizeToSend(1)
        val countly = Countly().init(config)
        countly.views().startView("a")
        countly.views().startView("b")

        countly.views().stopAllViews(TestUtils.map("reason", "all"))

        validateView(countly, "a", 0.0, 2, 4, false, false, TestUtils.map("reason", "all"), vals[0], vals[0])
        validateView(countly, "b", 0.0, 3, 4, false, false, TestUtils.map("reason", "all"), vals[1], vals[0])
        countly.halt()
    }

    /**
     * "stopAllViews" in the background also stops the views that ended for the background, so none of them starts
     * again when the app comes back
     */
    @Test
    fun stopAllViews_inTheBackgroundKeepsTheStoppedViewsFromStartingAgain() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, null))
        val views = countly.moduleViews!!
        countly.dispatchScreenStarted(screen)
        countly.views().startView("a")
        countly.dispatchScreenStopped(screen)
        assertTrue(views.hasViewsWaitingToStartAgain())

        countly.views().stopAllViews(null)
        countly.dispatchScreenStarted(screen)

        assertTrue(views.viewDataMap.isEmpty())
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /** Of the running views with one name, the calls by name reach the one started last */
    @Test
    fun viewsWithTheSameName_callsByNameReachTheLastOneStarted() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, null))
        val views = countly.moduleViews!!
        countly.views().startView("a")
        countly.views().startView("a")

        countly.views().addSegmentationToViewWithName("a", TestUtils.map("k", "v"))
        assertNull(views.viewDataMap.getValue(vals[0]).viewSegmentation)
        assertEquals<Map<String, Any?>?>(TestUtils.map("k", "v"), views.viewDataMap.getValue(vals[1]).viewSegmentation)

        countly.views().stopViewWithName("a")
        assertEquals(setOf(vals[0]), views.viewDataMap.keys)
        countly.halt()
    }

    /**
     * Without the views consent a view starts but records nothing, and stopping or pausing it changes nothing: once
     * the consent is given the view still runs from its start, and stopping it records its end
     */
    @Test
    fun withoutViewsConsent_stopAndPauseLeaveTheViewRunning() = runCountlyTest {
        val config = viewConfig(false, false, false, safeViewIDGenerator, null).setRequiresConsent(true).setEventQueueSizeToSend(1)
        val countly = Countly().init(config)
        val id = countly.views().startView("a")!!
        countly.views().pauseViewWithID(id)
        countly.views().stopViewWithID(id)
        clock.advanceBy(3000)

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.views))
        countly.views().stopViewWithID(id)

        validateView(countly, "a", 3.0, 3, 4, false, false, null, vals[0], "")
        countly.halt()
    }

    /**
     * Giving the views consent changes no view: a view that ended for the background while the consent was missing
     * still starts again when the app comes back
     */
    @Test
    fun givingTheViewsConsentInTheBackground_keepsTheViewsWaitingToStartAgain() = runCountlyTest {
        val config = viewConfig(false, false, false, safeViewIDGenerator, null).setRequiresConsent(true)
        val countly = Countly().init(config)
        val views = countly.moduleViews!!
        countly.dispatchScreenStarted(screen)
        countly.views().startView("a")
        countly.dispatchScreenStopped(screen)

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.views))
        countly.dispatchScreenStarted(screen)

        assertEquals(setOf(vals[1]), views.viewDataMap.keys)
        assertEquals(1, countly.countlyStore!!.getEventList().count { it.key == InternalEvents.viewEventKey })
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /**
     * An ID handed out before a trip to the background pauses the view that started again, and adds segmentation to it
     */
    @Test
    fun startView_idFromBeforeTheBackgroundPausesAndSegmentsTheRestartedView() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.safeViewIDGenerator = TestUtils.incrementalViewIdGenerator()
        val countly = Countly().init(config)
        val views = countly.moduleViews!!

        countly.dispatchScreenStarted(screen)
        val viewID = countly.views().startView("test")!!
        countly.dispatchScreenStopped(screen)
        countly.dispatchScreenStarted(screen)

        countly.views().addSegmentationToViewWithID(viewID, TestUtils.map("k", "v"))
        countly.views().pauseViewWithID(viewID)

        val restarted = views.viewDataMap.getValue("idv2")
        assertEquals<Map<String, Any?>?>(TestUtils.map("k", "v"), restarted.viewSegmentation)
        assertEquals(0L, restarted.viewStartTimeSeconds)
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /** An auto-stopped view that started again after the background is still stopped by the next view */
    @Test
    fun startAutoStoppedView_startedAgainAfterTheBackgroundIsStoppedByTheNextView() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.safeViewIDGenerator = TestUtils.incrementalViewIdGenerator()
        val countly = Countly().init(config)
        val views = countly.moduleViews!!

        countly.dispatchScreenStarted(screen)
        countly.views().startAutoStoppedView("a")
        countly.dispatchScreenStopped(screen)
        countly.dispatchScreenStarted(screen)
        countly.views().startView("b")

        assertEquals(setOf("idv3"), views.viewDataMap.keys)
        countly.dispatchScreenStopped(screen)
        countly.halt()
    }

    /**
     * The SDK drops the reserved keys and applies its limits on copies: the maps the app gives the config and the
     * view calls are left as they were
     */
    @Test
    fun viewSegmentation_theAppsMapsAreLeftUnchanged() = runCountlyTest {
        val global = mutableMapOf<String, Any?>("name" to "global", "g" to 1)
        val custom = mutableMapOf<String, Any?>("visit" to "custom", "c" to 2)
        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, global))

        val id = countly.views().startView("a", custom)
        countly.views().addSegmentationToViewWithID(id, custom)
        countly.views().stopViewWithID(id, custom)
        countly.views().updateGlobalViewSegmentation(global)

        assertEquals<Map<String, Any?>>(mapOf("name" to "global", "g" to 1), global)
        assertEquals<Map<String, Any?>>(mapOf("visit" to "custom", "c" to 2), custom)
        countly.halt()
    }

    /**
     * Once the server turns view tracking off, nothing is recorded for a running view: pausing it is ignored, and
     * stopping it ends it without an event
     */
    @Test
    fun viewTrackingTurnedOffByTheServer_pauseIsIgnoredAndStopEndsWithoutAnEvent() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().defaults().build())
        val config = TestUtils.createBaseConfig(testScheduler, server)
        val countly = Countly().init(config)
        runCurrent()
        val id = countly.views().startView("a")!!
        val view = countly.moduleViews!!.viewDataMap.getValue(id)
        val startTime = view.viewStartTimeSeconds

        server.respond("/o/sdk", body = ServerConfigBuilder().defaults().viewTracking(false).build())
        countly.moduleConfiguration!!.fetchConfigFromServer(config)
        runCurrent()
        assertFalse(countly.moduleConfiguration!!.getViewTrackingEnabled())

        countly.views().pauseViewWithID(id)
        assertEquals(startTime, view.viewStartTimeSeconds)
        assertEquals(setOf(id), countly.moduleViews!!.viewDataMap.keys)

        countly.views().stopViewWithID(id)
        assertEquals(emptySet(), countly.moduleViews!!.viewDataMap.keys)
        assertEquals(1, countly.countlyStore!!.getEventList().count { it.key == InternalEvents.viewEventKey })
        countly.halt()
    }

    /**
     * A view the app stops once the app went to the background, which already ended it, ends once: the app's stop
     * records nothing more, and the view does not come back with the foreground beside the one the app starts itself
     */
    @Test
    fun viewStoppedByTheAppAfterTheBackground_endsOnceAndDoesNotComeBack() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).enableManualSessionControl())
        countly.dispatchScreenStarted(screen)
        countly.views().startView("Home")

        clock.advanceBy(1000)
        countly.dispatchScreenStopped(screen)
        clock.advanceBy(1000)
        countly.views().stopViewWithName("Home")
        clock.advanceBy(1000)
        countly.dispatchScreenStarted(screen)
        countly.views().startView("Home")

        val viewEvents = countly.countlyStore!!.getEventList().filter { it.key == InternalEvents.viewEventKey }
        assertEquals(listOf(true, false, true), viewEvents.map { it.segmentation?.containsKey("visit") == true })
        assertEquals(listOf("Home"), countly.moduleViews!!.viewDataMap.values.map { it.viewName })
        countly.halt()
    }

    /**
     * A view the app pauses once the app went to the background, which already ended it, records no second end, and
     * comes back with the foreground, where the app's resume finds it running
     */
    @Test
    fun viewPausedByTheAppAfterTheBackground_endsOnceAndComesBack() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).enableManualSessionControl())
        countly.dispatchScreenStarted(screen)
        val id = countly.views().startView("Home")!!

        clock.advanceBy(1000)
        countly.dispatchScreenStopped(screen)
        clock.advanceBy(1000)
        countly.views().pauseViewWithID(id)
        clock.advanceBy(1000)
        countly.dispatchScreenStarted(screen)
        countly.views().resumeViewWithID(id)

        val viewEvents = countly.countlyStore!!.getEventList().filter { it.key == InternalEvents.viewEventKey }
        assertEquals(listOf(true, false, true), viewEvents.map { it.segmentation?.containsKey("visit") == true })
        assertEquals(listOf("Home"), countly.moduleViews!!.viewDataMap.values.map { it.viewName })
        assertTrue(countly.moduleViews!!.viewDataMap.values.single().viewStartTimeSeconds > 0)
        countly.halt()
    }

    /**
     * The segmentation added to a view stays with it through every background and foreground: the ends and restarts
     * of the view carry it each time
     */
    @Test
    fun addedSegmentation_staysWithTheViewThroughEveryRestart() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).enableManualSessionControl())
        countly.dispatchScreenStarted(screen)
        val id = countly.views().startView("Home")!!
        countly.views().addSegmentationToViewWithID(id, mapOf("k" to "v"))

        repeat(2) {
            clock.advanceBy(1000)
            countly.dispatchScreenStopped(screen)
            clock.advanceBy(1000)
            countly.dispatchScreenStarted(screen)
        }
        clock.advanceBy(1000)
        countly.views().stopViewWithID(id)

        val viewEvents = countly.countlyStore!!.getEventList().filter { it.key == InternalEvents.viewEventKey }
        assertEquals(listOf(null, "v", "v", "v", "v", "v"), viewEvents.map { it.segmentation?.get("k") })
        countly.halt()
    }

    /** Halt drops the views module with the instance's other modules */
    @Test
    fun halt_dropsTheViewsModule() = runCountlyTest {
        val countly = Countly().init(viewConfig(false, false, false, safeViewIDGenerator, null))

        countly.halt()

        assertNull(countly.moduleViews)
    }

    /** Before init the views are not reachable: upstream's warning is logged and the call throws. */
    @Test
    fun views_beforeInit_throws() {
        val log = LogRecorder()
        val countly = Countly()
        countly.L.SetListener(log)

        val error = assertFailsWith<IllegalStateException> { countly.views() }

        assertEquals("Countly.sharedInstance().init must be called before accessing views", error.message)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "Countly.sharedInstance().init must be called before accessing views"))
    }

    internal companion object {
        /** The warning init logs when the app enables automatic view tracking on a platform that names no screens. */
        const val AUTOMATIC_TRACKING_UNSUPPORTED = "[ModuleViews] Automatic view tracking is not supported on this platform, views are recorded only through the app's calls"

        /**
         * Checks a platform that names no screens: init logs that automatic view tracking is not supported, a screen
         * that starts records no view, and the app's own view calls record theirs.
         */
        fun validateAutomaticTrackingIsUnsupported(scheduler: TestCoroutineScheduler) {
            val log = LogRecorder()
            val config = TestUtils.createBaseConfig(scheduler).enableAutomaticViewTracking().setEventQueueSizeToSend(1)
            config.setLogListener(log)
            val countly = Countly().init(config)

            assertTrue(log.has(ModuleLog.LogLevel.Warning, AUTOMATIC_TRACKING_UNSUPPORTED))

            countly.dispatchScreenStarted(AppScreen("ly.count.kmp.sdk.Activity2", "Activity2"))
            ModuleSessionsTests.validateSessionBeginRequest(countly, 0)
            TestUtils.assertQueueSizes(1, 0, countly)

            countly.views().startView("manual")
            validateView(countly, "manual", 0.0, 1, 2, true, true, null, ModuleEventsTests.anyGeneratedId, ModuleEventsTests.anyGeneratedId)
            assertEquals(0, TestUtils.logCode(countly, "w740"))
            countly.halt()
        }

        /**
         * The view and custom events in [countly]'s request queue, in order: "+name" for a view start, "-name=N" for a
         * view end with its duration in seconds, and "key@name" for a custom event with the view it was recorded in.
         */
        fun viewTimeline(countly: Countly): List<String> {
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

        /** Checks that request [idx] of [countly]'s queue is a consent request giving only the features in [given]. */
        fun validateConsentRequest(countly: Countly, idx: Int, given: Set<String>) {
            val request = TestUtils.getCurrentRQ(countly)[idx]
            TestUtils.validateRequiredParams(request)
            assertEquals(ModuleConsent.validFeatureNames.associateWith { it in given }, TestUtils.consentOf(request))
        }

        /**
         * Checks that request [idx] of the [size] requests [countly] queued carries one view event: the start, when
         * [visit], of the view [viewName] or else its end after [viewDuration] seconds, with "start" when it is the
         * [start] of a session, [customSegmentation], the view's [id], the previous view's [pvid], and the previous
         * view's name [pvn] when previous names are recorded.
         */
        fun validateView(
            countly: Countly,
            viewName: String,
            viewDuration: Double,
            idx: Int,
            size: Int,
            start: Boolean,
            visit: Boolean,
            customSegmentation: Map<String, Any?>?,
            id: String?,
            pvid: String?,
            pvn: String? = null,
        ) {
            val viewSegmentation = TestUtils.map("name", viewName, "segment", PLATFORM_NAME).toMutableMap()
            if (start) {
                viewSegmentation["start"] = "1"
            }
            if (visit) {
                viewSegmentation["visit"] = "1"
            }
            if (customSegmentation != null) {
                viewSegmentation.putAll(customSegmentation)
            }
            if (pvn != null) {
                viewSegmentation["cly_pvn"] = pvn
            }

            ModuleEventsTests.validateEventInRQ(
                countly,
                InternalEvents.viewEventKey,
                viewSegmentation,
                1,
                0.0,
                viewDuration,
                id,
                pvid,
                ModuleEventsTests.anyGeneratedId,
                ModuleEventsTests.anyGeneratedId,
                idx,
                size,
            )
        }
    }
}

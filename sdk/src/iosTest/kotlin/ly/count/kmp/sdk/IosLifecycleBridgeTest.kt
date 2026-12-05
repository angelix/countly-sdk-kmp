// Tests for the lifecycle on iOS: the app becoming active is one started screen and the app entering the background
// stops it, posted as the system posts them through the default notification center; the app terminating writes
// what the SDK holds only in memory to storage; the app's interface orientation, read half a second after the device
// turns, maps onto portrait and landscape and reaches the modules while the app is in the foreground.
//
// The bridge's foreground state and the interface orientation it read are process-wide: each test that brings the app
// to the foreground sends it back, and each test that has an orientation read forgets it.
package ly.count.kmp.sdk

import platform.Foundation.NSDate
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSRunLoop
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillTerminateNotification
import platform.UIKit.UIDeviceOrientationDidChangeNotification
import platform.UIKit.UIInterfaceOrientationLandscapeLeft
import platform.UIKit.UIInterfaceOrientationLandscapeRight
import platform.UIKit.UIInterfaceOrientationPortrait
import platform.UIKit.UIInterfaceOrientationPortraitUpsideDown
import platform.UIKit.UIInterfaceOrientationUnknown
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IosLifecycleBridgeTest {
    private fun post(name: String?) {
        NSNotificationCenter.defaultCenter.postNotificationName(name!!, null)
    }

    /** The lifecycle hooks [recording] heard, in order. */
    private fun lifecycleCalls(recording: RecordingModule): List<String> =
        recording.calls.filter { it.startsWith("onActivity") || it.startsWith("onConfigurationChanged") }

    /**
     * Becoming active starts one screen and entering the background stops it. The app becomes active again without
     * entering the background in between when an alert is dismissed, and that starts no second screen.
     */
    @Test
    fun becomingActiveAndEnteringTheBackgroundStartAndStopOneScreen() = runCountlyTest {
        val countly = Countly()
        val config = TestUtils.createBaseConfig(testScheduler)
        val recording = RecordingModule(countly, config)
        config.testModuleListener = recording
        countly.init(config)

        post(UIApplicationDidBecomeActiveNotification)
        post(UIApplicationDidBecomeActiveNotification)
        post(UIApplicationDidEnterBackgroundNotification)
        post(UIApplicationDidEnterBackgroundNotification)

        assertEquals(listOf("onActivityStarted null 1", "onActivityStopped 0"), lifecycleCalls(recording))
        countly.halt()
    }

    /**
     * In explicit storage mode a request is held in memory until the caches are written. Terminating writes them,
     * so the request is in storage when the app is gone.
     */
    @Test
    fun terminatingWritesTheCachesToStorage() = runCountlyTest {
        val name = "terminating"
        val config = TestUtils.createBaseConfig(testScheduler).enableExplicitStorageMode()
        val countly = Countly.instance(name).init(config)
        countly.requestQueue().addDirectRequest(mapOf("written" to "at_exit"))
        val storage = config.storageOverride!!
        assertTrue(CountlyStore(storage, ModuleLog()).getRequests().none { it.contains("written=at_exit") })

        post(UIApplicationWillTerminateNotification)

        assertEquals(1, CountlyStore(storage, ModuleLog()).getRequests().count { it.contains("written=at_exit") })
        Countly.removeInstance(name)
    }

    /** Lets the main run loop run for [seconds], so that the work scheduled on the main queue runs. */
    private fun runMainLoop(seconds: Double) {
        NSRunLoop.currentRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(seconds))
    }

    /** Portrait orientations are Android's portrait (1), landscape ones its landscape (2); an unknown one is neither. */
    @Test
    fun interfaceOrientationsMapOntoPortraitAndLandscape() {
        assertEquals(1, IosLifecycleBridge.orientationOf(UIInterfaceOrientationPortrait))
        assertEquals(1, IosLifecycleBridge.orientationOf(UIInterfaceOrientationPortraitUpsideDown))
        assertEquals(2, IosLifecycleBridge.orientationOf(UIInterfaceOrientationLandscapeLeft))
        assertEquals(2, IosLifecycleBridge.orientationOf(UIInterfaceOrientationLandscapeRight))
        assertNull(IosLifecycleBridge.orientationOf(UIInterfaceOrientationUnknown))
    }

    /**
     * Becoming active reads the interface orientation before the screen starts, so the session that begins with the
     * screen records the orientation the app is shown in.
     */
    @Test
    fun becomingActiveBeginsTheSessionWithTheInterfaceOrientation() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        IosLifecycleBridge.interfaceOrientationReader = { 2 }

        try {
            post(UIApplicationDidBecomeActiveNotification)

            val orientation = countly.countlyStore!!.getEventList().single { it.key == InternalEvents.orientationEventKey }
            assertEquals("landscape", orientation.segmentation?.get("mode"))
        } finally {
            post(UIApplicationDidEnterBackgroundNotification)
            IosLifecycleBridge.interfaceOrientationReader = IosLifecycleBridge::readInterfaceOrientation
            IosLifecycleBridge.interfaceOrientation = null
            countly.halt()
        }
    }

    /**
     * The interface turns with the device after an animation, so the bridge reads its orientation half a second
     * after the device turned. A later turn replaces the read still pending for an earlier one, and the orientation
     * read reaches the modules and is the app's current one. Becoming active reads it too.
     */
    @Test
    fun theInterfaceOrientationIsReadHalfASecondAfterTheDeviceTurns() = runCountlyTest {
        val countly = Countly()
        val config = TestUtils.createBaseConfig(testScheduler)
        val recording = RecordingModule(countly, config)
        config.testModuleListener = recording
        countly.init(config)
        var reads = 0
        var shown = 1
        IosLifecycleBridge.interfaceOrientationReader = {
            reads++
            shown
        }

        try {
            post(UIApplicationDidBecomeActiveNotification)
            assertEquals(1, reads)
            assertEquals(1, IosLifecycleBridge.interfaceOrientation)
            reads = 0
            shown = 2
            post(UIDeviceOrientationDidChangeNotification)
            post(UIDeviceOrientationDidChangeNotification)
            runMainLoop(0.2)
            assertEquals(0, reads, "read before the interface turned")

            runMainLoop(0.6)

            assertEquals(1, reads)
            assertEquals(listOf("onActivityStarted null 1", "onConfigurationChanged 2"), lifecycleCalls(recording))
            assertEquals(2, IosLifecycleBridge.interfaceOrientation)
        } finally {
            post(UIApplicationDidEnterBackgroundNotification)
            IosLifecycleBridge.interfaceOrientationReader = IosLifecycleBridge::readInterfaceOrientation
            IosLifecycleBridge.interfaceOrientation = null
            countly.halt()
        }
    }

    /** While the app is in the background, a turn of the device reaches no module. */
    @Test
    fun aTurnInTheBackgroundReachesNoModule() = runCountlyTest {
        val countly = Countly()
        val config = TestUtils.createBaseConfig(testScheduler)
        val recording = RecordingModule(countly, config)
        config.testModuleListener = recording
        countly.init(config)
        IosLifecycleBridge.interfaceOrientationReader = { 1 }

        try {
            post(UIDeviceOrientationDidChangeNotification)
            runMainLoop(0.8)

            assertEquals(emptyList(), lifecycleCalls(recording))
            assertNull(IosLifecycleBridge.interfaceOrientation)
        } finally {
            IosLifecycleBridge.interfaceOrientationReader = IosLifecycleBridge::readInterfaceOrientation
            IosLifecycleBridge.interfaceOrientation = null
            countly.halt()
        }
    }
}

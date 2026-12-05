// Tests for the lifecycle on iOS: the app becoming active is one started screen and the app entering the background
// stops it, posted as the system posts them through the default notification center; the app terminating writes
// what the SDK holds only in memory to storage; device orientations map onto portrait and landscape.
//
// The bridge's foreground state is process-wide: each test that brings the app to the foreground sends it back.
package ly.count.kmp.sdk

import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillTerminateNotification
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceOrientation
import platform.UIKit.UIDeviceOrientationDidChangeNotification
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

    /** Portrait orientations are Android's portrait (1), landscape ones its landscape (2); the rest are neither. */
    @Test
    fun deviceOrientationsMapOntoPortraitAndLandscape() {
        assertEquals(1, IosLifecycleBridge.orientationOf(UIDeviceOrientation.UIDeviceOrientationPortrait))
        assertEquals(1, IosLifecycleBridge.orientationOf(UIDeviceOrientation.UIDeviceOrientationPortraitUpsideDown))
        assertEquals(2, IosLifecycleBridge.orientationOf(UIDeviceOrientation.UIDeviceOrientationLandscapeLeft))
        assertEquals(2, IosLifecycleBridge.orientationOf(UIDeviceOrientation.UIDeviceOrientationLandscapeRight))
        assertNull(IosLifecycleBridge.orientationOf(UIDeviceOrientation.UIDeviceOrientationFaceUp))
        assertNull(IosLifecycleBridge.orientationOf(UIDeviceOrientation.UIDeviceOrientationFaceDown))
        assertNull(IosLifecycleBridge.orientationOf(UIDeviceOrientation.UIDeviceOrientationUnknown))
    }

    /** A change of the device's orientation reaches the modules when the device is in portrait or landscape. */
    @Test
    fun anOrientationChangeReachesTheModules() = runCountlyTest {
        val countly = Countly()
        val config = TestUtils.createBaseConfig(testScheduler)
        val recording = RecordingModule(countly, config)
        config.testModuleListener = recording
        countly.init(config)

        post(UIDeviceOrientationDidChangeNotification)

        val expected = IosLifecycleBridge.orientationOf(UIDevice.currentDevice.orientation)?.let { listOf("onConfigurationChanged $it") }
        assertEquals(expected ?: emptyList(), lifecycleCalls(recording))
        countly.halt()
    }
}

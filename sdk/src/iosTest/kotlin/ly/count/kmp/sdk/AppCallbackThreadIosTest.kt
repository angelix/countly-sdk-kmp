// Tests for the thread the app's callbacks run on in iOS: a remote config answer arrives on the SDK's background
// thread, and the app hears it on the main thread, where the iOS SDK calls its callbacks. The tests run on the main
// thread and let its run loop run until the callback ran.
package ly.count.kmp.sdk

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSDate
import platform.Foundation.NSRunLoop
import platform.Foundation.NSThread
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import kotlin.concurrent.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

class AppCallbackThreadIosTest {
    @Test
    fun remoteConfigDownloadCallback_runsOnTheMainThread() {
        val config = CountlyConfig(TestUtils.commonAppKey, TestUtils.commonURL)
            .setDeviceId(TestUtils.commonDeviceId)
            .setMetricProvider(TestMetricProvider())
        config.platformContext = testPlatformContext()
        config.storageOverride = InMemoryKeyValueStorage()
        config.httpEngineOverride = TestServer().engine
        config.backgroundDispatcher = Dispatchers.IO.limitedParallelism(1)
        val countly = Countly().init(config)
        val onMainThread = AtomicReference<Boolean?>(null)

        countly.remoteConfig().downloadAllKeys { _, _, _, _ -> onMainThread.value = NSThread.isMainThread }
        val start = TimeSource.Monotonic.markNow()
        while (onMainThread.value == null && start.elapsedNow() < 5.seconds) {
            NSRunLoop.currentRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.01))
        }
        countly.halt()

        assertEquals(true, onMainThread.value)
    }
}

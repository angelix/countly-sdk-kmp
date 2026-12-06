// Tests for the thread the app's callbacks run on in iOS: a remote config answer arrives on the SDK's background
// thread, and the app hears it on the main thread, where the iOS SDK calls its callbacks. A download is heard there in
// one step, so its listeners hear it in the documented order, unless none of them needs the main thread. A caller that
// waits for its download gets the result where the answer arrived. The tests run on the main thread and let its run
// loop run until the callback ran.
package ly.count.kmp.sdk

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import platform.Foundation.NSDate
import platform.Foundation.NSRunLoop
import platform.Foundation.NSThread
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import kotlin.concurrent.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

class AppCallbackThreadIosTest {
    /** A config whose instance does its background work and hears its server's answers on a thread of its own. */
    private fun configOnABackgroundThread(): CountlyConfig {
        val config = CountlyConfig(TestUtils.commonAppKey, TestUtils.commonURL)
            .setDeviceId(TestUtils.commonDeviceId)
            .setMetricProvider(TestMetricProvider())
        config.platformContext = testPlatformContext()
        config.storageOverride = InMemoryKeyValueStorage()
        config.httpEngineOverride = TestServer().engine
        config.backgroundDispatcher = Dispatchers.IO.limitedParallelism(1)
        return config
    }

    /** Lets the main thread's run loop run until [done], for 5 seconds at most. */
    private fun runMainUntil(done: () -> Boolean) {
        val start = TimeSource.Monotonic.markNow()
        while (!done() && start.elapsedNow() < 5.seconds) {
            NSRunLoop.currentRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.01))
        }
    }

    @Test
    fun remoteConfigDownloadCallback_runsOnTheMainThread() {
        val countly = Countly().init(configOnABackgroundThread())
        val onMainThread = AtomicReference<Boolean?>(null)

        countly.remoteConfig().downloadAllKeys { _, _, _, _ -> onMainThread.value = NSThread.isMainThread }
        runMainUntil { onMainThread.value != null }
        countly.halt()

        assertEquals(true, onMainThread.value)
    }

    /**
     * A download is heard by the global download callbacks first, then by the flow of downloads, then by the callback
     * of the call that started it, also when its answer arrives on the SDK's background thread.
     */
    @Test
    fun remoteConfigDownload_isHeardByTheGlobalCallbacksThenTheFlowThenItsCallback() {
        val heardBy = AtomicReference(listOf<String>())
        val heard = { listener: String ->
            do {
                val before = heardBy.value
            } while (!heardBy.compareAndSet(before, before + listener))
        }
        val countly = Countly().init(configOnABackgroundThread().RemoteConfigRegisterGlobalCallback { _, _, _, _ -> heard("global callback") })
        val listeners = CoroutineScope(Dispatchers.Unconfined)
        listeners.launch { countly.remoteConfig().downloads.collect { heard("flow") } }

        countly.remoteConfig().downloadAllKeys { _, _, _, _ -> heard("callback") }
        runMainUntil { heardBy.value.size == 3 }
        listeners.cancel()
        countly.halt()

        assertEquals(listOf("global callback", "flow", "callback"), heardBy.value)
    }

    /**
     * A caller that waits for its download gets the result where the answer arrived, so one that holds the main
     * thread up while it waits gets it also while a global download callback is registered, which the main thread
     * runs once it is free.
     */
    @Test
    fun remoteConfigDownloadAwaitedWhileTheMainThreadIsHeldUp_returnsBeforeTheGlobalCallbackRuns() {
        val onMainThread = AtomicReference<Boolean?>(null)
        val countly = Countly().init(configOnABackgroundThread().RemoteConfigRegisterGlobalCallback { _, _, _, _ -> onMainThread.value = NSThread.isMainThread })

        val result = runBlocking { withTimeoutOrNull(5.seconds) { countly.remoteConfig().downloadAllKeys() } }
        val ranBeforeTheMainThreadWasFree = onMainThread.value
        runMainUntil { onMainThread.value != null }
        countly.halt()

        assertNotNull(result)
        assertNull(ranBeforeTheMainThreadWasFree)
        assertEquals(true, onMainThread.value)
    }

    /**
     * With no callback to call on the main thread, a caller that waits for its download hears of it without the main
     * thread, so one that holds the main thread up while it waits still gets its result.
     */
    @Test
    fun remoteConfigDownloadAwaitedWhileTheMainThreadIsHeldUp_returnsWhenNoCallbackNeedsTheMainThread() {
        val countly = Countly().init(configOnABackgroundThread())

        val result = runBlocking { withTimeoutOrNull(5.seconds) { countly.remoteConfig().downloadAllKeys() } }
        countly.halt()

        assertNotNull(result)
    }
}

// Tests for the thread the app's callbacks run on in Android: the remote config and feedback answers arrive on the
// SDK's background thread, and the app hears them on the main thread, where the Android SDK calls them. A remote config
// download is heard there in one step, so its listeners hear it in the documented order, unless none of them needs the
// main thread. A caller that waits for its download gets the result where the answer arrived.
package ly.count.kmp.sdk

import android.app.Application
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppCallbackThreadAndroidTest {
    private val application: Application get() = RuntimeEnvironment.getApplication()

    /** The instance of the running test, halted after it even when it fails. */
    private val countly = Countly()

    /** Whether the callback under test ran on the main thread; null until it ran. */
    private val onMainThread = AtomicReference<Boolean?>(null)

    @AfterTest
    fun haltTheInstance() {
        if (countly.isInitialized()) {
            countly.halt()
        }
    }

    /** Inits [countly] with its background work and its server's answers on threads of their own, after [configure]. */
    private fun initOnBackgroundThreads(configure: (CountlyConfig) -> Unit = {}) {
        val config = CountlyConfig(application, TestUtils.commonAppKey, TestUtils.commonURL).setDeviceId(TestUtils.commonDeviceId)
        config.storageOverride = InMemoryKeyValueStorage()
        config.httpEngineOverride = TestServer().engine
        config.backgroundDispatcher = Dispatchers.IO.limitedParallelism(1)
        configure(config)
        countly.init(config)
    }

    /** Notes where the callback runs. */
    private fun noteThread() {
        onMainThread.set(Looper.myLooper() === Looper.getMainLooper())
    }

    /** Runs what the main thread was handed until the callback ran, for 5 seconds at most. */
    private fun idleMainUntilTheCallbackRan() = idleMainUntil { onMainThread.get() != null }

    /** Runs what the main thread was handed until [done], for 5 seconds at most. */
    private fun idleMainUntil(done: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!done() && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    @Test
    fun remoteConfigDownloadCallback_runsOnTheMainThread() {
        initOnBackgroundThreads()

        countly.remoteConfig().downloadAllKeys { _, _, _, _ -> noteThread() }
        idleMainUntilTheCallbackRan()

        assertEquals(true, onMainThread.get())
    }

    /**
     * A download is heard by the global download callbacks first, then by the flow of downloads, then by the callback
     * of the call that started it, also when its answer arrives on the SDK's background thread.
     */
    @Test
    fun remoteConfigDownload_isHeardByTheGlobalCallbacksThenTheFlowThenItsCallback() {
        val heardBy = CopyOnWriteArrayList<String>()
        initOnBackgroundThreads { it.RemoteConfigRegisterGlobalCallback { _, _, _, _ -> heardBy.add("global callback") } }
        val listeners = CoroutineScope(Dispatchers.Unconfined)
        listeners.launch { countly.remoteConfig().downloads.collect { heardBy.add("flow") } }

        countly.remoteConfig().downloadAllKeys { _, _, _, _ -> heardBy.add("callback") }
        idleMainUntil { heardBy.size == 3 }
        listeners.cancel()

        assertEquals(listOf("global callback", "flow", "callback"), heardBy.toList())
    }

    /**
     * A caller that waits for its download gets the result where the answer arrived, so one that holds the main
     * thread up while it waits gets it also while a global download callback is registered, which the main thread
     * runs once it is free.
     */
    @Test
    fun remoteConfigDownloadAwaitedWhileTheMainThreadIsHeldUp_returnsBeforeTheGlobalCallbackRuns() {
        initOnBackgroundThreads { it.RemoteConfigRegisterGlobalCallback { _, _, _, _ -> noteThread() } }

        val result = runBlocking { withTimeoutOrNull(5.seconds) { countly.remoteConfig().downloadAllKeys() } }

        assertNotNull(result)
        assertNull(onMainThread.get())
        idleMainUntilTheCallbackRan()
        assertEquals(true, onMainThread.get())
    }

    /**
     * With no callback to call on the main thread, a caller that waits for its download hears of it without the main
     * thread, so one that holds the main thread up while it waits still gets its result.
     */
    @Test
    fun remoteConfigDownloadAwaitedWhileTheMainThreadIsHeldUp_returnsWhenNoCallbackNeedsTheMainThread() {
        initOnBackgroundThreads()

        val result = runBlocking { withTimeoutOrNull(5.seconds) { countly.remoteConfig().downloadAllKeys() } }

        assertNotNull(result)
    }

    @Test
    fun remoteConfigVariantCallback_runsOnTheMainThread() {
        initOnBackgroundThreads()

        countly.remoteConfig().testingDownloadVariantInformation { _, _ -> noteThread() }
        idleMainUntilTheCallbackRan()

        assertEquals(true, onMainThread.get())
    }

    @Test
    fun feedbackWidgetListCallback_runsOnTheMainThread() {
        initOnBackgroundThreads()

        countly.feedback().getAvailableFeedbackWidgets { _, _ -> noteThread() }
        idleMainUntilTheCallbackRan()

        assertEquals(true, onMainThread.get())
    }
}

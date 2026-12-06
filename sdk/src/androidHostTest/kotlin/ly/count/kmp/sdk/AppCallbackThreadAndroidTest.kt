// Tests for the thread the app's callbacks run on in Android: the remote config and feedback answers arrive on the
// SDK's background thread, and the app hears them on the main thread, where the Android SDK calls them.
package ly.count.kmp.sdk

import android.app.Application
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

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

    /** Inits [countly] with its background work and its server's answers on threads of their own. */
    private fun initOnBackgroundThreads() {
        val config = CountlyConfig(application, TestUtils.commonAppKey, TestUtils.commonURL).setDeviceId(TestUtils.commonDeviceId)
        config.storageOverride = InMemoryKeyValueStorage()
        config.httpEngineOverride = TestServer().engine
        config.backgroundDispatcher = Dispatchers.IO.limitedParallelism(1)
        countly.init(config)
    }

    /** Notes where the callback runs. */
    private fun noteThread() {
        onMainThread.set(Looper.myLooper() === Looper.getMainLooper())
    }

    /** Runs what the main thread was handed until the callback ran, for 5 seconds at most. */
    private fun idleMainUntilTheCallbackRan() {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (onMainThread.get() == null && System.nanoTime() < deadline) {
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

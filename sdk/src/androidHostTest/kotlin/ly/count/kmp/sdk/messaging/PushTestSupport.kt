// What the Android push tests share. The push code works with the shared SDK instance and with the push storage of
// the app, so the tests initialise that instance over the Robolectric application, with the test config's server,
// clock and in-memory state but the app's own push storage, and afterwards halt it and put the push code back to
// how a process starts with it.
package ly.count.kmp.sdk.messaging

import android.app.Application
import com.huawei.agconnect.config.AGConnectServicesConfig
import com.huawei.hms.aaid.HmsInstanceId
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.ConnectionQueue
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.CountlyConfig
import ly.count.kmp.sdk.CountlyStore
import ly.count.kmp.sdk.InMemoryKeyValueStorage
import ly.count.kmp.sdk.InternalEvents
import ly.count.kmp.sdk.ModuleEventsTests
import ly.count.kmp.sdk.ModuleLog
import ly.count.kmp.sdk.TestServer
import ly.count.kmp.sdk.TestUtils
import ly.count.kmp.sdk.internal.json.JSONObject
import ly.count.kmp.sdk.pushStorage
import ly.count.kmp.sdk.setContext
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.Executor

internal object PushTestSupport {
    /** The executor the push code starts its background work with when no test has replaced it. */
    private val backgroundExecutor: Executor = CountlyPush.backgroundExecutor

    /** The limits of a picture's download, and the system's trust they start with, when no test has replaced them. */
    private val mediaDownloadTimeout = PushMedia.MEDIA_DOWNLOAD_TIMEOUT
    private val mediaDownloadAttempts = PushMedia.MEDIA_DOWNLOAD_ATTEMPTS
    private val mediaTotalBudgetMs = PushMedia.MEDIA_TOTAL_BUDGET_MS
    private val mediaMaxBytes = PushMedia.MEDIA_MAX_BYTES
    private val systemTrust = PushMedia.systemTrust

    val application: Application get() = RuntimeEnvironment.getApplication()

    /**
     * The test config over the Robolectric application, whose instance keeps its push values in the app's push
     * storage and sends its requests to [server].
     */
    fun TestScope.pushConfig(server: TestServer = TestServer(StandardTestDispatcher(testScheduler))): CountlyConfig =
        TestUtils.createBaseConfig(testScheduler, server).setContext(application).also { it.pushStorageOverride = null }

    /** Halts the shared instance when a test left it initialised, which also empties the push storage. */
    private fun haltSharedInstance() {
        val shared = Countly.sharedInstance()
        if (shared.isInitialized()) {
            shared.halt()
        }
    }

    /** Halts the shared instance and puts the push code back to how a process starts with it. */
    fun resetPush() {
        haltSharedInstance()
        Countly.pushConsentListener = null
        CountlyPush.countlyConfigPush = null
        CountlyPush.initFinished = false
        CountlyPush.lastToken = null
        CountlyPush.backgroundExecutor = backgroundExecutor
        CountlyPush.activityCallbacks?.let { application.unregisterActivityLifecycleCallbacks(it) }
        CountlyPush.activityCallbacks = null
        CountlyPush.activity = null
        CountlyPush.notificationAccentColor = null
        PushMedia.MEDIA_DOWNLOAD_TIMEOUT = mediaDownloadTimeout
        PushMedia.MEDIA_DOWNLOAD_ATTEMPTS = mediaDownloadAttempts
        PushMedia.MEDIA_TOTAL_BUDGET_MS = mediaTotalBudgetMs
        PushMedia.MEDIA_MAX_BYTES = mediaMaxBytes
        PushMedia.systemTrust = systemTrust
        HmsInstanceId.tokenRequests.set(0)
        HmsInstanceId.token = HmsInstanceId.TOKEN
        AGConnectServicesConfig.appId = AGConnectServicesConfig.APP_ID
    }

    /** Makes the push code do its background work at once, on the thread that starts it. */
    fun runBackgroundWorkInline() {
        CountlyPush.backgroundExecutor = Executor { it.run() }
    }

    /** A store that reads and writes the app's push storage, as the store of the shared instance does. */
    fun pushStore(): CountlyStore = CountlyStore(InMemoryKeyValueStorage(), ModuleLog(), pushStorage = pushStorage(application))

    /** The action of a tapped notification that the app's push storage holds: the message's ID and the index. */
    fun cachedPushAction(): List<String?> = pushStore().getCachedPushData().toList()

    /** The segmentation of each push action event in the requests [countly] has queued. */
    fun pushActions(countly: Countly): List<JSONObject> =
        ModuleEventsTests.eventsInRQ(countly)
            .filter { it.getString("key") == InternalEvents.pushActionEventKey }
            .map { it.getJSONObject("segmentation") }

    /** Lets the token request's wait pass. */
    fun TestScope.waitOutTheTokenDelay() {
        advanceTimeBy(ConnectionQueue.TOKEN_REQUEST_DELAY_MS)
        runCurrent()
    }

    /** Every token request [server] received, in the order they came. */
    fun tokenRequests(server: TestServer): List<Map<String, String>> =
        server.received.map { it.params }.filter { "token_session" in it }
}

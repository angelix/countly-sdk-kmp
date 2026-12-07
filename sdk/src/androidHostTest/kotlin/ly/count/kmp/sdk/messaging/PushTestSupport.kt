// What the Android push tests share. The push code works with the shared SDK instance and with the push storage of
// the app, so the tests initialise that instance over the Robolectric application, with the test config's server,
// clock and in-memory state but the app's own push storage, and halt it afterwards.
package ly.count.kmp.sdk.messaging

import android.app.Application
import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.CountlyConfig
import ly.count.kmp.sdk.CountlyStore
import ly.count.kmp.sdk.InMemoryKeyValueStorage
import ly.count.kmp.sdk.InternalEvents
import ly.count.kmp.sdk.ModuleEventsTests
import ly.count.kmp.sdk.ModuleLog
import ly.count.kmp.sdk.PlatformContext
import ly.count.kmp.sdk.TestUtils
import ly.count.kmp.sdk.createPushStorage
import ly.count.kmp.sdk.internal.json.JSONObject
import ly.count.kmp.sdk.setContext
import org.robolectric.RuntimeEnvironment

internal object PushTestSupport {
    val application: Application get() = RuntimeEnvironment.getApplication()

    /** The test config over the Robolectric application, whose instance keeps its push values in the app's push storage. */
    fun TestScope.pushConfig(): CountlyConfig =
        TestUtils.createBaseConfig(testScheduler).setContext(application).also { it.pushStorageOverride = null }

    /** Halts the shared instance when a test left it initialised, which also empties the push storage. */
    fun haltSharedInstance() {
        val shared = Countly.sharedInstance()
        if (shared.isInitialized()) {
            shared.halt()
        }
    }

    /** The action of a tapped notification that the app's push storage holds: the message's ID and the index. */
    fun cachedPushAction(): List<String?> =
        CountlyStore(InMemoryKeyValueStorage(), ModuleLog(), pushStorage = createPushStorage(PlatformContext(application))).getCachedPushData().toList()

    /** The segmentation of each push action event in the requests [countly] has queued. */
    fun pushActions(countly: Countly): List<JSONObject> =
        ModuleEventsTests.eventsInRQ(countly)
            .filter { it.getString("key") == InternalEvents.pushActionEventKey }
            .map { it.getJSONObject("segmentation") }
}

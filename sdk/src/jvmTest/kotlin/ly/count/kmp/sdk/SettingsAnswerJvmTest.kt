// Tests that a behavior settings answer, which arrives on a background thread, applies as one step against the app's
// calls on other threads: a device ID changed by the app while the answer applies does not take the log gathering
// directive the answer carries for the device before. It runs on the JVM, where the test can change the device ID
// from a thread of its own at a chosen point of the answer.
package ly.count.kmp.sdk

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.ModuleConfiguration.LogGatheringState
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

class SettingsAnswerJvmTest {
    @Test
    fun deviceIdChangedWhileAnAnswerApplies_theNextUserIsNotGathered() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().defaults().logGatheringOn("gather_id", ModuleConfiguration.logGatheringAllLevels, ModuleConfiguration.logGatheringMinBatchSize).build())
        val neverAnswered = CompletableDeferred<Unit>()
        var countly: Countly? = null
        var change: Thread? = null
        val config = TestUtils.createBaseConfig(testScheduler, server).setLogListener { line, _ ->
            if (change == null && line.contains("[ModuleConfiguration] saveAndStoreDownloadedConfig")) {
                //the settings the change fetches for the next user stay unanswered, so only this answer decides
                server.onRequest = { if (it.params["method"] == "sc") neverAnswered.await() }
                change = thread { countly!!.deviceId().changeWithoutMerge("next_user") }
                //an answer that let the change in would see it finish here
                change!!.join(200)
            }
        }

        countly = Countly().init(config)
        runCurrent()
        change!!.join()

        assertEquals("next_user", countly.deviceId().state.value.id)
        assertNotEquals(LogGatheringState.GATHERING, countly.moduleConfiguration!!.currentVLogGatheringState)
        assertFalse(countly.L.isGatheringLogs())
        countly.halt()
    }
}

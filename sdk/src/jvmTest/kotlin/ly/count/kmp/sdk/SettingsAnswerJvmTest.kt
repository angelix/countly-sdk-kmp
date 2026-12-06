// Tests that a behavior settings answer, which arrives on a background thread, applies as one step against the app's
// calls on other threads: a device ID changed by the app while the answer applies does not take the log gathering
// directive the answer carries for the device before, an answer arriving while the app halts the instance is neither
// stored nor gathered under, and one arriving while the app stops the instance and starts it again leaves the settings
// of the run it finds as they are. It runs on the JVM, where the test can call the instance from a thread of its own at
// a chosen point of the answer.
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
                val changing = thread { countly!!.deviceId().changeWithoutMerge("next_user") }
                change = changing
                //an answer that let the change in would see it finish here
                changing.join(200)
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

    @Test
    fun instanceHaltedWhileAnAnswerArrives_theAnswerIsNotStoredOrGathered() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().defaults().logGatheringOn("gather_id", ModuleConfiguration.logGatheringAllLevels, ModuleConfiguration.logGatheringMinBatchSize).build())
        var settingsAnswered = false
        server.onRequest = { if (it.params["method"] == "sc") settingsAnswered = true }
        var countly: Countly? = null
        var halt: Thread? = null
        val config = TestUtils.createBaseConfig(testScheduler, server).setLogListener { line, _ ->
            //immediate requests run one at a time, so the first to finish after the settings were answered is theirs
            if (halt == null && settingsAnswered && line.contains("[ImmediateRequestMaker] onPostExecute")) {
                val halting = thread { countly!!.halt() }
                halt = halting
                halting.join()
            }
        }

        countly = Countly().init(config)
        runCurrent()

        assertTrue(halt != null)
        assertNull(CountlyStore(config.storageOverride!!, ModuleLog()).getServerConfig())
        //halt leaves the log as a fresh process has it, still undecided
        assertEquals(LogGatheringState.UNDECIDED, countly.L.logGatheringState)
        assertFalse(countly.L.isGatheringLogs())
    }

    @Test
    fun instanceStoppedAndStartedAgainWhileAnAnswerArrives_theAnswerLeavesTheNextRunsSettings() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().defaults().keyLengthLimit(7).build())
        var settingsAnswered = false
        server.onRequest = { if (it.params["method"] == "sc") settingsAnswered = true }
        var countly: Countly? = null
        var restart: Thread? = null
        val next = TestUtils.createBaseConfig(testScheduler, server).disableSDKBehaviorSettingsUpdates()
        val config = TestUtils.createBaseConfig(testScheduler, server).setLogListener { line, _ ->
            //immediate requests run one at a time, so the first to finish after the settings were answered is theirs
            if (restart == null && settingsAnswered && line.contains("[ImmediateRequestMaker] onPostExecute")) {
                val restarting = thread {
                    countly!!.stop()
                    countly!!.init(next)
                }
                restart = restarting
                restarting.join()
            }
        }
        next.storageOverride = config.storageOverride

        countly = Countly().init(config)
        runCurrent()

        assertTrue(restart != null)
        assertTrue(countly.isInitialized())
        assertNotEquals(7, countly.sdkInternalLimits.maxKeyLength)
        countly.halt()
    }
}

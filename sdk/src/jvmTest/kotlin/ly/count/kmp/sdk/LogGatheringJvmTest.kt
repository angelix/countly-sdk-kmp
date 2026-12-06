// Tests for log gathering on the JVM, where nothing restricts an app's work while it is not in front: the timer sends
// the gathered lines that do not fill a batch on every tick, also for an app that never reports a foreground.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.ModuleConfiguration.Companion.logGatheringAllLevels
import ly.count.kmp.sdk.ModuleConfiguration.Companion.logGatheringMaxBufferedLines
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertTrue

class LogGatheringJvmTest {
    @Test
    fun timerTickWithoutAForeground_sendsThePartialBatch() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().defaults().logGatheringOn("gather_id", logGatheringAllLevels, logGatheringMaxBufferedLines).build())
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server))
        runCurrent()
        assertTrue(countly.L.isGatheringLogs())

        countly.L.d("[ModuleEvents] line before the tick")
        countly.onTimer()
        runCurrent()

        val uploaded = server.received.mapNotNull { it.params[ModuleLog.keySdkLogs] }.flatMap { payload ->
            val lines = JSONObject(payload).getJSONArray(ModuleLog.keyBatchLines)
            (0 until lines.length()).map { lines.getJSONObject(it).getString(ModuleLog.keyLineMessage) }
        }
        assertTrue(uploaded.contains("[ModuleEvents] line before the tick"), uploaded.toString())
        countly.halt()
    }
}

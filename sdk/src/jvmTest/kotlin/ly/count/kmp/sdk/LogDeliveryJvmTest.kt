// Tests for the delivery of gathered SDK logs on real threads: a device ID change without merge, which uploads the
// gathered lines while it holds the instance's lock, waits for a delivery under way a bounded time only, as the Android
// SDK does, so an app's log listener that calls the SDK from the delivery's thread holds neither of them up for good,
// the batch that delivery took goes out under the device ID its lines were gathered for, and an interrupt of the
// changing thread ends the wait without ending the change. A batch a delivery holds while the device ID changes with
// merge goes out under the ID the server merges its user into.
package ly.count.kmp.sdk

import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.ModuleConfiguration.Companion.logGatheringAllLevels
import ly.count.kmp.sdk.ModuleConfiguration.Companion.logGatheringMinBatchSize
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LogDeliveryJvmTest {
    private val nextDeviceId = "cly_new_device_id"

    /**
     * The app forwards each log line as a crash breadcrumb, which takes the instance's lock. The delivery's line reaches
     * it while a device ID change without merge holds that lock and goes on to upload the gathered lines: the change
     * waits a second for the delivery, warns, and finishes, and so does the breadcrumb the delivery waits on.
     */
    @Test
    fun deviceIdChangeWhileAListenerOnTheDeliveryWaitsForTheInstance_finishes() = runCountlyTest {
        val scenario = changeDeviceIdWhileTheDeliveryWaitsForTheInstance(interruptTheChange = false)

        scenario.assertTheChangeAndTheDeliveryFinished()
        scenario.countly.halt()
    }

    /** The batch the delivery took before the device ID change is queued under the device ID before the change. */
    @Test
    fun deviceIdChangeWhileADeliveryHoldsItsBatch_theBatchKeepsItsDeviceId() = runCountlyTest {
        val scenario = changeDeviceIdWhileTheDeliveryWaitsForTheInstance(interruptTheChange = false)

        scenario.assertTheChangeAndTheDeliveryFinished()
        assertTrue(scenario.deliveryQueuedItsBatch.await(5, TimeUnit.SECONDS), "the delivery queues its batch")
        val logBatches = (scenario.server.received.map { it.params } + TestUtils.getCurrentRQ(scenario.countly)).filter { ModuleLog.keySdkLogs in it }
        assertTrue(logBatches.isNotEmpty())
        assertEquals(emptyList(), logBatches.filter { it["device_id"] != TestUtils.commonDeviceId }.map { it["device_id"] })
        scenario.countly.halt()
    }

    /**
     * The batch the delivery took before a device ID change with merge is queued after the merge request, so it goes
     * out under the device ID its user was merged into: the server knows the one before no more.
     */
    @Test
    fun deviceIdMergeWhileADeliveryHoldsItsBatch_theBatchGoesOutUnderTheMergedDeviceId() = runCountlyTest {
        val scenario = changeDeviceIdWhileTheDeliveryWaitsForTheInstance(interruptTheChange = false, merge = true)

        assertTrue(!scenario.change.isAlive, "the device ID change finishes")
        assertNull(scenario.changeError.get(), "the device ID change throws nothing")
        assertTrue(scenario.deliveryQueuedItsBatch.await(5, TimeUnit.SECONDS), "the delivery queues its batch")
        //read before the sent ones: a request sent meanwhile is then in both lists, not in neither
        val queued = TestUtils.getCurrentRQ(scenario.countly)
        val requests = scenario.server.received.map { it.params } + queued
        val merge = requests.indexOfFirst { "old_device_id" in it }
        assertTrue(merge >= 0, "the merge request is queued")
        val logBatchesAfterTheMerge = requests.drop(merge + 1).filter { ModuleLog.keySdkLogs in it }
        assertTrue(logBatchesAfterTheMerge.isNotEmpty(), "the batch is queued after the merge request")
        assertEquals(emptyList(), logBatchesAfterTheMerge.filter { it["device_id"] != nextDeviceId }.map { it["device_id"] })
        scenario.countly.halt()
    }

    /**
     * An interrupt of the thread that changes the device ID ends its wait for the delivery as the time limit does: the
     * change goes on to set the next device ID, and the thread is still interrupted afterwards.
     */
    @Test
    fun deviceIdChangeOnAnInterruptedThread_finishesAndLeavesTheThreadInterrupted() = runCountlyTest {
        val scenario = changeDeviceIdWhileTheDeliveryWaitsForTheInstance(interruptTheChange = true)

        scenario.assertTheChangeAndTheDeliveryFinished()
        assertEquals(nextDeviceId, scenario.countly.deviceId().state.value.id)
        assertTrue(scenario.changerWasInterruptedAfterTheChange.get(), "the changing thread is interrupted after the change")
        scenario.countly.halt()
    }

    /** What [changeDeviceIdWhileTheDeliveryWaitsForTheInstance] ran and saw. */
    private class Scenario(val countly: Countly, val server: TestServer, val change: Thread) {
        val breadcrumbAdded = CountDownLatch(1)
        val deliveryQueuedItsBatch = CountDownLatch(1)
        val waitedOut = AtomicBoolean(false)
        val changeError = AtomicReference<Throwable?>(null)
        val changerWasInterruptedAfterTheChange = AtomicBoolean(false)

        fun assertTheChangeAndTheDeliveryFinished() {
            assertTrue(!change.isAlive, "the device ID change finishes; it waits at ${change.stackTrace.take(4).joinToString(" < ")}")
            assertNull(changeError.get(), "the device ID change throws nothing")
            assertTrue(breadcrumbAdded.await(5, TimeUnit.SECONDS), "the breadcrumb the delivery waits on is added")
            assertTrue(waitedOut.get(), "the change warns that it went on without the delivery")
        }
    }

    /**
     * Has a delivery log its batch, which the app's log listener forwards as a crash breadcrumb, while a thread of its
     * own changes the device ID, without merge unless [merge], and holds the instance's lock the breadcrumb needs; that
     * thread is interrupted before the change when [interruptTheChange]. Returns once the change ended, or after 10
     * seconds. The server arms the gather for the first device ID, so every batch belongs to it, and for the ID that
     * one is merged into.
     */
    private fun TestScope.changeDeviceIdWhileTheDeliveryWaitsForTheInstance(interruptTheChange: Boolean, merge: Boolean = false): Scenario {
        val server = TestServer()
        val gatherOn = ServerConfigBuilder().defaults().logGatheringOn("gather_id", logGatheringAllLevels, logGatheringMinBatchSize).build()
        server.route = { request ->
            if (request.params["method"] == "sc" && (merge || request.params["device_id"] == TestUtils.commonDeviceId)) respond(gatherOn) else null
        }
        val countly = Countly()
        val scenario = AtomicReference<Scenario?>(null)
        val change = Thread {
            val running = scenario.get()!!
            if (interruptTheChange) {
                Thread.currentThread().interrupt()
            }
            try {
                if (merge) countly.deviceId().changeWithMerge(nextDeviceId) else countly.deviceId().changeWithoutMerge(nextDeviceId)
            } catch (e: Throwable) {
                running.changeError.set(e)
            }
            running.changerWasInterruptedAfterTheChange.set(Thread.currentThread().isInterrupted)
        }
        change.isDaemon = true
        val started = Scenario(countly, server, change)
        scenario.set(started)
        val changing = AtomicBoolean(false)
        val deliveryLogged = CountDownLatch(1)
        val changeHoldsTheInstance = CountDownLatch(1)
        val forwarding = AtomicBoolean(false)
        val listener = ModuleLog.LogCallback { line, _ ->
            val onChanger = changing.get() && Thread.currentThread() === change
            if (onChanger && line.contains("[DeviceId] Calling 'changeDeviceIdWith")) {
                changeHoldsTheInstance.countDown()
            }
            if (line.contains("[ModuleLog] flushGatheredLogsBeforeDeviceIdChange, a log batch delivery is still running")) {
                started.waitedOut.set(true)
            }
            if (!onChanger && line.contains("[ModuleLog] uploadLogBatch") && forwarding.compareAndSet(false, true)) {
                deliveryLogged.countDown()
                changeHoldsTheInstance.await(5, TimeUnit.SECONDS)
                countly.crashes().addCrashBreadcrumb("a forwarded log line")
                started.breadcrumbAdded.countDown()
            }
            //the queue ticks once it holds the batch
            if (!onChanger && started.breadcrumbAdded.count == 0L && line.contains("[ConnectionQueue] tick")) {
                started.deliveryQueuedItsBatch.countDown()
            }
        }
        val config = TestUtils.createBaseConfig(testScheduler, server).setLogListener(listener)
        config.backgroundDispatcher = Dispatchers.IO.limitedParallelism(1)
        countly.init(config)
        awaitTrue("the server's answer arms the gather") { countly.L.isGatheringLogs() }

        countly.L.flushGatheredLogs()
        assertTrue(deliveryLogged.await(5, TimeUnit.SECONDS), "a delivery logs its batch")
        changing.set(true)
        change.start()
        change.join(10_000)
        return started
    }

    /** Waits up to 5 seconds for [condition], failing with [what] it waited for. */
    private fun awaitTrue(what: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!condition()) {
            assertTrue(System.nanoTime() < deadline, what)
            Thread.sleep(5)
        }
    }
}

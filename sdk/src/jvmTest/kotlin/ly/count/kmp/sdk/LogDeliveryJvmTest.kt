// Tests for the delivery of gathered SDK logs on real threads: a device ID change without merge, which uploads the
// gathered lines while it holds the instance's lock, waits for a delivery under way a bounded time only, as the Android
// SDK does, so an app's log listener that calls the SDK from the delivery's thread holds neither of them up for good.
package ly.count.kmp.sdk

import kotlinx.coroutines.Dispatchers
import ly.count.kmp.sdk.ModuleConfiguration.Companion.logGatheringAllLevels
import ly.count.kmp.sdk.ModuleConfiguration.Companion.logGatheringMinBatchSize
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertTrue

class LogDeliveryJvmTest {
    /**
     * The app forwards each log line as a crash breadcrumb, which takes the instance's lock. The delivery's line reaches
     * it while a device ID change without merge holds that lock and goes on to upload the gathered lines: the change
     * waits a second for the delivery, warns, and finishes, and so does the breadcrumb the delivery waits on.
     */
    @Test
    fun deviceIdChangeWhileAListenerOnTheDeliveryWaitsForTheInstance_finishes() = runCountlyTest {
        val server = TestServer()
        server.respond("/o/sdk", body = ServerConfigBuilder().defaults().logGatheringOn("gather_id", logGatheringAllLevels, logGatheringMinBatchSize).build())
        val countly = Countly()
        val changer = AtomicReference<Thread?>(null)
        val deliveryLogged = CountDownLatch(1)
        val changeHoldsTheInstance = CountDownLatch(1)
        val breadcrumbAdded = CountDownLatch(1)
        val forwarding = AtomicBoolean(false)
        val waitedOut = AtomicBoolean(false)
        val listener = ModuleLog.LogCallback { line, _ ->
            val onChanger = Thread.currentThread() === changer.get()
            if (onChanger && line.contains("[DeviceId] Calling 'changeDeviceIdWithoutMerge'")) {
                changeHoldsTheInstance.countDown()
            }
            if (line.contains("[ModuleLog] flushGatheredLogsBeforeDeviceIdChange, a log batch delivery is still running")) {
                waitedOut.set(true)
            }
            if (!onChanger && line.contains("[ModuleLog] uploadLogBatch") && forwarding.compareAndSet(false, true)) {
                deliveryLogged.countDown()
                changeHoldsTheInstance.await(5, TimeUnit.SECONDS)
                countly.crashes().addCrashBreadcrumb("a forwarded log line")
                breadcrumbAdded.countDown()
            }
        }
        val config = TestUtils.createBaseConfig(testScheduler, server).setLogListener(listener)
        config.backgroundDispatcher = Dispatchers.IO.limitedParallelism(1)
        countly.init(config)
        awaitTrue("the server's answer arms the gather") { countly.L.isGatheringLogs() }

        countly.L.flushGatheredLogs()
        assertTrue(deliveryLogged.await(5, TimeUnit.SECONDS), "a delivery logs its batch")
        val change = Thread { countly.deviceId().changeWithoutMerge("cly_new_device_id") }
        change.isDaemon = true
        changer.set(change)
        change.start()
        change.join(10_000)

        assertTrue(!change.isAlive, "the device ID change finishes; it waits at ${change.stackTrace.take(4).joinToString(" < ")}")
        assertTrue(breadcrumbAdded.await(5, TimeUnit.SECONDS), "the breadcrumb the delivery waits on is added")
        assertTrue(waitedOut.get(), "the change warns that it went on without the delivery")
        countly.halt()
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

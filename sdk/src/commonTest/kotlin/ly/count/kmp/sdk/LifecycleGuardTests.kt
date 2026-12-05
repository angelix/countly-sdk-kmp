// Tests for using an instance outside its life: the accessors before init and after halt, init after halt,
// and a halt racing a flush on another thread.
package ly.count.kmp.sdk

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LifecycleGuardTests {
    /** An accessor before init logs upstream's warning and throws, naming the init call. */
    @Test
    fun accessorBeforeInitThrows() {
        val e = assertFailsWith<IllegalStateException> { Countly().consent() }
        assertEquals("Countly.sharedInstance().init must be called before accessing consent", e.message)
    }

    @Test
    fun accessorBeforeInitLogsTheUpstreamWarning() {
        val log = LogRecorder()
        val countly = Countly()
        countly.L.SetListener(log)

        assertFailsWith<IllegalStateException> { countly.requestQueue() }
        assertFailsWith<IllegalStateException> { countly.deviceId() }

        assertTrue(log.has(ModuleLog.LogLevel.Warning, "Countly.sharedInstance().init must be called before accessing request queue"))
        assertTrue(log.has(ModuleLog.LogLevel.Error, "Countly.sharedInstance().init must be called before accessing deviceId"))
    }

    @Test
    fun accessorAfterHaltThrows() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        countly.halt()

        val e = assertFailsWith<IllegalStateException> { countly.deviceId() }
        assertEquals("Countly.sharedInstance().init must be called before accessing deviceId", e.message)
    }

    @Test
    fun isInitializedFalseAfterHalt() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        assertTrue(countly.isInitialized())

        countly.halt()

        assertFalse(countly.isInitialized())
    }

    /** An instance initialised again after halt works with the fresh config: a direct request reaches the server. */
    @Test
    fun initAfterHaltWorks() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        countly.halt()
        val server = TestServer(StandardTestDispatcher(testScheduler))

        countly.init(TestUtils.createBaseConfig(testScheduler, server))
        countly.requestQueue().addDirectRequest(mapOf("after" to "halt"))
        runCurrent()

        assertEquals(listOf("halt"), server.received.mapNotNull { it.params["after"] })
        countly.halt()
    }

    /** A halt on another thread while a flush runs lets no exception escape either call. */
    @Test
    fun haltFromAnotherThreadDuringFlush() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.backgroundDispatcher = Dispatchers.Default
        val countly = Countly().init(config)
        val requestQueue = countly.requestQueue()

        withContext(Dispatchers.Default) {
            val flushing = async {
                repeat(200) {
                    requestQueue.addDirectRequest(mapOf("n" to "$it"))
                    requestQueue.attemptToSendStoredRequests()
                }
            }
            val halting = async { countly.halt() }
            halting.await()
            flushing.await()
        }

        assertFalse(countly.isInitialized())
    }
}

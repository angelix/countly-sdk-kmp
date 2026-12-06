// Tests for the observable state the SDK offers on top of upstream's API: whether an instance is initialised,
// the consent state, the device ID, the SDK's log messages, and the suspending write of the explicit storage
// caches.
package ly.count.kmp.sdk

import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StateFlowsTests {
    @Test
    fun initializedFollowsInitAndHalt() = runCountlyTest {
        val countly = Countly()
        assertFalse(countly.initialized.value)

        countly.init(TestUtils.createBaseConfig(testScheduler))
        assertTrue(countly.initialized.value)

        countly.halt()
        assertFalse(countly.initialized.value)
    }

    /** The consent state lists every known feature, and follows giving and removing consent. */
    @Test
    fun consentStateReflectsGiveAndRemove() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).setRequiresConsent(true))
        val consent = countly.consent()
        assertEquals(ModuleConsent.validFeatureNames.toList(), consent.state.value.keys.toList())
        assertTrue(consent.state.value.values.none { it })

        consent.giveConsent(arrayOf(Countly.CountlyFeatureNames.events, Countly.CountlyFeatureNames.views))
        assertEquals(setOf("events", "views"), consent.state.value.filterValues { it }.keys)

        consent.removeConsent(arrayOf(Countly.CountlyFeatureNames.events))
        assertEquals(setOf("views"), consent.state.value.filterValues { it }.keys)
        countly.halt()
    }

    /** Without required consent every feature counts as given. */
    @Test
    fun consentStateIsAllGivenWhenConsentIsNotRequired() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        assertTrue(countly.consent().state.value.values.all { it })
        countly.halt()
    }

    @Test
    fun deviceIdStateFollowsChangeWithoutMerge() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        val deviceId = countly.deviceId()
        assertEquals(DeviceIdState(TestUtils.commonDeviceId, DeviceIdType.DEVELOPER_SUPPLIED), deviceId.state.value)

        deviceId.changeWithoutMerge("new")

        assertEquals(DeviceIdState("new", DeviceIdType.DEVELOPER_SUPPLIED), deviceId.state.value)
        countly.halt()
    }

    @Test
    fun esWriteCachesToPersistenceAndWaitReturnsTrueInExplicitMode() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler).enableExplicitStorageMode()
        val countly = Countly().init(config)
        countly.requestQueue().addDirectRequest(mapOf("cached" to "yes"))
        assertEquals(0, CountlyStore(config.storageOverride!!, ModuleLog()).getRequests().size)

        assertTrue(countly.requestQueue().esWriteCachesToPersistenceAndWait())

        assertEquals(1, CountlyStore(config.storageOverride!!, ModuleLog()).getRequests().size)
        countly.halt()
    }

    @Test
    fun esWriteCachesToPersistenceAndWaitReturnsFalseOutsideExplicitMode() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        assertFalse(countly.requestQueue().esWriteCachesToPersistenceAndWait())
        countly.halt()
    }

    /** The log messages flow carries what the SDK logs while it is collected, without console logging. */
    @Test
    fun logMessagesEmitsWhileCollected() = runCountlyTest {
        val countly = Countly()
        val received = mutableListOf<LogMessage>()
        val collector = launch { countly.logMessages.collect { received += it } }
        runCurrent()

        countly.setLoggingEnabled(false)
        countly.L.i("a line")
        runCurrent()

        assertTrue(received.contains(LogMessage(ModuleLog.LogLevel.Info, "a line")))
        collector.cancel()
    }

    /** A collector that falls behind gets the newest 64 lines it has not taken; older ones are dropped for it. */
    @Test
    fun logMessagesKeepsTheNewest64LinesForASlowCollector() = runCountlyTest {
        val countly = Countly()
        val received = mutableListOf<String>()
        val collector = launch { countly.logMessages.collect { received += it.message } }
        runCurrent()

        for (line in 0 until 100) {
            countly.L.i("line $line")
        }
        runCurrent()

        assertEquals((36 until 100).map { "line $it" }, received)
        collector.cancel()
    }

    /** A late collector does not see what was logged before it subscribed. */
    @Test
    fun logMessagesDoesNotReplay() = runCountlyTest {
        val countly = Countly()
        countly.L.i("before")
        val next = async { countly.logMessages.first() }
        runCurrent()

        countly.L.i("after")
        assertEquals(LogMessage(ModuleLog.LogLevel.Info, "after"), next.await())
    }
}

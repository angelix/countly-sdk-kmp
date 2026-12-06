// Tests that reading the remote config values never waits on the instance's lock: another thread holds the lock,
// for a long stretch or on and off, while the reads are timed. Ported from the Countly Android SDK's
// RemoteConfigAnrTest, with a coroutine on another thread holding the lock where upstream's thread held the
// instance's monitor, and without printing the timings.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlin.time.measureTime

class RemoteConfigAnrTest {
    /** Keeps the current thread busy for [duration] without suspending. */
    private fun busyFor(duration: Duration, until: () -> Boolean = { false }) {
        val start = TimeSource.Monotonic.markNow()
        while (start.elapsedNow() < duration && !until()) {
            //spinning, so that whatever lock this thread holds stays held
        }
    }

    @Test
    fun testRemoteConfigAccessUnderContention() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        val remoteConfig = countly.remoteConfig()

        // Baseline latencies
        val baselineGetValue = measureTime { remoteConfig.getValue("test_key") }
        val baselineGetValues = measureTime { remoteConfig.getValues() }
        val baselineGetValueAndEnroll = measureTime { remoteConfig.getValueAndEnroll("test_key_2") }
        val baselineGetAllValuesAndEnroll = measureTime { remoteConfig.getAllValuesAndEnroll() }

        // Create contention by holding the instance's lock for 4 seconds, or until the reads are done
        val lockAcquired = CompletableDeferred<Unit>()
        val readsDone = CompletableDeferred<Unit>()
        lateinit var contested: List<Duration>
        withContext(Dispatchers.Default) {
            val locker = async {
                synchronized(countly.lock) {
                    lockAcquired.complete(Unit)
                    busyFor(4.seconds) { readsDone.isCompleted }
                }
            }
            lockAcquired.await()

            contested = listOf(
                measureTime { remoteConfig.getValue("test_key") },
                measureTime { remoteConfig.getValues() },
                measureTime { remoteConfig.getValueAndEnroll("test_key_2") },
                measureTime { remoteConfig.getAllValuesAndEnroll() },
            )
            readsDone.complete(Unit)
            locker.await()
        }
        val baseline = listOf(baselineGetValue, baselineGetValues, baselineGetValueAndEnroll, baselineGetAllValuesAndEnroll)
        val names = listOf("getValue", "getValues", "getValueAndEnroll", "getAllValuesAndEnroll")

        for (i in names.indices) {
            // Reasonable baseline expectations (< 500ms each)
            assertTrue(baseline[i] < 500.milliseconds, "Baseline ${names[i]} high: ${baseline[i]}")
            // Contested calls should not block near 4s. Ensure < 1500ms and not >=3000ms.
            assertTrue(contested[i] < 1500.milliseconds, "Contested ${names[i]} too high: ${contested[i]}")
            assertFalse(contested[i] >= 3000.milliseconds, "${names[i]} appears blocked, ANR adjacent")
            // Relative inflation guard: contested no more than 10x baseline (allows some noise)
            assertTrue(contested[i] <= maxOf(50.milliseconds, baseline[i] * 10), "${names[i]} inflation too large: ${contested[i]} against ${baseline[i]}")
        }
        countly.halt()
    }

    @Test
    fun stressTestRemoteConfigAccessUnderContention() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        val remoteConfig = countly.remoteConfig()
        val iterations = 100

        // Warm-up baseline (single call per method) to initialize any lazy structures
        remoteConfig.getValue("stress_key")
        remoteConfig.getValues()

        var maxGetValue = Duration.ZERO
        var maxGetValues = Duration.ZERO
        var sumGetValue = Duration.ZERO
        var sumGetValues = Duration.ZERO

        // Hold the instance's lock on and off, until the reads are done
        val started = CompletableDeferred<Unit>()
        val readsDone = CompletableDeferred<Unit>()
        withContext(Dispatchers.Default) {
            val contender = async {
                while (!readsDone.isCompleted) {
                    synchronized(countly.lock) {
                        started.complete(Unit)
                        busyFor(80.milliseconds)
                    }
                    busyFor(20.milliseconds)
                }
            }
            started.await()

            repeat(iterations) {
                val gv = measureTime { remoteConfig.getValue("stress_key") }
                val gvs = measureTime { remoteConfig.getValues() }
                sumGetValue += gv
                sumGetValues += gvs
                if (gv > maxGetValue) maxGetValue = gv
                if (gvs > maxGetValues) maxGetValues = gvs
            }
            readsDone.complete(Unit)
            contender.await()
        }

        val avgGetValue = sumGetValue / iterations
        val avgGetValues = sumGetValues / iterations

        // average should be under 200ms, max should not exceed 1000ms under intermittent contention.
        assertTrue(avgGetValue < 200.milliseconds, "getValue average too high: $avgGetValue")
        assertTrue(avgGetValues < 200.milliseconds, "getValues average too high: $avgGetValues")
        assertTrue(maxGetValue < 1000.milliseconds, "getValue max spike too large: $maxGetValue")
        assertTrue(maxGetValues < 1000.milliseconds, "getValues max spike too large: $maxGetValues")
        countly.halt()
    }
}

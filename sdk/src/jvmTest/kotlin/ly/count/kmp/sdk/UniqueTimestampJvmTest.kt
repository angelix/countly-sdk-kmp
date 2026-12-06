// Tests for the SDK's unique timestamps drawn from two threads at once: the clock is read under the lock a timestamp is
// drawn under, so a thread held up with its reading is not taken for the clock going back.
package ly.count.kmp.sdk

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class UniqueTimestampJvmTest {
    @AfterTest
    fun tearDown() = restoreSystemTime()

    /**
     * A thread is held up while it reads the clock, and another thread reads a later time meanwhile, where it can:
     * no timestamp is handed out twice.
     */
    @Test
    fun threadHeldUpWithItsClockReading_noTimestampIsHandedOutTwice() {
        val firstReadingStarted = CountDownLatch(1)
        val otherThreadDrew = CountDownLatch(1)
        val readings = AtomicInteger(0)
        UtilsTime.clock = object : Clock {
            override fun now(): Instant {
                if (readings.getAndIncrement() > 0) {
                    return Instant.fromEpochMilliseconds(1_001)
                }
                firstReadingStarted.countDown()
                otherThreadDrew.await(300, TimeUnit.MILLISECONDS)
                return Instant.fromEpochMilliseconds(1_000)
            }
        }
        val heldUp = AtomicLong()
        val first = Thread { heldUp.set(UtilsTime.currentTimestampMs()) }
        first.isDaemon = true
        first.start()
        assertTrue(firstReadingStarted.await(5, TimeUnit.SECONDS), "the first thread reads the clock")

        val meanwhile = UtilsTime.currentTimestampMs()
        otherThreadDrew.countDown()
        first.join(5_000)
        val afterwards = UtilsTime.currentTimestampMs()

        val drawn = listOf(heldUp.get(), meanwhile, afterwards)
        assertEquals(drawn.distinct(), drawn)
    }
}

// Tests for the processor stop flag of a request queue under two threads: the end of a processor forgets it without
// dropping the processor a tick started at the same moment, which a queue that takes the storage over has to wait for.
package ly.count.kmp.sdk

import kotlinx.coroutines.Job
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals

class ProcessorStopFlagJvmTest {
    /**
     * One thread ends a processor while another notes the next one, many times over: the next one is always kept. The
     * two threads spin on the round's number, so that they act within the same moment.
     */
    @Test
    fun endOfAProcessor_keepsTheProcessorStartedAtTheSameMoment() {
        val rounds = 200_000
        val flag = ProcessorStopFlag()
        val ended = Job()
        val started = Job()
        val round = AtomicInteger(0)
        val acted = AtomicInteger(0)
        val dropped = AtomicInteger(0)
        val actor = { act: () -> Unit ->
            thread(isDaemon = true) {
                var seen = 0
                while (seen < rounds) {
                    if (round.get() > seen) {
                        seen++
                        act()
                        acted.incrementAndGet()
                    }
                }
            }
        }
        val ending = actor { flag.ended(ended) }
        val starting = actor { flag.running = started }

        for (number in 1..rounds) {
            flag.running = ended
            round.set(number)
            while (acted.get() < 2 * number) {
                Thread.onSpinWait()
            }
            if (flag.running !== started) {
                dropped.incrementAndGet()
            }
        }
        ending.join(5_000)
        starting.join(5_000)

        assertEquals(0, dropped.get(), "rounds in which the processor started at the end of another was dropped")
    }
}

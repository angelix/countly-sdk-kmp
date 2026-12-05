// Tests for the performance counters: durations and values add up per key, and the results print as
// sorted lines with six decimals.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class PerformanceCounterCollectorTests {
    @Test
    fun trackCounterAddsUp() {
        val pcc = PerformanceCounterCollector()
        pcc.TrackCounter("a", 1.5)
        pcc.TrackCounter("a", 0.25)
        assertEquals("a - 1.750000\n", pcc.ReturnResults())
    }

    @Test
    fun trackCounterTimeNsCountsSeconds() {
        val pcc = PerformanceCounterCollector()
        pcc.TrackCounterTimeNs("t", 2_500_000_000L)
        pcc.TrackCounterTimeNs("t", 1_000L)
        assertEquals("t - 2.500001\n", pcc.ReturnResults())
    }

    @Test
    fun resultsAreSortedAndRoundedToSixDecimals() {
        val pcc = PerformanceCounterCollector()
        pcc.TrackCounter("b", 1.2345678)
        pcc.TrackCounter("a", 12.0)
        pcc.TrackCounter("c", 0.0000004)
        assertEquals("a - 12.000000\nb - 1.234568\nc - 0.000000\n", pcc.ReturnResults())
    }

    @Test
    fun clearForgetsEveryCounter() {
        val pcc = PerformanceCounterCollector()
        pcc.TrackCounter("a", 1.0)
        pcc.Clear()
        assertEquals("", pcc.ReturnResults())
    }

    @Test
    fun negativeValueIsWarnedAboutAndStillAdded() {
        val warnings = mutableListOf<String>()
        val pcc = PerformanceCounterCollector { warnings += it }
        pcc.TrackCounter("n", -0.5)
        assertEquals("n - -0.500000\n", pcc.ReturnResults())
        assertEquals(listOf("Problem, we should only log positive values"), warnings)
    }
}

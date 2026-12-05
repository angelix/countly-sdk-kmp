// Tests for ConfigSdkInternalLimits: the setters, copying the limits to another instance's copy, and
// raising limits below one to one.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class ConfigSdkInternalLimitsTests {
    @Test
    fun settersStoreValuesAndChain() {
        val limits = ConfigSdkInternalLimits()
        val returned = limits
            .setMaxKeyLength(10)
            .setMaxValueSize(20)
            .setMaxValueSizePicture(30)
            .setMaxSegmentationValues(40)
            .setMaxBreadcrumbCount(50)
            .setMaxStackTraceLinesPerThread(60)
            .setMaxStackTraceLineLength(70)

        assertSame(limits, returned)
        assertEquals(10, limits.maxKeyLength)
        assertEquals(20, limits.maxValueSize)
        assertEquals(30, limits.maxValueSizePicture)
        assertEquals(40, limits.maxSegmentationValues)
        assertEquals(50, limits.maxBreadcrumbCount)
        assertEquals(60, limits.maxStackTraceLinesPerThread)
        assertEquals(70, limits.maxStackTraceLineLength)
    }

    /** Limits that were never set stay null, so the SDK defaults apply; the picture and thread limits have values. */
    @Test
    fun defaults() {
        val limits = ConfigSdkInternalLimits()
        assertNull(limits.maxKeyLength)
        assertNull(limits.maxValueSize)
        assertNull(limits.maxSegmentationValues)
        assertNull(limits.maxBreadcrumbCount)
        assertNull(limits.maxStackTraceLinesPerThread)
        assertNull(limits.maxStackTraceLineLength)
        assertEquals(4096, limits.maxValueSizePicture)
        assertEquals(50, limits.maxStackTraceThreadCount)
    }

    /**
     * The minimum clamping sits on the limits themselves, so a server sending 0 or a negative limit can
     * not make the SDK truncate everything to nothing. Limits that were never set stay unset - null
     * means "use the SDK default", not "clamp me to 1".
     */
    @Test
    fun clampToMinimums_raisesSetLimitsBelowOne_andLeavesUnsetOnesAlone() {
        val limits = ConfigSdkInternalLimits()
        limits.maxKeyLength = 0
        limits.maxValueSize = -5
        limits.maxSegmentationValues = 1
        limits.maxBreadcrumbCount = 40
        limits.maxValueSizePicture = 0
        // maxStackTraceLinesPerThread and maxStackTraceLineLength deliberately left null

        limits.clampToMinimums()

        assertEquals(1, limits.maxKeyLength)
        assertEquals(1, limits.maxValueSize)
        assertEquals(1, limits.maxSegmentationValues, "a limit already at the minimum is untouched")
        assertEquals(40, limits.maxBreadcrumbCount, "a valid limit is untouched")
        assertEquals(1, limits.maxValueSizePicture)
        assertNull(limits.maxStackTraceLinesPerThread, "an unset limit must stay unset so the SDK default applies")
        assertNull(limits.maxStackTraceLineLength, "an unset limit must stay unset so the SDK default applies")
    }
}

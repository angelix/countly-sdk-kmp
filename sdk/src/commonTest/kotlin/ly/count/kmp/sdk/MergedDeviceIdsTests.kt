// Tests for following a device ID through the merges of a run: to the ID it was merged into, through several merges,
// and back to an ID that an earlier merge left.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MergedDeviceIdsTests {
    private val merged = MergedDeviceIds()

    @Test
    fun idNeverMerged_staysAsItIs() {
        merged.merge("first", "second")

        assertEquals("other", merged.current("other"))
        assertEquals("second", merged.current("second"))
        assertNull(merged.current(null))
    }

    @Test
    fun mergedId_isKnownUnderTheIdItWasMergedInto() {
        merged.merge("first", "second")

        assertEquals("second", merged.current("first"))
    }

    /** An ID merged into one that was merged again is known under the last. */
    @Test
    fun idMergedTwice_isKnownUnderTheLastId() {
        merged.merge("first", "second")
        merged.merge("second", "third")

        assertEquals("third", merged.current("first"))
        assertEquals("third", merged.current("second"))
    }

    /** A merge back into an ID that was merged away before makes that ID the user's again. */
    @Test
    fun idMergedBackInto_isTheUsersAgain() {
        merged.merge("first", "second")
        merged.merge("second", "first")

        assertEquals("first", merged.current("first"))
        assertEquals("first", merged.current("second"))
    }

    /** Merges that come round to an earlier ID end at it. */
    @Test
    fun mergesComingRoundToAnEarlierId_endAtIt() {
        merged.merge("first", "second")
        merged.merge("second", "third")
        merged.merge("third", "first")

        assertEquals("first", merged.current("first"))
        assertEquals("first", merged.current("second"))
        assertEquals("first", merged.current("third"))
    }

    @Test
    fun clear_forgetsEveryMerge() {
        merged.merge("first", "second")

        merged.clear()

        assertEquals("first", merged.current("first"))
    }
}

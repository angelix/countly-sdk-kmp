// Tests for the segmentation field the sample's event, view and trace actions share: "key=value"
// pieces become a map whose numbers are numbers, so the dashboard can sum and chart them.
package ly.count.kmp.sample

import kotlin.test.Test
import kotlin.test.assertEquals

class SegmentationTest {
    @Test
    fun empty_givesEmpty() {
        assertEquals(emptyMap(), parseSegmentation(""))
        assertEquals(emptyMap(), parseSegmentation("  "))
    }

    @Test
    fun typesTheValues() {
        assertEquals(mapOf("a" to 1, "b" to 2.5, "c" to "x"), parseSegmentation("a=1, b=2.5, c=x"))
    }

    @Test
    fun skipsPiecesWithoutAKey() {
        assertEquals(mapOf("e" to "f"), parseSegmentation("=1, d, e=f"))
    }
}

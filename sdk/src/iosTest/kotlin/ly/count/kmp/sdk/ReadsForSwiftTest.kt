// Tests for the reads of a crash and of an experiment that an app written in Swift makes: the keys first, and then the
// value of each, as Swift export can not hand over the collections themselves.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReadsForSwiftTest {
    private val crash = CrashData(
        stackTrace = "stack",
        crashSegmentation = mutableMapOf("cart" to "empty", "items" to 3, "none" to null),
        breadcrumbs = mutableListOf("first", "second"),
        crashMetrics = mutableMapOf("_os" to "iOS", "_run" to 12L),
        fatal = false,
    )

    private val experiment = ExperimentInformation(
        experimentID = "id",
        experimentName = "name",
        experimentDescription = "",
        currentVariant = "B",
        variants = mapOf("A" to mapOf("color" to "red"), "B" to mapOf("color" to "blue", "size" to 2)),
    )

    @Test
    fun crashSegmentation_isReadKeyByKey() {
        assertEquals(listOf("cart", "items", "none"), crash.crashSegmentationKeys())
        assertEquals("empty", crash.crashSegmentationValue("cart"))
        assertEquals(3, crash.crashSegmentationValue("items"))
        assertNull(crash.crashSegmentationValue("none"))
        assertNull(crash.crashSegmentationValue("not there"))
    }

    @Test
    fun crashMetrics_areReadKeyByKey() {
        assertEquals(listOf("_os", "_run"), crash.crashMetricsKeys())
        assertEquals("iOS", crash.crashMetricsValue("_os"))
        assertEquals(12L, crash.crashMetricsValue("_run"))
        assertNull(crash.crashMetricsValue("not there"))
    }

    /** The list is a copy: a breadcrumb added to the crash afterwards is not in it. */
    @Test
    fun breadcrumbs_areACopyOldestFirst() {
        val breadcrumbs = crash.breadcrumbList()

        crash.getBreadcrumbs().add("third")

        assertEquals(listOf("first", "second"), breadcrumbs)
    }

    @Test
    fun variants_areReadByNameAndKey() {
        assertEquals(listOf("A", "B"), experiment.variantNames())
        assertEquals(listOf("color", "size"), experiment.variantKeys("B"))
        assertEquals("blue", experiment.variantValue("B", "color"))
        assertEquals(2, experiment.variantValue("B", "size"))
    }

    @Test
    fun variantThatIsNotThere_hasNoKeysAndNoValue() {
        assertEquals(emptyList(), experiment.variantKeys("C"))
        assertNull(experiment.variantValue("C", "color"))
        assertNull(experiment.variantValue("A", "size"))
    }
}

// Tests for the crash data a crash filter sees and may change: its fields, the null values its setters ignore, and
// which fields count as changed, whether through a setter or by changing a field's map or list in place. Ported from
// the Countly Android SDK's CrashDataTests.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrashDataTests {
    private fun crashData(
        crashSegmentation: MutableMap<String, Any?> = LinkedHashMap(),
        breadcrumbs: MutableList<String> = ArrayList(),
        crashMetrics: MutableMap<String, Any?> = LinkedHashMap(),
    ): CrashData = CrashData("ST", crashSegmentation, breadcrumbs, crashMetrics, true)

    @Test
    fun testConstructor() {
        val crashSegmentation = mutableMapOf<String, Any?>("key" to "value")
        val breadcrumbs = mutableListOf("key", "value")
        val crashMetrics = mutableMapOf<String, Any?>("key" to "value")

        val crashData = CrashData("ST", crashSegmentation, breadcrumbs, crashMetrics, true)
        assertEquals("ST", crashData.getStackTrace())
        assertEquals(crashSegmentation, crashData.getCrashSegmentation())
        assertEquals(breadcrumbs, crashData.getBreadcrumbs())
        assertEquals(crashMetrics, crashData.getCrashMetrics())
        assertTrue(crashData.getFatal())
    }

    @Test
    fun getBreadcrumbsAsString() {
        val crashData = crashData(breadcrumbs = mutableListOf("key", "value"))
        assertEquals("key\nvalue\n", crashData.getBreadcrumbsAsString())
    }

    @Test
    fun setStackTrace() {
        val crashData = crashData()
        crashData.setStackTrace("ST2")
        crashData.calculateChangedFields()
        assertEquals("ST2", crashData.getStackTrace())
        validateChanged(crashData, true, false, false, false, false)
    }

    @Test
    fun setCrashSegmentation() {
        val crashData = crashData()
        val crashSegmentation = mutableMapOf<String, Any?>("key" to "value")
        crashData.setCrashSegmentation(crashSegmentation)
        crashData.calculateChangedFields()
        assertEquals(crashSegmentation, crashData.getCrashSegmentation())
        validateChanged(crashData, false, true, false, false, false)
    }

    @Test
    fun setBreadcrumbs() {
        val crashData = crashData()
        val breadcrumbs = mutableListOf("key", "value")
        crashData.setBreadcrumbs(breadcrumbs)
        crashData.calculateChangedFields()
        assertEquals(breadcrumbs, crashData.getBreadcrumbs())
        validateChanged(crashData, false, false, true, false, false)
    }

    @Test
    fun setCrashMetrics() {
        val crashData = crashData()
        val crashMetrics = mutableMapOf<String, Any?>("key" to "value")
        crashData.setCrashMetrics(crashMetrics)
        crashData.calculateChangedFields()
        assertEquals(crashMetrics, crashData.getCrashMetrics())
        validateChanged(crashData, false, false, false, true, false)
    }

    @Test
    fun setFatal() {
        val crashData = crashData()
        crashData.setFatal(false)
        crashData.calculateChangedFields()
        assertFalse(crashData.getFatal())
        validateChanged(crashData, false, false, false, false, true)
    }

    @Test
    fun setMultipleProperties() {
        val crashData = crashData()
        crashData.setCrashSegmentation(mutableMapOf("key" to "value"))
        crashData.setBreadcrumbs(mutableListOf("key", "value"))
        crashData.setCrashMetrics(mutableMapOf("key" to "value"))
        crashData.setFatal(false)
        crashData.calculateChangedFields()
        validateChanged(crashData, false, true, true, true, true)
    }

    @Test
    fun setAllProperties() {
        val crashData = crashData()
        crashData.setCrashSegmentation(mutableMapOf("key" to "value"))
        crashData.setBreadcrumbs(mutableListOf("key", "value"))
        crashData.setCrashMetrics(mutableMapOf("key" to "value"))
        crashData.setFatal(false)
        crashData.setStackTrace("ST2")
        crashData.calculateChangedFields()
        validateChanged(crashData, true, true, true, true, true)
    }

    @Test
    fun setBreadcrumbs_null() {
        val crashData = crashData()
        crashData.setBreadcrumbs(null)
        assertEquals(emptyList(), crashData.getBreadcrumbs())
        validateChanged(crashData, false, false, false, false, false)
    }

    @Test
    fun setCrashSegmentation_null() {
        val crashData = crashData()
        crashData.setCrashSegmentation(null)
        assertEquals(emptyMap(), crashData.getCrashSegmentation())
        validateChanged(crashData, false, false, false, false, false)
    }

    @Test
    fun setCrashMetrics_null() {
        val crashMetrics = mutableMapOf<String, Any?>("key" to "value")
        val crashData = crashData(crashMetrics = crashMetrics)
        crashData.setCrashMetrics(null)
        assertEquals(crashMetrics, crashData.getCrashMetrics())
        validateChanged(crashData, false, false, false, false, false)
    }

    @Test
    fun setStackTrace_null() {
        val crashData = crashData()
        crashData.setStackTrace(null)
        assertEquals("ST", crashData.getStackTrace())
        validateChanged(crashData, false, false, false, false, false)
    }

    @Test
    fun setStackTrace_empty() {
        val crashData = crashData()
        crashData.setStackTrace("")
        crashData.calculateChangedFields()
        assertEquals("", crashData.getStackTrace())
        validateChanged(crashData, true, false, false, false, false)
    }

    @Test
    fun setBreadcrumbs_empty() {
        val crashData = crashData(breadcrumbs = mutableListOf("key"))
        crashData.setBreadcrumbs(ArrayList())
        crashData.calculateChangedFields()
        assertEquals(emptyList(), crashData.getBreadcrumbs())
        validateChanged(crashData, false, false, true, false, false)
    }

    @Test
    fun setStackTrace_same() {
        val crashData = crashData()
        crashData.setStackTrace("ST")
        assertEquals("ST", crashData.getStackTrace())
        validateChanged(crashData, false, false, false, false, false)
    }

    @Test
    fun setCrashSegmentation_same() {
        val crashSegmentation = mutableMapOf<String, Any?>("key" to "value")
        val crashData = crashData(crashSegmentation = crashSegmentation)
        crashData.setCrashSegmentation(crashSegmentation)
        assertEquals(crashSegmentation, crashData.getCrashSegmentation())
        validateChanged(crashData, false, false, false, false, false)
    }

    @Test
    fun setBreadcrumbs_same() {
        val breadcrumbs = mutableListOf("key")
        val crashData = crashData(breadcrumbs = breadcrumbs)
        crashData.setBreadcrumbs(breadcrumbs)
        assertEquals(breadcrumbs, crashData.getBreadcrumbs())
        validateChanged(crashData, false, false, false, false, false)
    }

    @Test
    fun setCrashMetrics_same() {
        val crashMetrics = mutableMapOf<String, Any?>("key" to "value")
        val crashData = crashData(crashMetrics = crashMetrics)
        crashData.setCrashMetrics(crashMetrics)
        assertEquals(crashMetrics, crashData.getCrashMetrics())
        validateChanged(crashData, false, false, false, false, false)
    }

    @Test
    fun setFatal_same() {
        val crashData = crashData()
        crashData.setFatal(true)
        assertTrue(crashData.getFatal())
        validateChanged(crashData, false, false, false, false, false)
    }

    @Test
    fun setBreadcrumbs_withoutSetter() {
        val crashData = crashData(breadcrumbs = mutableListOf("key"))
        crashData.getBreadcrumbs().add("value")
        crashData.calculateChangedFields()
        validateChanged(crashData, false, false, true, false, false)
        assertEquals("key\nvalue\n", crashData.getBreadcrumbsAsString())
    }

    @Test
    fun setCrashSegmentation_withoutSetter() {
        val crashData = crashData(crashSegmentation = mutableMapOf("key" to "value"))
        crashData.getCrashSegmentation()["key2"] = "value2"
        crashData.calculateChangedFields()
        validateChanged(crashData, false, true, false, false, false)
        assertEquals("value2", crashData.getCrashSegmentation()["key2"])
    }

    @Test
    fun setCrashMetrics_withoutSetter() {
        val crashData = crashData(crashMetrics = mutableMapOf("key" to "value"))
        crashData.getCrashMetrics()["key2"] = "value2"
        crashData.calculateChangedFields()
        validateChanged(crashData, false, false, false, true, false)
        assertEquals("value2", crashData.getCrashMetrics()["key2"])
    }

    /** The changed fields as a number: the stack trace is the highest of the five bits, the fatal flag the lowest. */
    /**
     * The setters take collections that can not be changed, as an app written in Swift hands them in, and the crash
     * data keeps a copy of each that can be.
     */
    @Test
    fun setters_takeReadOnlyCollections_andKeepThemChangeable() {
        val crashData = crashData()
        val crashSegmentation: Map<String, Any?> = mapOf("a" to 1)
        val crashMetrics: Map<String, Any?> = mapOf("m" to "1")
        val breadcrumbs: List<String> = listOf("b")

        crashData.setCrashSegmentation(crashSegmentation)
        crashData.setCrashMetrics(crashMetrics)
        crashData.setBreadcrumbs(breadcrumbs)
        crashData.getCrashSegmentation()["c"] = 2
        crashData.getCrashMetrics()["n"] = "2"
        crashData.getBreadcrumbs().add("d")

        assertEquals(mapOf<String, Any?>("a" to 1, "c" to 2), crashData.getCrashSegmentation())
        assertEquals(mapOf<String, Any?>("m" to "1", "n" to "2"), crashData.getCrashMetrics())
        assertEquals(listOf("b", "d"), crashData.getBreadcrumbs())
        assertEquals(mapOf<String, Any?>("a" to 1), crashSegmentation)
        assertEquals(mapOf<String, Any?>("m" to "1"), crashMetrics)
        assertEquals(listOf("b"), breadcrumbs)
    }

    private fun validateChanged(
        crashData: CrashData,
        stackTraceChanged: Boolean,
        crashSegmentationChanged: Boolean,
        breadcrumbsChanged: Boolean,
        crashMetricsChanged: Boolean,
        fatalChanged: Boolean,
    ) {
        val changedFields = listOf(stackTraceChanged, crashSegmentationChanged, breadcrumbsChanged, crashMetricsChanged, fatalChanged)
        val expected = changedFields.foldIndexed(0) { i, result, changed -> if (changed) result or (1 shl (changedFields.size - 1 - i)) else result }
        assertEquals(expected, crashData.getChangedFieldsAsInt())
    }
}

// Tests for UtilsListingFilters: the event, user property and segmentation filters the server's
// behavior settings set, as allow lists and block lists, and the empty lists that allow everything.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.ConfigurationProvider.FilterList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UtilsListingFiltersTests {
    private val configProvider = DefaultsConfigurationProvider()
    private val debugLines = mutableListOf<String>()
    private val log = ModuleLog().apply {
        SetListener { message, level -> if (level == ModuleLog.LogLevel.Debug) debugLines += message }
    }

    @Test
    fun eventFilter_emptyList_allowsEveryEvent() {
        assertTrue(UtilsListingFilters.applyEventFilter("a", configProvider))

        configProvider.eventFilterList = FilterList(emptySet(), isWhitelist = true)
        assertTrue(UtilsListingFilters.applyEventFilter("a", configProvider))
    }

    @Test
    fun eventFilter_blockList_blocksListedEvents() {
        configProvider.eventFilterList = FilterList(setOf("a"), isWhitelist = false)

        assertFalse(UtilsListingFilters.applyEventFilter("a", configProvider))
        assertTrue(UtilsListingFilters.applyEventFilter("b", configProvider))
    }

    @Test
    fun eventFilter_allowList_allowsOnlyListedEvents() {
        configProvider.eventFilterList = FilterList(setOf("a"), isWhitelist = true)

        assertTrue(UtilsListingFilters.applyEventFilter("a", configProvider))
        assertFalse(UtilsListingFilters.applyEventFilter("b", configProvider))
    }

    /** User properties are filtered by their own list, not by the event list. */
    @Test
    fun userPropertyFilter_usesTheUserPropertyList() {
        configProvider.eventFilterList = FilterList(setOf("name"), isWhitelist = false)
        assertTrue(UtilsListingFilters.applyUserPropertyFilter("name", configProvider))

        configProvider.userPropertyFilterList = FilterList(setOf("name"), isWhitelist = false)
        assertFalse(UtilsListingFilters.applyUserPropertyFilter("name", configProvider))
        assertTrue(UtilsListingFilters.applyUserPropertyFilter("email", configProvider))

        configProvider.userPropertyFilterList = FilterList(setOf("name"), isWhitelist = true)
        assertTrue(UtilsListingFilters.applyUserPropertyFilter("name", configProvider))
        assertFalse(UtilsListingFilters.applyUserPropertyFilter("email", configProvider))
    }

    @Test
    fun segmentationFilter_blockList_removesListedKeys() {
        configProvider.segmentationFilterList = FilterList(setOf("a"), isWhitelist = false)
        val segmentation = mutableMapOf<String, Any?>("a" to 1, "b" to 2)

        UtilsListingFilters.applySegmentationFilter(segmentation, configProvider, log)

        assertEquals(mapOf<String, Any?>("b" to 2), segmentation)
        assertEquals(listOf("[UtilsListingFilters] applyMapFilter, removed key: a blacklisted"), debugLines)
    }

    @Test
    fun segmentationFilter_allowList_keepsOnlyListedKeys() {
        configProvider.segmentationFilterList = FilterList(setOf("a"), isWhitelist = true)
        val segmentation = mutableMapOf<String, Any?>("a" to 1, "b" to 2)

        UtilsListingFilters.applySegmentationFilter(segmentation, configProvider, log)

        assertEquals(mapOf<String, Any?>("a" to 1), segmentation)
        assertEquals(listOf("[UtilsListingFilters] applyMapFilter, removed key: b not in whitelist"), debugLines)
    }

    @Test
    fun segmentationFilter_emptyList_keepsEveryKey() {
        val segmentation = mutableMapOf<String, Any?>("a" to 1, "b" to null)

        UtilsListingFilters.applySegmentationFilter(segmentation, configProvider, log)
        configProvider.segmentationFilterList = FilterList(emptySet(), isWhitelist = true)
        UtilsListingFilters.applySegmentationFilter(segmentation, configProvider, log)

        assertEquals(mapOf<String, Any?>("a" to 1, "b" to null), segmentation)
    }

    @Test
    fun eventSegmentationFilter_rulesForTheEvent_apply() {
        configProvider.eventSegmentationFilterList = FilterList(mapOf("ev" to setOf("a")), isWhitelist = false)
        val blocked = mutableMapOf<String, Any?>("a" to 1, "b" to 2)
        UtilsListingFilters.applyEventSegmentationFilter("ev", blocked, configProvider, log)
        assertEquals(mapOf<String, Any?>("b" to 2), blocked)

        configProvider.eventSegmentationFilterList = FilterList(mapOf("ev" to setOf("a")), isWhitelist = true)
        val allowed = mutableMapOf<String, Any?>("a" to 1, "b" to 2)
        UtilsListingFilters.applyEventSegmentationFilter("ev", allowed, configProvider, log)
        assertEquals(mapOf<String, Any?>("a" to 1), allowed)
    }

    /** An event without rules of its own keeps all its segmentation, whatever the rules for other events. */
    @Test
    fun eventSegmentationFilter_noRulesForTheEvent_keepsEveryKey() {
        val segmentation = mutableMapOf<String, Any?>("a" to 1, "b" to 2)

        UtilsListingFilters.applyEventSegmentationFilter("ev", segmentation, configProvider, log)
        configProvider.eventSegmentationFilterList = FilterList(mapOf("other" to setOf("a")), isWhitelist = true)
        UtilsListingFilters.applyEventSegmentationFilter("ev", segmentation, configProvider, log)
        configProvider.eventSegmentationFilterList = FilterList(mapOf("ev" to emptySet()), isWhitelist = true)
        UtilsListingFilters.applyEventSegmentationFilter("ev", segmentation, configProvider, log)

        assertEquals(mapOf<String, Any?>("a" to 1, "b" to 2), segmentation)
        assertEquals(emptyList(), debugLines)
    }
}

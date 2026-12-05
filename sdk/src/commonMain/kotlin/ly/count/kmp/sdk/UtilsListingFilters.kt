// The listing filters of the server's SDK behavior settings, applied to event names, user property
// names and segmentation keys. An empty filter list allows everything.
package ly.count.kmp.sdk

/** Applies the listing filters of the SDK behavior settings. */
internal object UtilsListingFilters {
    /** Returns true when an event named [eventName] may be recorded. */
    fun applyEventFilter(eventName: String, configProvider: ConfigurationProvider): Boolean {
        val eventFilterList = configProvider.getEventFilterList()
        return applyListFilter(eventName, eventFilterList.filterList, eventFilterList.isWhitelist)
    }

    /** Returns true when a user property named [propertyName] may be recorded. */
    fun applyUserPropertyFilter(propertyName: String, configProvider: ConfigurationProvider): Boolean {
        val userPropertyFilterList = configProvider.getUserPropertyFilterList()
        return applyListFilter(propertyName, userPropertyFilterList.filterList, userPropertyFilterList.isWhitelist)
    }

    /** Removes the keys the segmentation filter does not allow from [segmentation]. */
    fun applySegmentationFilter(segmentation: MutableMap<String, Any?>, configProvider: ConfigurationProvider, L: ModuleLog) {
        if (segmentation.isEmpty()) {
            return
        }
        val segmentationFilterList = configProvider.getSegmentationFilterList()
        applyMapFilter(segmentation, segmentationFilterList.filterList, segmentationFilterList.isWhitelist, L)
    }

    /** Removes the keys the event segmentation filter of [eventName] does not allow from [segmentation]. */
    fun applyEventSegmentationFilter(eventName: String, segmentation: MutableMap<String, Any?>, configProvider: ConfigurationProvider, L: ModuleLog) {
        val eventSegmentationFilterList = configProvider.getEventSegmentationFilterList()
        if (segmentation.isEmpty() || eventSegmentationFilterList.filterList.isEmpty()) {
            return
        }
        val segmentationSet = eventSegmentationFilterList.filterList[eventName]
        if (segmentationSet.isNullOrEmpty()) {
            // No rules defined for this event so allow everything
            return
        }
        applyMapFilter(segmentation, segmentationSet, eventSegmentationFilterList.isWhitelist, L)
    }

    private fun applyMapFilter(map: MutableMap<String, Any?>, filterSet: Set<String>, isWhitelist: Boolean, L: ModuleLog) {
        if (filterSet.isEmpty()) {
            // No rules defined so allow everything
            return
        }
        val iterator = map.entries.iterator()
        while (iterator.hasNext()) {
            val key = iterator.next().key
            val contains = key in filterSet
            // Whitelist: remove if NOT in list
            // Blacklist: remove if IN list
            if (isWhitelist != contains) {
                iterator.remove()
                L.d("[UtilsListingFilters] applyMapFilter, removed key: $key " + if (isWhitelist) "not in whitelist" else "blacklisted")
            }
        }
    }

    private fun applyListFilter(item: String, filterSet: Set<String>, isWhitelist: Boolean): Boolean {
        if (filterSet.isEmpty()) {
            // No rules defined so allow everything
            return true
        }
        return isWhitelist == item in filterSet
    }
}

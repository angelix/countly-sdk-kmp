// Builds SDK behavior settings the way the Countly server sends them, for tests: the version, the timestamp and the
// inner settings object 'c', with any top level keys next to it. It also checks an instance against the settings it
// built. Ported from the Countly Android SDK's ServerConfigBuilder; the content keys can be built, so that a test can
// send them, but the content settings are not checked. The log gathering directive 'lg' is built next to 'c'.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRAutomaticCrashReporting
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRAutomaticSessionTracking
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRAutomaticViewTracking
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRBackoffMechanism
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRConfig
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRConsentRequired
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRContentZoneInterval
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRCrashReporting
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRCustomEventTracking
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRDropOldRequestTime
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyREnterContentZone
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyREventBlacklist
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyREventQueueSize
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyREventSegmentationBlacklist
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyREventSegmentationWhitelist
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyREventWhitelist
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRJourneyTriggerEvents
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRJourneyTriggerViews
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRLimitBreadcrumb
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRLimitKeyLength
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRLimitSegValues
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRLimitTraceLength
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRLimitTraceLine
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyLGBatchSize
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyLGEnabled
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyLGId
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyLGLevels
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRLimitValueSize
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRLocationTracking
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRLogGathering
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRLogging
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRNetworking
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRRefreshContentZone
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRReqQueueSize
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRSegmentationBlacklist
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRSegmentationWhitelist
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRServerConfigUpdateInterval
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRSessionTracking
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRSessionUpdateInterval
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRTimestamp
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRTracking
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRUserPropertyBlacklist
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRUserPropertyCacheLimit
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRUserPropertyWhitelist
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRVersion
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRViewTracking
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class ServerConfigBuilder {
    val config: MutableMap<String, Any> = HashMap()

    /** Keys that sit next to 'c' in the answer, not inside it, the ones this SDK supports and the ones it does not. */
    val topLevelKeys: MutableMap<String, Any> = HashMap()
    private var timestamp: Long = UtilsTime.clock.now().toEpochMilliseconds()
    private var version: String = "1"

    fun timestamp(timestamp: Long) = apply { this.timestamp = timestamp }

    fun version(version: String) = apply { this.version = version }

    fun tracking(enabled: Boolean) = apply { config[keyRTracking] = enabled }

    fun networking(enabled: Boolean) = apply { config[keyRNetworking] = enabled }

    fun crashReporting(enabled: Boolean) = apply { config[keyRCrashReporting] = enabled }

    fun viewTracking(enabled: Boolean) = apply { config[keyRViewTracking] = enabled }

    fun sessionTracking(enabled: Boolean) = apply { config[keyRSessionTracking] = enabled }

    fun customEventTracking(enabled: Boolean) = apply { config[keyRCustomEventTracking] = enabled }

    fun automaticSessionTracking(enabled: Boolean) = apply { config[keyRAutomaticSessionTracking] = enabled }

    fun automaticViewTracking(enabled: Boolean) = apply { config[keyRAutomaticViewTracking] = enabled }

    fun automaticCrashReporting(enabled: Boolean) = apply { config[keyRAutomaticCrashReporting] = enabled }

    fun contentZone(enabled: Boolean) = apply { config[keyREnterContentZone] = enabled }

    fun locationTracking(enabled: Boolean) = apply { config[keyRLocationTracking] = enabled }

    fun refreshContentZone(enabled: Boolean) = apply { config[keyRRefreshContentZone] = enabled }

    /** Whether the request queue backs off from a slow server. */
    fun backoffMechanism(enabled: Boolean) = apply { config[keyRBackoffMechanism] = enabled }

    fun serverConfigUpdateInterval(interval: Int) = apply { config[keyRServerConfigUpdateInterval] = interval }

    fun requestQueueSize(size: Int) = apply { config[keyRReqQueueSize] = size }

    fun eventQueueSize(size: Int) = apply { config[keyREventQueueSize] = size }

    fun logging(enabled: Boolean) = apply { config[keyRLogging] = enabled }

    fun sessionUpdateInterval(interval: Int) = apply { config[keyRSessionUpdateInterval] = interval }

    fun contentZoneInterval(interval: Int) = apply { config[keyRContentZoneInterval] = interval }

    fun consentRequired(required: Boolean) = apply { config[keyRConsentRequired] = required }

    fun dropOldRequestTime(hours: Int) = apply { config[keyRDropOldRequestTime] = hours }

    fun keyLengthLimit(limit: Int) = apply { config[keyRLimitKeyLength] = limit }

    fun valueSizeLimit(limit: Int) = apply { config[keyRLimitValueSize] = limit }

    fun segmentationValuesLimit(limit: Int) = apply { config[keyRLimitSegValues] = limit }

    fun breadcrumbLimit(limit: Int) = apply { config[keyRLimitBreadcrumb] = limit }

    fun traceLengthLimit(limit: Int) = apply { config[keyRLimitTraceLength] = limit }

    fun traceLinesLimit(limit: Int) = apply { config[keyRLimitTraceLine] = limit }

    fun userPropertyCacheLimit(limit: Int) = apply { config[keyRUserPropertyCacheLimit] = limit }

    /** Sets the event filter, removing the filter of the other kind, as the server sends only one of them. */
    fun eventFilterList(filterList: Set<String>, isWhitelist: Boolean) = apply {
        putExclusive(keyREventWhitelist, keyREventBlacklist, filterList, isWhitelist)
    }

    /** Sets the user property filter, removing the filter of the other kind. */
    fun userPropertyFilterList(filterList: Set<String>, isWhitelist: Boolean) = apply {
        putExclusive(keyRUserPropertyWhitelist, keyRUserPropertyBlacklist, filterList, isWhitelist)
    }

    /** Sets the segmentation filter, removing the filter of the other kind. */
    fun segmentationFilterList(filterList: Set<String>, isWhitelist: Boolean) = apply {
        putExclusive(keyRSegmentationWhitelist, keyRSegmentationBlacklist, filterList, isWhitelist)
    }

    /** Sets the per event segmentation filter, removing the filter of the other kind. */
    fun eventSegmentationFilterMap(filterMap: Map<String, Set<String>>, isWhitelist: Boolean) = apply {
        putExclusive(keyREventSegmentationWhitelist, keyREventSegmentationBlacklist, filterMap, isWhitelist)
    }

    private fun putExclusive(whitelistKey: String, blacklistKey: String, value: Any, isWhitelist: Boolean) {
        if (isWhitelist) {
            config.remove(blacklistKey)
            config[whitelistKey] = value
        } else {
            config.remove(whitelistKey)
            config[blacklistKey] = value
        }
    }

    fun journeyTriggerEvents(journeyTriggerEvents: Set<String>) = apply { config[keyRJourneyTriggerEvents] = journeyTriggerEvents }

    fun journeyTriggerViews(journeyTriggerViews: Set<String>) = apply { config[keyRJourneyTriggerViews] = journeyTriggerViews }

    /**
     * Sets a top level key of the answer, a sibling of 'c' and not a member of it, such as the 'gzip' flag, or a key
     * this SDK does not support, to build an answer the SDK has to tolerate.
     */
    fun topLevelKey(key: String, value: Any) = apply { topLevelKeys[key] = value }

    /** The top level 'lg' directive that tells this device not to gather its SDK logs: {"e":false} */
    fun logGatheringOff() = logGatheringDirective(false, null, null, null)

    /** The top level 'lg' directive that tells this device to gather its SDK logs, with every field filled in. */
    fun logGatheringOn(gatherId: String, levels: String, batchSize: Int) = logGatheringDirective(true, gatherId, levels, batchSize)

    /**
     * The top level 'lg' directive from raw values, so that the malformed shapes the server should never send can be
     * built too. A value given as null is left out of the directive rather than written as JSON null.
     */
    fun logGatheringDirective(enabled: Any?, gatherId: Any?, levels: Any?, batchSize: Any?) = apply {
        val directive = JSONObject()
        enabled?.let { directive.put(keyLGEnabled, it) }
        gatherId?.let { directive.put(keyLGId, it) }
        levels?.let { directive.put(keyLGLevels, it) }
        batchSize?.let { directive.put(keyLGBatchSize, it) }
        topLevelKeys[keyRLogGathering] = directive
    }

    /** Leaves the 'lg' directive out of the answer, which differs from a directive that says no. */
    fun withoutLogGathering() = apply { topLevelKeys.remove(keyRLogGathering) }

    /** Every setting at the value the SDK uses when nothing sets it. */
    fun defaults() = apply {
        // Feature flags
        tracking(true)
        networking(true)
        crashReporting(true)
        viewTracking(true)
        sessionTracking(true)
        customEventTracking(true)
        contentZone(false)
        locationTracking(true)
        refreshContentZone(true)

        // Intervals and sizes
        serverConfigUpdateInterval(4)
        requestQueueSize(1000)
        eventQueueSize(100)
        logging(false)
        sessionUpdateInterval(60)
        contentZoneInterval(30)
        consentRequired(false)
        dropOldRequestTime(0)

        // Limits
        keyLengthLimit(Countly.maxKeyLengthDefault)
        valueSizeLimit(Countly.maxValueSizeDefault)
        segmentationValuesLimit(Countly.maxSegmentationValuesDefault)
        breadcrumbLimit(Countly.maxBreadcrumbCountDefault)
        traceLengthLimit(Countly.maxStackTraceLineLengthDefault)
        traceLinesLimit(Countly.maxStackTraceLinesPerThreadDefault)
        userPropertyCacheLimit(100)

        // Filters
        eventFilterList(HashSet(), false)
        userPropertyFilterList(HashSet(), false)
        segmentationFilterList(HashSet(), false)
        eventSegmentationFilterMap(HashMap(), false)
        journeyTriggerEvents(HashSet())
        journeyTriggerViews(HashSet())
    }

    fun build(): String = buildJson().toString()

    fun buildJson(): JSONObject {
        val jsonObject = JSONObject()
        jsonObject.put(keyRTimestamp, timestamp)
        jsonObject.put(keyRVersion, version)
        jsonObject.put(keyRConfig, JSONObject(config))
        //everything that sits next to 'c' rather than inside it
        for ((key, value) in topLevelKeys) {
            jsonObject.put(key, value)
        }
        return jsonObject
    }

    /** Checks that [countly] runs with the settings of this builder, except the content settings. */
    fun validateAgainst(countly: Countly) {
        validateFeatureFlags(countly)
        validateIntervalsAndSizes(countly)
        validateLimits(countly)
        validateFilterSettings(countly)
    }

    private fun validateFeatureFlags(countly: Countly) {
        val provider = countly.config!!.configProvider!!
        assertEquals(config[keyRTracking], provider.getTrackingEnabled())
        assertEquals(config[keyRNetworking], provider.getNetworkingEnabled())
        assertEquals(config[keyRCrashReporting], provider.getCrashReportingEnabled())
        assertEquals(config[keyRViewTracking], provider.getViewTrackingEnabled())
        assertEquals(config[keyRSessionTracking], provider.getSessionTrackingEnabled())
        assertEquals(config[keyRCustomEventTracking], provider.getCustomEventTrackingEnabled())
        assertEquals(config[keyRLocationTracking], provider.getLocationTrackingEnabled())
    }

    private fun validateIntervalsAndSizes(countly: Countly) {
        val mc = countly.moduleConfiguration!!
        assertEquals(config[keyRServerConfigUpdateInterval], mc.serverConfigUpdateInterval)
        // the instance's own resolved settings, the values the SDK acts on; the config keeps the developer's values
        assertEquals(config[keyRReqQueueSize], mc.currentVMaxRequestQueueSize)
        assertEquals(config[keyREventQueueSize], countly.EVENT_QUEUE_SIZE_THRESHOLD)
        assertEquals(config[keyRLogging], mc.currentVLoggingEnabled)
        // without any settings the session update interval is unset, and the SDK uses its default
        if (config[keyRSessionUpdateInterval] != mc.currentVSessionUpdateTimerDelay) {
            assertNull(mc.currentVSessionUpdateTimerDelay)
        }
        assertEquals(config[keyRConsentRequired], mc.currentVRequiresConsent)
        assertEquals(config[keyRDropOldRequestTime], mc.currentVDropAgeHours)
    }

    private fun validateLimits(countly: Countly) {
        val limits = countly.sdkInternalLimits
        assertEquals(config[keyRLimitKeyLength], limits.maxKeyLength)
        assertEquals(config[keyRLimitValueSize], limits.maxValueSize)
        assertEquals(config[keyRLimitSegValues], limits.maxSegmentationValues)
        assertEquals(config[keyRLimitBreadcrumb], limits.maxBreadcrumbCount)
        assertEquals(config[keyRLimitTraceLength], limits.maxStackTraceLineLength)
        assertEquals(config[keyRLimitTraceLine], limits.maxStackTraceLinesPerThread)
        assertEquals(config[keyRUserPropertyCacheLimit], countly.moduleConfiguration!!.getUserPropertyCacheLimit())
    }

    private fun validateFilterSettings(countly: Countly) {
        val mc = countly.moduleConfiguration!!
        assertEquals(config[keyREventBlacklist] ?: config[keyREventWhitelist], mc.getEventFilterList().filterList)
        assertEquals(config[keyRUserPropertyBlacklist] ?: config[keyRUserPropertyWhitelist], mc.getUserPropertyFilterList().filterList)
        assertEquals(config[keyRSegmentationBlacklist] ?: config[keyRSegmentationWhitelist], mc.getSegmentationFilterList().filterList)
        assertEquals(
            config[keyREventSegmentationBlacklist] ?: config[keyREventSegmentationWhitelist],
            mc.getEventSegmentationFilterList().filterList,
        )
    }
}

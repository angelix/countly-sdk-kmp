// What a config held before the SDK's first init wrote its providers, store and device ID onto it, so that each
// later init built from the same config starts from what the developer set, not from an earlier init's leftovers.
package ly.count.kmp.sdk

/**
 * Taken from [config] at its first init, before the SDK writes onto it. [restoreOnto] puts back the providers and
 * store the developer gave (none, outside tests), and the device ID unless the developer changed it since the last
 * init. The device ID is the only value the SDK writes back: temporary ID mode sets it to the temporary ID.
 */
internal class DerivedFieldSnapshot(config: CountlyConfig) {
    private val countlyStore = config.countlyStore
    private val storageProvider = config.storageProvider
    private val eventQueueProvider = config.eventQueueProvider
    private val requestQueueProvider = config.requestQueueProvider
    private val eventProvider = config.eventProvider
    private val consentProvider = config.consentProvider
    private val deviceIdProvider = config.deviceIdProvider
    private val baseInfoProvider = config.baseInfoProvider
    private val viewIdProvider = config.viewIdProvider
    private val configProvider = config.configProvider
    private val healthTracker = config.healthTracker
    private val deviceInfo = config.deviceInfo
    private val immediateRequestGenerator = config.immediateRequestGenerator
    private val safeEventIDGenerator = config.safeEventIDGenerator
    private val safeViewIDGenerator = config.safeViewIDGenerator

    /** The device ID the developer set; the developer's later change between inits becomes the new one. */
    private var originalDeviceId: String? = config.deviceID

    /** The device ID the config held when the last init ended, null until an init ended. */
    private var appliedDeviceId: String? = null
    private var anyInitEnded = false

    /** Records what the config holds at the end of an init, as what the SDK left on it. */
    fun captureApplied(config: CountlyConfig) {
        appliedDeviceId = config.deviceID
        anyInitEnded = true
    }

    /** Puts back what the developer set: the providers and store, and the device ID if the SDK's write is still there. */
    fun restoreOnto(config: CountlyConfig) {
        if (anyInitEnded) {
            if (config.deviceID == appliedDeviceId) {
                // untouched since the SDK wrote it, so undo the SDK's write
                config.deviceID = originalDeviceId
            } else {
                // the developer changed it between inits: honour it and adopt it as the new baseline
                originalDeviceId = config.deviceID
            }
        }
        config.countlyStore = countlyStore
        config.storageProvider = storageProvider
        config.eventQueueProvider = eventQueueProvider
        config.requestQueueProvider = requestQueueProvider
        config.eventProvider = eventProvider
        config.consentProvider = consentProvider
        config.deviceIdProvider = deviceIdProvider
        config.baseInfoProvider = baseInfoProvider
        config.viewIdProvider = viewIdProvider
        config.configProvider = configProvider
        config.healthTracker = healthTracker
        config.deviceInfo = deviceInfo
        config.immediateRequestGenerator = immediateRequestGenerator
        config.safeEventIDGenerator = safeEventIDGenerator
        config.safeViewIDGenerator = safeViewIDGenerator
    }
}

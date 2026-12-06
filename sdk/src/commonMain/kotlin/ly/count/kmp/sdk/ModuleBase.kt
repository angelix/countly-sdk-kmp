// The base of the SDK's feature modules: the providers each module reads, copied from the config when the module
// is built, and the hooks through which the SDK instance tells every module about its life and the app's.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.synchronized

/** The error a call through a handle that is not live ([ModuleBase.isLiveHandle]) gives the callback it answers. */
internal const val notLiveHandleError = "The SDK is not initialized or this handle belongs to an instance that was stopped since"

/**
 * A feature module of the SDK instance [cly]. The hooks are called by iterating the instance's modules in the order
 * init adds them; a module that reaches a sibling module through [cly] reads it into a local and checks it for null,
 * as a teardown on another thread can clear it.
 *
 * Public only so that a module whose calls the app reaches, such as ModuleConsent with its Consent class, can be
 * public too; nothing in it is visible outside the SDK, and only the SDK can build a module.
 */
public abstract class ModuleBase internal constructor(cly: Countly, config: CountlyConfig) {
    internal val _cly: Countly = cly
    internal var L: ModuleLog = cly.L

    // The providers the config holds when the module is built. A provider that a later module creates is handed
    // over by init once every module is built.
    internal lateinit var consentProvider: ConsentProvider
    internal lateinit var storageProvider: StorageProvider
    internal lateinit var eventProvider: EventProvider
    internal lateinit var requestQueueProvider: RequestQueueProvider
    internal lateinit var deviceIdProvider: DeviceIdProvider
    internal lateinit var baseInfoProvider: BaseInfoProvider
    internal lateinit var viewIdProvider: ViewIdProvider
    internal lateinit var configProvider: ConfigurationProvider
    internal lateinit var healthTracker: HealthTracker
    internal lateinit var deviceInfo: DeviceInfo
    internal var pcc: PerformanceCounterCollector? = config.pcc

    init {
        config.consentProvider?.let { consentProvider = it }
        config.storageProvider?.let { storageProvider = it }
        config.eventProvider?.let { eventProvider = it }
        config.requestQueueProvider?.let { requestQueueProvider = it }
        config.deviceIdProvider?.let { deviceIdProvider = it }
        config.baseInfoProvider?.let { baseInfoProvider = it }
        config.viewIdProvider?.let { viewIdProvider = it }
        config.configProvider?.let { configProvider = it }
        config.healthTracker?.let { healthTracker = it }
        config.deviceInfo?.let { deviceInfo = it }
    }

    /**
     * Whether this module's handle belongs to the running instance. A handle the app took before a stop or a halt
     * belongs to a module the instance no longer runs, whose consent and state are not the running instance's while
     * its storage may be, so a call through it that changes something is ignored, with a warning and a w101 naming
     * [call].
     */
    internal fun isLiveHandle(call: String): Boolean {
        synchronized(_cly.lock) {
            if (_cly.isInitialized() && _cly.modules.any { it === this }) {
                return true
            }
        }
        L.w("$call, the SDK is not initialized or this handle belongs to an instance that was stopped since, the call is ignored")
        L.trackLogCode("w101")
        return false
    }

    /**
     * Calls the app's [callback], when there is one, with [call] on the main thread ([runOnMainThread]); a callback of
     * the SDK's suspend functions ([ResumesACoroutine]) where this is. A callback that throws is logged as [what] it
     * is, and keeps no other callback from running.
     */
    internal fun <C : Any> callApp(callback: C?, what: String, call: (C) -> Unit) {
        if (callback == null) {
            return
        }
        val run = {
            try {
                call(callback)
            } catch (ex: Exception) {
                L.e("[${this::class.simpleName}] $what threw, [$ex]", ex)
            }
        }
        if (callback is ResumesACoroutine) {
            run()
        } else {
            runOnMainThread(run)
        }
    }

    /** Releases what the module holds when its instance stops or halts. Each module says what that is. */
    internal open fun halt() {
        throw UnsupportedOperationException()
    }

    /** The device configuration changed, such as its [orientation]. */
    internal open fun onConfigurationChanged(orientation: Int) {
    }

    /** A screen of the app started; [updatedActivityCount] screens are started now. */
    internal open fun onActivityStarted(screen: AppScreen?, updatedActivityCount: Int) {
    }

    /**
     * Called during init when the app is already in the foreground with [screen] showing. It only records the
     * screen, without counting it, starting a session or tracking a view.
     */
    internal open fun onInitialActivitySeeded(screen: AppScreen) {
    }

    /** A screen of the app stopped; [updatedActivityCount] screens are started now. */
    internal open fun onActivityStopped(updatedActivityCount: Int) {
    }

    /** [screen] was destroyed; a module that keeps a screen lets go of it here. */
    internal open fun onActivityDestroyed(screen: AppScreen) {
    }

    internal open fun callbackOnActivityResumed(screen: AppScreen) {
    }

    internal open fun callbackOnActivityStopped(screen: AppScreen) {
    }

    /** The device ID changed, [withoutMerge] or with a merge of the old ID's data into the new one. */
    internal open fun deviceIdChanged(withoutMerge: Boolean) {
    }

    /** The consent for [consentChangeDelta] changed to [newConsent], by [changeSource]. */
    internal open fun onConsentChanged(consentChangeDelta: List<String>, newConsent: Boolean, changeSource: ModuleConsent.ConsentChangeSource) {
    }

    /** The consent for [consentThatWillChange] is about to change to [isConsentGiven]. */
    internal open fun consentWillChange(consentThatWillChange: List<String>, isConsentGiven: Boolean) {
    }

    /** The SDK behavior settings in use changed. */
    internal open fun onSdkConfigurationChanged(config: CountlyConfig) {
    }

    /** Every module is built and the instance counts as initialised. */
    internal open fun initFinished(config: CountlyConfig) {
    }
}

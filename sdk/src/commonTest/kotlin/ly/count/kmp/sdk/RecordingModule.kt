// A module that records every hook the SDK calls on it, in order, so a test can check which hooks ran and
// with what. Installed through CountlyConfig.testModuleListener, it joins the instance's modules last.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

internal class RecordingModule(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    private val lock = SynchronizedObject()
    private val recorded = mutableListOf<String>()

    /** Each hook call so far, as the hook's name followed by its arguments. */
    val calls: List<String>
        get() = synchronized(lock) { recorded.toList() }

    private fun record(call: String) {
        synchronized(lock) { recorded += call }
    }

    override fun halt() = record("halt")

    override fun initFinished(config: CountlyConfig) = record("initFinished")

    override fun onConfigurationChanged(orientation: Int) = record("onConfigurationChanged $orientation")

    override fun onActivityStarted(screen: AppScreen?, updatedActivityCount: Int) =
        record("onActivityStarted ${screen?.name} $updatedActivityCount")

    override fun onInitialActivitySeeded(screen: AppScreen) = record("onInitialActivitySeeded ${screen.name}")

    override fun onActivityStopped(updatedActivityCount: Int) = record("onActivityStopped $updatedActivityCount")

    override fun onActivityDestroyed(screen: AppScreen) = record("onActivityDestroyed ${screen.name}")

    override fun callbackOnActivityResumed(screen: AppScreen) = record("callbackOnActivityResumed ${screen.name}")

    override fun callbackOnActivityStopped(screen: AppScreen) = record("callbackOnActivityStopped ${screen.name}")

    override fun deviceIdChanged(withoutMerge: Boolean) = record("deviceIdChanged $withoutMerge")

    override fun onConsentChanged(consentChangeDelta: List<String>, newConsent: Boolean, changeSource: ModuleConsent.ConsentChangeSource) =
        record("onConsentChanged $consentChangeDelta $newConsent $changeSource")

    override fun consentWillChange(consentThatWillChange: List<String>, isConsentGiven: Boolean) =
        record("consentWillChange $consentThatWillChange $isConsentGiven")

    override fun onSdkConfigurationChanged(config: CountlyConfig) = record("onSdkConfigurationChanged")
}

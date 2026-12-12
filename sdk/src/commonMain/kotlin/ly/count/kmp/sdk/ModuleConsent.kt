// Which features the app's user consented to, when the app requires consent: the consent given at init and later,
// the feature groups the app defines, the consent requests that tell the server, and the consent state as a flow.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.concurrent.Volatile
import kotlin.jvm.JvmSynthetic

/** The consent module of an SDK instance; the app reaches it through [Consent]. */
public class ModuleConsent internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    @Volatile
    internal var consentInterface: Consent? = null

    internal enum class ConsentChangeSource { ChangeConsentCall, DeviceIDChangedNotMerged, BehaviorSettingsChanged }

    //read from the request queue's processor through getConsent
    @Volatile
    internal var requiresConsent: Boolean = false

    //the consent of each valid feature, in the order of validFeatureNames
    internal val featureConsentValues: MutableMap<String, Boolean> = LinkedHashMap()

    private val groupedFeatures = HashMap<String?, Array<String>?>()

    private val consentState = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    init {
        consentProvider = object : ConsentProvider {
            override fun getConsent(featureName: String): Boolean = getConsentInternal(featureName)

            override fun getConsentSilently(featureName: String): Boolean = getConsentSilentlyInternal(featureName)

            override fun anyConsentGiven(): Boolean = this@ModuleConsent.anyConsentGiven()
        }
        config.consentProvider = consentProvider

        L.v("[ModuleConsent] constructor, Initialising")

        //the value ModuleConfiguration resolved for this instance (developer config plus the stored behavior
        //settings), not the shared config object
        val resolvedRequiresConsent = cly.moduleConfiguration!!.currentVRequiresConsent
        L.i("[ModuleConsent] Is consent required? [$resolvedRequiresConsent]")

        //setup initial consent data structure
        //initialize all features to "false"
        for (featureName in validFeatureNames) {
            featureConsentValues[featureName] = false
        }

        //react to given consent during init; it is recorded while consent is not required too, as the behavior
        //settings can require it later
        requiresConsent = resolvedRequiresConsent
        val enabledFeatureNames = config.enabledFeatureNames
        if (enabledFeatureNames == null && !config.enableAllConsents) {
            if (resolvedRequiresConsent) {
                L.i("[ModuleConsent] constructor, Consent has been required but no consent was given during init")
            }
        } else if (config.enableAllConsents) {
            //set all consent values to "true"
            L.i("[ModuleConsent] constructor, Giving consent for all features")
            for (featureName in validFeatureNames) {
                featureConsentValues[featureName] = true
            }
        } else if (enabledFeatureNames != null) {
            //set provided consent values
            L.i("[ModuleConsent] constructor, Giving consent for features named: [${enabledFeatureNames.contentToString()}]")
            for (providedFeature in enabledFeatureNames) {
                featureConsentValues[providedFeature] = true
            }
        }

        publishConsentState()
        consentInterface = Consent()
    }

    internal fun getConsent(featureName: String): Boolean = getConsentInternal(featureName)

    /** Reads the consent without logging, see [ConsentProvider.getConsentSilently]. */
    internal fun getConsentSilentlyInternal(featureName: String): Boolean = !requiresConsent || getConsentTrue(featureName)

    internal fun anyConsentGiven(): Boolean {
        if (!requiresConsent) {
            //no consent required - all consent given
            return true
        }

        return featureConsentValues.keys.any { getConsentTrue(it) }
    }

    internal fun getConsentInternal(featureName: String?): Boolean {
        if (featureName == null) {
            L.e("[ModuleConsent] getConsentInternal, Can't call this with a 'null' feature name!")
            return false
        }

        val returnValue = getConsentSilentlyInternal(featureName)
        if (requiresConsent) {
            L.v("[ModuleConsent] getConsentInternal, Returning consent for feature named: [$featureName] [$returnValue]")
        }
        return returnValue
    }

    /** The consent value as it is set, whether consent is required or not. */
    private fun getConsentTrue(featureName: String): Boolean = featureConsentValues[featureName] ?: false

    /** Logs the consent value of every feature. */
    internal fun checkAllConsentInternal() {
        L.d("[ModuleConsent] checkAllConsentInternal, consentRequired: [$requiresConsent]")

        val sb = StringBuilder()
        for ((key, value) in featureConsentValues) {
            sb.append("Feature named [").append(key).append("], consent value: [").append(value).append("]\n")
        }

        L.d("[ModuleConsent] checkAllConsentInternal, Current consent state: [$sb]")
    }

    private fun isValidFeatureName(name: String?): Boolean = name in validFeatureNames

    /** [features] as the JSON object a consent request carries. */
    private fun formatConsentState(features: Map<String, Boolean>): String =
        features.entries.joinToString(separator = ",", prefix = "{", postfix = "}") { "\"${it.key}\":${it.value}" }

    /** Publishes the consent of every feature to [Consent.state]: all given when consent is not required. */
    private fun publishConsentState() {
        consentState.value = validFeatureNames.associateWith { getConsentSilentlyInternal(it) }
    }

    /** Sends the current consent state, as init does, while consent is required. */
    internal fun sendConsentStateInternal() {
        if (!requiresConsent) {
            return
        }

        val formattedConsentState = formatConsentState(featureConsentValues)
        L.d("[ModuleConsent] sendConsentStateInternal, Sending the current consent state: [$formattedConsentState]")
        requestQueueProvider.sendConsentChanges(formattedConsentState)
    }

    internal fun setConsentInternal(featureNames: Array<out String?>?, isConsentGiven: Boolean, changeSource: ConsentChangeSource) {
        L.d("[ModuleConsent] setConsentInternal, featureNames: [${featureNames?.contentToString()}] to value: [$isConsentGiven], changeSource: [$changeSource]")

        if (!requiresConsent) {
            //every feature has consent while none is required, so nothing changes and nothing is sent; what the
            //user chose is recorded, as the behavior settings can require consent later
            L.i("[ModuleConsent] setConsentInternal, Consent is not required, recording the values for when it is")
            featureNames?.filterNotNull()?.filter { isValidFeatureName(it) }?.forEach { featureConsentValues[it] = isConsentGiven }
            return
        }

        if (featureNames == null) {
            L.w("[ModuleConsent] setConsentInternal, Calling setConsent with null featureNames!")
            healthTracker.recordLogCode("w402")
            return
        }

        val consentThatWillChange = ArrayList<String>(featureNames.size)
        val consentUpdateMap = LinkedHashMap<String, Boolean>()

        for (featureName in featureNames) {
            if (featureName == null || !isValidFeatureName(featureName)) {
                L.w("[ModuleConsent] setConsentInternal, Given feature: [$featureName] is not a valid name, ignoring it")
                healthTracker.recordLogCode("w402")
                continue
            }

            if (getConsentTrue(featureName) != isConsentGiven) {
                //if the current consent does not match the one given, add it to the list
                consentThatWillChange.add(featureName)

                //set new consent values later because some modules need to do operation before changing consent
                consentUpdateMap[featureName] = isConsentGiven
            }
        }

        changeConsent(consentThatWillChange, isConsentGiven, changeSource) {
            featureConsentValues.putAll(consentUpdateMap)
        }

        if (isConsentGiven || changeSource != ConsentChangeSource.DeviceIDChangedNotMerged) {
            //send consent changes
            val formattedConsentState = formatConsentState(featureConsentValues)
            L.v("[ModuleConsent] setConsentInternal, Sending consent changes: [$formattedConsentState]")
            requestQueueProvider.sendConsentChanges(formattedConsentState)
        }
    }

    /**
     * Changes the consent of the features named [consentThatWillChange] to [isConsentGiven] with [change], telling the
     * modules before, for what they do while the consent still holds, and after.
     */
    private fun changeConsent(consentThatWillChange: List<String>, isConsentGiven: Boolean, changeSource: ConsentChangeSource, change: () -> Unit) {
        for (module in _cly.modules) {
            module.consentWillChange(consentThatWillChange, isConsentGiven)
        }

        change()
        publishConsentState()

        if (isConsentGiven && consentThatWillChange.isNotEmpty()) {
            L.releaseConsentedLogLines()
        }

        for (module in _cly.modules) {
            module.onConsentChanged(consentThatWillChange, isConsentGiven, changeSource)
        }
    }

    /** Removes the consent of the features named [featureNames]. */
    internal fun removeConsentInternal(featureNames: Array<out String?>?, changeSource: ConsentChangeSource) {
        L.d("[ModuleConsent] removeConsentInternal, featureNames: [${featureNames?.contentToString()}], changeSource: [$changeSource]")
        setConsentInternal(featureNames, false, changeSource)
    }

    /** Removes the consent of every feature. */
    internal fun removeConsentAllInternal(changeSource: ConsentChangeSource) {
        L.d("[ModuleConsent] removeConsentAllInternal, changeSource: [$changeSource]")
        removeConsentInternal(validFeatureNames, changeSource)
    }

    override fun initFinished(config: CountlyConfig) {
        L.d("[ModuleConsent] initFinished, requiresConsent: [$requiresConsent]")
        if (requiresConsent) {
            //do appropriate action regarding the current consent state

            //remove persistent push flag if no push consent was set
            doPushConsentSpecialAction(getConsentTrue(Countly.CountlyFeatureNames.push))

            //send 'after init' consent state
            val formattedConsentState = formatConsentState(featureConsentValues)
            L.d("[ModuleConsent] initFinished, Sending consent changes after init: [$formattedConsentState]")
            requestQueueProvider.sendConsentChanges(formattedConsentState)

            if (L.logEnabled()) {
                checkAllConsentInternal()
            }
        } else if (!config.disableStoringDefaultPushConsent) {
            //if consent is not required, we need to make sure that the push consent is set to true
            //so that the "getConsentPushNoInit" returns true
            doPushConsentSpecialAction(true)
        } else {
            //the default consent is not stored, but the push code still hands over the token it holds
            tellPushCode(true)
        }
    }

    /**
     * Keeps the push consent where the platform's push code reads it before the SDK is initialized, and tells that
     * code of it. Push belongs to the default instance: a named one keeps nothing, as its store has no push storage,
     * and tells nothing.
     */
    internal fun doPushConsentSpecialAction(consentValue: Boolean) {
        L.d("[ModuleConsent] doPushConsentSpecialAction, consentValue: [$consentValue]")
        _cly.countlyStore?.setConsentPush(consentValue)
        tellPushCode(consentValue)
    }

    /** Tells the platform's push code that the default instance's push consent is [consentValue]. */
    private fun tellPushCode(consentValue: Boolean) {
        if (_cly.storageNamespace.isNotEmpty()) {
            L.d("[ModuleConsent] tellPushCode, named instance does not own push, skipping")
            return
        }
        Countly.pushConsentListener?.invoke(consentValue)
    }

    /**
     * Takes the consent requirement of the changed behavior settings. The features the user gave no consent to have it
     * while consent is not required and lose it once it is, so the change is theirs, as a consent change; once consent
     * is required the consent state goes to the server, as at an init requiring it.
     */
    override fun onSdkConfigurationChanged(config: CountlyConfig) {
        val configurationModule = _cly.moduleConfiguration
        if (configurationModule == null) {
            L.w("[ModuleConsent] onSdkConfigurationChanged, the configuration module is gone, keeping the current requiresConsent value")
            return
        }

        val nowRequiresConsent = configurationModule.currentVRequiresConsent
        if (nowRequiresConsent == requiresConsent) {
            return
        }

        L.d("[ModuleConsent] onSdkConfigurationChanged, requiresConsent changes to [$nowRequiresConsent]")
        val consentThatWillChange = validFeatureNames.filterNot { getConsentTrue(it) }
        changeConsent(consentThatWillChange, !nowRequiresConsent, ConsentChangeSource.BehaviorSettingsChanged) {
            requiresConsent = nowRequiresConsent
        }
        sendConsentStateInternal()
    }

    override fun onConsentChanged(consentChangeDelta: List<String>, newConsent: Boolean, changeSource: ConsentChangeSource) {
        L.d("[ModuleConsent] onConsentChanged, consentChangeDelta: [$consentChangeDelta], newConsent: [$newConsent], changeSource: [$changeSource]")
        if (consentChangeDelta.contains(Countly.CountlyFeatureNames.push)) {
            //handle push consent changes
            if (!newConsent) {
                //the server drops the token with the consent, so giving the consent again has to send the token again
                _cly.resetPushTokenDebounce()
            }
            doPushConsentSpecialAction(newConsent)
        }
    }

    override fun halt() {
        consentInterface = null
    }

    /** The consent the app's user gave, by feature. Without required consent, every feature has consent. */
    public inner class Consent internal constructor() {
        /**
         * The consent of each feature in [Countly.CountlyFeatureNames], updated on every change. Every feature has
         * consent while consent is not required.
         */
        public val state: StateFlow<Map<String, Boolean>> = consentState.asStateFlow()

        /** Logs the consent value of every feature. */
        public fun checkAllConsent() {
            L.i("[Countly] checkAllConsent")
            synchronized(_cly.lock) {
                L.i("[Consent] calling checkAllConsent")
                checkAllConsentInternal()
            }
        }

        /** Whether the feature named [featureName] has consent. */
        public fun getConsent(featureName: String?): Boolean {
            L.i("[Countly] getConsent, featureName: [$featureName]")
            return synchronized(_cly.lock) { getConsentInternal(featureName) }
        }

        /** Removes the consent of every feature. */
        public fun removeConsentAll() {
            L.i("[Countly] removeConsentAll")
            synchronized(_cly.lock) {
                if (!isLiveHandle("[Consent] removeConsentAll")) {
                    return
                }
                removeConsentAllInternal(ConsentChangeSource.ChangeConsentCall)
            }
        }

        /** Removes the consent of the features named [featureNames]. */
        public fun removeConsent(featureNames: Array<String>?) {
            L.i("[Countly] removeConsent")
            synchronized(_cly.lock) {
                if (!isLiveHandle("[Consent] removeConsent")) {
                    return
                }
                removeConsentInternal(featureNames, ConsentChangeSource.ChangeConsentCall)
            }
        }

        /** Removes the consent of the features the list [featureNames] names. */
        @JvmSynthetic
        public fun removeConsent(featureNames: List<String>) {
            removeConsent(featureNames.toTypedArray())
        }

        /** Gives consent to every feature. */
        public fun giveConsentAll() {
            synchronized(_cly.lock) {
                L.i("[Consent] Giving consent for all features")
                if (!isLiveHandle("[Consent] giveConsentAll")) {
                    return
                }
                setConsentInternal(validFeatureNames, true, ConsentChangeSource.ChangeConsentCall)
            }
        }

        /** Gives consent to the features named [featureNames]. */
        public fun giveConsent(featureNames: Array<String>?) {
            L.i("[Countly] giveConsent")
            synchronized(_cly.lock) {
                if (!isLiveHandle("[Consent] giveConsent")) {
                    return
                }
                setConsentInternal(featureNames, true, ConsentChangeSource.ChangeConsentCall)
            }
        }

        /** Gives consent to the features the list [featureNames] names. */
        @JvmSynthetic
        public fun giveConsent(featureNames: List<String>) {
            giveConsent(featureNames.toTypedArray())
        }

        /** Gives or removes, by [isConsentGiven], the consent of the features named [featureNames]. */
        public fun setConsent(featureNames: Array<String>?, isConsentGiven: Boolean) {
            L.i("[Countly] setConsent")
            synchronized(_cly.lock) {
                if (!isLiveHandle("[Consent] setConsent")) {
                    return
                }
                setConsentInternal(featureNames, isConsentGiven, ConsentChangeSource.ChangeConsentCall)
            }
        }

        /** Gives or removes, by [isConsentGiven], the consent of the features the list [featureNames] names. */
        @JvmSynthetic
        public fun setConsent(featureNames: List<String>, isConsentGiven: Boolean) {
            setConsent(featureNames.toTypedArray(), isConsentGiven)
        }

        /** Gives or removes, by [isConsentGiven], the consent of the features in the group named [groupName]. */
        public fun setConsentFeatureGroup(groupName: String?, isConsentGiven: Boolean) {
            L.i("[Countly] setConsentFeatureGroup, groupName: [$groupName], isConsentGiven: [$isConsentGiven]")
            synchronized(_cly.lock) {
                if (!isLiveHandle("[Consent] setConsentFeatureGroup")) {
                    return
                }
                if (!groupedFeatures.containsKey(groupName)) {
                    L.d("[Countly] setConsentFeatureGroup, Trying to set consent for a unknown feature group: [$groupName]")
                    return
                }
                setConsentInternal(groupedFeatures[groupName], isConsentGiven, ConsentChangeSource.ChangeConsentCall)
            }
        }

        /** Groups the features named [features] under [groupName], for [setConsentFeatureGroup]. */
        public fun createFeatureGroup(groupName: String?, features: Array<String>?) {
            L.i("[Countly] createFeatureGroup, groupName: [$groupName], features: [${features?.contentToString()}]")
            synchronized(_cly.lock) {
                if (!isLiveHandle("[Consent] createFeatureGroup")) {
                    return
                }
                groupedFeatures[groupName] = features
            }
        }

        /** Groups the features the list [features] names under [groupName], for [setConsentFeatureGroup]. */
        @JvmSynthetic
        public fun createFeatureGroup(groupName: String?, features: List<String>) {
            createFeatureGroup(groupName, features.toTypedArray())
        }
    }

    internal companion object {
        //the valid feature names, in the order the consent state lists them
        val validFeatureNames: Array<String> = arrayOf(
            Countly.CountlyFeatureNames.sessions,
            Countly.CountlyFeatureNames.events,
            Countly.CountlyFeatureNames.views,
            Countly.CountlyFeatureNames.location,
            Countly.CountlyFeatureNames.crashes,
            Countly.CountlyFeatureNames.attribution,
            Countly.CountlyFeatureNames.users,
            Countly.CountlyFeatureNames.push,
            Countly.CountlyFeatureNames.starRating,
            Countly.CountlyFeatureNames.remoteConfig,
            Countly.CountlyFeatureNames.apm,
            Countly.CountlyFeatureNames.feedback,
            Countly.CountlyFeatureNames.clicks,
            Countly.CountlyFeatureNames.scrolls,
            Countly.CountlyFeatureNames.content,
            Countly.CountlyFeatureNames.metrics,
        )
    }
}

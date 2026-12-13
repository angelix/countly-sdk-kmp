// The remote config module: downloads the remote config values, stores them and hands them out, enrolls the user into
// the A/B tests of their keys, and offers the calls meant for testing A/B test experiments. When configured to, it
// downloads at the end of init, when the remote config consent is given and after a device ID change, and it keeps,
// marked as cached, or clears the values of an earlier device ID. Besides the callbacks, the values and the finished
// downloads can be observed as flows, and each callback call has a suspend counterpart.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import ly.count.kmp.sdk.internal.RemoteConfigHelper
import ly.count.kmp.sdk.internal.RemoteConfigValueStore
import ly.count.kmp.sdk.internal.json.JSONException
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.concurrent.Volatile
import kotlin.coroutines.resume
import kotlin.jvm.JvmSynthetic

/** The remote config and A/B testing of an SDK instance; the app reaches it through [RemoteConfig]. */
public class ModuleRemoteConfig internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    private val iRGenerator: ImmediateRequestGenerator = config.immediateRequestGenerator!!

    //set by a device ID change that downloads the values once the modules hear of the change
    @Volatile
    private var updateRemoteConfigAfterIdChange: Boolean = false

    // Stores the fetched A/B test variants
    @Volatile
    private var variantContainer: Map<String, Array<String>> = emptyMap()

    // Stores the fetched A/B test information (includes exp ID, description etc.)
    @Volatile
    private var experimentContainer: Map<String, ExperimentInformation> = emptyMap()

    // dedicated lock for remote config: the stored values, the halted flag and the callbacks waiting for an answer
    private val remoteConfigLock = SynchronizedObject()

    //the callbacks waiting for the answer to a request, which halt tells, as no answer arrives after it, and the halted
    //flag a download still in flight checks before writing anything
    private val waitingCallbacks = WaitingCallbacks(remoteConfigLock)

    //if set to true, it will automatically download remote configs on module startup
    private val automaticDownloadTriggersEnabled: Boolean = config.enableRemoteConfigAutomaticDownloadTriggers

    // if set to true we should add 'oi=1' to our RC download call
    private val autoEnrollEnabled: Boolean = config.enableAutoEnrollFlag

    private val remoteConfigValuesShouldBeCached: Boolean = config.enableRemoteConfigValueCaching

    //the global download callbacks; replaced as a whole, so a notification goes through the list it started with
    @Volatile
    private var downloadCallbacks: List<RCDownloadCallback> = config.remoteConfigGlobalCallbackList.toList()

    private val metricOverride: Map<String, String?>? = config.metricOverride

    //the stored values, published after every change the module makes to them
    private val valuesState: MutableStateFlow<Map<String, RCData>>

    private val downloadsFlow = MutableSharedFlow<RCDownloadResult>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    //interface for SDK users
    @Volatile
    internal var remoteConfigInterface: RemoteConfig? = null

    init {
        L.v("[ModuleRemoteConfig] Initialising")
        L.d("[ModuleRemoteConfig] Setting if remote config Automatic triggers enabled, $automaticDownloadTriggersEnabled, caching enabled: $remoteConfigValuesShouldBeCached, auto enroll enabled: $autoEnrollEnabled")

        valuesState = MutableStateFlow(loadConfig().getAllValues())
        remoteConfigInterface = RemoteConfig()
    }

    /**
     * Internal call for updating remote config keys
     *
     * @param keysOnly set if these are the only keys to update
     * @param keysExcept set if these keys should be ignored from the update
     * @param devProvidedCallback dev provided callback that is called after the update is done
     */
    internal fun updateRemoteConfigValues(keysOnly: Array<String>?, keysExcept: Array<String>?, devProvidedCallback: RCDownloadCallback?) {
        L.d("[ModuleRemoteConfig] Updating remote config values")

        val preparedKeys = RemoteConfigHelper.prepareKeysIncludeExclude(keysOnly, keysExcept, L)
        val fullUpdate = preparedKeys[0].isNullOrEmpty() && preparedKeys[1].isNullOrEmpty()
        var waiting: WaitingCallbacks.WaitingCallback? = null

        try {
            // checks
            if (deviceIdProvider.isTemporaryIdEnabled() || requestQueueProvider.queueContainsTemporaryIdItems()) {
                //temporary id mode enabled, abort
                L.d("[ModuleRemoteConfig] RemoteConfig value update was aborted, temporary device ID mode is set")
                NotifyDownloadCallbacks(devProvidedCallback, RequestResult.Error, "Can't complete call, temporary device ID is set", fullUpdate, null)
                return
            }

            //prepare metrics and request data
            val preparedMetrics = deviceInfo.getMetrics(metricOverride, L)
            val requestData = requestQueueProvider.prepareRemoteConfigRequest(preparedKeys[0], preparedKeys[1], preparedMetrics, autoEnrollEnabled)
            L.d("[ModuleRemoteConfig] RemoteConfig requestData:[$requestData]")

            val cp = requestQueueProvider.createConnectionProcessor()
            val networkingIsEnabled = cp.configProvider.getNetworkingEnabled()
            val requestedForAppKey = baseInfoProvider.getAppKey()
            val requestedFromServerUrl = baseInfoProvider.getServerURL()
            val requestedForDeviceId = deviceIdProvider.getDeviceId()
            //a download without keys to include or omit, null or empty, answers with every value, which replace the stored ones
            val clearOldValues = fullUpdate

            val waitingForAnswer = waitingCallbacks.await {
                NotifyDownloadCallbacks(devProvidedCallback, RequestResult.Error, downloadStoppedError, fullUpdate, null)
            } ?: return
            waiting = waitingForAnswer

            iRGenerator.CreateImmediateRequestMaker().doWork(requestData, "/o/sdk", cp, false, networkingIsEnabled, { checkResponse ->
                if (!waitingForAnswer.take()) {
                    //the values belong to the user before the halt, and halt already told the callbacks
                    L.d("[ModuleRemoteConfig] the instance was halted before the remote config response arrived, dropping it")
                    return@doWork
                }
                onDownloadAnswer(checkResponse, clearOldValues, devProvidedCallback, fullUpdate, requestedForAppKey, requestedFromServerUrl, requestedForDeviceId)
            }, L)
        } catch (ex: Exception) {
            L.e("[ModuleRemoteConfig] Encountered internal error while trying to perform a remote config update. $ex")
            healthTracker.recordLogCode("e901")
            if (waiting == null || waiting.take()) {
                NotifyDownloadCallbacks(devProvidedCallback, RequestResult.Error, "Encountered internal error while trying to perform a remote config update", fullUpdate, null)
            }
        }
    }

    /**
     * Stores the values of a download's answer [checkResponse] and tells the callbacks, unless there is no answer or
     * the app key, server URL or device ID the download was asked with changed since.
     */
    private fun onDownloadAnswer(
        checkResponse: JSONObject?,
        clearOldValues: Boolean,
        devProvidedCallback: RCDownloadCallback?,
        fullUpdate: Boolean,
        requestedForAppKey: String,
        requestedFromServerUrl: String,
        requestedForDeviceId: String,
    ) {
        L.d("[ModuleRemoteConfig] Processing remote config received response, received response is null:[${checkResponse == null}]")
        if (checkResponse == null) {
            NotifyDownloadCallbacks(devProvidedCallback, RequestResult.Error, "Encountered problem while trying to reach the server, possibly no internet connection", fullUpdate, null)
            return
        }

        var error: String? = null
        var newRC: Map<String, RCData>? = null
        //the answer arrives on a background thread; under the instance lock it applies as one step against the app's
        //calls, so the device ID it checks is the one its values are stored for: a device ID change clears the stored
        //values well before it sets the next ID
        synchronized(_cly.lock) {
            if (requestedForAppKey != baseInfoProvider.getAppKey() || requestedFromServerUrl != baseInfoProvider.getServerURL()) {
                L.d("[ModuleRemoteConfig] the app key or the server URL changed before the remote config response arrived, dropping it")
                error = "The app key or the server URL changed before the remote config response arrived"
                return@synchronized
            }

            //a device ID change makes the stored values another user's, so the values asked for before it are as well
            if (requestedForDeviceId != deviceIdProvider.getDeviceId()) {
                L.d("[ModuleRemoteConfig] the device ID changed before the remote config response arrived, dropping it")
                error = "The device ID changed before the remote config response arrived"
                return@synchronized
            }

            val downloaded = RemoteConfigHelper.DownloadedValuesIntoMap(checkResponse, L)
            newRC = downloaded

            try {
                if (!mergeCheckResponseIntoCurrentValues(clearOldValues, downloaded)) {
                    error = downloadStoppedError
                }
            } catch (ex: Exception) {
                L.e("[ModuleRemoteConfig] updateRemoteConfigValues - execute, Encountered internal issue while trying to download remote config information from the server, [$ex]")
                error = "Encountered internal issue while trying to download remote config information from the server, [$ex]"
            }
        }

        NotifyDownloadCallbacks(devProvidedCallback, if (error == null) RequestResult.Success else RequestResult.Error, error, fullUpdate, newRC)
    }

    /**
     * Internal function to form and send a request to enroll user for given keys
     *
     * @param keys
     */
    internal fun enrollIntoABTestsForKeysInternal(keys: Array<String>) {
        L.d("[ModuleRemoteConfig] Enrolling user for the given keys:" + keys.contentToString())

        if (deviceIdProvider.isTemporaryIdEnabled() || requestQueueProvider.queueContainsTemporaryIdItems()) {
            L.d("[ModuleRemoteConfig] Enrolling user was aborted, temporary device ID mode is set or device ID is null.")
            return
        }

        requestQueueProvider.enrollToKeys(keys)
    }

    /**
     * Internal function to form and send the request to remove user from A/B testes for given keys
     *
     * @param keys
     */
    internal fun exitABTestsForKeysInternal(keys: Array<String>) {
        L.d("[ModuleRemoteConfig] Removing user for the tests with given keys:" + keys.contentToString())

        if (deviceIdProvider.isTemporaryIdEnabled() || requestQueueProvider.queueContainsTemporaryIdItems()) {
            L.d("[ModuleRemoteConfig] Removing user from tests was aborted, temporary device ID mode is set or device ID is null.")
            return
        }

        requestQueueProvider.exitForKeys(keys)
    }

    /**
     * Internal call for fetching all variants of A/B test experiments
     *
     * @param callback called after the fetch is done
     * @param shouldFetchExperimentInfo if true this call would fetch experiment information including the variants
     */
    internal fun testingFetchVariantInformationInternal(callback: RCVariantCallback, shouldFetchExperimentInfo: Boolean) {
        var waiting: WaitingCallbacks.WaitingCallback? = null
        try {
            L.d("[ModuleRemoteConfig] Fetching all A/B test variants/info")

            if (deviceIdProvider.isTemporaryIdEnabled() || requestQueueProvider.queueContainsTemporaryIdItems()) {
                L.d("[ModuleRemoteConfig] Fetching all A/B test variants was aborted, temporary device ID mode is set or device ID is null.")
                report(callback, RequestResult.Error, "Temporary device ID mode is set or device ID is null.")
                return
            }

            // prepare request data
            val requestData = if (shouldFetchExperimentInfo) requestQueueProvider.prepareFetchAllExperiments() else requestQueueProvider.prepareFetchAllVariants()

            L.d("[ModuleRemoteConfig] Fetching all A/B test variants/info requestData:[$requestData]")

            val cp = requestQueueProvider.createConnectionProcessor()
            val networkingIsEnabled = cp.configProvider.getNetworkingEnabled()

            val waitingForAnswer = waitingCallbacks.await { report(callback, RequestResult.Error, answerStoppedError) } ?: return
            waiting = waitingForAnswer

            iRGenerator.CreateImmediateRequestMaker().doWork(requestData, "/o/sdk", cp, false, networkingIsEnabled, { checkResponse ->
                if (!waitingForAnswer.take()) {
                    L.d("[ModuleRemoteConfig] the instance was halted before the A/B test variants/info arrived, dropping them")
                    return@doWork
                }
                L.d("[ModuleRemoteConfig] Processing Fetching all A/B test variants/info received response, received response is null:[${checkResponse == null}]")
                if (checkResponse == null) {
                    report(callback, RequestResult.NetworkIssue, "Encountered problem while trying to reach the server, possibly no internet connection")
                    return@doWork
                }

                if (shouldFetchExperimentInfo) {
                    experimentContainer = RemoteConfigHelper.convertExperimentInfoJsonToMap(checkResponse, L)
                } else {
                    variantContainer = RemoteConfigHelper.convertVariantsJsonToMap(checkResponse, L)
                }

                report(callback, RequestResult.Success, null)
            }, L)
        } catch (ex: Exception) {
            L.e("[ModuleRemoteConfig] Encountered internal error while trying to fetch all A/B test variants/info. $ex")
            healthTracker.recordLogCode("e901")
            if (waiting == null || waiting.take()) {
                report(callback, RequestResult.Error, "Encountered internal error while trying to fetch all A/B test variants/info.")
            }
        }
    }

    internal fun testingEnrollIntoVariantInternal(key: String, variant: String, callback: RCVariantCallback) {
        var waiting: WaitingCallbacks.WaitingCallback? = null
        try {
            L.d("[ModuleRemoteConfig] Enrolling A/B test variants, Key/Variant pairs:[$key][$variant]")

            if (deviceIdProvider.isTemporaryIdEnabled() || requestQueueProvider.queueContainsTemporaryIdItems()) {
                L.d("[ModuleRemoteConfig] Enrolling A/B test variants was aborted, temporary device ID mode is set or device ID is null.")
                report(callback, RequestResult.Error, "Temporary device ID mode is set or device ID is null.")
                return
            }

            // check Key and Variant
            if (key.isEmpty() || variant.isEmpty()) {
                L.w("[ModuleRemoteConfig] Enrolling A/B test variants, Key/Variant pair is invalid. Aborting.")
                healthTracker.recordLogCode("w700")
                report(callback, RequestResult.Error, invalidVariantError)
                return
            }

            // prepare request data
            val requestData = requestQueueProvider.prepareEnrollVariant(key, variant)

            L.d("[ModuleRemoteConfig] Enrolling A/B test variants requestData:[$requestData]")

            val cp = requestQueueProvider.createConnectionProcessor()
            val networkingIsEnabled = cp.configProvider.getNetworkingEnabled()

            val waitingForAnswer = waitingCallbacks.await { report(callback, RequestResult.Error, answerStoppedError) } ?: return
            waiting = waitingForAnswer

            iRGenerator.CreateImmediateRequestMaker().doWork(requestData, "/i", cp, false, networkingIsEnabled, { checkResponse ->
                if (!waitingForAnswer.take()) {
                    L.d("[ModuleRemoteConfig] the instance was halted before the A/B test variant enrollment was answered, dropping the answer")
                    return@doWork
                }
                L.d("[ModuleRemoteConfig] Processing Fetching all A/B test variants received response, received response is null:[${checkResponse == null}]")
                if (checkResponse == null) {
                    report(callback, RequestResult.NetworkIssue, "Encountered problem while trying to reach the server, possibly no internet connection")
                    return@doWork
                }

                try {
                    if (!isResponseValid(checkResponse)) {
                        report(callback, RequestResult.NetworkIssue, "Bad response from the server:$checkResponse")
                        return@doWork
                    }

                    RCAutomaticDownloadTrigger(true) //todo afterwards cache only that one key

                    report(callback, RequestResult.Success, null)
                } catch (ex: Exception) {
                    L.e("[ModuleRemoteConfig] testingEnrollIntoVariantInternal - execute, Encountered internal issue while trying to enroll to the variant, [$ex]")
                    report(callback, RequestResult.Error, "Encountered internal error while trying to take care of the A/B test variant enrolment.")
                }
            }, L)
        } catch (ex: Exception) {
            L.e("[ModuleRemoteConfig] Encountered internal error while trying to enroll A/B test variants. $ex")
            healthTracker.recordLogCode("e901")
            if (waiting == null || waiting.take()) {
                report(callback, RequestResult.Error, "Encountered internal error while trying to enroll A/B test variants.")
            }
        }
    }

    /**
     * Merge the values acquired from the server into the current values.
     * Clear if needed.
     *
     * @return false when the instance was halted, nothing is stored then
     */
    internal fun mergeCheckResponseIntoCurrentValues(clearOldValues: Boolean, newRC: Map<String, RCData>): Boolean {
        synchronized(remoteConfigLock) {
            if (waitingCallbacks.halted) {
                L.d("[ModuleRemoteConfig] mergeCheckResponseIntoCurrentValues, the instance was halted, the values are not stored")
                return false
            }
            val rcvs = loadConfig()
            rcvs.mergeValues(newRC, clearOldValues)
            L.d("[ModuleRemoteConfig] Finished remote config processing, starting saving")
            saveConfig(rcvs)
            L.d("[ModuleRemoteConfig] Finished remote config saving")
            return true
        }
    }

    /**
     * Checks and evaluates the response from the server
     *
     * @param responseJson - JSONObject response
     * @return true when the server answered with success
     */
    private fun isResponseValid(responseJson: JSONObject): Boolean {
        try {
            return responseJson.get("result") == "Success"
        } catch (e: JSONException) {
            L.e("[ModuleRemoteConfig] isResponseValid, encountered issue, $e")
            return false
        }
    }

    private fun getRCValue(key: String): RCData {
        try {
            val rcvs = loadConfig()
            return rcvs.getValue(key)
        } catch (ex: Exception) {
            L.e("[ModuleRemoteConfig] getValue, Call failed:[$ex]")
            healthTracker.recordLogCode("e901")
            return RCData(null, true)
        }
    }

    /** Stores [rcvs] and publishes the values it holds. Called under the remote config lock. */
    private fun saveConfig(rcvs: RemoteConfigValueStore) {
        storageProvider.setRemoteConfigValues(rcvs.dataToString())
        valuesState.value = rcvs.getAllValues()
    }

    private fun loadConfig(): RemoteConfigValueStore {
        val rcvsString = storageProvider.getRemoteConfigValues()
        return RemoteConfigValueStore.dataFromString(rcvsString, remoteConfigValuesShouldBeCached, L)
    }

    private fun clearValueStoreInternal() {
        synchronized(remoteConfigLock) {
            storageProvider.setRemoteConfigValues("")
            valuesState.value = emptyMap()
        }
    }

    private fun getAllRemoteConfigValuesInternal(): Map<String, RCData> {
        synchronized(remoteConfigLock) {
            try {
                val rcvs = loadConfig()
                return rcvs.getAllValues()
            } catch (ex: Exception) {
                L.e("[ModuleRemoteConfig] getAllRemoteConfigValuesInternal, Call failed:[$ex]")
                healthTracker.recordLogCode("e901")
                return LinkedHashMap()
            }
        }
    }

    /** Gets all AB testing variants stored in the memory */
    private fun testingGetAllVariantsInternal(): Map<String, Array<String>> = variantContainer.toMap()

    /** Get all variants for a given key if exists. Else returns null. */
    private fun testingGetVariantsForKeyInternal(key: String): Array<String>? = variantContainer[key]?.copyOf()

    /**
     * Before a device ID change: caches or clears the values, and notes that the change downloads them again when the
     * automatic triggers are on and the remote config consent is given.
     */
    internal fun clearAndDownloadAfterIdChange() {
        L.v("[RemoteConfig] Clearing remote config values and preparing to download after ID update")

        CacheOrClearRCValuesIfNeeded()

        if (automaticDownloadTriggersEnabled && consentProvider.getConsent(Countly.CountlyFeatureNames.remoteConfig)) {
            updateRemoteConfigAfterIdChange = true
        }
    }

    /** Marks the stored values as cached when value caching is on, and clears them otherwise. */
    internal fun CacheOrClearRCValuesIfNeeded() {
        L.v("[RemoteConfig] CacheOrClearRCValuesIfNeeded, cacheclearing values")
        synchronized(remoteConfigLock) {
            val rc = loadConfig()
            rc.cacheClearValues()
            saveConfig(rc)
        }
    }

    /**
     * Tells the global download callbacks, then the flow of finished downloads, then [devProvidedCallback], how a
     * download ended. They hear it in one step on the main thread, where the app's callbacks are called, so the order
     * holds wherever the answer arrived; with no callback to call there, they hear it where this is. A coroutine that
     * waits for its download is resumed where this is, once that step was handed to the main thread: it may be what
     * holds the main thread up, so it does not wait for it.
     */
    private fun NotifyDownloadCallbacks(devProvidedCallback: RCDownloadCallback?, requestResult: RequestResult, message: String?, fullUpdate: Boolean, downloadedValues: Map<String, RCData>?) {
        val globalCallbacks = downloadCallbacks
        val resumesItsCaller = devProvidedCallback is ResumesACoroutine
        val notify = {
            for (callback in globalCallbacks) {
                report(callback, requestResult, message, fullUpdate, downloadedValues)
            }

            downloadsFlow.tryEmit(RCDownloadResult(requestResult, message, fullUpdate, downloadedValues ?: emptyMap()))

            if (!resumesItsCaller) {
                report(devProvidedCallback, requestResult, message, fullUpdate, downloadedValues)
            }
        }

        if (globalCallbacks.isEmpty() && (devProvidedCallback == null || resumesItsCaller)) {
            notify()
        } else {
            runOnMainThread(notify)
        }
        if (resumesItsCaller) {
            report(devProvidedCallback, requestResult, message, fullUpdate, downloadedValues)
        }
    }

    /** Tells the app's download [callback] how its download ended, as [callApp] says. */
    private fun report(callback: RCDownloadCallback?, result: RequestResult, error: String?, fullUpdate: Boolean, values: Map<String, RCData>?) {
        callApp(callback, "A download callback") { it.callback(result, error, fullUpdate, values) }
    }

    /** Tells the app's A/B testing [callback] how its call ended, as [callApp] says. */
    private fun report(callback: RCVariantCallback, result: RequestResult, error: String?) {
        callApp(callback, "A variant callback") { it.callback(result, error) }
    }

    /**
     * Caches or clears the stored values first when [cacheClearOldValues], then downloads every value when the
     * automatic triggers are on and the remote config consent is given.
     */
    internal fun RCAutomaticDownloadTrigger(cacheClearOldValues: Boolean) {
        if (cacheClearOldValues) {
            CacheOrClearRCValuesIfNeeded()
        }

        if (!requestQueueProvider.proxyCanBeUsed()) {
            //the values are downloaded when a proxy that can be used, or none, is set
            L.d("[RemoteConfig] Automatic RC update trigger skipped, the proxy cannot be used")
            return
        }

        if (automaticDownloadTriggersEnabled && consentProvider.getConsent(Countly.CountlyFeatureNames.remoteConfig)) {
            L.d("[RemoteConfig] Automatically updating remote config values")
            updateRemoteConfigValues(null, null, null)
        } else {
            L.v("[RemoteConfig] Automatic RC update trigger skipped")
        }
    }

    override fun onConsentChanged(consentChangeDelta: List<String>, newConsent: Boolean, changeSource: ModuleConsent.ConsentChangeSource) {
        //a device ID change without merge takes the consents away, and downloads the values itself when it is over
        if (consentChangeDelta.contains(Countly.CountlyFeatureNames.remoteConfig) && changeSource != ModuleConsent.ConsentChangeSource.DeviceIDChangedNotMerged) {
            if (newConsent) {
                L.d("[RemoteConfig] onConsentChanged, Consent given, will update RC values")
                //if consent was just given trigger automatic RC download if needed
                RCAutomaticDownloadTrigger(false)
            }
        }
    }

    override fun deviceIdChanged(withoutMerge: Boolean) {
        L.v("[RemoteConfig] Device ID changed will update values: [$updateRemoteConfigAfterIdChange]")

        if (updateRemoteConfigAfterIdChange) {
            updateRemoteConfigAfterIdChange = false
            RCAutomaticDownloadTrigger(true)
        }
    }

    override fun initFinished(config: CountlyConfig) {
        //update remote config_ values if automatic update is enabled and we are not in temporary id mode
        //an init that leaves temporary id mode downloads them with that exit, whichever init step runs first
        val initExitsTemporaryIdMode = _cly.moduleDeviceId?.exitTempIdAfterInit == true
        if (!deviceIdProvider.isTemporaryIdEnabled() && !initExitsTemporaryIdMode) {
            RCAutomaticDownloadTrigger(false)
        }
    }

    override fun halt() {
        remoteConfigInterface = null

        //the waiting callbacks share the lock, so a merge that is already writing finishes first and every later one
        //sees the flag
        waitingCallbacks.halt { ex -> L.e("[ModuleRemoteConfig] halt, a callback waiting for an answer failed, [$ex]") }
    }

    // ==================================================================
    // ==================================================================
    // INTERFACE
    // ==================================================================
    // ==================================================================

    /**
     * The remote config of an SDK instance: downloading, reading and clearing its values, the A/B tests of their
     * keys, and the calls meant for testing A/B test experiments.
     */
    public inner class RemoteConfig internal constructor() {
        /**
         * The stored values, as [getValues] returns them. A new map is published whenever the SDK changes them: after
         * a download, a device ID change that caches or clears them, and [clearAll].
         */
        public val cachedValues: StateFlow<Map<String, RCData>> = valuesState.asStateFlow()

        /**
         * The result of every finished download, emitted after the global download callbacks heard it and before the
         * download's own callback does. A download refused for missing consent is not emitted. Results are not
         * replayed to later collectors. A suspend download does not wait for them: on Android and iOS, where the
         * global download callbacks run on the main thread, it can return before they and this flow heard of it.
         */
        public val downloads: SharedFlow<RCDownloadResult> = downloadsFlow.asSharedFlow()

        /**
         * Manual remote config call that will initiate a download of all except the given remote config keys.
         * If no keys are provided then it will download all available RC values
         *
         * @param keysToOmit A list of keys that need to be downloaded
         * @param callback This is called when the operation concludes
         */
        public fun downloadOmittingKeys(keysToOmit: Array<String>?, callback: RCDownloadCallback?) {
            synchronized(_cly.lock) {
                L.i("[RemoteConfig] downloadOmittingKeys")
                if (!isLiveHandle("[RemoteConfig] downloadOmittingKeys")) {
                    report(callback, RequestResult.Error, notLiveHandleError, false, null)
                    return
                }

                if (!consentProvider.getConsent(Countly.CountlyFeatureNames.remoteConfig)) {
                    report(callback, RequestResult.Error, null, false, null)
                    return
                }
                if (keysToOmit == null) {
                    L.w("[RemoteConfig] downloadOmittingKeys passed 'keys to ignore' array is null")
                    healthTracker.recordLogCode("w700")
                }

                updateRemoteConfigValues(null, keysToOmit, callback)
            }
        }

        /**
         * Downloads every remote config value except those of [keysToOmit], every value when it is null or empty, and
         * returns what [RCDownloadCallback] would hear.
         */
        @JvmSynthetic
        public suspend fun downloadOmittingKeys(keysToOmit: Array<String>?): RCDownloadResult = awaitDownload { downloadOmittingKeys(keysToOmit, it) }

        /**
         * Downloads every remote config value except those of the keys in the list [keysToOmit], every value when the
         * list is empty.
         *
         * @param callback This is called when the operation concludes
         */
        @JvmSynthetic
        public fun downloadOmittingKeys(keysToOmit: List<String>, callback: RCDownloadCallback?) {
            downloadOmittingKeys(keysToOmit.toTypedArray(), callback)
        }

        /**
         * Downloads every remote config value except those of the keys in the list [keysToOmit], every value when the
         * list is empty, and returns what [RCDownloadCallback] would hear.
         */
        @JvmSynthetic
        public suspend fun downloadOmittingKeys(keysToOmit: List<String>): RCDownloadResult = downloadOmittingKeys(keysToOmit.toTypedArray())

        /**
         * Manual remote config call that will initiate a download of only the given remote config keys.
         * If no keys are provided then it will download all available RC values
         *
         * @param keysToInclude Keys for which the RC should be initialized
         * @param callback This is called when the operation concludes
         */
        public fun downloadSpecificKeys(keysToInclude: Array<String>?, callback: RCDownloadCallback?) {
            synchronized(_cly.lock) {
                L.i("[RemoteConfig] downloadSpecificKeys")
                if (!isLiveHandle("[RemoteConfig] downloadSpecificKeys")) {
                    report(callback, RequestResult.Error, notLiveHandleError, false, null)
                    return
                }
                if (!consentProvider.getConsent(Countly.CountlyFeatureNames.remoteConfig)) {
                    report(callback, RequestResult.Error, null, false, null)
                    return
                }
                if (keysToInclude == null) {
                    L.w("[RemoteConfig] downloadSpecificKeys passed 'keys to include' array is null")
                    healthTracker.recordLogCode("w700")
                }

                updateRemoteConfigValues(keysToInclude, null, callback)
            }
        }

        /**
         * Downloads the remote config values of [keysToInclude], every value when it is null or empty, and returns
         * what [RCDownloadCallback] would hear.
         */
        @JvmSynthetic
        public suspend fun downloadSpecificKeys(keysToInclude: Array<String>?): RCDownloadResult = awaitDownload { downloadSpecificKeys(keysToInclude, it) }

        /**
         * Downloads the remote config values of the keys in the list [keysToInclude], every value when the list is
         * empty.
         *
         * @param callback This is called when the operation concludes
         */
        @JvmSynthetic
        public fun downloadSpecificKeys(keysToInclude: List<String>, callback: RCDownloadCallback?) {
            downloadSpecificKeys(keysToInclude.toTypedArray(), callback)
        }

        /**
         * Downloads the remote config values of the keys in the list [keysToInclude], every value when the list is
         * empty, and returns what [RCDownloadCallback] would hear.
         */
        @JvmSynthetic
        public suspend fun downloadSpecificKeys(keysToInclude: List<String>): RCDownloadResult = downloadSpecificKeys(keysToInclude.toTypedArray())

        /**
         * Manual remote config call that will initiate a download of all available remote config keys.
         *
         * @param callback This is called when the operation concludes
         */
        public fun downloadAllKeys(callback: RCDownloadCallback?) {
            synchronized(_cly.lock) {
                L.i("[RemoteConfig] downloadAllKeys")
                if (!isLiveHandle("[RemoteConfig] downloadAllKeys")) {
                    report(callback, RequestResult.Error, notLiveHandleError, true, null)
                    return
                }

                if (!consentProvider.getConsent(Countly.CountlyFeatureNames.remoteConfig)) {
                    report(callback, RequestResult.Error, null, true, null)
                    return
                }

                updateRemoteConfigValues(null, null, callback)
            }
        }

        /** Downloads every remote config value and returns what [RCDownloadCallback] would hear. */
        @JvmSynthetic
        public suspend fun downloadAllKeys(): RCDownloadResult = awaitDownload { downloadAllKeys(it) }

        /**
         * Returns all available remote config values
         *
         * @return The available RC values
         */
        public fun getValues(): Map<String, RCData> {
            L.i("[RemoteConfig] getValues")
            return getAllRemoteConfigValuesInternal()
        }

        /**
         * Returns all available remote config values and enrolls to A/B tests for those values
         *
         * @return The available RC values
         */
        public fun getAllValuesAndEnroll(): Map<String, RCData> {
            L.i("[RemoteConfig] getAllValuesAndEnroll")
            val values = getAllRemoteConfigValuesInternal()

            if (values.isNotEmpty()) {
                enrollIntoABTestsForKeys(values.keys.toTypedArray())
            } else {
                L.i("[RemoteConfig] getAllValuesAndEnroll, No value to enroll")
            }
            return values
        }

        /**
         * Return the remote config value for a specific key
         *
         * @param key Key for which the remote config value needs to be returned
         * @return The returned value. If no value existed for the key then the inner object (value) will be returned as "null"
         */
        public fun getValue(key: String?): RCData {
            L.i("[RemoteConfig] getValue, key:[$key]")
            if (key.isNullOrEmpty()) {
                L.i("[RemoteConfig] getValue, A valid key should be provided to get its value.")
                return RCData(null, true)
            }
            return synchronized(remoteConfigLock) { getRCValue(key) }
        }

        /**
         * Returns the remote config value for a specific key and enrolls to A/B tests for it
         *
         * @param key Key for which the remote config value needs to be returned
         * @return The returned value. If no value existed for the key then the inner object will be returned as "null"
         */
        public fun getValueAndEnroll(key: String?): RCData {
            L.i("[RemoteConfig] getValueAndEnroll, key:[$key]")
            if (key.isNullOrEmpty()) {
                L.i("[RemoteConfig] getValueAndEnroll, A valid key should be provided to get its value.")
                return RCData(null, true)
            }
            val data = synchronized(remoteConfigLock) { getRCValue(key) }
            if (data.value != null) {
                enrollIntoABTestsForKeys(arrayOf(key))
            } else {
                L.i("[RemoteConfig] getValueAndEnroll, No value to enroll")
            }
            return data
        }

        /**
         * Enrolls user to AB tests of the given keys.
         *
         * @param keys - String array of keys (parameters)
         */
        public fun enrollIntoABTestsForKeys(keys: Array<String>?) {
            synchronized(_cly.lock) {
                L.i("[RemoteConfig] enrollIntoABTestsForKeys")
                if (!isLiveHandle("[RemoteConfig] enrollIntoABTestsForKeys")) {
                    return
                }

                if (keys == null || keys.isEmpty()) {
                    L.w("[RemoteConfig] enrollIntoABTestsForKeys, A key should be provided to enroll the user.")
                    healthTracker.recordLogCode("w700")
                    return
                }

                if (!consentProvider.getConsent(Countly.CountlyFeatureNames.remoteConfig)) {
                    return
                }

                enrollIntoABTestsForKeysInternal(keys)
            }
        }

        /** Enrolls the user into the A/B tests of the keys in the list [keys]. */
        @JvmSynthetic
        public fun enrollIntoABTestsForKeys(keys: List<String>) {
            enrollIntoABTestsForKeys(keys.toTypedArray())
        }

        /**
         * Removes user from A/B tests for the given keys. If no key provided would remove the user from all tests.
         *
         * @param keys - String array of keys (parameters)
         */
        public fun exitABTestsForKeys(keys: Array<String>?) {
            synchronized(_cly.lock) {
                L.i("[RemoteConfig] exitABTestsForKeys")
                if (!isLiveHandle("[RemoteConfig] exitABTestsForKeys")) {
                    return
                }

                if (!consentProvider.getConsent(Countly.CountlyFeatureNames.remoteConfig)) {
                    return
                }

                exitABTestsForKeysInternal(keys ?: arrayOf())
            }
        }

        /** Takes the user out of the A/B tests of the keys in the list [keys], out of every test when the list is empty. */
        @JvmSynthetic
        public fun exitABTestsForKeys(keys: List<String>) {
            exitABTestsForKeys(keys.toTypedArray())
        }

        /**
         * Register a global callback for when download operations have finished
         *
         * @param callback The callback that should be added
         */
        public fun registerDownloadCallback(callback: RCDownloadCallback?) {
            synchronized(_cly.lock) {
                L.i("[RemoteConfig] registerDownloadCallback")
                if (!isLiveHandle("[RemoteConfig] registerDownloadCallback")) {
                    return
                }
                if (callback == null) {
                    L.w("[RemoteConfig] registerDownloadCallback, the provided callback is null, it is not registered")
                    return
                }
                downloadCallbacks = downloadCallbacks + callback
            }
        }

        /**
         * Unregister a global download callback
         *
         * @param callback The callback that should be removed
         */
        public fun removeDownloadCallback(callback: RCDownloadCallback?) {
            synchronized(_cly.lock) {
                L.i("[RemoteConfig] removeDownloadCallback")
                if (!isLiveHandle("[RemoteConfig] removeDownloadCallback")) {
                    return
                }
                val index = downloadCallbacks.indexOf(callback)
                if (index >= 0) {
                    downloadCallbacks = downloadCallbacks.filterIndexed { i, _ -> i != index }
                }
            }
        }

        /**
         * Clear all stored remote config values.
         */
        public fun clearAll() {
            synchronized(_cly.lock) {
                L.i("[RemoteConfig] clearAll")
                if (!isLiveHandle("[RemoteConfig] clearAll")) {
                    return
                }
                clearValueStoreInternal()
            }
        }

        /**
         * Returns all variant information as a Map<String, String[]>
         *
         * This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
         *
         * @return Return the information of all available variants
         */
        public fun testingGetAllVariants(): Map<String, Array<String>> {
            synchronized(_cly.lock) {
                L.i("[RemoteConfig] testingGetAllVariants")

                return testingGetAllVariantsInternal()
            }
        }

        /**
         * Returns all experiment information as a Map<String, ExperimentInformation>
         *
         * This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
         *
         * @return Return the information of all available variants
         */
        public fun testingGetAllExperimentInfo(): Map<String, ExperimentInformation> {
            synchronized(_cly.lock) {
                L.i("[RemoteConfig] testingGetAllExperimentInfo")

                return experimentContainer
            }
        }

        /**
         * Returns variant information for a key as a String[]
         *
         * This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
         *
         * @param key - key value to get variant information for
         * @return If returns the stored variants for the given key. Returns "null" if there are no variants for that key.
         */
        public fun testingGetVariantsForKey(key: String?): Array<String>? {
            synchronized(_cly.lock) {
                L.i("[RemoteConfig] testingGetVariantsForKey")

                if (key == null) {
                    L.i("[RemoteConfig] testingGetVariantsForKey, provided variant key can not be null")
                    return null
                }

                return testingGetVariantsForKeyInternal(key)
            }
        }

        /**
         * Download all variants of A/B testing experiments
         *
         * This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
         *
         * @param completionCallback this callback will be called when the network request finished
         */
        public fun testingDownloadVariantInformation(completionCallback: RCVariantCallback?) {
            downloadVariantInformation(completionCallback ?: RCVariantCallback { _, _ -> }, false)
        }

        /**
         * Downloads all variants of A/B testing experiments and returns what [RCVariantCallback] would hear; an error
         * when the remote config consent is not given.
         *
         * This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
         */
        @JvmSynthetic
        public suspend fun testingDownloadVariantInformation(): RCVariantResult = awaitVariant { downloadVariantInformation(it, false) }

        /**
         * Download all A/B testing experiments information
         *
         * This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
         *
         * @param completionCallback this callback will be called when the network request finished
         */
        public fun testingDownloadExperimentInformation(completionCallback: RCVariantCallback?) {
            downloadVariantInformation(completionCallback ?: RCVariantCallback { _, _ -> }, true)
        }

        /**
         * Downloads all A/B testing experiments information and returns what [RCVariantCallback] would hear; an error
         * when the remote config consent is not given.
         *
         * This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
         */
        @JvmSynthetic
        public suspend fun testingDownloadExperimentInformation(): RCVariantResult = awaitVariant { downloadVariantInformation(it, true) }

        /**
         * Enrolls user for a specific variant of A/B testing experiment
         *
         * This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
         *
         * @param keyName - key value retrieved from the fetched variants
         * @param variantName - name of the variant for the key to enroll
         * @param completionCallback this callback will be called when the network request finished
         */
        public fun testingEnrollIntoVariant(keyName: String?, variantName: String?, completionCallback: RCVariantCallback?) {
            enrollIntoVariant(keyName, variantName, completionCallback ?: RCVariantCallback { _, _ -> })
        }

        /**
         * Enrolls user for a specific variant of A/B testing experiment and returns what [RCVariantCallback] would
         * hear; an error when the remote config consent is not given or [keyName] is null.
         *
         * This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
         *
         * @param keyName - key value retrieved from the fetched variants
         * @param variantName - name of the variant for the key to enroll
         */
        @JvmSynthetic
        public suspend fun testingEnrollIntoVariant(keyName: String?, variantName: String): RCVariantResult = awaitVariant { enrollIntoVariant(keyName, variantName, it) }

        /**
         * Downloads the variants, or the experiments when [experimentInformation], for [callback]. Returns why the call
         * was refused without calling [callback], or null when [callback] hears the result.
         */
        private fun downloadVariantInformation(callback: RCVariantCallback, experimentInformation: Boolean): RCVariantResult? {
            synchronized(_cly.lock) {
                L.i(if (experimentInformation) "[RemoteConfig] testingDownloadExperimentInformation" else "[RemoteConfig] testingFetchVariantInformation")
                if (!isLiveHandle(if (experimentInformation) "[RemoteConfig] testingDownloadExperimentInformation" else "[RemoteConfig] testingDownloadVariantInformation")) {
                    return notLiveHandleResult
                }

                if (!consentProvider.getConsent(Countly.CountlyFeatureNames.remoteConfig)) {
                    return noConsentResult
                }

                testingFetchVariantInformationInternal(callback, experimentInformation)
                return null
            }
        }

        /**
         * Enrolls into the variant [variantName] of [keyName] for [callback]. Returns why the call was refused without
         * calling [callback], or null when [callback] hears the result.
         */
        private fun enrollIntoVariant(keyName: String?, variantName: String?, callback: RCVariantCallback): RCVariantResult? {
            synchronized(_cly.lock) {
                L.i("[RemoteConfig] testingEnrollIntoVariant")
                if (!isLiveHandle("[RemoteConfig] testingEnrollIntoVariant")) {
                    return notLiveHandleResult
                }

                if (!consentProvider.getConsent(Countly.CountlyFeatureNames.remoteConfig)) {
                    return noConsentResult
                }

                if (keyName == null || variantName == null) {
                    L.w("[RemoteConfig] testEnrollIntoVariant, passed key or variant is null. Aborting.")
                    healthTracker.recordLogCode("w700")
                    return RCVariantResult(RequestResult.Error, invalidVariantError)
                }

                testingEnrollIntoVariantInternal(keyName, variantName, callback)
                return null
            }
        }

        /** Starts a download with [start] and waits for what its callback hears. Every download path calls back once. */
        private suspend fun awaitDownload(start: (RCDownloadCallback) -> Unit): RCDownloadResult = suspendCancellableCoroutine { continuation ->
            start(
                object : RCDownloadCallback, ResumesACoroutine {
                    override fun callback(downloadResult: RequestResult, error: String?, fullValueUpdate: Boolean, downloadedValues: Map<String, RCData>?) {
                        continuation.resume(RCDownloadResult(downloadResult, error, fullValueUpdate, downloadedValues ?: emptyMap()))
                    }
                },
            )
        }

        /**
         * Starts an A/B testing call with [start] and waits for what its callback hears, or returns the refusal [start]
         * returns when the callback will not be called.
         */
        private suspend fun awaitVariant(start: (RCVariantCallback) -> RCVariantResult?): RCVariantResult = suspendCancellableCoroutine { continuation ->
            val refusal = start(
                object : RCVariantCallback, ResumesACoroutine {
                    override fun callback(rResult: RequestResult, error: String?) {
                        continuation.resume(RCVariantResult(rResult, error))
                    }
                },
            )
            if (refusal != null) {
                continuation.resume(refusal)
            }
        }
    }

    /** The constants of the remote config API. */
    public companion object {
        /** The key of a variant's name in the variants the server answers with. */
        public const val variantObjectNameKey: String = "name"

        private const val downloadStoppedError = "The instance was stopped before the remote config response arrived"
        private const val answerStoppedError = "The instance was stopped before the server answered"
        private const val invalidVariantError = "Provided key/variant pair is invalid."
        private val noConsentResult = RCVariantResult(RequestResult.Error, "The remote config consent is not given")
        private val notLiveHandleResult = RCVariantResult(RequestResult.Error, notLiveHandleError)
    }
}

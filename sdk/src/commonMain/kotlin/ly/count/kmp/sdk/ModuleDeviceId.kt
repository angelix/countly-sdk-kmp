// The device ID as the app reaches it: changing it with or without merging the user's data on the server, the
// temporary ID mode that holds requests until a real ID is set, and the ID and its type as a flow.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.concurrent.Volatile

/** The device ID module of an SDK instance; the app reaches it through [DeviceId]. */
public class ModuleDeviceId internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    internal var exitTempIdAfterInit = false
    internal var cleanupTempIdAfterInit = false

    internal val deviceIdInstance: ly.count.kmp.sdk.DeviceId

    @Volatile
    internal var deviceIdInterface: DeviceId? = null

    private val deviceIdState: MutableStateFlow<DeviceIdState>

    init {
        L.v("[ModuleDeviceId] Initialising")

        val customIDWasProvided = config.deviceID != null

        if (config.clearStoredDeviceId) {
            clearStoredDeviceId()
        }

        if (config.temporaryDeviceIdEnabled && !customIDWasProvided) {
            //if we want to use temporary ID mode and no developer custom ID is provided
            //then we override that custom ID to set the temporary mode
            config.deviceID = ly.count.kmp.sdk.DeviceId.temporaryCountlyDeviceId
        }

        deviceIdInstance = ly.count.kmp.sdk.DeviceId(config.deviceID, storageProvider, L, OpenUDIDProvider.random)
        deviceIdState = MutableStateFlow(currentDeviceIdState())

        deviceIdProvider = object : DeviceIdProvider {
            override fun getDeviceId(): String = this@ModuleDeviceId.getDeviceId()

            override fun getDeviceIdInstance(): ly.count.kmp.sdk.DeviceId = deviceIdInstance

            override fun isTemporaryIdEnabled(): Boolean = this@ModuleDeviceId.isTemporaryIdEnabled()
        }
        config.deviceIdProvider = deviceIdProvider

        val temporaryDeviceIdIsCurrentlyEnabled = deviceIdInstance.isTemporaryIdModeEnabled()
        L.d("[ModuleDeviceId] [TemporaryDeviceId] Temp ID should be enabled[${config.temporaryDeviceIdEnabled}] Currently enabled: [$temporaryDeviceIdIsCurrentlyEnabled]")

        if (temporaryDeviceIdIsCurrentlyEnabled && customIDWasProvided) {
            //if a custom ID was provided and we are still in temporary ID mode
            //it means the we had tempID mode at the previous app end
            //exit tempID after init finished
            L.d("[ModuleDeviceId] [TemporaryDeviceId] Decided we have to exit temporary device ID mode, mode enabled: [${config.temporaryDeviceIdEnabled}], custom Device ID Set: [$customIDWasProvided]")

            exitTempIdAfterInit = true
        } else if (!temporaryDeviceIdIsCurrentlyEnabled) {
            //if temp ID mode is not enabled then there should also be no temp ID requests in the RQ
            //note to perform queue cleanup
            cleanupTempIdAfterInit = true
        }

        deviceIdInterface = DeviceId()
    }

    /** Forgets the device ID and its type that previous SDK runs stored, so this init resolves a device ID again. */
    private fun clearStoredDeviceId() {
        L.w("[ModuleDeviceId] clearStoredDeviceId, clearing the stored device ID, a new one will be resolved for this init")
        storageProvider.setDeviceID(null)
        storageProvider.setDeviceIDType(null)
    }

    private fun currentDeviceIdState(): DeviceIdState = DeviceIdState(deviceIdInstance.getCurrentId(), deviceIdInstance.getType())

    /** Publishes the current device ID and its type to [DeviceId.state]. */
    private fun publishDeviceIdState() {
        deviceIdState.value = currentDeviceIdState()
    }

    /** Puts [targetDeviceId] in place of the temporary ID in every stored request. */
    internal fun replaceTempIDWithRealIDinRQ(targetDeviceId: String) {
        val temporaryIdTag = "&device_id=" + ly.count.kmp.sdk.DeviceId.temporaryCountlyDeviceId
        val newIdTag = "&device_id=" + UtilsNetworking.urlEncodeString(targetDeviceId)
        storageProvider.updateRequests { requests ->
            val storedRequests = requests.toTypedArray()
            var foundOne = false
            for (a in storedRequests.indices) {
                if (storedRequests[a].contains(temporaryIdTag)) {
                    L.d("[ModuleDeviceId] [exitTemporaryIdMode] Found a tag to replace in: [${storedRequests[a]}]")
                    storedRequests[a] = storedRequests[a].replace(temporaryIdTag, newIdTag)
                    foundOne = true
                }
            }

            if (foundOne) storedRequests.asList() else null
        }
    }

    /** Leaves temporary ID mode for [deviceId]: the held requests get the ID and are sent. */
    internal fun exitTemporaryIdMode(deviceId: String) {
        L.d("[ModuleDeviceId] Calling exitTemporaryIdMode")

        if (!_cly.isInitialized()) {
            throw IllegalStateException("init must be called before exitTemporaryIdMode")
        }

        //teardown nulls the module fields, so each is read once
        val configurationModule = _cly.moduleConfiguration
        val healthCheckModule = _cly.moduleHealthCheck
        val remoteConfigModule = _cly.moduleRemoteConfig
        val config = _cly.config

        //start by changing stored ID
        deviceIdInstance.changeToCustomId(deviceId)
        publishDeviceIdState()

        // trigger fetching if the temp id given on init
        if (configurationModule != null && config != null) {
            configurationModule.fetchConfigFromServer(config)
        } else {
            L.w("[ModuleDeviceId] exitTemporaryIdMode, the configuration module is gone, not re-fetching the server config")
        }

        //update stored request for ID change to use this new ID
        replaceTempIDWithRealIDinRQ(deviceId)

        //update remote config_ values if automatic update is enabled
        if (remoteConfigModule != null) {
            remoteConfigModule.RCAutomaticDownloadTrigger(false)
        } else {
            L.w("[ModuleDeviceId] exitTemporaryIdMode, the remote config module is gone, not triggering a download")
        }

        _cly.requestQueue().attemptToSendStoredRequests()

        // trigger sending if the temp id given on init
        if (healthCheckModule != null) {
            healthCheckModule.sendHealthCheck()
        } else {
            L.w("[ModuleDeviceId] exitTemporaryIdMode, the health check module is gone, not sending a health check")
        }
    }

    /**
     * Changes the device ID to [deviceId] without merging the user's data on the server: the events recorded so far
     * are sent under the current ID and the consent of every feature is removed. [DeviceId.temporaryCountlyDeviceId]
     * enters temporary ID mode. A [timestampOffsetMs] that is not null becomes the instance's timestamp offset once
     * everything of the current ID is queued and before the next ID is set; a call that changes no ID leaves it.
     * With one, the open views end under the current ID, the running timed events are cancelled and the previous
     * event and view are forgotten, unless the call leaves temporary ID mode.
     */
    internal fun changeDeviceIdWithoutMergeInternal(deviceId: String, timestampOffsetMs: Long? = null) {
        if (deviceId.isEmpty()) {
            L.w("[ModuleDeviceId] changeDeviceIdWithoutMergeInternal, provided device ID can't be empty string")
            healthTracker.recordLogCode("w601")
            return
        }

        if (isTemporaryIdEnabled() && deviceId == ly.count.kmp.sdk.DeviceId.temporaryCountlyDeviceId) {
            // we already are in temporary mode and we want to set temporary mode
            // in this case we just ignore the request since nothing has to be done
            return
        }

        if (deviceIdInstance.getCurrentId() == deviceId) {
            //if we are attempting to change the device ID to the same ID, do nothing
            L.w("[ModuleDeviceId] changeDeviceIdWithoutMergeInternal, We are attempting to change the device ID to the same ID, request will be ignored")
            return
        }

        if (isTemporaryIdEnabled() || requestQueueProvider.queueContainsTemporaryIdItems()) {
            // we are about to exit temporary ID mode
            // because of the previous check, we know that the new type is a different one
            // we just call our method for exiting it
            // we don't end the session, we just update the device ID and connection queue
            applyTimestampOffset(timestampOffsetMs)
            exitTemporaryIdMode(deviceId)
            return
        }

        // we are either making a simple ID change or entering temporary mode
        // in both cases we act the same as the temporary ID requests will be updated with the final ID later

        //Every sibling module is read once into a local, as halt clears them, and each step is skipped on its own.
        //The device ID change itself still goes through, because that is what the developer asked for; only the
        //follow-up work a missing module owned is dropped.
        val requestQueueModule = _cly.moduleRequestQueue
        val userProfileModule = _cly.moduleUserProfile
        val sessionsModule = _cly.moduleSessions
        val consentModule = _cly.moduleConsent
        val configurationModule = _cly.moduleConfiguration
        val remoteConfigModule = _cly.moduleRemoteConfig
        val viewsModule = _cly.moduleViews
        val eventsModule = _cly.moduleEvents

        if (timestampOffsetMs != null) {
            //with an offset the next ID starts apart from the current one: the views end under the ID they ran
            //for, the timed events that run are cancelled, and no event of the next ID names an event or a view
            //from before the change
            if (viewsModule != null && eventsModule != null) {
                viewsModule.endViewsAndForgetThem()
                eventsModule.cancelTimedEventsAndForgetThePreviousEvent()
            } else {
                L.w("[ModuleDeviceId] changeDeviceIdWithoutMerge, the views or the events module is gone, not keeping the next ID apart from the current one")
            }
        }

        //force flush events so that they are associated correctly
        if (requestQueueModule != null) {
            requestQueueModule.sendEventsIfNeeded(true)
        } else {
            L.w("[ModuleDeviceId] changeDeviceIdWithoutMerge, the request queue module is gone, not flushing events")
        }

        //send user profile data because we are flushing the event queue
        if (userProfileModule != null) {
            userProfileModule.saveInternal()
        } else {
            L.w("[ModuleDeviceId] changeDeviceIdWithoutMerge, the user profile module is gone, not saving pending profile changes")
        }

        //update remote config_ values after id change if automatic update is enabled
        if (remoteConfigModule != null) {
            remoteConfigModule.clearAndDownloadAfterIdChange()
        } else {
            L.w("[ModuleDeviceId] changeDeviceIdWithoutMerge, the remote config module is gone, not clearing remote config")
        }

        if (sessionsModule != null && sessionsModule.sessionEndsWithTheForeground()) {
            //end the session the app leaving the foreground would end, so that it ends under the device ID it ran for
            sessionsModule.endSessionInternal() // this will check consent
        }

        if (configurationModule != null) {
            configurationModule.stopLogGatheringForDeviceIdChange()
        } else {
            L.w("[ModuleDeviceId] changeDeviceIdWithoutMerge, the configuration module is gone, not stopping log gathering")
        }

        //remove all consent
        if (consentModule != null) {
            consentModule.removeConsentAllInternal(ModuleConsent.ConsentChangeSource.DeviceIDChangedNotMerged)
        } else {
            L.w("[ModuleDeviceId] changeDeviceIdWithoutMerge, the consent module is gone, not removing consent")
        }

        applyTimestampOffset(timestampOffsetMs)

        if (deviceId == ly.count.kmp.sdk.DeviceId.temporaryCountlyDeviceId) {
            // entering temp ID mode
            deviceIdInstance.enterTempIDMode()
        } else {
            // setting a custom device ID
            deviceIdInstance.changeToCustomId(deviceId)
        }
        publishDeviceIdState()

        _cly.notifyDeviceIdChange(true)
    }

    /** Makes [timestampOffsetMs] the instance's timestamp offset; null leaves the offset as it is, and so does a negative value. */
    private fun applyTimestampOffset(timestampOffsetMs: Long?) {
        if (timestampOffsetMs != null) {
            _cly.reportedTime.takeOffset(timestampOffsetMs, L, "[ModuleDeviceId]")
        }
    }

    /** Changes the device ID to [deviceId] and has the server merge the user's data under the current ID into it. */
    internal fun changeDeviceIdWithMergeInternal(deviceId: String) {
        if (deviceId.isEmpty()) {
            L.w("[ModuleDeviceId] changeDeviceIdWithMergeInternal, provided device ID can't be empty string")
            healthTracker.recordLogCode("w601")
            return
        }

        if (deviceIdInstance.getCurrentId() == deviceId) {
            //if we are attempting to change the device ID to the same ID, do nothing
            L.w("[ModuleDeviceId] changeDeviceIdWithMergeInternal, We are attempting to change the device ID to the same ID, request will be ignored")
            return
        }

        if (isTemporaryIdEnabled() || requestQueueProvider.queueContainsTemporaryIdItems()) {
            //if we are in temporary ID mode or
            //at some moment have enabled temporary mode

            if (deviceId == ly.count.kmp.sdk.DeviceId.temporaryCountlyDeviceId) {
                //if we want to enter temporary ID mode
                //just exit, nothing to do

                L.w("[ModuleDeviceId, changeDeviceId] About to enter temporary ID mode when already in it")
                return
            }

            // if a developer supplied ID is provided
            //we just exit this mode and set the id to the provided one
            exitTemporaryIdMode(deviceId)
        } else {
            //we are not in temporary mode, nothing special happens
            // we are either making a simple ID change or entering temporary mode
            // in both cases we act the same as the temporary ID requests will be updated with the final ID later

            //update remote config_ values after id change if automatic update is enabled
            val remoteConfigModule = _cly.moduleRemoteConfig
            if (remoteConfigModule != null) {
                remoteConfigModule.clearAndDownloadAfterIdChange()
            } else {
                L.w("[ModuleDeviceId] changeDeviceIdWithMerge, the remote config module is gone, not clearing remote config")
            }
            //before the merge request is queued: a gathered log batch queued after it then goes out under the new ID
            L.onDeviceIdMerge(deviceIdInstance.getCurrentId(), deviceId)
            requestQueueProvider.changeDeviceId(deviceId, deviceIdInstance.getCurrentId())
            deviceIdInstance.changeToCustomId(deviceId)
            publishDeviceIdState()
            _cly.notifyDeviceIdChange(false)
        }
    }

    private fun setIDInternal(newDeviceID: String?) {
        if (newDeviceID.isNullOrEmpty()) {
            L.w("[ModuleDeviceId] setID, Empty id passed to setID method")
            healthTracker.recordLogCode("w601")
            return
        }

        if (deviceIdInstance.getCurrentId() == newDeviceID) {
            L.w("[ModuleDeviceId] setID, Same id passed to setID method, ignoring")
            return
        }

        if (deviceIdInstance.getType() == DeviceIdType.DEVELOPER_SUPPLIED) {
            // an ID was provided by the host app previously
            // we can assume that a device ID change with merge was executed previously
            // now we change it without merging
            changeDeviceIdWithoutMergeInternal(newDeviceID)
        } else {
            // SDK generated ID
            // we change device ID with merge so that data is combined
            changeDeviceIdWithMergeInternal(newDeviceID)
        }
    }

    override fun initFinished(config: CountlyConfig) {
        if (exitTempIdAfterInit) {
            L.i("[ModuleDeviceId, initFinished] Exiting temp ID at the end of init")
            exitTemporaryIdMode(config.deviceID!!)
        } else if (cleanupTempIdAfterInit) {
            L.i("[ModuleDeviceId, initFinished] Cleaning up potentially left temp ID requests in queue")
            val storedDevId = getDeviceId()
            if (storedDevId.isNotEmpty()) {
                replaceTempIDWithRealIDinRQ(storedDevId)
            } else {
                L.w("[ModuleDeviceId, initFinished] Can't cleanup RQ, device ID is either null or empty [$storedDevId]")
            }
        }
    }

    override fun halt() {
    }

    internal fun getDeviceId(): String = deviceIdInstance.getCurrentId()

    internal fun isTemporaryIdEnabled(): Boolean = deviceIdInstance.isTemporaryIdModeEnabled()

    /** The device ID of an SDK instance and its type. */
    public inner class DeviceId internal constructor() {
        /** The current device ID and its type, updated on every change. */
        public val state: StateFlow<DeviceIdState> = deviceIdState.asStateFlow()

        /**
         * Changes the device ID without merging the user's data on the server: the new ID starts as a new user. The
         * events recorded so far are sent under the current ID, and the consent of every feature is removed.
         */
        public fun changeWithoutMerge(deviceId: String?) {
            requestChangeWithoutMerge(deviceId, null)
        }

        /**
         * Changes the device ID without merging the user's data on the server, as [changeWithoutMerge] with the ID
         * alone does, and makes [timestampOffsetMs] the instance's timestamp offset from the next ID on: what is sent
         * under the current ID keeps the current offset. A call that changes no ID changes no offset.
         *
         * The next ID starts apart from the current one: the views that are open end under the current ID, the
         * timed events that are running are cancelled, and the events of the next ID name no event or view from
         * before the change. Leaving temporary ID mode is no such start, as the requests held in that mode get the
         * ID.
         *
         * @param timestampOffsetMs milliseconds, zero or more, see [CountlyConfig.setTimestampOffset]. With a negative
         * value the ID changes and the offset stays as it is
         */
        public fun changeWithoutMerge(deviceId: String?, timestampOffsetMs: Long) {
            requestChangeWithoutMerge(deviceId, timestampOffsetMs)
        }

        /** The change without merge an app asks for; [timestampOffsetMs] is the offset of the next ID, or null to keep the current one. */
        private fun requestChangeWithoutMerge(deviceId: String?, timestampOffsetMs: Long?) {
            synchronized(_cly.lock) {
                L.d("[DeviceId] Calling 'changeDeviceIdWithoutMerge'")
                if (!isLiveHandle("[DeviceId] changeWithoutMerge")) {
                    return
                }

                if (deviceId == null) {
                    L.w("[DeviceId] changeDeviceIdWithoutMerge, provided device ID value was 'null'. Request will be ignored")
                    healthTracker.recordLogCode("w601")
                    return
                }

                changeDeviceIdWithoutMergeInternal(deviceId, timestampOffsetMs)
            }
        }

        /** Changes the device ID and has the server merge the user's data under the current ID into the new one. */
        public fun changeWithMerge(deviceId: String?) {
            synchronized(_cly.lock) {
                L.d("[DeviceId] Calling 'changeDeviceIdWithMerge'")
                if (!isLiveHandle("[DeviceId] changeWithMerge")) {
                    return
                }

                if (deviceId == null) {
                    L.w("[DeviceId] changeDeviceIdWithMerge, provided device ID value was 'null'. Request will be ignored")
                    healthTracker.recordLogCode("w601")
                    return
                }

                changeDeviceIdWithMergeInternal(deviceId)
            }
        }

        /** The current device ID. */
        public fun getID(): String =
            synchronized(_cly.lock) {
                L.d("[DeviceId] Calling 'getDeviceID'")
                getDeviceId()
            }

        /**
         * Changes the device ID: an ID the SDK generated is merged into [newDeviceID] on the server, an ID the
         * developer supplied is changed without merging.
         */
        public fun setID(newDeviceID: String?) {
            synchronized(_cly.lock) {
                L.d("[DeviceId] Calling 'setID'")
                if (!isLiveHandle("[DeviceId] setID")) {
                    return
                }

                setIDInternal(newDeviceID)
            }
        }

        /** The type of the current device ID. */
        public fun getType(): DeviceIdType =
            synchronized(_cly.lock) {
                L.d("[DeviceId] Calling 'getDeviceIDType'")
                deviceIdInstance.getType()
            }

        /** Enters temporary ID mode: requests are held until a device ID is set, then sent with it. */
        public fun enableTemporaryIdMode() {
            synchronized(_cly.lock) {
                L.i("[DeviceId] Calling 'enableTemporaryIdMode'")
                if (!isLiveHandle("[DeviceId] enableTemporaryIdMode")) {
                    return
                }

                changeDeviceIdWithoutMergeInternal(ly.count.kmp.sdk.DeviceId.temporaryCountlyDeviceId)
            }
        }
    }
}

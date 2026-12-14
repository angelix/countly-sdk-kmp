// Recording views: the views the app starts and stops by name or by ID, the auto-stopped views that end when the next
// one starts, pausing and resuming, the segmentation of each view and of all views, the views that end as the app goes
// to the background and start again when it comes back, the automatic views of the screens a platform names, and the
// orientation the app is shown in. It gives the IDs of the current and previous views that events carry.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.synchronized

/** The views module of an SDK instance; the app reaches it through [Views]. */
public class ModuleViews internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    private var currentViewID: String? = null
    private var previousViewID: String? = null

    internal var previousViewName: String = ""
    internal var currentViewName: String = ""
    private var firstView = true

    /** Whether the developer enabled automatic view tracking where the platform names its screens. */
    internal var autoViewTracker: Boolean = false
    internal var restartManualViews: Boolean = true
    private var automaticTrackingShouldUseShortName = false

    //track orientation changes
    internal var trackOrientationChanges: Boolean

    internal var currentOrientation: Int = -1

    /** The test hook that stands for the orientation the platform reports, see [CountlyConfig.orientationOverride]. */
    private val orientationOverride: Int? = config.orientationOverride

    private var autoTrackingActivityExceptions: Array<String>? = null //excluded screens from automatic view tracking, by name

    private var automaticViewScreen: AppScreen? = null //the screen the last automatic view was started for
    private var screensAreNamed = false //whether the platform was asked to name the screens for the tracking that is on

    internal val automaticViewSegmentation: MutableMap<String, Any?> = LinkedHashMap() //automatic view segmentation

    //maps view IDs to their view data, in the order the views started
    internal val viewDataMap: MutableMap<String, ViewData> = LinkedHashMap()

    //Maps every view ID that was handed out to the host to the ID its view is open under now. A view closed on
    //background and reopened on foreground gets a fresh ID, so without this the ID the host saved stops resolving.
    internal val restartedViewIDs: MutableMap<String, String> = LinkedHashMap()

    internal var safeViewIDGenerator: SafeIDGenerator = config.safeViewIDGenerator!!

    private val reservedSegmentationKeysViews = arrayOf<String?>("name", "visit", "start", "segment")

    /** A view that started and has not ended. */
    internal class ViewData(
        val viewID: String,
        val viewName: String,
        // on UtilsTime.monotonicTimeSeconds(); if this is 0 then the view is not started yet or was paused
        var viewStartTimeSeconds: Long,
        //views started with "startAutoStoppedView" would have this as "true". If set to "true" views should be automatically closed when another one is started.
        val isAutoStoppedView: Boolean,
    ) {
        var viewSegmentation: MutableMap<String, Any?>? = null // segmentation that can be updated while a view is on
        var willStartAgain: Boolean = false // if this is true, the view will be started again when the app comes back to the foreground
    }

    //interface for SDK users
    internal val viewsInterface: Views

    /**
     * Checks the Countly config Object. Turns on/off the flags for view tracking accordingly.
     * And initiates the Views interface for the developer to interact with the SDK/ModuleViews.
     */
    init {
        L.v("[ModuleViews] Initializing")

        if (config.enableAutomaticViewTracking) {
            if (platformNamesScreens) {
                L.d("[ModuleViews] Enabling automatic view tracking")
                autoViewTracker = true
            } else {
                L.w("[ModuleViews] Automatic view tracking is not supported on this platform, views are recorded only through the app's calls")
            }
        }

        if (config.autoTrackingUseShortName) {
            L.d("[ModuleViews] Enabling automatic view tracking short names")
            automaticTrackingShouldUseShortName = true
        }

        //the events of every module carry the IDs of this module's views
        config.viewIdProvider = object : ViewIdProvider {
            override fun getCurrentViewId(): String = currentViewID ?: ""

            override fun getPreviousViewId(): String = previousViewID ?: ""
        }

        setGlobalViewSegmentationInternal(config.globalViewSegmentation)
        autoTrackingActivityExceptions = config.automaticViewTrackingExceptions
        trackOrientationChanges = config.trackOrientationChange
        restartManualViews = !config.disableViewRestartForManualRecording

        viewsInterface = Views()
    }

    /**
     * Checks the provided Segmentation by the user. Sanitizes it
     * and transfers the data into an internal Segmentation Object.
     */
    internal fun setGlobalViewSegmentationInternal(segmentation: Map<String, Any?>?) {
        L.d("[ModuleViews] Calling setGlobalViewSegmentationInternal with[${segmentation?.size ?: "null"}] entries")

        automaticViewSegmentation.clear()

        applyLimitsToViewSegmentation(segmentation, "setGlobalViewSegmentationInternal", automaticViewSegmentation)
    }

    internal fun updateGlobalViewSegmentationInternal(segmentation: Map<String, Any?>) {
        applyLimitsToViewSegmentation(segmentation, "updateGlobalViewSegmentationInternal", automaticViewSegmentation)
    }

    /**
     * Whether views of the screens the platform names are recorded: the platform names them, and the developer or the
     * server enabled automatic view tracking.
     */
    private fun automaticViewTrackingEnabled(): Boolean = platformNamesScreens && configProvider.getAutomaticViewTrackingEnabled()

    /** Whether the views stopped as the app goes to the background start again when it comes back. */
    internal fun restartsViewsInTheForeground(): Boolean = automaticViewTrackingEnabled() || restartManualViews

    /**
     * Checks if the screen is in the screen exception list
     *
     * @return boolean - true if in the list, false else
     */
    private fun isScreenInExceptionList(screen: AppScreen?): Boolean {
        val exceptions = autoTrackingActivityExceptions ?: return false
        return screen != null && exceptions.any { screen.isExcludedBy(it) }
    }

    /**
     * This should be called in case a new session starts so that we could identify the new "first view"
     */
    internal fun resetFirstView() {
        firstView = true
    }

    private fun createViewEventSegmentation(vd: ViewData, firstView: Boolean, visit: Boolean, customViewSegmentation: Map<String, Any?>): MutableMap<String, Any?> {
        val viewSegmentation = LinkedHashMap(customViewSegmentation)

        val truncatedViewName = UtilsInternalLimits.truncateKeyLength(vd.viewName, _cly.sdkInternalLimits.maxKeyLength!!, L, "[ModuleViews] CreateViewEventSegmentation")
        viewSegmentation["name"] = truncatedViewName
        if (visit) {
            viewSegmentation["visit"] = "1"
        }
        if (firstView) {
            viewSegmentation["start"] = "1"
        }
        viewSegmentation["segment"] = PLATFORM_NAME

        return viewSegmentation
    }

    /**
     * Resolves a view ID the host is holding into the ID its view is open under now.
     *
     * @param viewID view ID as it was handed out to the host
     * @return the ID the view is currently tracked with, or the provided one if it was never restarted
     */
    internal fun currentIDFor(viewID: String): String {
        val currentViewID = restartedViewIDs[viewID] ?: return viewID

        L.d("[ModuleViews] currentIDFor, view ID:[$viewID] was restarted, resolving to:[$currentViewID]")
        return currentViewID
    }

    /**
     * Records that a view which was open under one ID is now open under another one, so that every ID the host
     * was ever given for that view keeps resolving.
     *
     * @param oldViewID ID the view was open under before it was restarted
     * @param newViewID ID the view is open under now
     */
    private fun rememberRestartedView(oldViewID: String, newViewID: String) {
        for (entry in restartedViewIDs.entries) {
            if (oldViewID == entry.value) {
                entry.setValue(newViewID)
            }
        }

        restartedViewIDs[oldViewID] = newViewID
    }

    /**
     * Drops every ID that resolves to the provided view ID, and the entry for the view ID itself. Called when a
     * view is finally stopped and none of its IDs should resolve any more.
     *
     * @param viewID ID the view was open under when it was stopped
     */
    private fun forgetRestartedView(viewID: String) {
        restartedViewIDs.entries.removeAll { viewID == it.key || viewID == it.value }
    }

    private fun autoCloseRequiredViews(closeAllViews: Boolean, customViewSegmentation: Map<String, Any?>?) {
        L.d("[ModuleViews] autoCloseRequiredViews")
        val viewsToRemove = viewDataMap.values.filter { closeAllViews || (!it.willStartAgain && it.isAutoStoppedView) }

        if (viewsToRemove.isNotEmpty()) {
            L.d("[ModuleViews] autoCloseRequiredViews, about to close [${viewsToRemove.size}] views")
        }

        for (vd in viewsToRemove) {
            if (!vd.willStartAgain) {
                stopViewWithIDInternal(vd.viewID, customViewSegmentation)
            } else if (closeAllViews) {
                //if we are closing all views, we should remove the view from the cache
                viewDataMap.remove(vd.viewID)
                forgetRestartedView(vd.viewID)
            }
        }
    }

    /**
     * Record a view manually, without automatic tracking
     * or tracks a view that is not automatically tracked
     * like a fragment, Message box or a transparent Activity
     * with segmentation if provided. (This is the internal function)
     *
     * @param viewName name of the view
     * @param customViewSegmentation segmentation that will be added to the view, set 'null' if none should be added
     * @return the ID of the started view, or null when no view started
     */
    internal fun startViewInternal(viewName: String?, customViewSegmentation: Map<String, Any?>?, viewShouldBeAutomaticallyStopped: Boolean): String? {
        if (!_cly.isInitialized()) {
            L.e("Countly.sharedInstance().init must be called before startViewInternal")
            return null
        }

        if (!configProvider.getViewTrackingEnabled()) {
            L.d("[ModuleViews] startViewInternal, View tracking is disabled, ignoring call, view will not be started view name:[$viewName]")
            return null
        }

        if (viewName.isNullOrEmpty()) {
            L.w("[ModuleViews] startViewInternal, Trying to record view with null or empty view name, ignoring request")
            healthTracker.recordLogCode("w710", "views")
            return null
        }

        if (L.logEnabled()) {
            L.d("[ModuleViews] Recording view with name: [$viewName], previous view ID:[$currentViewID] custom view segment count:[${customViewSegmentation?.size ?: 0}], first:[$firstView], autoStop:[$viewShouldBeAutomaticallyStopped]")
        }

        //stop views that should be automatically stopped
        //no segmentation should be used in this case
        autoCloseRequiredViews(false, null)

        val currentViewData = ViewData(safeViewIDGenerator.GenerateValue(), viewName, UtilsTime.monotonicTimeSeconds(), viewShouldBeAutomaticallyStopped)

        viewDataMap[currentViewData.viewID] = currentViewData
        previousViewID = currentViewID
        previousViewName = currentViewName
        currentViewID = currentViewData.viewID
        currentViewName = viewName

        val accumulatedEventSegm = LinkedHashMap(automaticViewSegmentation)

        applyLimitsToViewSegmentation(customViewSegmentation, "startViewInternal", accumulatedEventSegm)

        //Read once into a local: teardown nulls moduleSessions, and this runs on the main thread via
        //onActivityStarted. A missing sessions module means there is no session, which is the same answer
        //sessionIsRunning() would give.
        val sessionsModule = _cly.moduleSessions
        val firstViewInSession = firstView && sessionsModule != null && sessionsModule.sessionIsRunning()

        val viewSegmentation = createViewEventSegmentation(currentViewData, firstViewInSession, true, accumulatedEventSegm)

        if (firstViewInSession) {
            L.d("[ModuleViews] Recording view as the first one in the session. [$viewName]")
            firstView = false
        }

        eventProvider.recordEventInternal(InternalEvents.viewEventKey, viewSegmentation, 1, 0.0, 0.0, null, currentViewData.viewID)

        return currentViewData.viewID
    }

    private fun stopViewWithNameInternal(viewName: String?, customViewSegmentation: Map<String, Any?>?) {
        if (viewName.isNullOrEmpty()) {
            L.w("[ModuleViews] stopViewWithNameInternal, Trying to record view with null or empty view name, ignoring request")
            healthTracker.recordLogCode("w700", "views")
            return
        }

        //the last view started with the name
        val viewID = viewDataMap.values.lastOrNull { it.viewName == viewName }?.viewID

        if (viewID == null) {
            L.w("[ModuleViews] stopViewWithNameInternal, No view entry found with the provided name :[$viewName]")
            healthTracker.recordLogCode("w730", "views")
            return
        }

        stopViewWithIDInternal(viewID, customViewSegmentation)
    }

    /**
     * Ends the view the app holds [providedViewID] for. [byTheBackground] is set when the app going to the background
     * ends it to start it again in the foreground; any other stop of such a view only forgets it, its end is recorded.
     */
    private fun stopViewWithIDInternal(providedViewID: String?, customViewSegmentation: Map<String, Any?>?, byTheBackground: Boolean = false) {
        if (providedViewID.isNullOrEmpty()) {
            L.w("[ModuleViews] stopViewWithIDInternal, Trying to record view with null or empty view ID, ignoring request")
            healthTracker.recordLogCode("w700", "views")
            return
        }

        val viewID = currentIDFor(providedViewID)

        val vd = viewDataMap[viewID]
        if (vd == null) {
            L.w("[ModuleViews] stopViewWithIDInternal, there is no view with the provided view id to close")
            healthTracker.recordLogCode("w730", "views")
            return
        }

        if (vd.willStartAgain && !byTheBackground) {
            L.d("[ModuleViews] stopViewWithIDInternal, view [${vd.viewName}], id:[${vd.viewID}] already ended with the background, it will not start again")
            viewDataMap.remove(vd.viewID)
            forgetRestartedView(vd.viewID)
            return
        }

        //a line can be gathered for the server, so it names the time as the instance reports it
        L.d("[ModuleViews] View [${vd.viewName}], id:[${vd.viewID}] is getting closed, reporting duration: [${UtilsTime.monotonicTimeSeconds() - vd.viewStartTimeSeconds}] s, current timestamp: [${_cly.reportedTime.clockMs() / 1000}]")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.views)) {
            L.v("[ModuleViews] stopViewWithIDInternal, no consent given for views, ignoring call")
            return
        }

        if (!configProvider.getViewTrackingEnabled()) {
            //nothing goes out while view tracking is off, but the view ends, so that once it is back on no later stop
            //ends it with the time in between
            L.d("[ModuleViews] stopViewWithIDInternal, View tracking is disabled, the view ends without an event, view name:[${vd.viewName}]")
            if (!vd.willStartAgain) {
                viewDataMap.remove(vd.viewID)
                forgetRestartedView(vd.viewID)
            }
            return
        }

        recordViewEndEvent(vd, customViewSegmentation, "stopViewWithIDInternal")

        if (!vd.willStartAgain) {
            viewDataMap.remove(vd.viewID)
            forgetRestartedView(vd.viewID)
        }
    }

    private fun recordViewEndEvent(vd: ViewData, customViewSegmentation: Map<String, Any?>?, viewRecordingSource: String) {
        var lastElapsedDurationSeconds = 0L
        //we sanity check the time component and print error in case of problem
        if (vd.viewStartTimeSeconds < 0) {
            L.e("[ModuleViews] $viewRecordingSource, view start time value is not normal: [${vd.viewStartTimeSeconds}], ignoring that duration")
        } else if (vd.viewStartTimeSeconds == 0L) {
            L.i("[ModuleViews] $viewRecordingSource, view is either paused or didn't run, ignoring start timestamp")
        } else {
            lastElapsedDurationSeconds = UtilsTime.monotonicTimeSeconds() - vd.viewStartTimeSeconds
        }

        val accumulatedEventSegm = LinkedHashMap(automaticViewSegmentation)
        vd.viewSegmentation?.let { accumulatedEventSegm.putAll(it) }
        applyLimitsToViewSegmentation(customViewSegmentation, "recordViewEndEvent", accumulatedEventSegm)

        UtilsInternalLimits.truncateSegmentationValues(accumulatedEventSegm, _cly.sdkInternalLimits.maxSegmentationValues!!, "[ModuleViews] recordViewEndEvent", L)

        val segments = createViewEventSegmentation(vd, false, false, accumulatedEventSegm)
        eventProvider.recordEventInternal(InternalEvents.viewEventKey, segments, 1, 0.0, lastElapsedDurationSeconds.toDouble(), null, vd.viewID)
    }

    /**
     * The running view the app holds [providedViewID] for, for [call]; null after logging why when the ID is empty,
     * no view runs under it, or the views consent or the behavior settings do not let the call change it.
     */
    private fun viewToChange(providedViewID: String?, call: String, change: String): ViewData? {
        if (providedViewID.isNullOrEmpty()) {
            L.w("[ModuleViews] $call, Trying to record view with null or empty view ID, ignoring request")
            healthTracker.recordLogCode("w700", "views")
            return null
        }

        val viewID = currentIDFor(providedViewID)

        val vd = viewDataMap[viewID]
        if (vd == null) {
            L.w("[ModuleViews] $call, there is no view with the provided view id to $change")
            healthTracker.recordLogCode("w730", "views")
            return null
        }

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.views)) {
            return null
        }

        if (!configProvider.getViewTrackingEnabled()) {
            L.d("[ModuleViews] $call, View tracking is disabled, ignoring call, it will not be ${change}d view name:[${vd.viewName}]")
            return null
        }

        return vd
    }

    private fun pauseViewWithIDInternal(providedViewID: String?) {
        val vd = viewToChange(providedViewID, "pauseViewWithIDInternal", "pause") ?: return

        L.d("[ModuleViews] pauseViewWithIDInternal, pausing view for ID:[${vd.viewID}], name:[${vd.viewName}]")

        if (vd.willStartAgain) {
            //the background already ended the view, so its end is recorded; it starts again with the foreground
            L.d("[ModuleViews] pauseViewWithIDInternal, the view already ended with the background. ID:[${vd.viewID}], name:[${vd.viewName}]")
            return
        }

        if (vd.viewStartTimeSeconds == 0L) {
            L.w("[ModuleViews] pauseViewWithIDInternal, pausing a view that is already paused. ID:[${vd.viewID}], name:[${vd.viewName}]")
            healthTracker.recordLogCode("w731", "views")
            return
        }

        recordViewEndEvent(vd, null, "pauseViewWithIDInternal")

        vd.viewStartTimeSeconds = 0
    }

    private fun resumeViewWithIDInternal(providedViewID: String?) {
        val vd = viewToChange(providedViewID, "resumeViewWithIDInternal", "resume") ?: return

        L.d("[ModuleViews] resumeViewWithIDInternal, resuming view for ID:[${vd.viewID}], name:[${vd.viewName}]")

        if (vd.viewStartTimeSeconds > 0) {
            L.w("[ModuleViews] resumeViewWithIDInternal, resuming a view that is already running. ID:[${vd.viewID}], name:[${vd.viewName}]")
            healthTracker.recordLogCode("w731", "views")
            return
        }

        vd.viewStartTimeSeconds = UtilsTime.monotonicTimeSeconds()
    }

    private fun addSegmentationToViewWithIDInternal(providedViewID: String?, viewSegmentation: Map<String, Any?>?) {
        if (providedViewID.isNullOrEmpty() || viewSegmentation.isNullOrEmpty()) {
            L.w("[Views] addSegmentationToViewWithID, null or empty parameters provided")
            healthTracker.recordLogCode("w700", "views")
            return
        }

        val viewID = currentIDFor(providedViewID)

        val vd = viewDataMap[viewID]
        if (vd == null) {
            L.w("[ModuleViews] addSegmentationToViewWithID, there is no view with the provided view id")
            healthTracker.recordLogCode("w730", "views")
            return
        }

        val segmentation = vd.viewSegmentation ?: LinkedHashMap<String, Any?>().also { vd.viewSegmentation = it }

        applyLimitsToViewSegmentation(viewSegmentation, "addSegmentationToViewWithIDInternal", segmentation)
    }

    /**
     * Adds [viewSegmentation] to [source] without its reserved keys, within the internal limits; the caller's map is
     * not changed.
     */
    private fun applyLimitsToViewSegmentation(viewSegmentation: Map<String, Any?>?, function: String, source: MutableMap<String, Any?>) {
        val segmentation = LinkedHashMap(viewSegmentation ?: emptyMap())

        UtilsInternalLimits.removeReservedKeysFromSegmentation(segmentation, reservedSegmentationKeysViews, "[ModuleViews] $function, ", L)
        UtilsInternalLimits.applySdkInternalLimitsToSegmentation(segmentation, _cly.sdkInternalLimits, L, "[ModuleViews] $function")
        source.putAll(segmentation)
        UtilsInternalLimits.truncateSegmentationValues(source, _cly.sdkInternalLimits.maxSegmentationValues!!, "[ModuleViews] $function", L)
    }

    private fun addSegmentationToViewWithNameInternal(viewName: String?, viewSegmentation: Map<String, Any?>?) {
        //the last view started with the name
        val viewID = viewDataMap.values.lastOrNull { viewName != null && it.viewName == viewName }?.viewID

        if (viewID == null) {
            L.w("[ModuleViews] addSegmentationToViewWithName, No view entry found with the provided name :[$viewName]")
            healthTracker.recordLogCode("w730", "views")
            return
        }

        L.i("[ModuleViews] Will add segmentation for view: [$viewName] with ID:[$viewID]")

        addSegmentationToViewWithIDInternal(viewID, viewSegmentation)
    }

    internal fun stopAllViewsInternal(viewSegmentation: Map<String, Any?>?) {
        L.d("[ModuleViews] stopAllViewsInternal")

        autoCloseRequiredViews(true, viewSegmentation)
    }

    /**
     * Ends every view and forgets the current and the previous view, so that no event recorded after this names a
     * view from before it.
     */
    internal fun endViewsAndForgetThem() {
        stopAllViewsInternal(null)
        currentViewID = null
        previousViewID = null
        currentViewName = ""
        previousViewName = ""
    }

    /**
     * Records [newOrientation] as the app's orientation, when it differs from the one recorded last or when
     * [forceSend], and the users consent is given.
     */
    internal fun updateOrientation(newOrientation: Int, forceSend: Boolean = false) {
        L.d("[ModuleViews] updateOrientation,  forceSend: [$forceSend]")
        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.users)) {
            L.d("[ModuleViews] updateOrientation, no consent given for users, skipping orientation tracking")
            return
        }

        if (!forceSend && currentOrientation == newOrientation) {
            L.d("[ModuleViews] updateOrientation, orientation did not change, skipping")
            return
        }

        L.i("[ModuleViews] updateOrientation, new orientation:[$newOrientation], current orientation:[$currentOrientation], landscape:[$ORIENTATION_LANDSCAPE], portrait:[$ORIENTATION_PORTRAIT]")

        currentOrientation = newOrientation

        val segm = LinkedHashMap<String, Any?>()

        if (currentOrientation == ORIENTATION_PORTRAIT) {
            segm["mode"] = "portrait"
        } else {
            segm["mode"] = "landscape"
        }

        eventProvider.recordEventInternal(InternalEvents.orientationEventKey, segm, 1, 0.0, 0.0, null, null)
    }

    /** The orientation the app is shown in now, as the platform reports it; null when it reports none. */
    internal fun appOrientation(): Int? = orientationOverride ?: _cly.context?.let { currentOrientation(it) }

    internal fun stopRunningViewsAndSend() {
        L.d("[ModuleViews] stopRunningViewsAndSend, going to the background and stopping views")
        for (vd in viewDataMap.values.toList()) {
            vd.willStartAgain = true
            stopViewWithIDInternal(vd.viewID, null, byTheBackground = true)
        }
    }

    /**
     * Whether views were stopped because the app went to the background and wait for the foreground to start again
     *
     * @return true when at least one view waits to start again
     */
    internal fun hasViewsWaitingToStartAgain(): Boolean = viewDataMap.values.any { it.willStartAgain }

    internal fun startStoppedViews() {
        L.d("[ModuleViews] startStoppedViews, app is coming back to the foreground, starting views that were stopped")

        //auto-stopped views come back last: a regular view started after one would close it at once
        val stoppedViews = viewDataMap.values.filter { it.willStartAgain }
        for (vd in stoppedViews) {
            viewDataMap.remove(vd.viewID)
        }
        val (autoStoppedViews, regularViews) = stoppedViews.partition { it.isAutoStoppedView }

        for (vd in regularViews + autoStoppedViews) {
            restartStoppedView(vd)
        }
    }

    /**
     * Starts a view that was stopped on background again, and keeps every ID the host was given for it resolving
     * to the ID it is open under now.
     *
     * @param vd the view that was stopped on background
     */
    private fun restartStoppedView(vd: ViewData) {
        val restartedViewID = startViewInternal(vd.viewName, vd.viewSegmentation, vd.isAutoStoppedView)

        if (restartedViewID == null) {
            //the view could not be reopened, so no ID the host holds for it points anywhere any more
            forgetRestartedView(vd.viewID)
        } else {
            rememberRestartedView(vd.viewID, restartedViewID)
            //the segmentation added to the view stays with it, for its end and its next restart
            viewDataMap[restartedViewID]?.viewSegmentation = vd.viewSegmentation
        }
    }

    override fun onConfigurationChanged(orientation: Int) {
        if (trackOrientationChanges) {
            updateOrientation(orientation)
        }
    }

    override fun consentWillChange(consentThatWillChange: List<String>, isConsentGiven: Boolean) {
        if (Countly.CountlyFeatureNames.views in consentThatWillChange && !isConsentGiven) {
            stopAllViewsInternal(null)
        }
    }

    override fun onActivityStopped(updatedActivityCount: Int) {
        if (automaticViewTrackingEnabled()) {
            //main purpose of this is handling transitions when the app is getting closed/minimised
            //for cases when going from one view to another we would report the duration there
            if (updatedActivityCount <= 0) {
                //try to close the last open view with the current view ID
                stopViewWithIDInternal(currentViewID, null)
            }
        }

        if (updatedActivityCount <= 0 && restartsViewsInTheForeground()) {
            //if we go to the background, stop all running views
            stopRunningViewsAndSend()
        }
    }

    override fun onActivityStarted(screen: AppScreen?, updatedActivityCount: Int) {
        //stopped views come back first: a regular view restarted after the screen's view would close it at once
        if (updatedActivityCount == 1 && restartsViewsInTheForeground()) {
            startStoppedViews()
        }

        //automatic view tracking, resolved through the SBS precedence chain (server can override the local setting)
        //where the app starts before its screens, a start without a screen is no screen: the view starts as it appears
        if (automaticViewTrackingEnabled() && (screen != null || !appStartsBeforeItsScreens)) {
            startAutomaticView(screenInView(screen), "[onStart]")
        }

        //orientation tracking
        if (trackOrientationChanges) {
            screen?.orientation?.let { updateOrientation(it) }
        }
    }

    /**
     * The screen whose view starts as the app starts with [screen] in front. Where the app starts before its screens,
     * the start carries the screen that appeared last: one that is excluded is shown with or over the screen of the
     * last automatic view, which is then the one in view.
     */
    private fun screenInView(screen: AppScreen?): AppScreen? {
        val lastScreen = automaticViewScreen
        return if (appStartsBeforeItsScreens && lastScreen != null && isScreenInExceptionList(screen)) lastScreen else screen
    }

    /**
     * Starts the automatic view of a screen that resumes while the last automatic view belongs to another one.
     * A screen that was not stopped, as below a translucent activity or on a quick return, resumes without
     * starting again.
     *
     * @param screen the screen that resumed
     */
    override fun callbackOnActivityResumed(screen: AppScreen) {
        val lastScreen = automaticViewScreen
        if (automaticViewTrackingEnabled() && (lastScreen == null || !lastScreen.sameScreenAs(screen))) {
            startAutomaticView(screen, "[onResume]")
        }
    }

    /**
     * Starts the automatic view of a screen that came into view, unless the screen is excluded from automatic
     * view tracking
     *
     * @param screen the screen that came into view
     * @param source the lifecycle callback it came into view with, for the log
     */
    private fun startAutomaticView(screen: AppScreen?, source: String) {
        if (isScreenInExceptionList(screen)) {
            L.d("[ModuleViews] $source Ignoring activity because it's in the exception list")
            return
        }

        val usedScreenName = when {
            screen == null -> "NULL ACTIVITY"
            automaticTrackingShouldUseShortName -> screen.shortName
            else -> screen.name
        }

        automaticViewScreen = screen
        healthTracker.recordUsage("views", "start:a")
        startViewInternal(usedScreenName, automaticViewSegmentation, true)
    }

    override fun initFinished(config: CountlyConfig) {
        nameScreensWhenTracked()
    }

    override fun onSdkConfigurationChanged(config: CountlyConfig) {
        nameScreensWhenTracked()
    }

    /**
     * Has the platform name the app's screens as automatic view tracking turns on, which the server may do later,
     * and tells it as the tracking turns off. Settings that leave it on ask for nothing: the platform takes each
     * asking for one more instance.
     */
    private fun nameScreensWhenTracked() {
        val tracked = automaticViewTrackingEnabled()
        if (tracked && !screensAreNamed) {
            startNamingScreens()
        } else if (!tracked && screensAreNamed) {
            stopNamingScreens()
        }
        screensAreNamed = tracked
    }

    override fun halt() {
        automaticViewSegmentation.clear()
        autoTrackingActivityExceptions = null
        automaticViewScreen = null
        if (screensAreNamed) {
            stopNamingScreens()
            screensAreNamed = false
        }
    }

    /** Records the app's views: views started and stopped by name or ID, paused and resumed, and their segmentation. */
    public inner class Views internal constructor() {
        /**
         * Record a view manually, without automatic tracking
         * or tracks a view that is not automatically tracked
         * like a fragment, Message box or a transparent Activity
         *
         * @param viewName name of the view
         * @return the view ID, or null when no view started
         */
        public fun startAutoStoppedView(viewName: String?): String? = synchronized(_cly.lock) {
            // call the general function that has two parameters
            startAutoStoppedView(viewName, null)
        }

        /**
         * Record a view manually, without automatic tracking
         * or tracks a view that is not automatically tracked
         * like a fragment, Message box or a transparent Activity
         * with segmentation. (This is the main function that is used)
         *
         * @param viewName name of the view
         * @param viewSegmentation segmentation that will be added to the view, set 'null' if none should be added
         * @return the view ID, or null when no view started
         */
        public fun startAutoStoppedView(viewName: String?, viewSegmentation: Map<String, Any?>?): String? = synchronized(_cly.lock) {
            L.i("[Views] Calling startAutoStoppedView [$viewName]")
            if (!isLiveHandle("[Views] startAutoStoppedView")) {
                return@synchronized null
            }
            healthTracker.recordUsage("views", "startAuto")

            if (autoViewTracker) {
                L.w("[Views] startAutoStoppedView, manual view call will be ignored since automatic tracking is enabled.")
                healthTracker.recordLogCode("w740", "views")
                return@synchronized null
            }

            startViewInternal(viewName, viewSegmentation, true)
        }

        /**
         * Updates the segmentation of a view
         *
         * @param viewID View ID of the view
         * @param viewSegmentation New segmentation to update the segmentation of a view in memory
         */
        public fun addSegmentationToViewWithID(viewID: String?, viewSegmentation: Map<String, Any?>?) {
            synchronized(_cly.lock) {
                L.i("[Views] Calling addSegmentationToViewWithID for view ID: [$viewID]")
                if (!isLiveHandle("[Views] addSegmentationToViewWithID")) {
                    return
                }

                if (autoViewTracker) {
                    L.w("[Views] addSegmentationToViewWithID, manual view call will be ignored since automatic tracking is enabled.")
                    healthTracker.recordLogCode("w740", "views")
                    return
                }

                addSegmentationToViewWithIDInternal(viewID, viewSegmentation)
            }
        }

        /**
         * Updates the segmentation of a view
         *
         * @param viewName Name of the view
         * @param viewSegmentation New segmentation to update the segmentation of a view in memory
         */
        public fun addSegmentationToViewWithName(viewName: String?, viewSegmentation: Map<String, Any?>?) {
            synchronized(_cly.lock) {
                L.i("[Views] Calling addSegmentationToViewWithName for Name: [$viewName]")
                if (!isLiveHandle("[Views] addSegmentationToViewWithName")) {
                    return
                }

                if (autoViewTracker) {
                    L.w("[Views] addSegmentationToViewWithName, manual view call will be ignored since automatic tracking is enabled.")
                    healthTracker.recordLogCode("w740", "views")
                    return
                }

                addSegmentationToViewWithNameInternal(viewName, viewSegmentation)
            }
        }

        /**
         * Starts a view which would not close automatically (For multi view tracking)
         *
         * @param viewName name of the view
         * @return the view ID, or null when no view started
         */
        public fun startView(viewName: String?): String? = synchronized(_cly.lock) {
            L.i("[Views] Calling startView vn[$viewName]")
            if (!isLiveHandle("[Views] startView")) {
                return@synchronized null
            }
            healthTracker.recordUsage("views", "start")

            if (autoViewTracker) {
                L.w("[Views] startView, manual view call will be ignored since automatic tracking is enabled.")
                healthTracker.recordLogCode("w740", "views")
                return@synchronized null
            }

            startViewInternal(viewName, null, false)
        }

        /**
         * Starts a view which would not close automatically (For multi view tracking)
         *
         * @param viewName name of the view
         * @param viewSegmentation segmentation that will be added to the view, set 'null' if none should be added
         * @return the view ID, or null when no view started
         */
        public fun startView(viewName: String?, viewSegmentation: Map<String, Any?>?): String? = synchronized(_cly.lock) {
            L.i("[Views] Calling startView vn[$viewName] sg[${viewSegmentation?.size}]")
            if (!isLiveHandle("[Views] startView")) {
                return@synchronized null
            }
            healthTracker.recordUsage("views", "start")

            if (autoViewTracker) {
                L.w("[Views] startView, manual view call will be ignored since automatic tracking is enabled.")
                healthTracker.recordLogCode("w740", "views")
                return@synchronized null
            }

            startViewInternal(viewName, viewSegmentation, false)
        }

        /**
         * Stops a view with the given name if it was open
         *
         * @param viewName view name
         */
        public fun stopViewWithName(viewName: String?) {
            synchronized(_cly.lock) {
                L.i("[Views] Calling stopViewWithName vn[$viewName]")
                if (!isLiveHandle("[Views] stopViewWithName")) {
                    return
                }
                healthTracker.recordUsage("views", "stop")

                stopViewWithNameInternal(viewName, null)
            }
        }

        /**
         * Stops a view with the given name if it was open
         *
         * @param viewName view name
         * @param viewSegmentation view segmentation
         */
        public fun stopViewWithName(viewName: String?, viewSegmentation: Map<String, Any?>?) {
            synchronized(_cly.lock) {
                L.i("[Views] Calling stopViewWithName vn[$viewName] sg[${viewSegmentation?.size}]")
                if (!isLiveHandle("[Views] stopViewWithName")) {
                    return
                }
                healthTracker.recordUsage("views", "stop")

                stopViewWithNameInternal(viewName, viewSegmentation)
            }
        }

        /**
         * Stops a view with the given ID if it was open
         *
         * @param viewID view ID
         */
        public fun stopViewWithID(viewID: String?) {
            synchronized(_cly.lock) {
                L.i("[Views] Calling stopViewWithID vi[$viewID]")
                if (!isLiveHandle("[Views] stopViewWithID")) {
                    return
                }
                healthTracker.recordUsage("views", "stop")

                stopViewWithIDInternal(viewID, null)
            }
        }

        /**
         * Stops a view with the given ID if it was open
         *
         * @param viewID view ID
         * @param viewSegmentation view segmentation
         */
        public fun stopViewWithID(viewID: String?, viewSegmentation: Map<String, Any?>?) {
            synchronized(_cly.lock) {
                L.i("[Views] Calling stopViewWithID vi[$viewID] sg[${viewSegmentation?.size}]")
                if (!isLiveHandle("[Views] stopViewWithID")) {
                    return
                }
                healthTracker.recordUsage("views", "stop")

                stopViewWithIDInternal(viewID, viewSegmentation)
            }
        }

        /**
         * Pauses a view with the given ID
         *
         * @param viewID view ID
         */
        public fun pauseViewWithID(viewID: String?) {
            synchronized(_cly.lock) {
                L.i("[Views] Calling pauseViewWithID vi[$viewID]")
                if (!isLiveHandle("[Views] pauseViewWithID")) {
                    return
                }
                healthTracker.recordUsage("views", "pause")

                pauseViewWithIDInternal(viewID)
            }
        }

        /**
         * Resumes a view with the given ID
         *
         * @param viewID view ID
         */
        public fun resumeViewWithID(viewID: String?) {
            synchronized(_cly.lock) {
                L.i("[Views] Calling resumeViewWithID vi[$viewID]")
                if (!isLiveHandle("[Views] resumeViewWithID")) {
                    return
                }
                healthTracker.recordUsage("views", "resume")

                resumeViewWithIDInternal(viewID)
            }
        }

        /**
         * Set a segmentation to be recorded with all views
         *
         * @param segmentation global view segmentation
         */
        public fun setGlobalViewSegmentation(segmentation: Map<String, Any?>?) {
            synchronized(_cly.lock) {
                L.i("[Views] Calling setGlobalViewSegmentation sg[${segmentation?.size}]")
                if (!isLiveHandle("[Views] setGlobalViewSegmentation")) {
                    return
                }

                setGlobalViewSegmentationInternal(segmentation)
            }
        }

        /**
         * Updates the global segmentation for views
         *
         * @param segmentation global view segmentation
         */
        public fun updateGlobalViewSegmentation(segmentation: Map<String, Any?>?) {
            synchronized(_cly.lock) {
                L.i("[Views] Calling updateGlobalViewSegmentation sg[${segmentation?.size}]")
                if (!isLiveHandle("[Views] updateGlobalViewSegmentation")) {
                    return
                }

                if (segmentation == null) {
                    L.w("[View] When updating segmentation values, they can't be 'null'.")
                    healthTracker.recordLogCode("w700", "views")
                    return
                }

                updateGlobalViewSegmentationInternal(segmentation)
            }
        }

        /**
         * Stops all views and records a segmentation if set
         *
         * @param viewSegmentation view segmentation
         */
        public fun stopAllViews(viewSegmentation: Map<String, Any?>?) {
            synchronized(_cly.lock) {
                L.i("[Views] Calling stopAllViews sg[${viewSegmentation?.size}]")
                if (!isLiveHandle("[Views] stopAllViews")) {
                    return
                }
                healthTracker.recordUsage("views", "stopAll")

                stopAllViewsInternal(viewSegmentation)
            }
        }
    }

    internal companion object {
        /** The orientation of an app shown taller than wide, as Android's Configuration names it. */
        const val ORIENTATION_PORTRAIT: Int = 1

        /** The orientation of an app shown wider than tall, as Android's Configuration names it. */
        const val ORIENTATION_LANDSCAPE: Int = 2
    }
}

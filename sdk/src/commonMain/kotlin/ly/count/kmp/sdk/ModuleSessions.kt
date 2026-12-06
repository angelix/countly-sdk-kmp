// Sessions: the begin, update and end requests that tell the server when and for how long the app is used. With
// automatic session tracking the SDK begins a session when the app comes to the foreground, updates it on the session
// timer and ends it when the app goes to the background; with manual session control the app makes these calls.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/** The sessions module of an SDK instance; the app reaches it through [Sessions]. */
public class ModuleSessions internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    internal val manualSessionControlHybridModeEnabled: Boolean = config.manualSessionControlHybridModeEnabled
    private val disableUpdateSessionRequests: Boolean = config.disableUpdateSessionRequests
    private val metricOverride: Map<String, String?>? = config.metricOverride

    /** The monotonic time, in milliseconds, the duration of the next session request is measured from. */
    internal var prevSessionDurationStartTime: Long = UtilsTime.monotonicTimeMs()

    /** Whether a session is running; the app observes it through [Sessions.isRunning]. */
    private val runningState = MutableStateFlow(false)

    //whether the running session began while automatic session tracking was on, when only the SDK begins sessions
    private var sessionBeganAutomatically = false

    //interface for SDK users
    internal val sessionInterface: Sessions

    init {
        L.v("[ModuleSessions] Initialising")

        if (config.manualSessionControlEnabled) {
            L.d("[ModuleSessions] Enabling manual session control")
        }

        if (manualSessionControlHybridModeEnabled) {
            L.d("[ModuleSessions] Enabling manual session control hybrid mode")
        }

        if (disableUpdateSessionRequests) {
            L.d("[ModuleSessions] Disabling periodic session time updates")
        }

        sessionInterface = Sessions()
    }

    /**
     * Begins a session when consent, the behavior settings and the session state allow it.
     *
     * @param bySdk true when the SDK begins the session by itself, which the health check counts as "begin:a"
     */
    internal fun beginSessionInternal(bySdk: Boolean = true) {
        L.d("[ModuleSessions] 'beginSessionInternal', bySdk:[$bySdk]")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.sessions)) {
            return
        }

        if (!configProvider.getSessionTrackingEnabled()) {
            return
        }

        if (sessionIsRunning()) {
            L.w("[ModuleSessions] A session is already running, this 'beginSessionInternal' will be ignored")
            return
        }

        if (bySdk) {
            healthTracker.recordUsage("sessions", "begin:a")
        }

        //The views, user profile and location modules are reached through _cly and teardown nulls those fields, so
        //each is read once into a local. When one is gone only its step is skipped: the session itself still begins.
        val viewsModule = _cly.moduleViews
        val userProfileModule = _cly.moduleUserProfile
        val locationModule = _cly.moduleLocation

        //prepare metrics
        val preparedMetrics = deviceInfo.getMetrics(metricOverride, L)
        runningState.value = true
        sessionBeganAutomatically = automaticSessionTrackingEnabled()
        prevSessionDurationStartTime = UtilsTime.monotonicTimeMs()
        if (userProfileModule != null) {
            userProfileModule.saveInternal()
        } else {
            L.w("[ModuleSessions] beginSessionInternal, the user profile module is gone, not saving pending profile changes")
        }

        if (locationModule != null) {
            requestQueueProvider.beginSession(locationModule.locationDisabled, locationModule.locationCountryCode, locationModule.locationCity, locationModule.locationGpsCoordinates, locationModule.locationIpAddress, preparedMetrics)
        } else {
            //these location values are "no location information": the begin request carries no location for them
            L.w("[ModuleSessions] beginSessionInternal, the location module is gone, beginning the session without location information")
            requestQueueProvider.beginSession(false, null, null, null, null, preparedMetrics)
        }

        //each session records the orientation the app is shown in
        if (viewsModule != null && viewsModule.trackOrientationChanges) {
            viewsModule.appOrientation()?.let { viewsModule.updateOrientation(it, forceSend = true) }
        }
    }

    /**
     * Sends a session update when consent, the behavior settings and a running session allow it.
     *
     * @param bySdk true when the SDK updates the session by itself, which the health check counts as "update:a"
     */
    internal fun updateSessionInternal(bySdk: Boolean = true) {
        L.d("[ModuleSessions] 'updateSessionInternal', bySdk:[$bySdk]")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.sessions)) {
            return
        }

        if (!configProvider.getSessionTrackingEnabled()) {
            return
        }

        if (!sessionIsRunning()) {
            L.w("[ModuleSessions] No session is running, this 'updateSessionInternal' will be ignored")
            return
        }

        if (!disableUpdateSessionRequests) {
            if (bySdk) {
                healthTracker.recordUsage("sessions", "update:a")
            }

            val userProfileModule = _cly.moduleUserProfile
            if (userProfileModule != null) {
                userProfileModule.saveInternal()
            } else {
                L.w("[ModuleSessions] updateSessionInternal, the user profile module is gone, not saving pending profile changes")
            }

            requestQueueProvider.updateSession(roundedSecondsSinceLastSessionDurationUpdate())
        }
    }

    /**
     * Ends the running session when consent and the behavior settings allow it, and stores the health check counters,
     * as the end of a session can be the end of the run.
     *
     * @param checkConsent false when the sessions consent was just removed and the session still has to end
     * @param bySdk true when the SDK ends the session by itself, which the health check counts as "end:a"
     */
    internal fun endSessionInternal(checkConsent: Boolean = true, bySdk: Boolean = true) {
        L.d("[ModuleSessions] endSessionInternal, checkConsent:[$checkConsent], bySdk:[$bySdk]")

        if (checkConsent && !consentProvider.getConsent(Countly.CountlyFeatureNames.sessions)) {
            return
        }

        if (!configProvider.getSessionTrackingEnabled()) {
            //nothing goes out while session tracking is off, but the session ends, so that once it is back on the next
            //session begins anew instead of carrying on this one
            if (sessionIsRunning()) {
                L.d("[ModuleSessions] endSessionInternal, session tracking is off, ending the session without a request")
                runningState.value = false
                _cly.moduleViews?.resetFirstView()
            }
            return
        }

        if (!sessionIsRunning()) {
            L.w("[ModuleSessions] No session is running, this 'endSessionInternal' will be ignored")
            return
        }

        if (bySdk) {
            healthTracker.recordUsage("sessions", "end:a")
        }

        //The request queue, user profile and views modules are reached through _cly and teardown nulls those fields,
        //so each is read once into a local. When one is gone only its step is skipped: a session left open forever is
        //worse than one that ends without its trailing bookkeeping.
        val requestQueueModule = _cly.moduleRequestQueue
        val userProfileModule = _cly.moduleUserProfile
        val viewsModule = _cly.moduleViews
        if (requestQueueModule != null) {
            requestQueueModule.sendEventsIfNeeded(true)
        } else {
            L.w("[ModuleSessions] endSessionInternal, the request queue module is gone, not flushing events")
        }

        if (userProfileModule != null) {
            userProfileModule.saveInternal()
        } else {
            L.w("[ModuleSessions] endSessionInternal, the user profile module is gone, not saving pending profile changes")
        }

        requestQueueProvider.endSession(roundedSecondsSinceLastSessionDurationUpdate())
        runningState.value = false
        healthTracker.saveState()

        //the next session's first view is its first one again
        if (viewsModule != null) {
            viewsModule.resetFirstView()
        } else {
            L.w("[ModuleSessions] endSessionInternal, the views module is gone, not resetting the first view flag")
        }
    }

    /**
     * Resolved "is automatic session tracking active" value. It is seeded from the developer config
     * ('!manualSessionControlEnabled') and can be overridden by the SBS layers, so the server takes
     * precedence over the developer's manual session control choice.
     */
    internal fun automaticSessionTrackingEnabled(): Boolean = configProvider.getAutomaticSessionTrackingEnabled()

    /**
     * Whether the app leaving the foreground ends the session: with automatic session tracking on, and for a session
     * that began with it on, which the server may have turned off since.
     */
    internal fun sessionEndsWithTheForeground(): Boolean =
        automaticSessionTrackingEnabled() || (sessionIsRunning() && sessionBeganAutomatically)

    /**
     * Whether sessions can be tracked now: the sessions consent is given and the behavior settings allow session
     * tracking. A manual session call that is out of order is reported only then, as it would be ignored anyway
     * otherwise.
     */
    private fun sessionsCanBeTracked(): Boolean =
        consentProvider.getConsent(Countly.CountlyFeatureNames.sessions) && configProvider.getSessionTrackingEnabled()

    /** If a session has been started and is still running. */
    internal fun sessionIsRunning(): Boolean = runningState.value

    /** Calculates the unsent session duration in seconds, rounded to the nearest int. */
    private fun roundedSecondsSinceLastSessionDurationUpdate(): Int {
        if (prevSessionDurationStartTime < 1) {
            L.e("[ModuleSessions] roundedSecondsSinceLastSessionDurationUpdate, called with prevSessionDurationStartTime_ being less than 1, returning 0, values was:[$prevSessionDurationStartTime]")
            return 0
        }
        val monotonicNowMs = UtilsTime.monotonicTimeMs()
        val unsentSessionLengthInMilliseconds = monotonicNowMs - prevSessionDurationStartTime
        prevSessionDurationStartTime = monotonicNowMs
        //ties round up, as Java's Math.round does
        val seconds = (unsentSessionLengthInMilliseconds / 1_000.0).roundToInt()

        L.d("[ModuleSessions] roundedSecondsSinceLastSessionDurationUpdate, psds_:[$prevSessionDurationStartTime], ctim:[$monotonicNowMs], uslim:[$unsentSessionLengthInMilliseconds], uslim_s:[$seconds]")
        return seconds
    }

    override fun onConsentChanged(consentChangeDelta: List<String>, newConsent: Boolean, changeSource: ModuleConsent.ConsentChangeSource) {
        L.d("[ModuleSessions] onConsentChanged, consentChangeDelta:[$consentChangeDelta], newConsent:[$newConsent], changeSource:[$changeSource]")
        if (Countly.CountlyFeatureNames.sessions in consentChangeDelta) {
            if (newConsent) {
                //if consent was just given and automatic session tracking is active, start a session if we are in the foreground
                if (automaticSessionTrackingEnabled() && _cly.lifecycleAtLeastStarted()) {
                    beginSessionInternal()
                }
            } else {
                L.d("[ModuleSessions] Ending session due to consent change")
                val locationModule = _cly.moduleLocation
                if (!_cly.isBeginSessionSent && locationModule != null) {
                    //if session consent was removed and first begins session was not sent
                    //that means that we might not have sent the initially given location information
                    locationModule.sendCurrentLocationIfValid()
                }

                if (sessionIsRunning()) {
                    endSessionInternal(checkConsent = false)
                } else {
                    _cly.moduleViews?.resetFirstView()
                }
            }
        }
    }

    override fun initFinished(config: CountlyConfig) {
        if (automaticSessionTrackingEnabled() && _cly.lifecycleAtLeastStarted()) {
            //start a session if we initialized in the foreground
            beginSessionInternal()
        }
    }

    override fun halt() {
        prevSessionDurationStartTime = 0
        runningState.value = false
    }

    override fun deviceIdChanged(withoutMerge: Boolean) {
        if (automaticSessionTrackingEnabled() && withoutMerge && _cly.lifecycleAtLeastStarted()) {
            L.d("[ModuleSessions] deviceIdChanged, automatic session control enabled and device id changed without merge, starting a new session")
            beginSessionInternal()
        }
    }

    /**
     * The app's own session calls, for manual session control. With automatic session tracking the SDK begins,
     * updates and ends the sessions itself, and these calls are ignored.
     */
    public inner class Sessions internal constructor() {
        /**
         * Whether a session is running, updated as sessions begin and end. It turns false when the instance is
         * halted or stopped.
         */
        public val isRunning: StateFlow<Boolean> = runningState.asStateFlow()

        /** Begins a session. Ignored with automatic session tracking, and while a session is running. */
        public fun beginSession() {
            synchronized(_cly.lock) {
                L.i("[Sessions] Calling 'beginSession', automatic session tracking active:[${automaticSessionTrackingEnabled()}]")
                if (!isLiveHandle("[Sessions] beginSession")) {
                    return
                }
                healthTracker.recordUsage("sessions", "begin")

                if (automaticSessionTrackingEnabled()) {
                    L.w("[Sessions] 'beginSession' will be ignored since automatic session tracking is active")
                    healthTracker.recordLogCode("w740", "sessions")
                    return
                }

                if (sessionsCanBeTracked() && sessionIsRunning()) {
                    L.w("[Sessions] 'beginSession' will be ignored, a session is already running")
                    healthTracker.recordLogCode("w760", "sessions")
                    return
                }

                beginSessionInternal(false)
            }
        }

        /**
         * Sends the time since the last session request as part of the running session. Ignored with automatic
         * session tracking, in hybrid mode, where the SDK sends the updates, and while no session is running.
         */
        public fun updateSession() {
            synchronized(_cly.lock) {
                L.i("[Sessions] Calling 'updateSession', automatic session tracking active:[${automaticSessionTrackingEnabled()}]")
                if (!isLiveHandle("[Sessions] updateSession")) {
                    return
                }

                healthTracker.recordUsage("sessions", "update")

                if (automaticSessionTrackingEnabled()) {
                    L.w("[Sessions] 'updateSession' will be ignored since automatic session tracking is active")
                    healthTracker.recordLogCode("w740", "sessions")
                    return
                }

                if (manualSessionControlHybridModeEnabled) {
                    L.w("[Sessions] 'updateSession' will be ignored since manual session control hybrid mode is enabled")
                    healthTracker.recordLogCode("w740", "sessions")
                    return
                }

                if (sessionsCanBeTracked() && !sessionIsRunning()) {
                    L.w("[Sessions] 'updateSession' will be ignored, no session is running")
                    healthTracker.recordLogCode("w760", "sessions")
                    return
                }

                updateSessionInternal(false)
            }
        }

        /**
         * Ends the running session, sending the queued events before it. Ignored with automatic session tracking,
         * and while no session is running.
         */
        public fun endSession() {
            synchronized(_cly.lock) {
                L.i("[Sessions] Calling 'endSession', automatic session tracking active:[${automaticSessionTrackingEnabled()}]")
                if (!isLiveHandle("[Sessions] endSession")) {
                    return
                }

                healthTracker.recordUsage("sessions", "end")

                if (automaticSessionTrackingEnabled()) {
                    L.w("[Sessions] 'endSession' will be ignored since automatic session tracking is active")
                    healthTracker.recordLogCode("w740", "sessions")
                    return
                }

                if (sessionsCanBeTracked() && !sessionIsRunning()) {
                    L.w("[Sessions] 'endSession' will be ignored, no session is running")
                    healthTracker.recordLogCode("w760", "sessions")
                    return
                }

                endSessionInternal(checkConsent = true, bySdk = false)
            }
        }
    }
}

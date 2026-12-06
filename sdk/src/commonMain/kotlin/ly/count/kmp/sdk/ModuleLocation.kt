// The user's location: the country code, city, GPS coordinates and IP address the app gives, sent with the first
// session's begin request or in a request of their own, and the erasure of the location on the server when the app
// disables it, when its consent is missing at init or removed, and when the server turns location tracking off.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.synchronized

/** The location module of an SDK instance; the app reaches it through [Location]. */
public class ModuleLocation internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    internal var locationDisabled: Boolean = false
    internal var locationCountryCode: String? = null
    internal var locationCity: String? = null
    internal var locationGpsCoordinates: String? = null
    internal var locationIpAddress: String? = null

    //interface for SDK users
    internal val locationInterface: Location

    init {
        L.v("[ModuleLocation] Initialising")

        locationInterface = Location()
    }

    internal fun resetLocationValues() {
        locationCity = null
        locationCountryCode = null
        locationGpsCoordinates = null
        locationIpAddress = null
    }

    /** Sends the location the module holds, unless it is disabled, location tracking is off, or it holds none. */
    internal fun sendCurrentLocationIfValid() {
        L.d("[ModuleLocation] Calling 'sendCurrentLocationIfValid'")

        if (locationDisabled) {
            return
        }

        if (!configProvider.getLocationTrackingEnabled()) {
            return
        }

        if (locationCountryCode != null || locationCity != null || locationIpAddress != null || locationGpsCoordinates != null) {
            requestQueueProvider.sendLocation(locationDisabled, locationCountryCode, locationCity, locationGpsCoordinates, locationIpAddress)
        }
    }

    internal fun disableLocationInternal() {
        L.d("[ModuleLocation] Calling 'disableLocationInternal'")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.location)) {
            //can't send disable location request if no consent given
            return
        }

        locationDisabled = true
        performLocationErasure()
    }

    /** Forgets the location and erases it on the server. */
    internal fun performLocationErasure() {
        resetLocationValues()
        requestQueueProvider.sendLocation(true, null, null, null, null)
    }

    internal fun setLocationInternal(countryCode: String?, city: String?, gpsCoordinates: String?, ipAddress: String?) {
        L.d("[ModuleLocation] Calling 'setLocationInternal'")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.location)) {
            return
        }

        if (!configProvider.getLocationTrackingEnabled()) {
            L.d("[ModuleLocation] setLocationInternal, location tracking is disabled by server config, the location is ignored")
            return
        }

        L.d("[ModuleLocation] Setting location parameters, cc[$countryCode] cy[$city] gps[$gpsCoordinates] ip[$ipAddress]")

        locationCountryCode = countryCode
        locationCity = city
        locationGpsCoordinates = gpsCoordinates
        locationIpAddress = ipAddress

        if ((countryCode == null && city != null) || (city == null && countryCode != null)) {
            L.w("[ModuleLocation] In \"setLocation\" both city and country code need to be set at the same time to be sent")
            healthTracker.recordLogCode("w700")
        }

        if (countryCode != null || city != null || gpsCoordinates != null || ipAddress != null) {
            locationDisabled = false
        }

        if (_cly.isBeginSessionSent || !consentProvider.getConsent(Countly.CountlyFeatureNames.sessions) || !configProvider.getSessionTrackingEnabled()) {
            //send as a separate request if either begin session was already send and we missed our first opportunity
            //or if consent for sessions is not given and our only option to send this is as a separate request
            requestQueueProvider.sendLocation(locationDisabled, locationCountryCode, locationCity, locationGpsCoordinates, locationIpAddress)
        } else {
            //will be sent a part of begin session
        }
    }

    override fun initFinished(config: CountlyConfig) {
        //check first if consent is even given
        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.location)) {
            //if no consent is given, perform location erasure
            performLocationErasure()
        } else {
            //if consent is given, check if location isn't disabled
            if (config.disableLocation) {
                //disable location if needed
                disableLocationInternal()
            } else {
                //if we are not disabling location, check for other set values
                if (config.locationIpAddress != null || config.locationLocation != null || config.locationCity != null || config.locationCountyCode != null) {
                    setLocationInternal(config.locationCountyCode, config.locationCity, config.locationLocation, config.locationIpAddress)
                }
            }
        }
    }

    override fun onSdkConfigurationChanged(config: CountlyConfig) {
        if (!locationDisabled && !configProvider.getLocationTrackingEnabled()) {
            locationDisabled = true
            disableLocationInternal()
        }
    }

    override fun onConsentChanged(consentChangeDelta: List<String>, newConsent: Boolean, changeSource: ModuleConsent.ConsentChangeSource) {
        if (consentChangeDelta.contains(Countly.CountlyFeatureNames.location)) {
            if (!newConsent) {
                //if consent is about to be removed
                performLocationErasure()
            }
        }
    }

    //the location lives in this module, which the next init makes anew
    override fun halt() {
    }

    /** Setting and disabling the user's location. */
    public inner class Location internal constructor() {
        /**
         * Disable sending of location data. Erases server side saved location information
         */
        public fun disableLocation() {
            synchronized(_cly.lock) {
                L.i("[Location] Calling 'disableLocation'")
                if (!isLiveHandle("[Location] disableLocation")) {
                    return
                }

                disableLocationInternal()
            }
        }

        /**
         * Set location parameters. If they are set before begin_session, they will be sent as part of it.
         * If they are set after, then they will be sent as a separate request.
         * If this is called after disabling location, it will enable it.
         *
         * @param countryCode ISO Country code for the user's country
         * @param city Name of the user's city
         * @param gpsCoordinates comma separate lat and lng values. For example, "56.42345,123.45325"
         * @param ipAddress ipAddress like "192.168.88.33"
         */
        public fun setLocation(countryCode: String?, city: String?, gpsCoordinates: String?, ipAddress: String?) {
            synchronized(_cly.lock) {
                L.i("[Location] Calling 'setLocation'")
                if (!isLiveHandle("[Location] setLocation")) {
                    return
                }

                setLocationInternal(countryCode, city, gpsCoordinates, ipAddress)
            }
        }
    }
}

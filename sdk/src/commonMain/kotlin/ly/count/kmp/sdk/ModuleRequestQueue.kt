// The request queue as the app reaches it: the app key and server URL the requests go to, which the app can change
// while the SDK runs, direct requests and metrics, the queue helpers that send, flush or fix the stored requests,
// the explicit storage writes, and the app crawler checks.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.jvm.JvmSynthetic

/** The request queue module of an SDK instance; the app reaches it through [RequestQueue]. */
public class ModuleRequestQueue internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    @Volatile
    internal var requestQueueInterface: RequestQueue? = null

    @Volatile
    private var appKey: String = config.appKey!!

    @Volatile
    private var serverURL: String = config.serverURL!!

    private val serverURLOnion: String? = config.serverURLOnion

    //app crawlers
    private var shouldIgnoreCrawlers = true //ignore app crawlers by default
    private var deviceIsAppCrawler = false //by default assume that device is not a app crawler

    /** The device names that mark a device as an app crawler. */
    private val appCrawlerNames = mutableListOf("Calypso AppCrawler")

    private val preDefinedKeys = arrayOf(
        APP_KEY_KEY, HOUR_KEY, DOW_KEY, TZ_KEY, SDK_VERSION_KEY, SDK_NAME_KEY, DEVICE_ID_KEY, OLD_DEVICE_ID_KEY, CHECKSUM_KEY, CHECKSUM_256_KEY,
    )

    init {
        L.v("[ModuleRequestQueue] Initialising")

        baseInfoProvider = object : BaseInfoProvider {
            override fun getAppKey(): String = appKey

            override fun getServerURL(): String = serverURL

            override fun getServerURLOnion(): String? = serverURLOnion
        }
        config.baseInfoProvider = baseInfoProvider
        logWhereRequestsGo(config.useOnionUrl)

        //app crawler check
        if (config.shouldIgnoreAppCrawlers) {
            L.d("[ModuleRequestQueue] Ignoring app crawlers")
            shouldIgnoreCrawlers = config.shouldIgnoreAppCrawlers
        }

        config.appCrawlerNames?.let {
            L.d("[ModuleRequestQueue] Adding app crawlers names")
            appCrawlerNames.addAll(it)
        }

        checkIfDeviceIsAppCrawler()

        requestQueueInterface = RequestQueue()
    }

    internal fun getAppKey(): String = appKey

    internal fun getServerURL(): String = serverURL

    /**
     * The [storedRequests] with their app key replaced by [targetAppKey]; null entries are left out. Null when the
     * replacing fails.
     */
    internal fun requestQueueReplaceWithAppKey(storedRequests: Array<out String?>?, targetAppKey: String?): List<String>? {
        try {
            val filteredRequests = ArrayList<String>()

            if (storedRequests == null) {
                //early abort
                L.w("[ModuleRequestQueue] requestQueueReplaceWithAppKey, stopping replacing due to stored requests being 'null'")
                return filteredRequests
            }

            if (targetAppKey.isNullOrEmpty()) {
                //early abort
                L.w("[ModuleRequestQueue] requestQueueReplaceWithAppKey, stopping replacing due to target app key being 'null' or empty string")
                return filteredRequests
            }

            val replacementPart = "app_key=" + UtilsNetworking.urlEncodeString(targetAppKey)

            for (storedRequest in storedRequests) {
                if (storedRequest == null) {
                    continue
                }

                val parts = storedRequest.split("&").toMutableList()
                val appKeyPart = parts.indexOfFirst { it.contains("app_key=") }
                if (appKeyPart >= 0) {
                    parts[appKeyPart] = replacementPart
                }

                filteredRequests.add(parts.joinToString("&"))
            }

            return filteredRequests
        } catch (ex: Exception) {
            //in case of failure, abort
            L.e("[ModuleRequestQueue] Failed while overwriting appKeys, $ex")
            return null
        }
    }

    /** The [storedRequests] that carry [targetAppKey]; null entries are left out. */
    internal fun requestQueueRemoveWithoutAppKey(storedRequests: Array<out String?>?, targetAppKey: String?): List<String> {
        val filteredRequests = ArrayList<String>()

        if (storedRequests == null || targetAppKey == null) {
            //early abort
            return filteredRequests
        }

        val searchablePart = "app_key=$targetAppKey"

        for (storedRequest in storedRequests) {
            if (storedRequest == null) {
                continue
            }

            if (!storedRequest.contains(searchablePart)) {
                L.d("[ModuleRequestQueue] requestQueueEraseAppKeysRequests, Found a entry to remove: [$storedRequest]")
            } else {
                filteredRequests.add(storedRequest)
            }
        }

        return filteredRequests
    }

    /**
     * Moves the events of the event queue into a request when there are as many as the instance's threshold, or
     * when [forceSendingEvents] and there is at least one.
     */
    internal fun sendEventsIfNeeded(forceSendingEvents: Boolean) {
        val eventsInEventQueue = storageProvider.getEventQueueSize()
        L.v("[ModuleRequestQueue] forceSendingEvents, forced:[$forceSendingEvents], event count:[$eventsInEventQueue]")

        if ((forceSendingEvents && eventsInEventQueue > 0) || eventsInEventQueue >= _cly.EVENT_QUEUE_SIZE_THRESHOLD) {
            requestQueueProvider.recordEvents(storageProvider.getEventsForRequestAndEmptyEventQueue(), null)
        }
    }

    internal fun isHttpPostForcedInternal(): Boolean = _cly.isHttpPostForced

    internal fun isDeviceAppCrawlerInternal(): Boolean = deviceIsAppCrawler

    internal fun ifShouldIgnoreCrawlersInternal(): Boolean = shouldIgnoreCrawlers

    private fun checkIfDeviceIsAppCrawler() {
        val deviceName = deviceInfo.mp.getDevice()
        if (deviceName != null && deviceName in appCrawlerNames) {
            deviceIsAppCrawler = true
        }
    }

    internal fun flushQueuesInternal() {
        val storedRequests = storageProvider.getRequests()
        storageProvider.replaceRequests(arrayOf())

        val storedEvents = storageProvider.getEventList()
        storageProvider.removeEvents(storedEvents)

        L.d("[ModuleRequestQueue] flushQueuesInternal removed [${storedRequests.size}] requests and [${storedEvents.size}] events")
    }

    /**
     * Combines the events of the event queue into a request, saves the user profile changes, and starts sending the
     * stored requests.
     */
    internal fun attemptToSendStoredRequestsInternal() {
        L.i("[ModuleRequestQueue] Calling attemptToSendStoredRequests")

        //combine all available events into a request
        sendEventsIfNeeded(true)

        //save the user profile changes if any
        _cly.moduleUserProfile?.saveInternal()

        //trigger the processing of the request queue
        requestQueueProvider.tick()
    }

    /** Replaces the app key of every stored request with the current app key, then sends them. */
    internal fun requestQueueOverwriteAppKeysInternal() {
        L.i("[ModuleRequestQueue] Calling requestQueueOverwriteAppKeys")

        var replaced = false
        storageProvider.updateRequests { requests ->
            requestQueueReplaceWithAppKey(requests.toTypedArray(), baseInfoProvider.getAppKey()).also { replaced = it != null }
        }
        if (replaced) {
            attemptToSendStoredRequestsInternal()
        }
    }

    /** Deletes the stored requests that do not carry the current app key, then sends the rest. */
    internal fun requestQueueEraseAppKeysRequestsInternal() {
        L.i("[ModuleRequestQueue] Calling requestQueueEraseAppKeysRequests")

        storageProvider.updateRequests { requests -> requestQueueRemoveWithoutAppKey(requests.toTypedArray(), baseInfoProvider.getAppKey()) }
        attemptToSendStoredRequestsInternal()
    }

    /** Queues [requestMap] as a request of its own, without the keys every request carries, which are dropped with a w700 each. */
    internal fun addDirectRequestInternal(requestMap: Map<String, String>) {
        var pccTsStartAddDirectRequest = 0L
        if (pcc != null) {
            pccTsStartAddDirectRequest = UtilsTime.getNanoTime()
        }

        L.i("[ModuleRequestQueue] Calling addDirectRequestInternal")
        if (!_cly.isInitialized()) {
            L.w("Countly.sharedInstance().init must be called before adding direct request, returning")
            L.trackLogCode("w101")
            return
        }

        if (!consentProvider.anyConsentGiven()) {
            L.v("[ModuleRequestQueue] addDirectRequest, no consent is given, returning")
            return
        }

        if (requestMap.isEmpty()) {
            L.w("[ModuleRequestQueue] addDirectRequest, provided requestMap was null or empty, returning")
            healthTracker.recordLogCode("w700")
            return
        }

        // Filtering and removing predefined/restricted keys
        val filteredRequestMap = LinkedHashMap<String, String>()
        for ((key, value) in requestMap) {
            if (key in preDefinedKeys) {
                L.w("[ModuleRequestQueue] addDirectRequest, removing provided key: [$key] is a restricted key.")
                healthTracker.recordLogCode("w700")
            } else {
                filteredRequestMap[key] = value
            }
        }

        if (filteredRequestMap.isEmpty()) {
            L.w("[ModuleRequestQueue] addDirectRequest, filteredRequestMap was null or empty, returning")
            healthTracker.recordLogCode("w700")
            return
        }

        val delta = requestMap.size - filteredRequestMap.size
        if (delta > 0) {
            L.w("[ModuleRequestQueue] addDirectRequest, [$delta] restricted keys are removed")
        }
        requestQueueProvider.sendDirectRequest(filteredRequestMap)

        pcc?.TrackCounterTimeNs("ModuleRequestQueue_addDirectRequestInternal", UtilsTime.getNanoTime() - pccTsStartAddDirectRequest)
    }

    private fun recordMetricsInternal(metricsOverride: Map<String, String?>) {
        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.metrics)) {
            L.d("[ModuleRequestQueue] recordMetricsInternal, no consent given for metrics")
            return
        }

        val preparedMetrics = deviceInfo.getMetrics(metricsOverride, L)
        requestQueueProvider.sendMetricsRequest(preparedMetrics)
    }

    /** Switches the server URL in memory and catches the new server up, see [RequestQueue.changeServerUrl]. */
    internal fun changeServerUrlInternal(newServerUrl: String?) {
        val url = newServerUrl?.trimEnd('/')

        val problem = serverUrlProblem(url)
        if (url == null || problem != null) {
            L.e("[ModuleRequestQueue] changeServerUrl, the server URL [$newServerUrl] is ignored, $problem")
            healthTracker.recordLogCode("e102")
            return
        }

        if (url != newServerUrl) {
            L.w("[ModuleRequestQueue] changeServerUrl, removing the trailing '/' characters from the provided server URL")
        }

        serverURL = url
        L.i("[ModuleRequestQueue] changeServerUrl, requests go to [$url] from now on")

        catchUpAfterChange(false)
    }

    /** What makes [url] unusable as the server URL, null when it is usable. */
    private fun serverUrlProblem(url: String?): String? {
        if (url.isNullOrEmpty()) {
            return "it is null or empty"
        }

        val schemeEnd = url.indexOf(':')
        if (schemeEnd <= 0 || !isUrlScheme(url.substring(0, schemeEnd))) {
            return "it is not a valid URL"
        }

        val scheme = url.substring(0, schemeEnd).lowercase()
        if (scheme != "http" && scheme != "https") {
            return "its scheme is not http or https"
        }

        if (urlHost(url.substring(schemeEnd + 1)).isEmpty()) {
            return "it has no host"
        }

        val connectionQueue = _cly.connectionQueue
        val pinningConfigured = connectionQueue != null && (connectionQueue.publicKeyPinCertificates != null || connectionQueue.certificatePinCertificates != null)
        //as text, not the parsed scheme: with public key pinning, no request is created for a URL not starting with "https"
        if (pinningConfigured && !url.startsWith("https")) {
            return "certificate or public key pinning is configured, which needs an https URL"
        }

        return null
    }

    /** Whether [text] is a URL scheme: a letter, then letters, digits, '+', '-' or '.'. */
    private fun isUrlScheme(text: String): Boolean =
        text[0].isAsciiLetter() && text.all { it.isAsciiLetter() || it in '0'..'9' || it == '+' || it == '-' || it == '.' }

    private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

    /** The host of a URL whose [afterScheme] part follows the scheme's ':', empty when it has none. */
    private fun urlHost(afterScheme: String): String {
        if (!afterScheme.startsWith("//")) {
            return ""
        }
        val authority = afterScheme.substring(2).takeWhile { it != '/' && it != '?' && it != '#' }
        val hostAndPort = authority.substringAfterLast('@')
        if (hostAndPort.startsWith("[")) {
            //an IPv6 address, which holds ':' itself
            return hostAndPort.substringBefore(']') + "]"
        }
        return hostAndPort.substringBefore(':')
    }

    /** Switches the app key in memory and catches the new app up, see [RequestQueue.changeAppKey]. */
    internal fun changeAppKeyInternal(newAppKey: String?) {
        if (newAppKey.isNullOrEmpty() || newAppKey == "YOUR_APP_KEY") {
            L.e("[ModuleRequestQueue] changeAppKey, the app key [$newAppKey] is ignored, it is null, empty or the placeholder from the integration snippet")
            healthTracker.recordLogCode("e103")
            return
        }

        if (newAppKey == appKey) {
            L.w("[ModuleRequestQueue] changeAppKey, the provided app key is the current one, the call is ignored")
            return
        }

        //read once into a local: a teardown on another thread nulls the module fields
        val viewsModule = _cly.moduleViews
        val sessionsModule = _cly.moduleSessions
        val userProfileModule = _cly.moduleUserProfile

        //views stopped for the background were ended already, they start again under the new key with the foreground
        val stopViews = viewsModule != null && !viewsModule.hasViewsWaitingToStartAgain()
        //the condition the views module restarts views with when the app comes back to the foreground
        val restartViews = stopViews && viewsModule.restartsViewsInTheForeground()
        val sessionWasRunning = sessionsModule != null && sessionsModule.sessionIsRunning()

        //views first: their end events go to the event queue, which is packed next
        if (restartViews) {
            viewsModule.stopRunningViewsAndSend()
        } else if (stopViews) {
            viewsModule.stopAllViewsInternal(null)
        }

        //the events and the user profile changes recorded so far belong to the app of the current key
        sendEventsIfNeeded(true)
        userProfileModule?.saveInternal()

        //the running session belongs to the app of the current key: it ends there and begins again under the new key
        if (sessionWasRunning) {
            sessionsModule.endSessionInternal()
        }

        appKey = newAppKey
        L.i("[ModuleRequestQueue] changeAppKey, new requests carry the new app key from now on")

        if (sessionWasRunning) {
            sessionsModule.beginSessionInternal()
        }

        if (restartViews) {
            viewsModule.startStoppedViews()
        }

        catchUpAfterChange(true)
    }

    /**
     * Gives the new server or app what it needs from this instance after a server URL or app key change: sends the
     * push token and the consent state again, fetches the SDK behavior settings, and downloads the remote config when
     * its automatic triggers are enabled.
     *
     * @param clearRemoteConfig true to clear the stored remote config values first, or mark them as cached with value caching
     */
    private fun catchUpAfterChange(clearRemoteConfig: Boolean) {
        _cly.resendLastPushToken("the server URL or the app key changed")

        _cly.moduleConsent?.sendConsentStateInternal()

        val config = _cly.config
        if (config != null) {
            _cly.moduleConfiguration?.fetchConfigFromServer(config)
        }

        _cly.moduleRemoteConfig?.RCAutomaticDownloadTrigger(clearRemoteConfig)

        requestQueueProvider.tick()
    }

    /**
     * Makes [proxy] the proxy in force, with the app's choice [useOnionUrl] of whether its requests go to the onion
     * URL. When that ends a time in which the proxy could not be used, what waited for it outside the queue goes out,
     * as when temporary device ID mode ends: the behavior settings are fetched, the remote config values are
     * downloaded when automatic downloads are on, and the health check is sent unless it was sent before.
     */
    internal fun setProxyInternal(proxy: String?, useOnionUrl: Boolean) {
        val couldBeUsed = requestQueueProvider.proxyCanBeUsed()
        requestQueueProvider.setProxy(proxy, useOnionUrl)
        logWhereRequestsGo(useOnionUrl)
        if (couldBeUsed || !requestQueueProvider.proxyCanBeUsed()) {
            return
        }

        L.d("[ModuleRequestQueue] setProxyInternal, the proxy can be used, fetching and sending what waited for it")
        _cly.config?.let { _cly.moduleConfiguration?.fetchConfigFromServer(it) }
        _cly.moduleRemoteConfig?.RCAutomaticDownloadTrigger(false)
        _cly.moduleHealthCheck?.sendHealthCheck()
    }

    /**
     * Logs which URL of the server requests go to with the app's choice [useOnionUrl], so that the choice in force
     * shows in the log: the proxy set without the choice sends to the server URL. An onion URL that was chosen and
     * is not set is a warning, as the requests then go to the server URL. Nothing is logged while the proxy cannot
     * be used, when nothing is sent, nor for a server without an onion URL that none was chosen for.
     */
    private fun logWhereRequestsGo(useOnionUrl: Boolean) {
        if (!requestQueueProvider.proxyCanBeUsed()) {
            return
        }
        when {
            serverURLOnion != null && useOnionUrl -> L.i("[ModuleRequestQueue] Requests go to the onion URL")
            serverURLOnion != null -> L.i("[ModuleRequestQueue] Requests go to the server URL")
            useOnionUrl -> L.w("[ModuleRequestQueue] The onion URL was chosen for the requests and none is set, requests go to the server URL")
        }
    }

    internal fun esWriteCachesToPersistenceInternal(callback: ExplicitStorageCallback?) {
        L.i("[ModuleRequestQueue] Calling esWriteCachesToPersistenceInternal")
        storageProvider.esWriteCacheToStorage(callback)
    }

    override fun halt() {
        requestQueueInterface = null
    }

    /** The request queue of an SDK instance: what is sent, where to, and how the stored requests are kept. */
    public inner class RequestQueue internal constructor() {
        /** Whether every request is sent with HTTP POST. */
        public fun isHttpPostForced(): Boolean = synchronized(_cly.lock) {
            L.v("[RequestQueue] Calling 'isHttpPostForced'")
            isHttpPostForcedInternal()
        }

        /** Whether this device is an app crawler, by its device name. */
        public fun isDeviceAppCrawler(): Boolean = synchronized(_cly.lock) {
            L.v("[RequestQueue] Calling 'isDeviceAppCrawler'")
            isDeviceAppCrawlerInternal()
        }

        /** Whether the SDK sends nothing from app crawlers. */
        public fun ifShouldIgnoreCrawlers(): Boolean = synchronized(_cly.lock) {
            L.v("[RequestQueue] Calling 'ifShouldIgnoreCrawlers'")
            ifShouldIgnoreCrawlersInternal()
        }

        /** Deletes every stored request and event without sending them. A request already on its way is still sent. */
        public fun flushQueues() {
            synchronized(_cly.lock) {
                L.v("[RequestQueue] Calling 'flushQueues'")
                if (!isLiveHandle("[RequestQueue] flushQueues")) {
                    return
                }
                flushQueuesInternal()
            }
        }

        /** Combines the queued events into a request and starts sending the stored requests. */
        public fun attemptToSendStoredRequests() {
            synchronized(_cly.lock) {
                L.v("[RequestQueue] Calling 'attemptToSendStoredRequestsInternal'")
                if (!isLiveHandle("[RequestQueue] attemptToSendStoredRequests")) {
                    return
                }
                attemptToSendStoredRequestsInternal()
            }
        }

        /** Replaces the app key of every stored request with the current app key, then sends them. */
        public fun overwriteAppKeys() {
            synchronized(_cly.lock) {
                L.i("[Countly] Calling overwriteAppKeys")
                if (!isLiveHandle("[RequestQueue] overwriteAppKeys")) {
                    return
                }
                requestQueueOverwriteAppKeysInternal()
            }
        }

        /** Deletes the stored requests that do not carry the current app key, then sends the rest. */
        public fun eraseWrongAppKeyRequests() {
            synchronized(_cly.lock) {
                L.i("[Countly] Calling eraseWrongAppKeyRequests")
                if (!isLiveHandle("[RequestQueue] eraseWrongAppKeyRequests")) {
                    return
                }
                requestQueueEraseAppKeysRequestsInternal()
            }
        }

        /**
         * Queues [requestMap] as a request of its own, with the parameters every request carries. The keys the SDK
         * sets itself, such as "app_key" and "device_id", are removed from it.
         */
        public fun addDirectRequest(requestMap: Map<String, String>) {
            synchronized(_cly.lock) {
                L.i("[Countly] Calling addDirectRequest")
                if (!isLiveHandle("[RequestQueue] addDirectRequest")) {
                    return
                }
                addDirectRequestInternal(requestMap)
            }
        }

        /** In explicit storage mode, writes the queues held in memory to storage. */
        public fun esWriteCachesToPersistence() {
            esWriteCachesToPersistence(null)
        }

        /** In explicit storage mode, writes the queues held in memory to storage, then tells [callback] whether anything was written. */
        public fun esWriteCachesToPersistence(callback: ExplicitStorageCallback?) {
            synchronized(_cly.lock) {
                L.i("[Countly] Calling esWriteCachesToStorage")
                if (!isLiveHandle("[RequestQueue] esWriteCachesToPersistence")) {
                    callback?.WriteToStorageFinished(false)
                    return
                }
                esWriteCachesToPersistenceInternal(callback)
            }
        }

        /**
         * In explicit storage mode, writes the queues held in memory to storage on the SDK's background dispatcher.
         *
         * @return true when anything was written; false when nothing was waiting to be written, or outside explicit storage mode
         */
        @JvmSynthetic
        public suspend fun esWriteCachesToPersistenceAndWait(): Boolean = withContext(_cly.backgroundDispatcher) {
            var writePerformed = false
            esWriteCachesToPersistence { writePerformed = it }
            writePerformed
        }

        /** Queues a metrics request, with [metricsOverride] replacing or adding metrics. Needs the metrics consent. */
        public fun recordMetrics(metricsOverride: Map<String, String>?) {
            synchronized(_cly.lock) {
                L.i("[RequestQueue] recordMetrics, Calling recordMetrics")
                if (!isLiveHandle("[RequestQueue] recordMetrics")) {
                    return
                }
                recordMetricsInternal(metricsOverride ?: emptyMap())
            }
        }

        /**
         * Adds header fields to every request sent from now on, or replaces the value of fields with the same name.
         * A null or empty map, and an empty name, are ignored.
         */
        public fun addCustomNetworkRequestHeaders(customHeaderValues: Map<String, String>?) {
            synchronized(_cly.lock) {
                L.i("[RequestQueue] addCustomNetworkRequestHeaders, Calling addCustomNetworkRequestHeaders")
                if (!isLiveHandle("[RequestQueue] addCustomNetworkRequestHeaders")) {
                    return
                }
                _cly.addCustomNetworkRequestHeaders(customHeaderValues)
            }
        }

        /**
         * Sends the stored requests and every later request to [serverUrl]. The new server gets the consent state.
         * The change is not stored: the next init uses the server URL of its config. A URL that is null, empty, not
         * http(s) or without a host is ignored.
         */
        public fun changeServerUrl(serverUrl: String?) {
            synchronized(_cly.lock) {
                L.i("[RequestQueue] changeServerUrl, Calling changeServerUrl")
                if (isLiveHandle("[RequestQueue] changeServerUrl")) {
                    changeServerUrlInternal(serverUrl)
                }
            }
        }

        /**
         * Sends the stored requests and every later request through [proxy]: `host:port` or `http://host:port` names
         * an HTTP proxy, `socks5://host:port` a SOCKS5 proxy, null or a blank text none. While the text is none of
         * these, nothing is sent and the requests stay stored. A change that ends such a time also fetches the
         * behavior settings, downloads the remote config values when automatic downloads are on, and sends the
         * health check unless it was sent. A request on its way when the proxy changes ends as it would have. The
         * change is not stored: the next init uses the proxy of its config.
         *
         * The requests go to the server URL, whatever kind the proxy is. An app sends them to the onion URL of the
         * config ([CountlyConfig.setServerURLOnion]) by saying so with the second parameter.
         */
        public fun setProxy(proxy: String?) {
            synchronized(_cly.lock) {
                L.i("[RequestQueue] setProxy, Calling setProxy")
                if (isLiveHandle("[RequestQueue] setProxy")) {
                    setProxyInternal(proxy, false)
                }
            }
        }

        /**
         * Sends the stored requests and every later request through [proxy], as [setProxy] with the proxy alone does,
         * and to the URL of the server the app chooses: with [useOnionUrl] the onion URL of the config, when it has
         * one ([CountlyConfig.setServerURLOnion]), and without it the server URL, whatever kind the proxy is. For a
         * config with an onion URL the SDK logs which of the two it is; for one without, it logs a warning when the
         * onion URL is chosen.
         *
         * The proxy and the choice change together: no request goes through one proxy to the URL chosen for
         * another. With the proxy in force and another choice, only where the requests go changes. The choice is
         * not stored either: the next init uses the one of its config.
         */
        public fun setProxy(proxy: String?, useOnionUrl: Boolean) {
            synchronized(_cly.lock) {
                L.i("[RequestQueue] setProxy, Calling setProxy with a choice of the URL")
                if (isLiveHandle("[RequestQueue] setProxy")) {
                    setProxyInternal(proxy, useOnionUrl)
                }
            }
        }

        /** The proxy in force, as the text it was set with, also when that text cannot be used; null when none was set. */
        public fun getProxy(): String? = synchronized(_cly.lock) {
            L.v("[RequestQueue] Calling 'getProxy'")
            requestQueueProvider.getProxy()
        }

        /**
         * Sends every later request with [appKey]; the stored requests keep the key they were created with, see
         * [overwriteAppKeys] and [eraseWrongAppKeyRequests]. The new app gets the consent state. The change is not
         * stored: the next init uses the app key of its config. A null or empty key is ignored.
         */
        public fun changeAppKey(appKey: String?) {
            synchronized(_cly.lock) {
                L.i("[RequestQueue] changeAppKey, Calling changeAppKey")
                if (isLiveHandle("[RequestQueue] changeAppKey")) {
                    changeAppKeyInternal(appKey)
                }
            }
        }
    }

    internal companion object {
        const val APP_KEY_KEY = "app_key"
        const val HOUR_KEY = "hour"
        const val DOW_KEY = "dow"
        const val TZ_KEY = "tz"
        const val SDK_VERSION_KEY = "sdk_version"
        const val SDK_NAME_KEY = "sdk_name"
        const val DEVICE_ID_KEY = "device_id"
        const val OLD_DEVICE_ID_KEY = "old_device_id"
        const val CHECKSUM_KEY = "checksum"
        const val CHECKSUM_256_KEY = "checksum256"
    }
}

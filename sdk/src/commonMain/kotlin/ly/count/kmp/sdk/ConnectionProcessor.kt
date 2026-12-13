// Sends the stored requests to the Countly server, oldest first, deciding for each answer whether the
// request is done or must wait for the next try, and backing off a slow server. Also builds and sends
// the SDK's other requests: immediate requests that need an answer, preflight checks of a URL, and the
// connection test's probes.
package ly.count.kmp.sdk

import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.defaultForFilePath
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import ly.count.kmp.sdk.internal.json.JSONException
import ly.count.kmp.sdk.internal.json.JSONObject
import okio.Buffer
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import kotlin.concurrent.Volatile
import kotlin.coroutines.cancellation.CancellationException

/**
 * Works through the stored request queue of [storageProvider], one request at a time, until the queue is empty or
 * a request has to wait. Each request is sent with the client of the route in force in [routes] when it is built.
 */
internal class ConnectionProcessor(
    private val serverURL: String,
    internal val storageProvider: StorageProvider,
    private val deviceIdProvider: DeviceIdProvider,
    internal val configProvider: ConfigurationProvider,
    internal val requestInfoProvider: RequestInfoProvider,
    private val routes: Routes,
    private val requestHeaderCustomValues: Map<String, String>?,
    private val L: ModuleLog,
    internal var healthTracker: HealthTracker,
    private val backoffCallback: () -> Unit,
    private val internalRequestCallbacks: RequestCallbacks,
) {
    /** Collects how long each step of the queue takes, when set. */
    @Volatile
    internal var pcc: PerformanceCounterCollector? = null

    /** Tells when this processor has to stop, checked before each request; the queue that takes over the storage sets it. */
    @Volatile
    internal var stopRequested: (() -> Boolean)? = null

    /** Set by the queue that builds this processor, so that each request goes to the server URL in use when it is sent. */
    @Volatile
    internal var baseInfoProvider: BaseInfoProvider? = null

    /** Set by the queue that builds this processor: the time of its instance, on which the age of a request is told and a multipart boundary is made. */
    @Volatile
    internal var reportedTime: ReportedTime = ReportedTime()

    /** A request built and not yet sent, whether its body is gzip-compressed, and the client of the route it was built for. */
    internal class ServerRequest(val builder: HttpRequestBuilder, val compressed: Boolean, val client: HttpClient)

    /**
     * Builds the request carrying [requestData] to [customEndpoint], or to "/i" without one. Requests
     * with a crash, of 2 KB or more, with a picture, or while HTTP POST is forced go as POST, the
     * others as GET with the data in the query; both carry the checksum of the data and the salt. The request is
     * built for [route], the one in force unless given; a route whose proxy cannot be used throws.
     */
    internal fun buildServerRequest(requestData: String, customEndpoint: String?, route: Route = routes.current): ServerRequest {
        val client = clientOf(route)
        val urlEndpoint = customEndpoint ?: "/i"

        // determine whether or not request has a binary image file, if it has request will be sent as POST request
        val hasPicturePath = requestData.contains(PICTURE_PATH_KEY)
        val usingHttpPost = requestData.contains("&crash=") || requestData.length >= 2048 || requestInfoProvider.isHttpPostForced() || hasPicturePath

        var urlStr = serverUrlOn(route) + urlEndpoint
        var body = requestData

        if (usingHttpPost) {
            // for binary images, checksum will be calculated without url encoded value of the requestData
            // because they sent as form-data and server calculates it that way
            if (!hasPicturePath) {
                val checksum = UtilsNetworking.sha256Hash(requestData + requestInfoProvider.getRequestSalt(), L)
                body += "&checksum256=$checksum"
                L.v("[ConnectionProcessor] The following checksum was added:[$checksum]")
            }
        } else {
            urlStr += "?$requestData"
            val checksum = UtilsNetworking.sha256Hash(requestData + requestInfoProvider.getRequestSalt(), L)
            urlStr += "&checksum256=$checksum"
            L.v("[ConnectionProcessor] The following checksum was added:[$checksum]")
        }

        var compressedBody = ByteArray(0)
        if (usingHttpPost && !hasPicturePath && canCarryCompressionMarker(urlStr) && configProvider.getRequestCompressionEnabled()) {
            compressedBody = UtilsNetworking.gzipRequestBody(body, L)
            if (compressedBody.isNotEmpty()) {
                urlStr += "?$REQUEST_COMPRESSION_MARKER"
                L.d("[ConnectionProcessor] The request body is sent gzip-compressed, [${body.length}] -> [${compressedBody.size}] bytes")
            }
        }

        val builder = HttpRequestBuilder()
        setUrlWithQueryAsIs(builder, urlStr)
        builder.method = HttpMethod.Get
        applyTimeouts(builder)
        addCustomRequestHeaders(builder)

        L.v("[ConnectionProcessor] Has picturePath [$hasPicturePath]")

        if (hasPicturePath) {
            builder.method = HttpMethod.Post
            builder.setBody(multipartBody(requestData))
        } else if (usingHttpPost) {
            builder.method = HttpMethod.Post
            if (compressedBody.isNotEmpty()) {
                builder.setBody(ByteArrayContent(compressedBody, ContentType.Application.FormUrlEncoded))
            } else {
                builder.setBody(TextContent(body, ContentType.Application.FormUrlEncoded))
            }
        } else {
            L.v("[ConnectionProcessor] Using HTTP GET")
        }

        val approximateDataSize = urlStr.length + ((builder.body as? OutgoingContent)?.contentLength ?: 0L)
        L.v(
            "[ConnectionProcessor] Using HTTP POST: [$usingHttpPost] forced:[${requestInfoProvider.isHttpPostForced()}] length:[${requestData.length >= 2048}] crash:[${requestData.contains("&crash=")}]" +
                " | Approx data size: [$approximateDataSize B]",
        )
        return ServerRequest(builder, compressedBody.isNotEmpty(), client)
    }

    /** The client of [route]. A route without one has a proxy that cannot be used: its requests are not sent. */
    private fun clientOf(route: Route): HttpClient =
        checkNotNull(route.client) { "the proxy cannot be used, the request is not sent" }

    /**
     * Points [builder] at [url], whose query goes out byte for byte, as it was hashed. As parameters, Ktor would group a
     * repeated name with its first occurrence, merge names that differ only in case and drop an empty name, and the
     * checksum the server computes over the query would not match.
     */
    private fun setUrlWithQueryAsIs(builder: HttpRequestBuilder, url: String) {
        val queryStart = url.indexOf('?')
        if (queryStart < 0) {
            builder.url(url)
            return
        }
        builder.url(url.substring(0, queryStart))
        //Ktor writes a name without values as it is
        builder.url.encodedParameters.appendAll(url.substring(queryStart + 1), emptyList())
    }

    /**
     * Stops request compression when [request] sent a compressed body; called after its answer was not accepted
     */
    internal fun blockCompressionIfCompressed(request: ServerRequest) {
        if (request.compressed) {
            configProvider.blockRequestCompression()
        }
    }

    /**
     * Builds a HEAD request for [preflightData], a whole URL, that follows redirects, for the route in force; a
     * route whose proxy cannot be used throws.
     */
    internal fun buildPreflightRequest(preflightData: String): ServerRequest {
        val client = clientOf(routes.current)
        val builder = HttpRequestBuilder()
        builder.url(preflightData)
        builder.method = HttpMethod.Head
        applyTimeouts(builder)
        addCustomRequestHeaders(builder)
        L.v("[ConnectionProcessor] buildPreflightRequest, Approx data size: [${preflightData.length} B]")
        return ServerRequest(builder, false, client)
    }

    /**
     * Probes [url] with a parameterless GET that does not follow redirects, carrying the custom request headers when
     * [withCustomHeaders]. Connecting and each read wait at most [timeoutMs]; [handleResponse] gets the response while
     * its body is still unread. The probe is sent on [route], the one [url] was made for ([serverUrlOn]). A failure
     * to get a response is thrown, as is a route whose proxy cannot be used.
     */
    internal suspend fun probe(url: String, timeoutMs: Int, withCustomHeaders: Boolean, route: Route, handleResponse: suspend (HttpResponse) -> Unit) {
        val builder = HttpRequestBuilder()
        builder.url(url)
        builder.method = HttpMethod.Get
        builder.timeout {
            connectTimeoutMillis = timeoutMs.toLong()
            socketTimeoutMillis = timeoutMs.toLong()
        }
        if (withCustomHeaders) {
            addCustomRequestHeaders(builder)
        }

        //a redirect is graded as one, so it is not followed; the copy shares the engine, which closing it leaves open
        val probeClient = clientOf(route).config { followRedirects = false }
        try {
            onOpenClient { probeClient.prepareRequest(builder).execute { response -> handleResponse(response) } }
        } finally {
            probeClient.close()
        }
    }

    /** Sends [request] with the client it was built for and returns the server's answer. A failure to get one is thrown. */
    internal suspend fun send(request: ServerRequest): HttpResponseData = onOpenClient {
        val response = request.client.request(request.builder)
        HttpResponseData(response.status.value, response.bodyAsText())
    }

    /**
     * Runs [exchange], a request on a client of a route. A cancellation that is not the caller's own is thrown as a
     * failure to send, so that only the caller's cancellation ends the caller: the client of a route that was
     * replaced is closed, and refuses a request with a cancellation.
     */
    private suspend fun <T> onOpenClient(exchange: suspend () -> T): T = try {
        exchange()
    } catch (e: CancellationException) {
        currentCoroutineContext().ensureActive()
        throw IllegalStateException("the client refused the request, [${e.message}]", e)
    }

    /** Waits for each answer at most the request timeout of the SDK behavior settings. */
    private fun applyTimeouts(builder: HttpRequestBuilder) {
        val timeoutMillis = configProvider.getRequestTimeoutDurationMillis().toLong()
        builder.timeout {
            connectTimeoutMillis = timeoutMillis
            socketTimeoutMillis = timeoutMillis
        }
    }

    /**
     * Adds the custom request headers the developer configured, skipping entries without a name and
     * the ones the HTTP client does not let be set, which would make every request fail.
     */
    private fun addCustomRequestHeaders(builder: HttpRequestBuilder) {
        if (requestHeaderCustomValues == null) {
            return
        }

        L.v("[ConnectionProcessor] Adding [${requestHeaderCustomValues.size}] custom header fields")
        for ((key, value) in requestHeaderCustomValues) {
            if (key.isEmpty()) {
                continue
            }
            if (HttpHeaders.isUnsafe(key)) {
                L.w("[ConnectionProcessor] The custom header [$key] is left out, the HTTP client does not let it be set")
                continue
            }
            builder.headers.append(key, value)
        }
    }

    /**
     * The multipart form of a request with a picture: the picture file, then every parameter of
     * [requestData] decoded, then the checksum of the decoded data and the salt.
     */
    private fun multipartBody(requestData: String): OutgoingContent {
        val boundary = reportedTime.clockMs().toString(16) // Just generate some unique random value as the boundary
        val form = Buffer()
        for (param in requestData.split("&")) {
            if (param.isEmpty()) {
                continue
            }
            val name = param.substringBefore("=")
            val value = UtilsNetworking.urlDecodeString(param.substringAfter("=", ""))
            if (name == PICTURE_PATH_KEY) {
                addFileMultipart(form, value, boundary)
            }
            addTextMultipart(form, name, value, boundary)
        }
        addTextMultipart(form, "checksum256", UtilsNetworking.sha256Hash(UtilsNetworking.urlDecodeString(requestData) + requestInfoProvider.getRequestSalt(), L), boundary)
        // End of multipart/form-data.
        form.writeUtf8("--").writeUtf8(boundary).writeUtf8("--").writeUtf8(CRLF)
        return ByteArrayContent(form.readByteArray(), ContentType.MultiPart.FormData.withParameter("boundary", boundary))
    }

    private fun addTextMultipart(form: Buffer, name: String, value: String, boundary: String) {
        form.writeUtf8("--").writeUtf8(boundary).writeUtf8(CRLF)
        form.writeUtf8("Content-Disposition: form-data; name=\"").writeUtf8(name).writeUtf8("\"").writeUtf8(CRLF)
        form.writeUtf8(CRLF).writeUtf8(value).writeUtf8(CRLF)
    }

    /** Adds the file at [filePath], or nothing when it can not be read, so the rest of the request still goes. */
    private fun addFileMultipart(form: Buffer, filePath: String, boundary: String) {
        if (filePath.isEmpty()) {
            return
        }
        val path = filePath.toPath()
        val fileBytes = try {
            FileSystem.SYSTEM.read(path) { readByteArray() }
        } catch (e: Exception) {
            L.e("[ConnectionProcessor] The picture [$filePath] can not be read, it is left out of the request, [$e]")
            return
        }
        form.writeUtf8("--").writeUtf8(boundary).writeUtf8(CRLF)
        form.writeUtf8("Content-Disposition: form-data; name=\"file\"; filename=\"").writeUtf8(path.name).writeUtf8("\"").writeUtf8(CRLF)
        form.writeUtf8("Content-Type: ").writeUtf8(ContentType.defaultForFilePath(path.name).toString()).writeUtf8(CRLF)
        form.writeUtf8(CRLF).write(fileBytes).writeUtf8(CRLF)
    }

    /**
     * Works through the stored request queue, sending the requests in order. A request that the server
     * did not accept, or that could not be sent, stays first in the queue for the next run.
     */
    suspend fun run() {
        val wholeQueueStart = UtilsTime.getNanoTime()
        while (true) {
            L.setOwnTransportWork(false)
            val pccTsStartWholeQueue = UtilsTime.getNanoTime()

            if (stopRequested?.invoke() == true) {
                L.d("[ConnectionProcessor] run, asked to stop, leaving the remaining requests to the queue that took over")
                break
            }

            if (!configProvider.getNetworkingEnabled()) {
                L.w("[ConnectionProcessor] run, Networking config is disabled, request queue skipped")
                break
            }

            //read once for the request of this round, which is built for it and sent with its client
            val route = routes.current
            if (route.client == null) {
                L.i("[ConnectionProcessor] run, the proxy cannot be used, request queue skipped")
                break
            }

            //------------------------
            // get stored requests
            val storedRequests = storageProvider.getRequests()
            val storedRequestCount = storedRequests.size

            val msg = "[Connection Processor] Starting to run, there are [$storedRequestCount] requests stored"
            if (storedRequestCount == 0) {
                L.v(msg)
            } else {
                L.i(msg)
            }

            if (storedRequestCount == 0) {
                L.i("[ConnectionProcessor] No requests in the queue, request queue skipped")
                // currently no data to send, we are done for now
                internalRequestCallbacks[InternalRequestCallback.GLOBAL_RC_CALLBACK]?.onRQFinished()
                break
            }

            // get first request in a separate variable to modify and keep the original intact
            val originalRequest = storedRequests[0]
            //a rewrite of the queue since it was read leaves the request read out of date: the queue is read again
            if (!storageProvider.markRequestBeingSent(originalRequest)) {
                continue
            }
            var requestData = originalRequest

            //lines logged while sending a log batch are not gathered, or every tick would upload a batch about the last one
            val ownTransport = originalRequest.contains("&" + ModuleLog.transportMarker)
            L.setOwnTransportWork(ownTransport)
            pcc?.TrackCounterTimeNs("ConnectionProcessorRun_01_GetRequest", UtilsTime.getNanoTime() - pccTsStartWholeQueue)

            //------------------------
            val pccTsStartOldRCheck = UtilsTime.getNanoTime()
            L.i("[ConnectionProcessor] Checking if the request is older than:[${requestInfoProvider.getRequestDropAgeHours()}] hours")
            val isRequestOld = Utils.isRequestTooOld(requestData, requestInfoProvider.getRequestDropAgeHours(), reportedTime.clockMs(), "[ConnectionProcessor]", L)
            pcc?.TrackCounterTimeNs("ConnectionProcessorRun_02_NetworkOldReq", UtilsTime.getNanoTime() - pccTsStartOldRCheck)

            //------------------------
            val pccTsStartTempIdCheck = UtilsTime.getNanoTime()
            // temp ID checks
            val temporaryIdTag = "&device_id=" + DeviceId.temporaryCountlyDeviceId
            val containsTemporaryId = requestData.contains(temporaryIdTag)
            if (containsTemporaryId || deviceIdProvider.isTemporaryIdEnabled()) {
                //we are about to change ID to the temporary one or
                //the internally set id is the temporary one

                //abort and wait for exiting temporary mode
                L.i("[ConnectionProcessor] Temporary ID detected, stalling requests. tmp id tag:[$containsTemporaryId], temp ID set:[${deviceIdProvider.isTemporaryIdEnabled()}]")
                break
            }
            pcc?.TrackCounterTimeNs("ConnectionProcessorRun_03_NetworkTempID", UtilsTime.getNanoTime() - pccTsStartTempIdCheck)

            //------------------------
            val pccTsStartEndpointCheck = UtilsTime.getNanoTime()
            var customEndpoint: String? = null
            // checks if endPointOverrideTag exists in the eventData, and if so, extracts the endpoint and removes the tag from the evenData
            val (dataWithoutEndpoint, endpoint) = Utils.extractValueFromString(requestData, endPointOverrideTag, "&")
            if (endpoint != null) {
                requestData = dataWithoutEndpoint
                if (endpoint.isNotEmpty()) {
                    customEndpoint = endpoint
                }
                L.v("[ConnectionProcessor] Custom end point detected for the request:[$customEndpoint]")
            }

            val (dataWithoutCallback, callbackID) = Utils.extractValueFromString(requestData, "&callback_id=", "&")
            var requestCallback: InternalRequestCallback? = null
            if (callbackID != null) {
                requestData = dataWithoutCallback
                requestCallback = internalRequestCallbacks[callbackID]
                L.v("[ConnectionProcessor] run, Internal request callback detected for the request")
            }
            pcc?.TrackCounterTimeNs("ConnectionProcessorRun_04_NetworkCustomEndpoint", UtilsTime.getNanoTime() - pccTsStartEndpointCheck)

            //------------------------
            val pccTsStartRemainingRequests = UtilsTime.getNanoTime()
            // add the remaining request count
            requestData = requestData + "&rr=" + (storedRequestCount - 1)
            pcc?.TrackCounterTimeNs("ConnectionProcessorRun_06_remainingRequests", UtilsTime.getNanoTime() - pccTsStartRemainingRequests)

            //------------------------
            if (!(requestInfoProvider.isDeviceAppCrawler() && requestInfoProvider.ifShouldIgnoreCrawlers()) && !isRequestOld) {
                //continue with sending the request to the server
                val pccTsStartHandlingResponse: Long
                try {
                    val pccTsStartGetRequest = UtilsTime.getNanoTime()
                    val request = buildServerRequest(requestData, customEndpoint, route)
                    val setupServerRequestTime = UtilsTime.getNanoTime() - pccTsStartGetRequest
                    L.d("[ConnectionProcessor] run, TIMING Setup server request took:[${setupServerRequestTime / 1000000.0}] ms")
                    pcc?.TrackCounterTimeNs("ConnectionProcessorRun_07_SetupServerRequest", setupServerRequestTime)

                    val pccTsStartOnlyInternet = UtilsTime.getNanoTime()
                    //the mark belongs to this thread, and the coroutine may resume on another one after the send
                    L.setOwnTransportWork(false)
                    val response = send(request)
                    L.setOwnTransportWork(ownTransport)
                    val responseTime = UtilsTime.getNanoTime() - pccTsStartOnlyInternet
                    pcc?.TrackCounterTimeNs("ConnectionProcessorRun_08_NetworkOnlyInternet", responseTime)

                    pccTsStartHandlingResponse = UtilsTime.getNanoTime()
                    L.d("[Connection Processor] code:[${response.statusCode}], response:[${response.body}], response size:[${response.body.length} B], request: $requestData, url: ${serverUrlOn(route)}, Answer took:[${responseTime / 1000000.0}] ms")

                    if (isAccepted(response)) {
                        if (requestCallback != null) {
                            requestCallback.onRequestCompleted(null, true)
                            internalRequestCallbacks.remove(callbackID)
                        }

                        // successfully submitted event data to Count.ly server, so remove
                        // this one from the stored events collection
                        storageProvider.removeSentRequest(originalRequest)

                        if (configProvider.getBOMEnabled() && backoff(responseTime, storedRequestCount - 1, requestData)) {
                            backoffCallback()
                            break
                        }
                    } else {
                        if (requestCallback != null) {
                            requestCallback.onRequestCompleted(response.body, false)
                            internalRequestCallbacks.remove(callbackID)
                        }
                        blockCompressionIfCompressed(request)
                        // will retry later
                        // warning was logged above, stop processing, let next tick take care of retrying
                        healthTracker.logFailedNetworkRequest(response.statusCode, response.body) //notify the health tracker of the issue
                        healthTracker.saveState()
                        pcc?.TrackCounterTimeNs("ConnectionProcessorRun_12_FailedRequest", UtilsTime.getNanoTime() - pccTsStartWholeQueue)
                        break
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    L.setOwnTransportWork(ownTransport)
                    L.d("[ConnectionProcessor] Got exception while trying to submit request data: [$requestData] [$e]")
                    if (requestCallback != null) {
                        requestCallback.onRequestCompleted(e.message, false)
                        internalRequestCallbacks.remove(callbackID)
                    }
                    // if exception occurred, stop processing, let next tick take care of retrying
                    pcc?.TrackCounterTimeNs("ConnectionProcessorRun_11_NetworkWholeQueueException", UtilsTime.getNanoTime() - pccTsStartWholeQueue)
                    break
                }

                val handlingResponseTime = UtilsTime.getNanoTime() - pccTsStartHandlingResponse
                L.d("[ConnectionProcessor] run, TIMING Handling response took:[${handlingResponseTime / 1000000.0}] ms")
                pcc?.TrackCounterTimeNs("ConnectionProcessorRun_09_HandlingResponse", handlingResponseTime)
            } else {
                //device is identified as a app crawler and nothing is sent to the server
                if (isRequestOld) {
                    L.w("[ConnectionProcessor] request is too old, removing request $originalRequest")
                    healthTracker.recordLogCode("w330")
                } else {
                    L.i("[ConnectionProcessor] Device identified as an app crawler, removing request $originalRequest")
                }

                // Notify callback that request was dropped (not sent to server)
                if (requestCallback != null) {
                    val reason = if (isRequestOld) "Request too old" else "Device is app crawler"
                    requestCallback.onRequestCompleted(reason, false)
                    internalRequestCallbacks.remove(callbackID)
                }

                //remove stored data
                storageProvider.removeSentRequest(originalRequest)
            }

            pcc?.TrackCounterTimeNs("ConnectionProcessorRun_10_NetworkWholeQueue", UtilsTime.getNanoTime() - pccTsStartWholeQueue)
        }
        L.setOwnTransportWork(false)

        val wholeQueueTime = UtilsTime.getNanoTime() - wholeQueueStart
        L.v("[ConnectionProcessor] run, TIMING Whole queue took:[${wholeQueueTime / 1000000.0}] ms")
    }

    /**
     * True when the server accepted the request: a 2xx answer that is a JSON object with a "result".
     * Any other answer means the request is retried later.
     */
    private fun isAccepted(response: HttpResponseData): Boolean {
        val responseCode = response.statusCode
        if (responseCode in 200..299) {
            if (response.body.isEmpty()) {
                L.v("[ConnectionProcessor] Response was empty, will retry")
                return false
            }
            val jsonObject = try {
                JSONObject(response.body)
            } catch (ex: JSONException) {
                //failed to parse, so not a valid json
                L.d("[ConnectionProcessor] Failed to parse response [${response.body}].")
                null
            }
            if (jsonObject == null) {
                //received unparseable response, retrying
                L.v("[ConnectionProcessor] Response was a unknown, will retry")
                return false
            }
            if (jsonObject.has("result")) {
                //contains result entry
                L.v("[ConnectionProcessor] Response was a success")
                return true
            }
            L.v("[ConnectionProcessor] Response does not contain 'result', will retry")
            return false
        }
        if (responseCode in 300..399) {
            //assume redirect
            L.d("[ConnectionProcessor] Encountered redirect, will retry")
        } else if (responseCode == 400 || responseCode == 404) {
            L.d("[ConnectionProcessor] Bad request, will still retry")
        } else if (responseCode > 400) {
            //server down, try again later
            L.d("[ConnectionProcessor] Server is down, will retry")
        } else {
            L.d("[ConnectionProcessor] Bad response code, will retry")
        }
        return false
    }

    /**
     * Backoff mechanism to prevent flooding the server with requests when server is not able to respond
     * Needs 3 conditions to met:
     * - Request has a timestamp younger than 12 hrs
     * - The number of requests inside the queue is less than 10% of the max queue size
     * - The response time from the server is greater than or equal to ACCEPTED_TIMEOUT_SECONDS
     *
     * @param responseTimeNanos response time in nanoseconds
     * @param storedRequestCount number of requests in the queue
     * @param requestData request data
     * @return true if the backoff mechanism is triggered
     */
    private fun backoff(responseTimeNanos: Long, storedRequestCount: Int, requestData: String): Boolean {
        val responseTimeSeconds = responseTimeNanos / 1_000_000_000L
        var result = false

        if (responseTimeSeconds >= configProvider.getBOMAcceptedTimeoutSeconds()) {
            // FLAG 1
            if (storedRequestCount <= storageProvider.maxRequestQueueSize * configProvider.getBOMRQPercentage()) {
                // FLAG 2
                if (!Utils.isRequestTooOld(requestData, configProvider.getBOMRequestAge(), reportedTime.clockMs(), "[ConnectionProcessor] backoff", L)) {
                    // FLAG 3
                    result = true
                    healthTracker.logBackoffRequest()
                }
            }
        }

        if (!result) {
            healthTracker.logConsecutiveBackoffRequest()
        }

        return result
    }

    fun getServerURL(): String = baseInfoProvider?.getServerURL() ?: serverURL

    /** The route in force. What is sent outside the queue reads it once, for the URL of a request and for sending it. */
    internal fun routeInForce(): Route = routes.current

    /** Where a request on [route] goes: the onion URL of the server or its server URL, see [Route.urlToSendTo]. */
    internal fun serverUrlOn(route: Route): String = route.urlToSendTo(getServerURL(), baseInfoProvider?.getServerURLOnion())

    companion object {
        private const val CRLF = "\r\n"
        const val REQUEST_COMPRESSION_MARKER: String = "content_encoding=gzip"
        const val endPointOverrideTag: String = "&new_end_point="

        /** The request parameter with the path of a local picture file to upload as the user's picture. */
        const val PICTURE_PATH_KEY: String = "picturePath"

        /**
         * Tells whether a request to the given URL can be sent compressed: the compression marker has to be the only query
         * of the URL, so a request whose URL already has a query is sent plain
         *
         * @param url the URL the request goes to, before the marker is added
         * @return true when the URL has no query
         */
        fun canCarryCompressionMarker(url: String): Boolean = url.indexOf('?') == -1
    }
}

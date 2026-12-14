// Makes the SDK's immediate requests: sends one request outside the queue on a background scope and
// hands its answer, as a JSON object, to a callback.
package ly.count.kmp.sdk

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ly.count.kmp.sdk.internal.json.JSONException
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Sends an immediate request on [scope]. With [serialRequests], the requests sharing it are sent one
 * after another; without, side by side.
 */
internal class ImmediateRequestMaker(
    private val scope: CoroutineScope,
    private val serialRequests: Mutex? = null,
) : ImmediateRequestI {
    /**
     * Used for callback from async task
     */
    fun interface InternalImmediateRequestCallback {
        fun callback(checkResponse: JSONObject?)
    }

    override fun doWork(
        requestData: String,
        customEndpoint: String?,
        cp: ConnectionProcessor,
        requestShouldBeDelayed: Boolean,
        networkingIsEnabled: Boolean,
        callback: InternalImmediateRequestCallback,
        log: ModuleLog,
    ) {
        scope.launchImmediateRequest(serialRequests, "[ImmediateRequestMaker]", log) {
            val result = makeRequest(requestData, customEndpoint, cp, requestShouldBeDelayed, networkingIsEnabled, log)
            log.v("[ImmediateRequestMaker] onPostExecute")
            callback.callback(result)
        }
    }

    /** Sends the request and returns the server's answer, or null when there is none to use. */
    private suspend fun makeRequest(
        requestData: String,
        customEndpoint: String?,
        cp: ConnectionProcessor,
        requestShouldBeDelayed: Boolean,
        networkingIsEnabled: Boolean,
        L: ModuleLog,
    ): JSONObject? {
        if (!networkingIsEnabled) {
            L.d("[ImmediateRequestMaker] ImmediateRequestMaker, Networking config is disabled, request cancelled. Endpoint[$customEndpoint] request[$requestData]")
            return null
        }

        L.v("[ImmediateRequestMaker] Starting request")
        var request: ConnectionProcessor.ServerRequest? = null
        try {
            L.d("[ImmediateRequestMaker] delayed[$requestShouldBeDelayed] hasCallback[true] endpoint[$customEndpoint] request[$requestData] url[${cp.serverUrlOn(cp.routeInForce())}]")

            if (requestShouldBeDelayed) {
                //used in cases after something has to be done after a device id change
                L.v("[ImmediateRequestMaker] request should be delayed, waiting for 0.5 seconds")
                delay(500)
            }

            request = cp.buildServerRequest(requestData, customEndpoint)
            val response = cp.send(request)

            if (response.statusCode >= 400) {
                L.d("[ImmediateRequestMaker] Encountered problem while making a immediate server request, :[${response.body}]")
                cp.blockCompressionIfCompressed(request)
                return null
            }

            L.d("[ImmediateRequestMaker] Received the following response, :[${response.body}]")
            // we check if the result was a json array or json object and convert the array into an object if necessary
            val firstChar = response.body.trim().firstOrNull() ?: throw JSONException("The answer is empty")
            if (firstChar == '[') {
                return JSONObject("{\"jsonArray\":${response.body}}")
            }
            return JSONObject(response.body)
        } catch (e: JSONException) {
            L.d("[ImmediateRequestMaker] Received an answer that is empty or not JSON while making a immediate server request, [$e]")
            request?.let { cp.blockCompressionIfCompressed(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            L.d("[ImmediateRequestMaker] Received exception while making a immediate server request, [$e]")
        }

        L.v("[ImmediateRequestMaker] Finished request")
        return null
    }
}

/**
 * Launches the [work] of an immediate request on this scope: under [serialRequests] when it is set, so
 * that requests sharing it run one after another, and otherwise right away.
 */
internal fun CoroutineScope.launchImmediateRequest(serialRequests: Mutex?, logTag: String, log: ModuleLog, work: suspend () -> Unit) {
    if (serialRequests != null) {
        log.d("$logTag Using serial executor")
        launch { serialRequests.withLock { work() } }
    } else {
        log.d("$logTag Using parallel executor")
        launch { work() }
    }
}

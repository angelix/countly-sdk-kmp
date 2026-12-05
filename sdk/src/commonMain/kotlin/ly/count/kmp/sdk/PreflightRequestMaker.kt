// Checks that a URL can be reached before the SDK sends the user to it: a HEAD request whose success
// or redirect counts as reachable.
package ly.count.kmp.sdk

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.sync.Mutex
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Checks on [scope] that the URL given as the request data answers. The callback gets an empty
 * object when it does and null when it does not. With [serialRequests], the requests sharing it are
 * sent one after another.
 */
internal class PreflightRequestMaker(
    private val scope: CoroutineScope,
    private val serialRequests: Mutex? = null,
) : ImmediateRequestI {
    override fun doWork(
        requestData: String,
        customEndpoint: String?,
        cp: ConnectionProcessor,
        requestShouldBeDelayed: Boolean,
        networkingIsEnabled: Boolean,
        callback: ImmediateRequestMaker.InternalImmediateRequestCallback,
        log: ModuleLog,
    ) {
        scope.launchImmediateRequest(serialRequests, "[PreflightRequestMaker]", log) {
            val result = doPreflightRequest(requestData, cp, log)
            log.v("[PreflightRequestMaker] onPostExecute")
            callback.callback(if (result) JSONObject() else null)
        }
    }

    /** Returns true when [urlRequest] answered with a success or a redirect. */
    private suspend fun doPreflightRequest(urlRequest: String, cp: ConnectionProcessor, L: ModuleLog): Boolean {
        L.v("[PreflightRequestMaker] doPreflightRequest, Starting preflight request")
        try {
            val response = cp.send(cp.buildPreflightRequest(urlRequest))
            L.v("[PreflightRequestMaker] doPreflightRequest, Preflight request finished, response code: ${response.statusCode}")
            return response.statusCode in 200..399
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            L.e("[PreflightRequestMaker] doPreflightRequest, Received exception while making a immediate server request", e)
        }
        L.v("[PreflightRequestMaker] doPreflightRequest, Finished request")
        return false
    }
}

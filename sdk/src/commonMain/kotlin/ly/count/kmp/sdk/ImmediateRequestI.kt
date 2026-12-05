// A request the SDK sends outside the request queue because it needs the answer, such as a remote
// config download or a check that a URL can be reached.
package ly.count.kmp.sdk

/** Sends one request outside the queue and passes its answer to a callback. */
internal fun interface ImmediateRequestI {
    fun doWork(
        requestData: String,
        customEndpoint: String?,
        cp: ConnectionProcessor,
        requestShouldBeDelayed: Boolean,
        networkingIsEnabled: Boolean,
        callback: ImmediateRequestMaker.InternalImmediateRequestCallback,
        log: ModuleLog,
    )
}

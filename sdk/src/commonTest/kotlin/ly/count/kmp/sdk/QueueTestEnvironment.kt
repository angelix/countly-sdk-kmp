// What the request queue tests share: a queue set up the way an initialized SDK instance sets up its
// own, on a real store and a stand-in server that both run on one test dispatcher, with every log line
// recorded so tests can check what the queue reported. The queue's processors run in a scope of their
// own on that dispatcher, as foreground work, so advanceUntilIdle() runs them to the end.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher

internal class QueueTestEnvironment(explicitStorageMode: Boolean = false) {
    /** Runs the queue's processors and the server's answers; pass it to runTest. */
    val dispatcher = StandardTestDispatcher()

    /** Where the queues start their processors, as an SDK instance's scope; [close] cancels it. */
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val server = TestServer(dispatcher)

    private val logLock = SynchronizedObject()
    private val lines = mutableListOf<Pair<ModuleLog.LogLevel, String>>()
    val log = ModuleLog().apply { SetListener { message, level -> synchronized(logLock) { lines += level to message } } }

    /** The routes of the environment's queues, without a proxy, to [server]. */
    val routes = routesTo(server.engine, log)

    val storage = InMemoryKeyValueStorage()
    val store = CountlyStore(storage, log, explicitStorageMode)
    val consent = FixedConsentProvider()
    val configProvider = DefaultsConfigurationProvider()
    val requestInfo = FixedRequestInfoProvider()
    val baseInfo = FixedBaseInfoProvider(APP_KEY, SERVER_URL)
    val instanceState = FixedInstanceStateProvider()
    val deviceIdProvider = FixedDeviceIdProvider(DEVICE_ID)
    val deviceInfo = DeviceInfo(null, TestMetricProvider())

    /** The log lines written so far, in order. */
    val logLines: List<Pair<ModuleLog.LogLevel, String>>
        get() = synchronized(logLock) { lines.toList() }

    /** A queue that starts its processors on [scope] and sends on [routes], with every provider of this environment. */
    fun queue(routes: Routes = this.routes): ConnectionQueue = ConnectionQueue(scope, routes).apply {
        L = log
        storageProvider = store
        baseInfoProvider = baseInfo
        configProvider = this@QueueTestEnvironment.configProvider
        requestInfoProvider = requestInfo
        consentProvider = consent
        deviceInfo = this@QueueTestEnvironment.deviceInfo
        instanceStateProvider = instanceState
        healthTracker = HealthCheckCounter(store, log)
        setDeviceId(deviceIdProvider)
    }

    /** The parameters of each stored request, decoded, oldest first. */
    fun storedParams(): List<Map<String, String>> = store.getRequests().map(TestUtils::requestParams)

    fun close() {
        scope.cancel()
        routes.close()
    }

    companion object {
        const val APP_KEY = "abcDeFgHiJkLmNoPQRstuVWxyz"
        const val SERVER_URL = "http://countly.coupons.com"
        const val DEVICE_ID = "1234"
    }
}

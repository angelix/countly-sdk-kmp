// The routes of tests that build a request queue or a connection processor by hand, as an SDK instance builds its
// own for an engine it was handed: without a proxy, on a stand-in server's engine.
package ly.count.kmp.sdk

import io.ktor.client.engine.HttpClientEngine

/** Routes without a proxy whose requests reach [engine]. Closing them leaves the engine open, for its owner to close. */
internal fun routesTo(engine: HttpClientEngine, log: ModuleLog = ModuleLog()): Routes =
    Routes(HttpClientSettings(30_000), { engine }, closesEngines = false, null, false, log)

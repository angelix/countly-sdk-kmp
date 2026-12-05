// The HTTP engine of iOS: Ktor's Darwin engine, which sends through NSURLSession.
package ly.count.kmp.sdk

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin

internal actual fun createPlatformHttpEngine(settings: HttpClientSettings): HttpClientEngine = Darwin.create()

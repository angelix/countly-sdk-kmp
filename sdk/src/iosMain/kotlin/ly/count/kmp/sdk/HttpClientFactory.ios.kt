// The HTTP engine of iOS: Ktor's Darwin engine, which sends through NSURLSession and, when the instance has pins,
// answers its server trust challenges through them.
package ly.count.kmp.sdk

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.convert

internal actual fun createPlatformHttpEngine(settings: HttpClientSettings): HttpClientEngine = Darwin.create {
    val pins = settings.pins
    if (pins != null) {
        val evaluator = ServerTrustEvaluator(pins)
        // The disposition is a platform-width integer: Ktor's code shared across Apple targets of both widths types it
        // as Int, the iOS targets as Long, so it is passed on as whichever type the handler takes.
        handleChallenge { _, _, challenge, completionHandler ->
            evaluator.handleChallenge(challenge) { disposition, credential -> completionHandler(disposition.convert(), credential) }
        }
    }
}

// The HTTP engine of iOS: Ktor's Darwin engine, which sends through NSURLSession and, when the instance has pins,
// answers its server trust challenges through them.
package ly.count.kmp.sdk

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin

internal actual fun createPlatformHttpEngine(settings: HttpClientSettings): HttpClientEngine = Darwin.create {
    val pins = settings.pins
    if (pins != null) {
        val evaluator = ServerTrustEvaluator(pins)
        handleChallenge { _, _, challenge, completionHandler -> evaluator.handleChallenge(challenge, completionHandler) }
    }
}

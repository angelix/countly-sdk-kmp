// Checks that iOS sends its requests through Ktor's Darwin engine, which uses NSURLSession.
package ly.count.kmp.sdk

import io.ktor.client.engine.darwin.DarwinClientEngineConfig
import kotlin.test.Test
import kotlin.test.assertIs

class PlatformHttpEngineTest {
    @Test
    fun engineIsDarwin() {
        createPlatformHttpEngine(HttpClientSettings(30_000)).use { assertIs<DarwinClientEngineConfig>(it.config) }
    }
}

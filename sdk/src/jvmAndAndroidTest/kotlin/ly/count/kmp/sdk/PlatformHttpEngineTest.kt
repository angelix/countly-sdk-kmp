// Checks that the JVM and Android targets send their requests through Ktor's OkHttp engine.
package ly.count.kmp.sdk

import io.ktor.client.engine.okhttp.OkHttpConfig
import kotlin.test.Test
import kotlin.test.assertIs

class PlatformHttpEngineTest {
    @Test
    fun engineIsOkHttp() {
        createPlatformHttpEngine(HttpClientSettings(30_000)).use { assertIs<OkHttpConfig>(it.config) }
    }
}

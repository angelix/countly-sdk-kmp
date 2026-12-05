// The HTTP engine of Android and the JVM: Ktor's OkHttp engine.
package ly.count.kmp.sdk

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp

internal actual fun createPlatformHttpEngine(settings: HttpClientSettings): HttpClientEngine = OkHttp.create()

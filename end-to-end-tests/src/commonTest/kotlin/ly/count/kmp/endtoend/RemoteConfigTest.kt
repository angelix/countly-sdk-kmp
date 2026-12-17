// The values the server's remote config holds reach the app.
package ly.count.kmp.endtoend

import ly.count.kmp.sdk.RequestResult
import kotlin.test.Test
import kotlin.test.assertEquals

class RemoteConfigTest : EndToEndTest() {
    @Test
    fun download_givesTheServersValue() = endToEnd { app ->
        app.addRemoteConfig("greeting", "γειά & χαρά")
        start(app)

        val result = countly.remoteConfig().downloadAllKeys()

        assertEquals(RequestResult.Success, result.requestResult, "error: ${result.error}")
        assertEquals("γειά & χαρά", countly.remoteConfig().getValue("greeting").value)
    }
}

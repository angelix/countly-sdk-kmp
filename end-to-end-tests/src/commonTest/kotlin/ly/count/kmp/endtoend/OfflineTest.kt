// What an app records while the server can not be reached is kept, and reaches the server once, after the app's next start.
package ly.count.kmp.endtoend

import kotlin.test.Test
import kotlin.test.assertEquals

class OfflineTest : EndToEndTest() {
    @Test
    fun recordedWhileOffline_arrivesOnceAfterTheNextStart() = endToEnd { app ->
        //no server listens at port 1
        start(app, serverUrl = "http://localhost:1")
        countly.sessions().beginSession()
        countly.events().recordEvent("offline", mapOf("attempt" to 1), 1, 2.5)
        countly.stop()

        start(app)
        //without this the stored requests wait for the SDK's timer, which ticks once a minute
        countly.requestQueue().attemptToSendStoredRequests()

        awaitEquals(EventTotal(count = 1, sum = 2.5), "event recorded offline") { app.eventTotal("offline") }
        awaitRequest(app, "begin_session")
        assertEquals(1, app.loggedEvents("offline").size)
    }
}

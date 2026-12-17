// A change of the device ID makes one user of two on the server, or keeps them apart, as the app asks.
package ly.count.kmp.endtoend

import kotlin.test.Test

class DeviceIdTest : EndToEndTest() {
    /** The device ID and the session count of each user the server has. */
    private suspend fun sessionsByDeviceId(app: ServerApp): Map<String, String?> =
        app.users().associate { it.text("did") to it["sc"]?.toString() }

    @Test
    fun changeWithMerge_keepsTheUser() = endToEnd { app ->
        start(app, deviceId = "anonymous")
        countly.sessions().beginSession()
        awaitEquals(mapOf("anonymous" to "1"), "users") { sessionsByDeviceId(app) }

        countly.deviceId().changeWithMerge("user-42")

        awaitEquals(mapOf("user-42" to "1"), "users") { sessionsByDeviceId(app) }
    }

    @Test
    fun changeWithoutMerge_startsAnotherUser() = endToEnd { app ->
        start(app, deviceId = "user-42")
        countly.sessions().beginSession()
        awaitEquals(mapOf("user-42" to "1"), "users") { sessionsByDeviceId(app) }

        //the app runs its sessions itself, so it ends the one of the first user
        countly.sessions().endSession()
        countly.deviceId().changeWithoutMerge("guest")
        countly.sessions().beginSession()

        awaitEquals(mapOf("user-42" to "1", "guest" to "1"), "users") { sessionsByDeviceId(app) }
    }
}

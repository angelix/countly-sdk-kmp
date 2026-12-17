// What an app records reaches the server as it was recorded, and the server counts it: sessions, events, views, crashes,
// user profiles and performance traces. The Community Edition has no user profiles and no performance monitoring, so of
// those two the test sees that they arrived and can be read.
package ly.count.kmp.endtoend

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecordedDataTest : EndToEndTest() {
    override val expectedProblems = setOf(
        "Plugin that processes this information is not enabled: users",
        "Plugin that processes this information is not enabled: performance-monitoring",
    )

    @Test
    fun session_isCountedForTheUser() = endToEnd { app ->
        start(app, deviceId = "a device")

        countly.sessions().beginSession()
        countly.sessions().endSession()

        awaitRequest(app, "end_session")
        val begin = awaitRequest(app, "begin_session")
        assertEquals("kmp-native-jvm", begin.parameters["sdk_name"])
        val user = await("user with a session", { app.users() }) { users -> users.any { "sc" in it } }.single()
        assertEquals("a device", user.text("did"))
        assertEquals("1", user.text("sc"))
    }

    /** The text goes through the SDK's encoding and the server's decoding, and each character has a meaning in one. */
    @Test
    fun event_keepsItsTextAndNumbers() = endToEnd { app ->
        val text = "café & más = 100% + 日本 \"quoted\" <b> it's &amp; #1 ; 🙂"
        start(app)

        countly.events().recordEvent("purchase", mapOf("item" to text, "tier" to 2, "trial" to true), 2, 9.99)
        countly.events().recordEvent("purchase", mapOf("item" to "other"), 3, 0.01)

        awaitEquals(EventTotal(count = 5, sum = 10.0), "total of purchases") { app.eventTotal("purchase") }
        val segmentation = app.loggedEvents("purchase").map { it.getValue("segmentation").jsonObject }
        assertEquals(2, segmentation.size)
        assertEquals(text, segmentation[0].text("item"))
        assertEquals("2", segmentation[0].text("tier"))
        assertEquals("true", segmentation[0].text("trial"))
    }

    @Test
    fun views_areCountedByTheirNames() = endToEnd { app ->
        start(app)

        countly.views().startView("Home")
        countly.views().stopViewWithName("Home")
        countly.views().startView("Settings")
        countly.views().stopViewWithName("Settings")
        countly.views().startView("Home")
        countly.views().stopViewWithName("Home")

        awaitEquals(mapOf("Home" to 2, "Settings" to 1), "views") { app.viewCounts() }
    }

    @Test
    fun crash_isCountedWithItsStackTrace() = endToEnd { app ->
        start(app)

        countly.crashes().addCrashBreadcrumb("checkout opened")
        countly.crashes().recordHandledException(IllegalStateException("The cart is empty"), mapOf("cart" to "empty"))

        val counts = await("crash", { app.crashCounts() }) { it["total"]?.jsonPrimitive?.int == 1 }
        assertEquals(1, counts.getValue("nonfatal").jsonPrimitive.int)
        val crash = awaitRequest(app, "crash").json("crash").jsonObject
        assertTrue("IllegalStateException: The cart is empty" in crash.text("_error"), crash.text("_error"))
        assertTrue("checkout opened" in crash.text("_logs"), crash.text("_logs"))
        assertEquals("empty", crash.getValue("_custom").jsonObject.text("cart"))
    }

    @Test
    fun userProfile_arrives() = endToEnd { app ->
        start(app)

        countly.userProfile().setProperties(mapOf("name" to "Zoë & Co", "plan" to "pro"))
        countly.userProfile().save()

        val details = awaitRequest(app, "user_details").json("user_details").jsonObject
        assertEquals("Zoë & Co", details.text("name"))
        assertEquals("pro", details.getValue("custom").jsonObject.text("plan"))
    }

    @Test
    fun trace_arrives() = endToEnd { app ->
        start(app)

        countly.apm().startTrace("image_processing")
        countly.apm().endTrace("image_processing", mapOf("images" to 12))

        val trace = Json.parseToJsonElement(awaitRequest(app, "apm").parameters.getValue("apm")).jsonObject
        assertEquals("image_processing", trace.text("name"))
        assertEquals("12", trace.getValue("apm_metrics").jsonObject.text("images"))
    }
}

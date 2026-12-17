// With consent required, the server gets what the user agreed to and nothing else.
package ly.count.kmp.endtoend

import kotlinx.serialization.json.jsonObject
import ly.count.kmp.sdk.Countly
import kotlin.test.Test
import kotlin.test.assertEquals

class ConsentTest : EndToEndTest() {
    @Test
    fun onlyWhatTheUserAgreedTo_reachesTheServer() = endToEnd { app ->
        start(app) { setRequiresConsent(true) }

        countly.events().recordEvent("before consent")
        countly.consent().giveConsent(listOf(Countly.CountlyFeatureNames.events))
        countly.events().recordEvent("with consent")
        countly.crashes().recordHandledException(IllegalStateException("No consent for crashes"))
        countly.consent().removeConsent(listOf(Countly.CountlyFeatureNames.events))
        countly.events().recordEvent("after consent")

        val changes = await("removed consent", { app.requests().filter { "consent" in it.parameters } }) { changes ->
            changes.lastOrNull()?.json("consent")?.jsonObject?.text("events") == "false" && changes.size > 1
        }
        assertEquals(listOf("true", "false"), changes.map { it.json("consent").jsonObject.text("events") }.takeLast(2))
        awaitEquals(EventTotal(count = 1, sum = 0.0), "event with consent") { app.eventTotal("with consent") }
        assertEquals(emptyList(), app.loggedEvents("before consent") + app.loggedEvents("after consent"))
        assertEquals(emptyList(), app.requests().filter { "crash" in it.parameters })
    }
}

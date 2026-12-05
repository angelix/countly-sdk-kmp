// Tests for the IDs events carry: each event's own ID, the ID of the custom event before it, and the IDs of the
// current and previous views. Ported from the Countly Android SDK's ScenarioEventIDTests, with the event IDs taken
// from a generator the test gives; upstream's two scenarios start views and come with the views module, and the
// scenario here records events alone.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScenarioEventIDTests {
    private var idxE = 0
    private val idE = TestUtils.eventIDVals //event ID's
    private val eKeys = TestUtils.eKeys //event keys

    /**
     * Checks the IDs of the event [eventKey] in [store]. Events are looked up by key: the store lists them by
     * timestamp, and when more than ten timestamps are taken within a millisecond, a later event can get an earlier
     * one.
     */
    private fun assertIDs(store: CountlyStore, eventKey: String, eventID: String, currentViewID: String?, previousViewID: String?, previousEventID: String?) {
        val event = store.getEventList().single { it.key == eventKey }
        assertEquals(eventID, event.id)
        assertEquals(currentViewID, event.cvid)
        assertEquals(previousViewID, event.pvid)
        assertEquals(previousEventID, event.peid)
    }

    /**
     * Custom events chain the ID of the custom event before them; internal events neither carry nor change it. An
     * event ID given by the SDK's own module is used as given, and an empty one is replaced by a generated ID.
     */
    @Test
    fun eventIDScenario_withoutViews() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.safeEventIDGenerator = SafeIDGenerator { idE[idxE++] }
        val countly = Countly().init(config)
        val log = LogRecorder()
        countly.L.SetListener(log)
        val store = countly.countlyStore!!

        //no events initially
        assertEquals(0, store.getEventQueueSize())

        //custom event 1
        countly.events().recordEvent(eKeys[0])
        assertIDs(store, eKeys[0], idE[0], "", null, "")

        //internal event
        countly.events().recordEvent(InternalEvents.actionEventKey)
        assertIDs(store, InternalEvents.actionEventKey, idE[1], "", null, null)

        //custom event 2
        countly.events().recordEvent(eKeys[1])
        assertIDs(store, eKeys[1], idE[2], "", null, idE[0])

        //a view event carries the previous view's ID instead of the current one's
        countly.events().recordEvent(InternalEvents.viewEventKey, TestUtils.map("name", "a", "visit", 1))
        assertIDs(store, InternalEvents.viewEventKey, idE[3], null, "", null)

        //an ID given by a module is used as given
        countly.config!!.eventProvider!!.recordEventInternal(eKeys[2], null, 1, 0.0, 0.0, null, "given_id")
        assertIDs(store, eKeys[2], "given_id", "", null, idE[2])

        //an empty one is replaced by a generated ID
        countly.config!!.eventProvider!!.recordEventInternal(eKeys[3], null, 1, 0.0, 0.0, null, "")
        assertIDs(store, eKeys[3], idE[4], "", null, "given_id")
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleEvents] provided event ID override value is empty. Will generate a new one."))

        assertEquals(6, store.getEventQueueSize())
        countly.halt()
    }
}

// Tests for the IDs events carry: each event's own ID, the ID of the custom event before it, and the IDs of the
// current and previous views. Ported from the Countly Android SDK's ScenarioEventIDTests, with the event and view IDs
// taken from generators the test gives, and the events read from the event queue in place of upstream's mocked one.
// The queue lists the events by timestamp, and more than ten timestamps taken within one millisecond can give a later
// event an earlier one, so the events are found by what they are, not by where they are in the queue. The scenario of
// automatic views needs the activities' names, which only Android reports, so it is AutomaticViewTrackingTest's.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ScenarioEventIDTests {
    private var idxE = 0
    private var idxV = 0
    private val idE = TestUtils.eventIDVals //event ID's
    private val idV = TestUtils.viewIDVals //view ID's
    private val vNames = arrayOf("a", "b", "c") //view names
    private val eKeys = TestUtils.eKeys //event keys


    /**
     * Making sure that the ID's are linked together in a manual view scenario
     */
    @Test
    fun eventIDScenario_manualViews() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.enableAutomaticViewShortNames()
        config.safeViewIDGenerator = SafeIDGenerator { idV[idxV++] }
        config.safeEventIDGenerator = SafeIDGenerator { idE[idxE++] }
        val countly = Countly().init(config)
        val store = countly.countlyStore!!

        //no events initially
        assertEquals(0, store.getEventQueueSize())

        //view A
        countly.views().startAutoStoppedView(vNames[0])
        assertEquals(1, store.getEventQueueSize())
        assertIDs(store, InternalEvents.viewEventKey, idV[0], null, "", null, viewStart = true)

        //view B
        countly.views().startAutoStoppedView(vNames[1])
        assertEquals(3, store.getEventQueueSize())
        assertIDs(store, InternalEvents.viewEventKey, idV[0], null, "", null, viewStart = false)
        assertIDs(store, InternalEvents.viewEventKey, idV[1], null, idV[0], null, viewStart = true)

        //custom event 1
        countly.events().recordEvent(eKeys[0])
        assertEquals(4, store.getEventQueueSize())
        assertIDs(store, eKeys[0], idE[0], idV[1], null, "")

        //view C
        countly.views().startAutoStoppedView(vNames[2])
        assertEquals(6, store.getEventQueueSize())
        assertIDs(store, InternalEvents.viewEventKey, idV[1], null, idV[0], null, viewStart = false)
        assertIDs(store, InternalEvents.viewEventKey, idV[2], null, idV[1], null, viewStart = true)

        //internal event
        countly.events().recordEvent(InternalEvents.actionEventKey)
        assertEquals(7, store.getEventQueueSize())
        assertIDs(store, InternalEvents.actionEventKey, idE[1], idV[2], null, null)

        //custom event 2
        countly.events().recordEvent(eKeys[1])
        assertEquals(8, store.getEventQueueSize())
        assertIDs(store, eKeys[1], idE[2], idV[2], null, idE[0])
        countly.halt()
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

    internal companion object {
        /**
         * Checks the IDs of the event [eventKey] in [store]: of the one view event with [eventID] that is a view's
         * start when [viewStart] is true and its end when it is false, else of the one event with the key.
         */
        fun assertIDs(store: CountlyStore, eventKey: String, eventID: String, currentViewID: String?, previousViewID: String?, previousEventID: String?, viewStart: Boolean? = null) {
            val events = store.getEventList()
            val event = events.singleOrNull {
                it.key == eventKey && (viewStart == null || (it.id == eventID && it.segmentation?.containsKey("visit") == viewStart))
            }
            assertNotNull(event, "no single $eventKey $eventID in ${events.map { "${it.key} ${it.id}" }}")
            assertEquals(eventID, event.id)
            assertEquals(currentViewID, event.cvid)
            assertEquals(previousViewID, event.pvid)
            assertEquals(previousEventID, event.peid)
        }
    }
}

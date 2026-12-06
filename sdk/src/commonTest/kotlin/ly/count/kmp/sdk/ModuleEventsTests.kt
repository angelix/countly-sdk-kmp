// Tests for recording events: each overload of the public calls, timed events, the consent each event needs, which
// internal events send the event queue at once, the internal limits and the supported segmentation values, visibility
// tracking, the view IDs events carry and the previous event's name. Ported from the Countly Android SDK's
// ModuleEventsTests: where upstream verified calls on a mocked event provider or event queue, these read the events the
// store holds and the requests it queues. The companion's checks of a recorded event are shared with the tests of the
// modules that record events of their own.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleEventsTests {
    private val eventKey = "asdf"

    /** The wall clock and monotonic clock of every test, standing still until a test moves them. */
    private val clock = TestClock(1_700_000_000_000L)

    @AfterTest
    fun restoreTime() {
        restoreSystemTime()
    }

    /** An instance on the base config with [configure] applied, reading [clock]. */
    private fun TestScope.initCountly(configure: CountlyConfig.() -> Unit = {}): Countly {
        clock.install()
        val config = TestUtils.createBaseConfig(testScheduler)
        config.configure()
        return Countly().init(config)
    }

    /** An instance whose event queue is sent as one request per event, with the server's [settings] in use. */
    private fun TestScope.initWithServerSettings(settings: ServerConfigBuilder): Countly {
        clock.install()
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = settings.build())
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).setEventQueueSizeToSend(1))
        runCurrent()
        return countly
    }

    /** The only event [countly]'s event queue holds. */
    private fun storedEvent(countly: Countly): Event = countly.countlyStore!!.getEventList().single()

    /** Checks the key, segmentation, count, sum and duration of [event]. */
    private fun assertEvent(event: Event, key: String, segmentation: Map<String, Any>?, count: Int, sum: Double, dur: Double) {
        assertEquals(key, event.key)
        assertEquals(segmentation, event.segmentation)
        assertEquals(count, event.count)
        assertEquals(sum, event.sum)
        assertEquals(dur, event.dur)
    }

    /** Checks that [event] happened at [clock]'s current moment, by its timestamp, hour and day of week. */
    private fun assertRecordedNow(event: Event) {
        //the SDK hands out unique timestamps, so an event recorded at a standing clock can be a few milliseconds on
        assertTrue(event.timestamp in clock.nowMs until clock.nowMs + 20, "timestamp [${event.timestamp}] for a clock at [${clock.nowMs}]")
        assertSameInstant(UtilsTime.Instant.get(event.timestamp), event)
    }

    /** Checks that [event] happened at [instant]. */
    private fun assertSameInstant(instant: UtilsTime.Instant, event: Event) {
        assertEquals(instant.timestampMs, event.timestamp)
        assertEquals(instant.hour, event.hour)
        assertEquals(instant.dow, event.dow)
    }

    /** Checks that [event] happened when [timedEvent] started. */
    private fun assertStartedWith(timedEvent: Event, event: Event) {
        assertEquals(timedEvent.timestamp, event.timestamp)
        assertEquals(timedEvent.hour, event.hour)
        assertEquals(timedEvent.dow, event.dow)
    }

    @Test
    fun recordEvent_1() = runCountlyTest {
        val countly = initCountly()
        countly.events().recordEvent(eventKey)

        val event = storedEvent(countly)
        assertEvent(event, eventKey, null, 1, 0.0, 0.0)
        assertRecordedNow(event)
        countly.halt()
    }

    @Test
    fun recordEvent_2() = runCountlyTest {
        val countly = initCountly()
        countly.events().recordEvent(eventKey, 657)

        val event = storedEvent(countly)
        assertEvent(event, eventKey, null, 657, 0.0, 0.0)
        assertRecordedNow(event)
        countly.halt()
    }

    @Test
    fun recordEvent_3() = runCountlyTest {
        val countly = initCountly()
        countly.events().recordEvent(eventKey, 657, 884.213)

        val event = storedEvent(countly)
        assertEvent(event, eventKey, null, 657, 884.213, 0.0)
        assertRecordedNow(event)
        countly.halt()
    }

    @Test
    fun recordEvent_4() = runCountlyTest {
        eventWithSegmentation(null, null, null, null)
    }

    @Test
    fun recordEvent_5() = runCountlyTest {
        eventWithSegmentation(3456, null, null, null)
    }

    @Test
    fun recordEvent_6() = runCountlyTest {
        eventWithSegmentation(7583, 39457.123, null, null)
    }

    @Test
    fun recordEvent_7() = runCountlyTest {
        eventWithSegmentation(1245, 443.76, 985.33, null)
    }

    @Test
    fun recordPastEvent_1() = runCountlyTest {
        eventWithSegmentation(null, null, null, 1579463653876L)
    }

    @Test
    fun recordPastEvent_2() = runCountlyTest {
        eventWithSegmentation(76355, 576334.33, 85664.64, 1579463653876L)
    }

    /**
     * Records [eventKey] with a segmentation through the overload the given values pick, and checks the stored event:
     * the unsupported value is left out, and the event happened now, or at [timestamp] for a past event.
     */
    private fun TestScope.eventWithSegmentation(count: Int?, sum: Double?, dur: Double?, timestamp: Long?) {
        val countly = initCountly()
        val segmUsed = TestUtils.map("aa", "dd", "aa1", "dda", "1", 1234, "2", 1234.55, "3", true, "4", 45.4f, "41", Any())

        val events = countly.events()
        when {
            timestamp == null && count == null -> events.recordEvent(eventKey, segmUsed)
            timestamp == null && sum == null -> events.recordEvent(eventKey, segmUsed, count!!)
            timestamp == null && dur == null -> events.recordEvent(eventKey, segmUsed, count!!, sum!!)
            timestamp == null -> events.recordEvent(eventKey, segmUsed, count!!, sum!!, dur!!)
            count == null -> events.recordPastEvent(eventKey, segmUsed, timestamp)
            else -> events.recordPastEvent(eventKey, segmUsed, count, sum!!, dur!!, timestamp)
        }

        //a float is stored as the number it prints as, and read back as a double
        val segm = mapOf("aa" to "dd", "aa1" to "dda", "1" to 1234, "2" to 1234.55, "3" to true, "4" to 45.4)
        val event = storedEvent(countly)
        assertEvent(event, eventKey, segm, count ?: 1, sum ?: 0.0, dur ?: 0.0)
        if (timestamp == null) {
            assertRecordedNow(event)
        } else {
            assertSameInstant(UtilsTime.Instant.get(timestamp), event)
        }
        countly.halt()
    }

    /** A past event with a timestamp that is not positive is recorded now instead, with w750. */
    @Test
    fun recordPastEvent_timestampNotPositive_recordsNow() = runCountlyTest {
        val countly = initCountly()
        countly.events().recordPastEvent(eventKey, null, 0L)

        val event = storedEvent(countly)
        assertEvent(event, eventKey, null, 1, 0.0, 0.0)
        assertRecordedNow(event)
        assertEquals(1, TestUtils.logCode(countly, "w750"))
        countly.halt()
    }

    /** A count below one is recorded as one, and a negative duration as none, each with w750. */
    @Test
    fun recordEvent_countAndDurationOutOfRange_areCorrected() = runCountlyTest {
        val countly = initCountly()
        countly.events().recordEvent(eventKey, null, 0, 5.0, -3.0)

        assertEvent(storedEvent(countly), eventKey, null, 1, 5.0, 0.0)
        assertEquals(2, TestUtils.logCode(countly, "w750"))
        countly.halt()
    }

    /** An event with an empty key is not recorded, and w701 is counted. */
    @Test
    fun recordEvent_emptyKey_isIgnored() = runCountlyTest {
        val countly = initCountly()
        countly.events().recordEvent("")

        TestUtils.assertQueueSizes(0, 0, countly)
        assertEquals(1, TestUtils.logCode(countly, "w701"))
        countly.halt()
    }

    @Test
    fun startEndEvent_noSegments() = runCountlyTest {
        val countly = initCountly()
        assertTrue(countly.events().startEvent(eventKey))
        assertEquals(0, countly.countlyStore!!.getEventQueueSize())

        val timedEvents = countly.moduleEvents!!.timedEvents
        assertEquals(setOf(eventKey), timedEvents.keys)
        val startEvent = timedEvents.getValue(eventKey)

        clock.advanceBy(1000)

        assertTrue(countly.events().endEvent(eventKey))
        assertTrue(timedEvents.isEmpty())

        val event = storedEvent(countly)
        assertEvent(event, eventKey, null, 1, 0.0, 1.0)
        assertStartedWith(startEvent, event)
        assertNotNull(event.id)
        assertNull(event.pvid)
        assertEquals("", event.cvid)
        assertEquals("", event.peid)
        countly.halt()
    }

    @Test
    fun startEndEvent_withSegments() = runCountlyTest {
        val countly = initCountly()
        assertTrue(countly.events().startEvent(eventKey))
        assertEquals(0, countly.countlyStore!!.getEventQueueSize())

        val timedEvents = countly.moduleEvents!!.timedEvents
        assertEquals(setOf(eventKey), timedEvents.keys)
        val startEvent = timedEvents.getValue(eventKey)

        clock.advanceBy(2000)

        val segm = TestUtils.map("aa", "dd", "aa1", "dda", "1", 1234, "2", 1234.55, "3", true)
        assertTrue(countly.events().endEvent(eventKey, segm, 6372, 5856.34))
        assertTrue(timedEvents.isEmpty())

        val event = storedEvent(countly)
        assertEvent(event, eventKey, mapOf("aa" to "dd", "aa1" to "dda", "1" to 1234, "2" to 1234.55, "3" to true), 6372, 5856.34, 2.0)
        assertStartedWith(startEvent, event)
        validateSafeRandomVal(event.id!!)
        countly.halt()
    }

    /** The device clock moving an hour forward between "startEvent" and "endEvent" does not change the duration */
    @Test
    fun startEndEvent_deviceClockMovedForward() = runCountlyTest {
        startEndEventDeviceClockChangedBase(3_600_000L)
    }

    /** The device clock moving an hour back between "startEvent" and "endEvent" does not change the duration */
    @Test
    fun startEndEvent_deviceClockMovedBack() = runCountlyTest {
        startEndEventDeviceClockChangedBase(-3_600_000L)
    }

    /**
     * Moves the device clock by [clockChangeMs] between the start and the end of a timed event, while no time passes.
     * The duration must stay zero, and the event must keep its wall-clock start as its timestamp.
     */
    private fun TestScope.startEndEventDeviceClockChangedBase(clockChangeMs: Long) {
        val countly = initCountly()
        assertTrue(countly.events().startEvent(eventKey))
        val startEvent = countly.moduleEvents!!.timedEvents.getValue(eventKey)

        clock.nowMs += clockChangeMs

        assertTrue(countly.events().endEvent(eventKey))

        val event = storedEvent(countly)
        assertEvent(event, eventKey, null, 1, 0.0, 0.0)
        assertStartedWith(startEvent, event)
        countly.halt()
    }

    @Test
    fun startCancelEndEvent() = runCountlyTest {
        val countly = initCountly()
        val timedEvents = countly.moduleEvents!!.timedEvents
        assertTrue(countly.events().startEvent(eventKey))
        assertEquals(setOf(eventKey), timedEvents.keys)

        assertTrue(countly.events().cancelEvent(eventKey))
        assertTrue(timedEvents.isEmpty())
        assertEquals(0, countly.countlyStore!!.getEventQueueSize())

        assertFalse(countly.events().endEvent(eventKey))
        assertTrue(timedEvents.isEmpty())
        assertEquals(0, countly.countlyStore!!.getEventQueueSize())
        countly.halt()
    }

    @Test
    fun startCancelStartEndEvent() = runCountlyTest {
        val countly = initCountly()
        val timedEvents = countly.moduleEvents!!.timedEvents
        assertTrue(countly.events().startEvent(eventKey))
        assertEquals(setOf(eventKey), timedEvents.keys)

        assertTrue(countly.events().cancelEvent(eventKey))
        assertTrue(timedEvents.isEmpty())
        assertEquals(0, countly.countlyStore!!.getEventQueueSize())

        // finished first start and cancel

        assertTrue(countly.events().startEvent(eventKey))
        assertEquals(setOf(eventKey), timedEvents.keys)
        assertEquals(0, countly.countlyStore!!.getEventQueueSize())
        val startEvent = timedEvents.getValue(eventKey)

        clock.advanceBy(1000)

        assertTrue(countly.events().endEvent(eventKey))
        assertTrue(timedEvents.isEmpty())

        val event = storedEvent(countly)
        assertEvent(event, eventKey, null, 1, 0.0, 1.0)
        assertStartedWith(startEvent, event)
        countly.halt()
    }

    /** A timed event already running is not started again, and w722 is counted. */
    @Test
    fun startEvent_alreadyRunning_isIgnored() = runCountlyTest {
        val countly = initCountly()
        assertTrue(countly.events().startEvent(eventKey))
        val startEvent = countly.moduleEvents!!.timedEvents.getValue(eventKey)
        clock.advanceBy(1000)

        assertFalse(countly.events().startEvent(eventKey))
        assertEquals(1, TestUtils.logCode(countly, "w722"))

        clock.advanceBy(1000)
        assertTrue(countly.events().endEvent(eventKey))
        val event = storedEvent(countly)
        assertEquals(2.0, event.dur)
        assertStartedWith(startEvent, event)
        countly.halt()
    }

    /** Ending or cancelling a timed event that is not running does nothing, with w720 and w721. */
    @Test
    fun endOrCancelEvent_notRunning_isIgnored() = runCountlyTest {
        val countly = initCountly()
        assertFalse(countly.events().endEvent(eventKey))
        assertFalse(countly.events().endEvent(eventKey, TestUtils.map("a", 1), 2, 3.0))
        assertFalse(countly.events().cancelEvent(eventKey))

        assertEquals(0, countly.countlyStore!!.getEventQueueSize())
        assertEquals(2, TestUtils.logCode(countly, "w720"))
        assertEquals(1, TestUtils.logCode(countly, "w721"))
        countly.halt()
    }

    /** Starting, ending or cancelling a timed event with an empty key does nothing, with w700. */
    @Test
    fun timedEvent_emptyKey_isIgnored() = runCountlyTest {
        val countly = initCountly()
        assertFalse(countly.events().startEvent(""))
        assertFalse(countly.events().endEvent(""))
        assertFalse(countly.events().cancelEvent(""))

        assertTrue(countly.moduleEvents!!.timedEvents.isEmpty())
        assertEquals(3, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** A timed event ended with a count below one is recorded with a count of one, with w750. */
    @Test
    fun endEvent_countBelowOne_recordsOne() = runCountlyTest {
        val countly = initCountly()
        assertTrue(countly.events().startEvent(eventKey))
        assertTrue(countly.events().endEvent(eventKey, null, -4, 1.5))

        assertEvent(storedEvent(countly), eventKey, null, 1, 1.5, 0.0)
        assertEquals(1, TestUtils.logCode(countly, "w750"))
        countly.halt()
    }

    /** Without the events consent a timed event still ends, but is not recorded. */
    @Test
    fun endEvent_withoutConsent_endsWithoutRecording() = runCountlyTest {
        val countly = initCountly { setRequiresConsent(true) }
        assertTrue(countly.events().startEvent(eventKey))

        assertTrue(countly.events().endEvent(eventKey))

        assertTrue(countly.moduleEvents!!.timedEvents.isEmpty())
        assertEquals(0, countly.countlyStore!!.getEventQueueSize())
        countly.halt()
    }

    /** Halt drops the running timed events and takes the module away. */
    @Test
    fun halt_clearsTimedEvents() = runCountlyTest {
        val countly = initCountly()
        val module = countly.moduleEvents!!
        assertTrue(countly.events().startEvent(eventKey))

        countly.halt()

        assertTrue(module.timedEvents.isEmpty())
        assertNull(countly.moduleEvents)
    }

    /** Before init the events are not reachable: upstream's warning is logged and the call throws. */
    @Test
    fun events_beforeInit_throws() {
        val log = LogRecorder()
        val countly = Countly()
        countly.L.SetListener(log)

        val e = assertFailsWith<IllegalStateException> { countly.events() }

        assertEquals("Countly.sharedInstance().init must be called before accessing events", e.message)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "Countly.sharedInstance().init must be called before accessing events"))
    }

    /** Each public call is counted once in the method usage, whichever overload it is made through. */
    @Test
    fun publicCalls_countTheirUsage() = runCountlyTest {
        val countly = initCountly()
        val events = countly.events()
        events.recordEvent(eventKey)
        events.recordEvent(eventKey, null, 2, 1.0, 1.0)
        events.recordPastEvent(eventKey, null, 1579463653876L)
        events.startEvent("a")
        events.endEvent("a")
        events.startEvent("b")
        events.cancelEvent("b")

        assertEquals(3, TestUtils.usage(countly, "events", "record"))
        assertEquals(2, TestUtils.usage(countly, "events", "start"))
        assertEquals(1, TestUtils.usage(countly, "events", "end"))
        assertEquals(1, TestUtils.usage(countly, "events", "cancel"))
        countly.halt()
    }

    /**
     * The SDK's own modules record events through the event provider. Unsupported values are left out of what is
     * stored, the caller's map is left as it was, and each custom event carries the ID of the custom event before it.
     */
    @Test
    fun recordEventInternalProcessedTest() = runCountlyTest {
        val countly = initCountly()
        val segm1 = TestUtils.map(
            "4", 45.4f,
            "41", Any(),
            "42", arrayOf(intArrayOf(1, 2, 3), intArrayOf(4, 5, 6)),
            "asd", "123",
            "1", 1234,
            "2", 1234.55,
            "3", true,
        )
        val segm2 = mapOf("asd" to "123", "1" to 1234, "2" to 1234.55, "3" to true, "4" to 45.4)
        val segm3 = LinkedHashMap(segm1)

        countly.config!!.eventProvider!!.recordEventInternal(eventKey, segm3, 123, 321.22, 342.32, null, null)
        countly.config!!.eventProvider!!.recordEventInternal(eventKey, segm3, 123, 321.22, 342.32, null, null)

        assertEquals(segm1, segm3)
        val stored = countly.countlyStore!!.getEventList()
        assertEquals(2, stored.size)
        for (event in stored) {
            assertEvent(event, eventKey, segm2, 123, 321.22, 342.32)
            assertNull(event.pvid)
            assertEquals("", event.cvid)
        }
        //the store lists events by timestamp, and more than ten timestamps within a millisecond can give a later event
        //an earlier one: the first event is the one with no custom event before it
        val first = stored.single { it.peid == "" }
        assertEquals(first.id, stored.single { it !== first }.peid)
        countly.halt()
    }

    /** Validating which event keys are triggering force sending of all queued events */
    @Test
    fun eventsForceClearingEQIntoRQ() = runCountlyTest {
        val countly = initCountly()
        TestUtils.assertQueueSizes(0, 0, countly)

        countly.events().recordEvent("rnd_key")
        TestUtils.assertQueueSizes(0, 1, countly)

        countly.events().recordEvent(InternalEvents.actionEventKey)
        TestUtils.assertQueueSizes(0, 2, countly)

        countly.events().recordEvent(InternalEvents.npsEventKey)
        TestUtils.assertQueueSizes(1, 0, countly)

        countly.events().recordEvent(InternalEvents.surveyEventKey)
        TestUtils.assertQueueSizes(2, 0, countly)

        countly.events().recordEvent(InternalEvents.ratingEventKey)
        TestUtils.assertQueueSizes(2, 1, countly)

        countly.events().recordEvent(InternalEvents.viewEventKey)
        TestUtils.assertQueueSizes(2, 2, countly)

        countly.events().recordEvent(InternalEvents.orientationEventKey)
        TestUtils.assertQueueSizes(2, 3, countly)

        countly.events().recordEvent(InternalEvents.pushActionEventKey)
        TestUtils.assertQueueSizes(3, 0, countly)
        countly.halt()
    }

    /**
     * Try to record events with internal keys
     * validate they are not truncated
     * try one normal event with a key that is longer than the max allowed length
     * except normal event, all other internal events should not be truncated
     */
    @Test
    fun internalLimits_recordEvent_internalKeys() = runCountlyTest {
        val countly = initCountly {
            sdkInternalLimits.setMaxKeyLength(2)
            setEventQueueSizeToSend(1)
        }

        countly.events().recordEvent(InternalEvents.actionEventKey, TestUtils.map("action_event", "ACTION", "no_truncate", 7687)) //force sending
        validateEventInRQ(countly, InternalEvents.actionEventKey, TestUtils.map("action_event", "ACTION", "no_truncate", 7687), idx = 0)

        countly.events().recordEvent(InternalEvents.npsEventKey, TestUtils.map("nps_event", "NPS", "no_truncate", 555)) //force sending
        validateEventInRQ(countly, InternalEvents.npsEventKey, TestUtils.map("nps_event", "NPS", "no_truncate", 555), idx = 1)

        countly.events().recordEvent(InternalEvents.surveyEventKey, TestUtils.map("survey_event", "SURVEY", "no_truncate", 567)) //force sending
        validateEventInRQ(countly, InternalEvents.surveyEventKey, TestUtils.map("survey_event", "SURVEY", "no_truncate", 567), idx = 2)

        countly.events().recordEvent(InternalEvents.ratingEventKey, TestUtils.map("rating_event", "RATING", "no_truncate", 7475))
        validateEventInRQ(countly, InternalEvents.ratingEventKey, TestUtils.map("rating_event", "RATING", "no_truncate", 7475), idx = 3)

        countly.events().recordEvent(InternalEvents.viewEventKey, TestUtils.map("view_event", "VIEW", "no_truncate", 124))
        validateEventInRQ(countly, InternalEvents.viewEventKey, TestUtils.map("view_event", "VIEW", "no_truncate", 124), idx = 4)

        countly.events().recordEvent(InternalEvents.orientationEventKey, TestUtils.map("orientation_event", "ORIENTATION", "no_truncate", 23_523))
        validateEventInRQ(countly, InternalEvents.orientationEventKey, TestUtils.map("orientation_event", "ORIENTATION", "no_truncate", 23_523), idx = 5)

        countly.events().recordEvent(InternalEvents.pushActionEventKey, TestUtils.map("push_event", "PUSH", "no_truncate", 567))
        validateEventInRQ(countly, InternalEvents.pushActionEventKey, TestUtils.map("push_event", "PUSH", "no_truncate", 567), idx = 6)

        //both keys are cut to "no"; the value of the one the map holds last stays
        countly.events().recordEvent("ModuleEvents", TestUtils.map("normal_event", "boo", "no_truncate", 567))
        validateEventInRQ(countly, "Mo", TestUtils.map("no", 567), idx = 7)
        countly.halt()
    }

    /**
     * record event with segmentation
     * validate that the segmentation is truncated and two same start keys is merged to one
     */
    @Test
    fun internalLimits_recordEvent_segmentation() = runCountlyTest {
        val countly = initCountly {
            sdkInternalLimits.setMaxKeyLength(2)
            setEventQueueSizeToSend(1)
        }

        countly.events().recordEvent("TestMe", TestUtils.map("ModuleEvents", "ModuleEvents", "ModuleFeedback", 567)) //force sending

        validateEventInRQ(countly, "Te", TestUtils.map("Mo", 567), idx = 0)
        countly.halt()
    }

    @Test
    fun recordEvent_validateFromRQ() = runCountlyTest {
        val arr = intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val list = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10")
        val countly = initCountly { setEventQueueSizeToSend(1) }

        val segmentation = TestUtils.map(
            "int", 1,
            "double", 1.2,
            "string", "string",
            "boolean", true,
            "float", 1.5f,
            "long", Long.MAX_VALUE,
            "object", Any(),
            "array", arr,
            "list", list,
            "null", null,
        )

        countly.events().recordEvent("key", segmentation, 1, 1.0, 1.0)

        val expectedSegmentation = TestUtils.map(
            "int", 1,
            "double", 1.2,
            "string", "string",
            "boolean", true,
            "float", 1.5,
            "long", Long.MAX_VALUE,
            "array", JSONArray(array = arr),
            "list", JSONArray(list),
        )

        validateEventInRQ(countly, "key", expectedSegmentation, 1, 1.0, 1.0, idx = 0)
        countly.halt()
    }

    /**
     * The segmentation of every event recorded through "recordEvent" is clipped to the maximum allowed values, the
     * internal events' too, dropping the first values. EQ size is 1 to trigger request generation
     */
    @Test
    fun internalLimits_recordEventInternal_maxSegmentationValues() = runCountlyTest {
        val countly = initCountly {
            sdkInternalLimits.setMaxSegmentationValues(2)
            setEventQueueSizeToSend(1)
        }

        assertEquals(0, TestUtils.getCurrentRQ(countly).size)

        countly.events().recordEvent("rnd_key", TestUtils.map("a", 1, "b", 2, "c", 3, "d", 4, "e", 5, "f", 6, "g", 7), 1, 1.1, 1.1)
        validateEventInRQ(countly, "rnd_key", TestUtils.map("f", 6, "g", 7), 1, 1.1, 1.1, idx = 0)

        flow_internalEvents(countly)
        countly.halt()
    }

    /**
     * "recordEvent" max value size limit
     * Validate that all "String" values are clipped to the maximum allowed length
     * EQ size is 1 to trigger request generation
     */
    @Test
    fun internalLimits_recordEventInternal_maxValueSize() = runCountlyTest {
        val countly = initCountly {
            sdkInternalLimits.setMaxValueSize(2)
            setEventQueueSizeToSend(1)
        }

        assertEquals(0, TestUtils.getCurrentRQ(countly).size)

        countly.events().recordEvent("rnd_key", TestUtils.map("a", 1, "b", "bbb", "c", "ccc"), 1, 1.1, 1.1)
        validateEventInRQ(countly, "rnd_key", TestUtils.map("a", 1, "b", "bb", "c", "cc"), 1, 1.1, 1.1, idx = 0)
        countly.halt()
    }

    /**
     * "recordEvent" max value size limit and key length
     * Validate that clipped values clashes with same keys and overridden each other
     * "bb" key should have the value of the last of them in the map, which is "ee"
     */
    @Test
    fun internalLimits_recordEventInternal_maxValueSizeKeyLength() = runCountlyTest {
        val countly = initCountly {
            sdkInternalLimits.setMaxValueSize(2).setMaxKeyLength(2)
            setEventQueueSizeToSend(1)
        }

        assertEquals(0, TestUtils.getCurrentRQ(countly).size)

        countly.events().recordEvent("rnd_key", TestUtils.map("a", 1, "bbb", "bbb", "bbc", "ccc", "bbd", "ddd", "bbe", "eee"), 1, 1.1, 1.1)
        validateEventInRQ(countly, "rn", TestUtils.map("a", 1, "bb", "ee"), 1, 1.1, 1.1, idx = 0)
        countly.halt()
    }

    /**
     * The segmentation of every event recorded through "recordEvent" is clipped to the maximum allowed values given by
     * the server config, the internal events' too. EQ size is 1 to trigger request generation
     */
    @Test
    fun serverConfig_recordEventInternal_maxSegmentationValues() = runCountlyTest {
        val countly = initWithServerSettings(ServerConfigBuilder().segmentationValuesLimit(2))

        assertEquals(0, TestUtils.getCurrentRQ(countly).size)

        countly.events().recordEvent("rnd_key", TestUtils.map("a", 1, "b", 2, "c", 3, "d", 4, "e", 5, "f", 6, "g", 7), 1, 1.1, 1.1)
        validateEventInRQ(countly, "rnd_key", TestUtils.map("f", 6, "g", 7), 1, 1.1, 1.1, idx = 0)

        flow_internalEvents(countly)
        countly.halt()
    }

    /**
     * "recordEvent" max value size limit
     * Validate that all "String" values are clipped to the maximum allowed length by given server config
     * EQ size is 1 to trigger request generation
     */
    @Test
    fun serverConfig_recordEventInternal_maxValueSize() = runCountlyTest {
        val countly = initWithServerSettings(ServerConfigBuilder().valueSizeLimit(2))

        assertEquals(0, TestUtils.getCurrentRQ(countly).size)

        countly.events().recordEvent("rnd_key", TestUtils.map("a", 1, "b", "bbb", "c", "ccc"), 1, 1.1, 1.1)
        validateEventInRQ(countly, "rnd_key", TestUtils.map("a", 1, "b", "bb", "c", "cc"), 1, 1.1, 1.1, idx = 0)
        countly.halt()
    }

    /**
     * "recordEvent" max value size limit and key length
     * Validate that clipped values clashes with same keys and overridden each other by given server config
     * "bb" key should have the value of the last of them in the map, which is "ee"
     */
    @Test
    fun serverConfig_recordEventInternal_maxValueSizeKeyLength() = runCountlyTest {
        val countly = initWithServerSettings(ServerConfigBuilder().valueSizeLimit(2).keyLengthLimit(2))

        assertEquals(0, TestUtils.getCurrentRQ(countly).size)

        countly.events().recordEvent("rnd_key", TestUtils.map("a", 1, "bbb", "bbb", "bbc", "ccc", "bbd", "ddd", "bbe", "eee"), 1, 1.1, 1.1)
        validateEventInRQ(countly, "rn", TestUtils.map("a", 1, "bb", "ee"), 1, 1.1, 1.1, idx = 0)
        countly.halt()
    }

    /**
     * "recordEvent" with Array segmentations
     * Validate that all primitive types arrays are successfully recorded,
     * and so are arrays of objects whose values are only primitive types
     */
    @Test
    fun recordEvent_validateSupportedArrays() = runCountlyTest {
        val arr = intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val arrB = booleanArrayOf(true, false, true, false, true, false, true, false, true, false)
        val arrS = arrayOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10")
        val arrL = longArrayOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrD = doubleArrayOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrLO = arrayOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrDO = arrayOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrBO = arrayOf(true, false)
        val arrIO = arrayOf(Int.MAX_VALUE, Int.MIN_VALUE)
        val arrObj = arrayOf<Any>("1", 1, 1.1, true, 1.1f, Long.MAX_VALUE)
        val arrObjStr = arrayOf<Any>("1", "1", "1.1d", "true", "1.1f", "Long.MAX_VALUE")

        val countly = initCountly { setEventQueueSizeToSend(1) }

        val segmentation = TestUtils.map(
            "arr", arr,
            "arrB", arrB,
            "arrS", arrS,
            "arrL", arrL,
            "arrD", arrD,
            "arrLO", arrLO,
            "arrDO", arrDO,
            "arrBO", arrBO,
            "arrIO", arrIO,
            "arrObj", arrObj,
            "arrObjStr", arrObjStr,
        )

        countly.events().recordEvent("key", segmentation, 1, 1.0, 1.0)

        val expectedSegmentation = TestUtils.map(
            "arr", JSONArray(array = arr),
            "arrB", JSONArray(array = arrB),
            "arrS", JSONArray(array = arrS),
            "arrL", JSONArray(array = arrL),
            "arrD", JSONArray(array = arrD),
            "arrLO", JSONArray(array = arrLO),
            "arrDO", JSONArray(array = arrDO),
            "arrBO", JSONArray(array = arrBO),
            "arrIO", JSONArray(array = arrIO),
            //the float is read back as the double it prints as
            "arrObj", JSONArray(listOf("1", 1, 1.1, true, 1.1, Long.MAX_VALUE)),
            "arrObjStr", JSONArray(array = arrObjStr),
        )

        validateEventInRQ(countly, "key", expectedSegmentation, 1, 1.0, 1.0, idx = 0)
        countly.halt()
    }

    /**
     * "recordEvent" with List segmentations
     * Validate that all primitive types Lists are successfully recorded
     * And that a List of Objects whose values are only primitive types is recorded too
     */
    @Test
    fun recordEvent_validateSupportedLists() = runCountlyTest {
        val arr = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val arrB = listOf(true, false, true, false, true, false, true, false, true, false)
        val arrS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10")
        val arrLO = listOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrDO = listOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrBO = listOf(true, false)
        val arrIO = listOf(Int.MAX_VALUE, Int.MIN_VALUE)
        val arrObj = listOf<Any>("1", 1, 1.1, true, Long.MAX_VALUE)
        val arrObjStr = listOf<Any>("1", "1", "1.1d", "true", "Long.MAX_VALUE")

        val countly = initCountly { setEventQueueSizeToSend(1) }

        val segmentation = TestUtils.map(
            "arr", arr,
            "arrB", arrB,
            "arrS", arrS,
            "arrLO", arrLO,
            "arrDO", arrDO,
            "arrBO", arrBO,
            "arrIO", arrIO,
            "arrObj", arrObj,
            "arrObjStr", arrObjStr,
        )

        countly.events().recordEvent("key", segmentation, 1, 1.0, 1.0)

        val expectedSegmentation = TestUtils.map(
            "arr", JSONArray(arr),
            "arrB", JSONArray(arrB),
            "arrS", JSONArray(arrS),
            "arrLO", JSONArray(arrLO),
            "arrDO", JSONArray(arrDO),
            "arrBO", JSONArray(arrBO),
            "arrIO", JSONArray(arrIO),
            "arrObjStr", JSONArray(arrObjStr),
            "arrObj", JSONArray(arrObj),
        )

        validateEventInRQ(countly, "key", expectedSegmentation, 1, 1.0, 1.0, idx = 0)
        countly.halt()
    }

    /**
     * "recordEvent" with JSONArray segmentations, as the SDK's own modules record them
     * Validate that JSONArrays whose values are only primitive types are successfully recorded
     */
    @Test
    fun recordEvent_validateSupportedJSONArrays() = runCountlyTest {
        val arr = JSONArray(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10))
        val arrB = JSONArray(listOf(true, false, true, false, true, false, true, false, true, false))
        val arrS = JSONArray(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10"))
        val arrL = JSONArray(listOf(Long.MAX_VALUE, Long.MIN_VALUE))
        val arrD = JSONArray(listOf(Double.MAX_VALUE, Double.MIN_VALUE))
        val arrBO = JSONArray(listOf(true, false))
        val arrIO = JSONArray(listOf(Int.MAX_VALUE, Int.MIN_VALUE))
        val arrObj = JSONArray(listOf("1", 1, 1.1, true, Long.MAX_VALUE))

        val countly = initCountly { setEventQueueSizeToSend(1) }

        val segmentation = TestUtils.map(
            "arr", arr,
            "arrB", arrB,
            "arrS", arrS,
            "arrL", arrL,
            "arrD", arrD,
            "arrBO", arrBO,
            "arrIO", arrIO,
            "arrObj", arrObj,
        )

        countly.events().recordEvent("key", segmentation, 1, 1.0, 1.0)

        validateEventInRQ(countly, "key", segmentation, 1, 1.0, 1.0, idx = 0)
        countly.halt()
    }

    /**
     * "recordEvent" with invalid data types
     * Validate that unsupported data types are not recorded
     */
    @Test
    fun recordEvent_unsupportedDataTypesSegmentation() = runCountlyTest {
        val countly = initCountly { setEventQueueSizeToSend(1) }

        val segmentation = TestUtils.map(
            "a", TestUtils.map(),
            "b", JSONObject(),
            "c", Any(),
            "d", emptySet<Any>(),
            "e", ModuleLog(),
        )

        countly.events().recordEvent("key", segmentation, 1, 1.0, 1.0)

        validateEventInRQ(countly, "key", TestUtils.map(), 1, 1.0, 1.0, idx = 0)
        countly.halt()
    }

    /** A NaN or infinite number, alone or in a list or array, is left out of the segmentation, which keeps its other values. */
    @Test
    fun recordEvent_nonFiniteNumbersInSegmentation() = runCountlyTest {
        val countly = initCountly { setEventQueueSizeToSend(1) }

        val segmentation = TestUtils.map(
            "a", 1,
            "nan", Double.NaN,
            "list", listOf(1.5, Double.POSITIVE_INFINITY),
            "array", floatArrayOf(Float.NEGATIVE_INFINITY),
        )

        countly.events().recordEvent("key", segmentation, 1, 1.0, 1.0)

        validateEventInRQ(countly, "key", TestUtils.map("a", 1), 1, 1.0, 1.0, idx = 0)
        countly.halt()
    }

    /**
     * A remote config value holding an array, a kotlinx JsonArray, goes in the segmentation as the array it is, without
     * the elements a segmentation array can not hold.
     */
    @Test
    fun recordEvent_remoteConfigArrayInSegmentation() = runCountlyTest {
        val countly = initCountly { setEventQueueSizeToSend(1) }
        val array = Json.parseToJsonElement("""[1, "a", true, 2.5, {"k": "v"}, null]""").jsonArray

        countly.events().recordEvent("key", TestUtils.map("array", array), 1, 1.0, 1.0)

        validateEventInRQ(countly, "key", TestUtils.map("array", JSONArray(listOf(1, "a", true, 2.5))), 1, 1.0, 1.0, idx = 0)
        countly.halt()
    }

    /**
     * "recordEvent" with visibility tracking enabled
     * Validate that the visibility is added to every event, the internal ones too, but an ending view's:
     * a view event without "visit"
     */
    @Test
    fun recordEvent_visibilityTracking_onlyAddingItToViewsAndEvents() = runCountlyTest {
        val countly = initCountly {
            experimental.enableVisibilityTracking()
            setEventQueueSizeToSend(1)
        }

        assertEquals(0, TestUtils.getCurrentRQ(countly).size)

        countly.events().recordEvent("rnd_key", TestUtils.map())
        validateEventInRQ(countly, "rnd_key", TestUtils.map("cly_v", 0), idx = 0)

        countly.events().recordEvent(InternalEvents.actionEventKey, TestUtils.map())
        validateEventInRQ(countly, InternalEvents.actionEventKey, TestUtils.map("cly_v", 0), idx = 1)

        countly.events().recordEvent(InternalEvents.npsEventKey, TestUtils.map())
        validateEventInRQ(countly, InternalEvents.npsEventKey, TestUtils.map("cly_v", 0), idx = 2)

        countly.events().recordEvent(InternalEvents.surveyEventKey, TestUtils.map())
        validateEventInRQ(countly, InternalEvents.surveyEventKey, TestUtils.map("cly_v", 0), idx = 3)

        countly.events().recordEvent(InternalEvents.ratingEventKey, TestUtils.map())
        validateEventInRQ(countly, InternalEvents.ratingEventKey, TestUtils.map("cly_v", 0), idx = 4)

        countly.events().recordEvent(InternalEvents.viewEventKey, TestUtils.map("visit", 1))
        validateEventInRQ(countly, InternalEvents.viewEventKey, TestUtils.map("cly_v", 0, "visit", 1), idx = 5)

        countly.events().recordEvent(InternalEvents.orientationEventKey, TestUtils.map())
        validateEventInRQ(countly, InternalEvents.orientationEventKey, TestUtils.map("cly_v", 0), idx = 6)

        countly.events().recordEvent(InternalEvents.pushActionEventKey, TestUtils.map())
        validateEventInRQ(countly, InternalEvents.pushActionEventKey, TestUtils.map("cly_v", 0), idx = 7)

        countly.events().recordEvent(InternalEvents.viewEventKey, TestUtils.map("name", "ending"))
        validateEventInRQ(countly, InternalEvents.viewEventKey, TestUtils.map("name", "ending"), idx = 8)
        countly.halt()
    }

    /**
     * "recordEvent" with visibility tracking enabled
     * Validate that the "cly_v" value is 1 while the app is in the foreground and 0 once it is in the background
     */
    @Test
    fun recordEvent_visibilityTracking_bgFgSwitch() = runCountlyTest {
        val countly = initCountly {
            experimental.enableVisibilityTracking()
            setEventQueueSizeToSend(1)
        }
        val screen = AppScreen("com.example.MainActivity", "MainActivity")

        countly.dispatchScreenStarted(screen) //foreground

        countly.events().recordEvent(InternalEvents.viewEventKey, TestUtils.map("visit", 1))
        countly.events().recordEvent("fg", TestUtils.map())

        countly.dispatchScreenStopped(screen) //background

        countly.events().recordEvent(InternalEvents.viewEventKey, TestUtils.map("visit", 1))
        countly.events().recordEvent("bg", TestUtils.map())

        val events = eventsInRQ(countly)
        val views = events.filter { it.getString("key") == InternalEvents.viewEventKey }
        assertEquals(listOf(1, 0), views.map { it.getJSONObject("segmentation").getInt("cly_v") })
        assertEquals(1, visibilityOf(events, "fg"))
        assertEquals(0, visibilityOf(events, "bg"))
        countly.halt()
    }

    /**
     * "recordEvent" with visibility tracking enabled
     * Validate that the app stays in the foreground while one screen opens another and the first one stops,
     * and that it is in the background only once the last screen stops
     */
    @Test
    fun recordEvent_visibilityTracking_activitySwitch() = runCountlyTest {
        val countly = initCountly {
            experimental.enableVisibilityTracking()
            setEventQueueSizeToSend(1)
        }
        val main = AppScreen("com.example.MainActivity", "MainActivity")
        val details = AppScreen("com.example.DetailsActivity", "DetailsActivity")

        countly.dispatchScreenStarted(main)
        countly.dispatchScreenStarted(details)
        countly.dispatchScreenStopped(main)

        countly.events().recordEvent("fg", TestUtils.map())
        assertEquals(1, visibilityOf(eventsInRQ(countly), "fg"))

        countly.dispatchScreenStopped(details)

        countly.events().recordEvent("bg", TestUtils.map())
        assertEquals(0, visibilityOf(eventsInRQ(countly), "bg"))
        countly.halt()
    }

    /** The "cly_v" value of the first event with the key [key] in [events]. */
    private fun visibilityOf(events: List<JSONObject>, key: String): Int =
        events.first { it.getString("key") == key }.getJSONObject("segmentation").getInt("cly_v")

    /**
     * "recordEvent" with visibility tracking disabled
     * Validate that the "cly_v" value is not set
     */
    @Test
    fun recordEvent_visibilityTracking_notEnabled() = runCountlyTest {
        val countly = initCountly { setEventQueueSizeToSend(1) }
        val screen = AppScreen("com.example.MainActivity", "MainActivity")

        countly.dispatchScreenStarted(screen) //foreground

        countly.events().recordEvent(InternalEvents.viewEventKey, TestUtils.map("visit", 1))
        countly.events().recordEvent("fg", TestUtils.map())

        countly.dispatchScreenStopped(screen) //background

        countly.events().recordEvent(InternalEvents.viewEventKey, TestUtils.map("visit", 1))
        countly.events().recordEvent("bg", TestUtils.map())

        val events = eventsInRQ(countly)
        assertEquals(listOf(InternalEvents.viewEventKey, "fg", InternalEvents.viewEventKey, "bg"), events.map { it.getString("key") })
        assertEquals(listOf(true, false, true, false), events.map { it.has(Event.SEGMENTATION_KEY) })
        assertTrue(events.none { it.optJSONObject(Event.SEGMENTATION_KEY)?.has(ModuleEvents.VISIBILITY_KEY) == true })
        countly.halt()
    }

    /** Without name recording, events carry neither the previous event's name nor the current view's. */
    @Test
    fun recordEvent_previousEventName_disabled() = runCountlyTest {
        val countly = initCountly { setEventQueueSizeToSend(1) }

        countly.events().recordEvent("TEST")
        validateEventInRQ(countly, "TEST", TestUtils.map(), pvid = null, cvid = "", idx = 0)

        countly.events().recordEvent("TEST1")
        validateEventInRQ(countly, "TEST1", TestUtils.map(), pvid = null, cvid = "", idx = 1)

        countly.events().recordEvent(InternalEvents.viewEventKey, TestUtils.map("visit", 1))
        validateEventInRQ(countly, InternalEvents.viewEventKey, TestUtils.map("visit", 1), pvid = "", cvid = null, peid = null, idx = 2)
        countly.halt()
    }

    /**
     * With name recording, each custom event carries the name of the custom event before it, and the name of the
     * current view, empty while no view is shown; a view event carries the previous view's name. Internal events
     * neither carry nor change the previous event's name.
     */
    @Test
    fun recordEvent_previousEventName_enabled() = runCountlyTest {
        val countly = initCountly {
            experimental.enablePreviousNameRecording()
            setEventQueueSizeToSend(1)
        }

        countly.events().recordEvent("TEST")
        validateEventInRQ(countly, "TEST", TestUtils.map("cly_pen", "", "cly_cvn", ""), idx = 0)

        countly.events().recordEvent("TEST1")
        validateEventInRQ(countly, "TEST1", TestUtils.map("cly_pen", "TEST", "cly_cvn", ""), idx = 1)

        countly.events().recordEvent(InternalEvents.actionEventKey)
        validateEventInRQ(countly, InternalEvents.actionEventKey, TestUtils.map(), idx = 2)

        countly.events().recordEvent(InternalEvents.viewEventKey, TestUtils.map("visit", 1))
        validateEventInRQ(countly, InternalEvents.viewEventKey, TestUtils.map("visit", 1, "cly_pvn", ""), idx = 3)

        countly.events().recordEvent("TEST2")
        validateEventInRQ(countly, "TEST2", TestUtils.map("cly_pen", "TEST1", "cly_cvn", ""), idx = 4)
        countly.halt()
    }

    /** With a key length limit, the next event carries the cut key as the previous event's name. */
    @Test
    fun recordEvent_previousEventName_isTheCutKey() = runCountlyTest {
        val countly = initCountly {
            experimental.enablePreviousNameRecording()
            sdkInternalLimits.setMaxKeyLength(3)
            setEventQueueSizeToSend(1)
        }

        countly.events().recordEvent("first")
        countly.events().recordEvent("second")

        validateEventInRQ(countly, "sec", TestUtils.map("cly_pen", "fir", "cly_cvn", ""), idx = 1)
        countly.halt()
    }

    /**
     * Checks the custom event [eventName] in request [idx] of the [rqCount] requests [countly] queued, with the name of
     * the event before it, [previousEventName], and of the current view, [currentViewName], when they are recorded.
     */
    private fun validateNamedEventInRQ(countly: Countly, eventName: String, idx: Int, rqCount: Int, previousEventName: String?, currentViewName: String?) {
        val segmentation = LinkedHashMap<String, Any?>()
        if (previousEventName != null) {
            segmentation["cly_pen"] = previousEventName
        }
        if (currentViewName != null) {
            segmentation["cly_cvn"] = currentViewName
        }
        validateEventInRQ(countly, eventName, segmentation, idx = idx, rqCount = rqCount)
    }

    /**
     * "recordEvent" scenario with previous and current view name tracking disabled
     * Validate that the events are recorded without view names
     * EQ size is 1 to trigger request generation
     */
    @Test
    fun recordEventScenario_previous_current_ViewName_disabled() = runCountlyTest {
        val countly = initCountly { setEventQueueSizeToSend(1) }

        countly.events().recordEvent("TEST")
        validateNamedEventInRQ(countly, "TEST", 0, 1, null, null)

        countly.views().startView("View1")
        countly.events().recordEvent("TEST1")

        // start false because session did not start
        ModuleViewsTests.validateView(countly, "View1", 0.0, 1, 3, false, true, TestUtils.map(), anyGeneratedId, anyGeneratedId)
        validateNamedEventInRQ(countly, "TEST1", 2, 3, null, null)

        countly.views().startView("View2")
        countly.events().recordEvent("TEST2")

        ModuleViewsTests.validateView(countly, "View2", 0.0, 3, 5, false, true, TestUtils.map(), anyGeneratedId, anyGeneratedId)
        validateNamedEventInRQ(countly, "TEST2", 4, 5, null, null)
        countly.halt()
    }

    /**
     * "recordEvent" scenario with previous and current view name tracking is enabled
     * Validate that the event is recorded with view names
     * EQ size is 1 to trigger request generation
     */
    @Test
    fun recordEventScenario_previous_current_ViewName() = runCountlyTest {
        val countly = initCountly {
            experimental.enablePreviousNameRecording()
            setEventQueueSizeToSend(1)
        }

        countly.events().recordEvent("TEST")
        validateNamedEventInRQ(countly, "TEST", 0, 1, "", "")

        countly.views().startView("View1")
        countly.events().recordEvent("TEST1")

        // start false because session did not start
        ModuleViewsTests.validateView(countly, "View1", 0.0, 1, 3, false, true, TestUtils.map(), anyGeneratedId, anyGeneratedId, "")
        validateNamedEventInRQ(countly, "TEST1", 2, 3, "TEST", "View1")

        countly.views().startView("View2")
        countly.events().recordEvent("TEST2")

        ModuleViewsTests.validateView(countly, "View2", 0.0, 3, 5, false, true, TestUtils.map(), anyGeneratedId, anyGeneratedId, "View1")
        validateNamedEventInRQ(countly, "TEST2", 4, 5, "TEST1", "View2")
        countly.halt()
    }

    private fun TestScope.flow_internalEvents(countly: Countly) {
        val threeSegmentation = TestUtils.map("a", 1, "b", 2, "c", 3)
        val twoLastValues = TestUtils.map("b", 2, "c", 3)

        countly.events().recordEvent(InternalEvents.actionEventKey, threeSegmentation)
        validateEventInRQ(countly, InternalEvents.actionEventKey, twoLastValues, idx = 1)

        countly.events().recordEvent(InternalEvents.npsEventKey, threeSegmentation)
        validateEventInRQ(countly, InternalEvents.npsEventKey, twoLastValues, idx = 2)

        countly.events().recordEvent(InternalEvents.surveyEventKey, threeSegmentation)
        validateEventInRQ(countly, InternalEvents.surveyEventKey, twoLastValues, idx = 3)

        countly.events().recordEvent(InternalEvents.ratingEventKey, threeSegmentation)
        validateEventInRQ(countly, InternalEvents.ratingEventKey, twoLastValues, idx = 4)

        countly.events().recordEvent(InternalEvents.viewEventKey, threeSegmentation)
        validateEventInRQ(countly, InternalEvents.viewEventKey, twoLastValues, idx = 5)

        countly.events().recordEvent(InternalEvents.orientationEventKey, threeSegmentation)
        validateEventInRQ(countly, InternalEvents.orientationEventKey, twoLastValues, idx = 6)

        countly.events().recordEvent(InternalEvents.pushActionEventKey, threeSegmentation)
        validateEventInRQ(countly, InternalEvents.pushActionEventKey, twoLastValues, idx = 7)
    }

    /**
     * With consent required, a custom event needs the events consent and an internal event the consent of its feature:
     * a view the views consent, an action the clicks or scrolls consent.
     */
    @Test
    fun recordEvent_withConsentRequired_needsTheConsentOfItsFeature() = runCountlyTest {
        val countly = initCountly { setRequiresConsent(true) }
        val store = countly.countlyStore!!

        countly.events().recordEvent(InternalEvents.viewEventKey, TestUtils.map("name", "a", "visit", 1))
        countly.events().recordEvent(InternalEvents.actionEventKey)
        countly.events().recordEvent(eventKey)
        assertEquals(0, store.getEventQueueSize())

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.views, Countly.CountlyFeatureNames.clicks))
        countly.events().recordEvent(InternalEvents.viewEventKey, TestUtils.map("name", "a", "visit", 1))
        countly.events().recordEvent(InternalEvents.actionEventKey)
        countly.events().recordEvent(eventKey)
        assertEquals(setOf(InternalEvents.viewEventKey, InternalEvents.actionEventKey), store.getEventList().map { it.key }.toSet())
        assertEquals(2, store.getEventQueueSize())
        countly.halt()
    }

    /** Timed events belong to the events feature: without its consent, ending one records nothing, whatever its key. */
    @Test
    fun endEvent_withoutEventsConsent_recordsNoInternalKeyEither() = runCountlyTest {
        val countly = initCountly {
            setRequiresConsent(true)
            setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.views))
        }
        assertTrue(countly.events().startEvent(InternalEvents.viewEventKey))

        assertTrue(countly.events().endEvent(InternalEvents.viewEventKey))

        assertEquals(0, countly.countlyStore!!.getEventQueueSize())
        countly.halt()
    }

    /** Internal events drop the unsupported segmentation values too, not only custom events. */
    @Test
    fun recordEvent_unsupportedDataTypesSegmentation_internalEvent() = runCountlyTest {
        val countly = initCountly()

        countly.events().recordEvent(InternalEvents.actionEventKey, TestUtils.map("a", 1, "map", TestUtils.map("b", 2), "obj", Any(), "nul", null))

        assertEvent(storedEvent(countly), InternalEvents.actionEventKey, mapOf("a" to 1), 1, 0.0, 0.0)
        countly.halt()
    }

    /** With visibility tracking, an event recorded without segmentation gets one for the visibility key. */
    @Test
    fun recordEvent_visibilityTracking_withoutSegmentation() = runCountlyTest {
        val countly = initCountly { experimental.enableVisibilityTracking() }

        countly.events().recordEvent(eventKey)

        assertEvent(storedEvent(countly), eventKey, mapOf(ModuleEvents.VISIBILITY_KEY to 0), 1, 0.0, 0.0)
        countly.halt()
    }

    /** Recording leaves the app's segmentation map as the app built it: the limits apply to the recorded copy. */
    @Test
    fun recordEvent_leavesTheCallersSegmentationAsItIs() = runCountlyTest {
        val countly = initCountly { sdkInternalLimits.setMaxSegmentationValues(1) }
        val segmentation = TestUtils.map("a", 1, "b", 2)

        countly.events().recordEvent(eventKey, segmentation)

        assertEquals(TestUtils.map("a", 1, "b", 2), segmentation)
        assertEquals(1, storedEvent(countly).segmentation!!.size)
        countly.halt()
    }

    /**
     * An event a module records once the instance is stopped stays in the event queue for the next init, instead of
     * failing on the request queue module that is gone.
     */
    @Test
    fun recordEventInternal_afterStop_staysQueued() = runCountlyTest {
        val countly = initCountly()
        val eventProvider = countly.config!!.eventProvider!!
        countly.stop()
        //teardown takes the instance's log listener away
        val log = LogRecorder()
        countly.L.SetListener(log)

        eventProvider.recordEventInternal(eventKey, null, 1, 0.0, 0.0, null, null)

        assertEquals(eventKey, storedEvent(countly).key)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleEvents] sendEventsIfNeededWhenPossible, the request queue module is gone, leaving the events queued"))
    }

    /** Events carry the IDs of the views: the current view's on events, the previous view's on views. */
    @Test
    fun recordEvent_carriesTheViewIds() = runCountlyTest {
        val viewIDs = ArrayDeque(listOf("previous_view", "current_view"))
        val countly = initCountly { safeViewIDGenerator = SafeIDGenerator { viewIDs.removeFirst() } }

        countly.views().startView("a")
        countly.views().startView("b")
        countly.events().recordEvent(eventKey)

        val events = countly.countlyStore!!.getEventList()
        val event = events.single { it.key == eventKey }
        assertEquals("current_view", event.cvid)
        assertNull(event.pvid)
        val view = events.single { it.key == InternalEvents.viewEventKey && it.id == "current_view" }
        assertEquals("previous_view", view.pvid)
        assertNull(view.cvid)
        countly.halt()
    }

    /** A second init from the same config records into its own store, not into the store of the instance before it. */
    @Test
    fun init_sameConfigTwice_recordsIntoTheLaterStore() = runCountlyTest {
        clock.install()
        val config = TestUtils.createBaseConfig(testScheduler).enableExplicitStorageMode()
        Countly().init(config).stop()

        val countly = Countly().init(config)
        countly.events().recordEvent(eventKey)

        assertEquals(1, countly.countlyStore!!.getEventQueueSize())
        countly.halt()
    }

    internal companion object {
        /** An expected ID that may be absent or empty, and otherwise must be one the SDK generated. */
        const val anyGeneratedId = "_CLY_"

        /** The events of every request [countly] has queued, in order. */
        fun eventsInRQ(countly: Countly): List<JSONObject> =
            TestUtils.getCurrentRQ(countly).mapNotNull { it["events"] }.flatMap { events ->
                val array = JSONArray(events)
                (0 until array.length()).map { array.getJSONObject(it) }
            }

        /**
         * Checks the event at [eventIdx] of the [eventCount] events in the request at [idx] of [countly]'s request
         * queue, which holds [rqCount] requests, or any number for -1. The event is checked as [validateEvent] does.
         */
        fun validateEventInRQ(
            countly: Countly,
            eventName: String,
            expectedSegmentation: Map<String, Any?>?,
            count: Int = 1,
            sum: Double = 0.0,
            duration: Double = 0.0,
            id: String? = anyGeneratedId,
            pvid: String? = anyGeneratedId,
            cvid: String? = anyGeneratedId,
            peid: String? = anyGeneratedId,
            idx: Int,
            rqCount: Int = idx + 1,
            eventIdx: Int = 0,
            eventCount: Int = 1,
            deviceId: String = TestUtils.commonDeviceId,
        ) {
            val events = eventsOfRequest(countly, idx, rqCount, deviceId)
            assertEquals(eventCount, events.length(), "the events of the request at [$idx]: $events")
            validateEvent(events.getJSONObject(eventIdx), eventName, expectedSegmentation, count, sum, duration, id, pvid, cvid, peid)
        }

        /**
         * Checks the event with the key [eventName] among the [eventCount] events in the request at [idx] of
         * [countly]'s request queue, wherever it is in the request, as [validateEventInRQ] does.
         */
        fun validateEventInRQByKey(
            countly: Countly,
            eventName: String,
            expectedSegmentation: Map<String, Any?>?,
            count: Int = 1,
            sum: Double = 0.0,
            duration: Double = 0.0,
            id: String? = anyGeneratedId,
            pvid: String? = anyGeneratedId,
            cvid: String? = anyGeneratedId,
            peid: String? = anyGeneratedId,
            idx: Int,
            rqCount: Int = idx + 1,
            eventCount: Int = 1,
            deviceId: String = TestUtils.commonDeviceId,
        ) {
            val events = eventsOfRequest(countly, idx, rqCount, deviceId)
            assertEquals(eventCount, events.length(), "the events of the request at [$idx]: $events")
            val match = (0 until events.length()).map { events.getJSONObject(it) }.firstOrNull { it.optString(Event.KEY_KEY) == eventName }
            assertNotNull(match, "event [$eventName] is not in the request, which carried: $events")
            validateEvent(match, eventName, expectedSegmentation, count, sum, duration, id, pvid, cvid, peid)
        }

        /** The events of the request at [idx] of [countly]'s [rqCount] queued requests, after checking its parameters. */
        private fun eventsOfRequest(countly: Countly, idx: Int, rqCount: Int, deviceId: String): JSONArray {
            val rq = TestUtils.getCurrentRQ(countly)
            if (rqCount > -1) {
                assertEquals(rqCount, rq.size, "the request queue: $rq")
            }
            TestUtils.validateRequiredParams(rq[idx], deviceId)
            val events = rq[idx]["events"]
            assertNotNull(events, "not an event request idx:[$idx], request:[${rq[idx]}]")
            return JSONArray(events)
        }

        /**
         * Checks the event at [idx] of the [eventCount] events [countly]'s event queue holds, as [validateEvent] does.
         */
        fun validateEventInEQ(
            countly: Countly,
            eventName: String,
            expectedSegmentation: Map<String, Any?>?,
            count: Int = 1,
            sum: Double = 0.0,
            duration: Double = 0.0,
            id: String? = anyGeneratedId,
            pvid: String? = anyGeneratedId,
            cvid: String? = anyGeneratedId,
            peid: String? = anyGeneratedId,
            idx: Int,
            eventCount: Int,
        ) {
            val events = countly.countlyStore!!.getEvents()
            assertEquals(eventCount, events.size, "the event queue: ${events.toList()}")
            validateEvent(JSONObject(events[idx]), eventName, expectedSegmentation, count, sum, duration, id, pvid, cvid, peid)
        }

        /**
         * Checks [event]'s key, count, sum and duration, its time fields, and its segmentation: exactly
         * [expectedSegmentation], where an empty map means none, unless [expectedSegmentation] is null. Each expected ID
         * is either [anyGeneratedId], null for an absent ID, or the exact value.
         */
        fun validateEvent(
            event: JSONObject,
            eventName: String,
            expectedSegmentation: Map<String, Any?>?,
            count: Int,
            sum: Double,
            duration: Double,
            id: String?,
            pvid: String?,
            cvid: String?,
            peid: String?,
        ) {
            assertEquals(eventName, event.get(Event.KEY_KEY))
            assertEquals(count, event.getInt(Event.COUNT_KEY))
            assertEquals(sum, event.optDouble(Event.SUM_KEY, 0.0), 0.0001)
            assertEquals(duration, event.optDouble(Event.DUR_KEY, 0.0), 0.0001)
            if (expectedSegmentation != null) {
                val segmentation = event.optJSONObject(Event.SEGMENTATION_KEY)
                val actual = segmentation?.keys()?.asSequence()?.associateWith { segmentation.get(it) } ?: emptyMap()
                assertEquals(expectedSegmentation, actual, "the segmentation of [$eventName]")
            }

            assertTrue(event.getInt(Event.DAY_OF_WEEK_KEY) in 0..6)
            assertTrue(event.getInt(Event.HOUR_KEY) in 0..23)
            assertTrue(event.getLong(Event.TIMESTAMP_KEY) >= 0)

            validateId(id, event, Event.ID_KEY)
            validateId(pvid, event, Event.PV_ID_KEY)
            validateId(cvid, event, Event.CV_ID_KEY)
            validateId(peid, event, Event.PE_ID_KEY)
        }

        private fun validateId(expected: String?, event: JSONObject, key: String) {
            val actual = if (event.isNull(key)) null else event.getString(key)
            if (expected == anyGeneratedId) {
                if (!actual.isNullOrEmpty()) {
                    validateSafeRandomVal(actual)
                }
            } else {
                assertEquals(expected, actual, "the [$key] of the event")
            }
        }

        /**
         * Validates a random generated safe value: 21 characters, eight base64 characters followed by a 13 digit
         * timestamp
         */
        fun validateSafeRandomVal(value: String) {
            assertEquals(21, value.length, value)
            val base64 = value.substring(0, 8)
            val timestamp = value.substring(8)
            assertTrue(Regex("^[A-Za-z0-9+/]{8}$").matches(base64), "no match for $value")
            val instant = UtilsTime.Instant.get(timestamp.toLong())
            assertTrue(instant.dow in 0..6)
            assertTrue(instant.hour in 0..23)
            assertTrue(instant.timestampMs > 0)
        }
    }
}

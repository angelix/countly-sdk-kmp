// Tests for the health check counters: warnings, errors, the last failed request, backoffs, method
// usage and log codes, how they are stored and restored, what a delivered health check takes away,
// and the cap and crash rules. The counter-only cases of the Countly Android SDK's
// ModuleHealthCheckTests, run against the counter itself on in-memory storage.
package ly.count.kmp.sdk

import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class HealthCheckCounterTests {
    private lateinit var store: CountlyStore

    @BeforeTest
    fun setUp() {
        store = CountlyStore(InMemoryKeyValueStorage(), ModuleLog())
    }

    private fun newCounter(): HealthCheckCounter = HealthCheckCounter(store, ModuleLog())

    /** A counter that counts the method usage of every feature. */
    private fun counterWithConsent(): HealthCheckCounter = newCounter().apply { consentProvider = FixedConsentProvider() }

    /** The count of a method usage key, 0 when it was not counted. */
    private fun usage(counter: HealthCheckCounter, area: String, method: String): Int =
        counter.snapshot().getJSONObject("fu").optJSONObject(area)?.optInt(method) ?: 0

    /** The count of a log code, 0 when it was not recorded. */
    private fun code(counter: HealthCheckCounter, code: String): Int = counter.snapshot().getJSONObject("lc").optInt(code)

    /**
     * The counters a previous run stored are what the next health check reports.
     */
    @Test
    fun snapshot_carriesStoredCounters() {
        val seed = JSONObject()
        seed.put("LWar", 3)
        seed.put("LErr", 2)
        seed.put("RStatC", 404)
        seed.put("REMsg", "boom")
        seed.put("BReq", 5)
        seed.put("CBReq", 1)
        seed.put("MU", JSONObject().put("events", JSONObject().put("record", 7)))
        seed.put("LC", JSONObject().put("w701", 2))
        store.setHealthCheckCounterState(seed.toString())

        val hc = newCounter().snapshot()

        assertEquals(2, hc.getInt("el")) // error count
        assertEquals(3, hc.getInt("wl")) // warning count
        assertEquals(404, hc.getInt("sc")) // status code
        assertEquals("boom", hc.getString("em")) // error message
        assertEquals(5, hc.getInt("bom")) // backoff request count
        assertEquals(1, hc.getInt("cbom")) // consecutive backoff count
        assertEquals(7, hc.getJSONObject("fu").getJSONObject("events").getInt("record"))
        assertEquals(2, hc.getJSONObject("lc").getInt("w701"))
    }

    /**
     * "fu" and "lc" are always part of the health check, as empty objects when nothing was counted,
     * so the server can tell an SDK that reports them from one that does not.
     */
    @Test
    fun snapshot_alwaysCarriesFuAndLc() {
        val hc = newCounter().snapshot()
        assertEquals("""{"el":0,"wl":0,"sc":-1,"em":"","bom":0,"cbom":0,"fu":{},"lc":{}}""", hc.toString())
    }

    /**
     * The request parameter is the URL-encoded snapshot.
     */
    @Test
    fun createRequestParam_encodesTheSnapshot() {
        val counter = counterWithConsent()
        counter.recordLogCode("w701")
        val snapshot = counter.snapshot()
        assertEquals("&hc=" + UtilsNetworking.urlEncodeString(snapshot.toString()), counter.createRequestParam(snapshot))
        assertEquals(
            "&hc=%7B%22el%22%3A0%2C%22wl%22%3A0%2C%22sc%22%3A-1%2C%22em%22%3A%22%22%2C%22bom%22%3A0%2C%22cbom%22%3A0%2C%22fu%22%3A%7B%7D%2C%22lc%22%3A%7B%22w701%22%3A1%7D%7D",
            counter.createRequestParam(snapshot),
        )
    }

    /**
     * An accepted answer takes away only what the health check reported. What was counted while
     * it was on its way stays for the next health check, also in storage.
     */
    @Test
    fun clearSentValues_takesAwayOnlyWhatWasReported() {
        store.setHealthCheckCounterState(JSONObject().put("LWar", 4).put("LErr", 3).put("LC", JSONObject().put("w701", 1)).toString())
        val counter = newCounter()
        val sent = counter.snapshot()

        counter.logWarning()
        counter.logError()
        counter.recordLogCode("w701")
        counter.recordLogCode("w722")
        counter.clearSentValues(sent)

        assertEquals(1L, counter.countLogWarning)
        assertEquals(1L, counter.countLogError)
        assertEquals(1, sent.getJSONObject("lc").getInt("w701"))
        assertEquals(1, code(counter, "w701"))
        assertEquals(1, code(counter, "w722"))

        val stored = JSONObject(store.getHealthCheckCounterState())
        assertEquals(counter.countLogWarning, stored.getLong("LWar"))
        assertEquals(1, stored.getJSONObject("LC").getInt("w722"))
    }

    /**
     * The last failed request is cleared after a delivered health check only while it is still the
     * one that was reported.
     */
    @Test
    fun clearSentValues_keepsAFailedRequestNewerThanTheReport() {
        store.setHealthCheckCounterState(JSONObject().put("RStatC", 500).put("REMsg", "first").toString())
        val counter = newCounter()
        val sent = counter.snapshot()

        counter.logFailedNetworkRequest(503, "second")
        counter.clearSentValues(sent)

        assertEquals(503, counter.statusCode)
        assertEquals("second", counter.errorMessage)
    }

    /**
     * A reported failed request, backoff run and method usage are cleared once delivered.
     */
    @Test
    fun clearSentValues_clearsWhatDidNotChange() {
        val counter = counterWithConsent()
        counter.logFailedNetworkRequest(500, "failed")
        counter.logBackoffRequest()
        counter.logBackoffRequest()
        counter.recordUsage("events", "record")
        val sent = counter.snapshot()

        counter.recordUsage("views", "start")
        counter.clearSentValues(sent)

        assertEquals(-1, counter.statusCode)
        assertEquals("", counter.errorMessage)
        assertEquals(0L, counter.countBackoffRequest)
        assertEquals(0, counter.consecutiveBackoffRequest)
        assertEquals("""{"views":{"start":1}}""", counter.snapshot().getJSONObject("fu").toString())
        assertEquals("{}", counter.snapshot().getJSONObject("lc").toString())
    }

    /**
     * While consent is required, a call of a feature without consent is not counted, and neither is
     * a log code the call records. Once the consent is given, calls of that feature are counted.
     */
    @Test
    fun methodUsage_followsTheConsentOfEachFeature() {
        val consent = FixedConsentProvider(allGiven = false)
        val counter = newCounter().apply { consentProvider = consent }

        counter.recordUsage("events", "record")
        counter.recordLogCode("w701", "events")
        counter.recordUsage("views", "start")
        assertEquals(0, usage(counter, "events", "record"))
        assertEquals(0, usage(counter, "views", "start"))
        assertEquals(0, code(counter, "w701"))

        consent.given += "events"
        counter.recordUsage("events", "record")
        counter.recordLogCode("w701", "events")
        counter.recordUsage("views", "start")
        assertEquals(1, usage(counter, "events", "record"))
        assertEquals(1, code(counter, "w701"))
        assertEquals(0, usage(counter, "views", "start"))
    }

    /**
     * Nothing is counted before there is a consent provider, for an area that is not a counted
     * feature, or for an empty area or method.
     */
    @Test
    fun methodUsage_needsConsentAKnownAreaAndAName() {
        val counter = newCounter()
        counter.recordUsage("events", "record")
        assertEquals(0, usage(counter, "events", "record"))

        counter.consentProvider = FixedConsentProvider()
        counter.recordUsage("push", "register")
        counter.recordUsage("", "record")
        counter.recordUsage("events", "")
        counter.recordLogCode("w999", "push")
        assertEquals("{}", counter.snapshot().getJSONObject("fu").toString())
        assertEquals("{}", counter.snapshot().getJSONObject("lc").toString())
    }

    /**
     * Each method of each area is counted on its own, calls the SDK made itself under their ":a" name.
     */
    @Test
    fun methodUsage_countsEachMethod() {
        val counter = counterWithConsent()
        counter.recordUsage("sessions", "begin")
        counter.recordUsage("sessions", "begin")
        counter.recordUsage("sessions", "begin:a")
        counter.recordUsage("crashes", "record")
        assertEquals("""{"sessions":{"begin":2,"begin:a":1},"crashes":{"record":1}}""", counter.snapshot().getJSONObject("fu").toString())
    }

    /**
     * Log codes add up; an empty code or a count below 1 is ignored.
     */
    @Test
    fun logCodes_addUp() {
        val counter = newCounter()
        counter.recordLogCode("w701")
        counter.recordLogCode("w701", 3)
        counter.recordLogCode("w702", 0)
        counter.recordLogCode("w703", -2)
        counter.recordLogCode("", 1)
        assertEquals("""{"w701":4}""", counter.snapshot().getJSONObject("lc").toString())
    }

    /**
     * Warnings and errors are counted one by one.
     */
    @Test
    fun warningsAndErrorsAreCounted() {
        val counter = newCounter()
        counter.logWarning()
        counter.logWarning()
        counter.logError()
        assertEquals(2L, counter.countLogWarning)
        assertEquals(1L, counter.countLogError)
    }

    /**
     * The last failed request is kept with its status code and at most 1000 characters of its
     * response; status codes outside 1 to 999 are ignored.
     */
    @Test
    fun failedRequest_keepsTheLastOne() {
        val counter = newCounter()
        counter.logFailedNetworkRequest(404, "not found")
        assertEquals(404, counter.statusCode)
        assertEquals("not found", counter.errorMessage)

        counter.logFailedNetworkRequest(0, "ignored")
        counter.logFailedNetworkRequest(1000, "ignored")
        assertEquals(404, counter.statusCode)
        assertEquals("not found", counter.errorMessage)

        counter.logFailedNetworkRequest(500, null)
        assertEquals(500, counter.statusCode)
        assertEquals("", counter.errorMessage)

        counter.logFailedNetworkRequest(999, "x".repeat(1500))
        assertEquals(999, counter.statusCode)
        assertEquals("x".repeat(1000), counter.errorMessage)
    }

    /**
     * The longest run of backoffs is raised at every backoff, w320 is recorded for each backoff and
     * w321 for each one that continues a run. Only an answer in time ends a run; saving does not.
     */
    @Test
    fun backoff_longestRunIsKeptWhileItGrows() {
        val counter = newCounter()
        counter.logBackoffRequest()
        counter.logBackoffRequest()
        counter.saveState()
        counter.logBackoffRequest()
        assertEquals(3, counter.consecutiveBackoffRequest)

        counter.logConsecutiveBackoffRequest()
        counter.logBackoffRequest()
        assertEquals(4L, counter.countBackoffRequest)
        assertEquals(3, counter.consecutiveBackoffRequest)
        assertEquals(4, code(counter, "w320"))
        assertEquals(2, code(counter, "w321"))
    }

    /**
     * A stored state that is not valid JSON is reset and reported as e503.
     */
    @Test
    fun malformedStoredState_isResetAndReportedAsE503() {
        store.setHealthCheckCounterState("{not json")
        val counter = newCounter()
        assertEquals(1, code(counter, "e503"))
        assertEquals("", store.getHealthCheckCounterState())
    }

    /**
     * Stored values of the wrong type are ignored.
     */
    @Test
    fun storedValuesOfTheWrongTypeAreIgnored() {
        store.setHealthCheckCounterState("""{"LWar":"3","RStatC":"404","REMsg":5,"CBReq":true,"MU":{"events":{"record":"7"},"views":3},"LC":{"w701":false}}""")
        val counter = newCounter()
        assertEquals("""{"el":0,"wl":0,"sc":-1,"em":"","bom":0,"cbom":0,"fu":{},"lc":{}}""", counter.snapshot().toString())
    }

    /**
     * An automatically detected crash is counted in storage without the health check counters, and
     * the next start reports it as crashes / record:a, stores it with the counters and sets the
     * stored crash count back to 0.
     */
    @Test
    fun automaticCrashOfThePreviousRun_isReportedAsRecordA() {
        store.incrementAutomaticCrashCount()
        store.incrementAutomaticCrashCount()

        val counter = newCounter()

        assertEquals(2, usage(counter, "crashes", "record:a"))
        assertEquals(0, store.takeAutomaticCrashCount())
        assertEquals(2, JSONObject(store.getHealthCheckCounterState()).getJSONObject("MU").getJSONObject("crashes").getInt("record:a"))
    }

    /**
     * While an automatic crash is reported, nothing is counted, so the crash path never calls into
     * the counters. A backoff still counts, without its log code.
     */
    @Test
    fun stopRecordingForCrash_ignoresEveryCount() {
        val counter = counterWithConsent()
        counter.stopRecordingForCrash()
        counter.logWarning()
        counter.logError()
        counter.recordLogCode("w700")
        counter.recordLogCode("w700", 2)
        counter.recordLogCode("w700", "events")
        counter.recordUsage("events", "record")
        counter.logBackoffRequest()

        assertEquals(0L, counter.countLogWarning)
        assertEquals(0L, counter.countLogError)
        assertEquals(0, code(counter, "w700"))
        assertEquals(0, code(counter, "w320"))
        assertEquals(0, usage(counter, "events", "record"))
        assertEquals(1L, counter.countBackoffRequest)
    }

    /**
     * A count stops growing at 65535 until it is reported, also when it was stored above that.
     */
    @Test
    fun counts_stopAtTheCap() {
        store.setHealthCheckCounterState("""{"MU":{"events":{"record":70000}}}""")
        val counter = counterWithConsent()
        counter.recordLogCode("w700", 70000)
        counter.recordUsage("events", "record")
        assertEquals(HealthCheckCounter.countCap, code(counter, "w700"))
        assertEquals(HealthCheckCounter.countCap, usage(counter, "events", "record"))
    }

    /**
     * Saved counters come back in a counter over the same storage, in the stored format.
     */
    @Test
    fun saveState_persistsEveryCounter() {
        val counter = counterWithConsent()
        counter.logWarning()
        counter.logError()
        counter.logError()
        counter.logFailedNetworkRequest(429, "slow down")
        counter.logBackoffRequest()
        counter.recordUsage("views", "start")
        counter.recordLogCode("w722")
        counter.saveState()

        assertEquals(
            """{"LWar":1,"LErr":2,"RStatC":429,"REMsg":"slow down","BReq":1,"CBReq":1,"MU":{"views":{"start":1}},"LC":{"w320":1,"w722":1}}""",
            store.getHealthCheckCounterState(),
        )
        assertEquals(counter.snapshot().toString(), newCounter().snapshot().toString())
    }

    /**
     * clearAndSave sets every counter back and stores nothing.
     */
    @Test
    fun clearAndSave_resetsCountersAndStorage() {
        val counter = counterWithConsent()
        counter.logWarning()
        counter.logFailedNetworkRequest(500, "x")
        counter.recordUsage("events", "record")
        counter.recordLogCode("w701")
        counter.saveState()

        counter.clearAndSave()

        assertEquals("""{"el":0,"wl":0,"sc":-1,"em":"","bom":0,"cbom":0,"fu":{},"lc":{}}""", counter.snapshot().toString())
        assertEquals("", store.getHealthCheckCounterState())
        assertNotNull(newCounter().snapshot())
    }
}

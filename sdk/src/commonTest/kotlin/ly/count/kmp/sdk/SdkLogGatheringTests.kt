// Tests for the SDK logs the server asks a device to gather: the top level 'lg' directive of the behavior settings and
// how it is read, the tolerance of the settings answer towards top level keys the SDK does not implement, the lines
// held while nothing is decided, the consent a gathered line needs, how batches reach the request queue, and how a
// device ID change, a stop from the server, the timer, the app leaving the foreground and halt end or flush a gather.
// Ported from the Countly Android SDK's SdkLogGatheringTests, with the batches read from the requests the server
// receives.
package ly.count.kmp.sdk

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRConfig
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRLogGathering
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRTimestamp
import ly.count.kmp.sdk.ModuleConfiguration.Companion.keyRVersion
import ly.count.kmp.sdk.ModuleConfiguration.Companion.logGatheringAllLevels
import ly.count.kmp.sdk.ModuleConfiguration.Companion.logGatheringDefaultBatchSize
import ly.count.kmp.sdk.ModuleConfiguration.Companion.logGatheringMaxBufferedLines
import ly.count.kmp.sdk.ModuleConfiguration.Companion.logGatheringMinBatchSize
import ly.count.kmp.sdk.ModuleConfiguration.LogGatheringState
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class SdkLogGatheringTests {
    private var testServer: TestServer? = null

    /** While set, the behavior settings requests wait for it, as if the server had not answered yet. */
    private var settingsHold: CompletableDeferred<Unit>? = null

    /** While set, the requests carrying a log batch wait for it, as if the server had not answered yet. */
    private var batchHold: CompletableDeferred<Unit>? = null

    @AfterTest
    fun restoreTime() {
        restoreSystemTime()
    }

    // ================ Top Level Key Tolerance ================

    /**
     * A settings answer that carries top level keys beyond 'v', 't' and 'c' is still accepted, as rejecting it would
     * silently discard every setting. With two unknown siblings and the 'lg' directive present, the answer is stored,
     * every inner setting of 'c' applies, the directive is read, and the SDK does not complain about the answer.
     */
    @Test
    fun serverResponse_withExtraTopLevelKeys_isAcceptedAndInnerSettingsApply() = runCountlyTest {
        val warningsAndErrors = mutableListOf<String>()
        //every inner setting off its default, so that "applied" can not be confused with "the answer was thrown away"
        val builder = ServerConfigBuilder()
            .defaults()
            .tracking(false)
            .viewTracking(false)
            .customEventTracking(false)
            .contentZone(true)
            .locationTracking(false)
            .refreshContentZone(false)
            .serverConfigUpdateInterval(8)
            .requestQueueSize(2000)
            .eventQueueSize(200)
            .sessionUpdateInterval(120)
            .contentZoneInterval(60)
            .dropOldRequestTime(1)
            .keyLengthLimit(89)
            .valueSizeLimit(43)
            .segmentationValuesLimit(25)
            .breadcrumbLimit(90)
            .traceLengthLimit(78)
            .traceLinesLimit(89)
            .userPropertyCacheLimit(67)
            //and now the siblings of 'c'
            .logGatheringOn("gather_id_1", "ew", 25)
            .topLevelKey(keyUnsupportedConnectionTest, 1)
            .topLevelKey(keyUnsupportedFuture, "a value this SDK has never heard of")
        answerSettings(builder)
        val countly = Countly().init(config().setLogListener(collectWarningsAndErrors(warningsAndErrors)))
        runCurrent()

        assertNotNull(countly.countlyStore!!.getServerConfig())
        builder.validateAgainst(countly)
        //the directive that travelled next to the unknown keys was read too
        assertGathering(countly, "gather_id_1", "ew", 25)
        assertNoLineContains(
            warningsAndErrors,
            "Config will be ignored",
            "expected number of keys",
            "[$keyUnsupportedConnectionTest]",
            "[$keyUnsupportedFuture]",
        )
        countly.halt()
    }

    /**
     * An unsupported top level key is dropped quietly: it is not stored while 'v', 't', 'c' and 'lg' are, it is not
     * warned about, and it does not keep the 'lg' directive of the same answer from being read.
     */
    @Test
    fun serverResponse_unsupportedTopLevelKey_isNotStoredAndDoesNotBlockLogGathering() = runCountlyTest {
        val warningsAndErrors = mutableListOf<String>()
        answerSettings(ServerConfigBuilder().defaults().logGatheringOn("gather_id_2", "ewi", 30).topLevelKey(keyUnsupportedConnectionTest, 1))
        val countly = Countly().init(config().setLogListener(collectWarningsAndErrors(warningsAndErrors)))
        runCurrent()

        val stored = storedConfig(countly)
        assertTrue(stored.has(keyRVersion))
        assertTrue(stored.has(keyRTimestamp))
        assertTrue(stored.has(keyRConfig))
        assertTrue(stored.has(keyRLogGathering))
        assertFalse(stored.has(keyUnsupportedConnectionTest))
        assertEquals(4, stored.length(), "nothing else was kept either")
        assertNoLineContains(warningsAndErrors, "[$keyUnsupportedConnectionTest]", "Config will be ignored")
        assertGathering(countly, "gather_id_2", "ewi", 30)
        countly.halt()
    }

    // ================ Log Gathering Directive Parsing ================

    /**
     * "lg":{"e":true,"i":...,"l":...,"b":...} turns gathering on with exactly those values, in the configuration module
     * and in the logger; the directive is stored as it arrived, though a later start does not act on it; and
     * "lg":{"e":false} turns gathering off again and resets the id, the levels and the batch size.
     */
    @Test
    fun logGatheringDirective_enabledThenDisabled_isAppliedBothWays() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults().logGatheringOn("gather_id_3", "ewd", 40))
        val countly = Countly().init(config())
        runCurrent()
        assertGathering(countly, "gather_id_3", "ewd", 40)

        val storedDirective = storedConfig(countly).getJSONObject(keyRLogGathering)
        assertTrue(storedDirective.getBoolean("e"))
        assertEquals("gather_id_3", storedDirective.getString("i"))
        assertEquals("ewd", storedDirective.getString("l"))
        assertEquals(40, storedDirective.getInt("b"))

        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringOff())
        assertDecidedAgainstGathering(countly)
        assertFalse(storedConfig(countly).getJSONObject(keyRLogGathering).getBoolean("e"))
        countly.halt()
    }

    /**
     * A directive that can not be acted on decides against gathering rather than arming half of it: "e" true with no
     * "i", with a blank "i", with an "i" that is not a string, and an "e" that is not a boolean next to a good id. A
     * working directive comes in between, so that no assertion can pass because the state was already right.
     */
    @Test
    fun logGatheringDirective_withoutUsableGatherId_doesNotEnableGathering() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults().logGatheringOn("gather_id_4", "ew", 20))
        val countly = Countly().init(config())
        runCurrent()
        assertGathering(countly, "gather_id_4", "ew", 20)

        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringDirective(true, null, "ew", 20))
        assertDecidedAgainstGathering(countly)
        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringOn("gather_id_4", "ew", 20))
        assertGathering(countly, "gather_id_4", "ew", 20)

        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringDirective(true, "   ", "ew", 20))
        assertDecidedAgainstGathering(countly)
        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringOn("gather_id_4", "ew", 20))
        assertGathering(countly, "gather_id_4", "ew", 20)

        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringDirective(true, 42, "ew", 20))
        assertDecidedAgainstGathering(countly)
        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringOn("gather_id_4", "ew", 20))
        assertGathering(countly, "gather_id_4", "ew", 20)

        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringDirective("true", "gather_id_4", "ew", 20))
        assertDecidedAgainstGathering(countly)
        countly.halt()
    }

    /** The id of a directive is used without the blanks around it. */
    @Test
    fun logGatheringDirective_gatherIdIsTrimmed() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults().logGatheringOn("  gather_id_trimmed ", "ew", 20))
        val countly = Countly().init(config())
        runCurrent()

        assertGathering(countly, "gather_id_trimmed", "ew", 20)
        countly.halt()
    }

    /**
     * The levels and the batch size are sanitized, not trusted: a junk, missing or non string "l" means every level;
     * the level characters are lower cased, deduplicated and kept in the order the server sent them, and unknown ones
     * are dropped; "b" is clamped into [10, 500] and is 100 when it is missing or not a number.
     */
    @Test
    fun logGatheringDirective_levelsAndBatchSize_areSanitized() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults().logGatheringOn("gather_id_5", "xyz!", 100))
        val countly = Countly().init(config())
        runCurrent()
        assertGathering(countly, "gather_id_5", logGatheringAllLevels, 100) // nothing usable in the levels, so all of them

        //every step moves the levels away from the previous ones, so no assertion can pass because the state was right
        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringOn("gather_id_5", "ew", 100))
        assertGathering(countly, "gather_id_5", "ew", 100)
        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringDirective(true, "gather_id_5", null, 100))
        assertGathering(countly, "gather_id_5", logGatheringAllLevels, 100) // no levels at all, so all of them

        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringOn("gather_id_5", "ew", 100))
        assertGathering(countly, "gather_id_5", "ew", 100)
        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringDirective(true, "gather_id_5", 5, 100))
        assertGathering(countly, "gather_id_5", logGatheringAllLevels, 100) // levels that are not even a string

        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringOn("gather_id_5", "EWID", 100))
        assertGathering(countly, "gather_id_5", "ewid", 100) // lower cased
        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringOn("gather_id_5", "wweeww", 100))
        assertGathering(countly, "gather_id_5", "we", 100) // deduplicated, in the order the server sent them
        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringOn("gather_id_5", "vq d", 100))
        assertGathering(countly, "gather_id_5", "vd", 100) // the unknown characters go, the known ones stay

        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringOn("gather_id_5", "ew", 1))
        assertGathering(countly, "gather_id_5", "ew", logGatheringMinBatchSize) // clamped up
        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringOn("gather_id_5", "ew", 9999))
        assertGathering(countly, "gather_id_5", "ew", logGatheringMaxBufferedLines) // clamped down
        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringOn("gather_id_5", "ew", 250))
        assertGathering(countly, "gather_id_5", "ew", 250) // a value inside the range is used as it is
        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringDirective(true, "gather_id_5", "ew", "250"))
        assertGathering(countly, "gather_id_5", "ew", logGatheringDefaultBatchSize) // a batch size that is not a number
        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringOn("gather_id_5", "ew", 250))
        assertGathering(countly, "gather_id_5", "ew", 250)
        pushSettings(countly, ServerConfigBuilder().defaults().logGatheringDirective(true, "gather_id_5", "ew", null))
        assertGathering(countly, "gather_id_5", "ew", logGatheringDefaultBatchSize) // no batch size at all
        countly.halt()
    }

    // ================ Configuration Merge ================

    /**
     * A later answer with a small inner 'c' replaces the stored settings, so a setting it leaves out goes back to the
     * developer's value, and its 'lg' directive is carried into the replacement. A later answer without any 'lg' does
     * not leave the previous directive behind: an outdated gather id would keep being sent to a server that forgot it.
     */
    @Test
    fun logGathering_survivesAConfigReplacement_andIsDroppedWhenTheNextResponseOmitsIt() = runCountlyTest {
        answerSettings(
            ServerConfigBuilder().defaults().requestQueueSize(1500).logGatheringOn("gather_id_6", "ew", 25).topLevelKey(keyUnsupportedConnectionTest, 1),
        )
        val countly = Countly().init(config())
        runCurrent()
        assertGathering(countly, "gather_id_6", "ew", 25)
        assertEquals(1500, countly.moduleConfiguration!!.currentVMaxRequestQueueSize)

        //an answer with a single inner setting in it, and the same directive next to it
        pushSettings(countly, ServerConfigBuilder().tracking(false).logGatheringOn("gather_id_6", "ew", 25))
        assertFalse(countly.moduleConfiguration!!.getTrackingEnabled())
        assertEquals(1000, countly.moduleConfiguration!!.currentVMaxRequestQueueSize, "replaced: back to the developer's value")
        assertGathering(countly, "gather_id_6", "ew", 25)
        assertTrue(storedConfig(countly).has(keyRLogGathering))

        //the same again, only this time the server sends no directive at all
        pushSettings(countly, ServerConfigBuilder().tracking(true).withoutLogGathering())
        assertTrue(countly.moduleConfiguration!!.getTrackingEnabled())
        assertEquals(1000, countly.moduleConfiguration!!.currentVMaxRequestQueueSize)
        assertFalse(storedConfig(countly).has(keyRLogGathering), "the directive is gone, not remembered")
        assertDecidedAgainstGathering(countly)
        countly.halt()
    }

    // ================ The Tri State ================

    /**
     * A stored directive decides nothing, even when it arms gathering: only a live answer does, so that a start never
     * uploads lines of a gather the server may have stopped. With an armed directive stored and a server that has not
     * answered, the state is undecided, the stored id is not adopted, and the init lines are held speculatively.
     */
    @Test
    fun logGathering_storedConfigWithArmedDirective_isIgnoredAndStaysUndecided() = runCountlyTest {
        val config = config()
        storeSettings(config, ServerConfigBuilder().defaults().logGatheringOn("stored_gather_id", "ewidv", 40))
        holdSettingsAnswers()
        val countly = Countly().init(config)
        runCurrent()

        val configuration = countly.moduleConfiguration!!
        assertEquals(LogGatheringState.UNDECIDED, configuration.getLogGatheringState())
        assertNull(configuration.getLogGatheringId(), "the stored id must not leak through")
        assertEquals(logGatheringDefaultBatchSize, configuration.getLogGatheringBatchSize())

        assertEquals(LogGatheringState.UNDECIDED, countly.L.logGatheringState)
        assertFalse(countly.L.isGatheringLogs())
        assertTrue(countly.L.isCapturingLogs())
        assertTrue(countly.L.heldLogLineCount() > 0)
        countly.halt()
    }

    /**
     * Stored settings without 'lg' leave the SDK undecided, not off: it invents no gather id, levels or batch size,
     * keeps capturing, and holds the lines init logged, which is why the undecided state exists.
     */
    @Test
    fun logGathering_storedConfigWithoutDirective_staysUndecidedAndKeepsCapturing() = runCountlyTest {
        val config = config()
        storeSettings(config, ServerConfigBuilder().defaults())
        holdSettingsAnswers()
        val countly = Countly().init(config)
        runCurrent()

        val configuration = countly.moduleConfiguration!!
        assertEquals(LogGatheringState.UNDECIDED, configuration.currentVLogGatheringState)
        assertEquals(LogGatheringState.UNDECIDED, configuration.getLogGatheringState())
        assertNull(configuration.getLogGatheringId())
        assertEquals(logGatheringAllLevels, configuration.getLogGatheringLevels())
        assertEquals(logGatheringDefaultBatchSize, configuration.getLogGatheringBatchSize())

        assertEquals(LogGatheringState.UNDECIDED, countly.L.logGatheringState)
        assertFalse(countly.L.isGatheringLogs())
        assertTrue(countly.L.isCapturingLogs(), "still capturing, speculatively")
        assertTrue(countly.L.heldLogLineCount() > 0, "and holding what init logged")
        countly.halt()
    }

    /** A stored directive leaves the SDK undecided until the server answers, and is itself kept across the start. */
    @Test
    fun logGathering_storedConfigWithDirective_staysUndecidedUntilTheServerAnswers() = runCountlyTest {
        val config = config()
        storeSettings(config, ServerConfigBuilder().defaults().logGatheringOn("gather_id_7", "ewi", 35))
        holdSettingsAnswers()
        val countly = Countly().init(config)
        runCurrent()

        assertEquals(LogGatheringState.UNDECIDED, countly.moduleConfiguration!!.currentVLogGatheringState)
        assertNull(countly.moduleConfiguration!!.getLogGatheringId())
        assertFalse(countly.L.isGatheringLogs())
        assertTrue(countly.L.isCapturingLogs(), "speculatively, waiting for the server")
        assertTrue(countly.L.heldLogLineCount() > 0, "holding what init logged")
        assertTrue(storedConfig(countly).has(keyRLogGathering), "and the stored directive survived the start")

        answerSettings(gatheringResponse(false))
        settingsHold!!.complete(Unit)
        runCurrent()
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringMinBatchSize)
        countly.halt()
    }

    /**
     * A fetch that fails decides against gathering: no directive can arrive in this run, and nothing else would tell
     * the logger to let go of the lines it holds.
     */
    @Test
    fun logGathering_failedFetch_decidesGatheringOff() = runCountlyTest {
        server().fail("/o/sdk", IllegalStateException("no connection"))
        val countly = Countly().init(config())
        runCurrent()

        assertEquals(LogGatheringState.NOT_GATHERING, countly.moduleConfiguration!!.getLogGatheringState())
        assertDecidedAgainstGathering(countly)
        assertEquals(0, countly.L.heldLogLineCount())
        assertFalse(countly.L.isCapturingLogs())
        countly.halt()
    }

    /** An answer without 'lg' is the server saying no: the state is decided and every speculatively held line goes. */
    @Test
    fun logGathering_serverResponseWithoutDirective_decidesGatheringOff() = runCountlyTest {
        answerSettings(ServerConfigBuilder().defaults())
        val countly = Countly().init(config())
        runCurrent()

        assertNotNull(countly.countlyStore!!.getServerConfig())
        assertEquals(LogGatheringState.NOT_GATHERING, countly.moduleConfiguration!!.currentVLogGatheringState)
        assertDecidedAgainstGathering(countly)
        assertEquals(0, countly.L.heldLogLineCount(), "the speculative buffer was dropped")
        countly.halt()
    }

    /**
     * Without behavior settings requests no directive can ever arrive, so init decides against gathering and drops
     * the lines held so far.
     */
    @Test
    fun logGathering_settingsRequestsDisabled_decidesGatheringOff() = runCountlyTest {
        val countly = Countly().init(config().disableSDKBehaviorSettingsUpdates())
        runCurrent()

        assertDecidedAgainstGathering(countly)
        assertEquals(0, countly.L.heldLogLineCount())
        assertEquals(0, countly.L.awaitingConsentLineCount())
        countly.halt()
    }

    /** In temporary device ID mode no settings are fetched in this run, which decides against gathering. */
    @Test
    fun logGathering_temporaryDeviceIdMode_decidesGatheringOff() = runCountlyTest {
        answerSettings(gatheringResponse(false))
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server(), deviceId = null).enableTemporaryDeviceIdMode())
        runCurrent()

        assertTrue(settingsRequests().isEmpty())
        assertDecidedAgainstGathering(countly)
        assertEquals(0, countly.L.heldLogLineCount())
        countly.halt()
    }

    // ================ Consent ================

    /**
     * A gathered line needs the consent of the feature it comes from, decided when it is logged. With only the
     * sessions consent, the session lines are uploaded, while the lines quoting event keys, segmentation and view
     * names, and the consent lines, stay on the device; the developer's own log still gets the event key and the view
     * name, but never the segmentation: an event refused for consent is not recorded, and only a recorded event logs
     * it. Once the events and users consent are given, the event and consent lines are uploaded, while the view lines
     * wait for their consent; an event recorded then logs its segmentation, and that line is uploaded.
     */
    @Test
    fun logGathering_onlySessionsConsent_uploadsOnlyTheLinesItCovers() = runCountlyTest {
        val localLogLines = mutableListOf<String>()
        val countly = initGathering(arrayOf(Countly.CountlyFeatureNames.sessions), logListener = { message, _ -> localLogLines += message })
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringMinBatchSize)

        recordLinesCarryingUserData(countly)
        uploadEverythingGathered(countly)
        assertSomeLineContains(uploadedLines(), "[ModuleSessions]")
        assertNoLineContains(uploadedLines(), secretEventKey, secretSegmentationValue, secretViewName, "[ModuleConsent]")
        assertSomeLineContains(localLogLines, secretEventKey)
        assertSomeLineContains(localLogLines, secretViewName)
        assertNoLineContains(localLogLines, secretSegmentationValue)

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.events, Countly.CountlyFeatureNames.users))
        uploadEverythingGathered(countly)
        assertSomeLineContains(uploadedLines(), secretEventKey)
        assertSomeLineContains(uploadedLines(), "[ModuleConsent]")
        assertNoLineContains(uploadedLines(), secretViewName, secretSegmentationValue)

        countly.events().recordEvent(secretEventKey, TestUtils.map("secret", secretSegmentationValue))
        uploadEverythingGathered(countly)
        assertSomeLineContains(uploadedLines(), secretSegmentationValue)
        assertNoLineContains(uploadedLines(), secretViewName)

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.views))
        uploadEverythingGathered(countly)
        assertSomeLineContains(uploadedLines(), secretViewName)
        countly.halt()
    }

    /**
     * Gathered lines never carry what the server settings or consent keep out of the data: a segmentation key the
     * filter blocks, and a location while location tracking is off. The filtered event itself is still logged.
     */
    @Test
    fun logGathering_blockedSegmentationAndLocation_neverReachTheGatheredLines() = runCountlyTest {
        val settings = gatheringResponse(false)
            .segmentationFilterList(setOf("secret"), false)
            .locationTracking(false)
        val countly = initGathering(null, settings)

        countly.events().recordEvent(secretEventKey, TestUtils.map("secret", secretSegmentationValue, "visible", "visible_value"))
        countly.location().setLocation("TR", "cly_secret_city", "41.0151,28.9795", "10.20.30.40")
        uploadEverythingGathered(countly)

        val uploaded = uploadedLines()
        assertSomeLineContains(uploaded, "visible_value")
        assertNoLineContains(uploaded, secretSegmentationValue, "cly_secret_city", "41.0151,28.9795", "10.20.30.40")
        countly.halt()
    }

    /**
     * The events consent lets the event lines go and nothing else: the user profile lines wait for the users consent,
     * the view lines for the views consent, and the lines that can quote anything for the events and users consent.
     * The view event the events module logs counts as a view line.
     */
    @Test
    fun logGathering_onlyEventsConsent_uploadsOnlyTheEventLines() = runCountlyTest {
        val countly = initGathering(arrayOf(Countly.CountlyFeatureNames.events))
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringMinBatchSize)

        recordLinesCarryingUserData(countly)
        uploadEverythingGathered(countly)

        assertSomeLineContains(uploadedLines(), secretEventKey)
        assertNoLineContains(uploadedLines(), "[UserProfile]", "[ModuleConsent]", secretViewName)
        countly.halt()
    }

    /** The users consent lets the user profile lines go and nothing else. */
    @Test
    fun logGathering_onlyUsersConsent_uploadsOnlyTheUserProfileLines() = runCountlyTest {
        val countly = initGathering(arrayOf(Countly.CountlyFeatureNames.users))
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringMinBatchSize)

        recordLinesCarryingUserData(countly)
        uploadEverythingGathered(countly)

        assertSomeLineContains(uploadedLines(), "[UserProfile]")
        assertNoLineContains(uploadedLines(), secretEventKey, secretSegmentationValue, "[ModuleConsent]")
        countly.halt()
    }

    /** With the events and the users consent, the lines no single feature is found for go too; a view line does not. */
    @Test
    fun logGathering_eventsAndUsersConsent_uploadsAllButTheViewLines() = runCountlyTest {
        val countly = initGathering(arrayOf(Countly.CountlyFeatureNames.events, Countly.CountlyFeatureNames.users))
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringMinBatchSize)

        recordLinesCarryingUserData(countly)
        uploadEverythingGathered(countly)

        assertSomeLineContains(uploadedLines(), secretEventKey)
        assertSomeLineContains(uploadedLines(), "[ModuleConsent]")
        assertSomeLineContains(uploadedLines(), unattributedLine)
        assertNoLineContains(uploadedLines(), secretViewName)
        countly.halt()
    }

    /** An integration that does not require consent counts as consenting to everything, so every line is uploaded. */
    @Test
    fun logGathering_consentNotRequired_uploadsTheGatheredLines() = runCountlyTest {
        val countly = initGathering(null)
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringMinBatchSize)

        recordLinesCarryingUserData(countly)
        uploadEverythingGathered(countly)

        assertSomeLineContains(uploadedLines(), secretEventKey)
        assertSomeLineContains(uploadedLines(), secretViewName)
        assertSomeLineContains(uploadedLines(), unattributedLine)
        countly.halt()
    }

    /** The server can lift the consent requirement, and from then on every held line is consented and uploaded. */
    @Test
    fun logGathering_consentNoLongerRequired_releasesTheHeldLines() = runCountlyTest {
        val countly = initGathering(arrayOf(Countly.CountlyFeatureNames.sessions))
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringMinBatchSize)

        recordLinesCarryingUserData(countly)
        uploadEverythingGathered(countly)
        assertNoLineContains(uploadedLines(), secretEventKey, secretViewName)

        pushSettings(countly, gatheringResponse(false))
        uploadEverythingGathered(countly)
        assertSomeLineContains(uploadedLines(), secretEventKey)
        assertSomeLineContains(uploadedLines(), secretViewName)
        countly.halt()
    }

    /** A line whose consent is given only after it was logged waits for it, and is uploaded in the order it was logged. */
    @Test
    fun logGathering_linesReleasedByConsent_keepTheOrderTheyWereLoggedIn() = runCountlyTest {
        val countly = initGathering(arrayOf(Countly.CountlyFeatureNames.sessions), settings = gatheringResponse(true, logGatheringMaxBufferedLines))
        uploadEverythingGathered(countly)

        countly.L.d("[ModuleSessions] ordered line 1")
        countly.L.d("[ModuleEvents] ordered line 2")
        countly.L.d("[ModuleSessions] ordered line 3")
        assertTrue(countly.L.awaitingConsentLineCount() >= 1)
        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.events))
        uploadEverythingGathered(countly)

        val ordered = uploadedLines().filter { it.contains("ordered line") }
        assertEquals(listOf("[ModuleSessions] ordered line 1", "[ModuleEvents] ordered line 2", "[ModuleSessions] ordered line 3"), ordered)
        countly.halt()
    }

    // ================ Device ID Change ================

    /**
     * A gather belongs to the user it was armed for. A change with merge keeps it going; a change without merge
     * queues everything gathered, several batches of at most the batch size here, under the device ID that is still
     * the current one, and stops gathering, after which nothing more is uploaded.
     */
    @Test
    fun logGathering_deviceIdChangeWithoutMerge_flushesUnderTheOldIdAndStops() = runCountlyTest {
        //a batch larger than what is logged below, so only the change itself can make those lines go out
        val countly = initGathering(null, gatheringResponse(false, logGatheringDefaultBatchSize))
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringDefaultBatchSize)

        countly.deviceId().changeWithMerge("cly_merged_device_id")
        runCurrent()
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringDefaultBatchSize)
        uploadEverythingGathered(countly)

        repeat(40) { recordLinesCarryingUserData(countly) }
        countly.deviceId().changeWithoutMerge("cly_new_device_id")

        val queuedBatches = storedLogBatches(countly)
        assertTrue(queuedBatches.size >= 3, "batches:[${queuedBatches.size}]")
        for (batch in queuedBatches) {
            assertEquals("cly_merged_device_id", batch["device_id"])
            val lines = linesOf(listOf(JSONObject(batch.getValue(ModuleLog.keySdkLogs))))
            assertTrue(lines.size <= logGatheringDefaultBatchSize, "lines:[${lines.size}]")
        }
        assertSomeLineContains(linesOf(queuedBatches.map { JSONObject(it.getValue(ModuleLog.keySdkLogs)) }), secretEventKey)
        assertDecidedAgainstGathering(countly)
        assertEquals(0, countly.L.heldLogLineCount())

        runCurrent()
        val sentBatches = logBatches().size
        recordLinesCarryingUserData(countly)
        countly.L.flushGatheredLogs()
        runCurrent()
        assertEquals(sentBatches, logBatches().size)
        countly.halt()
    }

    /**
     * Lines waiting for their consent belong to the user the gather was armed for as well, so a change without merge
     * drops them instead of leaving them for the consent of the next user.
     */
    @Test
    fun logGathering_deviceIdChangeWithoutMerge_dropsTheLinesAwaitingConsent() = runCountlyTest {
        val countly = initGathering(arrayOf(Countly.CountlyFeatureNames.sessions))
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringMinBatchSize)

        recordLinesCarryingUserData(countly)
        assertTrue(countly.L.awaitingConsentLineCount() > 0)

        countly.deviceId().changeWithoutMerge("cly_new_device_id")
        assertEquals(0, countly.L.awaitingConsentLineCount())
        assertDecidedAgainstGathering(countly)

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.events, Countly.CountlyFeatureNames.users))
        runCurrent()
        assertSomeLineContains(uploadedLines(), "[ModuleSessions]")
        assertNoLineContains(uploadedLines(), secretEventKey, secretSegmentationValue)
        for (request in logBatchRequests()) {
            assertTrue(request.params["device_id"] != "cly_new_device_id")
        }
        countly.halt()
    }

    /**
     * Lines captured while nothing is decided are the current user's too, so a change without merge drops them,
     * leaving nothing of the previous user for a directive that arrives later.
     */
    @Test
    fun logGathering_deviceIdChangeWithoutMergeWhileUndecided_dropsTheSpeculativeLines() = runCountlyTest {
        holdSettingsAnswers()
        val countly = Countly().init(config())
        runCurrent()
        assertEquals(LogGatheringState.UNDECIDED, countly.L.logGatheringState)
        assertTrue(countly.L.heldLogLineCount() > 0)

        countly.deviceId().changeWithoutMerge("cly_new_device_id")

        assertDecidedAgainstGathering(countly)
        assertEquals(0, countly.L.heldLogLineCount())
        assertEquals(0, countly.L.awaitingConsentLineCount())
        countly.halt()
    }

    /**
     * A gather is armed for the device the settings were requested for. An answer that arrives only after a change
     * without merge does not arm the next user, while the rest of the answer still applies.
     */
    @Test
    fun logGathering_answerRequestedBeforeDeviceIdChange_doesNotArmTheNextUser() = runCountlyTest {
        holdSettingsAnswers()
        val countly = Countly().init(config())
        runCurrent()
        assertEquals(1, settingsRequests().size)

        countly.deviceId().changeWithoutMerge("cly_new_device_id")
        answerSettings(gatheringResponse(false).requestQueueSize(1500))
        settingsHold!!.complete(Unit)
        runCurrent()

        assertDecidedAgainstGathering(countly)
        assertEquals(1500, countly.moduleConfiguration!!.currentVMaxRequestQueueSize)
        countly.halt()
    }

    /**
     * An answer requested before a change with merge decides nothing about gathering, as it was asked for another
     * device ID. While gathering is still undecided, the settings are fetched again for the current device ID, and that
     * answer arms the gather.
     */
    @Test
    fun logGathering_answerRequestedBeforeAMerge_isFetchedAgainForTheCurrentDeviceId() = runCountlyTest {
        holdSettingsAnswers()
        val countly = Countly().init(config())
        runCurrent()

        countly.deviceId().changeWithMerge("cly_merged_device_id")
        runCurrent()
        answerSettings(gatheringResponse(false))
        settingsHold!!.complete(Unit)
        runCurrent()

        val requests = settingsRequests()
        assertEquals(2, requests.size)
        assertEquals(TestUtils.commonDeviceId, requests[0].params["device_id"])
        assertEquals("cly_merged_device_id", requests[1].params["device_id"])
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringMinBatchSize)
        countly.halt()
    }

    /** With tracking off and gathering on, a change without merge queues no batch, and drops what it held. */
    @Test
    fun logGathering_deviceIdChangeWithoutMergeWhileTrackingIsOff_queuesNothing() = runCountlyTest {
        val countly = initGathering(null, gatheringResponse(false).tracking(false))
        recordLinesCarryingUserData(countly)
        assertTrue(countly.L.heldLogLineCount() > 0)

        countly.deviceId().changeWithoutMerge("cly_new_device_id")

        assertTrue(storedLogBatches(countly).isEmpty())
        assertDecidedAgainstGathering(countly)
        assertEquals(0, countly.L.heldLogLineCount())
        countly.halt()
    }

    // ================ Delivery ================

    /**
     * While tracking is off a delivery can send nothing, so a full buffer does not make each further line ask for a
     * delivery, each logging why it sent nothing. Once an answer turns tracking back on, the held batches go out
     * without waiting for the timer.
     */
    @Test
    fun logGathering_linesHeldBackByTracking_queueNoDeliveryPerLineAndGoOutOnceItIsBack() = runCountlyTest {
        val localLogLines = mutableListOf<String>()
        val countly = initGathering(null, gatheringResponse(false).tracking(false), logListener = { message, _ -> localLogLines += message })
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringMinBatchSize)

        repeat(5) { recordLinesCarryingUserData(countly) }
        countly.L.flushGatheredLogs()
        runCurrent()

        val heldBackDeliveries = localLogLines.count { it.contains("tracking is disabled, keeping the gathered lines buffered") }
        assertTrue(heldBackDeliveries in 1..5, "held back deliveries:[$heldBackDeliveries]")
        assertTrue(logBatches().isEmpty())

        pushSettings(countly, gatheringResponse(false))
        assertSomeLineContains(uploadedLines(), secretEventKey)
        countly.halt()
    }

    /**
     * The server takes one last batch of a stopped gather under its id, so the lines held when the stop arrives go
     * out once with the old id, and nothing is gathered or uploaded after that.
     */
    @Test
    fun logGathering_stopFromTheServer_uploadsTheHeldLinesOnceUnderTheOldGatherId() = runCountlyTest {
        //a batch size no test reaches, so the lines are still held when the stop arrives
        val countly = initGathering(null, gatheringResponse(false, logGatheringMaxBufferedLines))
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringMaxBufferedLines)
        uploadEverythingGathered(countly)
        val batchesBefore = logBatches().size

        recordLinesCarryingUserData(countly)
        assertTrue(countly.L.heldLogLineCount() > 0)
        runCurrent()
        assertEquals(batchesBefore, logBatches().size)

        pushSettings(countly, ServerConfigBuilder().defaults().consentRequired(false).withoutLogGathering())
        assertDecidedAgainstGathering(countly)
        val tail = logBatches().drop(batchesBefore)
        assertEquals(listOf(gatherId), tail.map { it.getString(ModuleLog.keyBatchGatherId) })
        assertSomeLineContains(linesOf(tail), secretEventKey)
        assertEquals(0, countly.L.heldLogLineCount())

        recordLinesCarryingUserData(countly)
        countly.L.flushGatheredLogs()
        runCurrent()
        assertEquals(batchesBefore + 1, logBatches().size)
        assertEquals(0, countly.L.heldLogLineCount())
        countly.halt()
    }

    /**
     * Only one batch waits in the request queue at a time. While it is unsent, as when the device is offline, the next
     * lines stay in the bounded buffer instead of filling the queue; once it is sent, the next batch goes out.
     */
    @Test
    fun logGathering_aBatchStillInTheQueue_holdsTheNextOneBack() = runCountlyTest {
        server().fail("/i", IllegalStateException("offline"))
        val countly = initGathering(null)
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringMinBatchSize)

        repeat(5) { recordLinesCarryingUserData(countly) }
        countly.L.flushGatheredLogs()
        runCurrent()
        assertEquals(1, storedLogBatches(countly).size)
        assertTrue(countly.L.heldLogLineCount() >= logGatheringMinBatchSize)

        countly.L.flushGatheredLogs()
        runCurrent()
        assertEquals(1, storedLogBatches(countly).size, "the next batch waits for the one in the queue")

        val receivedBefore = server().received.size
        server().respond("/i")
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()
        assertTrue(logBatchRequests().drop(countOfLogBatchRequests(receivedBefore)).size >= 2, "the waiting batch and the next one were sent")
        countly.halt()
    }

    /**
     * A backlog of several batches drains on its own: each time the request queue has sent the waiting batch, the
     * delivery goes on with the next one, the partial remainder included, until every held line is sent.
     */
    @Test
    fun logGathering_backlogDrainsEachTimeTheQueueIsSent() = runCountlyTest {
        server().fail("/i", IllegalStateException("offline"))
        val countly = initGathering(null)
        var logged = 0
        while (countly.L.heldLogLineCount() < 3 * logGatheringMinBatchSize) {
            countly.L.d("[ModuleEvents] backlog line ${logged++}")
        }
        countly.L.flushGatheredLogs()
        runCurrent()
        assertEquals(1, storedLogBatches(countly).size)

        val receivedBefore = server().received.size
        server().respond("/i")
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()

        val drained = logBatchRequests().drop(countOfLogBatchRequests(receivedBefore))
        assertTrue(drained.size >= 3, "the backlog took several batches, sent:[${drained.size}]")
        val uploaded = linesOf(drained.map { JSONObject(it.params.getValue(ModuleLog.keySdkLogs)) }) + linesOf(logBatches())
        for (line in 0 until logged) {
            assertTrue("[ModuleEvents] backlog line $line" in uploaded, "line $line was not sent")
        }
        assertTrue(storedLogBatches(countly).isEmpty())
        countly.halt()
    }

    /**
     * While undecided every level is captured and the buffer drops its oldest lines once full. Those drops count into
     * 'd' only for the levels the adopted gather asks for: a gather of the errors only reports almost none of them.
     */
    @Test
    fun logGathering_dropsWhileUndecided_countOnlyForTheLevelsTheGatherAsksFor_errors() = runCountlyTest {
        val reported = reportedDropsAfterAdopting("e")
        assertTrue(reported < 10, "reported:[$reported]")
    }

    /** As above, a gather of every level reports the drops of every level. */
    @Test
    fun logGathering_dropsWhileUndecided_countOnlyForTheLevelsTheGatherAsksFor_everyLevel() = runCountlyTest {
        val reported = reportedDropsAfterAdopting(logGatheringAllLevels)
        assertTrue(reported >= 100, "reported:[$reported]")
    }

    /**
     * An answer that arrives while init is still running starts the gather right away, but its batches wait until init
     * has finished, as only then can the request queue be used: the lines init logged go out after that, full batches
     * held back included.
     */
    @Test
    fun logGathering_answerDuringInit_sendsTheInitLinesOnceInitFinishes() = runCountlyTest {
        //no inner settings, so the answer changes no setting and asks nothing of the instance while init holds it
        answerSettings(ServerConfigBuilder().logGatheringOn(gatherId, logGatheringAllLevels, logGatheringMinBatchSize))
        val countly = Countly()
        val config = config()
        var gatheringDuringInit = false
        var heldDuringInit = 0
        var batchesDuringInit = -1
        config.testModuleListener = AnswersDuringInit(countly, config, testScheduler) {
            gatheringDuringInit = countly.L.isGatheringLogs()
            heldDuringInit = countly.L.heldLogLineCount()
            batchesDuringInit = storedLogBatches(countly).size + logBatchRequests().size
        }
        countly.init(config)
        runCurrent()

        assertTrue(gatheringDuringInit, "the answer was acted on during init")
        assertTrue(heldDuringInit >= logGatheringMinBatchSize, "held during init:[$heldDuringInit]")
        assertEquals(0, batchesDuringInit, "nothing is queued before init finishes")
        assertGathering(countly, gatherId, logGatheringAllLevels, logGatheringMinBatchSize)
        assertSomeLineContains(uploadedLines(), "[Init] About to call module 'initFinished'")
        countly.halt()
    }

    /** A batch carries the gather id, the dropped line count, and each line's time, level and message. */
    @Test
    fun logGathering_batchPayload_carriesTheGatherIdTheDropsAndEachLine() = runCountlyTest {
        TestClock(1_700_000_000_000L).install()
        val countly = initGathering(null, gatheringResponse(false, logGatheringMaxBufferedLines))
        uploadEverythingGathered(countly)
        val batchesBefore = logBatches().size

        countly.L.e("[ModuleEvents] payload line")
        countly.L.flushGatheredLogs()
        runCurrent()

        val batch = logBatches().drop(batchesBefore).single()
        assertEquals(gatherId, batch.getString(ModuleLog.keyBatchGatherId))
        assertEquals(0, batch.getInt(ModuleLog.keyBatchDroppedCount))
        val lines = batch.getJSONArray(ModuleLog.keyBatchLines)
        val payloadLine = (0 until lines.length()).map { lines.getJSONObject(it) }.single { it.getString(ModuleLog.keyLineMessage) == "[ModuleEvents] payload line" }
        assertEquals(1_700_000_000_000L, payloadLine.getLong(ModuleLog.keyLineTimestamp))
        assertEquals("e", payloadLine.getString(ModuleLog.keyLineLevel))
        countly.halt()
    }

    /** A line's time is moved back by the instance's timestamp offset, also the time of a line logged before init. */
    @Test
    fun logGathering_lineTimesFollowTheTimestampOffset() = runCountlyTest {
        TestClock(1_700_000_000_000L).install()
        answerSettings(gatheringResponse(false, logGatheringMaxBufferedLines))
        val countly = Countly()
        countly.L.e("[ModuleEvents] line before init")
        countly.init(config().setTimestampOffset(3_600_000L))
        runCurrent()

        countly.L.e("[ModuleEvents] line after init")
        uploadEverythingGathered(countly)

        val times = logBatches().flatMap { batch ->
            val lines = batch.getJSONArray(ModuleLog.keyBatchLines)
            (0 until lines.length()).map { lines.getJSONObject(it) }
        }.filter { it.getString(ModuleLog.keyLineMessage).startsWith("[ModuleEvents] line ") }.map { it.getLong(ModuleLog.keyLineTimestamp) }
        assertEquals(listOf(1_699_996_400_000L, 1_699_996_400_000L), times)
        countly.halt()
    }

    /**
     * A line names no time of the unmoved clock while the instance has a timestamp offset: the text of a line is
     * uploaded as it is, so a time in it is the moved one.
     */
    @Test
    fun logGathering_noLineNamesTheUnmovedTime() = runCountlyTest {
        val clock = TestClock(1_700_000_000_000L)
        clock.install()
        //the settings carry a time of the server's own, which a line quotes with them
        answerSettings(gatheringResponse(false, logGatheringMaxBufferedLines).timestamp(1_500_000_000_000L))
        val appStart = clock.nowMs - 2000
        val config = config().setTimestampOffset(3_600_000L)
        config.apm.enableAppStartTimeTracking().enableManualAppLoadedTrigger().setAppStartTimestampOverride(appStart)
        val countly = Countly().init(config)
        runCurrent()

        countly.apm().setAppIsLoaded()
        val viewId = countly.views().startView("screen")
        countly.views().stopViewWithID(viewId)
        countly.events().recordEvent("event")
        uploadEverythingGathered(countly)

        val lines = uploadedLines()
        assertSomeLineContains(lines, "is getting closed")
        assertSomeLineContains(lines, "Calling 'recordAppStart'")
        //the clock's seconds, which its milliseconds begin with, and those of the app start two seconds before
        assertNoLineContains(lines, "1700000000", "1699999998")
        countly.halt()
    }

    /**
     * Long lines complete a batch by their characters before they reach the batch size, so a batch goes out without a
     * flush and nothing is dropped, even when the batch size in lines would never fit in the buffer.
     */
    @Test
    fun logGathering_longLines_completeABatchBeforeTheBufferDropsThem() = runCountlyTest {
        val countly = initGathering(null, gatheringResponse(false, logGatheringMaxBufferedLines))
        uploadEverythingGathered(countly)
        val batchesBefore = logBatches().size

        for (line in 0 until 100) {
            countly.L.d("[ModuleEvents] long line $line " + "x".repeat(2000))
            runCurrent()
        }

        assertTrue(logBatches().size > batchesBefore, "a batch went out without a flush")
        assertEquals(0, countly.L.droppedLogLineCount)
        uploadEverythingGathered(countly)
        assertEquals(0, logBatches().sumOf { it.getInt(ModuleLog.keyBatchDroppedCount) })
        assertEquals(100, uploadedLines().count { it.startsWith("[ModuleEvents] long line ") })
        countly.halt()
    }

    /** A gathered message is cut at 4096 characters, the most the server stores of one. */
    @Test
    fun logGathering_longMessage_isCutAtTheLengthTheServerStores() = runCountlyTest {
        val countly = initGathering(null, gatheringResponse(false, logGatheringMaxBufferedLines))
        uploadEverythingGathered(countly)

        val longMessage = "[ModuleEvents] " + "x".repeat(5000)
        countly.L.d(longMessage)
        uploadEverythingGathered(countly)

        val uploaded = uploadedLines().single { it.startsWith("[ModuleEvents] xxx") }
        assertEquals(ModuleLog.maxMessageLength, uploaded.length)
        assertEquals(longMessage.take(ModuleLog.maxMessageLength), uploaded)
        countly.halt()
    }

    /**
     * While a batch waits in the queue, the buffer keeps at most 500 lines and drops the oldest; the drops are
     * reported in 'd' by the next batch that goes out, and by no batch after it.
     */
    @Test
    fun logGathering_bufferFullWhileGathering_reportsTheDroppedLines() = runCountlyTest {
        server().fail("/i", IllegalStateException("offline"))
        val countly = initGathering(null, gatheringResponse(false, logGatheringMaxBufferedLines))
        countly.L.flushGatheredLogs()
        runCurrent()
        assertEquals(1, storedLogBatches(countly).size)

        repeat(logGatheringMaxBufferedLines + 50) { countly.L.d("[ModuleEvents] overflow line $it") }
        assertEquals(logGatheringMaxBufferedLines, countly.L.heldLogLineCount())
        assertTrue(countly.L.droppedLogLineCount >= 50)

        val receivedBefore = server().received.size
        server().respond("/i")
        countly.requestQueue().attemptToSendStoredRequests()
        runCurrent()

        val reported = logBatchRequests().drop(countOfLogBatchRequests(receivedBefore))
            .sumOf { JSONObject(it.params.getValue(ModuleLog.keySdkLogs)).getInt(ModuleLog.keyBatchDroppedCount) }
        assertTrue(reported >= 50, "reported:[$reported]")

        countly.L.d("[ModuleEvents] line after the reported drops")
        uploadEverythingGathered(countly)
        val last = logBatches().last { linesOf(listOf(it)).contains("[ModuleEvents] line after the reported drops") }
        assertEquals(0, last.getInt(ModuleLog.keyBatchDroppedCount))
        countly.halt()
    }

    /** The buffer also keeps at most 128 KiB of messages, dropping the oldest lines beyond it. */
    @Test
    fun logGathering_bufferOverTheCharacterCeiling_dropsTheOldestLines() = runCountlyTest {
        server().fail("/i", IllegalStateException("offline"))
        val countly = initGathering(null, gatheringResponse(false, logGatheringMaxBufferedLines))
        countly.L.flushGatheredLogs()
        runCurrent()

        repeat(40) { countly.L.d("[ModuleEvents] " + "c".repeat(4000)) }

        assertTrue(countly.L.heldLogLineCount() <= ModuleLog.gatheredCharCeiling / 4000, "held:[${countly.L.heldLogLineCount()}]")
        assertTrue(countly.L.droppedLogLineCount >= 40 - ModuleLog.gatheredCharCeiling / 4000)
        countly.halt()
    }

    /** While gathering, only the levels the gather asks for are kept. */
    @Test
    fun logGathering_onlyTheLevelsTheGatherAsksForAreKept() = runCountlyTest {
        val countly = initGathering(null, gatheringResponse(false).logGatheringOn(gatherId, "ew", logGatheringMaxBufferedLines))
        uploadEverythingGathered(countly)

        countly.L.v("[ModuleEvents] level line verbose")
        countly.L.d("[ModuleEvents] level line debug")
        countly.L.i("[ModuleEvents] level line info")
        countly.L.w("[ModuleEvents] level line warning")
        countly.L.e("[ModuleEvents] level line error")
        uploadEverythingGathered(countly)

        assertEquals(
            listOf("[ModuleEvents] level line warning", "[ModuleEvents] level line error"),
            uploadedLines().filter { it.contains("level line") },
        )
        countly.halt()
    }

    /** The lines held while undecided that are of a level the adopted gather does not ask for are dropped. */
    @Test
    fun logGathering_adoptingAGather_dropsTheHeldLinesOfOtherLevels() = runCountlyTest {
        holdSettingsAnswers()
        val countly = Countly().init(config())
        runCurrent()
        countly.L.d("[ModuleEvents] undecided debug line")
        countly.L.e("[ModuleEvents] undecided error line")

        answerSettings(gatheringResponse(false).logGatheringOn(gatherId, "e", logGatheringMaxBufferedLines))
        settingsHold!!.complete(Unit)
        runCurrent()
        uploadEverythingGathered(countly)

        assertSomeLineContains(uploadedLines(), "undecided error line")
        assertNoLineContains(uploadedLines(), "undecided debug line")
        assertEquals(0, logBatches().sumOf { it.getInt(ModuleLog.keyBatchDroppedCount) }, "lines of an unwanted level are not counted as dropped")
        countly.halt()
    }

    /** A directive with another gather id starts a new gather: the lines held for the previous one are dropped. */
    @Test
    fun logGathering_newGatherId_dropsTheLinesOfThePreviousGather() = runCountlyTest {
        val countly = initGathering(null, gatheringResponse(false, logGatheringMaxBufferedLines))
        uploadEverythingGathered(countly)

        countly.L.d("[ModuleEvents] line of the first gather")
        pushSettings(countly, gatheringResponse(false).logGatheringOn("second_gather_id", logGatheringAllLevels, logGatheringMaxBufferedLines))
        assertGathering(countly, "second_gather_id", logGatheringAllLevels, logGatheringMaxBufferedLines)
        uploadEverythingGathered(countly)

        assertNoLineContains(uploadedLines(), "line of the first gather")
        countly.halt()
    }

    /** A directive that changes only the levels or the batch size of the same gather keeps the lines it holds. */
    @Test
    fun logGathering_sameGatherWithOtherSettings_keepsTheHeldLines() = runCountlyTest {
        val countly = initGathering(null, gatheringResponse(false, logGatheringMaxBufferedLines))
        uploadEverythingGathered(countly)

        countly.L.e("[ModuleEvents] line of the same gather")
        pushSettings(countly, gatheringResponse(false).logGatheringOn(gatherId, "ew", 400))
        assertGathering(countly, gatherId, "ew", 400)
        uploadEverythingGathered(countly)

        val batch = logBatches().single { linesOf(listOf(it)).contains("[ModuleEvents] line of the same gather") }
        assertEquals(gatherId, batch.getString(ModuleLog.keyBatchGatherId))
        countly.halt()
    }

    /**
     * The lines logged while a log batch is being sent, before and after the server answers, are not gathered, as each
     * batch would otherwise make the next one; the lines of the other requests are, and so are the queue's own lines
     * between the requests, such as the one that finds the queue empty after a batch.
     */
    @Test
    fun logGathering_linesLoggedWhileSendingABatch_areNotGathered() = runCountlyTest {
        val checkLine = "[ConnectionProcessor] Checking if the request is older"
        val handlingLine = "[ConnectionProcessor] run, TIMING Handling response took"
        val emptyQueueLine = "[ConnectionProcessor] No requests in the queue"
        val countly = initGathering(null)
        uploadEverythingGathered(countly)
        val checksBefore = uploadedLines().count { it.contains(checkLine) }
        val handlingBefore = uploadedLines().count { it.contains(handlingLine) }
        val emptyQueueBefore = uploadedLines().count { it.contains(emptyQueueLine) }
        val batchesBefore = logBatchRequests().size

        countly.requestQueue().addDirectRequest(mapOf("marker" to "direct"))
        runCurrent()
        repeat(3) {
            countly.L.d("[ModuleEvents] a line between the batches $it")
            uploadEverythingGathered(countly)
        }

        assertEquals(1, server().received.count { it.params["marker"] == "direct" })
        assertTrue(logBatchRequests().size - batchesBefore >= 3, "batches were sent meanwhile")
        assertEquals(1, uploadedLines().count { it.contains(checkLine) } - checksBefore, "only the direct request's check was gathered")
        assertEquals(1, uploadedLines().count { it.contains(handlingLine) } - handlingBefore, "only the direct request's answer was gathered")
        assertTrue(uploadedLines().count { it.contains(emptyQueueLine) } - emptyQueueBefore >= 3, "the queue found empty after the batches")
        countly.halt()
    }

    /**
     * The thread that sends a log batch runs other work while the send waits for the server, so it is not marked as
     * sending meanwhile: a line logged then is gathered.
     */
    @Test
    fun logGathering_lineLoggedWhileABatchWaitsForTheServer_isGathered() = runCountlyTest {
        val countly = initGathering(null, gatheringResponse(false, logGatheringMaxBufferedLines))
        uploadEverythingGathered(countly)

        batchHold = CompletableDeferred()
        countly.L.d("[ModuleEvents] line of the batch that waits")
        countly.L.flushGatheredLogs()
        runCurrent()
        assertEquals(1, storedLogBatches(countly).size, "the batch waits for the server")

        countly.L.d("[ModuleEvents] line logged while the batch waits")
        batchHold!!.complete(Unit)
        runCurrent()
        uploadEverythingGathered(countly)

        assertSomeLineContains(uploadedLines(), "line of the batch that waits")
        assertSomeLineContains(uploadedLines(), "line logged while the batch waits")
        countly.halt()
    }

    /** A line that carries a log batch is never gathered, or each batch would carry the previous one. */
    @Test
    fun logGathering_lineCarryingABatch_isNotGathered() = runCountlyTest {
        val countly = initGathering(null)
        uploadEverythingGathered(countly)

        countly.L.d("[ModuleEvents] request: app_key=key&${ModuleLog.transportMarker}%7B%7D")
        countly.L.d("[ModuleEvents] the line after it")
        uploadEverythingGathered(countly)

        assertSomeLineContains(uploadedLines(), "the line after it")
        assertNoLineContains(uploadedLines(), ModuleLog.transportMarker)
        countly.halt()
    }

    /** When the last screen stops, the app may not come back, so the partial batch goes out right away. */
    @Test
    fun logGathering_lastScreenStopping_sendsThePartialBatch() = runCountlyTest {
        val countly = initGathering(null, gatheringResponse(false, logGatheringMaxBufferedLines))
        CountlyLifecycleDispatcher.register(countly)
        CountlyLifecycleDispatcher.screenStarted(null)
        countly.L.d("[ModuleEvents] line before the app leaves")
        runCurrent()
        assertNoLineContains(uploadedLines(), "line before the app leaves")

        CountlyLifecycleDispatcher.screenStopped(null)
        runCurrent()

        assertSomeLineContains(uploadedLines(), "line before the app leaves")
        countly.halt()
    }

    /** A timer tick while a screen is started sends the partial batch, so a buffer that never fills a batch goes out. */
    @Test
    fun logGathering_timerTickInTheForeground_sendsThePartialBatch() = runCountlyTest {
        val countly = initGathering(null, gatheringResponse(false, logGatheringMaxBufferedLines))
        CountlyLifecycleDispatcher.register(countly)
        CountlyLifecycleDispatcher.screenStarted(null)
        countly.L.d("[ModuleEvents] line before the tick")

        countly.onTimer()
        runCurrent()

        assertSomeLineContains(uploadedLines(), "line before the tick")
        CountlyLifecycleDispatcher.screenStopped(null)
        countly.halt()
    }

    /**
     * A timer tick with no screen started sends no partial batch where the platform restricts the app's work while it
     * is not in front, and sends it where nothing does.
     */
    @Test
    fun logGathering_timerTickInTheBackground_sendsThePartialBatchOnlyWhereBackgroundWorkIsFree() = runCountlyTest {
        val countly = initGathering(null, gatheringResponse(false, logGatheringMaxBufferedLines))
        countly.L.d("[ModuleEvents] line before the tick")

        countly.onTimer()
        runCurrent()

        if (backgroundWorkIsRestricted) {
            assertNoLineContains(uploadedLines(), "line before the tick")
        } else {
            assertSomeLineContains(uploadedLines(), "line before the tick")
        }
        countly.halt()
    }

    /** Halt takes the logger back to the state of a fresh process: undecided, with nothing held and nothing sent. */
    @Test
    fun logGathering_halt_returnsToTheFreshProcessState() = runCountlyTest {
        val countly = initGathering(null, gatheringResponse(false, logGatheringMaxBufferedLines))
        countly.L.d("[ModuleEvents] line before halt")
        val batchesBefore = logBatches().size

        countly.halt()

        assertEquals(LogGatheringState.UNDECIDED, countly.L.logGatheringState)
        assertNull(countly.L.logGatherId)
        assertEquals(logGatheringAllLevels, countly.L.logGatherLevels)
        assertEquals(logGatheringDefaultBatchSize, countly.L.logGatherBatchSize)
        assertEquals(0, countly.L.heldLogLineCount())
        countly.L.flushGatheredLogs()
        runCurrent()
        assertEquals(batchesBefore, logBatches().size)
    }

    // ================ Line Consent ================

    /**
     * A line's consent is found from the bracketed name it starts with, and for an events line about an internal event
     * from that event's key, any one of whose consents is enough. A name the SDK does not know, or no name at all,
     * means that the line needs both the events and the users consent.
     */
    @Test
    fun logLineConsentFeatures_areFoundFromTheBracketedName() {
        val names = Countly.CountlyFeatureNames
        assertLineConsent(arrayOf(names.events), "[Events] Calling recordEvent: [$secretEventKey]")
        assertLineConsent(arrayOf(names.events), "[ModuleEvents] recordEventInternal, key:[$secretEventKey] segmentation:[{screens=[home, [CLY]_view]}]")
        assertLineConsent(arrayOf(names.views), "[ModuleEvents] recordEventInternal, key:[[CLY]_view] segmentation:[{name=$secretViewName}]")
        assertLineConsent(arrayOf(names.starRating, names.feedback), "[ModuleEvents] recordEventInternal, key:[[CLY]_star_rating]")
        assertLineConsent(arrayOf(names.clicks, names.scrolls), "[ModuleEvents] recordEventInternal, key:[[CLY]_action]")
        assertLineConsent(arrayOf(names.views), "[Views] Calling startView vn[$secretViewName]")
        assertLineConsent(arrayOf(names.users), "[UserProfile] Calling 'setProperty'")
        assertLineConsent(arrayOf(names.push), "[CountlyPush, displayDialog] Showing the dialog")
        assertLineConsent(null, "[ModuleEvents] recordEventInternal, key:[[CLY]_unknown_internal]")
        assertLineConsent(null, "[CountlyStore] recordEventToEventQueue, key:[$secretEventKey]")
        assertLineConsent(null, "[Connection Queue] sendUserData")
        assertLineConsent(null, "Halting Countly!")
        assertLineConsent(null, "[ModuleEvents")
        assertLineConsent(null, "")
    }

    /** Every module that logs under its own name is mapped to the consent of its feature. */
    @Test
    fun logLineConsentFeatures_mapEachFeaturesNames() {
        val names = Countly.CountlyFeatureNames
        assertLineConsent(arrayOf(names.sessions), "[ModuleSessions] a line")
        assertLineConsent(arrayOf(names.sessions), "[Sessions] a line")
        assertLineConsent(arrayOf(names.views), "[ModuleViews] a line")
        assertLineConsent(arrayOf(names.views), "[View] a line")
        assertLineConsent(arrayOf(names.users), "[ModuleUserProfile] a line")
        assertLineConsent(arrayOf(names.users), "[UserData] a line")
        assertLineConsent(arrayOf(names.crashes), "[ModuleCrash] a line")
        assertLineConsent(arrayOf(names.crashes), "[Crashes] a line")
        assertLineConsent(arrayOf(names.crashes), "[BreadcrumbHelper] a line")
        assertLineConsent(arrayOf(names.location), "[ModuleLocation] a line")
        assertLineConsent(arrayOf(names.location), "[Location] a line")
        assertLineConsent(arrayOf(names.attribution), "[ModuleAttribution] a line")
        assertLineConsent(arrayOf(names.attribution), "[Attribution] a line")
        assertLineConsent(arrayOf(names.starRating), "[ModuleRatings] a line")
        assertLineConsent(arrayOf(names.starRating), "[Ratings] a line")
        assertLineConsent(arrayOf(names.feedback), "[ModuleFeedback] a line")
        assertLineConsent(arrayOf(names.feedback), "[Feedback] a line")
        assertLineConsent(arrayOf(names.feedback), "[FeedbackDialogWebViewClient] a line")
        assertLineConsent(arrayOf(names.feedback), "[reportFeedbackWidgetCancelButton] a line")
        assertLineConsent(arrayOf(names.remoteConfig), "[ModuleRemoteConfig] a line")
        assertLineConsent(arrayOf(names.remoteConfig), "[RemoteConfig] a line")
        assertLineConsent(arrayOf(names.remoteConfig), "[RemoteConfigValueStore] a line")
        assertLineConsent(arrayOf(names.apm), "[ModuleAPM] a line")
        assertLineConsent(arrayOf(names.apm), "[Apm] a line")
        assertLineConsent(arrayOf(names.content), "[ModuleContent] a line")
        assertLineConsent(arrayOf(names.push), "[CountlyPush] a line")
        assertLineConsent(arrayOf(names.push), "[CountlyPushActivity] a line")
        assertLineConsent(arrayOf(names.push), "[CountlyConfigPush] a line")
        assertLineConsent(arrayOf(names.push), "[MessageImpl] a line")
        assertLineConsent(arrayOf(names.push), "[onRegistrationId] a line")
        assertLineConsent(arrayOf(names.feedback), "[ModuleEvents] recordEventInternal, key:[[CLY]_nps]")
        assertLineConsent(arrayOf(names.feedback), "[ModuleEvents] recordEventInternal, key:[[CLY]_survey]")
        assertLineConsent(arrayOf(names.users), "[ModuleEvents] recordEventInternal, key:[[CLY]_orientation]")
        assertLineConsent(arrayOf(names.push), "[ModuleEvents] recordEventInternal, key:[[CLY]_push_action]")
        assertLineConsent(null, "[ModuleEvents] recordEventInternal, key:[[CLY]_view")
    }

    // ================ Helpers ================

    /**
     * Answers the settings requests during init, while init still holds the instance, before it has finished, then
     * calls [afterAnswer] there.
     */
    private class AnswersDuringInit(
        cly: Countly,
        config: CountlyConfig,
        private val scheduler: TestCoroutineScheduler,
        private val afterAnswer: () -> Unit,
    ) : ModuleBase(cly, config) {
        override fun initFinished(config: CountlyConfig) {
            scheduler.runCurrent()
            afterAnswer()
        }
    }

    /** The server of this test. Its settings requests wait for [settingsHold] and its log batches for [batchHold] while set. */
    private fun TestScope.server(): TestServer = testServer ?: TestServer(StandardTestDispatcher(testScheduler)).also {
        it.onRequest = { request ->
            if (request.path.startsWith("/o/sdk")) {
                settingsHold?.await()
            }
            if (request.params.containsKey(ModuleLog.keySdkLogs)) {
                batchHold?.await()
            }
        }
        testServer = it
    }

    /** Holds the answers to the settings requests back until [settingsHold] is completed: the server has not answered. */
    private fun holdSettingsAnswers() {
        settingsHold = CompletableDeferred()
    }

    /** Answers the next settings requests with [settings]. */
    private fun TestScope.answerSettings(settings: ServerConfigBuilder) {
        server().respond("/o/sdk", body = settings.build())
    }

    /** Stores [settings] as the settings a previous run received. */
    private fun storeSettings(config: CountlyConfig, settings: ServerConfigBuilder) {
        CountlyStore(config.storageOverride!!, ModuleLog()).setServerConfig(settings.build())
    }

    /** A config whose requests reach this test's server; with [givenConsent], consent is required and given for it. */
    private fun TestScope.config(givenConsent: Array<String>? = null): CountlyConfig {
        val config = TestUtils.createBaseConfig(testScheduler, server())
        if (givenConsent != null) {
            config.setRequiresConsent(true).setConsentEnabled(givenConsent)
        }
        return config
    }

    /**
     * Initialises an instance the server arms for gathering with [settings], and lets init's requests be answered.
     * The consent requirement of the settings wins over the developer's, so it matches the one the config is given.
     */
    private fun TestScope.initGathering(
        givenConsent: Array<String>?,
        settings: ServerConfigBuilder = gatheringResponse(givenConsent != null),
        logListener: ModuleLog.LogCallback? = null,
    ): Countly {
        answerSettings(settings)
        val countly = Countly().init(config(givenConsent).setLogListener(logListener))
        runCurrent()
        return countly
    }

    /** Hands the instance the next settings answer, [settings], and makes it fetch them. */
    private fun TestScope.pushSettings(countly: Countly, settings: ServerConfigBuilder) {
        answerSettings(settings)
        countly.moduleConfiguration!!.fetchConfigFromServer(countly.config!!)
        runCurrent()
    }

    /** Hands the held lines to the queue until a flush finds none of the test's lines left, and lets the queue send them. */
    private fun TestScope.uploadEverythingGathered(countly: Countly) {
        repeat(3) {
            countly.L.flushGatheredLogs()
            runCurrent()
        }
    }

    /**
     * Records an event with segmentation, starts a view and sets a user property, each carrying a secret value, and
     * logs a line of the store that quotes one and names no feature.
     */
    private fun recordLinesCarryingUserData(countly: Countly) {
        countly.events().recordEvent(secretEventKey, TestUtils.map("secret", secretSegmentationValue))
        countly.views().startView(secretViewName)
        countly.userProfile().setProperty("secret", secretUserProperty)
        countly.L.d(unattributedLine)
    }

    /**
     * Fills the buffer past its size while nothing is decided, adopts a gather of [levels], sends everything, and
     * returns the drops the batches reported.
     */
    private fun TestScope.reportedDropsAfterAdopting(levels: String): Int {
        holdSettingsAnswers()
        val countly = Countly().init(config())
        runCurrent()
        assertEquals(LogGatheringState.UNDECIDED, countly.L.logGatheringState)

        for (line in 0 until logGatheringMaxBufferedLines + 100) {
            countly.L.v("[ModuleEvents] filler line $line")
        }
        countly.L.e("[ModuleEvents] error line, kept as the newest")
        assertEquals(0, countly.L.droppedLogLineCount, levels)

        answerSettings(ServerConfigBuilder().defaults().logGatheringOn(gatherId, levels, logGatheringMaxBufferedLines))
        settingsHold!!.complete(Unit)
        runCurrent()
        assertGathering(countly, gatherId, levels, logGatheringMaxBufferedLines)
        uploadEverythingGathered(countly)

        assertTrue(logBatches().isNotEmpty(), levels)
        countly.halt()
        return logBatches().sumOf { it.getInt(ModuleLog.keyBatchDroppedCount) }
    }

    private fun TestScope.settingsRequests(): List<ReceivedRequest> = server().received.filter { it.path.startsWith("/o/sdk") }

    /** The requests carrying a log batch that the server received, in order. */
    private fun TestScope.logBatchRequests(): List<ReceivedRequest> = server().received.filter { it.params.containsKey(ModuleLog.keySdkLogs) }

    /** How many of the first [receivedCount] requests the server received carried a log batch. */
    private fun TestScope.countOfLogBatchRequests(receivedCount: Int): Int =
        server().received.take(receivedCount).count { it.params.containsKey(ModuleLog.keySdkLogs) }

    /** The log batches the server received, in order. */
    private fun TestScope.logBatches(): List<JSONObject> = logBatchRequests().map { JSONObject(it.params.getValue(ModuleLog.keySdkLogs)) }

    /** The message of every line of every log batch the server received. */
    private fun TestScope.uploadedLines(): List<String> = linesOf(logBatches())

    /** The parameters of the log batch requests waiting in the queue of [countly]. */
    private fun storedLogBatches(countly: Countly): List<Map<String, String>> =
        TestUtils.getCurrentRQ(countly, "&" + ModuleLog.transportMarker)

    private fun linesOf(batches: List<JSONObject>): List<String> = batches.flatMap { batch ->
        val lines = batch.getJSONArray(ModuleLog.keyBatchLines)
        (0 until lines.length()).map { lines.getJSONObject(it).getString(ModuleLog.keyLineMessage) }
    }

    private fun storedConfig(countly: Countly): JSONObject = JSONObject(assertNotNull(countly.countlyStore!!.getServerConfig()))

    private fun collectWarningsAndErrors(target: MutableList<String>): ModuleLog.LogCallback = ModuleLog.LogCallback { message, level ->
        if (level == ModuleLog.LogLevel.Warning || level == ModuleLog.LogLevel.Error) {
            target += message
        }
    }

    private fun assertSomeLineContains(lines: List<String>, fragment: String) {
        if (lines.none { it.contains(fragment) }) {
            fail("no line carried the fragment:[$fragment], lines:[${lines.size}]")
        }
    }

    private fun assertNoLineContains(lines: List<String>, vararg fragments: String) {
        for (line in lines) {
            for (fragment in fragments) {
                assertFalse(line.contains(fragment), "a line carried the fragment:[$fragment], line:[$line]")
            }
        }
    }

    private fun assertLineConsent(expected: Array<String>?, line: String) {
        val found = ModuleLog.logLineConsentFeatures(line)
        if (expected == null) {
            assertNull(found, line)
        } else {
            assertContentEquals(expected, found, line)
        }
    }

    /**
     * Asserts the whole directive twice over, as the configuration module read it and as the logger applied it: they
     * are separate copies of the same directive, and only the logger's decides what is captured.
     */
    private fun assertGathering(countly: Countly, expectedId: String, expectedLevels: String, expectedBatchSize: Int) {
        val configuration = countly.moduleConfiguration!!
        assertEquals(LogGatheringState.GATHERING, configuration.currentVLogGatheringState)
        assertEquals(LogGatheringState.GATHERING, configuration.getLogGatheringState())
        assertEquals(expectedId, configuration.getLogGatheringId())
        assertEquals(expectedLevels, configuration.getLogGatheringLevels())
        assertEquals(expectedBatchSize, configuration.getLogGatheringBatchSize())

        assertEquals(LogGatheringState.GATHERING, countly.L.logGatheringState)
        assertTrue(countly.L.isGatheringLogs())
        assertTrue(countly.L.isCapturingLogs())
        assertEquals(expectedId, countly.L.logGatherId)
        assertEquals(expectedLevels, countly.L.logGatherLevels)
        assertEquals(expectedBatchSize, countly.L.logGatherBatchSize)
    }

    /** Asserts that a directive decided against gathering: nothing is gathered or captured, and no gather is left. */
    private fun assertDecidedAgainstGathering(countly: Countly) {
        val configuration = countly.moduleConfiguration!!
        assertEquals(LogGatheringState.NOT_GATHERING, configuration.currentVLogGatheringState)
        assertEquals(LogGatheringState.NOT_GATHERING, configuration.getLogGatheringState())
        assertNull(configuration.getLogGatheringId())
        assertEquals(logGatheringAllLevels, configuration.getLogGatheringLevels())
        assertEquals(logGatheringDefaultBatchSize, configuration.getLogGatheringBatchSize())

        assertEquals(LogGatheringState.NOT_GATHERING, countly.L.logGatheringState)
        assertFalse(countly.L.isGatheringLogs())
        assertFalse(countly.L.isCapturingLogs())
        assertNull(countly.L.logGatherId)
    }

    private companion object {
        /** Top level keys of server features this SDK does not implement, to see how unknown keys are treated. */
        const val keyUnsupportedConnectionTest = "ct"
        const val keyUnsupportedFuture = "someFutureFeature"

        const val gatherId = "consent_gather_id"

        //values that are user data, chosen so that finding one in an uploaded batch can not be a coincidence
        const val secretEventKey = "cly_secret_event_key"
        const val secretSegmentationValue = "cly_secret_segmentation_value"
        const val secretViewName = "cly_secret_view_name"
        const val secretUserProperty = "cly_secret_user_property"

        /** A line of the store, which names no feature and so needs the events and the users consent. */
        const val unattributedLine = "[CountlyStore] addRequest, quoting [cly_secret_unattributed]"

        /** Settings that arm gathering at every level, with the smallest batch unless [batchSize] is given. */
        fun gatheringResponse(requiresConsent: Boolean, batchSize: Int = logGatheringMinBatchSize): ServerConfigBuilder =
            ServerConfigBuilder().defaults().consentRequired(requiresConsent).logGatheringOn(gatherId, logGatheringAllLevels, batchSize)
    }
}

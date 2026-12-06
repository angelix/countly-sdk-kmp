// Tests for the remote config module: the values it reads and stores, its downloads and what they report to the
// callbacks, the automatic downloads and the caching around consent and device ID changes, the A/B test
// enrollment requests, and halt. Ported from the Countly Android SDK's ModuleRemoteConfigTests, with the server
// answering the downloads where upstream's mocked the immediate requests; the cases beyond upstream cover the
// requests the calls send and the results the callbacks get.
package ly.count.kmp.sdk

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import ly.count.kmp.sdk.RemoteConfigValueStoreTests.Companion.rcArrIntoJSON
import ly.count.kmp.sdk.RemoteConfigValueStoreTests.Companion.rcEStr
import ly.count.kmp.sdk.internal.RemoteConfigHelper
import ly.count.kmp.sdk.internal.RemoteConfigValueStore
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class ModuleRemoteConfigTests {
    private val storage = InMemoryKeyValueStorage()
    private val countlyStore = CountlyStore(storage, ModuleLog())
    private var testServer: TestServer? = null

    /** The answer to the remote config downloads; null fails them, as a server that can not be reached. */
    private var rcAnswer: String? = null

    /** This test's server, answering the remote config downloads with [rcAnswer] and the rest with success. */
    private fun TestScope.server(): TestServer = testServer ?: TestServer(StandardTestDispatcher(testScheduler)).also { server ->
        server.route = { request ->
            if (request.params["method"] == "rc") {
                val answer = rcAnswer
                if (answer == null) respond("", HttpStatusCode.InternalServerError) else respond(answer)
            } else {
                null
            }
        }
        testServer = server
    }

    /** A config on this test's storage and server. */
    private fun TestScope.config(deviceId: String? = TestUtils.commonDeviceId): CountlyConfig =
        TestUtils.createBaseConfig(testScheduler, server(), deviceId).also { it.storageOverride = storage }

    /** The remote config downloads the server received. */
    private fun TestScope.downloads(): List<ReceivedRequest> = server().received.filter { it.params["method"] == "rc" }

    /** Writes the stored values directly, as entries of the current user. */
    private fun storeValues(vararg entries: String) {
        countlyStore.setRemoteConfigValues(RemoteConfigValueStore.dataFromString(rcArrIntoJSON(arrayOf(*entries)), false, ModuleLog()).dataToString())
    }

    /** Consent removal shouldn't clear stored remote config values */
    @Test
    fun valuesClearedOnConsentRemoval() = runCountlyTest {
        val config = config()
        config.setRequiresConsent(true)
        config.setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.remoteConfig))
        config.enableRemoteConfigValueCaching()
        config.enableRemoteConfigAutomaticTriggers()
        val countly = Countly().init(config)

        //set RC
        storeValues(rcEStr("a", 123), rcEStr("b", "fg"))

        assertEquals(123, countly.remoteConfig().getValue("a").value)
        assertEquals("fg", countly.remoteConfig().getValue("b").value)

        countly.consent().removeConsentAll()

        assertEquals(2, countly.remoteConfig().getValues().size) // values are cache cleared
        for ((_, value) in countly.remoteConfig().getValues()) {
            assertTrue(value.isCurrentUsersData)
        }
        countly.halt()
    }

    /**
     * Making sure that automatic RC is triggered on the right requests
     * Some differences apply depending on if consent is required or isn't
     */
    @Test
    fun automaticRCTriggers() = runCountlyTest {
        for (a in 0 until 2) {
            testServer = null
            var intendedCount = 0

            val config = config().disableHealthCheck()
            config.enableRemoteConfigAutomaticTriggers()
            if (a == 0) {
                config.setRequiresConsent(true)
                config.setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.remoteConfig))
            }

            val countly = Countly().init(config)
            runCurrent()
            assertEquals(++intendedCount, downloads().size) //init should create a request

            countly.consent().removeConsentAll()
            runCurrent()
            assertEquals(intendedCount, downloads().size) //consent removal does nothing

            countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.remoteConfig))
            runCurrent()
            if (a == 0) {
                assertEquals(++intendedCount, downloads().size) //giving consent should create a request
            } else {
                assertEquals(intendedCount, downloads().size) //giving consent would not create a request if no consent is required
            }

            countly.deviceId().changeWithMerge("dd")
            runCurrent()
            assertEquals(++intendedCount, downloads().size) //changing device ID with merging should create a request

            countly.deviceId().changeWithoutMerge("dd11")
            runCurrent()
            if (a == 0) {
                assertEquals(intendedCount, downloads().size) //changing device ID without merging won't create a request because all consents are revoked
            } else {
                assertEquals(++intendedCount, downloads().size) //changing device ID without merging would create a request because consent is not required
            }

            countly.deviceId().enableTemporaryIdMode()
            runCurrent()
            assertEquals(intendedCount, downloads().size) //entering tempID mode should not create a request

            countly.deviceId().changeWithMerge("dd")
            runCurrent()
            if (a == 0) {
                assertEquals(intendedCount, downloads().size) //exiting temp ID mode with "withMerge" should create a request, but would not since there is no consent
            } else {
                assertEquals(++intendedCount, downloads().size) //exiting temp ID mode with "withMerge" should create a request since consent mode is not prohibiting it
            }

            countly.deviceId().enableTemporaryIdMode()
            runCurrent()
            assertEquals(intendedCount, downloads().size) //entering tempID mode should not create a request

            countly.deviceId().changeWithoutMerge("dd")
            runCurrent()
            if (a == 0) {
                assertEquals(intendedCount, downloads().size) //exiting temp ID mode with "withoutMerge" should create a request, but would not since there is no consent
            } else {
                assertEquals(++intendedCount, downloads().size) //exiting temp ID mode with "withoutMerge" should create a request since consent mode is not prohibiting it
            }
            countly.halt()
        }
    }

    /**
     * An init that leaves the temporary ID mode of the previous run, with automatic triggers, downloads the values once,
     * for the device ID it was given.
     */
    @Test
    fun automaticRCTriggers_initLeavingTemporaryIdMode_downloadsOnce() = runCountlyTest {
        countlyStore.setDeviceID(DeviceId.temporaryCountlyDeviceId)
        countlyStore.setDeviceIDType(DeviceIdType.TEMPORARY_ID.toString())
        val config = config(deviceId = "custom_id")
        config.enableRemoteConfigAutomaticTriggers()

        val countly = Countly().init(config)
        runCurrent()

        assertEquals(listOf("custom_id"), downloads().map { it.params["device_id"] })
        countly.halt()
    }

    /**
     * Making sure that caching occurs on the required actions and with the required config options
     * Creating a "matrix" that goes over combinations of RC config flags and consent
     */
    @Test
    fun rcValueCaching() = runCountlyTest {
        var valuesAreCached = false
        for (a in 0 until 4) {
            val config = config()
            config.enableRemoteConfigAutomaticTriggers()

            if (a == 0 || a == 1) {
                config.setRequiresConsent(true)
                config.setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.remoteConfig))
            }

            if (a == 0 || a == 2) {
                config.enableRemoteConfigValueCaching()
                valuesAreCached = true
            }

            val countly = Countly().init(config)

            assertEquals(0, countly.remoteConfig().getValues().size)

            storeValues(rcEStr("a", 123), rcEStr("b", "fg"))
            assertEquals(2, countly.remoteConfig().getValues().size)
            assertCValueCachedState(countly.remoteConfig().getValues(), false)

            //changing with merging should trigger caching
            countly.deviceId().changeWithMerge("dd")
            assertCValueCachedState(countly.remoteConfig().getValues(), valuesAreCached)

            //changing without merging should trigger caching. Lack of consent should leave no impact on this
            assertCValueCachedState(countly.remoteConfig().getValues(), valuesAreCached)
            countly.deviceId().changeWithoutMerge("dd11")

            for (b in 0 until 2) {
                if (b == 1) {
                    countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.remoteConfig))
                }
                if (a == 0 || a == 2) {
                    //we preserve
                    assertEquals(2, countly.remoteConfig().getValues().size)
                    assertCValueCachedState(countly.remoteConfig().getValues(), true)
                    assertEquals(123, countly.remoteConfig().getValue("a").value)
                    assertEquals("fg", countly.remoteConfig().getValue("b").value)
                } else {
                    assertEquals(0, countly.remoteConfig().getValues().size)
                }
            }

            //entering temp ID mode should trigger caching. Lack of consent should leave no impact on this
            storeValues(rcEStr("a", 123), rcEStr("b", "fg"))
            countly.deviceId().enableTemporaryIdMode()

            for (b in 0 until 2) {
                if (b == 1) {
                    countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.remoteConfig))
                }
                if (a == 0 || a == 2) {
                    assertEquals(2, countly.remoteConfig().getValues().size)
                    assertCValueCachedState(countly.remoteConfig().getValues(), true)
                    assertEquals(123, countly.remoteConfig().getValue("a").value)
                    assertEquals("fg", countly.remoteConfig().getValue("b").value)
                } else {
                    assertEquals(0, countly.remoteConfig().getValues().size)
                }
            }

            valuesAreCached = false
            countly.halt()
        }
    }

    @Test
    fun validateValuePersistence() = runCountlyTest {
        //set RC
        storeValues(rcEStr("a", 123), rcEStr("b", "fg"))

        val countly = Countly().init(config().enableRemoteConfigValueCaching())

        assertEquals(123, countly.remoteConfig().getValue("a").value)
        assertEquals("fg", countly.remoteConfig().getValue("b").value)

        val countly2 = Countly().init(config().enableRemoteConfigValueCaching())
        assertEquals(123, countly2.remoteConfig().getValue("a").value)
        assertEquals("fg", countly2.remoteConfig().getValue("b").value)
        countly2.halt()
        countly.halt()
    }

    /** Validate that "clearAll" clears values after they are directly put into storage */
    @Test
    fun validateClear() = runCountlyTest {
        val countly = Countly().init(config().enableRemoteConfigValueCaching())

        //set RC
        storeValues(rcEStr("a", 123), rcEStr("b", "fg"))

        assertEquals(123, countly.remoteConfig().getValue("a").value)
        assertEquals("fg", countly.remoteConfig().getValue("b").value)

        countly.remoteConfig().clearAll()

        assertEquals(0, countly.remoteConfig().getValues().size)
        countly.halt()
    }

    private fun createCallback(index: Int, resArray: IntArray): RCDownloadCallback = RCDownloadCallback { _, _, _, _ -> resArray[index]++ }

    /** Validating that the RC callbacks are called for the appropriate actions */
    @Test
    fun rcGlobalCallback() = runCountlyTest {
        val resArray = IntArray(10)
        var cIndex = 0

        val c0 = createCallback(cIndex++, resArray)
        val c1 = createCallback(cIndex++, resArray)
        val c2 = createCallback(cIndex++, resArray)
        val c3 = createCallback(cIndex++, resArray)
        val c4 = createCallback(cIndex++, resArray)
        val c5 = createCallback(cIndex++, resArray)
        val c6 = createCallback(cIndex, resArray)

        val config = config().enableRemoteConfigAutomaticTriggers()
        config.RemoteConfigRegisterGlobalCallback(c1)
        config.RemoteConfigRegisterGlobalCallback(c2)
        config.RemoteConfigRegisterGlobalCallback(c0)

        val countly = Countly().init(config)
        runCurrent()

        //check initial global ones
        assertEquals(1, resArray[0])
        assertEquals(1, resArray[1])
        assertEquals(1, resArray[2])
        assertEquals(0, resArray[3])

        countly.remoteConfig().removeDownloadCallback(c1)
        countly.remoteConfig().registerDownloadCallback(c3)

        countly.remoteConfig().downloadAllKeys(c4)
        runCurrent()
        assertEquals(2, resArray[0])
        assertEquals(1, resArray[1])
        assertEquals(2, resArray[2])
        assertEquals(1, resArray[3])
        assertEquals(1, resArray[4])

        countly.remoteConfig().downloadSpecificKeys(arrayOf(), c5)
        runCurrent()
        assertEquals(3, resArray[0])
        assertEquals(1, resArray[1])
        assertEquals(3, resArray[2])
        assertEquals(2, resArray[3])
        assertEquals(1, resArray[4])
        assertEquals(1, resArray[5])

        countly.remoteConfig().removeDownloadCallback(c1)
        countly.remoteConfig().downloadOmittingKeys(arrayOf(), c6)
        runCurrent()
        assertEquals(4, resArray[0])
        assertEquals(1, resArray[1])
        assertEquals(4, resArray[2])
        assertEquals(3, resArray[3])
        assertEquals(1, resArray[4])
        assertEquals(1, resArray[5])
        assertEquals(1, resArray[6])
        countly.halt()
    }

    /** Validate that the getters return the correct values when putting them directly into storage */
    @Test
    fun validateGetters() = runCountlyTest {
        val countly = Countly().init(config().enableRemoteConfigValueCaching())

        //set RC
        val jArrI = JSONArray("[3,\"44\",5.1,7.7]")
        val jObjI = JSONObject("{\"q\":6,\"w\":\"op\"}")
        storeValues(rcEStr("a", 123, false), rcEStr("b", "fg"), rcEStr("c", 222222222222L, false), rcEStr("d", 1.5), rcEStr("e", jArrI, false), rcEStr("f", jObjI))

        assertEquals(123, countly.remoteConfig().getValue("a").value)
        assertEquals(123, countly.remoteConfig().getValueAndEnroll("a").value)
        assertFalse(countly.remoteConfig().getValue("a").isCurrentUsersData)

        assertEquals("fg", countly.remoteConfig().getValue("b").value)
        assertEquals("fg", countly.remoteConfig().getValueAndEnroll("b").value)
        assertTrue(countly.remoteConfig().getValue("b").isCurrentUsersData)

        assertEquals(222_222_222_222L, countly.remoteConfig().getValue("c").value)
        assertEquals(222_222_222_222L, countly.remoteConfig().getValueAndEnroll("c").value)
        assertFalse(countly.remoteConfig().getValue("c").isCurrentUsersData)

        assertEquals(1.5, countly.remoteConfig().getValue("d").value)
        assertEquals(1.5, countly.remoteConfig().getValueAndEnroll("d").value)
        assertTrue(countly.remoteConfig().getValue("d").isCurrentUsersData)

        assertEquals(jArrI.toString(), countly.remoteConfig().getValue("e").value.toString())
        assertEquals(jArrI.toString(), countly.remoteConfig().getValueAndEnroll("e").value.toString())
        assertFalse(countly.remoteConfig().getValue("e").isCurrentUsersData)

        assertEquals(jObjI.toString(), countly.remoteConfig().getValue("f").value.toString())
        assertEquals(jObjI.toString(), countly.remoteConfig().getValueAndEnroll("f").value.toString())
        assertTrue(countly.remoteConfig().getValue("f").isCurrentUsersData)

        val valsNew = countly.remoteConfig().getValues()
        val valsNewEnroll = countly.remoteConfig().getAllValuesAndEnroll()

        assertEquals(6, valsNew.size)
        assertEquals(valsNew.size, valsNewEnroll.size)

        for ((key, value) in valsNewEnroll) {
            val valE = value.value
            val valN = valsNew.getValue(key).value

            if (valE is JsonObject || valE is JsonArray) {
                assertEquals(valN.toString(), valE.toString())
            } else {
                assertEquals(valN, valE)
            }
        }
        countly.halt()
    }

    /** Just making sure nothing explodes when passing bad values */
    @Test
    fun passingBadValues() = runCountlyTest {
        val countly = Countly().init(config().enableRemoteConfigValueCaching().enableRemoteConfigAutomaticTriggers())

        countly.remoteConfig().getValue(null)
        countly.remoteConfig().getValue("")
        countly.remoteConfig().getValueAndEnroll(null)
        countly.remoteConfig().getValueAndEnroll("")

        countly.remoteConfig().downloadAllKeys(null)

        countly.remoteConfig().downloadOmittingKeys(null, null)
        countly.remoteConfig().downloadOmittingKeys(arrayOf(), null)

        countly.remoteConfig().downloadSpecificKeys(null, null)
        countly.remoteConfig().downloadSpecificKeys(arrayOf(), null)

        countly.remoteConfig().enrollIntoABTestsForKeys(null)
        countly.remoteConfig().enrollIntoABTestsForKeys(arrayOf())

        countly.remoteConfig().exitABTestsForKeys(null)
        countly.remoteConfig().exitABTestsForKeys(arrayOf())

        countly.remoteConfig().testingGetVariantsForKey(null)
        countly.remoteConfig().testingGetVariantsForKey("")

        countly.remoteConfig().testingEnrollIntoVariant(null, null, null)
        countly.remoteConfig().testingEnrollIntoVariant("", "", null)

        countly.remoteConfig().testingDownloadVariantInformation(null)

        countly.remoteConfig().registerDownloadCallback(null)
        countly.remoteConfig().removeDownloadCallback(null)
        runCurrent()
        countly.halt()
    }

    /** validating that 'prepareKeysIncludeExclude' works as expected */
    @Test
    fun validateKeyIncludeExclude() {
        //first a few cases with empty or null values
        var res = RemoteConfigHelper.prepareKeysIncludeExclude(null, null, ModuleLog())
        assertNull(res[0])
        assertNull(res[1])

        res = RemoteConfigHelper.prepareKeysIncludeExclude(arrayOf(), arrayOf(), ModuleLog())
        assertNull(res[0])
        assertNull(res[1])

        //setting first
        res = RemoteConfigHelper.prepareKeysIncludeExclude(arrayOf("a", "b"), null, ModuleLog())
        assertEquals("[\"a\",\"b\"]", res[0])
        assertNull(res[1])

        //setting second
        res = RemoteConfigHelper.prepareKeysIncludeExclude(null, arrayOf("c", "d"), ModuleLog())
        assertNull(res[0])
        assertEquals("[\"c\",\"d\"]", res[1])

        //setting both (include takes precedence)
        res = RemoteConfigHelper.prepareKeysIncludeExclude(arrayOf("e", "f"), arrayOf("g", "h"), ModuleLog())
        assertEquals("[\"e\",\"f\"]", res[0])
        assertNull(res[1])
    }

    /**
     * validating that 'mergeCheckResponseIntoCurrentValues' works as expected
     * Simulating a few data updates, with and without clearing
     */
    @Test
    fun validateMergeReceivedResponse() = runCountlyTest {
        val countly = Countly()
        countly.init(config())

        val rcvs1 = RemoteConfigValueStore.dataFromString("{\"a\": 123,\"b\": \"fg\"}", false, ModuleLog())
        val rcvs2 = RemoteConfigValueStore.dataFromString("{\"b\": 33.44,\"c\": \"ww\"}", false, ModuleLog())
        val rcvs3 = RemoteConfigValueStore.dataFromString("{\"t\": {},\"87\": \"yy\"}", false, ModuleLog())

        //check initial state
        var vals = countly.remoteConfig().getValues()
        assertNotNull(vals)
        assertEquals(0, vals.size)

        //add first values without clearing
        countly.moduleRemoteConfig!!.mergeCheckResponseIntoCurrentValues(false, RemoteConfigHelper.DownloadedValuesIntoMap(rcvs1.values, ModuleLog()))

        vals = countly.remoteConfig().getValues()
        assertEquals(2, vals.size)
        assertEquals(123, vals.getValue("a").value)
        assertEquals("fg", vals.getValue("b").value)

        //add second pair of values without clearing
        countly.moduleRemoteConfig!!.mergeCheckResponseIntoCurrentValues(false, RemoteConfigHelper.DownloadedValuesIntoMap(rcvs2.values, ModuleLog()))

        vals = countly.remoteConfig().getValues()
        assertEquals(3, vals.size)
        assertEquals(123, vals.getValue("a").value)
        assertEquals(33.44, vals.getValue("b").value)
        assertEquals("ww", vals.getValue("c").value)

        //add third pair with full clear
        countly.moduleRemoteConfig!!.mergeCheckResponseIntoCurrentValues(true, RemoteConfigHelper.DownloadedValuesIntoMap(rcvs3.values, ModuleLog()))

        vals = countly.remoteConfig().getValues()
        assertEquals(2, vals.size)
        assertEquals("yy", vals.getValue("87").value)
        assertNotNull(vals.getValue("t").value)
        assertEquals(0, (vals.getValue("t").value as JsonObject).size)
        countly.halt()
    }

    /**
     * Concurrency test: simulate rapid merge operations while concurrently reading values
     * to ensure no concurrent modification failure or data corruption occurs with the remote config lock
     * and the copied list of callbacks.
     */
    @Test
    fun concurrentMergeAndReads() = runCountlyTest {
        val countly = Countly().init(config())

        val rcvsA = RemoteConfigValueStore.dataFromString("{\"k1\":123,\"k2\":\"v2\"}", false, ModuleLog())
        val rcvsB = RemoteConfigValueStore.dataFromString("{\"k2\":777,\"k3\":{}}", false, ModuleLog())
        val rcvsC = RemoteConfigValueStore.dataFromString("{\"k4\":true,\"k5\":55.5}", false, ModuleLog())

        val arr = arrayOf(rcvsA, rcvsB, rcvsC)

        val mergeThreads = 3
        val readThreads = 4
        val mergeOps = 150
        val readOps = 600

        withContext(Dispatchers.Default) {
            val mergers = (0 until mergeThreads).map { idx ->
                async {
                    for (j in 0 until mergeOps) {
                        val pick = arr[(idx + j) % arr.size]
                        val clear = (j % 10) == 0 // occasionally force a clear path
                        countly.moduleRemoteConfig!!.mergeCheckResponseIntoCurrentValues(clear, RemoteConfigHelper.DownloadedValuesIntoMap(pick.values, ModuleLog()))
                    }
                }
            }
            val readers = (0 until readThreads).map {
                async {
                    for (j in 0 until readOps) {
                        countly.remoteConfig().getValue("k1")
                        countly.remoteConfig().getValues()
                        countly.remoteConfig().getAllValuesAndEnroll()
                    }
                }
            }
            (mergers + readers).awaitAll()
        }

        // resulting map should not contain partially written entries
        val finalVals = countly.remoteConfig().getValues()
        assertTrue(finalVals.isNotEmpty())
        for ((key, value) in finalVals) {
            assertNotNull(value.value, "Null value encountered for key=$key")
        }
        countly.halt()
    }

    private fun assertCValueCachedState(rcValues: Map<String, RCData>, valuesAreCached: Boolean) {
        for ((_, value) in rcValues) {
            if (valuesAreCached) {
                assertFalse(value.isCurrentUsersData)
            } else {
                assertTrue(value.isCurrentUsersData)
            }
        }
    }

    /**
     * A download still on its way when halt() is called belongs to the user the instance had, and halt() erased the
     * store. Halt tells the caller, and the answer never lands in the store the next init reads.
     */
    @Test
    fun downloadInFlightAtHalt_isDroppedAndReportedAsError() = runCountlyTest {
        val release = CompletableDeferred<Unit>()
        server().onRequest = { if (it.params["method"] == "rc") release.await() }
        rcAnswer = "{\"a\":123}"
        val countly = Countly().init(config())

        var result: RequestResult? = null
        var error: String? = null
        countly.remoteConfig().downloadAllKeys { rResult, rError, _, _ ->
            result = rResult
            error = rError
        }
        runCurrent()
        assertEquals(1, downloads().size, "the download must still be in flight")
        assertNull(result)

        countly.halt()
        assertEquals(RequestResult.Error, result)
        assertEquals("The instance was stopped before the remote config response arrived", error)

        release.complete(Unit)
        runCurrent()
        val stored = countlyStore.getRemoteConfigValues()
        assertTrue(stored.isEmpty(), "nothing may land in the erased store, found:[$stored]")
    }

    /**
     * A download whose response arrives after halt() belongs to the user the instance had, and halt() erased the store.
     * Halt told the caller already, so the response is dropped without telling it again, and nothing of it is stored.
     * The module is halted on its own here, as the teardown that halts it also stops the response arriving.
     */
    @Test
    fun downloadResponseAfterHalt_isDroppedAndReportedAsError() = runCountlyTest {
        val release = CompletableDeferred<Unit>()
        server().onRequest = { if (it.params["method"] == "rc") release.await() }
        rcAnswer = "{\"a\":123}"
        val countly = Countly().init(config())
        val reported = mutableListOf<Pair<RequestResult, String?>>()
        countly.remoteConfig().downloadAllKeys { rResult, rError, _, _ -> reported += rResult to rError }
        runCurrent()
        assertEquals(1, downloads().size, "the download must still be in flight")

        countly.moduleRemoteConfig!!.halt()
        release.complete(Unit)
        runCurrent()

        assertEquals(listOf<Pair<RequestResult, String?>>(RequestResult.Error to "The instance was stopped before the remote config response arrived"), reported)
        val stored = countlyStore.getRemoteConfigValues()
        assertTrue(stored.isEmpty(), "nothing may land in the erased store, found:[$stored]")
        countly.halt()
    }

    /** A merge that comes after halt, as an answer being read when halt runs would, stores nothing. */
    @Test
    fun mergeAfterHalt_storesNothing() = runCountlyTest {
        val countly = Countly().init(config())
        val module = countly.moduleRemoteConfig!!
        countly.halt()

        assertFalse(module.mergeCheckResponseIntoCurrentValues(false, mapOf("a" to RCData(1, true))))
        assertTrue(countlyStore.getRemoteConfigValues().isEmpty())
    }

    /** A download asked for through a handle kept from before a halt is reported as an error at once, without a request. */
    @Test
    fun downloadOnAHandleKeptFromBeforeHalt_isReportedAsError() = runCountlyTest {
        val countly = Countly().init(config())
        val remoteConfig = countly.remoteConfig()
        countly.halt()

        var result: RequestResult? = null
        var error: String? = null
        remoteConfig.downloadAllKeys { rResult, rError, _, _ ->
            result = rResult
            error = rError
        }
        runCurrent()

        assertEquals(RequestResult.Error, result)
        assertEquals("The instance was stopped before the remote config response arrived", error)
        assertTrue(downloads().isEmpty())
    }

    /**
     * A download of all keys replaces the stored values; a download of some keys, or of all but some, adds to them.
     * Each callback hears whether the download was a full update, and the downloaded values.
     */
    @Test
    fun downloads_reportTheValuesAndWhetherTheUpdateWasFull() = runCountlyTest {
        val countly = Countly().init(config())
        val reported = mutableListOf<Pair<Boolean, Map<String, Any?>>>()
        val callback = RCDownloadCallback { result, error, fullValueUpdate, downloadedValues ->
            assertEquals(RequestResult.Success, result)
            assertNull(error)
            reported += fullValueUpdate to downloadedValues!!.mapValues { it.value.value }
        }

        rcAnswer = "{\"a\":1,\"b\":\"x\"}"
        countly.remoteConfig().downloadAllKeys(callback)
        runCurrent()
        rcAnswer = "{\"c\":2}"
        countly.remoteConfig().downloadSpecificKeys(arrayOf("c"), callback)
        runCurrent()
        rcAnswer = "{\"b\":\"y\"}"
        countly.remoteConfig().downloadOmittingKeys(arrayOf("a"), callback)
        runCurrent()
        assertEquals(mapOf("a" to 1, "b" to "y", "c" to 2), countly.remoteConfig().getValues().mapValues { it.value.value })

        rcAnswer = "{\"d\":3}"
        countly.remoteConfig().downloadAllKeys(callback)
        runCurrent()

        assertEquals(
            listOf<Pair<Boolean, Map<String, Any?>>>(
                true to mapOf("a" to 1, "b" to "x"),
                false to mapOf("c" to 2),
                false to mapOf("b" to "y"),
                true to mapOf("d" to 3),
            ),
            reported,
        )
        assertEquals(mapOf("d" to 3), countly.remoteConfig().getValues().mapValues { it.value.value })
        countly.halt()
    }

    /** The download names the keys it asks for or omits, carries the metrics, and asks to enroll when configured to. */
    @Test
    fun downloadRequests_carryTheKeysTheMetricsAndTheEnrollFlag() = runCountlyTest {
        val countly = Countly().init(config().enrollABOnRCDownload())

        countly.remoteConfig().downloadSpecificKeys(arrayOf("a", "b"), null)
        countly.remoteConfig().downloadOmittingKeys(arrayOf("c"), null)
        countly.remoteConfig().downloadAllKeys(null)
        runCurrent()

        val requests = downloads()
        assertEquals(3, requests.size)
        assertEquals("/o/sdk", requests[0].path)
        assertEquals("[\"a\",\"b\"]", requests[0].params["keys"])
        assertNull(requests[0].params["omit_keys"])
        assertEquals("[\"c\"]", requests[1].params["omit_keys"])
        assertNull(requests[1].params["keys"])
        assertNull(requests[2].params["keys"])
        assertNull(requests[2].params["omit_keys"])
        for (request in requests) {
            assertEquals("1", request.params["oi"])
            assertNotNull(request.params["metrics"])
            TestUtils.validateRequiredParams(request.params)
        }
        countly.halt()
    }

    /** Without the enroll flag the download does not ask to enroll. */
    @Test
    fun downloadRequest_withoutTheEnrollFlag_doesNotAskToEnroll() = runCountlyTest {
        val countly = Countly().init(config())

        countly.remoteConfig().downloadAllKeys(null)
        runCurrent()

        assertNull(downloads().single().params["oi"])
        countly.halt()
    }

    /**
     * Without the remote config consent a download reports an error with no message and no values, and sends nothing;
     * the global callbacks do not hear of it.
     */
    @Test
    fun download_withoutConsent_reportsAnErrorWithoutARequest() = runCountlyTest {
        var globalCalls = 0
        val config = config().setRequiresConsent(true).RemoteConfigRegisterGlobalCallback { _, _, _, _ -> globalCalls++ }
        val countly = Countly().init(config)
        val reported = mutableListOf<List<Any?>>()
        val callback = RCDownloadCallback { result, error, full, values -> reported += listOf(result, error, full, values) }

        countly.remoteConfig().downloadAllKeys(callback)
        countly.remoteConfig().downloadSpecificKeys(arrayOf("a"), callback)
        countly.remoteConfig().downloadOmittingKeys(arrayOf("a"), callback)
        runCurrent()

        assertEquals(
            listOf<List<Any?>>(
                listOf(RequestResult.Error, null, true, null),
                listOf(RequestResult.Error, null, false, null),
                listOf(RequestResult.Error, null, false, null),
            ),
            reported,
        )
        assertEquals(0, globalCalls)
        assertTrue(downloads().isEmpty())
        countly.halt()
    }

    /** In temporary device ID mode a download reports an error without a request. */
    @Test
    fun download_temporaryDeviceId_reportsAnErrorWithoutARequest() = runCountlyTest {
        val countly = Countly().init(config(deviceId = null).enableTemporaryDeviceIdMode())
        val reported = mutableListOf<Pair<RequestResult, String?>>()

        countly.remoteConfig().downloadAllKeys { result, error, _, _ -> reported += result to error }
        runCurrent()

        assertEquals(listOf<Pair<RequestResult, String?>>(RequestResult.Error to "Can't complete call, temporary device ID is set"), reported)
        assertTrue(downloads().isEmpty())
        countly.halt()
    }

    /** A download the server does not answer reports an error, and the stored values stay. */
    @Test
    fun download_withoutAnAnswer_reportsAnErrorAndKeepsTheValues() = runCountlyTest {
        val countly = Countly().init(config())
        storeValues(rcEStr("a", 123))
        val reported = mutableListOf<List<Any?>>()

        rcAnswer = null
        countly.remoteConfig().downloadAllKeys { result, error, full, values -> reported += listOf(result, error, full, values) }
        runCurrent()

        assertEquals(listOf<List<Any?>>(listOf(RequestResult.Error, "Encountered problem while trying to reach the server, possibly no internet connection", true, null)), reported)
        assertEquals(123, countly.remoteConfig().getValue("a").value)
        countly.halt()
    }

    /** With networking turned off by the behavior settings a download sends nothing and reports an error. */
    @Test
    fun download_networkingOff_reportsAnErrorWithoutARequest() = runCountlyTest {
        val config = config().setSDKBehaviorSettings(ServerConfigBuilder().networking(false).build()).disableSDKBehaviorSettingsUpdates()
        val countly = Countly().init(config)
        assertFalse(countly.moduleConfiguration!!.getNetworkingEnabled())
        var result: RequestResult? = null

        rcAnswer = "{\"a\":1}"
        countly.remoteConfig().downloadAllKeys { rResult, _, _, _ -> result = rResult }
        runCurrent()

        assertEquals(RequestResult.Error, result)
        assertTrue(downloads().isEmpty())
        assertTrue(countly.remoteConfig().getValues().isEmpty())
        countly.halt()
    }

    /** An answer that arrives after the app key changed belongs to the other app: it is reported as an error and not stored. */
    @Test
    fun download_answerAfterAnAppKeyChange_isReportedAsError() = runCountlyTest {
        val release = CompletableDeferred<Unit>()
        server().onRequest = { if (it.params["method"] == "rc" && it.params["app_key"] == TestUtils.commonAppKey) release.await() }
        rcAnswer = "{\"a\":1}"
        val countly = Countly().init(config())
        val reported = mutableListOf<Pair<RequestResult, String?>>()

        countly.remoteConfig().downloadAllKeys { result, error, _, _ -> reported += result to error }
        runCurrent()
        countly.requestQueue().changeAppKey("another_app_key")
        release.complete(Unit)
        runCurrent()

        assertEquals(listOf<Pair<RequestResult, String?>>(RequestResult.Error to "The app key or the server URL changed before the remote config response arrived"), reported)
        assertTrue(countly.remoteConfig().getValues().isEmpty())
        countly.halt()
    }

    /**
     * An answer that arrives after the device ID changed without merge belongs to the user before: it is reported as an
     * error and not stored as the values of the user after.
     */
    @Test
    fun download_answerAfterADeviceIdChangeWithoutMerge_isReportedAsError() = runCountlyTest {
        val release = CompletableDeferred<Unit>()
        server().onRequest = { if (it.params["method"] == "rc" && it.params["device_id"] == TestUtils.commonDeviceId) release.await() }
        rcAnswer = "{\"a\":1}"
        val countly = Countly().init(config())
        val reported = mutableListOf<Pair<RequestResult, String?>>()

        countly.remoteConfig().downloadAllKeys { result, error, _, _ -> reported += result to error }
        runCurrent()
        countly.deviceId().changeWithoutMerge("another_user")
        release.complete(Unit)
        runCurrent()

        assertEquals(listOf<Pair<RequestResult, String?>>(RequestResult.Error to "The device ID changed before the remote config response arrived"), reported)
        assertTrue(countly.remoteConfig().getValues().isEmpty())
        countly.halt()
    }

    /**
     * A download given empty key arrays downloads every value, as one given none does: the answer replaces the stored
     * values, and the callback hears a full update.
     */
    @Test
    fun download_withEmptyKeyArrays_replacesTheStoredValues() = runCountlyTest {
        val countly = Countly().init(config())
        rcAnswer = "{\"a\":1}"

        for (download in listOf<(RCDownloadCallback) -> Unit>(
            { countly.remoteConfig().downloadOmittingKeys(emptyArray(), it) },
            { countly.remoteConfig().downloadSpecificKeys(emptyArray(), it) },
        )) {
            storeValues(rcEStr("a", 123), rcEStr("b", "fg"))
            var fullValueUpdate: Boolean? = null

            download { _, _, full, _ -> fullValueUpdate = full }
            runCurrent()

            assertEquals(true, fullValueUpdate)
            assertEquals(setOf("a"), countly.remoteConfig().getValues().keys)
        }
        countly.halt()
    }

    /** The download callbacks hear the values in the public types: kotlinx JSON for objects and arrays. */
    @Test
    fun download_reportsJsonValuesAsKotlinxJson() = runCountlyTest {
        val countly = Countly().init(config())
        var downloaded: Map<String, RCData>? = null

        rcAnswer = "{\"o\":{\"a\":[1,null]},\"arr\":[true],\"n\":null}"
        countly.remoteConfig().downloadAllKeys { _, _, _, values -> downloaded = values }
        runCurrent()

        val values = downloaded!!
        assertTrue(values.getValue("o").value is JsonObject)
        assertEquals("{\"a\":[1,null]}", values.getValue("o").value.toString())
        assertTrue(values.getValue("arr").value is JsonArray)
        assertEquals(kotlinx.serialization.json.JsonNull, values.getValue("n").value)
        assertEquals("{\"a\":[1,null]}", countly.remoteConfig().getValue("o").value.toString())
        countly.halt()
    }

    /** Reading a value and enrolling queues an enroll request for its key; a key without a value enrolls nothing. */
    @Test
    fun getValueAndEnroll_queuesAnEnrollRequestForAKeyWithAValue() = runCountlyTest {
        val countly = Countly().init(config())
        storeValues(rcEStr("a", 123), rcEStr("b", "fg"))

        countly.remoteConfig().getValueAndEnroll("missing")
        assertTrue(TestUtils.getCurrentRQ(countly, "method=ab").isEmpty())

        countly.remoteConfig().getValueAndEnroll("a")
        countly.remoteConfig().getAllValuesAndEnroll()

        val enrolls = TestUtils.getCurrentRQ(countly, "method=ab")
        assertEquals(listOf("[\"a\"]", "[\"a\", \"b\"]"), enrolls.map { it["keys"] })
        for (enroll in enrolls) {
            assertEquals("ab", enroll["method"])
            assertEquals("/o/sdk", enroll["new_end_point"])
        }
        countly.halt()
    }

    /** With no values, reading all and enrolling enrolls nothing. */
    @Test
    fun getAllValuesAndEnroll_withoutValues_enrollsNothing() = runCountlyTest {
        val countly = Countly().init(config())

        assertTrue(countly.remoteConfig().getAllValuesAndEnroll().isEmpty())

        assertTrue(TestUtils.getCurrentRQ(countly, "method=ab").isEmpty())
        countly.halt()
    }

    /**
     * Enrolling needs at least one key (a w700 otherwise), the remote config consent and a device ID that is not
     * temporary; exiting with no keys exits every test.
     */
    @Test
    fun enrollAndExit_requests() = runCountlyTest {
        val countly = Countly().init(config())

        countly.remoteConfig().enrollIntoABTestsForKeys(null)
        countly.remoteConfig().enrollIntoABTestsForKeys(arrayOf())
        assertEquals(2, TestUtils.logCode(countly, "w700"))
        countly.remoteConfig().enrollIntoABTestsForKeys(arrayOf("k1", "k2"))
        countly.remoteConfig().exitABTestsForKeys(null)
        countly.remoteConfig().exitABTestsForKeys(arrayOf("k3"))

        val requests = TestUtils.getCurrentRQ(countly, "method=ab")
        assertEquals(listOf("ab", "ab_opt_out", "ab_opt_out"), requests.map { it["method"] })
        assertEquals(listOf("[\"k1\", \"k2\"]", null, "[\"k3\"]"), requests.map { it["keys"] })
        countly.halt()
    }

    /** Without the remote config consent, or in temporary device ID mode, enrolling and exiting send nothing. */
    @Test
    fun enrollAndExit_withoutConsentOrWithATemporaryId_sendNothing() = runCountlyTest {
        val withoutConsent = Countly().init(config().setRequiresConsent(true))
        withoutConsent.remoteConfig().enrollIntoABTestsForKeys(arrayOf("k1"))
        withoutConsent.remoteConfig().exitABTestsForKeys(arrayOf("k1"))
        withoutConsent.remoteConfig().getValueAndEnroll("k1")
        assertTrue(TestUtils.getCurrentRQ(withoutConsent, "method=ab").isEmpty())
        withoutConsent.halt()

        val temporary = Countly().init(config(deviceId = null).enableTemporaryDeviceIdMode())
        storeValues(rcEStr("k1", 1))
        temporary.remoteConfig().enrollIntoABTestsForKeys(arrayOf("k1"))
        temporary.remoteConfig().exitABTestsForKeys(arrayOf("k1"))
        temporary.remoteConfig().getAllValuesAndEnroll()
        assertTrue(TestUtils.getCurrentRQ(temporary, "method=ab").isEmpty())
        temporary.halt()
    }

    /** A download of some keys with a null key list counts a w700 and downloads every key. */
    @Test
    fun downloadSpecificOrOmittingKeys_nullKeys_countsAWarningAndDownloadsEveryKey() = runCountlyTest {
        val countly = Countly().init(config())
        val fullUpdates = mutableListOf<Boolean>()

        rcAnswer = "{\"a\":1}"
        countly.remoteConfig().downloadSpecificKeys(null) { _, _, full, _ -> fullUpdates += full }
        countly.remoteConfig().downloadOmittingKeys(null) { _, _, full, _ -> fullUpdates += full }
        runCurrent()

        assertEquals(2, TestUtils.logCode(countly, "w700"))
        assertEquals(listOf(true, true), fullUpdates)
        assertTrue(downloads().all { it.params["keys"] == null && it.params["omit_keys"] == null })
        countly.halt()
    }

    /**
     * A null callback is not registered. A callback registered twice hears each download twice, and removing it once
     * leaves one registration.
     */
    @Test
    fun registerDownloadCallback_null_isIgnored() = runCountlyTest {
        val countly = Countly().init(config())
        var calls = 0
        val callback = RCDownloadCallback { _, _, _, _ -> calls++ }

        countly.remoteConfig().registerDownloadCallback(null)
        countly.remoteConfig().registerDownloadCallback(callback)
        countly.remoteConfig().registerDownloadCallback(callback)
        countly.remoteConfig().downloadAllKeys(null)
        runCurrent()
        assertEquals(2, calls)

        countly.remoteConfig().removeDownloadCallback(callback)
        countly.remoteConfig().downloadAllKeys(null)
        runCurrent()
        assertEquals(3, calls)
        countly.halt()
    }

    /** Giving the remote config consent downloads the values only when the consent is given by the developer's call. */
    @Test
    fun consentGivenByTheDeveloper_downloadsTheValues() = runCountlyTest {
        val countly = Countly().init(config().enableRemoteConfigAutomaticTriggers().setRequiresConsent(true))
        runCurrent()
        assertTrue(downloads().isEmpty())

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.sessions))
        runCurrent()
        assertTrue(downloads().isEmpty(), "another feature's consent downloads nothing")

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.remoteConfig))
        runCurrent()
        assertEquals(1, downloads().size)
        countly.halt()
    }

    /** Without the automatic triggers init downloads nothing; in temporary device ID mode neither does it with them. */
    @Test
    fun init_downloadsOnlyWithTheTriggersAndARealDeviceId() = runCountlyTest {
        Countly().init(config()).also { runCurrent() }.halt()
        Countly().init(config(deviceId = null).enableRemoteConfigAutomaticTriggers().enableTemporaryDeviceIdMode()).also { runCurrent() }.halt()
        assertTrue(downloads().isEmpty())
    }

    /** In temporary device ID mode init does not try a download, so the download callbacks hear nothing. */
    @Test
    fun init_inTemporaryDeviceIdMode_tellsTheDownloadCallbacksNothing() = runCountlyTest {
        val heard = mutableListOf<RequestResult>()
        val config = config(deviceId = null).enableRemoteConfigAutomaticTriggers().enableTemporaryDeviceIdMode()
            .RemoteConfigRegisterGlobalCallback { result, _, _, _ -> heard += result }

        Countly().init(config).also { runCurrent() }.halt()

        assertTrue(heard.isEmpty(), "heard $heard")
    }

    /** The remote config is reached only through an initialised instance. */
    @Test
    fun remoteConfig_beforeInit_throws() {
        val log = LogRecorder()
        val countly = Countly()
        countly.L.SetListener(log)

        val error = assertFailsWith<IllegalStateException> { countly.remoteConfig() }
        assertEquals("Countly.sharedInstance().init must be called before accessing remote config", error.message)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "Countly.sharedInstance().init must be called before accessing remote config"))
    }

    /**
     * A global download callback that throws is logged, and the download's own callback and the flow of finished
     * downloads still hear how the download ended.
     */
    @Test
    fun throwingGlobalCallback_theDownloadsOwnCallbackStillHearsIt() = runCountlyTest {
        rcAnswer = "{}"
        val log = LogRecorder()
        val config = config().setLogListener(log)
        config.RemoteConfigRegisterGlobalCallback { _, _, _, _ -> error("global callback failure") }
        val countly = Countly().init(config)
        runCurrent()
        val heard = mutableListOf<RequestResult>()

        countly.remoteConfig().downloadAllKeys { result, _, _, _ -> heard += result }
        runCurrent()

        assertEquals(listOf(RequestResult.Success), heard)
        assertTrue(log.messages(ModuleLog.LogLevel.Error).any { it.contains("global callback failure") }, "the failure must be logged")
        countly.halt()
    }

    /** Halt clears the module's reference from the instance. */
    @Test
    fun halt_clearsTheModule() = runCountlyTest {
        val countly = Countly().init(config())
        assertNotNull(countly.moduleRemoteConfig)

        countly.halt()

        assertNull(countly.moduleRemoteConfig)
        if (countly.modules.any { it is ModuleRemoteConfig }) fail("the module list keeps the module")
    }
}

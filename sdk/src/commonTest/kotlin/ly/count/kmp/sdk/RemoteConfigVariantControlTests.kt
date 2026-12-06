// Tests for the A/B testing calls meant for testing experiments: reading the variants and the experiment information
// the server answers with, downloading them, and enrolling into a variant. Ported from the Countly Android SDK's
// RemoteConfigVariantControlTests, with the server answering the variant requests; the experiment information and
// the enrollment into a variant, which no upstream case reaches, have cases of their own.
package ly.count.kmp.sdk

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.JsonObject
import ly.count.kmp.sdk.internal.RemoteConfigHelper
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemoteConfigVariantControlTests {
    private var testServer: TestServer? = null

    /** The answers of the A/B test requests, by the method each request names; a null answer fails the request. */
    private val answers = HashMap<String, String?>()

    /** This test's server, answering the A/B test requests with [answers] and the rest with success. */
    private fun TestScope.server(): TestServer = testServer ?: TestServer(StandardTestDispatcher(testScheduler)).also { server ->
        server.route = { request ->
            val method = request.params["method"]
            if (method != null && answers.containsKey(method)) {
                val answer = answers[method]
                if (answer == null) respond("", HttpStatusCode.InternalServerError) else respond(answer)
            } else {
                null
            }
        }
        testServer = server
    }

    private fun TestScope.config(deviceId: String? = TestUtils.commonDeviceId): CountlyConfig = TestUtils.createBaseConfig(testScheduler, server(), deviceId)

    private fun variants(vararg names: Any?): JSONArray = JSONArray().also { array ->
        for (name in names) array.put(JSONObject().put(ModuleRemoteConfig.variantObjectNameKey, name))
    }

    @Test
    fun testConvertVariantsJsonToMap_ValidInput_Multi() {
        // Create a sample JSON object with variants
        val variantsObj = JSONObject()
        variantsObj.put("key1", variants("Variant 1", "Variant 2"))
        variantsObj.put("key2", variants("Variant 3", "Variant 4"))

        // Call the function to convert variants JSON to a map
        val resultMap = RemoteConfigHelper.convertVariantsJsonToMap(variantsObj, ModuleLog())

        // Assert the expected map values
        assertEquals(2, resultMap.size)

        // Assert the values for key1
        assertContentEquals(arrayOf("Variant 1", "Variant 2"), resultMap["key1"])

        // Assert the values for key2
        assertContentEquals(arrayOf("Variant 3", "Variant 4"), resultMap["key2"])
    }

    @Test
    fun testConvertVariantsJsonToMap_ValidInput_Single() {
        // Create a sample JSON object with valid variants
        val variantsObj = JSONObject()
        variantsObj.put("key1", variants("Variant 1"))
        variantsObj.put("key2", variants("Variant 2"))

        // Call the function to convert variants JSON to a map
        val resultMap = RemoteConfigHelper.convertVariantsJsonToMap(variantsObj, ModuleLog())

        // Assert the expected map values
        assertEquals(2, resultMap.size)
        assertContentEquals(arrayOf("Variant 1"), resultMap["key1"])
        assertContentEquals(arrayOf("Variant 2"), resultMap["key2"])
    }

    @Test
    fun testConvertVariantsJsonToMap_InvalidInput() {
        // Create a sample JSON object with invalid variants (missing "name" field)
        val variantsObj = JSONObject()
        variantsObj.put("key1", JSONArray().put(JSONObject().put("invalid_key", "Invalid Value")))

        // Call the function to convert variants JSON to a map
        val resultMap = RemoteConfigHelper.convertVariantsJsonToMap(variantsObj, ModuleLog())
        assertEquals(1, resultMap.size)

        // Assert the values for key1
        assertEquals(0, resultMap.getValue("key1").size)
    }

    /** A key whose value is not an array is skipped. */
    @Test
    fun testConvertVariantsJsonToMap_InvalidJson() {
        // Test with invalid JSON object
        val variantsObj = JSONObject()
        variantsObj.put("key1", "Invalid JSON")

        // Call the function to convert variants JSON to a map
        val resultMap = RemoteConfigHelper.convertVariantsJsonToMap(variantsObj, ModuleLog())
        assertEquals(0, resultMap.size)
    }

    /** Empty JSON should produce an empty map */
    @Test
    fun testConvertVariantsJsonToMap_NoValues() {
        // Create an empty JSON object
        val variantsObj = JSONObject()

        // Call the function to convert variants JSON to a map
        val resultMap = RemoteConfigHelper.convertVariantsJsonToMap(variantsObj, ModuleLog())

        // Assert that the map is empty
        assertTrue(resultMap.isEmpty())
    }

    @Test
    fun testConvertVariantsJsonToMap_DifferentStructures() {
        // Test with JSON object having different structures
        val variantsObj = JSONObject()

        // Structure 1: Empty JSON array
        variantsObj.put("key1", JSONArray())

        // Structure 2: Single variant as JSON object
        variantsObj.put("key2", variants("Variant 1"))

        // Structure 3: Multiple variants as JSON objects
        variantsObj.put("key3", variants("Variant 2", "Variant 3"))

        // Call the function to convert variants JSON to a map
        val resultMap = RemoteConfigHelper.convertVariantsJsonToMap(variantsObj, ModuleLog())

        // Assert the expected map values
        assertEquals(3, resultMap.size)

        // Assert the values for key1 (empty array)
        assertEquals(0, resultMap.getValue("key1").size)

        // Assert the values for key2 (single variant)
        assertContentEquals(arrayOf("Variant 1"), resultMap["key2"])

        // Assert the values for key3 (multiple variants)
        assertContentEquals(arrayOf("Variant 2", "Variant 3"), resultMap["key3"])
    }

    /** variant with a string test name "null" and a string variant name "null" should be let through */
    @Test
    fun testConvertVariantsJsonToMap_NullJsonKey() {
        // Test with a null JSON key string
        val variantsObj = "{\"null\":[{\"name\":\"null\"}]}"

        val resultMap = RemoteConfigHelper.convertVariantsJsonToMap(JSONObject(variantsObj), ModuleLog())

        // Assert the values for key1
        assertContentEquals(arrayOf("null"), resultMap["null"])
    }

    @Test
    fun testNormalFlow() = runCountlyTest {
        answers["ab_fetch_variants"] = "{\"key\":[{\"name\":\"variant\"}]}"
        val countly = Countly().init(config())

        // Developer did not provide a callback
        countly.moduleRemoteConfig!!.remoteConfigInterface!!.testingDownloadVariantInformation(null)
        runCurrent()
        val values = countly.moduleRemoteConfig!!.remoteConfigInterface!!.testingGetAllVariants()
        val variantArray = countly.moduleRemoteConfig!!.remoteConfigInterface!!.testingGetVariantsForKey("key")
        val variantArrayFalse = countly.moduleRemoteConfig!!.remoteConfigInterface!!.testingGetVariantsForKey("key2")

        //Assert the values
        assertContentEquals(arrayOf("variant"), values["key"])
        assertContentEquals(arrayOf("variant"), variantArray)
        assertNull(variantArrayFalse)
        countly.halt()
    }

    /** Reject a variant if it's name is a null json value */
    @Test
    fun testNullVariant() = runCountlyTest {
        answers["ab_fetch_variants"] = "{\"key\":[{\"name\":null}]}"
        val countly = Countly().init(config())

        // Developer did not provide a callback
        countly.moduleRemoteConfig!!.remoteConfigInterface!!.testingDownloadVariantInformation(null)
        runCurrent()
        val values = countly.moduleRemoteConfig!!.remoteConfigInterface!!.testingGetAllVariants()

        // Assert the values
        assertEquals(0, values.getValue("key").size)
        countly.halt()
    }

    /** Reject variant entries where the object has no entry with the "name" key */
    @Test
    fun testFilteringWrongKeys() = runCountlyTest {
        answers["ab_fetch_variants"] = "{\"key\":[{\"noname\":\"variant1\"},{\"name\":\"variant2\"}]}"
        val countly = Countly().init(config())

        // Developer did not provide a callback
        countly.moduleRemoteConfig!!.remoteConfigInterface!!.testingDownloadVariantInformation(null)
        runCurrent()
        val values = countly.moduleRemoteConfig!!.remoteConfigInterface!!.testingGetAllVariants()

        //Assert the values
        assertContentEquals(arrayOf("variant2"), values["key"])
        countly.halt()
    }

    @Test
    fun variantGetters_preDownload() = runCountlyTest {
        val countly = Countly().init(config())

        //should return empty map of values
        val vals = countly.remoteConfig().testingGetAllVariants()
        assertEquals(0, vals.size)

        //single getters should also not fail on requesting values
        assertNull(countly.remoteConfig().testingGetVariantsForKey("a"))
        assertNull(countly.remoteConfig().testingGetVariantsForKey(""))
        assertNull(countly.remoteConfig().testingGetVariantsForKey(null))
        countly.halt()
    }

    /** The variants download reports success once the answer is read, and a failed request as a network issue. */
    @Test
    fun downloadVariantInformation_reportsTheResult() = runCountlyTest {
        val countly = Countly().init(config())
        val results = mutableListOf<Pair<RequestResult, String?>>()

        answers["ab_fetch_variants"] = "{\"key\":[{\"name\":\"variant\"}]}"
        countly.remoteConfig().testingDownloadVariantInformation { result, error -> results += result to error }
        assertTrue(results.isEmpty(), "the callback waits for the answer")
        runCurrent()
        answers["ab_fetch_variants"] = null
        countly.remoteConfig().testingDownloadVariantInformation { result, error -> results += result to error }
        runCurrent()

        assertEquals(
            listOf(
                RequestResult.Success to null,
                RequestResult.NetworkIssue to "Encountered problem while trying to reach the server, possibly no internet connection",
            ),
            results,
        )
        assertEquals("/o/sdk", server().received.last().path)
        countly.halt()
    }

    /** Without the remote config consent no variants are downloaded and the callback is not called. */
    @Test
    fun downloadVariantInformation_withoutConsent_doesNothing() = runCountlyTest {
        answers["ab_fetch_variants"] = "{\"key\":[{\"name\":\"variant\"}]}"
        val countly = Countly().init(config().setRequiresConsent(true))
        var called = false

        countly.remoteConfig().testingDownloadVariantInformation { _, _ -> called = true }
        countly.remoteConfig().testingDownloadExperimentInformation { _, _ -> called = true }
        runCurrent()

        assertEquals(false, called)
        assertTrue(server().received.none { it.params["method"] == "ab_fetch_variants" || it.params["method"] == "ab_fetch_experiments" })
        assertTrue(countly.remoteConfig().testingGetAllVariants().isEmpty())
        countly.halt()
    }

    /** In temporary device ID mode the A/B test downloads and the enrollment into a variant fail without a request. */
    @Test
    fun temporaryDeviceId_testingCallsFailWithoutARequest() = runCountlyTest {
        val countly = Countly().init(config(deviceId = null).enableTemporaryDeviceIdMode())
        val results = mutableListOf<Pair<RequestResult, String?>>()

        countly.remoteConfig().testingDownloadVariantInformation { result, error -> results += result to error }
        countly.remoteConfig().testingDownloadExperimentInformation { result, error -> results += result to error }
        countly.remoteConfig().testingEnrollIntoVariant("key", "variant") { result, error -> results += result to error }
        runCurrent()

        assertEquals(List<Pair<RequestResult, String?>>(3) { RequestResult.Error to "Temporary device ID mode is set or device ID is null." }, results)
        assertTrue(server().received.none { it.params["method"]?.startsWith("ab_") == true })
        countly.halt()
    }

    /** The experiment information answer, a JSON array, becomes the experiments by their IDs, with their variants. */
    @Test
    fun downloadExperimentInformation_readsTheExperiments() = runCountlyTest {
        answers["ab_fetch_experiments"] = """[{"id":"exp1","name":"Experiment 1","description":"The first","currentVariant":"Variant A",""" +
            """"variants":{"Variant A":{"key1":"a","key2":2},"Control":{"key1":{"x":1}}}},""" +
            """{"id":"exp2","name":"Experiment 2","description":"The second","variants":{}}]"""
        val countly = Countly().init(config())
        val results = mutableListOf<Pair<RequestResult, String?>>()

        countly.remoteConfig().testingDownloadExperimentInformation { result, error -> results += result to error }
        runCurrent()

        assertEquals(listOf<Pair<RequestResult, String?>>(RequestResult.Success to null), results)
        val experiments = countly.remoteConfig().testingGetAllExperimentInfo()
        assertEquals(listOf("exp1", "exp2"), experiments.keys.toList())
        val first = experiments.getValue("exp1")
        assertEquals("exp1", first.experimentID)
        assertEquals("Experiment 1", first.experimentName)
        assertEquals("The first", first.experimentDescription)
        assertEquals("Variant A", first.currentVariant)
        assertEquals(mapOf("key1" to "a", "key2" to 2), first.variants.getValue("Variant A"))
        assertTrue(first.variants.getValue("Control").getValue("key1") is JsonObject)
        assertEquals("{\"x\":1}", first.variants.getValue("Control").getValue("key1").toString())
        assertEquals("", experiments.getValue("exp2").currentVariant)
        assertTrue(experiments.getValue("exp2").variants.isEmpty())
        countly.halt()
    }

    /** An experiment without one of the fields every experiment has, or an answer that is not an array, gives no experiments. */
    @Test
    fun downloadExperimentInformation_unreadableAnswer_givesNoExperiments() = runCountlyTest {
        val countly = Countly().init(config())

        answers["ab_fetch_experiments"] = """[{"id":"exp1","name":"Experiment 1","variants":{}}]"""
        countly.remoteConfig().testingDownloadExperimentInformation(null)
        runCurrent()
        assertTrue(countly.remoteConfig().testingGetAllExperimentInfo().isEmpty())

        answers["ab_fetch_experiments"] = """{"exp1":{}}"""
        countly.remoteConfig().testingDownloadExperimentInformation(null)
        runCurrent()
        assertTrue(countly.remoteConfig().testingGetAllExperimentInfo().isEmpty())
        countly.halt()
    }

    /**
     * Enrolling into a variant sends the key and the variant to "/i". A success answer clears the values of the old
     * variant and, with the automatic triggers, downloads the values again.
     */
    @Test
    fun enrollIntoVariant_success_downloadsTheValuesAgain() = runCountlyTest {
        answers["rc"] = null
        val countly = Countly().init(config().enableRemoteConfigAutomaticTriggers())
        runCurrent()
        countly.moduleRemoteConfig!!.mergeCheckResponseIntoCurrentValues(false, mapOf("a" to RCData(1, true)))
        val results = mutableListOf<Pair<RequestResult, String?>>()

        countly.remoteConfig().testingEnrollIntoVariant("key 1", "variant A") { result, error -> results += result to error }
        runCurrent()

        assertEquals(listOf<Pair<RequestResult, String?>>(RequestResult.Success to null), results)
        val enroll = server().received.single { it.params["method"] == "ab_enroll_variant" }
        assertEquals("/i", enroll.path)
        assertEquals("key 1", enroll.params["key"])
        assertEquals("variant A", enroll.params["variant"])
        assertTrue(countly.remoteConfig().getValues().isEmpty())
        assertEquals(2, server().received.count { it.params["method"] == "rc" }, "init's download and the one after the enrollment")
        countly.halt()
    }

    /** An answer other than success, or none, is a network issue, and the values stay. */
    @Test
    fun enrollIntoVariant_badOrNoAnswer_isANetworkIssue() = runCountlyTest {
        val countly = Countly().init(config())
        countly.moduleRemoteConfig!!.mergeCheckResponseIntoCurrentValues(false, mapOf("a" to RCData(1, true)))
        val results = mutableListOf<Pair<RequestResult, String?>>()

        answers["ab_enroll_variant"] = """{"result":"Nope"}"""
        countly.remoteConfig().testingEnrollIntoVariant("key", "variant") { result, error -> results += result to error }
        runCurrent()
        answers["ab_enroll_variant"] = "{}"
        countly.remoteConfig().testingEnrollIntoVariant("key", "variant") { result, error -> results += result to error }
        runCurrent()
        answers["ab_enroll_variant"] = null
        countly.remoteConfig().testingEnrollIntoVariant("key", "variant") { result, error -> results += result to error }
        runCurrent()

        assertEquals(
            listOf<Pair<RequestResult, String?>>(
                RequestResult.NetworkIssue to "Bad response from the server:{\"result\":\"Nope\"}",
                RequestResult.NetworkIssue to "Bad response from the server:{}",
                RequestResult.NetworkIssue to "Encountered problem while trying to reach the server, possibly no internet connection",
            ),
            results,
        )
        assertEquals(1, countly.remoteConfig().getValue("a").value)
        countly.halt()
    }

    /**
     * An empty key or variant fails with upstream's error and a w700; a null one is ignored with a w700 and no callback.
     * Neither sends a request.
     */
    @Test
    fun enrollIntoVariant_invalidKeyOrVariant() = runCountlyTest {
        val countly = Countly().init(config())
        val results = mutableListOf<Pair<RequestResult, String?>>()

        countly.remoteConfig().testingEnrollIntoVariant("", "variant") { result, error -> results += result to error }
        countly.remoteConfig().testingEnrollIntoVariant("key", "") { result, error -> results += result to error }
        countly.remoteConfig().testingEnrollIntoVariant(null, "variant") { result, error -> results += result to error }
        countly.remoteConfig().testingEnrollIntoVariant("key", null) { result, error -> results += result to error }
        runCurrent()

        assertEquals(List<Pair<RequestResult, String?>>(2) { RequestResult.Error to "Provided key/variant pair is invalid." }, results)
        assertEquals(4, TestUtils.logCode(countly, "w700"))
        assertTrue(server().received.none { it.params["method"] == "ab_enroll_variant" })
        countly.halt()
    }

    /**
     * An A/B test answer that arrives after halt() is dropped: halt told the caller already, so neither the variants
     * nor the enrollment's result reach it a second time. The module is halted on its own here, as the teardown that
     * halts it also stops the answer arriving.
     */
    @Test
    fun answerAfterHalt_isDropped() = runCountlyTest {
        val release = CompletableDeferred<Unit>()
        server().onRequest = { if (it.params["method"]?.startsWith("ab_") == true) release.await() }
        answers["ab_fetch_variants"] = "{\"key\":[{\"name\":\"variant\"}]}"
        val countly = Countly().init(config())
        val remoteConfig = countly.remoteConfig()
        val results = mutableListOf<Pair<RequestResult, String?>>()
        remoteConfig.testingDownloadVariantInformation { result, error -> results += result to error }
        remoteConfig.testingEnrollIntoVariant("key", "variant") { result, error -> results += result to error }
        runCurrent()

        countly.moduleRemoteConfig!!.halt()
        release.complete(Unit)
        runCurrent()

        assertEquals(List<Pair<RequestResult, String?>>(2) { RequestResult.Error to "The instance was stopped before the server answered" }, results)
        assertTrue(remoteConfig.testingGetAllVariants().isEmpty())
        countly.halt()
    }
}

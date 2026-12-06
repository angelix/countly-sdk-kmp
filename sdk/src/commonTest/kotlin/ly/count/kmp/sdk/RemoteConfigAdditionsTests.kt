// Tests for what the remote config offers beyond upstream's calls: the suspend counterparts of the downloads and of
// the A/B testing calls, the flow of the cached values, the flow of finished downloads, and the kotlinx JSON values.
package ly.count.kmp.sdk

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.json.JsonObject
import ly.count.kmp.sdk.RemoteConfigValueStoreTests.Companion.rcArrIntoJSON
import ly.count.kmp.sdk.RemoteConfigValueStoreTests.Companion.rcEStr
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemoteConfigAdditionsTests {
    private val storage = InMemoryKeyValueStorage()
    private var testServer: TestServer? = null

    /** The answers to the remote config and A/B test requests, by the method each names; null fails the request. */
    private val answers = HashMap<String, String?>()

    /** This test's server, answering the requests [answers] names and the rest with success. */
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

    private fun TestScope.config(): CountlyConfig = TestUtils.createBaseConfig(testScheduler, server()).also { it.storageOverride = storage }

    /** Each suspend download returns what the download callbacks hear. */
    @Test
    fun suspendDownloadReturnsCallbackResult() = runCountlyTest {
        val heard = mutableListOf<RCDownloadResult>()
        val config = config().RemoteConfigRegisterGlobalCallback { result, error, full, values -> heard += RCDownloadResult(result, error, full, values ?: emptyMap()) }
        val countly = Countly().init(config)
        val remoteConfig = countly.remoteConfig()

        answers["rc"] = "{\"a\":1}"
        val all = remoteConfig.downloadAllKeys()
        answers["rc"] = "{\"b\":2}"
        val specific = remoteConfig.downloadSpecificKeys(arrayOf("b"))
        val omitting = remoteConfig.downloadOmittingKeys(arrayOf("a"))
        answers["rc"] = null
        val failed = remoteConfig.downloadAllKeys()

        assertEquals(listOf(all, specific, omitting, failed), heard)
        assertEquals(RequestResult.Success, all.requestResult)
        assertNull(all.error)
        assertTrue(all.fullValueUpdate)
        assertEquals(mapOf("a" to 1), all.downloadedValues.mapValues { it.value.value })
        assertFalse(specific.fullValueUpdate)
        assertFalse(omitting.fullValueUpdate)
        assertEquals(RCDownloadResult(RequestResult.Error, "Encountered problem while trying to reach the server, possibly no internet connection", true, emptyMap()), failed)
        countly.halt()
    }

    /** Without the remote config consent a suspend download returns the error the callback hears, with no values. */
    @Test
    fun suspendDownload_withoutConsent_returnsAnError() = runCountlyTest {
        val countly = Countly().init(config().setRequiresConsent(true))

        assertEquals(RCDownloadResult(RequestResult.Error, null, true, emptyMap()), countly.remoteConfig().downloadAllKeys())
        assertEquals(RCDownloadResult(RequestResult.Error, null, false, emptyMap()), countly.remoteConfig().downloadSpecificKeys(arrayOf("a")))
        countly.halt()
    }

    /** A suspend download still on its way at halt returns the error halt reports. */
    @Test
    fun suspendDownload_inFlightAtHalt_returnsAnError() = runCountlyTest {
        val release = CompletableDeferred<Unit>()
        server().onRequest = { if (it.params["method"] == "rc") release.await() }
        answers["rc"] = "{\"a\":1}"
        val countly = Countly().init(config())

        val download = async { countly.remoteConfig().downloadAllKeys() }
        runCurrent()
        countly.halt()

        assertEquals(RCDownloadResult(RequestResult.Error, "The instance was stopped before the remote config response arrived", true, emptyMap()), download.await())
        release.complete(Unit)
    }

    /** The suspend A/B testing calls return what their callbacks hear. */
    @Test
    fun suspendTestingCallsReturnTheCallbackResult() = runCountlyTest {
        val countly = Countly().init(config())
        val remoteConfig = countly.remoteConfig()

        answers["ab_fetch_variants"] = "{\"key\":[{\"name\":\"variant\"}]}"
        assertEquals(RCVariantResult(RequestResult.Success, null), remoteConfig.testingDownloadVariantInformation())
        assertEquals(listOf("variant"), remoteConfig.testingGetVariantsForKey("key")?.toList())

        answers["ab_fetch_experiments"] = """[{"id":"e","name":"n","description":"d","variants":{}}]"""
        assertEquals(RCVariantResult(RequestResult.Success, null), remoteConfig.testingDownloadExperimentInformation())
        assertEquals(listOf("e"), remoteConfig.testingGetAllExperimentInfo().keys.toList())

        assertEquals(RCVariantResult(RequestResult.Success, null), remoteConfig.testingEnrollIntoVariant("key", "variant"))
        answers["ab_enroll_variant"] = null
        assertEquals(
            RCVariantResult(RequestResult.NetworkIssue, "Encountered problem while trying to reach the server, possibly no internet connection"),
            remoteConfig.testingEnrollIntoVariant("key", "variant"),
        )
        countly.halt()
    }

    /**
     * Where the callback version returns without calling back (no consent, no key), the suspend version returns an
     * error saying why, so it never waits forever.
     */
    @Test
    fun suspendTestingCalls_refusedCalls_returnAnError() = runCountlyTest {
        val withoutConsent = Countly().init(config().setRequiresConsent(true))
        val noConsent = RCVariantResult(RequestResult.Error, "The remote config consent is not given")
        assertEquals(noConsent, withoutConsent.remoteConfig().testingDownloadVariantInformation())
        assertEquals(noConsent, withoutConsent.remoteConfig().testingDownloadExperimentInformation())
        assertEquals(noConsent, withoutConsent.remoteConfig().testingEnrollIntoVariant("key", "variant"))
        withoutConsent.halt()

        val countly = Countly().init(config())
        assertEquals(RCVariantResult(RequestResult.Error, "Provided key/variant pair is invalid."), countly.remoteConfig().testingEnrollIntoVariant(null, "variant"))
        assertEquals(1, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** A suspend A/B testing call still on its way at halt returns an error. */
    @Test
    fun suspendTestingCall_inFlightAtHalt_returnsAnError() = runCountlyTest {
        val release = CompletableDeferred<Unit>()
        server().onRequest = { if (it.params["method"] == "ab_fetch_variants") release.await() }
        val countly = Countly().init(config())

        val download = async { countly.remoteConfig().testingDownloadVariantInformation() }
        runCurrent()
        countly.halt()

        assertEquals(RCVariantResult(RequestResult.Error, "The instance was stopped before the server answered"), download.await())
        release.complete(Unit)
    }

    /** The cached values start with the stored values. */
    @Test
    fun cachedValuesStartWithTheStoredValues() = runCountlyTest {
        CountlyStore(storage, ModuleLog()).setRemoteConfigValues(rcArrIntoJSON(arrayOf(rcEStr("a", 123), rcEStr("b", "fg", false))))

        val countly = Countly().init(config())

        val values = countly.remoteConfig().cachedValues.value
        assertEquals(mapOf("a" to 123, "b" to "fg"), values.mapValues { it.value.value })
        assertEquals(mapOf("a" to true, "b" to false), values.mapValues { it.value.isCurrentUsersData })
        countly.halt()
    }

    /** The cached values follow each download, the caching of a device ID change, and clearing. */
    @Test
    fun cachedValuesUpdateAfterDownload() = runCountlyTest {
        val countly = Countly().init(config().enableRemoteConfigValueCaching())
        val remoteConfig = countly.remoteConfig()
        assertTrue(remoteConfig.cachedValues.value.isEmpty())

        answers["rc"] = "{\"a\":1,\"b\":\"x\"}"
        remoteConfig.downloadAllKeys()
        assertEquals(mapOf("a" to 1, "b" to "x"), remoteConfig.cachedValues.value.mapValues { it.value.value })
        assertTrue(remoteConfig.cachedValues.value.values.all { it.isCurrentUsersData })

        countly.deviceId().changeWithoutMerge("another_device")
        assertEquals(remoteConfig.getValues().mapValues { it.value.value }, remoteConfig.cachedValues.value.mapValues { it.value.value })
        assertTrue(remoteConfig.cachedValues.value.values.none { it.isCurrentUsersData })

        remoteConfig.clearAll()
        assertTrue(remoteConfig.cachedValues.value.isEmpty())
        countly.halt()
    }

    /** Each finished download is emitted once, failed ones too; a download refused for consent is not one. */
    @Test
    fun downloadsEmitsOncePerDownload() = runCountlyTest {
        val countly = Countly().init(config().setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.remoteConfig)))
        val remoteConfig = countly.remoteConfig()
        val emitted = mutableListOf<RCDownloadResult>()
        backgroundScope.launch { remoteConfig.downloads.collect { emitted += it } }
        runCurrent()

        answers["rc"] = "{\"a\":1}"
        remoteConfig.downloadAllKeys(null)
        runCurrent()
        answers["rc"] = null
        remoteConfig.downloadSpecificKeys(arrayOf("a"), null)
        runCurrent()
        countly.consent().removeConsentAll()
        remoteConfig.downloadAllKeys(null)
        runCurrent()

        assertEquals(listOf(RequestResult.Success, RequestResult.Error), emitted.map { it.requestResult })
        assertEquals(listOf(true, false), emitted.map { it.fullValueUpdate })
        assertEquals(mapOf("a" to 1), emitted[0].downloadedValues.mapValues { it.value.value })
        countly.halt()
    }

    /** A JSON object value is a kotlinx [JsonObject], in the download's values, the stored values and the cached values. */
    @Test
    fun jsonObjectValueIsJsonObject() = runCountlyTest {
        val countly = Countly().init(config())

        answers["rc"] = "{\"k\":{\"a\":1}}"
        val result = countly.remoteConfig().downloadAllKeys()

        assertTrue(result.downloadedValues.getValue("k").value is JsonObject)
        assertTrue(countly.remoteConfig().getValue("k").value is JsonObject)
        assertTrue(countly.remoteConfig().cachedValues.value.getValue("k").value is JsonObject)
        assertEquals("{\"a\":1}", countly.remoteConfig().getValue("k").value.toString())
        countly.halt()
    }
}

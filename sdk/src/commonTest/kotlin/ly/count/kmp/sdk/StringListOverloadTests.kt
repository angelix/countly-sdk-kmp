// Tests for the functions that take a list of names beside the ones that take an array of them. A Swift app reaches
// only the list forms, as the Swift API has no arrays of names. Each list form does what its array form does, and a
// call with null or with an array still means the array form.
package ly.count.kmp.sdk

import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class StringListOverloadTests {
    private var testServer: TestServer? = null

    /** This test's server, which answers the remote config downloads with no values and the rest with success. */
    private fun TestScope.server(): TestServer = testServer ?: TestServer(StandardTestDispatcher(testScheduler)).also { server ->
        server.route = { request -> if (request.params["method"] == "rc") respond("{}") else null }
        testServer = server
    }

    /** A config on this test's server. */
    private fun TestScope.config(): CountlyConfig = TestUtils.createBaseConfig(testScheduler, server(), TestUtils.commonDeviceId)

    /** The remote config downloads the server received. */
    private fun TestScope.downloads(): List<ReceivedRequest> = server().received.filter { it.params["method"] == "rc" }

    @Test
    fun consent_isGivenAndRemovedByListsOfFeatureNames() = runCountlyTest {
        val countly = Countly().init(config().setRequiresConsent(true))
        val consent = countly.consent()

        consent.giveConsent(listOf(Countly.CountlyFeatureNames.events, Countly.CountlyFeatureNames.views))
        assertTrue(consent.getConsent(Countly.CountlyFeatureNames.events))
        assertTrue(consent.getConsent(Countly.CountlyFeatureNames.views))
        assertFalse(consent.getConsent(Countly.CountlyFeatureNames.crashes))

        consent.removeConsent(listOf(Countly.CountlyFeatureNames.views))
        assertFalse(consent.getConsent(Countly.CountlyFeatureNames.views))
        assertTrue(consent.getConsent(Countly.CountlyFeatureNames.events))

        consent.setConsent(listOf(Countly.CountlyFeatureNames.crashes, Countly.CountlyFeatureNames.users), true)
        assertTrue(consent.getConsent(Countly.CountlyFeatureNames.crashes))
        assertTrue(consent.getConsent(Countly.CountlyFeatureNames.users))
        consent.setConsent(listOf(Countly.CountlyFeatureNames.crashes), false)
        assertFalse(consent.getConsent(Countly.CountlyFeatureNames.crashes))
        countly.halt()
    }

    @Test
    fun featureGroup_isCreatedFromAListOfFeatureNames() = runCountlyTest {
        val countly = Countly().init(config().setRequiresConsent(true))
        val consent = countly.consent()

        consent.createFeatureGroup("places", listOf(Countly.CountlyFeatureNames.location, Countly.CountlyFeatureNames.views))
        consent.setConsentFeatureGroup("places", true)

        assertTrue(consent.getConsent(Countly.CountlyFeatureNames.location))
        assertTrue(consent.getConsent(Countly.CountlyFeatureNames.views))
        assertFalse(consent.getConsent(Countly.CountlyFeatureNames.events))
        countly.halt()
    }

    @Test
    fun config_takesListsOfNames() = runCountlyTest {
        val config = config()

        assertSame(config, config.setConsentEnabled(listOf("events", "views")))
        assertSame(config, config.enableCertificatePinning(listOf("certificate")))
        assertSame(config, config.enablePublicKeyPinning(listOf("key")))
        assertSame(config, config.setAppCrawlerNames(listOf("crawler", "spider")))

        assertContentEquals(arrayOf("events", "views"), config.enabledFeatureNames)
        assertContentEquals(arrayOf("certificate"), config.certificatePinningCertificates)
        assertContentEquals(arrayOf("key"), config.publicKeyPinningCertificates)
        assertContentEquals(arrayOf("crawler", "spider"), config.appCrawlerNames)
    }

    @Test
    fun downloadsWithACallback_nameTheKeysOfAList() = runCountlyTest {
        val countly = Countly().init(config())
        val heard = mutableListOf<RequestResult>()
        val callback = RCDownloadCallback { result, _, _, _ -> heard += result }

        countly.remoteConfig().downloadSpecificKeys(listOf("a", "b"), callback)
        countly.remoteConfig().downloadOmittingKeys(listOf("c"), callback)
        runCurrent()

        val requests = downloads()
        assertEquals(2, requests.size)
        assertEquals("[\"a\",\"b\"]", requests[0].params["keys"])
        assertNull(requests[0].params["omit_keys"])
        assertEquals("[\"c\"]", requests[1].params["omit_keys"])
        assertNull(requests[1].params["keys"])
        assertEquals(listOf(RequestResult.Success, RequestResult.Success), heard)
        countly.halt()
    }

    @Test
    fun suspendDownloads_nameTheKeysOfAList() = runCountlyTest {
        val countly = Countly().init(config())

        val specific = countly.remoteConfig().downloadSpecificKeys(listOf("a", "b"))
        val omitting = countly.remoteConfig().downloadOmittingKeys(listOf("c"))

        val requests = downloads()
        assertEquals(2, requests.size)
        assertEquals("[\"a\",\"b\"]", requests[0].params["keys"])
        assertEquals("[\"c\"]", requests[1].params["omit_keys"])
        assertEquals(RequestResult.Success, specific.requestResult)
        assertEquals(RequestResult.Success, omitting.requestResult)
        countly.halt()
    }

    @Test
    fun abTests_areEnteredAndLeftByListsOfKeys() = runCountlyTest {
        val countly = Countly().init(config())

        countly.remoteConfig().enrollIntoABTestsForKeys(listOf("k1", "k2"))
        countly.remoteConfig().exitABTestsForKeys(listOf("k3"))

        val requests = TestUtils.getCurrentRQ(countly, "method=ab")
        assertEquals(listOf("ab", "ab_opt_out"), requests.map { it["method"] })
        assertEquals(listOf("[\"k1\", \"k2\"]", "[\"k3\"]"), requests.map { it["keys"] })
        countly.halt()
    }

    /** The list forms take no null, so a null argument, as an array, is one for the array form: both still compile. */
    @Test
    fun nullAndArrayArguments_stillChooseTheArrayForms() = runCountlyTest {
        val config = config().setRequiresConsent(true)
        config.setConsentEnabled(null).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.remoteConfig))
        config.enableCertificatePinning(arrayOf()).enableCertificatePinning(null)
        config.enablePublicKeyPinning(arrayOf()).enablePublicKeyPinning(null)
        config.setAppCrawlerNames(arrayOf("crawler")).setAppCrawlerNames(null)
        val countly = Countly().init(config)
        val consent = countly.consent()
        val remoteConfig = countly.remoteConfig()

        consent.giveConsent(null)
        consent.giveConsent(arrayOf(Countly.CountlyFeatureNames.views))
        consent.setConsent(null, true)
        consent.setConsent(arrayOf(Countly.CountlyFeatureNames.events), true)
        consent.createFeatureGroup("empty", null)
        consent.createFeatureGroup("places", arrayOf(Countly.CountlyFeatureNames.location))
        consent.setConsentFeatureGroup("places", true)
        consent.removeConsent(null)
        consent.removeConsent(arrayOf(Countly.CountlyFeatureNames.events))
        remoteConfig.downloadSpecificKeys(null, null)
        remoteConfig.downloadSpecificKeys(arrayOf("a"), null)
        remoteConfig.downloadOmittingKeys(null, null)
        remoteConfig.downloadOmittingKeys(arrayOf("b"), null)
        remoteConfig.downloadSpecificKeys(null)
        remoteConfig.downloadSpecificKeys(arrayOf("c"))
        remoteConfig.downloadOmittingKeys(null)
        remoteConfig.downloadOmittingKeys(arrayOf("d"))
        remoteConfig.enrollIntoABTestsForKeys(null)
        remoteConfig.enrollIntoABTestsForKeys(arrayOf("k1"))
        remoteConfig.exitABTestsForKeys(null)
        remoteConfig.exitABTestsForKeys(arrayOf("k2"))
        runCurrent()

        assertTrue(consent.getConsent(Countly.CountlyFeatureNames.views))
        assertTrue(consent.getConsent(Countly.CountlyFeatureNames.location))
        assertFalse(consent.getConsent(Countly.CountlyFeatureNames.events))
        //a download with null for its keys asks for every key
        assertEquals(listOf(null, "[\"a\"]", null, null, null, "[\"c\"]", null, null), downloads().map { it.params["keys"] })
        assertEquals(listOf(null, null, null, "[\"b\"]", null, null, null, "[\"d\"]"), downloads().map { it.params["omit_keys"] })
        //the downloads let the queue's requests go out too, so the server has the A/B test requests
        val abTestRequests = server().received.filter { it.params["method"] in setOf("ab", "ab_opt_out") }
        assertEquals(listOf("[\"k1\"]", null, "[\"k2\"]"), abTestRequests.map { it.params["keys"] })
        countly.halt()
    }
}

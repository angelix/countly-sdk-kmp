// Tests for the location module: a location set before the first session goes with its begin request and one set
// after it, or without the sessions consent, in a request of its own; the warning for a city without a country or the
// other way around; erasing the location when it is disabled, when its consent is missing at init or removed, and when
// the settings turn location tracking off, and re-enabling it with another location; the location the config gives;
// the location sent when the sessions consent goes before the first session; and the module's accessor and halt. The
// Countly Android SDK's ModuleLocationTests holds no case, so these check what its ModuleLocation does.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleLocationTests {
    /** An instance from the base config with sessions left to the test, changed by [configure]. */
    private fun TestScope.initCountly(configure: CountlyConfig.() -> Unit = {}): Countly {
        val config = TestUtils.createBaseConfig(testScheduler).enableManualSessionControl()
        config.configure()
        return Countly().init(config)
    }

    /** An instance that requires consent and is given [givenConsent], with sessions left to the test. */
    private fun TestScope.initWithConsent(vararg givenConsent: String): Countly = initCountly {
        setRequiresConsent(true).setConsentEnabled(arrayOf(*givenConsent))
    }

    /** The location parameters of every request in [countly]'s queue that carries any, in order. */
    private fun locationRequests(countly: Countly): List<Map<String, String>> =
        TestUtils.getCurrentRQ(countly).filter { request -> locationKeys.any { it in request } }

    /** The location parameters [request] carries. */
    private fun locationOf(request: Map<String, String>): Map<String, String> = request.filterKeys { it in locationKeys }

    /** The parameters of a request carrying the location "CC", "city", "gps", "ip". */
    private val fullLocation = mapOf("country_code" to "CC", "city" to "city", "location" to "gps", "ip" to "ip")

    /** The parameters of a request that erases the location on the server. */
    private val erasedLocation = mapOf("location" to "")

    @Test
    fun setLocation_beforeTheFirstSession_goesWithTheBeginRequest() = runCountlyTest {
        val countly = initCountly()

        countly.location().setLocation("CC", "city", "gps", "ip")
        assertTrue(TestUtils.getCurrentRQ(countly).isEmpty())

        countly.sessions().beginSession()

        val begin = TestUtils.getCurrentRQ(countly).single()
        assertEquals("1", begin["begin_session"])
        assertEquals(fullLocation, locationOf(begin))
        countly.halt()
    }

    @Test
    fun setLocation_afterTheFirstSession_isSentAlone() = runCountlyTest {
        val countly = initCountly()
        countly.sessions().beginSession()

        countly.location().setLocation("CC", "city", "gps", "ip")

        val requests = TestUtils.getCurrentRQ(countly)
        assertEquals(2, requests.size)
        assertEquals(emptyMap<String, String>(), locationOf(requests[0]))
        assertFalse("begin_session" in requests[1])
        assertEquals(fullLocation, locationOf(requests[1]))
        countly.halt()
    }

    @Test
    fun setLocation_withoutTheSessionsConsent_isSentAlone() = runCountlyTest {
        val countly = initWithConsent(Countly.CountlyFeatureNames.location)
        assertTrue(locationRequests(countly).isEmpty())

        countly.location().setLocation("CC", "city", "gps", "ip")

        assertEquals(listOf(fullLocation), locationRequests(countly).map { locationOf(it) })
        countly.halt()
    }

    @Test
    fun setLocation_withSessionTrackingOffOnTheServer_isSentAlone() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().sessionTracking(false).build())
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).enableManualSessionControl())
        runCurrent()

        countly.location().setLocation("CC", "city", "gps", "ip")

        assertEquals(listOf(fullLocation), locationRequests(countly).map { locationOf(it) })
        countly.halt()
    }

    /** A city without a country code, or a country code without a city, is kept with a warning and a w700. */
    @Test
    fun setLocation_cityAndCountryCodeApart_warns() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly { setLogListener(log) }
        countly.sessions().beginSession()

        countly.location().setLocation(null, "city", null, null)
        countly.location().setLocation("CC", null, null, null)
        countly.location().setLocation("CC", "city", null, null)

        assertEquals(listOf(mapOf("city" to "city"), mapOf("country_code" to "CC"), mapOf("country_code" to "CC", "city" to "city")), locationRequests(countly).map { locationOf(it) })
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleLocation] In \"setLocation\" both city and country code need to be set at the same time to be sent"))
        assertEquals(2, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    @Test
    fun setLocation_withoutTheLocationConsent_isIgnored() = runCountlyTest {
        val countly = initWithConsent(Countly.CountlyFeatureNames.sessions)
        val requestsAfterInit = TestUtils.getCurrentRQ(countly).size

        countly.location().setLocation("CC", "city", "gps", "ip")

        assertEquals(requestsAfterInit, TestUtils.getCurrentRQ(countly).size)
        assertNull(countly.moduleLocation!!.locationCity)
        countly.halt()
    }

    /** Disabling the location forgets it and erases it on the server; the next session begins without one. */
    @Test
    fun disableLocation_erasesTheLocation() = runCountlyTest {
        val countly = initCountly()
        countly.location().setLocation("CC", "city", "gps", "ip")

        countly.location().disableLocation()
        countly.sessions().beginSession()

        val requests = TestUtils.getCurrentRQ(countly)
        assertEquals(2, requests.size)
        assertEquals(erasedLocation, locationOf(requests[0]))
        assertEquals("1", requests[1]["begin_session"])
        assertEquals(erasedLocation, locationOf(requests[1]))
        val module = countly.moduleLocation!!
        assertTrue(module.locationDisabled)
        assertEquals(listOf<String?>(null, null, null, null), listOf(module.locationCountryCode, module.locationCity, module.locationGpsCoordinates, module.locationIpAddress))
        countly.halt()
    }

    @Test
    fun disableLocation_withoutTheLocationConsent_doesNothing() = runCountlyTest {
        val countly = initWithConsent(Countly.CountlyFeatureNames.sessions)
        val requestsAfterInit = TestUtils.getCurrentRQ(countly).size

        countly.location().disableLocation()

        assertEquals(requestsAfterInit, TestUtils.getCurrentRQ(countly).size)
        assertFalse(countly.moduleLocation!!.locationDisabled)
        countly.halt()
    }

    /** Setting a location after disabling it enables it again; setting none leaves it disabled. */
    @Test
    fun setLocation_afterDisablingIt_enablesItAgain() = runCountlyTest {
        val countly = initCountly()
        countly.location().disableLocation()

        countly.location().setLocation(null, null, null, null)
        assertTrue(countly.moduleLocation!!.locationDisabled)

        countly.location().setLocation("CC", "city", "gps", "ip")
        assertFalse(countly.moduleLocation!!.locationDisabled)

        countly.sessions().beginSession()
        assertEquals(fullLocation, locationOf(TestUtils.getCurrentRQ(countly).last()))
        countly.halt()
    }

    /** A config that disables the location erases it at init, and the location it also gives is ignored. */
    @Test
    fun init_withTheLocationDisabled_erasesIt() = runCountlyTest {
        val countly = initCountly { setLocation("CC", "city", "gps", "ip").setDisableLocation() }

        assertEquals(listOf(erasedLocation), locationRequests(countly).map { locationOf(it) })
        assertTrue(countly.moduleLocation!!.locationDisabled)
        assertNull(countly.moduleLocation!!.locationCity)
        countly.halt()
    }

    /** The location the config gives waits for the first session. */
    @Test
    fun init_withALocation_keepsItForTheFirstSession() = runCountlyTest {
        val countly = initCountly { setLocation("CC", "city", "gps", "ip") }
        assertTrue(TestUtils.getCurrentRQ(countly).isEmpty())

        countly.sessions().beginSession()

        assertEquals(fullLocation, locationOf(TestUtils.getCurrentRQ(countly).single()))
        countly.halt()
    }

    /** Any one location value the config gives is kept for the first session. */
    @Test
    fun init_withAnyOneLocationValue_keepsItForTheFirstSession() = runCountlyTest {
        val values = listOf(
            listOf("CC", null, null, null) to mapOf("country_code" to "CC"),
            listOf(null, "city", null, null) to mapOf("city" to "city"),
            listOf(null, null, "gps", null) to mapOf("location" to "gps"),
            listOf(null, null, null, "ip") to mapOf("ip" to "ip"),
        )
        for ((given, sent) in values) {
            val countly = initCountly { setLocation(given[0], given[1], given[2], given[3]) }

            countly.sessions().beginSession()

            assertEquals(sent, locationOf(TestUtils.getCurrentRQ(countly).single()), "the location $given")
            countly.halt()
        }
    }

    /** Without the location consent, init erases the location, even one the config gives. */
    @Test
    fun init_withoutTheLocationConsent_erasesTheLocation() = runCountlyTest {
        val countly = initCountly {
            setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.sessions)).setLocation("CC", "city", "gps", "ip")
        }

        assertEquals(listOf(erasedLocation), locationRequests(countly).map { locationOf(it) })
        countly.halt()
    }

    /** Settings that turn location tracking off disable the location and erase it, once. */
    @Test
    fun locationTrackingTurnedOff_erasesTheLocationOnce() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().locationTracking(false).build())
        // the server can not be reached, so the requests the settings change ticks the queue with stay in it
        server.fail("/i", IllegalStateException("the server can not be reached"))
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).enableManualSessionControl())
        countly.location().setLocation("CC", "city", "gps", "ip")

        runCurrent()

        assertEquals(listOf(erasedLocation), locationRequests(countly).map { locationOf(it) })
        assertTrue(countly.moduleLocation!!.locationDisabled)
        assertNull(countly.moduleLocation!!.locationCity)
        countly.halt()
    }

    /** Settings that turn location tracking off after the app disabled the location erase nothing more. */
    @Test
    fun locationTrackingTurnedOff_afterDisablingIt_erasesNothingMore() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().locationTracking(false).build())
        // the server can not be reached, so the requests the settings change ticks the queue with stay in it
        server.fail("/i", IllegalStateException("the server can not be reached"))
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler, server).enableManualSessionControl())
        countly.location().disableLocation()

        runCurrent()

        assertEquals(listOf(erasedLocation), locationRequests(countly).map { locationOf(it) })
        countly.halt()
    }

    @Test
    fun consentRemoval_erasesTheLocation() = runCountlyTest {
        val countly = initWithConsent(Countly.CountlyFeatureNames.location, Countly.CountlyFeatureNames.events)
        countly.location().setLocation("CC", "city", "gps", "ip")

        countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.events))
        assertEquals(1, locationRequests(countly).size)

        countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.location))

        assertEquals(listOf(fullLocation, erasedLocation), locationRequests(countly).map { locationOf(it) })
        assertNull(countly.moduleLocation!!.locationCity)
        countly.halt()
    }

    /**
     * When the sessions consent is removed before the first session began, the location kept for it is sent on its
     * own; once a session began, it is not sent again.
     */
    @Test
    fun sessionsConsentRemoval_beforeTheFirstSession_sendsTheLocation() = runCountlyTest {
        val countly = initWithConsent(Countly.CountlyFeatureNames.location, Countly.CountlyFeatureNames.sessions)
        countly.location().setLocation("CC", "city", "gps", "ip")
        assertTrue(locationRequests(countly).isEmpty())

        countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.sessions))

        assertEquals(listOf(fullLocation), locationRequests(countly).map { locationOf(it) })
        countly.halt()
    }

    @Test
    fun sessionsConsentRemoval_afterTheFirstSession_sendsNoLocation() = runCountlyTest {
        val countly = initWithConsent(Countly.CountlyFeatureNames.location, Countly.CountlyFeatureNames.sessions)
        countly.location().setLocation("CC", "city", "gps", "ip")
        countly.sessions().beginSession()

        countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.sessions))

        assertEquals(listOf(fullLocation), locationRequests(countly).map { locationOf(it) })
        assertEquals("1", locationRequests(countly).single()["begin_session"])
        countly.halt()
    }

    /** Halt clears the module from the instance. */
    @Test
    fun halt_clearsTheModule() = runCountlyTest {
        val countly = initCountly()

        countly.halt()

        assertNull(countly.moduleLocation)
        assertFalse(countly.modules.any { it is ModuleLocation }, "the module list keeps the module")
    }

    /** The location is reached only through an initialised instance. */
    @Test
    fun location_beforeInit_throws() {
        val log = LogRecorder()
        val countly = Countly()
        countly.L.SetListener(log)

        val thrown = assertFailsWith<IllegalStateException> { countly.location() }

        assertEquals("Countly.sharedInstance().init must be called before accessing location", thrown.message)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "Countly.sharedInstance().init must be called before accessing location"))
    }

    private companion object {
        /** The parameters a request carries a location in. */
        val locationKeys = setOf("country_code", "city", "location", "ip")
    }
}

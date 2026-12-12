// Tests for what an instance tells the platform's code about its server: the URL it sends to and the certificate
// pins its requests are checked against, so that what the platform reads from that server is checked against the
// same pins. A stopped instance tells neither.
package ly.count.kmp.sdk

import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ServerUrlAndPinsTests {
    @Test
    fun beforeInitAndAfterHalt_thereIsNeither() = runCountlyTest {
        val countly = Countly()
        assertNull(countly.serverUrlAndPins())

        countly.init(TestUtils.createBaseConfig(testScheduler))
        assertNotNull(countly.serverUrlAndPins())

        countly.halt()
        assertNull(countly.serverUrlAndPins())
    }

    @Test
    fun withoutPins_givesTheServerUrlAlone() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        assertEquals(TestUtils.commonURL to null, countly.serverUrlAndPins())

        countly.halt()
    }

    @Test
    fun withPins_givesThePinsOfTheInit() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler).setServerURL("https://localhost").enableCertificatePinning(arrayOf(TestCertificates.SERVER))
        val countly = Countly().init(config)

        val (serverUrl, pins) = countly.serverUrlAndPins()!!

        assertEquals("https://localhost", serverUrl)
        assertTrue(pins!!.matches(Base64.decode(TestCertificates.SERVER)))
        assertFalse(pins.matches(Base64.decode(TestCertificates.ROOT)))
        countly.halt()
    }

    /** The pins of an init do not outlive it. */
    @Test
    fun initWithoutPins_afterOneWithPins_hasNone() = runCountlyTest {
        val countly = Countly()
        countly.init(TestUtils.createBaseConfig(testScheduler).setServerURL("https://localhost").enableCertificatePinning(arrayOf(TestCertificates.SERVER)))
        countly.halt()

        countly.init(TestUtils.createBaseConfig(testScheduler))

        assertEquals(TestUtils.commonURL to null, countly.serverUrlAndPins())
        countly.halt()
    }

    @Test
    fun changedServerUrl_isTheOneGiven() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.requestQueue().changeServerUrl("https://other.example")

        assertEquals("https://other.example", countly.serverUrlAndPins()!!.first)
        countly.halt()
    }
}

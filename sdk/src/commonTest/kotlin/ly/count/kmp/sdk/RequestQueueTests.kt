// Tests for the request queue module: replacing and dropping requests by app key, flushing the queues and what a
// flush leaves, direct requests and their restricted keys, and the metrics request. Ported from the Countly Android
// SDK's RequestQueueTests.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RequestQueueTests {
    private val sampleRequests = arrayOf(
        "app_key=12345qer&timestamp=1604252139458&hour=19&dow=0&tz=120&sdk_version=19.10.0-rc1&sdk_name=java-native-android&begin_session=1&metrics=%7B%22_device%22%3A%22Pixel%22%2C%22_os%22%3A%22Android%22%2C%22_os_version%22%3A%2210%22%2C%22_carrier%22%3A%22LMT%22%2C%22_resolution%22%3A%221080x1794%22%2C%22_density%22%3A%22XXHDPI%22%2C%22_locale%22%3A%22en_US%22%2C%22_app_version%22%3A%221.0%22%2C%22_device_type%22%3A%22mobile%22%7D&location=-23.8043604%2C-46.6718331&city=B%C3%B6ston&country_code=us&ip=10.2.33.12",
        "app_key=qqq45qer&timestamp=1604252139686&hour=19&dow=0&tz=120&sdk_version=20.10.0-rc1&sdk_name=java-native-android&events=%5B%7B%22key%22%3A%22%5BCLY%5D_view%22%2C%22count%22%3A1%2C%22timestamp%22%3A1604252139560%2C%22hour%22%3A19%2C%22dow%22%3A0%2C%22segmentation%22%3A%7B%22Five%22%3A%22Six%22%2C%22segment%22%3A%22Android%22%2C%22name%22%3A%22MainActivity%22%2C%22start%22%3A%221%22%2C%22visit%22%3A%221%22%2C%22One%22%3A2%2C%22Three%22%3A4.44%7D%2C%22sum%22%3A0%7D%5D",
        "app_key=12345qer&timestamp=1604252139761&hour=19&dow=0&tz=120&sdk_version=20.10.0-rc1&sdk_name=java-native-android&count=1&apm=%7B%22type%22%3A%22device%22%2C%22name%22%3A%22app_start%22%2C+%22apm_metrics%22%3A%7B%22duration%22%3A+28833%7D%2C+%22stz%22%3A+1604252110922%2C+%22etz%22%3A+1604252139755%7D",
        "app_key=12345qer&timestamp=1604252161932&hour=19&dow=0&tz=120&sdk_version=20.10.0-rc1&sdk_name=java-native-android&consent=%7B%22push%22%3Atrue%2C%22sessions%22%3Atrue%2C%22location%22%3Atrue%2C%22attribution%22%3Atrue%2C%22crashes%22%3Atrue%2C%22events%22%3Atrue%2C%22star-rating%22%3Atrue%2C%22users%22%3Atrue%2C%22views%22%3Atrue%2C%22apm%22%3Atrue%2C%22location%22%3Atrue%2C%22surveys%22%3Atrue%7D",
        //copied and tweaked first requests
        "timestamp=1604252139761&hour=19&app_key=12345qer&dow=0&tz=120&sdk_version=20.10.0-rc1&sdk_name=java-native-android&count=1&apm=%7B%22type%22%3A%22device%22%2C%22name%22%3A%22app_start%22%2C+%22apm_metrics%22%3A%7B%22duration%22%3A+28833%7D%2C+%22stz%22%3A+1604252110922%2C+%22etz%22%3A+1604252139755%7D",
        "timestamp=1604252161932&hour=19&app_key=qqq45qer&dow=0&tz=120&sdk_version=20.10.0-rc1&sdk_name=java-native-android&consent=%7B%22push%22%3Atrue%2C%22sessions%22%3Atrue%2C%22location%22%3Atrue%2C%22attribution%22%3Atrue%2C%22crashes%22%3Atrue%2C%22events%22%3Atrue%2C%22star-rating%22%3Atrue%2C%22users%22%3Atrue%2C%22views%22%3Atrue%2C%22apm%22%3Atrue%2C%22location%22%3Atrue%2C%22surveys%22%3Atrue%7D",
    )

    private fun TestScope.initCountly(config: CountlyConfig = TestUtils.createBaseConfig(testScheduler)): Countly = Countly().init(config)

    @Test
    fun testRequestQueueRemoveWithoutAppKey() = runCountlyTest {
        val countly = initCountly()

        val resRequests = countly.moduleRequestQueue!!.requestQueueRemoveWithoutAppKey(sampleRequests, "12345qer")

        assertEquals(listOf(sampleRequests[0], sampleRequests[2], sampleRequests[3], sampleRequests[4]), resRequests)
        countly.halt()
    }

    @Test
    fun testRequestQueueRemoveWithoutAppKey_empty() = runCountlyTest {
        val module = initCountly().moduleRequestQueue!!
        assertTrue(module.requestQueueRemoveWithoutAppKey(null, "12345qer").isEmpty())
        assertTrue(module.requestQueueRemoveWithoutAppKey(arrayOf(), "12345qer").isEmpty())
        assertTrue(module.requestQueueRemoveWithoutAppKey(arrayOf(), null).isEmpty())
        assertTrue(module.requestQueueRemoveWithoutAppKey(arrayOf(), "").isEmpty())
    }

    @Test
    fun testRequestQueueReplaceWithAppKey_empty() = runCountlyTest {
        val module = initCountly().moduleRequestQueue!!
        assertEquals(emptyList(), module.requestQueueReplaceWithAppKey(null, "12345qer"))
        assertEquals(emptyList(), module.requestQueueReplaceWithAppKey(arrayOf(), "12345qer"))
        assertEquals(emptyList(), module.requestQueueReplaceWithAppKey(arrayOf(), null))
        assertEquals(emptyList(), module.requestQueueReplaceWithAppKey(arrayOf(), ""))
    }

    @Test
    fun testRequestQueueReplaceWithAppKey() = runCountlyTest {
        val countly = initCountly()

        val resRequests = countly.moduleRequestQueue!!.requestQueueReplaceWithAppKey(sampleRequests, "12345qer")

        val wantedRes = listOf(
            sampleRequests[0],
            sampleRequests[1].replace("app_key=qqq45qer", "app_key=12345qer"),
            sampleRequests[2],
            sampleRequests[3],
            sampleRequests[4],
            sampleRequests[5].replace("app_key=qqq45qer", "app_key=12345qer"),
        )
        assertEquals(wantedRes, resRequests)
        countly.halt()
    }

    @Test
    fun testRequestQueueRemoveWithoutAppKey_nullEntries() = runCountlyTest {
        val countly = initCountly()
        val requests = arrayOf(null, "", sampleRequests[0], sampleRequests[1])

        val resRequests = countly.moduleRequestQueue!!.requestQueueRemoveWithoutAppKey(requests, "12345qer")

        assertEquals(listOf(sampleRequests[0]), resRequests)
        countly.halt()
    }

    @Test
    fun testRequestQueueReplaceWithAppKey_nullEntries() = runCountlyTest {
        val countly = initCountly()
        val requests = arrayOf(null, "", sampleRequests[0], sampleRequests[1])

        val resRequests = countly.moduleRequestQueue!!.requestQueueReplaceWithAppKey(requests, "12345qer")

        assertEquals(listOf("", sampleRequests[0], sampleRequests[1].replace("app_key=qqq45qer", "app_key=12345qer")), resRequests)
        countly.halt()
    }

    /** flushQueues empties the request queue and the event queue. */
    @Test
    fun testFlushQueues_clearsRequestAndEventQueues() = runCountlyTest {
        val countly = initCountly()
        countly.requestQueue().addDirectRequest(mapOf("flush_marker" to "before_flush"))
        countly.events().recordEvent("event_before_flush")
        TestUtils.assertQueueSizes(1, 1, countly)

        countly.requestQueue().flushQueues()

        TestUtils.assertQueueSizes(0, 0, countly)
        countly.halt()
    }

    /** flushQueues leaves started timed events alone, so a timed event started before the flush is recorded when it ends. */
    @Test
    fun testFlushQueues_keepsStartedTimedEvents() = runCountlyTest {
        val countly = initCountly()
        countly.events().startEvent("timed_event")

        countly.requestQueue().flushQueues()
        countly.events().endEvent("timed_event")

        val events = countly.countlyStore!!.getEventList()
        assertEquals(1, events.size)
        assertEquals("timed_event", events[0].key)
        countly.halt()
    }

    /** A direct request is queued with the common parameters; restricted keys are dropped with a w700 each. */
    @Test
    fun addDirectRequest_dropsRestrictedKeys() = runCountlyTest {
        val log = LogRecorder()
        val countly = initCountly(TestUtils.createBaseConfig(testScheduler).setLogListener(log))

        countly.requestQueue().addDirectRequest(mapOf("custom" to "value", "app_key" to "other", "device_id" to "other"))

        val request = TestUtils.getCurrentRQ(countly, "custom=").single()
        TestUtils.validateRequiredParams(request)
        assertEquals("value", request["custom"])
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleRequestQueue] addDirectRequest, removing provided key: [app_key] is a restricted key."))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleRequestQueue] addDirectRequest, [2] restricted keys are removed"))
        assertEquals(2, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** An empty direct request, or one with only restricted keys, queues nothing. */
    @Test
    fun addDirectRequest_emptyOrOnlyRestrictedIsIgnored() = runCountlyTest {
        val countly = initCountly()

        countly.requestQueue().addDirectRequest(emptyMap())
        countly.requestQueue().addDirectRequest(mapOf("checksum" to "x"))

        TestUtils.assertQueueSizes(0, 0, countly)
        assertEquals(3, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** Without any consent a direct request is dropped. */
    @Test
    fun addDirectRequest_withoutConsentIsIgnored() = runCountlyTest {
        val countly = initCountly(TestUtils.createBaseConfig(testScheduler).setRequiresConsent(true))

        countly.requestQueue().addDirectRequest(mapOf("custom" to "value"))

        assertTrue(TestUtils.getCurrentRQ(countly, "custom=").isEmpty())
        countly.halt()
    }

    /** recordMetrics queues the metrics with the given overrides, and only with metrics consent. */
    @Test
    fun recordMetrics() = runCountlyTest {
        val countly = initCountly(TestUtils.createBaseConfig(testScheduler).setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.metrics)))

        countly.requestQueue().recordMetrics(mapOf("_os" to "Overridden"))
        countly.consent().removeConsent(arrayOf(Countly.CountlyFeatureNames.metrics))
        countly.requestQueue().recordMetrics(null)

        val metrics = TestUtils.getCurrentRQ(countly, "metrics=").single()
        assertTrue(metrics.getValue("metrics").contains("\"_os\":\"Overridden\""), metrics.getValue("metrics"))
        countly.halt()
    }

    /** The app crawler checks report the config, and a device named like a crawler is one. */
    @Test
    fun appCrawlers() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler).setAppCrawlerNames(arrayOf("C")).setShouldIgnoreAppCrawlers(true)
        val countly = initCountly(config)

        assertTrue(countly.requestQueue().isDeviceAppCrawler())
        assertTrue(countly.requestQueue().ifShouldIgnoreCrawlers())
        countly.halt()
    }

    /** isHttpPostForced follows the config. */
    @Test
    fun isHttpPostForced() = runCountlyTest {
        val countly = initCountly(TestUtils.createBaseConfig(testScheduler).setHttpPostForced(true))
        assertTrue(countly.requestQueue().isHttpPostForced())
        countly.halt()
    }
}

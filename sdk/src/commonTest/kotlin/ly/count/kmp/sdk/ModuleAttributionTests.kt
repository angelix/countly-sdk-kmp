// Tests for the attribution module: the direct attribution of a campaign and the indirect attribution of advertising
// IDs, given in the config or recorded after init, the values each drops, the types of direct attribution it takes,
// the consent it needs, and the module's accessor and halt. Ported from the Countly Android SDK's
// ModuleAttributionTests; where upstream verifies the calls a mocked request queue receives, these read the requests
// the real queue holds, and the indirect values are compared as JSON objects rather than as text in a hash order.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleAttributionTests {
    private val cid_1 = "abc"
    private val cuid_1 = "123"
    private val daType_Countly = "countly"
    private val daType_test = "_special_test"
    private val daValue_Countly = "{\"cid\":\"$cid_1\", \"cuid\":\"$cuid_1\"}"
    private val daValue_Countly_2 = "{\"cid\":\"\", \"cuid\":\"$cuid_1\"}"
    private val daValue_Countly_3 = "{\"cuid\":\"$cuid_1\"}"
    private val daValue_Countly_4 = "{\"cid\":\"$cid_1\", \"cuid\":\"\"}"
    private val daValue_Countly_5 = "{\"cid\":\"$cid_1\"}"

    private val daValue_Test = "{'asd':'vcx', 'rte':'123'}"

    private val ia_k1 = AttributionIndirectKey.AdvertisingID
    private val ia_v1 = "SomeValue"
    private val ia_k2 = "other"
    private val ia_v2 = "thing"
    private val ia_1 = linkedMapOf<String, String?>(ia_k1 to ia_v1)
    private val ia_1_values = mapOf<String, Any?>(ia_k1 to ia_v1)
    private val ia_1_string = "{\"$ia_k1\":\"$ia_v1\"}"
    private val ia_2 = linkedMapOf<String, String?>(ia_k1 to ia_v1, ia_k2 to ia_v2)
    private val ia_2_values = mapOf<String, Any?>(ia_k1 to ia_v1, ia_k2 to ia_v2)

    /** An instance whose config gives the direct attribution [daType] and [daValue] and the indirect [iaValues]. */
    private fun TestScope.initWithAttribution(daType: String?, daValue: String?, iaValues: Map<String, String?>?, configure: CountlyConfig.() -> Unit = {}): Countly {
        val config = TestUtils.createBaseConfig(testScheduler).setDirectAttribution(daType, daValue).setIndirectAttribution(iaValues)
        config.configure()
        return Countly().init(config)
    }

    /** [ia_1] with the entries upstream adds to it that are dropped: a null key, an empty key, a null and an empty value. */
    private fun ia_1WithBadValues(): Map<String, String?> {
        //a map from Java code can hold a null key, which its Kotlin type does not show
        val values = LinkedHashMap<String?, String?>(ia_1)
        values[null] = "asd"
        values[""] = "asd"
        values["aa"] = null
        values["aa1"] = ""
        @Suppress("UNCHECKED_CAST")
        return values as Map<String, String?>
    }

    /** The indirect attribution values of every request in [countly]'s queue that carries them, in order. */
    private fun indirectAttributions(countly: Countly): List<Map<String, Any?>> =
        TestUtils.getCurrentRQ(countly).filter { "aid" in it }.map { JSONObject(it.getValue("aid")).asMap() }

    /** The campaign ID and campaign user of every direct attribution in [countly]'s queue, in order. */
    private fun directAttributions(countly: Countly): List<Pair<String, String?>> =
        TestUtils.getCurrentRQ(countly).filter { "campaign_id" in it }.map { it.getValue("campaign_id") to it["campaign_user"] }

    /**
     * With no attribution values provided during init, nothing should be recorded
     */
    @Test
    fun basicInitNoAttribution() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)

        assertTrue(indirectAttributions(mCountly).isEmpty())
        assertTrue(directAttributions(mCountly).isEmpty())
        mCountly.halt()
    }

    /**
     * Validate that init time provided direct attribution is recorded correctly
     */
    @Test
    fun basicInitOnlyDA() = runCountlyTest {
        val mCountly = initWithAttribution(daType_Countly, daValue_Countly, null)

        assertTrue(indirectAttributions(mCountly).isEmpty())
        assertEquals(listOf<Pair<String, String?>>(cid_1 to cuid_1), directAttributions(mCountly))
        mCountly.halt()
    }

    /**
     * Validate that init time provided indirect attribution is recorded correctly
     */
    @Test
    fun basicInitOnlyIA() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, ia_1)

        assertEquals(listOf(ia_1_values), indirectAttributions(mCountly))
        assertTrue(directAttributions(mCountly).isEmpty())
        mCountly.halt()
    }

    /**
     * Validate that init time provided indirect attribution is recorded correctly
     * Make sure that useless values are removed
     */
    @Test
    fun basicInitOnlyIABadValues() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, ia_1WithBadValues())

        assertEquals(listOf(ia_1_values), indirectAttributions(mCountly))
        assertTrue(directAttributions(mCountly).isEmpty())
        assertEquals(4, TestUtils.logCode(mCountly, "w700"))
        mCountly.halt()
    }

    /**
     * Validate that init time provided direct and indirect attribution is recorded correctly
     */
    @Test
    fun basicInitDAAndIA() = runCountlyTest {
        val mCountly = initWithAttribution(daType_Countly, daValue_Countly, ia_1)

        assertEquals(listOf(ia_1_values), indirectAttributions(mCountly))
        assertEquals(listOf<Pair<String, String?>>(cid_1 to cuid_1), directAttributions(mCountly))
        mCountly.halt()
    }

    /**
     * Validate that after init provided direct attribution is recorded correctly
     * Both values set, everything recorded
     */
    @Test
    fun postInitOnlyDA() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)

        mCountly.attribution().recordDirectAttribution(daType_Countly, daValue_Countly)

        assertTrue(indirectAttributions(mCountly).isEmpty())
        assertEquals(listOf<Pair<String, String?>>(cid_1 to cuid_1), directAttributions(mCountly))
        mCountly.halt()
    }

    /**
     * Validate that after init provided direct attribution is recorded correctly
     * "cid" is empty, nothing recorded
     */
    @Test
    fun postInitOnlyDA_2() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)

        mCountly.attribution().recordDirectAttribution(daType_Countly, daValue_Countly_2)

        assertTrue(TestUtils.getCurrentRQ(mCountly).isEmpty())
        assertEquals(1, TestUtils.logCode(mCountly, "w700"))
        mCountly.halt()
    }

    /**
     * Validate that after init provided direct attribution is recorded correctly
     * "cid" is null, nothing recorded
     */
    @Test
    fun postInitOnlyDA_3() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)

        mCountly.attribution().recordDirectAttribution(daType_Countly, daValue_Countly_3)

        assertTrue(TestUtils.getCurrentRQ(mCountly).isEmpty())
        assertEquals(1, TestUtils.logCode(mCountly, "w700"))
        mCountly.halt()
    }

    /**
     * Campaign data is read as standard JSON: single-quoted data, which the Android SDK's org.json reads, can not be
     * read, and nothing is recorded
     */
    @Test
    fun postInitOnlyDA_singleQuotedData_isNotRecorded() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)

        mCountly.attribution().recordDirectAttribution(daType_Countly, "{'cid':'$cid_1'}")

        assertTrue(TestUtils.getCurrentRQ(mCountly).isEmpty())
        assertEquals(1, TestUtils.logCode(mCountly, "w700"))
        mCountly.halt()
    }

    /**
     * Validate that after init provided direct attribution is recorded correctly
     * "cuid" is empty string, only "cid" is recorded
     */
    @Test
    fun postInitOnlyDA_4() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)

        mCountly.attribution().recordDirectAttribution(daType_Countly, daValue_Countly_4)

        assertTrue(indirectAttributions(mCountly).isEmpty())
        assertEquals(listOf<Pair<String, String?>>(cid_1 to null), directAttributions(mCountly))
        assertEquals(1, TestUtils.logCode(mCountly, "w700"))
        mCountly.halt()
    }

    /**
     * Validate that after init provided direct attribution is recorded correctly
     * "cuid" is null, only "cid" is recorded
     */
    @Test
    fun postInitOnlyDA_5() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)

        mCountly.attribution().recordDirectAttribution(daType_Countly, daValue_Countly_5)

        assertTrue(indirectAttributions(mCountly).isEmpty())
        assertEquals(listOf<Pair<String, String?>>(cid_1 to null), directAttributions(mCountly))
        assertEquals(0, TestUtils.logCode(mCountly, "w700"))
        mCountly.halt()
    }

    /**
     * Validate that after init provided indirect attribution is recorded correctly
     */
    @Test
    fun postInitOnlyIA() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)

        mCountly.attribution().recordIndirectAttribution(ia_1)

        assertEquals(listOf(ia_1_values), indirectAttributions(mCountly))
        assertTrue(directAttributions(mCountly).isEmpty())
        mCountly.halt()
    }

    /**
     * Validate that after init provided indirect attribution is recorded correctly
     * Make sure that useless values are removed
     */
    @Test
    fun postInitOnlyIABadValues() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)

        mCountly.attribution().recordIndirectAttribution(ia_1WithBadValues())

        assertEquals(listOf(ia_1_values), indirectAttributions(mCountly))
        assertTrue(directAttributions(mCountly).isEmpty())
        assertEquals(4, TestUtils.logCode(mCountly, "w700"))
        mCountly.halt()
    }

    /**
     * Validate that after init provided indirect attribution is recorded correctly
     * Make sure that null attribution value is ignored
     */
    @Test
    fun postInitOnlyIABadValues_2() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)

        mCountly.attribution().recordIndirectAttribution(null)

        assertTrue(TestUtils.getCurrentRQ(mCountly).isEmpty())
        assertEquals(1, TestUtils.logCode(mCountly, "w700"))
        mCountly.halt()
    }

    /**
     * Validate that after init provided indirect attribution is recorded correctly
     * Make sure that multiple provided values are recorded correctly
     */
    @Test
    fun postInitOnlyIA_2() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)

        mCountly.attribution().recordIndirectAttribution(ia_2)

        assertEquals(listOf(ia_2_values), indirectAttributions(mCountly))
        assertTrue(directAttributions(mCountly).isEmpty())
        mCountly.halt()
    }

    /**
     * Make sure that a post init indirect attribution recording is recorded correctly in RQ
     */
    @Test
    fun postInitAddedToRQOnlyIA() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)
        mCountly.attribution().recordIndirectAttribution(ia_1)
        assertEquals(ia_1_string, TestUtils.getCurrentRQ(mCountly).single().getValue("aid"))
        mCountly.halt()
    }

    /**
     * Make sure that a post init indirect attribution recording is recorded correctly in RQ
     * Multiple IA values
     */
    @Test
    fun postInitAddedToRQOnlyIA_2() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)
        mCountly.attribution().recordIndirectAttribution(ia_2)
        val request = TestUtils.getCurrentRQ(mCountly).single()
        assertEquals(ia_2_values, JSONObject(request.getValue("aid")).asMap())
        TestUtils.validateRequiredParams(request)
        mCountly.halt()
    }

    /**
     * Make sure that a post init direct attribution recording is recorded correctly in RQ
     * Both correct values
     */
    @Test
    fun postInitAddedToRQOnlyDA() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)
        mCountly.attribution().recordDirectAttribution(daType_Countly, daValue_Countly)
        val request = TestUtils.getCurrentRQ(mCountly).single()
        assertEquals(cid_1, request["campaign_id"])
        assertEquals(cuid_1, request["campaign_user"])
        TestUtils.validateRequiredParams(request)
        mCountly.halt()
    }

    /**
     * Make sure that a post init direct attribution recording is recorded correctly in RQ
     * Only correct "cid"
     */
    @Test
    fun postInitAddedToRQOnlyDA_2() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)
        mCountly.attribution().recordDirectAttribution(daType_Countly, daValue_Countly_4)
        val request = TestUtils.getCurrentRQ(mCountly).single()
        assertEquals(cid_1, request["campaign_id"])
        assertFalse("campaign_user" in request)
        mCountly.halt()
    }

    /**
     * Make sure that a post init direct attribution recording is recorded correctly in RQ
     * Recording test data
     */
    @Test
    fun postInitAddedToRQOnlyDA_3() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)
        mCountly.attribution().recordDirectAttribution(daType_test, daValue_Test)
        val request = TestUtils.getCurrentRQ(mCountly).single()
        assertEquals(daValue_Test, request["attribution_data"])
        TestUtils.validateRequiredParams(request)
        mCountly.halt()
    }

    /**
     * A direct attribution without a type or data, of a type other than "countly" or "_special_test", or with data
     * that is not a JSON object, is dropped with the warning for what is wrong with it and a w700 each.
     */
    @Test
    fun recordDirectAttribution_invalidCalls_sendNothing() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)
        val typeNotValid = "[ModuleAttribution] recordDirectAttributionInternal, provided campaign type value is not valid. Execution will be aborted."
        val dataNotValid = "[ModuleAttribution] recordDirectAttributionInternal, provided campaign data value is not valid. Execution will be aborted."
        val typeNotSupported = "[ModuleAttribution] recordDirectAttributionInternal, recording direct attribution with a type other than 'countly' is currently not supported. Execution will be aborted."
        val dataNotJson = "[ModuleAttribution] recordDirectAttributionInternal, recording direct attribution data is not in the correct format. Execution will be aborted."
        val calls = listOf(
            Triple(null, daValue_Countly, typeNotValid),
            Triple("", daValue_Countly, typeNotValid),
            Triple(daType_Countly, null, dataNotValid),
            Triple(daType_Countly, "", dataNotValid),
            Triple("other", daValue_Countly, typeNotSupported),
            Triple(daType_Countly, "not json", dataNotJson),
        )

        for ((type, data, warning) in calls) {
            val log = LogRecorder()
            mCountly.L.SetListener(log)

            mCountly.attribution().recordDirectAttribution(type, data)

            assertTrue(log.has(ModuleLog.LogLevel.Warning, warning), "the warning for [$type] [$data]")
        }

        assertTrue(TestUtils.getCurrentRQ(mCountly).isEmpty())
        assertEquals(6, TestUtils.logCode(mCountly, "w700"))
        mCountly.halt()
    }

    /** Indirect attribution values of which none is valid send nothing, with a w700 for each and one for them all. */
    @Test
    fun recordIndirectAttribution_noValidValues_sendsNothing() = runCountlyTest {
        val log = LogRecorder()
        val mCountly = initWithAttribution(null, null, null) { setLogListener(log) }

        mCountly.attribution().recordIndirectAttribution(mapOf("" to "value", "key" to ""))
        mCountly.attribution().recordIndirectAttribution(emptyMap())

        assertTrue(TestUtils.getCurrentRQ(mCountly).isEmpty())
        assertEquals(4, TestUtils.logCode(mCountly, "w700"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleAttribution] recordIndirectAttributionInternal, no valid attribution values were provided"))
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleAttribution] recordIndirectAttributionInternal, provided id values are not valid. Execution will be aborted."))
        mCountly.halt()
    }

    /** An empty indirect attribution in the config is dropped with a warning and a w700. */
    @Test
    fun init_emptyIndirectAttribution_warns() = runCountlyTest {
        val log = LogRecorder()
        val mCountly = initWithAttribution(null, null, emptyMap()) { setLogListener(log) }

        assertTrue(TestUtils.getCurrentRQ(mCountly).isEmpty())
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleAttribution] provided attribution ID for indirect attribution is empty string."))
        assertEquals(1, TestUtils.logCode(mCountly, "w700"))
        mCountly.halt()
    }

    /** A direct attribution in the config without a type, or with an empty one, is dropped with a warning and a w700. */
    @Test
    fun init_directAttributionWithoutAType_warns() = runCountlyTest {
        for (type in listOf(null, "")) {
            val log = LogRecorder()
            val mCountly = initWithAttribution(type, daValue_Countly, null) { setLogListener(log) }

            assertTrue(TestUtils.getCurrentRQ(mCountly).isEmpty())
            assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleAttribution] Can't record direct attribution can't be recorded with an invalid campaign id."), "the type [$type]")
            assertEquals(1, TestUtils.logCode(mCountly, "w700"))
            mCountly.halt()
        }
    }

    /** A direct attribution in the config with empty data warns twice: once in the config's check and once in recording. */
    @Test
    fun init_directAttributionWithEmptyData_warnsTwice() = runCountlyTest {
        val log = LogRecorder()
        val mCountly = initWithAttribution(daType_Countly, "", null) { setLogListener(log) }

        assertTrue(TestUtils.getCurrentRQ(mCountly).isEmpty())
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "[ModuleAttribution] For direct attribution the provided Campaign user ID can't be empty string."))
        assertEquals(2, TestUtils.logCode(mCountly, "w700"))
        mCountly.halt()
    }

    /** Without the attribution consent nothing is sent. */
    @Test
    fun attribution_withoutConsent_sendsNothing() = runCountlyTest {
        val mCountly = initWithAttribution(daType_Countly, daValue_Countly, ia_1) {
            setRequiresConsent(true).setConsentEnabled(arrayOf(Countly.CountlyFeatureNames.location))
        }

        mCountly.attribution().recordDirectAttribution(daType_Countly, daValue_Countly)
        mCountly.attribution().recordIndirectAttribution(ia_1)

        assertTrue(indirectAttributions(mCountly).isEmpty())
        assertTrue(directAttributions(mCountly).isEmpty())
        mCountly.halt()
    }

    /** Halt clears the module from the instance. */
    @Test
    fun halt_clearsTheModule() = runCountlyTest {
        val mCountly = initWithAttribution(null, null, null)

        mCountly.halt()

        assertNull(mCountly.moduleAttribution)
        assertFalse(mCountly.modules.any { it is ModuleAttribution }, "the module list keeps the module")
    }

    /** The attribution is reached only through an initialised instance. */
    @Test
    fun attribution_beforeInit_throws() {
        val log = LogRecorder()
        val countly = Countly()
        countly.L.SetListener(log)

        val thrown = assertFailsWith<IllegalStateException> { countly.attribution() }

        assertEquals("Countly.sharedInstance().init must be called before accessing attribution", thrown.message)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "Countly.sharedInstance().init must be called before accessing attribution"))
    }
}

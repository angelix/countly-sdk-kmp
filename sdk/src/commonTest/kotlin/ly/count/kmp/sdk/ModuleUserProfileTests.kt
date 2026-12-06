// Tests for user profiles: the predefined and custom user properties and the modifiers of custom properties a profile
// collects, the limits applied to them, the user_details request a save sends, the properties the config gives at
// init, and the calls a halted or uninitialised instance refuses. Ported from the Countly Android SDK's
// ModuleUserProfileTests.
package ly.count.kmp.sdk

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class ModuleUserProfileTests {
    /** The user profile module of [countly]. */
    private fun profileOf(countly: Countly): ModuleUserProfile = countly.moduleUserProfile!!

    /**
     * Testing basic flow
     */
    @Test
    fun setAndSaveValues() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        val predefined = TestUtils.map(
            "name", "Test Test",
            "username", "test",
            "email", "test@gmail.com",
            "organization", "Tester",
            "phone", "+1234567890",
            "gender", "M",
            "picture", "http://domain.com/test.png",
            "byear", 2000,
        )
        countly.userProfile().setProperties(predefined + TestUtils.map("key1", "value1", "key2", "value2"))
        countly.userProfile().save()

        validateUserProfileRequest(countly, 0, 1, predefined, TestUtils.map("key1", "value1", "key2", "value2"))
        countly.halt()
    }

    /**
     * When recording an event, already not synced user profile data should be sent
     * before event sent, so event save will not be triggered
     */
    @Test
    fun SavingWritesEQIntoRQ() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        TestUtils.assertQueueSizes(0, 0, countly)
        countly.userProfile().setProperty("name", "Test Test")
        TestUtils.assertQueueSizes(0, 0, countly)

        countly.events().recordEvent("a")
        validateUserProfileRequest(countly, 0, 1, TestUtils.map("name", "Test Test"), TestUtils.map())
        countly.halt()
    }

    private fun assertAllValuesNull(mup: ModuleUserProfile) {
        assertNull(mup.name)
        assertNull(mup.username)
        assertNull(mup.email)
        assertNull(mup.org)
        assertNull(mup.phone)
        assertNull(mup.gender)
        assertNull(mup.picture)
        assertEquals(0, mup.byear)
        assertNull(mup.custom)
        assertNull(mup.customMods)
    }

    private fun assertGivenCustomValues(data: Map<String, Any?>, mup: ModuleUserProfile) {
        assertEquals(data.size, mup.custom!!.size)

        for ((key, value) in data) {
            assertEquals(value, mup.custom!![key])
        }
    }

    private fun assertGivenValues(data: Map<String, Any?>, mup: ModuleUserProfile) {
        assertEquals(data["name"], mup.name)
        assertEquals(data["username"], mup.username)
        assertEquals(data["email"], mup.email)
        assertEquals(data["organization"], mup.org)
        assertEquals(data["phone"], mup.phone)
        assertEquals(data["picture"], mup.picture)
        assertEquals(data["picturePath"], mup.picturePath)
        assertEquals(data["gender"], mup.gender)
        assertEquals((data["byear"] as String?)?.toInt() ?: 0, mup.byear)
    }

    private fun createSetData_1(): Map<String, Any?> = TestUtils.map(
        "name", "Test Test" + Random.nextInt(),
        "username", "test" + Random.nextInt(),
        "email", "test@gmail.com" + Random.nextInt(),
        "organization", "Tester" + Random.nextInt(),
        "phone", "+1234567890" + Random.nextInt(),
        "gender", "M" + Random.nextInt(),
        "picture", "http://domain.com/test.png" + Random.nextInt(),
        // a birth year of 0 is the profile's "not set", which its JSON and requests leave out, so the year starts at 1
        "byear", "" + Random.nextInt(1, 100_000),
    )

    private fun createCustomSetData_1(): Map<String, Any?> = TestUtils.map(
        "key" + Random.nextInt(), "value" + Random.nextInt(),
        "key" + Random.nextInt(), "value2" + Random.nextInt(),
        "key" + Random.nextInt(), "value2" + Random.nextInt(),
        "key" + Random.nextInt(), "value2" + Random.nextInt(),
        "key" + Random.nextInt(), "value2" + Random.nextInt(),
        "key" + Random.nextInt(), "value2" + Random.nextInt(),
    )

    @Test
    fun testSetData() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperties(
            TestUtils.map(
                "name", "Test Test",
                "username", "test",
                "email", "test@gmail.com",
                "organization", "Tester",
                "phone", "+1234567890",
                "gender", "M",
                "picture", "http://domain.com/test.png",
                "byear", "2000",
                "key12", "value1",
                "key22", "value2",
            ),
        )

        val mup = profileOf(countly)
        assertEquals("Test Test", mup.name)
        assertEquals("test", mup.username)
        assertEquals("test@gmail.com", mup.email)
        assertEquals("Tester", mup.org)
        assertEquals("+1234567890", mup.phone)
        assertEquals("M", mup.gender)
        assertEquals("http://domain.com/test.png", mup.picture)
        assertEquals(2000, mup.byear)
        assertFalse(mup.isSynced)
        assertEquals(2, mup.custom!!.size)
        assertEquals("value1", mup.custom!!["key12"])
        assertEquals("value2", mup.custom!!["key22"])
        countly.halt()
    }

    @Test
    fun testSetData_2() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        assertAllValuesNull(profileOf(countly))

        val data = createSetData_1()
        val customData = createCustomSetData_1()

        countly.userProfile().setProperties(data)
        countly.userProfile().setProperties(customData)

        assertGivenValues(data, profileOf(countly))
        assertGivenCustomValues(customData, profileOf(countly))
        countly.halt()
    }

    @Test
    fun testCustomData() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperties(TestUtils.map("key1", "value1", "key2", "value2"))
        countly.userProfile().setProperty("key_prop", "value_prop")

        assertEquals("value1", profileOf(countly).custom!!["key1"])
        assertEquals("value2", profileOf(countly).custom!!["key2"])
        assertEquals("value_prop", profileOf(countly).custom!!["key_prop"])
        countly.halt()
    }

    @Test
    fun testCustomData_2() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        val data = createCustomSetData_1()
        countly.userProfile().setProperties(data)

        assertGivenCustomValues(data, profileOf(countly))
        countly.halt()
    }

    @Test
    fun testCustomModifiers() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        val mup = profileOf(countly)

        mup.modifyCustomData("key_inc", 1, "\$inc")
        mup.modifyCustomData("key_mul", 2, "\$mul")
        mup.modifyCustomData("key_set", "test1", "\$addToSet")
        mup.modifyCustomData("key_set", "test2", "\$addToSet")

        assertEquals(1, mup.customMods!!.getValue("key_inc").getInt("\$inc"))
        assertEquals(2, mup.customMods!!.getValue("key_mul").getInt("\$mul"))
        assertEquals("test1", mup.customMods!!.getValue("key_set").getJSONArray("\$addToSet").getString(0))
        assertEquals("test2", mup.customMods!!.getValue("key_set").getJSONArray("\$addToSet").getString(1))
        countly.halt()
    }

    @Test
    fun testClear() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().clear()
        assertAllValuesNull(profileOf(countly))

        val data = createSetData_1()
        countly.userProfile().setProperties(data)
        assertGivenValues(data, profileOf(countly))

        countly.userProfile().clear()

        assertAllValuesNull(profileOf(countly))
        assertTrue(profileOf(countly).isSynced)
        countly.halt()
    }

    @Test
    fun testJSON() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperties(
            TestUtils.map(
                "name", "Test Test",
                "username", "test",
                "email", "test@gmail.com",
                "organization", "Tester",
                "phone", "+1234567890",
                "gender", "M",
                "picture", "http://domain.com/test.png",
                "byear", "2000",
            ),
        )
        countly.userProfile().setProperties(TestUtils.map("key1", "value1", "key2", "value2"))

        countly.userProfile().setProperty("key_prop", "value_prop")
        profileOf(countly).modifyCustomData("key_inc", 1, "\$inc")
        profileOf(countly).modifyCustomData("key_mul", 2, "\$mul")
        profileOf(countly).modifyCustomData("key_set", "test1", "\$addToSet")
        profileOf(countly).modifyCustomData("key_set", "test2", "\$addToSet")

        val json = profileOf(countly).toJSON()
        assertEquals("Test Test", json.getString("name"))
        assertEquals("test", json.getString("username"))
        assertEquals("test@gmail.com", json.getString("email"))
        assertEquals("Tester", json.getString("organization"))
        assertEquals("+1234567890", json.getString("phone"))
        assertEquals("M", json.getString("gender"))
        assertEquals("http://domain.com/test.png", json.getString("picture"))
        assertEquals(2000, json.getInt("byear"))
        assertEquals("value1", json.getJSONObject("custom").getString("key1"))
        assertEquals("value2", json.getJSONObject("custom").getString("key2"))
        assertEquals("value_prop", json.getJSONObject("custom").getString("key_prop"))
        assertEquals(1, json.getJSONObject("custom").getJSONObject("key_inc").getInt("\$inc"))
        assertEquals(2, json.getJSONObject("custom").getJSONObject("key_mul").getInt("\$mul"))
        assertEquals("test1", json.getJSONObject("custom").getJSONObject("key_set").getJSONArray("\$addToSet").getString(0))
        assertEquals("test2", json.getJSONObject("custom").getJSONObject("key_set").getJSONArray("\$addToSet").getString(1))
        countly.halt()
    }

    /** The JSON of a profile carries each predefined and custom value it was given. */
    @Test
    fun testJSON_2() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        assertAllValuesNull(profileOf(countly))

        val data = createSetData_1()
        val customData = createCustomSetData_1()

        countly.userProfile().setProperties(data)
        countly.userProfile().setProperties(customData)

        val json = profileOf(countly).toJSON()
        for ((key, value) in data) {
            if (key == "byear") {
                assertEquals((value as String).toInt(), json.getInt(key))
            } else {
                assertEquals(value, json.getString(key))
            }
        }
        val custom = json.getJSONObject("custom")
        assertEquals(customData.size, custom.length())
        for ((key, value) in customData) {
            assertEquals(value, custom.getString(key))
        }
        countly.halt()
    }

    /** The JSON of an empty profile carries only an empty custom object. */
    @Test
    fun testJSON_3() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        assertAllValuesNull(profileOf(countly))

        assertEquals("""{"custom":{}}""", profileOf(countly).toJSON().toString())
        countly.halt()
    }

    @Test
    fun testGetDataForRequest() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        assertAllValuesNull(profileOf(countly))

        countly.userProfile().setProperties(createSetData_1())
        countly.userProfile().setProperties(createCustomSetData_1())

        val req = profileOf(countly).getDataForRequest()

        assertTrue(req.contains("&user_details="))
        assertTrue(req.contains("username"))
        assertTrue(req.contains("email"))
        assertTrue(req.contains("organization"))
        assertTrue(req.contains("picture"))
        assertTrue(req.contains("gender"))
        assertTrue(req.contains("custom"))
        assertTrue(req.contains("byear"))
        countly.halt()
    }

    /** A picture path the platform can not take for a path, here one holding a NUL character, names no file: it is left out. */
    @Test
    fun picturePath_thatIsNoValidPath_isLeftOut() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperty("picturePath", "picture\u0000.png")

        assertNull(profileOf(countly).picturePath)
        assertEquals(1, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /**
     * A picture path naming a file that can be read goes with the user details, for the picture to be uploaded; one
     * naming no file is left out and counted as w700.
     */
    @OptIn(ExperimentalUuidApi::class)
    @Test
    fun picturePath_ofAReadableFile_goesWithTheUserDetails() = runCountlyTest {
        val picture = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "countly-test-${Uuid.random()}.png"
        FileSystem.SYSTEM.write(picture) { write(byteArrayOf(1, 2, 3)) }
        try {
            val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

            countly.userProfile().setProperty("picturePath", picture.toString())
            assertEquals(picture.toString(), profileOf(countly).picturePath)
            countly.userProfile().save()

            val request = TestUtils.getCurrentRQ(countly).single()
            assertEquals(picture.toString(), request["picturePath"])
            assertEquals(JSONObject().put("custom", JSONObject()).toString(), request["user_details"])

            countly.userProfile().setProperty("picturePath", "$picture.missing")
            assertNull(profileOf(countly).picturePath)
            assertEquals(1, TestUtils.logCode(countly, "w700"))
            countly.halt()
        } finally {
            FileSystem.SYSTEM.delete(picture)
        }
    }

    /**
     * Test that custom data keys are truncated to the maximum allowed length (10)
     * Due to truncation, the keys "hair_color_id" and "hair_color_tone" will be merged into "hair_color"
     * The value of "hair_color" will be the value of "hair_color_tone" since it was set last
     * The value of "hair_skin_tone" will be truncated to "hair_skin_"
     * Tha last value of "hair_color" will be "black"
     * And predefined key "picturePath" is not truncated
     */
    @Test
    fun internalLimit_testCustomData() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.sdkInternalLimits.setMaxKeyLength(10)
        val countly = Countly().init(config)

        countly.userProfile().setProperties(TestUtils.map("hair_color_id", 4567, "hair_color_tone", "bold"))
        assertEquals(1, profileOf(countly).custom!!.size)
        assertEquals("bold", profileOf(countly).custom!!["hair_color"])

        countly.userProfile().setProperty("hair_color", "black")
        countly.userProfile().setProperty("hair_skin_tone", "yellow")
        countly.userProfile().setProperty("picturePath", "Test Test")
        assertEquals(2, profileOf(countly).custom!!.size)
        assertNull(profileOf(countly).picturePath)
        assertEquals("black", profileOf(countly).custom!!["hair_color"])
        assertEquals("yellow", profileOf(countly).custom!!["hair_skin_"])
        countly.halt()
    }

    /**
     * Test that custom data keys are truncated to the maximum allowed length (10)
     * Due to truncation, for push keys, the keys "reminder" and "rock" will be merged into same key
     */
    @Test
    fun internalLimit_testCustomModifiers() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.sdkInternalLimits.setMaxKeyLength(10)
        val countly = Countly().init(config)
        val mup = profileOf(countly)

        mup.modifyCustomData("key_inc_with", 1, "\$inc")
        mup.modifyCustomData("key_mul_width", 2, "\$mul")
        countly.userProfile().push("key_push_reminder", "test1")
        countly.userProfile().push("key_push_rock", "test3")

        assertEquals(1, mup.customMods!!.getValue("key_inc_wi").getInt("\$inc"))
        assertEquals(2, mup.customMods!!.getValue("key_mul_wi").getInt("\$mul"))
        assertEquals(2, mup.customMods!!.getValue("key_push_r").getJSONArray("\$push").length())
        assertEquals("test1", mup.customMods!!.getValue("key_push_r").getJSONArray("\$push").getString(0))
        assertEquals("test3", mup.customMods!!.getValue("key_push_r").getJSONArray("\$push").getString(1))
        countly.halt()
    }

    /**
     * "setProperties" with both custom and predefined properties
     * custom properties should be truncated but predefined properties should not be truncated
     * validate that the predefined properties are not truncated
     */
    @Test
    fun internalLimit_setProperties() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.sdkInternalLimits.setMaxKeyLength(2)
        val countly = Countly().init(config)

        countly.userProfile().setProperties(
            TestUtils.map(
                ModuleUserProfile.BYEAR_KEY, 2000,
                ModuleUserProfile.EMAIL_KEY, "email",
                ModuleUserProfile.GENDER_KEY, "Male",
                ModuleUserProfile.PHONE_KEY, "phone",
                ModuleUserProfile.ORG_KEY, "org",
                ModuleUserProfile.USERNAME_KEY, "username",
                ModuleUserProfile.NAME_KEY, "name",
                ModuleUserProfile.PICTURE_KEY, "picture",
                "custom1", "value1",
                "custom2", 23,
                "hair", "black",
            ),
        )
        countly.userProfile().save()

        validateUserProfileRequest(
            countly, 0, 1,
            TestUtils.map(
                ModuleUserProfile.BYEAR_KEY, 2000,
                ModuleUserProfile.EMAIL_KEY, "email",
                ModuleUserProfile.GENDER_KEY, "Male",
                ModuleUserProfile.PHONE_KEY, "phone",
                ModuleUserProfile.ORG_KEY, "org",
                ModuleUserProfile.USERNAME_KEY, "username",
                ModuleUserProfile.NAME_KEY, "name",
                ModuleUserProfile.PICTURE_KEY, "picture",
            ),
            //"custom1" and "custom2" both become "cu", and the value set last stays
            TestUtils.map("cu", 23, "ha", "black"),
        )
        countly.halt()
    }

    /**
     * Given max value size truncates the values of the:
     * - Custom user property values
     * - user property values except picture
     * Validate all values are truncated to the max value size that is 2
     * And validate non-String values are not clipped
     */
    @Test
    fun internalLimit_setProperties_maxValueSize() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.sdkInternalLimits.setMaxValueSize(2)
        val countly = Countly().init(config)

        countly.userProfile().setProperties(
            TestUtils.map(
                ModuleUserProfile.BYEAR_KEY, 2000,
                ModuleUserProfile.EMAIL_KEY, "email",
                ModuleUserProfile.GENDER_KEY, "Male",
                ModuleUserProfile.PHONE_KEY, "phone",
                ModuleUserProfile.ORG_KEY, "org",
                ModuleUserProfile.USERNAME_KEY, "username",
                ModuleUserProfile.NAME_KEY, "name",
                ModuleUserProfile.PICTURE_KEY, "picture",
                ConnectionProcessor.PICTURE_PATH_KEY, "TestTest",
                "custom1", "value1",
                "custom2", 23,
                "hair", "black",
                "custom3", 1234,
                "custom4", 1234.5,
                "custom5", true,
                "custom6", Any(),
            ),
        )
        countly.userProfile().save()

        validateUserProfileRequest(
            countly, 0, 1,
            TestUtils.map(
                ModuleUserProfile.BYEAR_KEY, 2000,
                ModuleUserProfile.EMAIL_KEY, "em",
                ModuleUserProfile.GENDER_KEY, "Ma",
                ModuleUserProfile.PHONE_KEY, "ph",
                ModuleUserProfile.ORG_KEY, "or",
                ModuleUserProfile.USERNAME_KEY, "us",
                ModuleUserProfile.NAME_KEY, "na",
                ModuleUserProfile.PICTURE_KEY, "picture",
            ),
            TestUtils.map(
                "custom1", "va",
                "custom2", 23,
                "hair", "bl",
                "custom3", 1234,
                "custom4", 1234.5,
                "custom5", true,
            ),
        )
        countly.halt()
    }

    /**
     * Given max value size for pictures 4096 truncates the value of the picture
     * and is not affected by the general max value size
     */
    @Test
    fun internalLimit_setProperties_maxValueSizePicture() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.sdkInternalLimits.setMaxValueSize(2)
        val countly = Countly().init(config)

        val picture = randomString(6000)

        countly.userProfile().setProperties(TestUtils.map(ModuleUserProfile.PICTURE_KEY, picture))
        countly.userProfile().save()

        validateUserProfileRequest(countly, 0, 1, TestUtils.map(ModuleUserProfile.PICTURE_KEY, picture.substring(0, 4096)), TestUtils.map())
        countly.halt()
    }

    /**
     * The limit set with setMaxValueSizePicture truncates the picture independently of the general
     * value size limit, and a limit below 1 is raised to 1 rather than dropping the picture.
     */
    @Test
    fun internalLimit_setMaxValueSizePicture_truncatesAndClampsToOne() = runCountlyTest {
        val picture = randomString(6000)
        val limitAndExpectedLength = listOf(100 to 100, 0 to 1, -5 to 1)
        for ((limit, expectedLength) in limitAndExpectedLength) {
            val config = TestUtils.createBaseConfig(testScheduler)
            config.sdkInternalLimits.setMaxValueSize(2).setMaxValueSizePicture(limit)
            val countly = Countly().init(config)

            countly.userProfile().setProperties(TestUtils.map(ModuleUserProfile.PICTURE_KEY, picture))
            countly.userProfile().save()

            validateUserProfileRequest(countly, 0, 1, TestUtils.map(ModuleUserProfile.PICTURE_KEY, picture.substring(0, expectedLength)), TestUtils.map())
            countly.halt()
        }
    }

    /**
     * Given max segmentation values will truncate custom user properties to the correct length; the properties set
     * first are dropped
     */
    @Test
    fun internalLimit_setProperties_maxSegmentationValues() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.sdkInternalLimits.setMaxSegmentationValues(2)
        val countly = Countly().init(config)

        countly.userProfile().setProperties(TestUtils.map("a", "b", "c", "d", "f", 5, "level", 45, "age", 101))
        countly.userProfile().save()

        validateUserProfileRequest(countly, 0, 1, TestUtils.map(), TestUtils.map("level", 45, "age", 101))
        countly.halt()
    }

    /**
     * Given max segmentation values won't truncate custom mods
     */
    @Test
    fun internalLimit_customMods_maxSegmentationValues() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.sdkInternalLimits.setMaxSegmentationValues(2)
        val countly = Countly().init(config)

        countly.userProfile().incrementBy("inc", 1)
        countly.userProfile().multiply("mul", 2_456_789)
        countly.userProfile().push("rem", "ORIELY")
        countly.userProfile().push("rem", "HUH")
        countly.userProfile().save()

        validateUserProfileRequest(
            countly, 0, 1, TestUtils.map(),
            TestUtils.map(
                "mul", json("\$mul", 2_456_789),
                "rem", json("\$push", JSONArray(listOf("ORIELY", "HUH"))),
                "inc", json("\$inc", 1),
            ),
        )
        countly.halt()
    }

    /**
     * Given max value size truncates the values of the:
     * - Custom user property values
     * - user property values
     * Validate all values are truncated to the max value size that is 2
     * And validate non-String values are not clipped
     */
    @Test
    fun internalLimit_testCustomModifiers_setMaxValueSize() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
        config.sdkInternalLimits.setMaxValueSize(2)
        val countly = Countly().init(config)

        countly.userProfile().incrementBy("inc", 1)
        countly.userProfile().multiply("mul", 2_456_789)
        countly.userProfile().push("rem", "ORIELY")
        countly.userProfile().push("rem", "HUH")
        countly.userProfile().pull("pll", "PULL")
        countly.userProfile().pushUnique("pshu", "PUSH")
        countly.userProfile().saveMax("sm", 455)
        countly.userProfile().saveMin("smi", 6789)
        countly.userProfile().setOnce("stc", "ONCE")

        val customMods = profileOf(countly).customMods!!
        assertEquals(1, customMods.getValue("inc").getInt("\$inc"))
        assertEquals(2_456_789, customMods.getValue("mul").getInt("\$mul"))
        assertEquals(2, customMods.getValue("rem").getJSONArray("\$push").length())
        assertEquals("OR", customMods.getValue("rem").getJSONArray("\$push").getString(0))
        assertEquals("HU", customMods.getValue("rem").getJSONArray("\$push").getString(1))
        assertEquals("PU", customMods.getValue("pll").getString("\$pull"))
        assertEquals("PU", customMods.getValue("pshu").getString("\$addToSet"))
        assertEquals("455", customMods.getValue("sm").getString("\$max"))
        assertEquals("6789", customMods.getValue("smi").getString("\$min"))
        assertEquals("ON", customMods.getValue("stc").getString("\$setOnce"))
        countly.halt()
    }

    /**
     * Validate that null value is eliminated from the user profile data
     */
    @Test
    fun setUserProperties_null() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperties(TestUtils.map("null", null))
        countly.userProfile().save()

        validateUserProfileRequest(countly, 0, 1, TestUtils.map(), TestUtils.map())
        assertEquals(1, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /**
     * "setProperties" with Array properties
     * Validate that all primitive types arrays are successfully recorded
     * And validate that arrays of basic values are recorded too
     */
    @Test
    fun setProperties_validateSupportedArrays() = runCountlyTest {
        val arr = intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val arrB = booleanArrayOf(true, false, true, false, true, false, true, false, true, false)
        val arrS = arrayOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10")
        val arrL = longArrayOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrD = doubleArrayOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrLO = arrayOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrDO = arrayOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrBO = arrayOf(true, false)
        val arrIO = arrayOf(Int.MAX_VALUE, Int.MIN_VALUE)
        val arrObj = arrayOf<Any>("1", 1, 1.1, true, Long.MAX_VALUE)
        val arrObjStr = arrayOf<Any>("1", "1", "1.1d", "true", "Long.MAX_VALUE")

        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperties(
            TestUtils.map(
                "arr", arr,
                "arrB", arrB,
                "arrS", arrS,
                "arrL", arrL,
                "arrD", arrD,
                "arrLO", arrLO,
                "arrDO", arrDO,
                "arrBO", arrBO,
                "arrIO", arrIO,
                "arrObj", arrObj,
                "arrObjStr", arrObjStr,
            ),
        )
        countly.userProfile().save()

        validateUserProfileRequest(
            countly, 0, 1, TestUtils.map(),
            TestUtils.map(
                "arr", JSONArray(array = arr),
                "arrB", JSONArray(array = arrB),
                "arrS", JSONArray(array = arrS),
                "arrL", JSONArray(array = arrL),
                "arrD", JSONArray(array = arrD),
                "arrLO", JSONArray(array = arrLO),
                "arrDO", JSONArray(array = arrDO),
                "arrBO", JSONArray(array = arrBO),
                "arrIO", JSONArray(array = arrIO),
                "arrObj", JSONArray(array = arrObj),
                "arrObjStr", JSONArray(array = arrObjStr),
            ),
        )
        countly.halt()
    }

    /**
     * "setProperties" with List properties
     * Validate that all primitive types Lists are successfully recorded
     * But Generic type of Object list which its values are only primitive types are recorded
     */
    @Test
    fun setProperties_validateSupportedLists() = runCountlyTest {
        val arr = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val arrB = listOf(true, false, true, false, true, false, true, false, true, false)
        val arrS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10")
        val arrLO = listOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrDO = listOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrBO = listOf(true, false)
        val arrIO = listOf(Int.MAX_VALUE, Int.MIN_VALUE)
        val arrObj = listOf<Any>("1", 1, 1.1, true, Long.MAX_VALUE)
        val arrObjStr = listOf<Any>("1", "1", "1.1d", "true", "Long.MAX_VALUE")

        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperties(
            TestUtils.map(
                "arr", arr,
                "arrB", arrB,
                "arrS", arrS,
                "arrLO", arrLO,
                "arrDO", arrDO,
                "arrBO", arrBO,
                "arrIO", arrIO,
                "arrObj", arrObj,
                "arrObjStr", arrObjStr,
            ),
        )
        countly.userProfile().save()

        validateUserProfileRequest(
            countly, 0, 1, TestUtils.map(),
            TestUtils.map(
                "arr", JSONArray(arr),
                "arrB", JSONArray(arrB),
                "arrS", JSONArray(arrS),
                "arrLO", JSONArray(arrLO),
                "arrDO", JSONArray(arrDO),
                "arrBO", JSONArray(arrBO),
                "arrIO", JSONArray(arrIO),
                "arrObjStr", JSONArray(arrObjStr),
                "arrObj", JSONArray(arrObj),
            ),
        )
        countly.halt()
    }

    /**
     * "setProperties" with JSONArray properties
     * Validate that all primitive types JSONArrays are successfully recorded
     */
    @Test
    fun setProperties_validateSupportedJSONArrays() = runCountlyTest {
        val arr = JSONArray(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10))
        val arrB = JSONArray(listOf(true, false, true, false, true, false, true, false, true, false))
        val arrS = JSONArray(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10"))
        val arrL = JSONArray(listOf(Long.MAX_VALUE, Long.MIN_VALUE))
        val arrD = JSONArray(listOf(Double.MAX_VALUE, Double.MIN_VALUE))
        val arrBO = JSONArray(listOf(true, false))
        val arrIO = JSONArray(listOf(Int.MAX_VALUE, Int.MIN_VALUE))
        val arrObj = JSONArray(listOf("1", 1, 1.1, true, Long.MAX_VALUE))

        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        val userProperties = TestUtils.map(
            "arr", arr,
            "arrB", arrB,
            "arrS", arrS,
            "arrL", arrL,
            "arrD", arrD,
            "arrBO", arrBO,
            "arrIO", arrIO,
            "arrObj", arrObj,
        )

        countly.userProfile().setProperties(userProperties)
        countly.userProfile().save()

        validateUserProfileRequest(countly, 0, 1, TestUtils.map(), userProperties)
        countly.halt()
    }

    /**
     * "setProperties" with invalid data types
     * Validate that unsupported data types are not recorded
     */
    @Test
    fun setProperties_unsupportedDataTypes() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler).setEventQueueSizeToSend(1)
        val countly = Countly().init(config)

        countly.userProfile().setProperties(
            TestUtils.map(
                "a", TestUtils.map(),
                "b", JSONObject(),
                "c", Any(),
                "d", setOf<Any>(),
                "e", ModuleLog(),
            ),
        )
        countly.userProfile().save()

        validateUserProfileRequest(countly, 0, 1, TestUtils.map(), TestUtils.map())
        assertEquals(5, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** A NaN or infinite number, alone or in a list or array, is not recorded; the other properties are saved. */
    @Test
    fun setProperties_nonFiniteNumbers() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperties(
            TestUtils.map(
                "a", 1,
                "nan", Double.NaN,
                "infinite", Float.POSITIVE_INFINITY,
                "list", listOf(1.5, Double.NaN),
                "array", doubleArrayOf(Double.NEGATIVE_INFINITY),
            ),
        )
        countly.userProfile().save()

        validateUserProfileRequest(countly, 0, 1, TestUtils.map(), TestUtils.map("a", 1))
        assertEquals(4, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /**
     * A kotlinx JSON number that is NaN or infinite, alone or in a list, is not recorded; the other properties are
     * saved.
     */
    @Test
    fun setProperties_nonFiniteJsonNumbers() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperties(
            TestUtils.map(
                "a", 1,
                "nan", JsonPrimitive(Double.NaN),
                "list", listOf(JsonPrimitive(Double.POSITIVE_INFINITY)),
            ),
        )
        countly.userProfile().save()

        validateUserProfileRequest(countly, 0, 1, TestUtils.map(), TestUtils.map("a", 1))
        assertEquals(2, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** A remote config value holding an array, a kotlinx JsonArray, is saved as the array it is. */
    @Test
    fun setProperty_remoteConfigArray() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        val array = Json.parseToJsonElement("""[1, "a", true, 2.5]""").jsonArray

        countly.userProfile().setProperty("array", array)
        countly.userProfile().save()

        assertEquals("""{"custom":{"array":[1,"a",true,2.5]}}""", TestUtils.getCurrentRQ(countly).single()["user_details"])
        countly.halt()
    }

    /** The user properties the config gives are saved at the end of init. */
    @Test
    fun userPropertiesOfTheConfig_areSavedAtInit() = runCountlyTest {
        val config = TestUtils.createBaseConfig(testScheduler)
            .setUserProperties(TestUtils.map("name", "Config User", "level", 7))
        val countly = Countly().init(config)

        validateUserProfileRequest(countly, 0, 1, TestUtils.map("name", "Config User"), TestUtils.map("level", 7))
        countly.halt()
    }

    /** Calls without a key or a map change nothing in the profile; the ones without a key count w700. */
    @Test
    fun callsWithoutAKey_changeNothing() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperty(null, "value")
        countly.userProfile().increment(null)
        countly.userProfile().incrementBy(null, 2)
        countly.userProfile().push(null, "value")
        countly.userProfile().setProperties(null)

        assertAllValuesNull(profileOf(countly))
        assertTrue(profileOf(countly).isSynced)
        assertEquals(4, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** The modifiers that take a String ignore a null value, counting a w700 each, and leave the profile unchanged. */
    @Test
    fun modifiersWithANullValue_changeNothing() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setOnce("a", null)
        countly.userProfile().push("b", null)
        countly.userProfile().pushUnique("c", null)
        countly.userProfile().pull("d", null)

        assertNull(profileOf(countly).customMods)
        assertTrue(profileOf(countly).isSynced)
        assertEquals(4, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /**
     * A modifier other than the array ones replaces the one given before it for the same key, so only the value given
     * last is sent: two increments before a save send the second one.
     */
    @Test
    fun modifierOfTheSameKey_sendsTheValueGivenLast() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().incrementBy("counter", 1)
        countly.userProfile().incrementBy("counter", 2)
        countly.userProfile().save()

        validateUserProfileRequest(countly, 0, 1, TestUtils.map(), TestUtils.map("counter", json("\$inc", 2)))
        countly.halt()
    }

    /** An empty predefined property is sent as null, which removes it on the server. */
    @Test
    fun emptyPredefinedProperty_isSentAsNull() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperty("name", "")
        countly.userProfile().save()

        validateUserProfileRequest(countly, 0, 1, TestUtils.map("name", JSONObject.NULL), TestUtils.map())
        countly.halt()
    }

    /** A negative birth year is sent as null, which removes it on the server. */
    @Test
    fun negativeBirthYear_isSentAsNull() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperty("byear", -1)
        countly.userProfile().save()

        validateUserProfileRequest(countly, 0, 1, TestUtils.map("byear", JSONObject.NULL), TestUtils.map())
        countly.halt()
    }

    /** A birth year that is not a whole number is left out, counting a w700. */
    @Test
    fun birthYearThatIsNotANumber_isLeftOut() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperty("byear", "nineteen")
        countly.userProfile().save()

        validateUserProfileRequest(countly, 0, 1, TestUtils.map(), TestUtils.map())
        assertEquals(1, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** An empty map of properties changes nothing, so nothing is sent, and counts a w700. */
    @Test
    fun setProperties_emptyMap_changesNothing() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.userProfile().setProperties(emptyMap())
        countly.userProfile().save()

        TestUtils.assertQueueSizes(0, 0, countly)
        assertEquals(1, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    /** Stopping the instance with no session to end still sends the pending changes, so they outlive the instance. */
    @Test
    fun stop_withoutASession_savesThePendingChanges() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler).enableManualSessionControl())
        countly.userProfile().setProperty("name", "Stopping User")

        countly.stop()

        validateUserProfileRequest(countly, 0, 1, TestUtils.map("name", "Stopping User"), TestUtils.map())
    }

    /** Sending the stored requests saves the pending changes first, so they go out with them. */
    @Test
    fun attemptToSendStoredRequests_savesThePendingChanges() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))
        countly.userProfile().setProperty("level", 3)

        countly.requestQueue().attemptToSendStoredRequests()

        validateUserProfileRequest(countly, 0, 1, TestUtils.map(), TestUtils.map("level", 3))
        countly.halt()
    }

    /** Halt drops the instance's user profile module. */
    @Test
    fun halt_dropsTheUserProfileModule() = runCountlyTest {
        val countly = Countly().init(TestUtils.createBaseConfig(testScheduler))

        countly.halt()

        assertNull(countly.moduleUserProfile)
    }

    /** The user profile is reached only through an initialised instance. */
    @Test
    fun userProfile_beforeInit_throws() {
        val log = LogRecorder()
        val countly = Countly()
        countly.L.SetListener(log)

        assertFailsWith<IllegalStateException> { countly.userProfile() }
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "Countly.sharedInstance().init must be called before accessing user profile"))
    }

    internal companion object {
        /** A JSON object of the alternating names and values in [pairs]. */
        fun json(vararg pairs: Any?): JSONObject {
            val result = JSONObject()
            for (index in pairs.indices step 2) {
                result.put(pairs[index] as String, pairs[index + 1])
            }
            return result
        }

        /** [length] random letters. */
        fun randomString(length: Int): String = (1..length).map { ('a'..'z').random() }.joinToString("")

        /**
         * Checks that the request at [idx] of [countly]'s [size] queued requests carries the user details of
         * [deviceId], with exactly the [predefined] properties and the [custom] properties. Values are compared as
         * they come out of the request; JSON objects and arrays by their text.
         */
        fun validateUserProfileRequest(
            countly: Countly,
            idx: Int,
            size: Int,
            predefined: Map<String, Any?>,
            custom: Map<String, Any?>,
            deviceId: String = TestUtils.commonDeviceId,
        ) {
            val rq = TestUtils.getCurrentRQ(countly)
            assertEquals(size, rq.size, "the request queue: $rq")
            TestUtils.validateRequiredParams(rq[idx], deviceId)
            val userDetails = JSONObject(rq[idx].getValue("user_details"))
            assertEquals(predefined.size + 1, userDetails.length(), "the user details: $userDetails")
            val customData = userDetails.getJSONObject("custom")
            assertEquals(custom.size, customData.length(), "the custom properties: $customData")
            userDetails.remove("custom")
            for ((key, value) in predefined) {
                assertEquals(value, userDetails.get(key), "the user detail [$key]")
            }

            for ((key, value) in custom) {
                if (value is JSONObject || value is JSONArray) {
                    assertEquals(value.toString(), customData.get(key).toString(), "the custom property [$key]")
                } else {
                    assertEquals(value, customData.get(key), "the custom property [$key]")
                }
            }
        }
    }
}

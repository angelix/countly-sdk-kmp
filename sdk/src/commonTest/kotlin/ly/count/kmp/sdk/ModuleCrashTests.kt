// Tests for recording crashes: handled and unhandled exceptions the app records, the breadcrumbs and the crash
// segmentation they carry, the global crash filter and the limits applied after it, the consent and the settings that
// turn crash recording off, and when an instance puts its handler of uncaught exceptions in place. Ported from the
// Countly Android SDK's ModuleCrashTests and the crash handler cases of its MultiInstanceTests; the cases that hand an
// exception to the platform's handler are the platform tests'.
//
// Upstream's expectations that followed HashMap order follow insertion order here: of segmentation over its limit, the
// entries added first are dropped, and an entry whose key is cut moves to the end.
package ly.count.kmp.sdk

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.concurrent.Volatile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

class ModuleCrashTests {
    private val arr = intArrayOf(1, 2, 3, 4, 5)

    private fun TestScope.config(): CountlyConfig = TestUtils.createBaseConfig(testScheduler)

    @Test
    fun provideCustomCrashSegment_DuringInit() = runCountlyTest {
        val config = config()
        config.crashes.setCustomCrashSegmentation(
            TestUtils.map("aa", "dd", "aa1", "dda", "1", 1234, "2", 1234.55, "3", true, "4", 45.4f, "41", Any(), "42", arr),
        )
        val countly = Countly().init(config)

        val segm2 = TestUtils.map("aa", "dd", "aa1", "dda", "1", 1234, "2", 1234.55, "3", true, "4", 45.4f, "42", arr)
        assertEquals(segm2, countly.moduleCrash!!.customCrashSegments)
        countly.halt()
    }

    @Test
    fun provideCustomCrashSegment_DuringInitAndCall() = runCountlyTest {
        val config = config()
        config.crashes.setCustomCrashSegmentation(TestUtils.map("aa", "dd", "aa1", "dda", "1", 1234))
        val countly = Countly().init(config)

        //validating values set by init
        assertEquals(TestUtils.map("aa", "dd", "aa1", "dda", "1", 1234), countly.moduleCrash!!.customCrashSegments)

        //prepare new segm to be provided during recording
        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception, TestUtils.map("1", 54, "2", 1234.55, "3", true))

        val jobj = crashOf(countly)
        assertTrue(jobj.getString("_error").startsWith(exception.toString()))
        val jCus = jobj.getJSONObject("_custom")
        assertEquals(5, jCus.length())
        assertEquals("dd", jCus.get("aa"))
        assertEquals("dda", jCus.get("aa1"))
        assertEquals(54, jCus.get("1"))
        assertEquals(1234.55, jCus.get("2"))
        assertEquals(true, jCus.get("3"))
        countly.halt()
    }

    /** The maps of the config and of a call are the app's: the limits and the removed values change only copies. */
    @Test
    fun crashSegmentation_theAppsMapsAreLeftUnchanged() = runCountlyTest {
        val config = config()
        config.sdkInternalLimits.setMaxKeyLength(2).setMaxSegmentationValues(1)
        val configSegmentation = LinkedHashMap<String, Any?>(TestUtils.map("aaa", "1", "bbb", Any(), "ccc", "3"))
        val configCopy = LinkedHashMap(configSegmentation)
        config.crashes.setCustomCrashSegmentation(configSegmentation)
        val countly = Countly().init(config)
        val callSegmentation = LinkedHashMap<String, Any?>(TestUtils.map("ddd", "4", "eee", Any()))
        val callCopy = LinkedHashMap(callSegmentation)

        countly.crashes().recordHandledException(Exception("Some message"), callSegmentation)

        assertEquals(configCopy, configSegmentation)
        assertEquals(callCopy, callSegmentation)
        assertEquals(TestUtils.map("dd", "4"), customOf(crashOf(countly)))
        countly.halt()
    }

    @Test
    fun addCrashBreadcrumb() = runCountlyTest {
        val countly = Countly().init(config())
        countly.crashes().addCrashBreadcrumb("Breadcrumb_1")
        countly.crashes().addCrashBreadcrumb("Breadcrumb_2")
        countly.crashes().addCrashBreadcrumb("Breadcrumb_3")
        val throwable = Throwable("Some message")
        countly.crashes().recordUnhandledException(throwable)

        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        validateCrash(countly, extractStackTrace(throwable), "Breadcrumb_1\nBreadcrumb_2\nBreadcrumb_3\n", true, emptyMap(), 0, emptyMap(), emptyList())
        countly.halt()
    }

    /** Null and empty breadcrumbs are left out, each with a w700. */
    @Test
    fun addCrashBreadcrumbNullEmpty() = runCountlyTest {
        val countly = Countly().init(config())
        countly.crashes().addCrashBreadcrumb("Breadcrumb_4")
        countly.crashes().addCrashBreadcrumb(null)
        countly.crashes().addCrashBreadcrumb("Breadcrumb_5")
        countly.crashes().addCrashBreadcrumb("")
        countly.crashes().addCrashBreadcrumb("Breadcrumb_6")
        val throwable = Throwable("Some message")
        countly.crashes().recordUnhandledException(throwable)

        assertEquals(1, TestUtils.getCurrentRQ(countly).size)
        validateCrash(countly, extractStackTrace(throwable), "Breadcrumb_4\nBreadcrumb_5\nBreadcrumb_6\n", true, emptyMap(), 0, emptyMap(), emptyList())
        assertEquals(2, TestUtils.logCode(countly, "w700"))
        countly.halt()
    }

    @Test
    fun recordHandledExceptionException() = runCountlyTest {
        val countly = Countly().init(config())
        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception)

        validateCrash(countly, extractStackTrace(exception), "", false, emptyMap(), 0, emptyMap(), emptyList())
        countly.halt()
    }

    @Test
    fun recordHandledExceptionThrowable() = runCountlyTest {
        val countly = Countly().init(config())
        val throwable = Throwable("Some message")
        countly.crashes().recordHandledException(throwable)

        validateCrash(countly, extractStackTrace(throwable), "", false, emptyMap(), 0, emptyMap(), emptyList())
        countly.halt()
    }

    @Test
    fun recordUnhandledExceptionException() = runCountlyTest {
        val countly = Countly().init(config())
        val exception = Exception("Some message")
        countly.crashes().recordUnhandledException(exception)

        validateCrash(countly, extractStackTrace(exception), "", true, emptyMap(), 0, emptyMap(), emptyList())
        countly.halt()
    }

    @Test
    fun recordUnhandledExceptionThrowable() = runCountlyTest {
        val countly = Countly().init(config())
        val throwable = Throwable("Some message")
        countly.crashes().recordUnhandledException(throwable)

        validateCrash(countly, extractStackTrace(throwable), "", true, emptyMap(), 0, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * A fatal crash is written to storage at once, as the process may end right after it; a handled one is written with
     * the storage's next write.
     */
    @Test
    fun fatalCrash_isWrittenToStorageAtOnce() = runCountlyTest {
        val storage = InMemoryKeyValueStorage()
        val config = config()
        config.storageOverride = storage
        val countly = Countly().init(config)

        countly.crashes().recordHandledException(Exception("Handled message"))
        assertEquals(0, CountlyStore(storage.persisted(), ModuleLog()).getRequests().size)

        countly.crashes().recordUnhandledException(Exception("Fatal message"))
        assertEquals(2, CountlyStore(storage.persisted(), ModuleLog()).getRequests().size)
        countly.halt()
    }

    /** Recording a null exception records nothing. */
    @Test
    fun recordException_null_recordsNothing() = runCountlyTest {
        val countly = Countly().init(config())
        countly.crashes().recordHandledException(null)
        countly.crashes().recordUnhandledException(null, TestUtils.map("a", 1))

        assertEquals(emptyList(), TestUtils.getCurrentRQ(countly))
        countly.halt()
    }

    /** The stack trace a crash report carries is cut at 20,000 characters. */
    @Test
    fun recordException_stackTraceIsCutAt20000Characters() = runCountlyTest {
        val config = config()
        config.sdkInternalLimits.setMaxStackTraceLineLength(100_000)
        val countly = Countly().init(config)
        val exception = Exception("x".repeat(30_000))
        countly.crashes().recordHandledException(exception)

        val error = crashOf(countly).getString("_error")
        assertEquals(20_000, error.length)
        assertEquals(exception.stackTraceToString().take(20_000), error)
        countly.halt()
    }

    /**
     * Validate that custom crash segmentation is truncated to the maximum allowed length
     * Because length is 2 all global crash segmentation values are dropped and only the last 2
     * of the custom segmentation values are kept
     */
    @Test
    fun internalLimits_recordException_maxSegmentationValues() = runCountlyTest {
        val config = config()
        config.sdkInternalLimits.setMaxSegmentationValues(2)
        config.crashes.setCustomCrashSegmentation(TestUtils.map("a", "1", "b", "2", "c", "3"))
        val countly = Countly().init(config)

        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception, TestUtils.map("d", "4", "e", "5", "f", "6"))

        validateCrash(countly, extractStackTrace(exception), "", false, TestUtils.map("e", "5", "f", "6"), 0, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * "recordHandledException" with global crash filter
     * Global crash filter is set to filter out crashes that contain "Secret" in the stack trace
     * and to set "fatal" to true for all crashes
     * and to add "secret" key to the crash metrics
     * and to remove "_ram_total" key from the crash metrics
     * and to remove "secret" key from the crash segmentation
     * and to remove crashes that contain "sphinx_no_1" in the crash segmentation
     * Validate that first call to the "recordHandledException" is filtered out by the global crash filter because contains "Secret" in the stack trace
     * Validate that second call to the "recordHandledException" is filtered out by the global crash filter because contains "sphinx_no_1" in the crash segmentation
     * Validate that third call to the "recordHandledException" is not filtered out by the global crash filter
     * Validate third call creates a request in the queue and validate all crash data, fatal is set to true
     * Validate that crash segmentation contains all custom segmentation except "secret"
     * Validate that crash metrics contains all custom metrics except "_ram_total" plus "secret"
     * Validate that crash logs contains all breadcrumbs
     */
    @Test
    fun recordHandledException_globalCrashFilter() = runCountlyTest {
        val config = config()
        config.crashes.setCustomCrashSegmentation(customSegmentationOfEveryType())
        config.crashes.setGlobalCrashFilterCallback { crash ->
            if (crash.getStackTrace().contains("Secret")) {
                return@setGlobalCrashFilterCallback true
            }
            crash.getCrashSegmentation().remove("secret")
            crash.setFatal(true)
            crash.getCrashMetrics()["secret"] = "Minato"
            crash.getCrashMetrics().remove("_ram_total")
            crash.getCrashSegmentation().containsKey("sphinx_no_1")
        }
        val countly = Countly().init(config)

        countly.crashes().recordHandledException(Exception("Secret message"))
        assertEquals(0, TestUtils.getCurrentRQ(countly).size)

        countly.crashes().recordHandledException(Exception("Some message"), TestUtils.map("sphinx_no_1", "secret"))
        assertEquals(0, TestUtils.getCurrentRQ(countly).size)

        countly.crashes().addCrashBreadcrumb("Breadcrumb_1")
        countly.crashes().addCrashBreadcrumb("Breadcrumb_2")
        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception, TestUtils.map("sphinx_no", 324))

        validateCrash(
            countly,
            extractStackTrace(exception),
            "Breadcrumb_1\nBreadcrumb_2\n",
            true,
            TestUtils.map(
                "int", Int.MAX_VALUE,
                "double", Double.MAX_VALUE,
                "bool", true,
                "float", 1.1,
                "long", Long.MAX_VALUE,
                "array", JSONArray(array = arr),
                "sphinx_no", 324,
            ),
            11,
            TestUtils.map("secret", "Minato"),
            listOf("_ram_total"),
        )
        countly.halt()
    }

    /**
     * Validate that after clipping segmentation values, it will be same as the original segmentation values
     * but the flag is set to true because the developer added segmentation values to the crash data
     */
    @Test
    fun internalLimits_recordException_globalCrashFilter_maxSegmentationValues() = runCountlyTest {
        val arr2 = intArrayOf(1, 2)
        val config = config()
        config.sdkInternalLimits.setMaxSegmentationValues(2)
        config.crashes.setCustomCrashSegmentation(
            TestUtils.map("secret", "Minato", "int", Int.MAX_VALUE, "double", Double.MAX_VALUE, "bool", true, "long", Long.MAX_VALUE, "float", 1.1, "object", Any(), "array", arr2),
        )
        config.crashes.setGlobalCrashFilterCallback { crash ->
            assertEquals(TestUtils.map("array", arr2, "sphinx_no", 324), crash.getCrashSegmentation())
            crash.getCrashSegmentation()["secret"] = "Minato"
            false
        }
        val countly = Countly().init(config)

        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception, TestUtils.map("sphinx_no", 324))

        validateCrash(countly, extractStackTrace(exception), "", false, TestUtils.map("sphinx_no", 324, "secret", "Minato"), 8, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * Validate that after clipping unsupported values from crash metrics, it will be same as the original segmentation values
     * but the flag is set to true because the developer added values to the crash metrics
     * Before filtering validate that crash metrics are same as the original crash metrics
     */
    @Test
    fun recordException_globalCrashFilter_unsupportedDataType_crashMetrics() = runCountlyTest {
        val config = config()
        config.sdkInternalLimits.setMaxSegmentationValues(2)
        config.crashes.setGlobalCrashFilterCallback { crash ->
            validateCrashMetrics(JSONObject(crash.getCrashMetrics()), emptyMap(), emptyList())
            assertEquals(20, crash.getCrashMetrics().size)
            crash.getCrashMetrics()["5"] = Any()
            crash.getCrashMetrics()["6"] = arrayOf(intArrayOf(1, 2), intArrayOf(3, 4))
            false
        }
        val countly = Countly().init(config)

        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception)

        validateCrash(countly, extractStackTrace(exception), "", false, emptyMap(), 2, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * "recordHandledException" with global crash filter
     * Validate that call to the "recordHandledException" is not filtered out by the global crash filter
     * Validate call creates a request in the queue and validate all crash data
     * Validate that crash segmentation contains all custom segmentation
     * Validate that crash logs contains all breadcrumbs
     */
    @Test
    fun recordHandledException_basic() = runCountlyTest {
        val config = config()
        config.crashes.setCustomCrashSegmentation(customSegmentationOfEveryType())
        config.crashes.setGlobalCrashFilterCallback { false }
        val countly = Countly().init(config)

        val exception = Exception("Some message")
        countly.crashes().addCrashBreadcrumb("Breadcrumb_1")
        countly.crashes().addCrashBreadcrumb("Breadcrumb_2")
        countly.crashes().recordHandledException(exception, TestUtils.map("sphinx_no", 324))

        validateCrash(
            countly,
            extractStackTrace(exception),
            "Breadcrumb_1\nBreadcrumb_2\n",
            false,
            TestUtils.map(
                "int", Int.MAX_VALUE,
                "secret", "Minato",
                "double", Double.MAX_VALUE,
                "bool", true,
                "long", Long.MAX_VALUE,
                "float", 1.1,
                "array", JSONArray(array = arr),
                "sphinx_no", 324,
            ),
            0,
            emptyMap(),
            emptyList(),
        )
        countly.halt()
    }

    /**
     * "recordHandledException" with global crash filter setting all fields empty
     * Validate that after filtering out the crash, all fields are empty
     * and saved as empty in the request
     */
    @Test
    fun recordHandledException_globalCrashFilter_allFieldsEmpty() = runCountlyTest {
        val config = config()
        config.crashes.setGlobalCrashFilterCallback { crash ->
            crash.setStackTrace("")
            crash.setCrashSegmentation(LinkedHashMap())
            crash.setCrashMetrics(LinkedHashMap())
            crash.setBreadcrumbs(ArrayList())
            crash.setFatal(!crash.getFatal())
            false
        }
        val countly = Countly().init(config)

        countly.crashes().addCrashBreadcrumb("Breadcrumb_1")
        countly.crashes().addCrashBreadcrumb("Breadcrumb_2")
        countly.crashes().recordHandledException(Exception("Some message"), TestUtils.map("sphinx_no", 324))

        validateCrash(
            countly,
            "",
            "",
            true,
            emptyMap(),
            31,
            emptyMap(),
            listOf(
                "_device", "_os", "_os_version", "_resolution", "_app_version", "_manufacturer", "_cpu", "_opengl", "_root", "_has_hinge",
                "_ram_total", "_disk_total", "_ram_current", "_disk_current", "_run", "_background", "_muted", "_orientation", "_online", "_bat",
            ),
        )
        countly.halt()
    }

    /**
     * Global crash filter filters out the unhandled crash
     * "recordUnhandledException" calls will be ignored
     * Validate that "recordUnhandledException" calls are ignored
     * and "recordHandledException" calls created requests in the RQ
     */
    @Test
    fun recordException_globalCrashFilter_dropFatal() = runCountlyTest {
        val config = config()
        config.crashes.setGlobalCrashFilterCallback(CrashData::getFatal)
        val countly = Countly().init(config)

        countly.crashes().recordUnhandledException(Exception("Some message"))
        assertEquals(0, TestUtils.getCurrentRQ(countly).size)

        val exception = Exception("Some message 2")
        countly.crashes().recordHandledException(exception)
        validateCrash(countly, extractStackTrace(exception), "", false, emptyMap(), 0, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * Global crash filter adds unsupported data types to the crash metrics
     * Unsupported data types are eliminated from the crash metrics while filtering out the crash
     * Validate that unsupported data types are eliminated from the crash metrics
     * And because one of the base metrics is overridden with unsupported data type, it is eliminated from the crash metrics
     */
    @Test
    fun recordException_globalCrashFilter_eliminateUnsupportedTypesFromCrashMetrics() = runCountlyTest {
        val config = config()
        config.crashes.setGlobalCrashFilterCallback { crash ->
            crash.getCrashMetrics()["5"] = Any()
            crash.getCrashMetrics()["6"] = arr
            crash.getCrashMetrics()["7"] = "7"
            crash.getCrashMetrics()["8"] = 8
            crash.getCrashMetrics()["9"] = 9.9
            crash.getCrashMetrics()["10"] = true
            crash.getCrashMetrics()["11"] = 11.1f
            crash.getCrashMetrics()["_device"] = Any()
            false
        }
        val countly = Countly().init(config)

        val exception = Exception("Some message")
        countly.crashes().recordUnhandledException(exception)

        //the float is read back as the double it prints as
        validateCrash(
            countly,
            extractStackTrace(exception),
            "",
            true,
            emptyMap(),
            2,
            TestUtils.map("6", JSONArray(array = arr), "7", "7", "8", 8, "9", 9.9, "10", true, "11", 11.1),
            listOf("_device"),
        )
        countly.halt()
    }

    /**
     * Global crash filter adds unsupported data types to the crash metrics
     * Unsupported data types are eliminated from the crash metrics while filtering out the crash
     * Validate that unsupported data types are eliminated from the crash metrics
     * And adding unsupported data types to the crash metrics affects changed bits flag
     */
    @Test
    fun recordException_globalCrashFilter_unsupportedTypesMetrics_noChange() = runCountlyTest {
        val config = config()
        config.crashes.setGlobalCrashFilterCallback { crash ->
            crash.getCrashMetrics()["5"] = Any()
            crash.getCrashMetrics()["6"] = arrayOf(intArrayOf(1, 2), intArrayOf(3, 4))
            false
        }
        val countly = Countly().init(config)

        val exception = Exception("Some message")
        countly.crashes().recordUnhandledException(exception)

        validateCrash(countly, extractStackTrace(exception), "", true, emptyMap(), 2, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * Validate that custom crash segmentation is truncated to the maximum allowed length
     * Because length is 2 only last 2 of the global crash segmentation values are kept
     */
    @Test
    fun internalLimits_recordException_maxSegmentationValues_global() = runCountlyTest {
        val config = config()
        config.sdkInternalLimits.setMaxSegmentationValues(2)
        config.crashes.setCustomCrashSegmentation(TestUtils.map("a", "1", "b", "2", "c", "3"))
        val countly = Countly().init(config)

        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception)

        validateCrash(countly, extractStackTrace(exception), "", false, TestUtils.map("b", "2", "c", "3"), 0, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * "recordHandledException" with global crash filter setting all fields null
     * Setting null does not have effects on the crash data,
     * Crash data has null protection
     * Validate that after filtering out the crash, no field changed except fatal,
     * because we are negating it
     */
    @Test
    fun recordHandledException_globalCrashFilter_allFieldsNull() = runCountlyTest {
        val config = config()
        config.crashes.setGlobalCrashFilterCallback { crash ->
            crash.setStackTrace(null)
            crash.setCrashSegmentation(null)
            crash.setCrashMetrics(null)
            crash.setBreadcrumbs(null)
            crash.setFatal(!crash.getFatal())
            false
        }
        val countly = Countly().init(config)

        countly.crashes().addCrashBreadcrumb("Breadcrumb_1")
        countly.crashes().addCrashBreadcrumb("Breadcrumb_2")
        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception, TestUtils.map("sphinx_no", 324))

        validateCrash(countly, extractStackTrace(exception), "Breadcrumb_1\nBreadcrumb_2\n", true, TestUtils.map("sphinx_no", 324), 1, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * validate that adding breadcrumbs that exceeds max breadcrumb count greater than one should clip,
     * oldest breadcrumbs and keep the latest ones that is limited by the max breadcrumb count
     */
    @Test
    fun recordException_globalCrashFilter_exceedMaxBreadcrumb() = runCountlyTest {
        val config = config()
        config.sdkInternalLimits.setMaxBreadcrumbCount(2)
        config.crashes.setGlobalCrashFilterCallback { crash ->
            crash.getBreadcrumbs().add("5")
            crash.getBreadcrumbs().add("6")
            crash.getBreadcrumbs().add("7")
            false
        }
        val countly = Countly().init(config)

        countly.crashes().addCrashBreadcrumb("1")
        countly.crashes().addCrashBreadcrumb("2")
        countly.crashes().addCrashBreadcrumb("3")
        val exception = Exception("secret")
        countly.crashes().recordUnhandledException(exception)

        validateCrash(countly, extractStackTrace(exception), "6\n7\n", true, emptyMap(), 4, emptyMap(), emptyList())
        countly.halt()
    }

    /** The breadcrumbs a crash filter changes, and the limits applied to them, are those of that crash only. */
    @Test
    fun recordException_globalCrashFilter_changesOnlyThatCrashsBreadcrumbs() = runCountlyTest {
        val config = config()
        config.crashes.setGlobalCrashFilterCallback { crash ->
            crash.getBreadcrumbs().add("added by the filter")
            false
        }
        val countly = Countly().init(config)
        countly.crashes().addCrashBreadcrumb("a")
        countly.crashes().addCrashBreadcrumb("b")

        countly.crashes().recordHandledException(Exception("first"))
        countly.crashes().recordHandledException(Exception("second"))

        val rq = TestUtils.getCurrentRQ(countly)
        assertEquals(2, rq.size)
        assertEquals("a\nb\nadded by the filter\n", JSONObject(rq[0].getValue("crash")).getString("_logs"))
        assertEquals("a\nb\nadded by the filter\n", JSONObject(rq[1].getValue("crash")).getString("_logs"))
        countly.halt()
    }

    /**
     * validate that adding invalid custom segmentation data while filtering out the crash
     * must be eliminated from the crash data
     */
    @Test
    fun recordException_globalCrashFilter_invalidCustomSegmentations() = runCountlyTest {
        val config = config()
        config.crashes.setGlobalCrashFilterCallback { crash ->
            crash.getCrashSegmentation()["5"] = Any()
            crash.getCrashSegmentation()["6"] = arr
            crash.getCrashSegmentation()["7"] = "7"
            false
        }
        val countly = Countly().init(config)

        val exception = Exception("secret")
        countly.crashes().recordUnhandledException(exception)

        validateCrash(countly, extractStackTrace(exception), "", true, TestUtils.map("7", "7", "6", JSONArray(array = arr)), 8, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * Test that the segmentation given while initializing the SDK is truncated to the limit
     * And that the segmentation given during the crash recording is also truncated to the limit
     * One of the parameters are lost due to truncation because it has same key beginning as another parameter
     */
    @Test
    fun internalLimits_provideCustomCrashSegment_DuringInitAndCall() = runCountlyTest {
        val config = config()
        config.sdkInternalLimits.setMaxKeyLength(10)
        config.crashes.setCustomCrashSegmentation(
            TestUtils.map("anr_log_id_key", "76atda76bsdtahs78dasyd8", "abr_log_id", "87abdb687astdna8s7dynas897ndaysnd", "arf_log_ver", 1_675_987),
        )
        val countly = Countly().init(config)

        //validating values set by init
        assertEquals(
            TestUtils.map("anr_log_id", "76atda76bsdtahs78dasyd8", "abr_log_id", "87abdb687astdna8s7dynas897ndaysnd", "arf_log_ve", 1_675_987),
            countly.moduleCrash!!.customCrashSegments,
        )

        //prepare new segm to be provided during recording
        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception, TestUtils.map("anr_log_id_secret", "SECRET", "battery_percentage", 1234.55, "ftl", true))

        val jobj = crashOf(countly)
        assertTrue(jobj.getString("_error").startsWith(exception.toString()))
        val jCus = jobj.getJSONObject("_custom")
        assertEquals(5, jCus.length())
        assertEquals("SECRET", jCus.get("anr_log_id"))
        assertEquals("87abdb687astdna8s7dynas897ndaysnd", jCus.get("abr_log_id"))
        assertEquals(1_675_987, jCus.get("arf_log_ve"))
        assertEquals(1234.55, jCus.get("battery_pe"))
        assertEquals(true, jCus.get("ftl"))
        countly.halt()
    }

    /**
     * Test that the segmentation given while initializing the SDK is truncated to the limit
     * And that the segmentation given during the crash recording is also truncated to the limit
     * Two of the parameters are lost due to truncation because it has same key beginning as another parameter
     */
    @Test
    fun internalLimits_provideCustomCrashSegment_recordUnhandledException() = runCountlyTest {
        val config = config()
        config.sdkInternalLimits.setMaxKeyLength(5)
        config.crashes.setCustomCrashSegmentation(TestUtils.map("test_out_truncation", "1234", "test_mine", 1234, "below_zero", true))
        val countly = Countly().init(config)

        val exception = Exception("Some message")
        countly.crashes().recordUnhandledException(exception, TestUtils.map("below_one", false, "go_for_it", "go"))

        validateCrash(countly, extractStackTrace(exception), "", true, TestUtils.map("test_", 1234, "below", false, "go_fo", "go"), 0, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * Given max value size truncates the values of the:
     * - Crash segmentation
     * - Custom crash segmentation
     * - Breadcrumbs
     * Validate all values are truncated to the max value size that is 5
     * And validate non-String values are not clipped
     * This also includes clipping unsupported data types
     */
    @Test
    fun internalLimits_recordException_maxValueSize() = runCountlyTest {
        val config = config()
        config.sdkInternalLimits.setMaxValueSize(5)
        config.crashes.setCustomCrashSegmentation(
            TestUtils.map("test", "123456", "integer", Int.MAX_VALUE, "arr", arr, "double", Double.MAX_VALUE, "bool", true, "float", 1.1, "object", Any()),
        )
        val countly = Countly().init(config)

        countly.crashes().addCrashBreadcrumb("Surpass")
        countly.crashes().addCrashBreadcrumb("YourLimits")
        countly.crashes().addCrashBreadcrumb("RightNow")
        val exception = Exception("Some message")
        countly.crashes().recordUnhandledException(
            exception,
            TestUtils.map("case", "o the great one", "have", "dinosaur", "int1", Int.MIN_VALUE, "double1", Double.MIN_VALUE, "bool", false),
        )

        validateCrash(
            countly,
            extractStackTrace(exception),
            "Surpa\nYourL\nRight\n",
            true,
            TestUtils.map(
                "arr", JSONArray(array = arr),
                "test", "12345",
                "integer", Int.MAX_VALUE,
                "int1", Int.MIN_VALUE,
                "double", Double.MAX_VALUE,
                "double1", Double.MIN_VALUE,
                "bool", false,
                "float", 1.1,
                "have", "dinos",
                "case", "o the",
            ),
            0,
            emptyMap(),
            emptyList(),
        )
        countly.halt()
    }

    /**
     * Validate all 4 limits are applied after crash filtering:
     * - Max value size 5
     * - Max key length 2
     * - Max segmentation values 5
     * - Max breadcrumb count 2
     * Validate that all values are truncated to their limits
     */
    @Test
    fun internalLimits_globalCrashFilter_sdkInternalLimits() = runCountlyTest {
        val config = config()
        config.sdkInternalLimits.setMaxValueSize(5).setMaxKeyLength(2).setMaxSegmentationValues(5).setMaxBreadcrumbCount(2)
        config.crashes.setGlobalCrashFilterCallback { crash ->
            assertTrue(crash.getCrashSegmentation().isEmpty())
            assertTrue(crash.getBreadcrumbs().isEmpty())
            crash.getCrashSegmentation()["aftermath"] = "Snowrunner"
            crash.getCrashSegmentation()["beforemath"] = "Mudrunner"
            crash.getCrashSegmentation()["premath"] = "Spintires"
            crash.getCrashSegmentation()["postmath"] = "DirtRally"
            crash.getCrashSegmentation()["midmath"] = "WRCRally"
            crash.getCrashSegmentation()["oldmath"] = "AssettoCorsa"
            crash.getCrashSegmentation()["ancientmath"] = "EuroTruckSimulator2"
            crash.getCrashSegmentation()["invalid"] = Any()
            crash.getCrashSegmentation()["invalid2"] = intArrayOf(1, 2)
            crash.getBreadcrumbs().add("VolvoFH750")
            crash.getBreadcrumbs().add("ScaniaR730")
            crash.getBreadcrumbs().add("MercedesActros")
            crash.getBreadcrumbs().add("VVolvoV90")
            false
        }
        val countly = Countly().init(config)

        val exception = Exception("Some message")
        countly.crashes().recordUnhandledException(exception)

        val segm = TestUtils.map("po", "DirtR", "mi", "WRCRa", "ol", "Asset", "an", "EuroT", "in", JSONArray(array = intArrayOf(1, 2)))
        validateCrash(countly, extractStackTrace(exception), "Merce\nVVolv\n", true, segm, 12, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * Custom crash segmentation and segmentation while recording the crash is provided
     * Also breadcrumbs are added before
     * Validate all 4 limits are applied after crash filtering:
     * - Max value size 5
     * - Max key length 2
     * - Max segmentation values 5
     * - Max breadcrumb count 2
     * Validate that all values are truncated to their limits
     */
    @Test
    fun internalLimits_globalCrashFilter_sdkInternalLimits_withPreValues() = runCountlyTest {
        val config = config()
        config.sdkInternalLimits.setMaxValueSize(5).setMaxKeyLength(2).setMaxSegmentationValues(5).setMaxBreadcrumbCount(2)
        validateLimitsAppliedBeforeAndAfterTheFilter(config)
    }

    /**
     * Custom crash segmentation and segmentation while recording the crash is provided, with the limits coming from the
     * SDK behavior settings
     * Also breadcrumbs are added before
     * Validate all 4 limits are applied after crash filtering:
     * - Max value size 5
     * - Max key length 2
     * - Max segmentation values 5
     * - Max breadcrumb count 2
     * Validate that all values are truncated to their limits
     */
    @Test
    fun serverConfig_globalCrashFilter_sdkInternalLimits_withPreValues() = runCountlyTest {
        val config = config().setSDKBehaviorSettings(ServerConfigBuilder().valueSizeLimit(5).keyLengthLimit(2).segmentationValuesLimit(5).breadcrumbLimit(2).build())
        validateLimitsAppliedBeforeAndAfterTheFilter(config)
    }

    /**
     * With the limits of [config] at value size 5, key length 2, 5 segmentation values and 2 breadcrumbs, the crash
     * segmentation and breadcrumbs reach the filter within the limits, and what the filter adds is cut to them after it.
     */
    private fun TestScope.validateLimitsAppliedBeforeAndAfterTheFilter(config: CountlyConfig) {
        val arr2 = intArrayOf(1, 2)
        config.crashes.setCustomCrashSegmentation(
            TestUtils.map("arr", arr, "double", Double.MAX_VALUE, "bool", true, "float", 1.1, "object", Any(), "string", "string_to_become"),
        )
        config.crashes.setGlobalCrashFilterCallback { crash ->
            assertEquals(TestUtils.map("bo", false, "fl", 1.1, "st", "boom_", "in", Int.MIN_VALUE, "de", "no"), crash.getCrashSegmentation())
            assertEquals("Volvo\nScani\n", crash.getBreadcrumbsAsString())
            crash.getCrashSegmentation()["beforemath"] = "Mudrunner"
            crash.getCrashSegmentation()["arr"] = arr2
            crash.getCrashSegmentation()["obj"] = Any()
            crash.getCrashSegmentation()["double"] = Double.MIN_VALUE
            crash.getBreadcrumbs().add("MercedesActros")
            false
        }
        val countly = Countly().init(config)

        countly.crashes().addCrashBreadcrumb("VolvoFH750")
        countly.crashes().addCrashBreadcrumb("ScaniaR730")
        val exception = Exception("Some message")
        countly.crashes().recordUnhandledException(exception, TestUtils.map("boolean", false, "star", "boom_boom", "integer", Int.MIN_VALUE, "desire", "no"))

        val segm = TestUtils.map("in", Int.MIN_VALUE, "de", "no", "be", "Mudru", "ar", JSONArray(array = arr2), "do", Double.MIN_VALUE)
        validateCrash(countly, extractStackTrace(exception), "Scani\nMerce\n", true, segm, 12, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * Validate that the stack trace is truncated to the maximum allowed length of 2
     * Adding all thread information is disabled
     */
    @Test
    fun internalLimits_recordException_stackTraceLimits_lineLength() = runCountlyTest {
        val config = config()
        config.sdkInternalLimits.setMaxStackTraceLineLength(2)
        val countly = Countly().init(config)

        val exception = Exception("Some message")
        countly.crashes().recordUnhandledException(exception)

        validateCrash(countly, extractStackTrace(exception, 2), "", true, emptyMap(), 0, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * Validate that the stack trace is truncated to the maximum allowed length of 10
     * After the crash filter is applied, the stack trace is modified
     * The added traces to the beginning, middle and to the end of the stack trace
     * must be truncated to the maximum allowed length
     */
    @Test
    fun internalLimits_recordException_stackTraceLimits_lineLength_afterCrashFilter() = runCountlyTest {
        val exception = Exception("Some message")
        val config = config()
        config.sdkInternalLimits.setMaxStackTraceLineLength(10)
        config.crashes.setGlobalCrashFilterCallback { crash ->
            assertEquals(extractStackTrace(exception, 10), crash.getStackTrace())
            val customStackTrace = StringBuilder()
            customStackTrace.append("123456789101112\n")
            val stackTraceLines = crash.getStackTrace().split("\n")
            for (i in stackTraceLines.indices) {
                if (i == stackTraceLines.size / 2) {
                    customStackTrace.append("\nabcdefghijklmnoprs")
                }
                if (i != 0) {
                    customStackTrace.append("\n")
                }
                customStackTrace.append(stackTraceLines[i])
            }
            customStackTrace.append("\nHaburayaHasuraya")
            crash.setStackTrace(customStackTrace.toString())
            false
        }
        val countly = Countly().init(config)

        countly.crashes().recordUnhandledException(exception)

        val expectedStackTrace = StringBuilder()
        expectedStackTrace.append("1234567891\n")
        val stackTraceLines = extractStackTrace(exception, 10).split("\n")
        for (i in stackTraceLines.indices) {
            if (i == stackTraceLines.size / 2) {
                expectedStackTrace.append("\nabcdefghij")
            }
            if (i != 0) {
                expectedStackTrace.append('\n')
            }
            expectedStackTrace.append(stackTraceLines[i])
        }
        expectedStackTrace.append("\nHaburayaHa")
        validateCrash(countly, expectedStackTrace.toString(), "", true, emptyMap(), 16, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * Validate that the stack trace is truncated to the maximum allowed length of 2 with server config
     * Adding all thread information is disabled
     */
    @Test
    fun serverConfig_recordException_stackTraceLimits_lineLength() = runCountlyTest {
        val countly = Countly().init(config().setSDKBehaviorSettings(ServerConfigBuilder().traceLengthLimit(2).build()))

        val exception = Exception("Some message")
        countly.crashes().recordUnhandledException(exception)

        validateCrash(countly, extractStackTrace(exception, 2), "", true, emptyMap(), 0, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * "recordHandledException" with Array segmentations
     * Validate that all primitive types arrays are successfully recorded,
     * and so are arrays of objects whose values are only primitive types
     */
    @Test
    fun recordHandledException_validateSupportedArrays() = runCountlyTest {
        val arr = intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val arrB = booleanArrayOf(true, false, true, false, true, false, true, false, true, false)
        val arrS = arrayOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10")
        val arrL = longArrayOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrD = doubleArrayOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrLO = arrayOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrDO = arrayOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrBO = arrayOf(true, false)
        val arrIO = arrayOf(Int.MAX_VALUE, Int.MIN_VALUE)
        val arrObj = arrayOf<Any>("1", 1, 1.1, true, 1.1f, Long.MAX_VALUE)
        val arrObjStr = arrayOf<Any>("1", "1", "1.1d", "true", "1.1f", "Long.MAX_VALUE")

        val countly = Countly().init(config())

        val segmentation = TestUtils.map(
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
        )

        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception, segmentation)

        val expectedSegmentation = TestUtils.map(
            "arr", JSONArray(array = arr),
            "arrB", JSONArray(array = arrB),
            "arrS", JSONArray(array = arrS),
            "arrL", JSONArray(array = arrL),
            "arrD", JSONArray(array = arrD),
            "arrLO", JSONArray(array = arrLO),
            "arrDO", JSONArray(array = arrDO),
            "arrBO", JSONArray(array = arrBO),
            "arrIO", JSONArray(array = arrIO),
            //the float is read back as the double it prints as
            "arrObj", JSONArray(listOf("1", 1, 1.1, true, 1.1, Long.MAX_VALUE)),
            "arrObjStr", JSONArray(array = arrObjStr),
        )

        validateCrash(countly, extractStackTrace(exception), "", false, expectedSegmentation, 0, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * "recordHandledException" with List segmentations
     * Validate that all primitive types Lists are successfully recorded
     * And that a List of Objects whose values are only primitive types is recorded too
     */
    @Test
    fun recordHandledException_validateSupportedLists() = runCountlyTest {
        val arr = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        val arrB = listOf(true, false, true, false, true, false, true, false, true, false)
        val arrS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10")
        val arrLO = listOf(Long.MAX_VALUE, Long.MIN_VALUE)
        val arrDO = listOf(Double.MAX_VALUE, Double.MIN_VALUE)
        val arrBO = listOf(true, false)
        val arrIO = listOf(Int.MAX_VALUE, Int.MIN_VALUE)
        val arrObj = listOf<Any>("1", 1, 1.1, true, Long.MAX_VALUE)
        val arrObjStr = listOf<Any>("1", "1", "1.1d", "true", "Long.MAX_VALUE")

        val countly = Countly().init(config())

        // Create segmentation using maps with lists
        val segmentation = TestUtils.map(
            "arr", arr,
            "arrB", arrB,
            "arrS", arrS,
            "arrLO", arrLO,
            "arrDO", arrDO,
            "arrBO", arrBO,
            "arrIO", arrIO,
            "arrObj", arrObj,
            "arrObjStr", arrObjStr,
        )

        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception, segmentation)

        // Prepare expected segmentation with JSONArrays
        val expectedSegmentation = TestUtils.map(
            "arr", JSONArray(arr),
            "arrB", JSONArray(arrB),
            "arrS", JSONArray(arrS),
            "arrLO", JSONArray(arrLO),
            "arrDO", JSONArray(arrDO),
            "arrBO", JSONArray(arrBO),
            "arrIO", JSONArray(arrIO),
            "arrObj", JSONArray(arrObj),
            "arrObjStr", JSONArray(arrObjStr),
        )

        validateCrash(countly, extractStackTrace(exception), "", false, expectedSegmentation, 0, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * "recordHandledException" with JSONArray segmentations
     * Validate that all primitive types JSONArrays are successfully recorded
     * And validate that a JSONArray of objects whose values are only primitive types is recorded too
     */
    @Test
    fun recordHandledException_validateSupportedJSONArrays() = runCountlyTest {
        val arr = JSONArray(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10))
        val arrB = JSONArray(listOf(true, false, true, false, true, false, true, false, true, false))
        val arrS = JSONArray(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "10"))
        val arrL = JSONArray(listOf(Long.MAX_VALUE, Long.MIN_VALUE))
        val arrD = JSONArray(listOf(Double.MAX_VALUE, Double.MIN_VALUE))
        val arrBO = JSONArray(listOf(true, false))
        val arrIO = JSONArray(listOf(Int.MAX_VALUE, Int.MIN_VALUE))
        val arrObj = JSONArray(listOf<Any>("1", 1, 1.1, true, Long.MAX_VALUE))

        val countly = Countly().init(config())

        val segmentation = TestUtils.map(
            "arr", arr,
            "arrB", arrB,
            "arrS", arrS,
            "arrL", arrL,
            "arrD", arrD,
            "arrBO", arrBO,
            "arrIO", arrIO,
            "arrObj", arrObj,
        )

        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception, segmentation)

        validateCrash(countly, extractStackTrace(exception), "", false, segmentation, 0, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * "recordHandledException" with invalid data types
     * Validate that unsupported data types are not recorded
     */
    @Test
    fun recordHandledException_unsupportedDataTypesSegmentation() = runCountlyTest {
        val countly = Countly().init(config())

        val segmentation = TestUtils.map(
            "a", emptyMap<String, Any>(),
            "b", JSONObject(),
            "c", Any(),
            "d", emptySet<Any>(),
            "e", TestMetricProvider(),
        )

        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception, segmentation)

        validateCrash(countly, extractStackTrace(exception), "", false, emptyMap(), 0, emptyMap(), emptyList())
        countly.halt()
    }

    /**
     * Without the crashes consent nothing of the crash feature is kept: not the config's crash segmentation, not a
     * breadcrumb, not a crash, and the crash filter sees none. Once the consent is given, crashes are recorded.
     */
    @Test
    fun withoutCrashesConsent_nothingIsKept() = runCountlyTest {
        val filtered = mutableListOf<String>()
        val config = config().setRequiresConsent(true)
        config.crashes.setCustomCrashSegmentation(TestUtils.map("a", "1"))
        config.crashes.setGlobalCrashFilterCallback { crash ->
            filtered.add(crash.getStackTrace())
            false
        }
        val countly = Countly().init(config)
        assertNull(countly.moduleCrash!!.customCrashSegments)

        countly.crashes().addCrashBreadcrumb("crumb")
        countly.crashes().recordHandledException(Exception("handled"))
        countly.crashes().recordUnhandledException(Exception("unhandled"))
        assertEquals(emptyList(), TestUtils.getCurrentRQ(countly, "crash="))
        assertEquals(emptyList(), filtered)

        countly.consent().giveConsent(arrayOf(Countly.CountlyFeatureNames.crashes))
        val exception = Exception("Some message")
        countly.crashes().recordHandledException(exception)

        val crash = JSONObject(TestUtils.getCurrentRQ(countly, "crash=").single().getValue("crash"))
        assertEquals(extractStackTrace(exception), crash.getString("_error"))
        assertFalse(crash.has("_logs"))
        assertFalse(crash.has("_custom"))
        countly.halt()
    }

    /** While the SDK behavior settings turn crash reporting off, the crashes the app records are not kept. */
    @Test
    fun crashReportingOffInTheSettings_recordsNoCrash() = runCountlyTest {
        val countly = Countly().init(config().setSDKBehaviorSettings(ServerConfigBuilder().crashReporting(false).build()))

        countly.crashes().recordHandledException(Exception("handled"))
        countly.crashes().recordUnhandledException(Exception("unhandled"), TestUtils.map("a", 1))

        assertEquals(emptyList(), TestUtils.getCurrentRQ(countly, "crash="))
        countly.halt()
    }

    /** Without automatic crash reporting in the config or the settings, no handler of uncaught exceptions is put in place. */
    @Test
    fun automaticCrashReportingOff_installsNoHandler() = runCountlyTest {
        val countly = Countly().init(config())

        assertFalse(countly.moduleCrash!!.unhandledCrashHandlerInstalled)
        countly.halt()
    }

    /** With automatic crash reporting in the config, init puts a handler in place and halt takes it away. */
    @Test
    fun automaticCrashReporting_installsTheHandlerUntilHalt() = runCountlyTest {
        val config = config()
        config.crashes.enableCrashReporting()
        val countly = Countly().init(config)
        val moduleCrash = countly.moduleCrash!!

        try {
            assertTrue(moduleCrash.unhandledCrashHandlerInstalled)
        } finally {
            countly.halt()
        }

        assertFalse(moduleCrash.unhandledCrashHandlerInstalled)
    }

    /** While the settings turn crash reporting off, even a config that asks for it puts no handler in place. */
    @Test
    fun crashReportingOffInTheSettings_installsNoHandler() = runCountlyTest {
        val config = config().setSDKBehaviorSettings(ServerConfigBuilder().crashReporting(false).build())
        config.crashes.enableCrashReporting()
        val countly = Countly().init(config)

        try {
            assertFalse(countly.moduleCrash!!.unhandledCrashHandlerInstalled)
        } finally {
            countly.halt()
        }
    }

    /**
     * An unhandled crash belongs to the whole process and every instance holding a handler records it. A named instance
     * installs its handler only when its own config enables unhandled crash reporting, even when its server settings
     * switch the reporting on, while the default instance keeps following the server.
     */
    @Test
    fun namedInstance_installsTheCrashHandlerOnlyWhenItsConfigAsks() = runCountlyTest {
        val serverEnablesCrashes = ServerConfigBuilder().defaults().automaticCrashReporting(true).build()
        val notAsked = Countly.instance("crashNotAsked")
        val asked = Countly.instance("crashAsked")
        val def = Countly()

        try {
            notAsked.init(TestUtils.createBaseConfig(testScheduler).setSDKBehaviorSettings(serverEnablesCrashes))
            assertTrue(notAsked.moduleConfiguration!!.getAutomaticCrashReportingEnabled())
            assertFalse(notAsked.moduleCrash!!.unhandledCrashHandlerInstalled, "the server alone must not make a named instance record app crashes")

            val askedConfig = TestUtils.createBaseConfig(testScheduler)
            askedConfig.crashes.enableCrashReporting()
            asked.init(askedConfig)
            assertTrue(asked.moduleCrash!!.unhandledCrashHandlerInstalled)

            def.init(TestUtils.createBaseConfig(testScheduler).setSDKBehaviorSettings(serverEnablesCrashes))
            assertTrue(def.moduleCrash!!.unhandledCrashHandlerInstalled, "the default instance still follows its server")
        } finally {
            //the last handler in place first, so each puts back the one before it
            def.halt()
            Countly.removeInstance("crashAsked")
            Countly.removeInstance("crashNotAsked")
        }
    }

    /**
     * Init resolves the root check, which reads the disk, on the background dispatcher and not on the thread calling
     * init, so a crash recorded later on the main thread finds it resolved
     */
    @Test
    fun init_resolvesTheRootCheckInTheBackground() = runCountlyTest {
        var rootChecks = 0
        val metrics = TestMetricProvider()
        val config = config().setMetricProvider(object : MetricProvider by metrics {
            override fun isRooted(): String? {
                rootChecks++
                return metrics.isRooted()
            }
        })

        val countly = Countly().init(config)
        assertEquals(0, rootChecks)

        runCurrent()
        assertEquals(1, rootChecks)
        countly.halt()
    }

    /** Halt drops the crash module with the instance's other modules */
    @Test
    fun halt_dropsTheCrashModule() = runCountlyTest {
        val countly = Countly().init(config())

        countly.halt()

        assertNull(countly.moduleCrash)
    }

    /** Before init the crashes are not reachable: upstream's warning is logged and the call throws. */
    @Test
    fun crashes_beforeInit_throws() {
        val log = LogRecorder()
        val countly = Countly()
        countly.L.SetListener(log)

        val error = assertFailsWith<IllegalStateException> { countly.crashes() }

        assertEquals("Countly.sharedInstance().init must be called before accessing crashes", error.message)
        assertTrue(log.has(ModuleLog.LogLevel.Warning, "Countly.sharedInstance().init must be called before accessing crashes"))
    }

    /**
     * A recorded exception's stack trace text is built while no instance lock is held: on iOS, symbolicating the trace
     * can wait for a GCD worker thread, and callers blocked on the lock may be holding every one of them.
     */
    @Test
    fun recordException_buildsTheStackTraceWithoutHoldingTheInstanceLock() = runCountlyTest {
        val countly = Countly().init(config())
        val handled = LockProbeException(countly)
        val unhandled = LockProbeException(countly)

        countly.crashes().recordHandledException(handled, mapOf("probe" to "handled"))
        countly.crashes().recordUnhandledException(unhandled)
        handled.probe?.join()
        unhandled.probe?.join()

        assertEquals(true, handled.lockWasFree, "the instance lock was held while the handled exception's trace was built")
        assertEquals(true, unhandled.lockWasFree, "the instance lock was held while the unhandled exception's trace was built")
        val crashes = TestUtils.getCurrentRQ(countly).mapNotNull { it["crash"] }.map(::JSONObject)
        assertEquals(2, crashes.size)
        for (crash in crashes) {
            assertTrue(crash.getString("_error").lines().first().endsWith("LockProbeException: lock probe"), crash.getString("_error").lines().first())
        }
    }

    /**
     * An exception that, the first time its message is read, as building its stack trace text does, has another thread
     * record an event on [countly] and tells in [lockWasFree] whether that finished within five seconds, which it can
     * only while the instance lock is free.
     */
    private class LockProbeException(private val countly: Countly) : Throwable() {
        @Volatile
        var lockWasFree: Boolean? = null

        @Volatile
        private var probeFinished = false

        /** The other thread's event recording, to wait for at the end of the test. */
        var probe: Job? = null

        override val message: String
            get() {
                if (lockWasFree == null) {
                    probe = CoroutineScope(Dispatchers.Default).launch {
                        countly.events().recordEvent("lock_probe")
                        probeFinished = true
                    }
                    val start = TimeSource.Monotonic.markNow()
                    while (!probeFinished && start.elapsedNow() < 5.seconds) {
                        //waits for the other thread
                    }
                    lockWasFree = probeFinished
                }
                return "lock probe"
            }
    }

    /** A crash segmentation with a value of every type, of which the object is not supported. */
    private fun customSegmentationOfEveryType(): Map<String, Any?> =
        TestUtils.map("secret", "Minato", "int", Int.MAX_VALUE, "double", Double.MAX_VALUE, "bool", true, "long", Long.MAX_VALUE, "float", 1.1, "object", Any(), "array", arr)

    internal companion object {
        /** The crash parameter of the only request [countly] has queued. */
        fun crashOf(countly: Countly): JSONObject = JSONObject(TestUtils.getCurrentRQ(countly).single().getValue("crash"))

        /** The crash segmentation of [crash], as a map. */
        fun customOf(crash: JSONObject): Map<String, Any?> {
            val custom = crash.optJSONObject("_custom") ?: return emptyMap()
            return custom.keys().asSequence().associateWith { custom.get(it) }
        }

        /**
         * The stack trace of [throwable] as a crash report carries it: each line cut to [lineLength] characters, and the
         * whole cut at 20,000 characters.
         */
        fun extractStackTrace(throwable: Throwable, lineLength: Int = maxStackTraceLineLengthDefault): String =
            throwable.stackTraceToString().split("\n").dropLastWhile { it.isEmpty() }.joinToString("\n") { it.take(lineLength) }.take(20_000)

        /**
         * Checks the crash request at [idx] of [rqSize] queued requests: the required parameters, and a crash report with
         * exactly the [error] (none when empty), the [breadcrumbs] as its logs (none when empty), whether it is [fatal],
         * the [customSegmentation] (none when empty), the [changedBits] of the fields a crash filter changed, and the test
         * metrics without [baseMetricsExclude] and with [customMetrics].
         */
        fun validateCrash(
            countly: Countly,
            error: String,
            breadcrumbs: String,
            fatal: Boolean,
            customSegmentation: Map<String, Any?>,
            changedBits: Int,
            customMetrics: Map<String, Any?>,
            baseMetricsExclude: List<String>,
            rqSize: Int = 1,
            idx: Int = 0,
        ) {
            val rq = TestUtils.getCurrentRQ(countly)
            assertEquals(rqSize, rq.size, "the request queue: $rq")
            TestUtils.validateRequiredParams(rq[idx])
            val crash = JSONObject(rq[idx].getValue("crash"))

            var paramCount = validateCrashMetrics(crash, customMetrics, baseMetricsExclude)

            if (error.isNotEmpty()) {
                paramCount++
                assertEquals(error, crash.getString("_error"))
            }

            paramCount += 2 //for nonFatal and ob
            assertEquals(!fatal, crash.getBoolean("_nonfatal"))
            assertEquals(changedBits, crash.getInt("_ob"))

            if (customSegmentation.isNotEmpty()) {
                paramCount++
            }
            assertEquals(customSegmentation, customOf(crash))

            if (breadcrumbs.isNotEmpty()) {
                paramCount++
                assertEquals(breadcrumbs, crash.getString("_logs"))
            }

            //what the platform adds for the server to turn the stack trace's addresses into names
            for (field in crashSymbolicationFields("").keys) {
                paramCount++
                assertTrue(crash.has(field), "the field [$field]")
            }

            assertEquals(paramCount, crash.length(), "the crash: $crash")
        }

        /** Checks the metrics of a regular crash: the test metrics without [metricsToExclude], and [customMetrics]. */
        fun validateCrashMetrics(crash: JSONObject, customMetrics: Map<String, Any?>, metricsToExclude: List<String>): Int {
            val expected = linkedMapOf<String, Any?>(
                "_device" to "C",
                "_os" to "A",
                "_os_version" to "B",
                "_resolution" to "E",
                "_app_version" to DeviceInfo.DEFAULT_APP_VERSION,
                "_manufacturer" to "D",
                "_cpu" to "N",
                "_opengl" to "O",
                "_root" to "T",
                "_has_hinge" to "Z",
                "_ram_total" to "48",
                "_disk_total" to "45",
                "_ram_current" to "12",
                "_disk_current" to "23",
                "_run" to "88",
                "_background" to "true",
                "_muted" to "V",
                "_orientation" to "S",
                "_online" to "U",
                "_bat" to "6",
            )

            for ((metric, value) in expected) {
                if (metric in metricsToExclude) {
                    assertFalse(crash.has(metric), "the metric [$metric] is left out")
                } else {
                    assertEquals(value, crash.get(metric), "the metric [$metric]")
                }
            }

            for ((key, value) in customMetrics) {
                assertEquals(value, crash.get(key), "the metric [$key]")
            }

            return expected.size - metricsToExclude.size + customMetrics.size
        }
    }
}

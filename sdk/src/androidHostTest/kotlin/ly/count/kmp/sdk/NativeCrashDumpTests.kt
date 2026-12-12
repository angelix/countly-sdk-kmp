// Tests for the dumps of native crashes on Android: at init the default instance reports each file in the cache
// directory's Countly/CrashDumps folder, where the app's native crash catcher writes them, as a native crash and
// removes it. Ported from the native crash cases of the Countly Android SDK's ModuleCrashTests and MultiInstanceTests.
package ly.count.kmp.sdk

import android.app.Application
import kotlinx.coroutines.test.TestScope
import ly.count.kmp.sdk.internal.json.JSONObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NativeCrashDumpTests {
    private val application: Application get() = RuntimeEnvironment.getApplication()

    /** The folder the native crash catcher writes its dumps to. */
    private val dumpFolder: File get() = File(application.cacheDir, "Countly" + File.separator + "CrashDumps")

    @AfterTest
    fun removeTheDumps() {
        dumpFolder.deleteRecursively()
    }

    private fun TestScope.config(): CountlyConfig = TestUtils.createBaseConfig(testScheduler).setContext(application)

    /** Writes a dump named [name] that holds [content]. */
    private fun writeDump(name: String, content: String): File {
        dumpFolder.mkdirs()
        return File(dumpFolder, name).apply { writeText(content) }
    }

    /** What a crash report carries as the stack trace of a dump that holds [content]. */
    private fun dumpText(content: String): String = Base64.Default.encode(content.encodeToByteArray())

    /** The crash reports in [countly]'s request queue, in order. */
    private fun crashReports(countly: Countly): List<JSONObject> =
        TestUtils.getCurrentRQ(countly).mapNotNull { it["crash"] }.map { JSONObject(it) }

    @Test
    fun dumps_areReportedAsFatalNativeCrashesAndRemoved() = runCountlyTest {
        writeDump("dump1.dmp", "dump1")
        writeDump("dump2.dmp", "dump2")

        val countly = Countly().init(config())

        val reports = crashReports(countly)
        assertEquals(listOf(dumpText("dump1"), dumpText("dump2")), reports.map { it.getString("_error") })
        for (report in reports) {
            assertTrue(report.getBoolean("_native_cpp"))
            assertEquals("false", report.getString("_nonfatal"))
            //the state of the device now is not the state at the crash, so the report leaves it out
            for (key in listOf("_logs", "_ram_current", "_disk_current", "_bat", "_run", "_orientation", "_online", "_muted", "_background")) {
                assertFalse(report.has(key), "a native crash report carries no [$key]")
            }
        }
        assertEquals(emptyList(), dumpFolder.listFiles().orEmpty().toList())
        assertEquals(2, TestUtils.usage(countly, "crashes", "record:a"))
        countly.halt()
    }

    /** A dump is one line of text, which the length a stack trace line is cut to must not cut. */
    @Test
    fun dumpLongerThanAStackTraceLine_isSentWhole() = runCountlyTest {
        val content = "a".repeat(400)
        writeDump("dumpLong.dmp", content)
        val config = config()
        config.crashes.setGlobalCrashFilterCallback { false }

        val countly = Countly().init(config)

        assertEquals(listOf(dumpText(content)), crashReports(countly).map { it.getString("_error") })
        countly.halt()
    }

    /** The 20 000 characters a stack trace is cut to are not for a dump. */
    @Test
    fun dumpLongerThanAStackTrace_isSentWhole() = runCountlyTest {
        val content = "b".repeat(20_000)
        writeDump("dumpLonger.dmp", content)

        val countly = Countly().init(config())

        assertEquals(listOf(dumpText(content)), crashReports(countly).map { it.getString("_error") })
        countly.halt()
    }

    @Test
    fun crashFilterThatTakesEveryCrash_leavesNoDumpToReport() = runCountlyTest {
        writeDump("dump1.dmp", "dump1")
        writeDump("dump2.dmp", "dump2")
        val config = config()
        config.crashes.setGlobalCrashFilterCallback { true }

        val countly = Countly().init(config)

        assertEquals(emptyList(), crashReports(countly))
        assertEquals(emptyList(), dumpFolder.listFiles().orEmpty().toList())
        assertEquals(0, TestUtils.usage(countly, "crashes", "record:a"))
        countly.halt()
    }

    @Test
    fun crashFilterThatTakesOneDump_leavesTheOthersToReport() = runCountlyTest {
        writeDump("dump1.dmp", "dump1")
        writeDump("dump2.dmp", "dump2")
        writeDump("dump3.dmp", "secret")
        val config = config()
        config.crashes.setGlobalCrashFilterCallback { crash -> crash.getStackTrace().contains(dumpText("secret")) }

        val countly = Countly().init(config)

        assertEquals(listOf(dumpText("dump1"), dumpText("dump2")), crashReports(countly).map { it.getString("_error") })
        countly.halt()
    }

    /**
     * Without crashes consent a dump is removed and not kept for later: it holds the process's memory, which is not
     * left on the device waiting for a consent that may never come.
     */
    @Test
    fun withoutCrashesConsent_aDumpIsRemovedAndNotReported() = runCountlyTest {
        val dump = writeDump("dump_no_consent", "dump")

        val countly = Countly().init(config().setRequiresConsent(true))

        assertEquals(emptyList(), crashReports(countly))
        assertFalse(dump.exists())
        countly.halt()
    }

    /**
     * The dumps of a process are in one folder, whichever instance the app uses, so only the default instance reports
     * them: a named one would send them all to its own server under its own app key.
     */
    @Test
    fun namedInstance_leavesTheDumpsToTheDefaultOne() = runCountlyTest {
        val dump = writeDump("dump_a", "dump")

        val named = Countly.instance("instB").init(config())

        assertTrue(dump.exists())
        assertEquals(emptyList(), crashReports(named))

        val default = Countly().init(config())

        assertEquals(listOf(dumpText("dump")), crashReports(default).map { it.getString("_error") })
        assertFalse(dump.exists())
        named.halt()
        default.halt()
    }

    @Test
    fun dumpThatCanNotBeRead_isRemovedAndCounted() = runCountlyTest {
        val unreadable = File(dumpFolder, "unreadable.dmp")
        unreadable.mkdirs()

        val countly = Countly().init(config())

        assertEquals(emptyList(), crashReports(countly))
        assertEquals(1, TestUtils.logCode(countly, "w504"))
        assertFalse(unreadable.exists())
        countly.halt()
    }

    @Test
    fun nativeCrashReport_carriesTheConfigsCrashSegmentation() = runCountlyTest {
        writeDump("dump1.dmp", "dump1")
        val config = config()
        config.crashes.setCustomCrashSegmentation(mapOf("build" to "nightly"))

        val countly = Countly().init(config)

        assertEquals("nightly", crashReports(countly).single().getJSONObject("_custom").getString("build"))
        countly.halt()
    }

    /** With crash reporting turned off by the server's settings nothing of crashes is done at init, the dumps included. */
    @Test
    fun crashReportingTurnedOffByTheServer_leavesTheDumps() = runCountlyTest {
        val dump = writeDump("dump1.dmp", "dump1")

        val countly = Countly().init(config().setSDKBehaviorSettings(ServerConfigBuilder().crashReporting(false).build()))

        assertEquals(emptyList(), crashReports(countly))
        assertTrue(dump.exists())
        countly.halt()
    }
}

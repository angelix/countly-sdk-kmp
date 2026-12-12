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

    /** The crashes are reported in the order they happened, whatever names the catcher gave their dumps. */
    @Test
    fun dumps_areReportedOldestFirst() = runCountlyTest {
        val now = System.currentTimeMillis()
        writeDump("a.dmp", "newest").setLastModified(now - 1_000)
        writeDump("b.dmp", "oldest").setLastModified(now - 3_000)
        writeDump("c.dmp", "between").setLastModified(now - 2_000)

        val countly = Countly().init(config())

        assertEquals(
            listOf(dumpText("oldest"), dumpText("between"), dumpText("newest")),
            crashReports(countly).map { it.getString("_error") },
        )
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

    /**
     * A dump's report is one text that is copied several times on its way into the request queue: a dump too large
     * would take the memory the app needs to start.
     */
    @Test
    fun dumpOverTheSizeLimit_isRemovedAndNotReported() = runCountlyTest {
        writeDump("dumpLarge.dmp", "c".repeat(3 * 1024 * 1024 + 1))
        writeDump("dumpSmall.dmp", "small")

        val countly = Countly().init(config())

        assertEquals(listOf(dumpText("small")), crashReports(countly).map { it.getString("_error") })
        assertEquals(emptyList(), dumpFolder.listFiles().orEmpty().toList())
        countly.halt()
    }

    @Test
    fun dumpOfTheSizeLimit_isReported() = runCountlyTest {
        val content = "c".repeat(3 * 1024 * 1024)
        writeDump("dumpLarge.dmp", content)

        val countly = Countly().init(config())

        assertEquals(listOf(dumpText(content)), crashReports(countly).map { it.getString("_error") })
        countly.halt()
    }

    /**
     * An app that crashes at each start leaves a dump each time and sends nothing. The request queue is read and
     * written whole, so the dumps would fill it until the app has no memory left to start with: a dump joins the queue
     * only while little waits in it. Of the dumps that do not join it, the newest stays on the disk for a later start,
     * so the crash the app ended with last is not lost with the others.
     */
    @Test
    fun ofTheDumpsThatFindMuchWaitingInTheQueue_onlyTheNewestStays() = runCountlyTest {
        val now = System.currentTimeMillis()
        val first = "d".repeat(800 * 1024)
        writeDump("dump1.dmp", first).setLastModified(now - 3_000)
        writeDump("dump3.dmp", "e".repeat(800 * 1024)).setLastModified(now - 2_000)
        val newest = writeDump("dump2.dmp", "newest").apply { setLastModified(now - 1_000) }

        val countly = Countly().init(config())

        assertEquals(listOf(dumpText(first)), crashReports(countly).map { it.getString("_error") })
        assertEquals(listOf(newest), dumpFolder.listFiles().orEmpty().toList())
        countly.halt()
    }

    /** The dump that stayed is reported by the start that finds room for it in the queue. */
    @Test
    fun dumpThatStayed_isReportedOnceTheQueueHasRoom() = runCountlyTest {
        val now = System.currentTimeMillis()
        writeDump("dump1.dmp", "d".repeat(800 * 1024)).setLastModified(now - 2_000)
        writeDump("dump2.dmp", "stayed").setLastModified(now - 1_000)
        val first = Countly().init(config())
        assertEquals(1, crashReports(first).size)
        //halt erases the queue, which has room again as a queue that was sent has
        first.halt()

        val countly = Countly().init(config())

        assertEquals(listOf(dumpText("stayed")), crashReports(countly).map { it.getString("_error") })
        assertEquals(emptyList(), dumpFolder.listFiles().orEmpty().toList())
        countly.halt()
    }

    /** A dump too large to report is never the one that stays: no later start would report it either. */
    @Test
    fun dumpOverTheSizeLimit_thatFindsMuchWaitingInTheQueue_isRemoved() = runCountlyTest {
        val now = System.currentTimeMillis()
        val first = "d".repeat(800 * 1024)
        writeDump("dump1.dmp", first).setLastModified(now - 2_000)
        writeDump("dumpLarge.dmp", "c".repeat(3 * 1024 * 1024 + 1)).setLastModified(now - 1_000)

        val countly = Countly().init(config())

        assertEquals(listOf(dumpText(first)), crashReports(countly).map { it.getString("_error") })
        assertEquals(emptyList(), dumpFolder.listFiles().orEmpty().toList())
        countly.halt()
    }

    /** A report that fails to be made must not fail again at every start, so the dump is off the disk before it. */
    @Test
    fun dump_isOffTheDiskBeforeItsReportIsMade() = runCountlyTest {
        val dump = writeDump("dump1.dmp", "dump1")
        var onDiskAtTheReport: Boolean? = null
        val config = config()
        config.crashes.setGlobalCrashFilterCallback {
            onDiskAtTheReport = dump.exists()
            false
        }

        val countly = Countly().init(config)

        assertEquals(false, onDiskAtTheReport)
        assertEquals(listOf(dumpText("dump1")), crashReports(countly).map { it.getString("_error") })
        countly.halt()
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

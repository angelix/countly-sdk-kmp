// Tests for the JVM settings of CountlyConfig: the directory the SDK keeps its files in, with its
// default of a directory per app key in the user's home directory, the app version the SDK reports,
// and the session control, manual by default.
package ly.count.kmp.sdk

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CountlyConfigJvmTest {
    private val defaultRoot = File(System.getProperty("user.home"), ".countly-kmp")

    /** Without a directory of the app's choosing, each app key keeps its files apart under `.countly-kmp` in the user's home. */
    @Test
    fun defaultStorage_keepsEachAppKeyApart() {
        val context = CountlyConfig().platformContext!!

        val fileA = storageFile(context, "", "app-key-a")
        val fileB = storageFile(context, "", "app-key-b")

        assertEquals(defaultRoot, fileA.parentFile.parentFile)
        assertEquals(defaultRoot, fileB.parentFile.parentFile)
        assertNotEquals(fileA.parentFile, fileB.parentFile)
        assertEquals(fileA, storageFile(context, "", "app-key-a"))
        assertEquals("default.properties", fileA.name)
        assertNull(context.applicationVersion)
    }

    /** An app key that reads as a path still keeps the files inside the default directory. */
    @Test
    fun defaultStorage_appKeyIsNotTakenAsAPath() {
        val file = storageFile(CountlyConfig().platformContext!!, "", "../../elsewhere")

        assertEquals(defaultRoot, file.parentFile.parentFile)
    }

    /** A directory the app chooses holds the files whatever the app key. */
    @Test
    fun chosenStorageDirectory_holdsTheFilesWhateverTheAppKey() {
        val context = CountlyConfig().setStorageDirectory("/data/countly").platformContext!!

        assertEquals(File("/data/countly", "default.properties"), storageFile(context, "", "app-key-a"))
    }

    @Test
    fun setStorageDirectoryOverrides() {
        val config = CountlyConfig("key", "https://example.com")

        assertSame(config, config.setStorageDirectory("/data/countly"))
        assertEquals("/data/countly", config.platformContext!!.storageDirectory)
    }

    @Test
    fun setApplicationVersion_isTheReportedAppVersion() {
        val config = CountlyConfig()

        assertSame(config, config.setApplicationVersion("2.4.1"))
        assertEquals("2.4.1", createPlatformMetricProvider(config.platformContext!!, ModuleLog()).getAppVersion())
        assertNull(config.platformContext!!.storageDirectory)
    }

    @Test
    fun storageDirectoryAndApplicationVersion_keepEachOther() {
        val versionFirst = CountlyConfig().setApplicationVersion("3.0").setStorageDirectory("/data/a")
        val directoryFirst = CountlyConfig().setStorageDirectory("/data/b").setApplicationVersion("4.0")

        assertEquals("/data/a", versionFirst.platformContext!!.storageDirectory)
        assertEquals("3.0", versionFirst.platformContext!!.applicationVersion)
        assertEquals("/data/b", directoryFirst.platformContext!!.storageDirectory)
        assertEquals("4.0", directoryFirst.platformContext!!.applicationVersion)
    }

    /** Sessions are manual by default on the JVM, where nothing reports the app's foreground by itself. */
    @Test
    fun sessionsAreManualByDefault() {
        assertTrue(CountlyConfig().manualSessionControlEnabled)
    }

    @Test
    fun disableManualSessionControl_turnsItOff() {
        val config = CountlyConfig()

        assertSame(config, config.disableManualSessionControl())
        assertFalse(config.manualSessionControlEnabled)
    }
}

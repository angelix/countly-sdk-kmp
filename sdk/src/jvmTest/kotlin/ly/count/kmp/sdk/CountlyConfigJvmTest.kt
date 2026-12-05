// Tests for the JVM settings of CountlyConfig: the directory the SDK keeps its files in, with its
// default in the user's home directory, and the app version the SDK reports.
package ly.count.kmp.sdk

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class CountlyConfigJvmTest {
    private val defaultDirectory = File(System.getProperty("user.home"), ".countly-kmp").path

    @Test
    fun defaultStorageDirectoryIsInUserHome() {
        val context = CountlyConfig().platformContext!!

        assertEquals(defaultDirectory, context.storageDirectory)
        assertNull(context.applicationVersion)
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
        assertEquals(defaultDirectory, config.platformContext!!.storageDirectory)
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
}

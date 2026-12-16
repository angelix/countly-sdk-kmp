// Runs the key-value storage contract against the JVM storage, a properties file per SDK instance in
// the storage directory, and checks that the file survives a reopen and recovers from damaged,
// leftover and unwritable files, that the SDK opens one storage per file, and that an instance in explicit storage
// mode holds the queue of the file it inits over.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class KeyValueStorageJvmTest : KeyValueStorageContractTest() {
    private val directory: File = Files.createTempDirectory("countly-kmp-test").toFile()
    private val linesLock = SynchronizedObject()
    private val recordedLines = mutableListOf<Pair<ModuleLog.LogLevel, String>>()

    /** Records into [lines]; background writes log from other threads. */
    private val log = ModuleLog().apply {
        SetListener { message, level -> synchronized(linesLock) { recordedLines += level to message } }
    }
    private val opened = mutableListOf<KeyValueStorage>()

    /** Flushes every storage the test opened, so no background write races the deletion. */
    @AfterTest
    fun deleteDirectory() {
        directory.walk().forEach { it.setWritable(true) }
        opened.forEach { it.flush() }
        directory.deleteRecursively()
    }

    private fun lines(): List<Pair<ModuleLog.LogLevel, String>> = synchronized(linesLock) { recordedLines.toList() }

    private fun errorLines(): List<String> = lines().filter { it.first == ModuleLog.LogLevel.Error }.map { it.second }

    /** A storage read from its file on each call, so a second call sees what the first one wrote to disk. */
    private fun open(storageDirectory: File, namespace: String = "ns"): KeyValueStorage =
        openPropertiesStorage(storageFile(PlatformContext(storageDirectory.path), namespace, TestUtils.commonAppKey), log).also { opened += it }

    private fun open(namespace: String = "ns"): KeyValueStorage = open(directory, namespace)

    private fun fileOf(namespace: String): File = File(directory, "$namespace.properties")

    override fun create(namespace: String): KeyValueStorage = open(namespace)

    @Test
    fun defaultAndNamedStoragesUseTheirOwnFiles() {
        open("").apply { putString("k", "default value"); flush() }
        open("second").apply { putString("k", "named value"); flush() }
        assertTrue(File(directory, "default.properties").readText().contains("default value"))
        assertTrue(File(directory, "second.properties").readText().contains("named value"))
        assertEquals("default value", open("").getString("k"))
    }

    /**
     * The SDK opens one storage per file in a process, as Android keeps one SharedPreferences per name: two storages
     * over one file would each write back their own state over the other's.
     */
    @Test
    fun createKeyValueStorage_givesOneStoragePerFile() {
        val context = PlatformContext(directory.path)
        val first = createKeyValueStorage(context, "shared", TestUtils.commonAppKey, log).also { opened += it }
        val second = createKeyValueStorage(PlatformContext(File(directory, ".").path), "shared", TestUtils.commonAppKey, log).also { opened += it }
        val other = createKeyValueStorage(context, "other", TestUtils.commonAppKey, log).also { opened += it }

        assertSame(first, second)
        assertNotSame(first, other)
        first.putString("k", "v")
        assertEquals("v", second.getString("k"))
    }

    /**
     * In explicit storage mode, an instance that inits over another storage directory holds that directory's queue,
     * not the one it held in memory for the directory before.
     */
    @Test
    fun explicitStorageMode_eachStorageDirectoryKeepsItsOwnQueue() = runCountlyTest {
        fun configOver(storageDirectory: File): CountlyConfig {
            val config = TestUtils.createBaseConfig(testScheduler).enableExplicitStorageMode().setStorageDirectory(storageDirectory.path)
            config.storageOverride = null
            return config
        }
        val countly = Countly().init(configOver(File(directory, "first")))
        countly.requestQueue().addDirectRequest(mapOf("kept" to "in_first"))
        countly.stop()

        countly.init(configOver(File(directory, "second")))

        assertEquals(0, TestUtils.getCurrentRQ(countly, "kept=in_first").size)
        countly.halt()
        flushOpenStorages()
    }

    @Test
    fun survivesReopen() {
        open().apply {
            putString("k", "v")
            putString("gone", "x")
            remove("gone")
            flush()
        }
        val reopened = open()
        assertEquals("v", reopened.getString("k"))
        assertFalse(reopened.contains("gone"))
    }

    @Test
    fun anyTextSurvivesReopen() {
        val text = "quote \" backslash \\ newline \n tab \t emoji 😀 null \u0000 equals = colon : hash # end"
        open().apply {
            putString("k", text)
            putString("key = with : separators", "v")
            flush()
        }
        val reopened = open()
        assertEquals(text, reopened.getString("k"))
        assertEquals("v", reopened.getString("key = with : separators"))
    }

    @Test
    fun clearSurvivesReopen() {
        open().apply {
            putString("k", "v")
            clear()
            flush()
        }
        assertNull(open().getString("k"))
    }

    @Test
    fun writesReachDiskInBackground() = runTest {
        open().putString("k", "v")
        withContext(Dispatchers.Default) {
            withTimeout(5_000) {
                while (!fileOf("ns").exists() || !fileOf("ns").readText().contains("k=v")) {
                    delay(10)
                }
            }
        }
    }

    @Test
    fun damagedFileStartsEmpty() {
        fileOf("ns").writeText("k=\\u12")
        val storage = open()
        assertNull(storage.getString("k"))
        assertTrue(errorLines().any { it.contains(fileOf("ns").path) }, "error lines: ${errorLines()}")

        storage.putString("k", "v")
        storage.flush()
        assertEquals("v", open().getString("k"))
    }

    @Test
    fun leftoverTempFileIgnored() {
        open().apply { putString("k", "v"); flush() }
        File(directory, "ns.properties.tmp").writeText("k=stale")

        val storage = open()
        assertEquals("v", storage.getString("k"))
        storage.putString("k", "fresh")
        storage.flush()
        assertEquals("fresh", open().getString("k"))
    }

    @Test
    fun missingDirectoryIsCreated() {
        val nested = File(directory, "nested/deeper")
        open(nested).apply { putString("k", "v"); flush() }
        assertTrue(File(nested, "ns.properties").exists())
        assertEquals("v", open(nested).getString("k"))
    }

    @Test
    fun manyWritesKeepTheLastValue() {
        val storage = open()
        repeat(500) { storage.putString("k", "value $it") }
        storage.flush()
        assertEquals("value 499", open().getString("k"))
    }

    @Test
    fun unwritableDirectoryDoesNotThrow() {
        val readOnly = File(directory, "read-only").apply { mkdirs() }
        assertTrue(readOnly.setWritable(false))
        val storage = open(readOnly)
        storage.putString("k", "v")
        assertFalse(storage.flush(), "a flush that could not write says so")
        assertEquals("v", storage.getString("k"))
        assertTrue(errorLines().any { it.contains(readOnly.path) }, "error lines: ${errorLines()}")
        assertTrue(log.pendingLogCodes().containsKey("e501"), "codes: ${log.pendingLogCodes()}")
    }
}

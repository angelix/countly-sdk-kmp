// Tests for the file that keeps the iOS storage's request queue when the file is there but can not be used as it is:
// one the app may not read yet, as before the first unlock after a restart, keeps its value until it can be read and
// then holds the value set meanwhile after it, and a damaged one starts empty. Only a read finds out that the file
// can be read by now, so a write between a read and the set that follows it loses nothing.
package ly.count.kmp.sdk

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUTF16StringEncoding
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.S_IRUSR
import platform.posix.S_IWUSR
import platform.posix.chmod
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class ValueFileIosTest {
    private val path = NSTemporaryDirectory() + "countly-kmp-value-file-" + Uuid.random().toHexString()
    private val log = LogRecorder()

    @AfterTest
    fun removeFile() {
        allowReading()
        NSFileManager.defaultManager.removeItemAtPath(path, null)
    }

    private fun writeFile(text: String, encoding: ULong = NSUTF8StringEncoding) {
        assertTrue(NSString.create(string = text).writeToFile(path, true, encoding, null))
    }

    private fun readFile(): String? = NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)

    private fun refuseReading() {
        assertEquals(0, chmod(path, 0.toUShort()))
    }

    private fun allowReading() {
        chmod(path, (S_IRUSR or S_IWUSR).toUShort())
    }

    /** A value file over [path] that joins the file's value and the value set meanwhile with a comma. */
    private fun valueFile(): ValueFile = ValueFile(path, ModuleLog().apply { SetListener(log) }) { stored, setMeanwhile -> "$stored,$setMeanwhile" }

    /** A file that can not be read yet keeps its value: once it can, it holds that value and the one set meanwhile. */
    @Test
    fun fileNotReadableYet_keepsItsValueAndTheOneSetMeanwhile() {
        writeFile("stored")
        refuseReading()
        val file = valueFile()
        assertNull(file.get())
        assertEquals(listOf("[ValueFile] The storage file [$path] may not be read yet: its value is kept, and what is set meanwhile is held in memory until it can be"), log.messages(ModuleLog.LogLevel.Warning))
        file.set("set meanwhile")
        file.write()
        assertEquals("set meanwhile", file.get())

        allowReading()

        assertEquals("stored,set meanwhile", file.get())
        file.write()
        assertEquals("stored,set meanwhile", readFile())
    }

    /** With nothing set meanwhile, a file that can be read at last gives its value as it is. */
    @Test
    fun fileNotReadableYet_givesItsValueOnceItCanBeRead() {
        writeFile("stored")
        refuseReading()
        val file = valueFile()
        file.write()

        allowReading()

        assertEquals("stored", file.get())
        assertEquals("stored", readFile())
    }

    /** Removing the value while the file can not be read removes the file's value too. */
    @Test
    fun fileNotReadableYet_removalRemovesItsValue() {
        writeFile("stored")
        refuseReading()
        val file = valueFile()
        file.set("set meanwhile")
        file.set(null)

        allowReading()

        assertNull(file.get())
        file.write()
        assertFalse(NSFileManager.defaultManager.fileExistsAtPath(path))
    }

    /**
     * A write, as the one in the background after a change, does not read the file: when the file can be read by the
     * time of a write that falls between a read and the set of what was made of it, the set value is still the one
     * set meanwhile, and joins the file's value at the next read.
     */
    @Test
    fun fileReadableByAWriteBetweenAReadAndItsSet_keepsItsValue() {
        writeFile("stored")
        refuseReading()
        val file = valueFile()
        file.set("first")
        val read = file.get()

        allowReading()
        file.write()
        file.set("$read+second")

        assertEquals("stored,first+second", file.get())
        file.write()
        assertEquals("stored,first+second", readFile())
    }

    /** A file whose text can not be decoded starts empty, with an error logged, and takes the next value. */
    @Test
    fun damagedFile_startsEmptyAndTakesTheNextValue() {
        writeFile("stored", NSUTF16StringEncoding)
        val file = valueFile()

        assertNull(file.get())
        assertTrue(log.has(ModuleLog.LogLevel.Error, "[ValueFile] Could not read the storage file [$path], starting empty"), log.lines.toString())
        file.set("next")
        file.write()
        assertEquals("next", readFile())
    }
}

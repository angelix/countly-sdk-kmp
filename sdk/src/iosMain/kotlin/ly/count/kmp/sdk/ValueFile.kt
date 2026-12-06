// One stored value kept in a file of its own, for the iOS storage's request queue, which NSUserDefaults refuses on
// devices from 4 MB. The value is read once; after a change it is written back on a background thread, several
// changes in quick succession in a single write, or at once on request. Foundation writes it to a temporary file that
// then replaces the real one, so the file always holds a complete earlier or later value.
package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class ValueFile(private val path: String, private val L: ModuleLog) {
    private val valueLock = SynchronizedObject()

    /** The value, null when there is none. Guarded by [valueLock]. */
    private var value: String? = load()

    /** How many changes [value] has had. */
    private val changeCount = atomic(0L)

    /** Held while the file is written, so writes happen one at a time and in order. */
    private val writeLock = SynchronizedObject()

    /** The [changeCount] the file holds; guarded by [writeLock]. */
    private var writtenChangeCount = 0L

    private val writeScheduled = atomic(false)
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    /** The value, null when there is none. */
    fun get(): String? = synchronized(valueLock) { value }

    /** Replaces the value, null removing it, and schedules a background write. */
    fun set(newValue: String?) {
        synchronized(valueLock) { value = newValue }
        changeCount.incrementAndGet()
        if (writeScheduled.compareAndSet(expect = false, update = true)) {
            writeScope.launch {
                writeScheduled.value = false
                write()
            }
        }
    }

    /** Writes the value to the file, or removes the file when there is none, unless the file holds every change. */
    fun write() {
        synchronized(writeLock) {
            // Read before the value: the file then holds at least this many changes.
            val count = changeCount.value
            if (count == writtenChangeCount) return
            val current = get()
            val fileManager = NSFileManager.defaultManager
            val written = if (current == null) {
                !fileManager.fileExistsAtPath(path) || fileManager.removeItemAtPath(path, null)
            } else {
                fileManager.createDirectoryAtPath(path.substringBeforeLast('/'), true, null, null) &&
                    NSString.create(string = current).writeToFile(path, true, NSUTF8StringEncoding, null)
            }
            if (written) {
                writtenChangeCount = count
            } else {
                L.e("[ValueFile] Could not write the storage file [$path]")
                L.trackLogCode("e501")
            }
        }
    }

    /** Reads the file. A missing file holds no value; one that can not be read is logged and read as none. */
    private fun load(): String? {
        if (!NSFileManager.defaultManager.fileExistsAtPath(path)) return null
        val text = NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)
        if (text == null) {
            L.e("[ValueFile] Could not read the storage file [$path], starting empty")
        }
        return text
    }
}

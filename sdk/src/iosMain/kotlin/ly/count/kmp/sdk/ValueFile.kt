// One stored value kept in a file of its own, for the iOS storage's request queue, which NSUserDefaults refuses on
// devices from 4 MB, and for the copies of the device ID and its type. The value is read once; after a change it is
// written back on a background thread, several changes in quick succession in a single write, or at once on request.
// Foundation writes it to a temporary file that then replaces the real one, so the file always holds a complete earlier
// or later value. A file the app may not read yet, as before the first unlock after the device restarted, keeps its
// value: nothing is written over it, and once a read finds that it can be read, its value is joined with the one set
// meanwhile.
package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import platform.Foundation.NSDataWritingAtomic
import platform.Foundation.NSDataWritingFileProtectionNone
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileReadNoPermissionError
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile

/**
 * Keeps one value in the file at [path]. [joined] gives the value of a file that could not be read at first, from
 * what the file held and what was set meanwhile. With [readableBeforeFirstUnlock] the file has no file protection, so
 * the app may read and write it before the first unlock after the device restarted.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class ValueFile(
    private val path: String,
    private val L: ModuleLog,
    readableBeforeFirstUnlock: Boolean = false,
    private val joined: (stored: String, setMeanwhile: String) -> String,
) {
    private val writingOptions =
        if (readableBeforeFirstUnlock) NSDataWritingAtomic or NSDataWritingFileProtectionNone else NSDataWritingAtomic

    private val valueLock = SynchronizedObject()

    /** Whether the file holds a value the app may not read yet. Guarded by [valueLock]. */
    private var fileNotReadYet = false

    /**
     * The value, null when there is none; while [fileNotReadYet], the value set meanwhile. Guarded by [valueLock].
     */
    private var value: String? = null

    /** How many changes [value] has had. */
    private val changeCount = atomic(0L)

    /** Held while the file is written, so writes happen one at a time and in order. */
    private val writeLock = SynchronizedObject()

    /** The [changeCount] the file holds; guarded by [writeLock]. */
    private var writtenChangeCount = 0L

    private val writeScheduled = atomic(false)
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    init {
        synchronized(valueLock) { load() }
    }

    /**
     * The value, null when there is none. Only this reads a file that could not be read before, so what a reader sets
     * from the value it got never takes the place of a value joined behind its back.
     */
    fun get(): String? = synchronized(valueLock) {
        if (fileNotReadYet) {
            load()
        }
        value
    }

    /** Whether the file holds a value that was not read yet, so that [get] gives only what was set since. */
    fun notReadYet(): Boolean = synchronized(valueLock) { fileNotReadYet }

    /**
     * Replaces the value, null removing it, and schedules a background write. Removing it removes the value of a file
     * that was not read yet too.
     */
    fun set(newValue: String?) {
        synchronized(valueLock) {
            if (newValue == null) {
                fileNotReadYet = false
            }
            value = newValue
        }
        changed()
    }

    /** Counts a change of the value and schedules a background write of it. */
    private fun changed() {
        changeCount.incrementAndGet()
        if (writeScheduled.compareAndSet(expect = false, update = true)) {
            writeScope.launch {
                writeScheduled.value = false
                write()
            }
        }
    }

    /**
     * Writes the value to the file, or removes the file when there is none, unless the file holds every change, or
     * holds a value that was not read yet: a write does not read the file, [get] does. True when the file holds
     * every change.
     */
    fun write(): Boolean {
        synchronized(writeLock) {
            // Read before the value: the file then holds at least this many changes.
            val count = changeCount.value
            if (count == writtenChangeCount) return true
            val (current, notReadYet) = synchronized(valueLock) { value to fileNotReadYet }
            if (notReadYet) {
                L.d("[ValueFile] The storage file [$path] was not read yet, its value is kept and nothing is written")
                return false
            }
            val fileManager = NSFileManager.defaultManager
            val written = if (current == null) {
                !fileManager.fileExistsAtPath(path) || fileManager.removeItemAtPath(path, null)
            } else {
                fileManager.createDirectoryAtPath(path.substringBeforeLast('/'), true, null, null) &&
                    NSString.create(string = current).dataUsingEncoding(NSUTF8StringEncoding)?.writeToFile(path, writingOptions, null) == true
            }
            if (written) {
                writtenChangeCount = count
            } else {
                L.e("[ValueFile] Could not write the storage file [$path]")
                L.trackLogCode("e501")
            }
            return written
        }
    }

    /**
     * Reads the file, under [valueLock]. A missing file holds no value. One the app may not read keeps its value
     * until a later read ([fileNotReadYet]), which joins it with the value set meanwhile. One that can not be read
     * for another reason, as a damaged one, is logged and read as none.
     */
    private fun load() {
        if (!NSFileManager.defaultManager.fileExistsAtPath(path)) {
            fileNotReadYet = false
            return
        }
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            val text = NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, error.ptr)
            when {
                text != null -> {
                    val setMeanwhile = value
                    value = if (fileNotReadYet && setMeanwhile != null) joined(text, setMeanwhile) else text
                    fileNotReadYet = false
                    if (value != text) {
                        changed()
                    }
                }

                error.value?.code == NSFileReadNoPermissionError -> {
                    if (!fileNotReadYet) {
                        L.w("[ValueFile] The storage file [$path] may not be read yet: its value is kept, and what is set meanwhile is held in memory until it can be")
                    }
                    fileNotReadYet = true
                }

                else -> {
                    L.e("[ValueFile] Could not read the storage file [$path], starting empty")
                    fileNotReadYet = false
                }
            }
        }
    }
}

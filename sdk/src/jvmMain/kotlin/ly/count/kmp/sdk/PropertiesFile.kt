// Properties kept in a file, for the JVM's key-value storage. They are read once; after changes they
// are written back on a background thread, several changes in quick succession in a single write,
// or at once on request. A write goes to a temporary file that then replaces the real one, so the
// file always holds a complete earlier or later state.
package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.StringWriter
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

internal class PropertiesFile(private val file: File, private val L: ModuleLog) {
    /** The stored values. Callers change them and then call [changed]. */
    val properties: Properties = load()

    /** How many changes [properties] has had. */
    private val changeCount = atomic(0L)

    /** Held while the file is written, so writes happen one at a time and in order. */
    private val writeLock = SynchronizedObject()

    /** The [changeCount] the file holds; guarded by [writeLock]. */
    private var writtenChangeCount = 0L

    private val writeScheduled = atomic(false)
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val tempFile = File(file.path + ".tmp")

    /** Records that [properties] changed and schedules a background write. */
    fun changed() {
        changeCount.incrementAndGet()
        if (writeScheduled.compareAndSet(expect = false, update = true)) {
            writeScope.launch {
                writeScheduled.value = false
                write()
            }
        }
    }

    /** Writes [properties] to the file, unless it already holds every change. True when the file holds every change. */
    fun write(): Boolean {
        synchronized(writeLock) {
            // Read before storing: the stored text then holds at least this many changes.
            val count = changeCount.value
            if (count == writtenChangeCount) return true
            try {
                val text = StringWriter().also { properties.store(it, null) }.toString()
                file.parentFile?.let { Files.createDirectories(it.toPath()) }
                Files.write(tempFile.toPath(), text.toByteArray(Charsets.UTF_8))
                Files.move(tempFile.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                writtenChangeCount = count
                return true
            } catch (e: Exception) {
                L.e("[PropertiesFile] Could not write the storage file [$file]", e)
                L.trackLogCode("e501")
                return false
            }
        }
    }

    /** Reads the file. A missing file holds no values; a damaged one is logged and read as none. */
    private fun load(): Properties {
        val loaded = Properties()
        if (!file.exists()) return loaded
        try {
            file.bufferedReader(Charsets.UTF_8).use { loaded.load(it) }
        } catch (e: Exception) {
            L.e("[PropertiesFile] Could not read the storage file [$file], starting empty", e)
            loaded.clear()
        }
        return loaded
    }
}

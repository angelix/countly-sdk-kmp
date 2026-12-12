// On Android the dumps of native crashes are the files in the Countly/CrashDumps folder of the app's cache directory,
// where Countly's sdk-native library has Breakpad write them.
package ly.count.kmp.sdk

import java.io.File

private const val COUNTLY_FOLDER_NAME = "Countly"
private const val NATIVE_CRASH_FOLDER_NAME = "CrashDumps"

internal actual fun nativeCrashDumps(context: PlatformContext?): List<NativeCrashDump> {
    val cacheDir = context?.context?.cacheDir ?: return emptyList()
    val folder = File(cacheDir, COUNTLY_FOLDER_NAME + File.separator + NATIVE_CRASH_FOLDER_NAME)
    //by name where two were written at the same time, so the order is the same at every start
    return folder.listFiles().orEmpty().sortedWith(compareBy<File>({ it.lastModified() }, { it.name })).map { NativeCrashDumpFile(it) }
}

/** A dump that is the file [file]. */
private class NativeCrashDumpFile(private val file: File) : NativeCrashDump {
    override val name: String get() = file.name

    override val size: Long get() = file.length()

    override fun readBytes(): ByteArray = file.readBytes()

    override fun delete() {
        file.delete()
    }
}

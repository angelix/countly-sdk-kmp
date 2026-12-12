// The dumps of native crashes. A crash in native code ends the process before the SDK can report it, so the app's
// native crash catcher writes a dump to the disk, and crash reporting reports the dumps it finds at the next init.
// Only Android has such a catcher: Countly's sdk-native library.
package ly.count.kmp.sdk

/** A dump of a native crash that the app's native crash catcher wrote before the process ended. */
internal interface NativeCrashDump {
    /** The name of the dump's file. */
    val name: String

    /** The size of the dump's file in bytes. */
    val size: Long

    /** The dump's bytes. Throws when the file can not be read. */
    fun readBytes(): ByteArray

    /** Removes the dump from the disk. */
    fun delete()
}

/**
 * The dumps of native crashes that wait on the disk, the oldest first; none where the platform has no native crash
 * catcher.
 */
internal expect fun nativeCrashDumps(context: PlatformContext?): List<NativeCrashDump>

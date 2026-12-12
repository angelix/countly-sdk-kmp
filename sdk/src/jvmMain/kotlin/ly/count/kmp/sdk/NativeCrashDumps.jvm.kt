// The JVM has no native crash catcher, so there are no dumps of native crashes to report.
package ly.count.kmp.sdk

internal actual fun nativeCrashDumps(context: PlatformContext?): List<NativeCrashDump> = emptyList()

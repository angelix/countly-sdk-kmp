// On iOS nothing writes dumps of native crashes: the signals that end an app are reported as they arrive.
package ly.count.kmp.sdk

internal actual fun nativeCrashDumps(context: PlatformContext?): List<NativeCrashDump> = emptyList()

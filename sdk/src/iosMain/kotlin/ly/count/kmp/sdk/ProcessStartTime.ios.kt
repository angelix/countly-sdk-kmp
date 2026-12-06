// On iOS the kernel's record of the app's own process holds the time it started, read through sysctl. A launch the
// system prewarmed the process for, or one the SDK started in the background for, did not begin with the process.
package ly.count.kmp.sdk

import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.set
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.value
import platform.Foundation.NSProcessInfo
import platform.darwin.CTL_KERN
import platform.darwin.KERN_PROC
import platform.darwin.KERN_PROC_PID
import platform.darwin.kinfo_proc
import platform.darwin.sysctl
import platform.posix.getpid
import platform.posix.size_tVar

internal actual fun processStartTimestampMs(): Long? = memScoped {
    val mib = allocArray<IntVar>(4)
    mib[0] = CTL_KERN
    mib[1] = KERN_PROC
    mib[2] = KERN_PROC_PID
    mib[3] = getpid()
    val info = alloc<kinfo_proc>()
    val size = alloc<size_tVar>()
    size.value = sizeOf<kinfo_proc>().convert()

    if (sysctl(mib, 4u, info.ptr, size.ptr, null, 0u) != 0) {
        return@memScoped null
    }

    val start = info.kp_proc.p_un.__p_starttime
    if (start.tv_sec <= 0L) {
        //the kernel gave no start time
        return@memScoped null
    }
    start.tv_sec * 1000L + start.tv_usec / 1000L
}

internal actual fun appLaunchMeasuredFromProcessStart(): Boolean =
    launchMeasuredFromProcessStart(NSProcessInfo.processInfo.environment["ActivePrewarm"] as? String, IosLifecycleBridge.sdkStartedInTheBackground)

/**
 * Whether a launch began with its process: not when the process's ActivePrewarm [activePrewarm] is 1, as the system
 * sets it for a process it prewarmed, nor when the SDK [sdkStartedInTheBackground].
 */
internal fun launchMeasuredFromProcessStart(activePrewarm: String?, sdkStartedInTheBackground: Boolean): Boolean =
    activePrewarm != "1" && !sdkStartedInTheBackground

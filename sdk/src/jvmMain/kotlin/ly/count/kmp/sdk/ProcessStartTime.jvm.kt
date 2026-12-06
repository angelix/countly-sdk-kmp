// On the JVM the runtime reports the time it started, which is when the app's process started.
package ly.count.kmp.sdk

import java.lang.management.ManagementFactory

internal actual fun processStartTimestampMs(): Long? =
    try {
        ManagementFactory.getRuntimeMXBean().startTime
    } catch (t: Throwable) {
        //a runtime without the management API cannot tell
        null
    }

internal actual fun appLaunchMeasuredFromProcessStart(): Boolean = true

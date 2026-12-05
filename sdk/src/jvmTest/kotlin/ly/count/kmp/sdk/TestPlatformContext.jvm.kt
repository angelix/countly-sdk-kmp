// On the JVM tests use a storage directory under the system's temporary directory, so no test writes
// to the user's home.
package ly.count.kmp.sdk

import java.io.File

internal actual fun testPlatformContext(): PlatformContext =
    PlatformContext(File(System.getProperty("java.io.tmpdir"), "countly-kmp-tests").path)

// On Android the SDK reaches its storage and device information through the app's Context, which
// the app gives directly or through its Application.
package ly.count.kmp.sdk

import android.app.Application
import android.content.Context

/**
 * The Android app's environment: the [explicitContext] the app gave, and its [application].
 * [context] is the explicit Context, or else the Application.
 */
internal actual class PlatformContext(val explicitContext: Context?, val application: Application? = null) {
    val context: Context = requireNotNull(explicitContext ?: application) { "A Context or the Application is needed" }
}

internal actual fun defaultPlatformContext(): PlatformContext? = null

// On Android host tests use a Context without a base: the android.jar stubs answer its calls with
// default values, and the tests replace storage, metrics and the HTTP engine.
package ly.count.kmp.sdk

import android.content.ContextWrapper

internal actual fun testPlatformContext(): PlatformContext = PlatformContext(object : ContextWrapper(null) {})

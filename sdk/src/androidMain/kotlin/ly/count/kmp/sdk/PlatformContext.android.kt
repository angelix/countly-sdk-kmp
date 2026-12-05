// On Android the SDK reaches its storage and device information through the app's Context.
package ly.count.kmp.sdk

import android.content.Context

internal actual class PlatformContext(val context: Context)

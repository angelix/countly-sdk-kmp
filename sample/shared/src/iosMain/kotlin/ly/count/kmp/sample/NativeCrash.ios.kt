// The iOS sample's native crash: the process aborts, and the SDK reports the signal that ends it.
package ly.count.kmp.sample

import platform.posix.abort

internal actual val nativeCrash: (() -> Unit)? = { abort() }

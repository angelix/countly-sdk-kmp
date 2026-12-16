// A Context for Robolectric tests that wraps the app's Context and changes what a device can report
// differently: system services that are missing, resources that cannot be read, a package name that
// is not installed, and the last sticky broadcast of an action.
package ly.count.kmp.sdk

import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Resources
import android.os.Handler

internal class AlteredContext(
    base: Context,
    private val missingServices: Set<String> = emptySet(),
    private val resourcesFail: Boolean = false,
    private val packageName: String? = null,
    private val stickyIntent: Intent? = null,
) : ContextWrapper(base) {
    override fun getSystemService(name: String): Any? = if (name in missingServices) null else super.getSystemService(name)

    override fun getResources(): Resources {
        check(!resourcesFail) { "resources cannot be read" }
        return super.getResources()
    }

    override fun getPackageName(): String = packageName ?: super.getPackageName()

    override fun registerReceiver(
        receiver: BroadcastReceiver?,
        filter: IntentFilter,
        broadcastPermission: String?,
        scheduler: Handler?,
        flags: Int,
    ): Intent? =
        if (stickyIntent != null && filter.hasAction(stickyIntent.action)) {
            stickyIntent
        } else {
            super.registerReceiver(receiver, filter, broadcastPermission, scheduler, flags)
        }

    /** The registration without flags, the only one Android has before 8.0. */
    override fun registerReceiver(receiver: BroadcastReceiver?, filter: IntentFilter): Intent? =
        if (stickyIntent != null && filter.hasAction(stickyIntent.action)) {
            stickyIntent
        } else {
            super.registerReceiver(receiver, filter)
        }
}

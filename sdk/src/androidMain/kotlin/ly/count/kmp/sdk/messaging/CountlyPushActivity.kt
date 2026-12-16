// The activity a tapped push notification starts, declared in the SDK's manifest and not exported. It records the
// action on the message, removes the notification, and opens the message's link, the link of the tapped button, or
// the intent of the app, each only where the app's push configuration allows it: the intent it was started with is
// checked before anything in it is acted on. Ported from the Countly Android SDK's CountlyPushActivity.
package ly.count.kmp.sdk.messaging

import android.app.Activity
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.ModuleLog

/**
 * The activity a tap on a push notification of Countly starts. The SDK declares it in its manifest and starts it
 * itself, from the notification; an app does not start it.
 */
public class CountlyPushActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            performPushAction(intent)
        } catch (ex: Exception) {
            // Reading what the intent carries, the app's link handler and the start of an activity can each fail;
            // a tap on a notification must not take the app down with it.
            L.e("[CountlyPush, CountlyPushActivity] Encountered issue while performing the push action [$ex]")
        }
        finish()
    }

    private fun performPushAction(activityIntent: Intent) {
        val context: Context = this
        L.d("[CountlyPush, CountlyPushActivity] Push activity receiver receiving message")

        val intent = validatePushIntent(context, activityIntent, callingActivity, packageName) ?: return

        val allowedLinkSchemes = activityIntent.getStringArrayListExtra(CountlyPush.ALLOWED_INTENT_SCHEMES)?.toSet()

        L.d("[CountlyPush, CountlyPushActivity] Push activity, after filtering")

        intent.setExtrasClassLoader(CountlyPush::class.java.classLoader)

        val extras = intent.extras
        // An intent without an index is a tap on the body; one whose index is not a number is not the SDK's.
        val index = if (extras?.containsKey(CountlyPush.EXTRA_ACTION_INDEX) == true) extras.valueOf<Int>(CountlyPush.EXTRA_ACTION_INDEX) else 0
        if (index == null) {
            L.e("[CountlyPush, CountlyPushActivity] Received an action index that is not a number, stopping execution")
            return
        }
        val bundle = extras?.valueOf<Bundle>(CountlyPush.EXTRA_MESSAGE)
        if (bundle == null) {
            L.e("[CountlyPush, CountlyPushActivity] Received a null Intent bundle, stopping execution")
            return
        }

        val message = bundle.valueOf<CountlyPush.Message>(CountlyPush.EXTRA_MESSAGE)
        if (message == null) {
            L.e("[CountlyPush, CountlyPushActivity] Received a null Intent bundle message, stopping execution")
            return
        }

        // A tap on the body leads to the message's link, a tap on a button to that button's.
        val link = if (index == 0) {
            message.link()
        } else {
            val button = message.buttons().firstOrNull { it.index() == index }
            if (button == null) {
                L.e("[CountlyPush, CountlyPushActivity] The message has no button with the index [$index], stopping execution")
                return
            }
            button.link()
        }

        message.recordAction(context, index)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (manager != null) {
            //an action button does not dismiss the notification the way a tap on its body does
            CountlyPush.cancelNotification(manager, message)
        }

        closeNotificationShade()

        if (link != null) {
            openLink(link, if (index == 0) Intent.FLAG_ACTIVITY_NO_HISTORY or Intent.FLAG_ACTIVITY_NEW_TASK else Intent.FLAG_ACTIVITY_NEW_TASK, allowedLinkSchemes, bundle, index)
        } else {
            L.d("[CountlyPush, CountlyPushActivity] Starting activity without a link. Push body")
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    /**
     * Opens [link] in the activity that views it, unless the app's own handler takes the link or its scheme is not
     * allowed. The message goes along only when that activity is the app's own.
     */
    private fun openLink(link: Uri, flags: Int, allowedSchemes: Set<String>?, messageBundle: Bundle, index: Int) {
        val i = viewIntent(this, link, allowedSchemes, flags) ?: return

        L.d("[CountlyPush, CountlyPushActivity] Starting activity with given link. [$index] [$link]")
        CountlyPush.forwardPayloadIfOwnApp(this, i, messageBundle, index)
        startActivity(i)
    }

    /**
     * Closes the notification shade, which stays open over the app on the systems before Android 12. The later ones
     * close it themselves and do not let an app do it.
     */
    @Suppress("DEPRECATION")
    private fun closeNotificationShade() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS))
        }
    }

    internal companion object {
        /**
         * Schemes that are never opened from a notification link when the app set no schemes of its own: they can
         * read local data ("file", "content", "jar", "zip"), run script ("javascript"), redirect the intent to
         * another component ("intent"), or carry attacker-authored bytes instead of a locatable resource ("data").
         */
        private val DANGEROUS_SCHEMES = setOf("file", "content", "javascript", "jar", "zip", "intent", "data")

        /** The flags with which an intent hands the access to a URI on to the activity it starts. */
        private const val URI_GRANT_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION

        private val L: ModuleLog get() = Countly.sharedInstance().L

        /**
         * Validates that the intent's target component may be launched. Both the package and the class
         * must be allow-listed: the package must equal the app's own package or one of
         * [allowedPackageNames], and the class must equal one of [allowedClassNames]. The
         * class must be listed explicitly even when it is in the app's own package, so the integrator
         * opts each launchable target in by its fully-qualified class name (via
         * setAllowedIntentClassNames). Matching is exact (no prefix/suffix matching), e.g.
         * "com.example.app.MainActivity". A null component (implicit intent that cannot be validated) is
         * not trusted, and null allow-lists are treated as empty.
         */
        fun isComponentTrusted(component: ComponentName?, allowedPackageNames: List<String?>?, allowedClassNames: List<String?>?, ownPackageName: String?): Boolean {
            if (component == null) {
                // Implicit intent has no component to validate against the allow-lists
                return false
            }

            // The package must be the app's own package or an explicitly allow-listed one.
            val trustedPackage = component.packageName == ownPackageName || allowedPackageNames.orEmpty().contains(component.packageName)

            // The class must be explicitly allow-listed, even for an own-package target.
            return trustedPackage && allowedClassNames.orEmpty().contains(component.className)
        }

        /**
         * Whether a notification link may be opened via ACTION_VIEW: with a non-empty allow-list only those schemes
         * pass; otherwise any scheme except the known dangerous ones (file/content/javascript/jar/zip/intent/data)
         * passes, so deep links such as "myapp", "market", "tel" and "mailto" keep working. A link without a scheme
         * never passes. The entries of [allowedSchemes] are expected in lower case; the link's scheme is matched
         * whatever its case.
         */
        fun isLinkSchemeAllowed(link: Uri?, allowedSchemes: Set<String>?): Boolean {
            val scheme = link?.scheme?.lowercase() ?: return false
            return if (allowedSchemes.isNullOrEmpty()) scheme !in DANGEROUS_SCHEMES else scheme in allowedSchemes
        }

        /**
         * Whether the integrator's custom URL handler consumed the link. Null-safe against an
         * un-initialized push config: `CountlyPush.countlyConfigPush` can be null when the
         * activity runs in a fresh process (e.g. the notification is tapped after the app process was
         * killed and push was not re-initialized), so this must not dereference it blindly. Returns
         * false (handler did not consume the link) when there is no config or no handler.
         */
        fun linkHandledByCustomHandler(url: String, context: Context): Boolean =
            CountlyPush.countlyConfigPush?.notificationButtonURLHandler?.onClick(url, context) == true

        /**
         * The intent that opens [link] in the activity that views it, started with [flags]; null when the link is
         * not the SDK's to open: the app's own handler took it, or its scheme is not allowed by [allowedSchemes].
         */
        fun viewIntent(context: Context, link: Uri, allowedSchemes: Set<String>?, flags: Int): Intent? {
            if (linkHandledByCustomHandler(link.toString(), context)) {
                L.d("[CountlyPush] Link handled by custom URL handler, skipping default link opening.")
                return null
            }

            if (!isLinkSchemeAllowed(link, allowedSchemes)) {
                L.w("[CountlyPush] Blocked link with disallowed scheme: [${link.scheme}]")
                return null
            }

            return Intent(Intent.ACTION_VIEW, link).setFlags(flags)
        }

        /**
         * Validates the push activity intent and returns the inner intent that is safe to act on, or
         * null if the push must be rejected. Encapsulates the redirection guards so they are testable:
         * a missing inner intent, URI-grant flags (stripped), an untrusted
         * caller package, a target outside the app's own package, and the optional additional
         * component allow-list checks. The returned inner intent has any URI-grant flags removed and names
         * the activity it was checked against.
         */
        fun validatePushIntent(context: Context, activityIntent: Intent, callingActivity: ComponentName?, packageNameCurrent: String): Intent? {
            activityIntent.setExtrasClassLoader(CountlyPush::class.java.classLoader)

            val intent = activityIntent.extras?.valueOf<Intent>(CountlyPush.EXTRA_INTENT)
            if (intent == null) {
                L.e("[CountlyPush, CountlyPushActivity] Received a null Intent, stopping execution")
                return null
            }

            if (intent.flags and URI_GRANT_FLAGS != 0) {
                L.w("[CountlyPush, CountlyPushActivity] Attempt to get URI permissions")
                // Remove not trusted URI flags; Intent.removeFlags is there from Android 8.0 on
                intent.flags = intent.flags and URI_GRANT_FLAGS.inv()
                L.d("[CountlyPush, CountlyPushActivity] Removed URI permissions")
            }

            // Caller-package check. On the normal push tap this fires via PendingIntent.getActivity, so
            // getCallingActivity() is null (the system, not a startActivityForResult caller) and this
            // guard is skipped — that path is safe because a PendingIntent is unforgeable and the target
            // is still constrained by the own-package resolveActivity check below. The check only adds
            // protection if some app does startActivityForResult into this activity directly.
            if (callingActivity != null && callingActivity.packageName != packageNameCurrent) {
                L.w("[CountlyPushActivity] validatePushIntent, Untrusted intent package")
                return null
            }

            val targetComponent = intent.resolveActivity(context.packageManager)
            if (targetComponent == null || targetComponent.packageName != packageNameCurrent) {
                L.w("[CountlyPushActivity] validatePushIntent, Untrusted target component")
                return null
            }

            // Read from the intent the SDK built (not from static state). Defaults to true so an intent
            // that lacks the flag (e.g. a forged/forwarded one) still goes through the stricter checks.
            val useAdditionalIntentRedirectionChecks = activityIntent.getBooleanExtra(CountlyPush.ADDITIONAL_INTENT_REDIRECTION_CHECKS, true)
            if (useAdditionalIntentRedirectionChecks) {
                val allowedIntentClassNames = activityIntent.getStringArrayListExtra(CountlyPush.ALLOWED_CLASS_NAMES)
                val allowedIntentPackageNames = activityIntent.getStringArrayListExtra(CountlyPush.ALLOWED_PACKAGE_NAMES)

                if (!isComponentTrusted(intent.component, allowedIntentPackageNames, allowedIntentClassNames, packageNameCurrent)) {
                    L.w("[CountlyPush, CountlyPushActivity] Untrusted intent component, aborting")
                    return null
                }
            }

            // The activity that was checked is the one that is started, whatever the intent resolves to later.
            intent.component = targetComponent
            return intent
        }
    }
}

/** The value of [key] when it is a [T]; null when there is none or it is of another type. */
@Suppress("DEPRECATION")
private inline fun <reified T> Bundle.valueOf(key: String): T? = get(key) as? T

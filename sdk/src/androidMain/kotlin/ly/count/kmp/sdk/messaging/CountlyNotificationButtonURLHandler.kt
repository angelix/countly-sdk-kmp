// The app's own handling of the link of a tapped notification or notification button, set through CountlyConfigPush.
// Ported from the Countly Android SDK's CountlyNotificationButtonURLHandler.
package ly.count.kmp.sdk.messaging

import android.content.Context

/**
 * An app's own handling of the link of a tapped notification or of one of its buttons, set through
 * [CountlyConfigPush.setNotificationButtonURLHandler].
 */
public fun interface CountlyNotificationButtonURLHandler {
    /**
     * Called when a notification button is clicked.
     *
     * @param url The URL associated with the button.
     * @param context The context in which the button was clicked.
     * @return true if the URL was handled, false otherwise.
     */
    public fun onClick(url: String, context: Context): Boolean
}

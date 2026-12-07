// The app's own handling of the link of a tapped notification or notification button on iOS, set through
// CountlyConfigPush. The Countly iOS SDK has no such handler: it is the Android SDK's, which an app with links of its
// own needs on both platforms.
package ly.count.kmp.sdk.messaging

public fun interface CountlyNotificationButtonURLHandler {
    /**
     * Called when a notification or one of its buttons is tapped and has a link.
     *
     * @param url The link of the notification or of the button.
     * @return true if the app handled the link, false to have the SDK open it.
     */
    public fun onClick(url: String): Boolean
}

// The configuration of push on iOS, which the app gives to CountlyPush.init: the test mode of the app's build, whether
// the token is sent whatever the notification permission says, whether a notification is shown while the app is in
// the foreground, and the app's own handler of notification links. The first three are the push settings of the
// Countly iOS SDK's CountlyConfig.
package ly.count.kmp.sdk.messaging

/**
 * How a build that is not from the App Store gets its notifications, which the server has to know to reach it.
 * A build from the App Store sets none.
 */
public enum class CountlyPushTestMode {
    /** A development build, which Apple's sandbox push service reaches. */
    Development,

    /** A TestFlight or ad hoc build, which Apple's production push service reaches. */
    TestFlightOrAdHoc,
}

/**
 * The configuration of push notifications, which an app gives to [CountlyPush.init]: the test mode of the build, when
 * the token is sent, whether notifications are presented in the foreground, and the app's own handler of notification
 * links.
 */
public class CountlyConfigPush {
    internal var testMode: CountlyPushTestMode? = null
    internal var sendTokenAlways: Boolean = false
    internal var showNotificationsInForeground: Boolean = true
    internal var notificationButtonURLHandler: CountlyNotificationButtonURLHandler? = null

    /**
     * Sets the test mode of a build that is not from the App Store.
     *
     * @param mode the test mode of this build
     * @return Returns the same push config object for convenient linking
     */
    public fun setTestMode(mode: CountlyPushTestMode): CountlyConfigPush {
        testMode = mode
        return this
    }

    /**
     * Sets whether the token is sent to the server whatever the notification permission says. By default it is sent
     * while notifications are allowed, and cleared on the server once they are not. A token sent without the
     * permission can be used for silent notifications, which show the user nothing to act on.
     *
     * @param enabled true to send the token always
     * @return Returns the same push config object for convenient linking
     */
    public fun setSendTokenAlways(enabled: Boolean): CountlyConfigPush {
        sendTokenAlways = enabled
        return this
    }

    /**
     * Sets whether a notification of the server's is shown while the app is in the foreground. On by default.
     *
     * @param enabled false to show none while the app is in the foreground
     * @return Returns the same push config object for convenient linking
     */
    public fun setShowNotificationsInForeground(enabled: Boolean): CountlyConfigPush {
        showNotificationsInForeground = enabled
        return this
    }

    /**
     * Sets the app's own handler of the links of tapped notifications and notification buttons.
     *
     * @param handler the handler, or null to have the SDK open every link
     * @return Returns the same push config object for convenient linking
     */
    public fun setNotificationButtonURLHandler(handler: CountlyNotificationButtonURLHandler?): CountlyConfigPush {
        notificationButtonURLHandler = handler
        return this
    }
}

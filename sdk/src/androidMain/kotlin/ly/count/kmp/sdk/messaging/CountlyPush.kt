// The Android entry point of push notifications: the message a push carries, its buttons, and the decoding of a
// message from the data of the push that arrived. Ported from the Countly Android SDK's CountlyPush.
package ly.count.kmp.sdk.messaging

import android.content.Context
import android.net.Uri
import android.os.Parcelable
import java.net.URL

/** Holds the push messaging logic of the SDK on Android. */
public object CountlyPush {
    /** The intent extra with the index of the action taken: 0 for the notification itself, 1 and up for its buttons. */
    public const val EXTRA_ACTION_INDEX: String = "ly.count.kmp.sdk.CountlyPush.Action"

    /** The intent extra with the [Message] the notification was shown for. */
    public const val EXTRA_MESSAGE: String = "ly.count.kmp.sdk.CountlyPush.message"

    /** The intent extra with the intent to start when the notification is tapped. */
    public const val EXTRA_INTENT: String = "ly.count.kmp.sdk.CountlyPush.intent"

    /** The ID of the notification channel the notifications are shown in. */
    public const val CHANNEL_ID: String = "ly.count.kmp.sdk.CountlyPush.CHANNEL_ID"

    /** The intent extra with the package names a tapped notification may start an activity of. */
    public const val ALLOWED_PACKAGE_NAMES: String = "allowed_package_names"

    /** The intent extra with the class names of the activities a tapped notification may start. */
    public const val ALLOWED_CLASS_NAMES: String = "allowed_class_names"

    /** Message object encapsulating data in `RemoteMessage` sent from Countly server. */
    public interface Message : Parcelable {
        /**
         * Countly internal message ID
         *
         * @return id string or `null` if no id in the message
         */
        public fun id(): String?

        /**
         * Title of message
         *
         * @return title string or `null` if no title in the message
         */
        public fun title(): String?

        /**
         * Message text itself
         *
         * @return message string or `null` if no message specified
         */
        public fun message(): String?

        /**
         * Message sound. Default message is sent as "default" string, other sounds are
         * supposed to be sent as URI of sound from app resources.
         *
         * @return sound string or `null` if no sound specified
         */
        public fun sound(): String?

        /**
         * Message badge if any
         *
         * @return message badge number or `null` if no badge specified
         */
        public fun badge(): Int?

        /**
         * Default message link to open
         *
         * @return message link Uri or `null` if no link specified
         */
        public fun link(): Uri?

        /**
         * Message media URL to jpeg or png image
         *
         * @return message media URL or `null` if no media specified
         */
        public fun media(): URL?

        /**
         * Large icon shown next to the notification text. Either an http(s) URL of an image, or the
         * name of a drawable or mipmap resource in the app. A resource that is only ever referenced by
         * this name is invisible to resource shrinking, so keep it with a `tools:keep` entry in
         * `res/raw/keep.xml`.
         *
         * @return large icon string or `null` if no large icon specified
         */
        public fun largeIcon(): String? = null

        /**
         * Collapse key of this message. A notification whose message has the same collapse key as a
         * notification already shown replaces it instead of being shown next to it.
         *
         * @return collapse key string or `null` if no collapse key specified
         */
        public fun collapseKey(): String? = null

        /**
         * List of buttons to display along this message if any
         *
         * @return message buttons list or empty list if no buttons specified
         */
        public fun buttons(): List<Button>

        /**
         * Set of data keys sent in this message, includes all standard keys like "title" or "message"
         *
         * @return message data keys set
         */
        public fun dataKeys(): Set<String>

        /**
         * Check whether data contains the key specified
         *
         * @param key key String to look for
         * @return `true` if key exists in the data, `false` otherwise
         */
        public fun has(key: String): Boolean

        /**
         * Get data associated with the key specified
         *
         * @param key key String to look for
         * @return value String for the key or `null` if no such key exists in the data
         */
        public fun data(key: String): String?

        /**
         * Record action event occurrence for this message. When the SDK is not initialized, the action is kept and
         * recorded at its next initialization.
         * Event is recorded for a whole message, not for specific button.
         *
         * @param context Context to record action in
         */
        public fun recordAction(context: Context)

        /**
         * Record action event occurrence for a particular button index. When the SDK is not initialized, the action
         * is kept and recorded at its next initialization.
         * Event is recorded for a particular button, not for a whole message.
         * Behaviour is identical to [Button.recordAction]
         *
         * @param context Context to record action in
         * @param buttonIndex index of button to record Action on: first button has index 1, second one is 2 (0 is reserved for notification-wide action)
         * @see Button.index
         * @see Button.recordAction
         */
        public fun recordAction(context: Context, buttonIndex: Int)
    }

    /** Button encapsulates information about single button in [Message] payload */
    public interface Button {
        /**
         * Button index, starts from 1
         *
         * @return index of this button
         */
        public fun index(): Int

        /**
         * Button title
         *
         * @return title of this button
         */
        public fun title(): String

        /**
         * Button link
         *
         * @return link of this button
         */
        public fun link(): Uri

        /**
         * Record action event for this button, usually after a click
         *
         * @param context Context to run in
         * @see Message.recordAction
         */
        public fun recordAction(context: Context)

        /**
         * Optional method to return icon code
         *
         * @return int resource code for the small icon of the notification's action
         */
        public fun icon(): Int
    }

    /**
     * Decode message from `RemoteMessage#getData()` map into [Message].
     *
     * @param data map to decode
     * @return message instance or `null` if cannot decode
     */
    public fun decodeMessage(data: Map<String, String>?): Message? {
        if (data == null) {
            return null
        }
        val message = ModulePush.MessageImpl(data)
        return if (message.id() == null) null else message
    }
}

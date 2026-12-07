// The push message on Android: the keys of the data a push carries, and the message decoded from that data, which
// records the action taken on it and travels in an intent from its notification to the activity that opens it.
// Ported from the Countly Android SDK's ModulePush.
package ly.count.kmp.sdk.messaging

import android.content.Context
import android.net.Uri
import android.os.Parcel
import android.os.Parcelable
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.CountlyStore
import ly.count.kmp.sdk.InternalEvents
import ly.count.kmp.sdk.ModuleLog
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONException
import ly.count.kmp.sdk.pushStorage
import java.net.MalformedURLException
import java.net.URL

/**
 * Messaging support module.
 */
internal object ModulePush {
    const val KEY_ID = "c.i"
    const val KEY_TITLE = "title"
    const val KEY_MESSAGE = "message"
    const val KEY_SOUND = "sound"
    const val KEY_BADGE = "badge"
    const val KEY_LINK = "c.l"
    const val KEY_MEDIA = "c.m"
    const val KEY_BUTTONS = "c.b"
    const val KEY_BUTTONS_TITLE = "t"
    const val KEY_BUTTONS_LINK = "l"
    const val KEY_LARGE_ICON = "c.li"
    const val KEY_COLLAPSE_KEY = "c.ck"

    private val L: ModuleLog get() = Countly.sharedInstance().L

    class MessageImpl(private val data: Map<String, String>) : CountlyPush.Message {
        private val id: String? = data[KEY_ID]
        private val title: String? = data[KEY_TITLE]
        private val message: String? = data[KEY_MESSAGE]
        private val sound: String? = data[KEY_SOUND]
        private val largeIcon: String? = nonBlank(data[KEY_LARGE_ICON])
        private val collapseKey: String? = nonBlank(data[KEY_COLLAPSE_KEY])
        private val badge: Int?
        private val link: Uri?
        private val media: URL?
        private val buttons: List<CountlyPush.Button>

        class Button(
            private val message: CountlyPush.Message,
            private val index: Int,
            private val title: String,
            private val link: Uri,
        ) : CountlyPush.Button {
            override fun index(): Int = index

            override fun title(): String = title

            override fun link(): Uri = link

            override fun recordAction(context: Context) {
                message.recordAction(context, index)
            }

            override fun icon(): Int = 0
        }

        init {
            L.d("[MessageImpl] constructed: $id")
            badge = data[KEY_BADGE]?.let { value ->
                try {
                    value.toInt()
                } catch (e: NumberFormatException) {
                    L.w("[MessageImpl] Bad badge value received, ignoring")
                    null
                }
            }

            link = data[KEY_LINK]?.let { Uri.parse(it) }

            media = data[KEY_MEDIA]?.let { value ->
                try {
                    URL(value)
                } catch (e: MalformedURLException) {
                    L.w("[MessageImpl] Bad media value received, ignoring")
                    null
                }
            }

            buttons = ArrayList()
            val json = data[KEY_BUTTONS]
            if (json != null) {
                try {
                    val array = JSONArray(json)
                    for (i in 0 until array.length()) {
                        val btn = array.optJSONObject(i) ?: continue
                        if (btn.has(KEY_BUTTONS_TITLE) && btn.has(KEY_BUTTONS_LINK)) {
                            buttons.add(Button(this, i + 1, btn.getString(KEY_BUTTONS_TITLE), Uri.parse(btn.getString(KEY_BUTTONS_LINK))))
                        }
                    }
                } catch (e: JSONException) {
                    L.w("[MessageImpl] Failed to parse buttons JSON", e)
                }
            }
        }

        override fun id(): String? = id

        override fun title(): String? = title

        override fun message(): String? = message

        override fun sound(): String? = sound

        override fun badge(): Int? = badge

        override fun link(): Uri? = link

        override fun media(): URL? = media

        override fun largeIcon(): String? = largeIcon

        override fun collapseKey(): String? = collapseKey

        /**
         * Trims the given payload value and treats an empty result as absent.
         *
         * @param value raw payload value, may be `null`
         * @return trimmed value, or `null` if it was missing or blank
         */
        private fun nonBlank(value: String?): String? = value?.trim()?.ifEmpty { null }

        override fun buttons(): List<CountlyPush.Button> = buttons

        override fun dataKeys(): Set<String> = data.keys

        override fun has(key: String): Boolean = data.containsKey(key)

        override fun data(key: String): String? = data[key]

        override fun recordAction(context: Context) {
            recordAction(context, 0)
        }

        override fun recordAction(context: Context, buttonIndex: Int) {
            if (id == null) {
                L.w("[MessageImpl] recordAction, the message has no ID, ignoring")
                return
            }
            val index = buttonIndex.toString()
            if (!Countly.sharedInstance().recordPushAction(id, index, InternalEvents.pushActionPlatformAndroid)) {
                //we're not initialised, cache the data
                CountlyStore.cachePushData(id, index, pushStorage(context))
            }
        }

        override fun hashCode(): Int {
            var result = 17
            result = 31 * result + (id?.hashCode() ?: 0)
            result = 31 * result + (title?.hashCode() ?: 0)
            result = 31 * result + (message?.hashCode() ?: 0)
            return result
        }

        override fun describeContents(): Int = 0

        override fun writeToParcel(dest: Parcel, flags: Int) {
            dest.writeInt(data.size)
            for ((key, value) in data) {
                dest.writeString(key)
                dest.writeString(value)
            }
            L.d("[MessageImpl] written: ${data[KEY_ID]}")
        }

        companion object {
            /** A string takes this many bytes of a parcel at least, so each value of the data takes twice as many. */
            private const val PARCELED_STRING_MIN_BYTES = 4

            @JvmField
            val CREATOR: Parcelable.Creator<MessageImpl> = object : Parcelable.Creator<MessageImpl> {
                override fun createFromParcel(source: Parcel): MessageImpl {
                    val map = HashMap<String, String>()
                    val size = source.readInt()
                    //a size the rest of the parcel cannot hold is not one this class wrote
                    if (size in 0..source.dataAvail() / (2 * PARCELED_STRING_MIN_BYTES)) {
                        repeat(size) {
                            val key = source.readString()
                            val value = source.readString()
                            if (key != null && value != null) {
                                map[key] = value
                            }
                        }
                    }
                    L.d("[MessageImpl] read: ${map[KEY_ID]}")
                    return MessageImpl(map)
                }

                override fun newArray(size: Int): Array<MessageImpl?> = arrayOfNulls(size)
            }
        }
    }
}

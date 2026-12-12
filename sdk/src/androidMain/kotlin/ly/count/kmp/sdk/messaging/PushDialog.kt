// Shows a push message as a dialog over an activity of the app, which is how a message is shown while the app is in
// the foreground: with the message's picture, its link behind an OK button, or its own buttons. A button records the
// action and opens its link where the app's push configuration allows. Ported from the dialog of the Countly Android
// SDK's CountlyPush.
package ly.count.kmp.sdk.messaging

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ly.count.kmp.sdk.Countly
import ly.count.kmp.sdk.ModuleLog

internal object PushDialog {
    private val L: ModuleLog get() = Countly.sharedInstance().L

    /**
     * Shows [msg] as a dialog over [activity], once the message's picture is there or the wait for it is over.
     *
     * @return true when the dialog is on its way, null when there is no push consent
     */
    fun display(activity: Activity, msg: CountlyPush.Message): Boolean? {
        if (!CountlyPush.getPushConsent(activity)) {
            return null
        }

        L.d("[CountlyPush, displayDialog] Displaying push dialog")

        if (!CountlyPush.initFinished) {
            L.w("[CountlyPush, displayDialog] Push init has not been completed. Some things might not function.")
        }

        PushMedia.loadImage(activity, msg, SystemClock.elapsedRealtime() + PushMedia.MEDIA_TOTAL_BUDGET_MS) { bitmap -> show(activity, msg, bitmap) }
        return true
    }

    private fun show(activity: Activity, msg: CountlyPush.Message, bitmap: Bitmap?) {
        if (activity.isFinishing || activity.isDestroyed) {
            //the user moved on while the image loaded: the message goes to the activity in front now, if any
            val current = CountlyPush.activity
            if (current != null && current !== activity && !current.isFinishing && !current.isDestroyed) {
                L.d("[CountlyPush, displayDialog] The activity is gone by the time the dialog is ready, showing it on the current one")
                display(current, msg)
                return
            }
            L.w("[CountlyPush, displayDialog] The activity is gone by the time the dialog is ready, not showing it")
            return
        }

        val builder = AlertDialog.Builder(activity)
        val link = msg.link()

        if (msg.media() != null) {
            addButtons(activity, builder, msg)
            builder.setView(pictureLayout(activity, msg, bitmap))
        } else if (link != null) {
            msg.title()?.let { builder.setTitle(it) }
            msg.message()?.let { builder.setMessage(it) }
            if (msg.buttons().isNotEmpty()) {
                addButtons(activity, builder, msg)
            } else {
                builder.setPositiveButton("OK") { dialog, _ ->
                    dialog.dismiss()
                    // zero because non 'button' action
                    recordAndOpen(activity, msg, 0, link)
                }
            }
        } else if (msg.message() != null) {
            if (msg.buttons().isNotEmpty()) {
                addButtons(activity, builder, msg)
            } else {
                msg.recordAction(activity, 0)
            }
            builder.setTitle(msg.title())
            builder.setMessage(msg.message())
            builder.setCancelable(true)
            builder.setOnCancelListener { dialog -> dialog.dismiss() }
        } else {
            L.w("[CountlyPush, displayDialog] The message has neither media, a link nor a body, not showing a dialog")
            return
        }

        try {
            builder.create().show()
        } catch (ex: WindowManager.BadTokenException) {
            L.w("[CountlyPush, displayDialog] The activity's window is gone, the dialog is not shown", ex)
        }
    }

    /** The view of a message with a picture: its title, [bitmap] when the picture arrived, and its text. */
    private fun pictureLayout(activity: Activity, msg: CountlyPush.Message, bitmap: Bitmap?): View {
        val layout = LinearLayout(activity)
        layout.setBackgroundColor(Color.TRANSPARENT)
        layout.orientation = LinearLayout.VERTICAL

        val padding = (10 * activity.resources.displayMetrics.density + 0.5f).toInt()

        msg.title()?.let { title ->
            val textView = TextView(activity)
            textView.text = title
            textView.setPadding(padding, padding, padding, padding)
            textView.setTypeface(null, Typeface.BOLD)
            textView.gravity = Gravity.CENTER
            layout.addView(textView)
        }

        if (bitmap != null) {
            val imageView = ImageView(activity)
            imageView.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            imageView.setImageBitmap(bitmap)
            imageView.scaleType = ImageView.ScaleType.CENTER_CROP
            imageView.adjustViewBounds = true
            imageView.setPadding(padding, padding, padding, padding)
            layout.addView(imageView)
        }

        msg.message()?.let { message ->
            val textView = TextView(activity)
            textView.text = message
            textView.setPadding(padding, padding, padding, padding)
            layout.addView(textView)
        }

        return layout
    }

    /** Gives the dialog the first two buttons of [msg]: the first as its neutral button, the second as its positive one. */
    private fun addButtons(context: Context, builder: AlertDialog.Builder, msg: CountlyPush.Message) {
        val buttons = msg.buttons()
        if (buttons.isEmpty()) {
            return
        }

        val listener = DialogInterface.OnClickListener { dialog, which ->
            dialog.dismiss()

            val button = buttons[if (which == DialogInterface.BUTTON_POSITIVE) 1 else 0]
            recordAndOpen(context, msg, button.index(), button.link())
        }
        builder.setNeutralButton(buttons[0].title(), listener)
        if (buttons.size > 1) {
            builder.setPositiveButton(buttons[1].title(), listener)
        }
    }

    /**
     * Records the action [index] on [msg] and opens [link], unless the app's own handler takes the link or its scheme
     * is not allowed. The message goes along only when the activity that opens the link is the app's own.
     */
    private fun recordAndOpen(context: Context, msg: CountlyPush.Message, index: Int, link: Uri) {
        try {
            msg.recordAction(context, index)

            val intent = CountlyPushActivity.viewIntent(context, link, CountlyPush.countlyConfigPush?.allowedIntentSchemes, Intent.FLAG_ACTIVITY_NEW_TASK) ?: return
            val bundle = Bundle()
            bundle.putParcelable(CountlyPush.EXTRA_MESSAGE, msg)
            CountlyPush.forwardPayloadIfOwnApp(context, intent, bundle, index)
            context.startActivity(intent)
        } catch (ex: Exception) {
            L.e("[CountlyPush, displayDialog] Encountered issue while acting on the dialog's button for the action [$index] [$ex]")
        }
    }
}

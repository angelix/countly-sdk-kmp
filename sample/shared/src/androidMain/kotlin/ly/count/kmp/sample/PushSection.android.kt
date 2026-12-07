// The Android sample's push section: what the app knows of its push provider, its token, the push consent and the
// permission to post notifications, and a field with a message's data that the SDK shows as it would a message
// from the provider, so push can be tried without a Firebase project.
package ly.count.kmp.sample

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import ly.count.kmp.sdk.messaging.CountlyPush

@Composable
internal actual fun PushSection(controller: SampleController) = Section("Push notifications") {
    val context = LocalContext.current.applicationContext
    val activity = LocalActivity.current
    var permitted by remember { mutableStateOf(notificationsPermitted(context)) }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitted = notificationsPermitted(context)
    }
    var data by remember { mutableStateOf(EXAMPLE_MESSAGE) }
    var afterAWait by remember { mutableStateOf(false) }

    /** Shows the field's message with [display], after the wait when that is on, and notes what came of it. */
    fun show(display: (CountlyPush.Message) -> Boolean?) {
        val messageData = data
        val showNow = {
            permitted = notificationsPermitted(context)
            controller.note(shown(messageData, display))
        }
        if (afterAWait) {
            //the controller waits, as the system may destroy the activity, and this screen with it, once the app is left
            controller.afterAWait(WAIT_MS, showNow)
        } else {
            showNow()
        }
    }

    Text("Provider: Firebase Cloud Messaging, " + if (firebaseIsSetUp(context)) "set up" else "not set up: no google-services.json")
    PushStatusLines(controller)
    Text("Notifications: " + if (permitted) "permitted" else "not permitted")
    Actions {
        OutlinedButton(onClick = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                controller.note("Android 12 and earlier ask for no permission to post notifications.")
            }
        }) { Text("Ask for permission") }
    }
    OutlinedTextField(data, { data = it }, Modifier.fillMaxWidth(), label = { Text("Message data (key=value, one per line)") }, minLines = 4)
    Toggle("Wait 5 seconds first, to leave the app", afterAWait) { afterAWait = it }
    Actions {
        Button(onClick = { show { CountlyPush.displayMessage(context, it, PUSH_SMALL_ICON, null) } }) { Text("Show as the SDK would") }
        OutlinedButton(onClick = { show { CountlyPush.displayNotification(context, it, PUSH_SMALL_ICON, null) } }) { Text("Notification") }
        OutlinedButton(onClick = {
            if (activity == null) {
                controller.note("A dialog needs an activity, and the screen has none.")
            } else {
                show { CountlyPush.displayDialog(activity, it) }
            }
        }) { Text("Dialog") }
    }
}

/** Whether the app was built with a google-services.json, whose Gradle plugin puts the Firebase app's ID in the resources. */
fun firebaseIsSetUp(context: Context): Boolean = context.resources.getIdentifier("google_app_id", "string", context.packageName) != 0

private fun notificationsPermitted(context: Context): Boolean =
    context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

/** Decodes [data] as the SDK decodes a provider's message, shows it with [display], and tells what came of it. */
private fun shown(data: String, display: (CountlyPush.Message) -> Boolean?): String {
    val message = CountlyPush.decodeMessage(parsePushPayload(data))
        ?: return "The data is not a message of the Countly server: it has no c.i."
    return when (display(message)) {
        true -> "The message is on its way to the screen."
        false -> "The message can not be shown now."
        null -> "Nothing is shown: there is no push consent, or the message has no text."
    }
}

/** The small icon of the sample's notifications, one of the system's; the messaging service uses it too. */
const val PUSH_SMALL_ICON = android.R.drawable.stat_notify_chat

private const val WAIT_MS = 5_000L

/** A message with a link, a picture and two buttons. The picture is one the sample's local server has. */
private val EXAMPLE_MESSAGE = """
    c.i=sample-message
    title=A message from the sample
    message=It has a link, a picture and two buttons.
    c.l=https://countly.com
    c.m=$defaultServerUrl/images/default_app_icon.png
    c.b=[{"t":"Yes","l":"https://countly.com/?answer=yes"},{"t":"No","l":"https://countly.com/?answer=no"}]
""".trimIndent()

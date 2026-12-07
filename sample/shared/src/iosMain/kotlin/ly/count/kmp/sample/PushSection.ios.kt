// The iOS sample's push section: the device token's state, the push consent, and the request for the permission
// to show notifications. Messages come from Apple's push service, or on a simulator from `xcrun simctl push` with
// the payload files of sample/iosApp/push.
package ly.count.kmp.sample

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import ly.count.kmp.sdk.messaging.CountlyPush

@Composable
internal actual fun PushSection(controller: SampleController) = Section("Push notifications") {
    PushStatusLines(controller)
    Actions {
        Button(onClick = {
            CountlyPush.askForNotificationPermission(0u) { granted, error ->
                val answer = if (granted) "granted" else "not granted"
                controller.note("The permission to show notifications was $answer" + (error?.let { ": ${it.localizedDescription}" } ?: "") + ".")
            }
        }) { Text("Ask for permission") }
    }
    Text(
        "On a simulator, send a message with: xcrun simctl push booted ly.count.kmp.sample sample/iosApp/push/plain.apns",
        style = MaterialTheme.typography.bodySmall,
    )
}

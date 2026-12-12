// The sample's push notifications section, which each platform fills with what its push offers: Android shows a
// message's data the way the SDK shows a provider's message, iOS asks for the permission and takes its messages
// from Apple's push service or the simulator's push command, and the desktop has no push. PushStatus holds what
// the app's push callbacks learn of the device's token.
package ly.count.kmp.sample

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import ly.count.kmp.sdk.Countly

/** The platform's push section; nothing on a platform without push. */
@Composable
internal expect fun PushSection(controller: SampleController)

/** What the app's push callbacks learned of the device's push token, in the words the push section shows. */
object PushStatus {
    val token = MutableStateFlow("none yet")
}

/** The lines every platform with push shows: the device's token and whether the SDK has the push consent. */
@Composable
internal fun PushStatusLines(controller: SampleController) {
    val token by PushStatus.token.collectAsState()
    val running by controller.running.collectAsState()
    val consents by controller.consents.collectAsState()
    Text("Token: $token")
    Text(
        "Push consent: " + when {
            !running -> "the SDK is not running"
            consents[Countly.CountlyFeatureNames.push] == true -> "given"
            else -> "not given"
        },
    )
}

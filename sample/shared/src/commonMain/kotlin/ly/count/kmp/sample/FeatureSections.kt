// The sample's sections for the SDK's features: sessions, events, views, crashes, the user profile,
// consent, push notifications, remote config, the device ID, performance traces, location and the request queue.
package ly.count.kmp.sample

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import ly.count.kmp.sdk.Countly

/** Every feature section, in the order the screen shows them. */
@Composable
internal fun FeatureSections(controller: SampleController) {
    Column {
        SessionsSection(controller)
        EventsSection(controller)
        ViewsSection(controller)
        CrashesSection(controller)
        UserProfileSection(controller)
        ConsentSection(controller)
        PushSection(controller)
        RemoteConfigSection(controller)
        DeviceIdSection(controller)
        ApmSection(controller)
        LocationSection(controller)
        RequestQueueSection(controller)
    }
}

@Composable
private fun SessionsSection(controller: SampleController) = Section("Sessions") {
    Text(
        "Android and iOS sessions follow the app; these buttons need manual session control, the desktop default.",
        style = MaterialTheme.typography.bodySmall,
    )
    Actions {
        Button(onClick = controller::beginSession) { Text("Begin") }
        OutlinedButton(onClick = controller::updateSession) { Text("Update") }
        OutlinedButton(onClick = controller::endSession) { Text("End") }
    }
}

@Composable
private fun EventsSection(controller: SampleController) = Section("Events") {
    var key by remember { mutableStateOf(Examples.EVENT_KEY) }
    var segmentation by remember { mutableStateOf(Examples.EVENT_SEGMENTATION) }
    var count by remember { mutableStateOf(Examples.EVENT_COUNT.toString()) }
    var sum by remember { mutableStateOf(Examples.EVENT_SUM.toString()) }
    Field("Key", key) { key = it }
    Field("Segmentation (key=value, ...)", segmentation) { segmentation = it }
    Field("Count", count) { count = it }
    Field("Sum", sum) { sum = it }
    Actions {
        Button(onClick = { controller.recordEvent(key, segmentation, count.toIntOrNull() ?: Examples.EVENT_COUNT, sum.toDoubleOrNull() ?: 0.0) }) {
            Text("Record")
        }
        OutlinedButton(onClick = { controller.startTimedEvent(key) }) { Text("Start timed") }
        OutlinedButton(onClick = { controller.endTimedEvent(key, segmentation) }) { Text("End timed") }
    }
}

@Composable
private fun ViewsSection(controller: SampleController) = Section("Views") {
    var name by remember { mutableStateOf(Examples.VIEW_NAME) }
    var segmentation by remember { mutableStateOf(Examples.VIEW_SEGMENTATION) }
    Field("Name", name) { name = it }
    Field("Segmentation (key=value, ...)", segmentation) { segmentation = it }
    Actions {
        Button(onClick = { controller.startView(name, segmentation) }) { Text("Start") }
        OutlinedButton(onClick = { controller.stopView(name) }) { Text("Stop") }
    }
}

@Composable
private fun CrashesSection(controller: SampleController) = Section("Crashes") {
    var breadcrumb by remember { mutableStateOf(Examples.BREADCRUMB) }
    Field("Breadcrumb", breadcrumb) { breadcrumb = it }
    Actions {
        OutlinedButton(onClick = { controller.addBreadcrumb(breadcrumb) }) { Text("Leave breadcrumb") }
        Button(onClick = controller::recordHandledException) { Text("Record handled exception") }
        DangerButton("Crash the app") { controller.crash() }
        if (nativeCrash != null) {
            DangerButton("Crash natively") { controller.crashNatively() }
        }
    }
}

@Composable
private fun UserProfileSection(controller: SampleController) = Section("User profile") {
    var name by remember { mutableStateOf(Examples.PROFILE_NAME) }
    var email by remember { mutableStateOf(Examples.PROFILE_EMAIL) }
    var custom by remember { mutableStateOf(Examples.PROFILE_CUSTOM) }
    var counter by remember { mutableStateOf(Examples.PROFILE_COUNTER) }
    Field("Name", name) { name = it }
    Field("Email", email) { email = it }
    Field("Custom properties (key=value, ...)", custom) { custom = it }
    Field("Counter property", counter) { counter = it }
    Actions {
        Button(onClick = { controller.saveUserProfile(name, email, custom) }) { Text("Save profile") }
        OutlinedButton(onClick = { controller.incrementProfileCounter(counter) }) { Text("Increment counter") }
    }
}

@Composable
private fun ConsentSection(controller: SampleController) = Section("Consent") {
    val consents by controller.consents.collectAsState()
    Actions {
        Button(onClick = controller::giveAllConsent) { Text("Give all") }
        OutlinedButton(onClick = controller::removeAllConsent) { Text("Remove all") }
    }
    CONSENT_FEATURES.forEach { feature ->
        Toggle(feature, consents[feature] == true) { given -> controller.setConsent(feature, given) }
    }
}

@Composable
private fun RemoteConfigSection(controller: SampleController) = Section("Remote config") {
    val values by controller.remoteConfigValues.collectAsState()
    Actions {
        Button(onClick = controller::downloadRemoteConfig) { Text("Download all") }
    }
    if (values.isEmpty()) {
        Text("No values on the device.", style = MaterialTheme.typography.bodySmall)
    }
    values.forEach { (key, data) -> Text("$key = ${data.value}") }
}

@Composable
private fun DeviceIdSection(controller: SampleController) = Section("Device ID") {
    var id by remember { mutableStateOf(Examples.DEVICE_ID) }
    Field("New device ID", id) { id = it }
    Actions {
        Button(onClick = { controller.changeDeviceIdWithMerge(id) }) { Text("Change, merging") }
        OutlinedButton(onClick = { controller.changeDeviceIdWithoutMerge(id) }) { Text("Change, not merging") }
        OutlinedButton(onClick = controller::enterTemporaryIdMode) { Text("Temporary ID") }
    }
}

@Composable
private fun ApmSection(controller: SampleController) = Section("Performance") {
    var trace by remember { mutableStateOf(Examples.TRACE) }
    var metrics by remember { mutableStateOf(Examples.TRACE_METRICS) }
    var request by remember { mutableStateOf(Examples.NETWORK_REQUEST) }
    var responseCode by remember { mutableStateOf(Examples.RESPONSE_CODE.toString()) }
    Field("Trace", trace) { trace = it }
    Field("Trace metrics (key=whole number, ...)", metrics) { metrics = it }
    Actions {
        Button(onClick = { controller.startTrace(trace) }) { Text("Start trace") }
        OutlinedButton(onClick = { controller.endTrace(trace, metrics) }) { Text("End trace") }
    }
    Field("Network request", request) { request = it }
    Field("Response code", responseCode) { responseCode = it }
    Actions {
        Button(onClick = { controller.recordNetworkTrace(request, responseCode.toIntOrNull() ?: Examples.RESPONSE_CODE) }) {
            Text("Record network trace")
        }
    }
}

@Composable
private fun LocationSection(controller: SampleController) = Section("Location") {
    var countryCode by remember { mutableStateOf(Examples.COUNTRY_CODE) }
    var city by remember { mutableStateOf(Examples.CITY) }
    var gps by remember { mutableStateOf(Examples.GPS) }
    var ip by remember { mutableStateOf("") }
    Field("Country code", countryCode) { countryCode = it }
    Field("City", city) { city = it }
    Field("GPS (latitude,longitude)", gps) { gps = it }
    Field("IP address", ip) { ip = it }
    Actions {
        Button(onClick = { controller.setLocation(countryCode, city, gps, ip) }) { Text("Set") }
        OutlinedButton(onClick = controller::disableLocation) { Text("Disable") }
    }
}

@Composable
private fun RequestQueueSection(controller: SampleController) = Section("Request queue") {
    Actions {
        Button(onClick = controller::sendStoredRequests) { Text("Send stored now") }
        DangerButton("Erase stored") { controller.eraseStoredRequests() }
    }
}

/** The features the consent section lists, by their SDK names. */
private val CONSENT_FEATURES = listOf(
    Countly.CountlyFeatureNames.sessions,
    Countly.CountlyFeatureNames.events,
    Countly.CountlyFeatureNames.views,
    Countly.CountlyFeatureNames.crashes,
    Countly.CountlyFeatureNames.users,
    Countly.CountlyFeatureNames.location,
    Countly.CountlyFeatureNames.push,
    Countly.CountlyFeatureNames.remoteConfig,
    Countly.CountlyFeatureNames.apm,
    Countly.CountlyFeatureNames.metrics,
    Countly.CountlyFeatureNames.attribution,
    Countly.CountlyFeatureNames.feedback,
    Countly.CountlyFeatureNames.starRating,
)

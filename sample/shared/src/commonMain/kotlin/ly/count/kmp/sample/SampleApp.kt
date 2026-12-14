// The sample's screen, shared by the Android, desktop and iOS apps: the SDK's state at the top, the
// setup form, a section per SDK feature, and the activity panel with the SDK's log.
package ly.count.kmp.sample

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ly.count.kmp.sdk.ModuleLog

/** The whole sample screen. [platformControls] holds what only one platform offers, shown under the setup form. */
@Composable
fun SampleApp(controller: SampleController, store: SettingsStore, platformControls: @Composable ColumnScope.() -> Unit = {}) {
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Countly KMP sample", style = MaterialTheme.typography.headlineSmall)
                StatusSection(controller)
                SetupSection(controller, store, platformControls)
                FeatureSections(controller)
                ActivitySection(controller)
            }
        }
    }
}

@Composable
private fun StatusSection(controller: SampleController) {
    val running by controller.running.collectAsState()
    val sessionRunning by controller.sessionRunning.collectAsState()
    val deviceId by controller.deviceIdState.collectAsState()
    Section("State") {
        Text("SDK: " + if (running) "running" else "not running")
        Text("Session: " + if (sessionRunning) "running" else "not running")
        Text("Device ID: " + (deviceId?.let { "${it.id} (${it.type})" } ?: "-"))
    }
}

@Composable
private fun SetupSection(controller: SampleController, store: SettingsStore, platformControls: @Composable ColumnScope.() -> Unit) {
    val saved = remember { store.load() }
    var serverUrl by remember { mutableStateOf(saved.serverUrl) }
    var appKey by remember { mutableStateOf(saved.appKey) }
    var deviceId by remember { mutableStateOf(saved.deviceId) }
    var requireConsent by remember { mutableStateOf(saved.requireConsent) }
    var loggingEnabled by remember { mutableStateOf(saved.loggingEnabled) }
    var proxy by remember { mutableStateOf(saved.proxy) }
    val settings = SampleSettings(serverUrl, appKey, deviceId, requireConsent, loggingEnabled, proxy)
    val problems = validate(settings)

    Section("Setup") {
        Field("Server URL", serverUrl) { serverUrl = it }
        Field("App key", appKey) { appKey = it }
        Field("Device ID (blank: the SDK makes one)", deviceId) { deviceId = it }
        Toggle("Require consent", requireConsent) { requireConsent = it }
        Toggle("Log to the console", loggingEnabled) { loggingEnabled = it }
        Field("Proxy (blank: none)", proxy) { proxy = it }
        platformControls()
        problems.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
        Actions {
            Button(enabled = problems.isEmpty(), onClick = {
                store.save(settings)
                controller.start(settings)
            }) { Text("Start") }
            OutlinedButton(onClick = controller::stop) { Text("Stop") }
            OutlinedButton(onClick = controller::halt) { Text("Halt and erase") }
        }
        Actions {
            Button(onClick = controller::runEveryAction) { Text("Run every action") }
            OutlinedButton(onClick = {
                store.save(store.load().copy(proxy = proxy))
                controller.setProxy(proxy)
            }) { Text("Set proxy") }
        }
    }
}

@Composable
private fun ActivitySection(controller: SampleController) {
    val lines by controller.log.lines.collectAsState()
    Section("Activity") {
        Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            //newest first, so the latest action is in view
            lines.asReversed().forEach { line ->
                Text(
                    text = "${line.level.name.first()} ${line.message}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = when (line.level) {
                        ModuleLog.LogLevel.Error -> MaterialTheme.colorScheme.error
                        ModuleLog.LogLevel.Warning -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
    }
}

/** A titled card holding one part of the screen. */
@Composable
internal fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

/** A row of buttons that wraps on narrow screens. */
@Composable
internal fun Actions(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        content()
    }
}

/** A one-line text field filling the width. */
@Composable
internal fun Field(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(value, onValueChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)
}

/** A labelled switch, for the platform controls too. */
@Composable
fun Toggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Switch(checked, onCheckedChange)
    }
}

/** A button for an action that ends or erases something. */
@Composable
internal fun DangerButton(label: String, onClick: () -> Unit) {
    Button(onClick, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text(label) }
}

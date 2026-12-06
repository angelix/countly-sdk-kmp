// The Kotlin samples of README.md and the JVM guide that use the JVM's settings, each as the documentation shows it, so
// the JVM test compilation checks them against the SDK's API. Nothing calls them; DocumentationSnippetsTest checks that
// every Kotlin block of the documentation is in a ReadmeSamples file.
@file:Suppress("unused")

package ly.count.kmp.sdk

/** Shown in README.md and docs/getting-started-jvm.md. */
private fun jvmQuickStartSample() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
        .setStorageDirectory(System.getProperty("user.home") + "/.example-app/countly")
        .setApplicationVersion("1.4.0")
    val countly = Countly.sharedInstance().init(config)

    countly.sessions().beginSession()
    // ... the app is in use
    countly.sessions().endSession()
}

/** Shown in docs/getting-started-jvm.md. */
private fun jvmSessionsFollowTheAppSample() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
        .setStorageDirectory(System.getProperty("user.home") + "/.example-app/countly")
        .disableManualSessionControl()
    val countly = Countly.sharedInstance().init(config)

    countly.onStart()
    // ... the app is in use
    countly.onStop()
}

/** Shown in docs/getting-started-jvm.md. */
private fun jvmMetricProviderSample() {
    val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
        .setMetricProvider(object : MetricProvider {
            override fun getDevice(): String = "Example Workstation"
            override fun getManufacturer(): String = "Example Computers"
        })
    Countly.sharedInstance().init(config)
}

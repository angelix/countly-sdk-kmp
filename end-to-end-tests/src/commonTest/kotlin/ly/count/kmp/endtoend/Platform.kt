// What the end-to-end tests need from the platform they run on.
package ly.count.kmp.endtoend

import ly.count.kmp.sdk.CountlyConfig

/** The URL of the Countly server the tests run against. */
expect val countlyServerUrl: String

/** A config for the app [appKey] at [serverUrl] that keeps the SDK's data apart from that of other app keys and apps. */
expect fun platformConfig(appKey: String, serverUrl: String): CountlyConfig

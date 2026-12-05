// A screen of the app as the SDK's lifecycle hooks see it: on Android an Activity, by its class name.
package ly.count.kmp.sdk

/** A screen of the app: [name] is its full name, such as an Activity's class name, and [shortName] its short one. */
internal class AppScreen(val name: String, val shortName: String)

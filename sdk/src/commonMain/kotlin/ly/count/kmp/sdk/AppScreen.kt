// A screen of the app as the SDK's lifecycle hooks see it: on Android an Activity, by its class name, and on iOS a
// view controller, by the name of its view.
package ly.count.kmp.sdk

/**
 * A screen of the app: [name] is its full name, such as an Activity's class name, and [shortName] its short one.
 * [orientation] is the orientation the screen is shown in, [ModuleViews.ORIENTATION_PORTRAIT] or
 * [ModuleViews.ORIENTATION_LANDSCAPE], or null when it is not known.
 */
internal open class AppScreen(val name: String, val shortName: String, open val orientation: Int? = null) {
    /** Whether [other] stands for the same screen of the app as this one. */
    open fun sameScreenAs(other: AppScreen): Boolean = this === other

    /** Whether [exclusion], an entry of the app's exclusions from automatic view tracking, names this screen. */
    open fun isExcludedBy(exclusion: String): Boolean = name == exclusion
}

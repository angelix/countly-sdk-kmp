// What init asks of the platform's lifecycle: to start reporting it to the lifecycle dispatcher, whether the app is
// in the foreground when the dispatcher can not tell, and which screen the modules start from; and what the views
// ask of it: whether it names the app's screens, to start naming them, and the orientation the app is shown in.
package ly.count.kmp.sdk

/**
 * Starts the platform's lifecycle reports to [CountlyLifecycleDispatcher], once per process; later calls change
 * nothing. Android reports through the Application, so only when [context] has it; iOS through the system's
 * notifications; the JVM has no lifecycle of its own and makes sure the SDK's state is written when it exits.
 *
 * @return whether the reports reach the instance being initialised, which then ignores the app's own calls
 */
internal expect fun startPlatformLifecycle(context: PlatformContext, L: ModuleLog): Boolean

/** Whether the platform knows the app to be at least started; asked when the dispatcher's count is not exact. */
internal expect fun appAtLeastStarted(): Boolean

/** The screen in front when the app initialises the SDK, as the platform holds it: an Activity on Android. */
internal expect class InitialScreen

/**
 * The screen the modules start from at init: on Android the initial activity [config] gives, else the activity the
 * lifecycle last reported, unless it is finishing. Clears the initial screen from [config], so that no later init
 * starts from it.
 */
internal expect fun takeInitialScreen(config: CountlyConfig): AppScreen?

/**
 * Whether the platform's lifecycle names the app's screens, as Android's activities and iOS's view controllers;
 * automatic view tracking needs it.
 */
internal expect val platformNamesScreens: Boolean

/**
 * Has the platform name the app's screens for one more instance. The views module asks for it as it starts recording
 * views of them, and tells with [stopNamingScreens] when it stops. Android names its activities with the lifecycle it
 * reports anyway; iOS hears of the view controllers that appear while an instance asked, and reports the screen in
 * front at each call.
 */
internal expect fun startNamingScreens()

/** Tells the platform that an instance that had it name the app's screens records no views of them from here on. */
internal expect fun stopNamingScreens()

/**
 * Whether the platform reports the app as started before it knows the screen in front, as iOS does when the app
 * becomes active before a view controller appeared. A start without a screen is then no screen of the app, and the
 * screen is reported when it appears. A start with a screen carries the one that appeared last, which may be shown
 * with or over the screen in view.
 */
internal expect val appStartsBeforeItsScreens: Boolean

/** Whether sessions are manual unless the app chooses otherwise: on the JVM, where nothing reports the app's foreground. */
internal expect val manualSessionsByDefault: Boolean

/**
 * Whether the platform restricts an app's work while it is not in front, as Android and iOS do; the SDK then sends only
 * what can not wait. On the JVM an app works the same in front or not.
 */
internal expect val backgroundWorkIsRestricted: Boolean

/**
 * The orientation the app is shown in now through [context], [ModuleViews.ORIENTATION_PORTRAIT] or
 * [ModuleViews.ORIENTATION_LANDSCAPE]; null when the platform reports none.
 */
internal expect fun currentOrientation(context: PlatformContext): Int?

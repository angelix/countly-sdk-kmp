// What init asks of the platform's lifecycle: to start reporting it to the lifecycle dispatcher, whether the app is
// in the foreground when the dispatcher can not tell, and which screen the modules start from.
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

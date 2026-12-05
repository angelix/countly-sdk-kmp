// What init learns about the app from its platform: which of the app's contexts it uses, the context the SDK
// instance keeps, and whether the app runs as a production build, for the setting that keeps console logging off
// in production.
package ly.count.kmp.sdk

/** Logs which of the app's contexts init uses: on Android the Context the app gave, or else its Application. */
internal expect fun logProvidedContext(context: PlatformContext, L: ModuleLog)

/**
 * The context the SDK instance keeps: on Android the application's Context, so that no Activity is kept, after a
 * warning when the app gave no Application; [context] itself on the other platforms.
 */
internal expect fun instanceContext(context: PlatformContext, L: ModuleLog): PlatformContext

/**
 * Whether the app runs as a production build: on Android an app that is not debuggable, on iOS an SDK binary built
 * for release. Null on the JVM, which has no build type to tell.
 */
internal expect fun isProductionBuild(context: PlatformContext): Boolean?

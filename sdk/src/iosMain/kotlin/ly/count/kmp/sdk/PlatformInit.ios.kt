// On iOS the SDK finds what it needs without a context from the app, and tells a production build by the SDK's
// binary being built for release.
package ly.count.kmp.sdk

import kotlin.experimental.ExperimentalNativeApi

internal actual fun logProvidedContext(context: PlatformContext, L: ModuleLog) {
}

internal actual fun instanceContext(context: PlatformContext, L: ModuleLog): PlatformContext = context

@OptIn(ExperimentalNativeApi::class)
internal actual fun isProductionBuild(context: PlatformContext): Boolean? = !Platform.isDebugBinary

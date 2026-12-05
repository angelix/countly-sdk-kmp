// On Android init uses the Context or the Application the app gave, keeps the application's Context, and tells a
// production build by the app not being debuggable.
package ly.count.kmp.sdk

import android.content.Context
import android.content.pm.ApplicationInfo

internal actual fun logProvidedContext(context: PlatformContext, L: ModuleLog) {
    if (context.explicitContext == null) {
        L.d("[Init] No explicit context provided. Using context from the provided application class")
    } else {
        L.d("[Init] Using explicitly provided context")
    }
}

internal actual fun instanceContext(context: PlatformContext, L: ModuleLog): PlatformContext {
    if (context.application == null) {
        L.w("[Init] Initialising the SDK without providing the application class. Some functionality will not work.")
    }

    if (L.logEnabled()) {
        L.i("[Init] Checking init parameters")
        val contextClass = context.context.javaClass
        var contextText = "[Init] Provided Context [${contextClass.simpleName}]"
        contextClass.superclass?.let { contextText += ", it's superclass: [${it.simpleName}]" }
        L.i(contextText)
    }

    //a Context that is not attached to the app yet has no application Context, it is then kept as it is
    val applicationContext: Context = context.context.applicationContext ?: context.context
    return PlatformContext(applicationContext, context.application)
}

internal actual fun isProductionBuild(context: PlatformContext): Boolean? =
    try {
        (context.context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0
    } catch (t: Throwable) {
        //the app's info can not be read, so it is not known to be debuggable
        true
    }

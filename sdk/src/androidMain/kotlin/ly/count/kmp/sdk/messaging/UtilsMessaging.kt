// Calls by name into the classes of the push providers. The SDK depends on neither Firebase nor Huawei's push kit:
// it finds out which of them the app has, and asks Huawei's for a token, through these. Ported from the Countly
// Android SDK's UtilsMessaging.
package ly.count.kmp.sdk.messaging

import ly.count.kmp.sdk.ModuleLog

/**
 * Utility class
 */
internal object UtilsMessaging {
    /**
     * Check whether class exists in default class loader. The class is not initialised: whether a provider's class is
     * there is asked on the app's own thread, where a class that fails to load would end the app.
     *
     * @param cls Class name to check
     * @return true if class exists, false otherwise
     */
    fun reflectiveClassExists(cls: String, L: ModuleLog): Boolean =
        try {
            Class.forName(cls, false, UtilsMessaging::class.java.classLoader)
            true
        } catch (e: ClassNotFoundException) {
            L.d("Class $cls not found")
            false
        }

    /**
     * Reflective method call encapsulation. The method is looked up by the classes of [args].
     *
     * @param className class to call method in
     * @param instance instance to call on, null for static methods
     * @param methodName method name
     * @param args optional arguments to pass to that method
     * @return null in case of failure, method result otherwise
     */
    fun reflectiveCall(className: String, instance: Any?, methodName: String, L: ModuleLog, vararg args: Any): Any? =
        call(className, instance, methodName, L, args.map { it.javaClass }, args.toList())

    /**
     * Reflective method call encapsulation. The method is looked up by the parameter types given with [args].
     *
     * @param className class to call method in
     * @param instance instance to call on, null for static methods
     * @param methodName method name
     * @param args optional arguments to pass to that method, each with the type of its parameter
     * @return null in case of failure, method result otherwise
     */
    fun reflectiveCallStrict(className: String, instance: Any?, methodName: String, L: ModuleLog, vararg args: Pair<Any?, Class<*>>): Any? =
        call(className, instance, methodName, L, args.map { it.second }, args.map { it.first })

    private fun call(className: String, instance: Any?, methodName: String, L: ModuleLog, types: List<Class<*>>, args: List<Any?>): Any? =
        try {
            L.d("cls $className, inst $instance")
            val cls = instance?.javaClass ?: Class.forName(className)
            val method = cls.getDeclaredMethod(methodName, *types.toTypedArray())
            method.invoke(instance, *args.toTypedArray())
        } catch (e: Throwable) {
            //not only what reflection reports: a class that fails to load ends in an Error, and the push code makes
            //this call on a thread of its own, where whatever got out would end the app
            L.w("Cannot call $methodName of $className", e)
            null
        }
}

// Tests for the calls the push code makes by name into the push providers' classes, which the SDK does not depend
// on: finding out whether a class is there, and calling a static or an instance method of it, with the parameter
// types of the arguments or with the ones given. A call that cannot be made gives null.
package ly.count.kmp.sdk.messaging

import ly.count.kmp.sdk.ModuleLog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The class the tests call into by name. */
class ReflectionTarget {
    fun greet(name: String): String = "hello $name"

    fun describe(value: CharSequence, count: Number): String = "$value x$count"

    fun failing(): String = throw IllegalStateException("fails")

    @Suppress("unused")
    private fun hidden(): String = "hidden"

    companion object {
        @JvmStatic
        fun create(): ReflectionTarget = ReflectionTarget()

        @JvmStatic
        fun twice(text: String): String = text + text
    }
}

/** A class that can not be loaded: its initialisation fails, as a push kit's can on a device it was not made for. */
class ReflectionTargetThatFailsToLoad {
    companion object {
        @JvmStatic
        val value: String = error("this class can not be loaded")
    }
}

class UtilsMessagingTest {
    private val log = ModuleLog()
    private val target = "ly.count.kmp.sdk.messaging.ReflectionTarget"

    @Test
    fun reflectiveClassExists_presentAndAbsent() {
        assertTrue(UtilsMessaging.reflectiveClassExists(target, log))
        assertFalse(UtilsMessaging.reflectiveClassExists("ly.count.kmp.sdk.messaging.NoSuchClass", log))
    }

    /** Asking whether a provider's class is there does not run the class: one that fails to load is still there. */
    @Test
    fun reflectiveClassExists_ofAClassThatFailsToLoad_isTrueAndDoesNotLoadIt() {
        assertTrue(UtilsMessaging.reflectiveClassExists(ReflectionTargetThatFailsToLoad::class.java.name, log))
    }

    @Test
    fun reflectiveCall_staticAndInstanceMethods() {
        val instance = UtilsMessaging.reflectiveCall(target, null, "create", log)
        assertIs<ReflectionTarget>(instance)

        assertEquals("abab", UtilsMessaging.reflectiveCall(target, null, "twice", log, "ab"))
        assertEquals("hello you", UtilsMessaging.reflectiveCall(target, instance, "greet", log, "you"))
    }

    @Test
    fun reflectiveCall_missingMethod_returnsNull() {
        assertNull(UtilsMessaging.reflectiveCall(target, null, "noSuchMethod", log))
        assertNull(UtilsMessaging.reflectiveCall(target, ReflectionTarget(), "greet", log))
    }

    @Test
    fun reflectiveCall_missingClass_returnsNull() {
        assertNull(UtilsMessaging.reflectiveCall("ly.count.kmp.sdk.messaging.NoSuchClass", null, "create", log))
    }

    @Test
    fun reflectiveCall_ofAMethodThatIsPrivateOrThrows_returnsNull() {
        assertNull(UtilsMessaging.reflectiveCall(target, ReflectionTarget(), "hidden", log))
        assertNull(UtilsMessaging.reflectiveCall(target, ReflectionTarget(), "failing", log))
    }

    /** The call is made on a thread of the push code's own, where an error that got out would end the app. */
    @Test
    fun reflectiveCall_ofAnInstanceMethodWithoutAnInstance_returnsNull() {
        assertNull(UtilsMessaging.reflectiveCall(target, null, "greet", log, "you"))
    }

    @Test
    fun reflectiveCall_intoAClassThatFailsToLoad_returnsNull() {
        assertNull(UtilsMessaging.reflectiveCall(ReflectionTargetThatFailsToLoad::class.java.name, null, "getValue", log))
    }

    /** The types of the arguments are not always the method's: here they are a String and an Integer. */
    @Test
    fun reflectiveCallStrict_usesTheGivenParameterTypes() {
        val instance = ReflectionTarget()
        assertNull(UtilsMessaging.reflectiveCall(target, instance, "describe", log, "a", 2))

        assertEquals("a x2", UtilsMessaging.reflectiveCallStrict(target, instance, "describe", log, "a" to CharSequence::class.java, 2 to Number::class.java))
        assertEquals("abab", UtilsMessaging.reflectiveCallStrict(target, null, "twice", log, "ab" to String::class.java))
    }

    @Test
    fun reflectiveCallStrict_missingMethod_returnsNull() {
        assertNull(UtilsMessaging.reflectiveCallStrict(target, ReflectionTarget(), "describe", log, "a" to String::class.java, 2 to Number::class.java))
    }
}

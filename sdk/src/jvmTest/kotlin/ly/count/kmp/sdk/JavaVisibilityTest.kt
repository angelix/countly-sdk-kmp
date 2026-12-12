// Tests what Java sees of the API. Java code written for the Countly Android SDK knows the functions that take an
// array of names and the ones that take a callback, and a null it passes to one of them has to mean that function:
// the forms that take a list and the suspend functions, which Kotlin and Swift call, are hidden from Java.
package ly.count.kmp.sdk

import java.io.File
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JavaVisibilityTest {
    /** Whether [listForm] has the parameters of [arrayForm], with a list where that one has an array of strings. */
    private fun isListFormOf(listForm: Method, arrayForm: Method): Boolean {
        val listTypes = listForm.parameterTypes
        val arrayTypes = arrayForm.parameterTypes
        return listForm.name == arrayForm.name &&
            listTypes.size == arrayTypes.size &&
            listTypes.any { it == List::class.java } &&
            listTypes.indices.all { listTypes[it] == arrayTypes[it] || (listTypes[it] == List::class.java && arrayTypes[it] == Array<String>::class.java) }
    }

    @Test
    fun everyListFormBesideAnArrayForm_isHiddenFromJava() {
        val listForms = listOf(ModuleConsent.Consent::class.java, ModuleRemoteConfig.RemoteConfig::class.java, CountlyConfig::class.java)
            .flatMap { type ->
                val public = type.declaredMethods.filter { Modifier.isPublic(it.modifiers) }
                public.filter { candidate -> public.any { isListFormOf(candidate, it) } }
            }

        assertEquals(14, listForms.size, "the list forms: $listForms")
        assertEquals(emptyList(), listForms.filterNot { it.isSynthetic }.map { it.declaringClass.simpleName + "." + it.name })
    }

    /** The JVM API dump lists what Java could call: every suspend function in it is marked as hidden from Java. */
    @Test
    fun everySuspendFunction_isHiddenFromJava() {
        val suspendFunctions = File(repositoryRoot, "sdk/api/jvm/sdk.api").readLines()
            .filter { "Lkotlin/coroutines/Continuation;)" in it }

        assertTrue(suspendFunctions.isNotEmpty(), "the API has suspend functions")
        assertEquals(emptyList(), suspendFunctions.filterNot { " synthetic " in it }.map { it.trim() })
    }
}

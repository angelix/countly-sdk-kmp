// Checks that the breadcrumbs a crash report copies on the crashing thread are whole while the app adds breadcrumbs on
// another: the copy never fails and never holds a breadcrumb that was not added.
package ly.count.kmp.sdk

import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals

class BreadcrumbHelperConcurrencyTest {
    @Test
    fun breadcrumbsCopiedWhileBreadcrumbsAreAdded_areWhole() {
        val helper = BreadcrumbHelper(ModuleLog())
        val adding = AtomicBoolean(true)
        val adder = thread {
            var i = 0
            while (adding.get()) {
                helper.addBreadcrumb("b${i++ % 10}", 10, 3)
            }
        }

        val failures = mutableListOf<String>()
        try {
            repeat(200_000) {
                try {
                    val copy = ArrayList(helper.getBreadcrumbs())
                    if (copy.any { it == null || !it.startsWith("b") } || copy.size > 3) {
                        failures += copy.toString()
                    }
                } catch (e: Exception) {
                    failures += e.toString()
                }
            }
        } finally {
            adding.set(false)
            adder.join()
        }

        assertEquals(emptyList(), failures.distinct().take(5))
    }
}

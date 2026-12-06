// Tests for the breadcrumbs a crash report carries: each breadcrumb cut to the value size limit, the oldest dropped
// once the count limit is reached, and an empty one refused. Ported from the Countly Android SDK's
// BreadcrumbHelperTests.
package ly.count.kmp.sdk

import kotlin.test.Test
import kotlin.test.assertEquals

class BreadcrumbHelperTests {
    /**
     * "addBreadcrumb"
     * should add a breadcrumb to the breadcrumb list.
     */
    @Test
    fun addBreadcrumb() {
        val breadcrumbHelper = BreadcrumbHelper(ModuleLog())
        breadcrumbHelper.addBreadcrumb("test", 10, 5)
        assertEquals(listOf("test"), breadcrumbHelper.getBreadcrumbs())
    }

    /**
     * "addBreadcrumb" with empty string
     * should not add an empty string to the breadcrumb list, and logs that as an error.
     */
    @Test
    fun addBreadcrumb_emptyString() {
        val log = LogRecorder()
        val breadcrumbHelper = BreadcrumbHelper(ModuleLog().apply { SetListener(log) })
        breadcrumbHelper.addBreadcrumb("", 10, 5)
        assertEquals(emptyList(), breadcrumbHelper.getBreadcrumbs())
        assertEquals(listOf("[BreadcrumbHelper] addBreadcrumb, Can't add a null or empty crash breadcrumb"), log.messages(ModuleLog.LogLevel.Error))
    }

    /**
     * "addBreadcrumb" with a string that exceeds the character limit
     * should add the string to the breadcrumb list, but only the first n characters.
     */
    @Test
    fun addBreadcrumb_exceedsCharacterLimit() {
        val breadcrumbHelper = BreadcrumbHelper(ModuleLog())
        breadcrumbHelper.addBreadcrumb("Test", 2, 5)
        assertEquals(listOf("Te"), breadcrumbHelper.getBreadcrumbs())
    }

    /**
     * "addBreadcrumb" with a string that exceeds the breadcrumb limit
     * should add the string to the breadcrumb list, but first remove the oldest breadcrumb.
     */
    @Test
    fun addBreadcrumb_exceedsLimit() {
        val breadcrumbHelper = BreadcrumbHelper(ModuleLog())
        breadcrumbHelper.addBreadcrumb("Test", 3, 2)
        assertEquals(listOf("Tes"), breadcrumbHelper.getBreadcrumbs())
        breadcrumbHelper.addBreadcrumb("Doggy", 3, 2)
        assertEquals(listOf("Tes", "Dog"), breadcrumbHelper.getBreadcrumbs())
        breadcrumbHelper.addBreadcrumb("Geralt", 3, 2)
        assertEquals(listOf("Dog", "Ger"), breadcrumbHelper.getBreadcrumbs())
    }

    /**
     * "addBreadcrumb" with a breadcrumb limit lowered since the last one
     * should keep only as many of the latest breadcrumbs as the lowered limit allows.
     */
    @Test
    fun addBreadcrumb_loweredLimit() {
        val breadcrumbHelper = BreadcrumbHelper(ModuleLog())
        for (breadcrumb in listOf("a", "b", "c", "d")) {
            breadcrumbHelper.addBreadcrumb(breadcrumb, 3, 4)
        }
        breadcrumbHelper.addBreadcrumb("e", 3, 2)
        assertEquals(listOf("d", "e"), breadcrumbHelper.getBreadcrumbs())
    }

    /**
     * "clearBreadcrumbs"
     * should clear the breadcrumb list.
     */
    @Test
    fun clearBreadcrumbs() {
        val breadcrumbHelper = BreadcrumbHelper(ModuleLog())
        breadcrumbHelper.addBreadcrumb("Test", 3, 2)
        assertEquals(listOf("Tes"), breadcrumbHelper.getBreadcrumbs())
        breadcrumbHelper.clearBreadcrumbs()
        assertEquals(emptyList(), breadcrumbHelper.getBreadcrumbs())
    }
}

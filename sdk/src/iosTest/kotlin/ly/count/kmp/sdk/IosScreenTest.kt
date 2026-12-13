// Tests how an iOS view controller becomes a screen: the name its automatic view gets, in the order of the Countly
// iOS SDK, and what excludes it from automatic view tracking, which is its name, its class or a class above its own.
package ly.count.kmp.sdk

import platform.UIKit.UILabel
import platform.UIKit.UINavigationController
import platform.UIKit.UIViewController
import platform.UIKit.navigationItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class NavigationOfTheApp : UINavigationController(nibName = null, bundle = null)

class IosScreenTest {
    private fun controller(title: String? = null): UIViewController =
        UIViewController(nibName = null, bundle = null).also { it.title = title }

    private fun label(text: String): UILabel = UILabel().also { it.text = text }

    @Test
    fun aTitle_namesTheView() {
        val controller = controller(title = "Checkout")
        controller.navigationItem.titleView = label("From the label")

        assertEquals("Checkout", viewNameOf(controller))
    }

    @Test
    fun withoutATitle_theTextOfALabelAsTitleView_namesTheView() {
        val controller = controller()
        controller.navigationItem.title = "From the item"
        controller.navigationItem.titleView = label("From the label")

        assertEquals("From the label", viewNameOf(controller))
    }

    @Test
    fun withoutATitleAndALabel_theNavigationItemsTitle_namesTheView() {
        val controller = controller()
        controller.navigationItem.title = "From the item"

        assertEquals("From the item", viewNameOf(controller))
    }

    @Test
    fun withNothingElse_theClass_namesTheView() {
        assertEquals("UIViewController", viewNameOf(controller()))
    }

    @Test
    fun aScreen_isExcludedByItsName_itsClassAndAClassAboveIt() {
        val navigation = NavigationOfTheApp()
        navigation.title = "Shop"
        val screen = screenOf(navigation)

        assertEquals("Shop", screen.name)
        assertTrue(screen.isExcludedBy("Shop"))
        assertTrue(screen.isExcludedBy(viewNameOf(NavigationOfTheApp())), "its class name excludes it")
        assertTrue(screen.isExcludedBy("UINavigationController"))
        assertTrue(screen.isExcludedBy("UIViewController"))
        assertFalse(screen.isExcludedBy("UITabBarController"))
        assertFalse(screen.isExcludedBy("Sho"))
    }

    @Test
    fun aContainerOfTheApp_isExcludedByDefault() {
        assertTrue(screenOf(NavigationOfTheApp()).excludedByDefault)
        assertTrue(screenOf(UINavigationController(nibName = null, bundle = null)).excludedByDefault)
    }

    @Test
    fun aScreenOfTheApp_isNotExcludedByDefault() {
        assertFalse(screenOf(controller(title = "Checkout")).excludedByDefault)
        assertFalse(screenOf(controller()).excludedByDefault)
    }

    /** A controller that is named after an excluded class is excluded as that class is, as the iOS SDK has it. */
    @Test
    fun aScreenNamedAsAnExcludedClass_isExcludedByDefault() {
        assertTrue(screenOf(controller(title = "UIAlertController")).excludedByDefault)
    }

    @Test
    fun theDefaultExclusions_areTheIosSdksListAndTheControllersOfTheKeyboard() {
        assertEquals(39, iosSdkViewTrackingExclusions.size)
        assertTrue("UINavigationController" in iosSdkViewTrackingExclusions)
        assertTrue("UIKeyCommandDiscoverabilityHUDViewController" in iosSdkViewTrackingExclusions)
        assertEquals(iosSdkViewTrackingExclusions + keyboardViewTrackingExclusions, defaultViewTrackingExclusions)
        assertEquals(defaultViewTrackingExclusions.size, defaultViewTrackingExclusions.toSet().size)
    }

    /**
     * A text field that takes the focus has controllers of the system's keyboard appear that the iOS SDK's list
     * lacks. Left in, the keyboard would end the view of the app's screen.
     */
    @Test
    fun theControllersOfTheKeyboard_areExcludedByDefault() {
        val controllersOfTheKeyboard = listOf(
            "_UICursorAccessoryViewController",
            "UISystemKeyboardDockController",
            "UIPredictionViewController",
            "_UISceneHostingViewController",
        )
        for (name in controllersOfTheKeyboard) {
            assertTrue(IosScreen(name, listOf(name, "UIViewController", "UIResponder", "NSObject")).excludedByDefault, name)
        }
    }

    @Test
    fun twoScreensOfOneName_areTheSameScreen() {
        val first = screenOf(controller(title = "Checkout"))

        assertTrue(first.sameScreenAs(screenOf(controller(title = "Checkout"))))
        assertFalse(first.sameScreenAs(screenOf(controller(title = "Cart"))))
    }

    @Test
    fun theExclusionSetter_keepsTheNames() {
        val config = CountlyConfig().setAutomaticViewTrackingExclusions(listOf("Checkout", "SettingsViewController"))

        assertEquals(listOf("Checkout", "SettingsViewController"), config.automaticViewTrackingExceptions?.toList())
    }

    @Test
    fun aScreenOfAnotherPlatform_isExcludedByItsNameOnly() {
        val screen = AppScreen("ly.count.app.CartActivity", "CartActivity")

        assertTrue(screen.isExcludedBy("ly.count.app.CartActivity"))
        assertFalse(screen.isExcludedBy("CartActivity"))
    }
}

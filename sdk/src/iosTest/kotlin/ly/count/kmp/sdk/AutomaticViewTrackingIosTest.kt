// Tests for automatic view tracking on iOS, where the view controllers name the screens: a controller that appears
// while the app is active starts a view under the name of its view and ends the view before it, unless the iOS SDK
// always leaves it out or the app excluded it; the app entering the background ends the view and its return starts
// it again; a controller that appeared before the app became active starts its view as the app becomes active; the
// tracking starts from the controller in front, for an instance that starts it later and when the server turns it
// on; and a page sheet that goes away brings back the view of the controller that presented it.
//
// The tests call viewDidAppear and viewDidDisappear on the controllers themselves, as UIKit does, and post the
// system's notifications for the app becoming active and entering the background. The bridge's foreground state and
// the screen in front are process-wide: each test sends the app back and forgets the screen.
package ly.count.kmp.sdk

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.autoreleasepool
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import ly.count.kmp.sdk.ModuleViewsTests.Companion.viewTimeline
import ly.count.kmp.sdk.internal.uikit.CLYTopOf
import platform.Foundation.NSDate
import platform.Foundation.NSHashTable
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSRunLoop
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIModalPresentationPageSheet
import platform.UIKit.UINavigationController
import platform.UIKit.UITabBarController
import platform.UIKit.UIViewController
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A screen of the app of a class of its own. */
private class PaymentScreen : UIViewController(nibName = null, bundle = null)

/** A controller that answers as UIKit has a page sheet answer while it appears: being presented, by [presenter]. */
private class PresentedPageSheet(var presenter: UIViewController?) : UIViewController(nibName = null, bundle = null) {
    override fun isBeingPresented(): Boolean = true

    override fun presentingViewController(): UIViewController? = presenter
}

/** A controller that answers as one that presents [presented]. */
private class PresentingController(private val presented: UIViewController) : UIViewController(nibName = null, bundle = null) {
    override fun presentedViewController(): UIViewController? = presented
}

class AutomaticViewTrackingIosTest {
    private val clock = TestClock(1_700_000_000_000L)
    private val replaceMethods = IosAutomaticViews.replaceMethods
    private val frontScreenReader = IosAutomaticViews.frontScreenReader

    /** The instances of the running test, halted after it even when it fails. */
    private val instances = mutableListOf<Countly>()

    @BeforeTest
    fun setUp() {
        clock.install()
    }

    @AfterTest
    fun tearDownWhatTheTestLeft() {
        for (countly in instances) {
            if (countly.isInitialized()) {
                countly.halt()
            }
        }
        post(UIApplicationDidEnterBackgroundNotification)
        IosLifecycleBridge.screenInFront = null
        IosAutomaticViews.replaceMethods = replaceMethods
        IosAutomaticViews.frontScreenReader = frontScreenReader
        restoreSystemTime()
    }

    private fun post(name: String?) {
        NSNotificationCenter.defaultCenter.postNotificationName(name!!, null)
    }

    private fun controller(title: String? = null): UIViewController =
        UIViewController(nibName = null, bundle = null).also { it.title = title }

    /** A config that tracks views automatically and queues each event as a request of its own. */
    private fun TestScope.trackingConfig(): CountlyConfig =
        TestUtils.createBaseConfig(testScheduler).enableAutomaticViewTracking().setEventQueueSizeToSend(1)

    private fun init(config: CountlyConfig): Countly = Countly().init(config).also { instances += it }

    /** Has the main queue run what was posted to it: the report of the controller in front as tracking starts. */
    private fun runMainQueue() {
        NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.05))
    }

    /** An instance that tracks views automatically, with the app active. */
    private fun TestScope.trackingInAnActiveApp(): Countly {
        val countly = init(trackingConfig())
        post(UIApplicationDidBecomeActiveNotification)
        return countly
    }

    @Test
    fun aControllerThatAppears_startsAViewOfItsName() = runCountlyTest {
        val countly = trackingInAnActiveApp()

        controller("Checkout").viewDidAppear(false)

        assertEquals(listOf("+Checkout"), viewTimeline(countly))
    }

    @Test
    fun aSecondController_endsTheFirstViewAndStartsItsOwn() = runCountlyTest {
        val countly = trackingInAnActiveApp()

        controller("Cart").viewDidAppear(false)
        clock.advanceBy(1000)
        controller("Checkout").viewDidAppear(true)

        assertEquals(listOf("+Cart", "-Cart=1", "+Checkout"), viewTimeline(countly))
    }

    @Test
    fun aControllerOfTheNameOfTheViewThatRuns_startsNoSecondView() = runCountlyTest {
        val countly = trackingInAnActiveApp()

        controller("Cart").viewDidAppear(false)
        clock.advanceBy(1000)
        controller("Cart").viewDidAppear(false)

        assertEquals(listOf("+Cart"), viewTimeline(countly))
    }

    @Test
    fun aControllerThatAppearsAgainAfterAnother_startsItsViewAgain() = runCountlyTest {
        val countly = trackingInAnActiveApp()
        val cart = controller("Cart")

        cart.viewDidAppear(false)
        clock.advanceBy(1000)
        controller("Checkout").viewDidAppear(false)
        clock.advanceBy(2000)
        cart.viewDidAppear(false)

        assertEquals(listOf("+Cart", "-Cart=1", "+Checkout", "-Checkout=2", "+Cart"), viewTimeline(countly))
    }

    @Test
    fun aContainer_startsNoView_andLeavesTheRunningViewOn() = runCountlyTest {
        val countly = trackingInAnActiveApp()
        val cart = controller("Cart")

        cart.viewDidAppear(false)
        UINavigationController(rootViewController = cart).viewDidAppear(false)
        UITabBarController(nibName = null, bundle = null).viewDidAppear(false)

        assertEquals(listOf("+Cart"), viewTimeline(countly))
    }

    @Test
    fun aControllerTheAppExcluded_byNameOrByClass_startsNoView() = runCountlyTest {
        val exclusions = listOf("Secret", viewNameOf(PaymentScreen()))
        val countly = init(trackingConfig().setAutomaticViewTrackingExclusions(exclusions))
        post(UIApplicationDidBecomeActiveNotification)

        controller("Cart").viewDidAppear(false)
        controller("Secret").viewDidAppear(false)
        PaymentScreen().also { it.title = "Payment" }.viewDidAppear(false)

        assertEquals(listOf("+Cart"), viewTimeline(countly))
    }

    /** Kotlin can not extend its own subclass of a UIKit class, so the class above the screen's is UIKit's. */
    @Test
    fun aControllerTheAppExcluded_byAClassAboveItsOwn_startsNoView() = runCountlyTest {
        val excluding = init(trackingConfig().setAutomaticViewTrackingExclusions(listOf("UIViewController")))
        val other = init(trackingConfig())
        post(UIApplicationDidBecomeActiveNotification)

        PaymentScreen().also { it.title = "Payment" }.viewDidAppear(false)

        assertEquals(emptyList(), viewTimeline(excluding))
        assertEquals(listOf("+Payment"), viewTimeline(other))
    }

    @Test
    fun withoutConsentForViews_aControllerStartsNoView() = runCountlyTest {
        val config = trackingConfig().setRequiresConsent(true).setConsentEnabled(listOf(Countly.CountlyFeatureNames.sessions, Countly.CountlyFeatureNames.events))
        val countly = init(config)
        post(UIApplicationDidBecomeActiveNotification)

        controller("Checkout").viewDidAppear(false)

        assertEquals(emptyList(), viewTimeline(countly))
    }

    @Test
    fun withoutAutomaticTracking_aControllerStartsNoView_andNoMethodIsReplaced() = runCountlyTest {
        var replacements = 0
        IosAutomaticViews.replaceMethods = { replacements++ }
        val countly = init(TestUtils.createBaseConfig(testScheduler).setEventQueueSizeToSend(1))
        post(UIApplicationDidBecomeActiveNotification)

        controller("Checkout").viewDidAppear(false)

        assertEquals(0, replacements)
        assertEquals(emptyList(), viewTimeline(countly))
    }

    @Test
    fun twoInstancesThatTrack_eachRecordOneViewForAControllerThatAppearsOnce() = runCountlyTest {
        val first = init(trackingConfig())
        val second = init(trackingConfig())
        post(UIApplicationDidBecomeActiveNotification)

        controller("Checkout").viewDidAppear(false)

        assertEquals(listOf("+Checkout"), viewTimeline(first))
        assertEquals(listOf("+Checkout"), viewTimeline(second))
    }

    @Test
    fun anInstanceThatDoesNotTrack_recordsNoViewNextToOneThatDoes() = runCountlyTest {
        val tracking = init(trackingConfig())
        val other = init(TestUtils.createBaseConfig(testScheduler).setEventQueueSizeToSend(1))
        post(UIApplicationDidBecomeActiveNotification)

        controller("Checkout").viewDidAppear(false)

        assertEquals(listOf("+Checkout"), viewTimeline(tracking))
        assertEquals(emptyList(), viewTimeline(other))
    }

    @Test
    fun theBackgroundEndsTheView_andTheReturnStartsItAgain() = runCountlyTest {
        val countly = trackingInAnActiveApp()

        controller("Cart").viewDidAppear(false)
        clock.advanceBy(2000)
        post(UIApplicationDidEnterBackgroundNotification)
        clock.advanceBy(5000)
        post(UIApplicationDidBecomeActiveNotification)

        assertEquals(listOf("+Cart", "-Cart=2", "+Cart"), viewTimeline(countly))
    }

    /**
     * A controller the app excluded is shown with or over the screen whose view runs, so that view is the one that
     * returns with the app.
     */
    @Test
    fun theReturnOfTheApp_startsTheLastViewAgain_whenAnExcludedControllerAppearedSince() = runCountlyTest {
        val countly = init(trackingConfig().setAutomaticViewTrackingExclusions(listOf("Secret")))
        post(UIApplicationDidBecomeActiveNotification)

        controller("Cart").viewDidAppear(false)
        controller("Secret").viewDidAppear(false)
        clock.advanceBy(2000)
        post(UIApplicationDidEnterBackgroundNotification)
        post(UIApplicationDidBecomeActiveNotification)

        assertEquals(listOf("+Cart", "-Cart=2", "+Cart"), viewTimeline(countly))
    }

    /** At launch the first controller appears before the app is active, and tracking starts from it as well. */
    @Test
    fun aControllerThatAppearsBeforeTheAppIsActive_startsOneViewAsTheAppBecomesActive() = runCountlyTest {
        val home = controller("Home")
        IosAutomaticViews.frontScreenReader = { screenOf(home) }
        val countly = init(trackingConfig())

        home.viewDidAppear(false)
        assertEquals(emptyList(), viewTimeline(countly))
        post(UIApplicationDidBecomeActiveNotification)

        assertEquals(listOf("+Home"), viewTimeline(countly))
    }

    @Test
    fun theAppBecomingActiveBeforeAnyControllerAppeared_startsNoView() = runCountlyTest {
        val countly = trackingInAnActiveApp()

        assertEquals(emptyList(), viewTimeline(countly))
        assertEquals("", countly.moduleViews!!.currentViewName)

        controller("Home").viewDidAppear(false)

        assertEquals(listOf("+Home"), viewTimeline(countly))
    }

    @Test
    fun aControllerThatAppearsInTheBackground_startsItsViewAsTheAppReturns() = runCountlyTest {
        val countly = trackingInAnActiveApp()

        controller("Cart").viewDidAppear(false)
        clock.advanceBy(1000)
        post(UIApplicationDidEnterBackgroundNotification)
        controller("Offer").viewDidAppear(false)
        post(UIApplicationDidBecomeActiveNotification)

        assertEquals(listOf("+Cart", "-Cart=1", "+Offer"), viewTimeline(countly))
    }

    /**
     * An app that starts the SDK with a screen in view: the session begins first, and the view of the controller in
     * front is the first view of that session.
     */
    @Test
    fun anInstanceStartedInAnActiveApp_startsTheViewOfTheControllerInFrontInItsSession() = runCountlyTest {
        init(TestUtils.createBaseConfig(testScheduler))
        post(UIApplicationDidBecomeActiveNotification)
        val cart = controller("Cart")
        IosAutomaticViews.frontScreenReader = { screenOf(cart) }

        val countly = init(trackingConfig())
        runMainQueue()

        val requests = TestUtils.getCurrentRQ(countly)
        val sessionBegan = requests.indexOfFirst { it["begin_session"] == "1" }
        val viewStarted = requests.indexOfFirst { "events" in it }
        assertTrue(sessionBegan in 0 until viewStarted, "the session begins before the view: ${requests.map { it.keys }}")
        val view = ModuleEventsTests.eventsInRQ(countly).single()
        assertEquals("Cart", view.getJSONObject(Event.SEGMENTATION_KEY).getString("name"))
        assertEquals("1", view.getJSONObject(Event.SEGMENTATION_KEY).optString("start"))
    }

    /** With tracking on for no instance, a controller that appears is not looked at. */
    @Test
    fun afterTheOnlyTrackingInstanceStopped_aControllerThatAppearsIsNotNamed() = runCountlyTest {
        val countly = trackingInAnActiveApp()

        countly.halt()
        controller("Checkout").viewDidAppear(false)

        assertNull(IosLifecycleBridge.screenInFront)
    }

    @Test
    fun aTrackingInstanceThatStops_leavesTheOtherOneRecording() = runCountlyTest {
        val first = init(trackingConfig())
        val second = init(trackingConfig())
        post(UIApplicationDidBecomeActiveNotification)

        first.halt()
        controller("Checkout").viewDidAppear(false)

        assertEquals(listOf("+Checkout"), viewTimeline(second))
    }

    /** The view that runs is left to run, and the controllers that appear from then on are not looked at. */
    @Test
    fun theServerTurningTrackingOff_stopsNamingTheControllersThatAppear() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().defaults().automaticViewTracking(false).build())
        val countly = init(TestUtils.createBaseConfig(testScheduler, server).enableAutomaticViewTracking())
        post(UIApplicationDidBecomeActiveNotification)
        controller("Cart").viewDidAppear(false)

        runCurrent()
        controller("Checkout").viewDidAppear(false)

        assertNull(IosLifecycleBridge.screenInFront)
        assertEquals("Cart", countly.moduleViews!!.currentViewName)
        assertEquals(1, countly.moduleViews!!.viewDataMap.size)
    }

    @Test
    fun anInstanceThatStartsTrackingLater_startsFromTheControllerInFront() = runCountlyTest {
        val first = trackingInAnActiveApp()
        val cart = controller("Cart")
        cart.viewDidAppear(false)
        IosAutomaticViews.frontScreenReader = { screenOf(cart) }

        val second = init(trackingConfig())
        runMainQueue()

        assertEquals(listOf("+Cart"), viewTimeline(second))
        assertEquals(listOf("+Cart"), viewTimeline(first))
    }

    /**
     * The controllers that appeared tell more than the window does: the controller on top may hold the one that
     * appeared last, whose view the instances that track already run.
     */
    @Test
    fun anInstanceThatStartsTrackingLater_startsFromTheControllerThatAppearedLast() = runCountlyTest {
        val first = trackingInAnActiveApp()
        val container = controller("Container")
        container.viewDidAppear(false)
        controller("Details").viewDidAppear(false)
        IosAutomaticViews.frontScreenReader = { screenOf(container) }

        val second = init(trackingConfig())
        runMainQueue()

        assertEquals(listOf("+Container", "-Container=0", "+Details"), viewTimeline(first))
        assertEquals(listOf("+Details"), viewTimeline(second))
    }

    @Test
    fun theServerTurningTrackingOn_startsFromTheControllerInFront() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().defaults().automaticViewTracking(true).build())
        val cart = controller("Cart")
        IosAutomaticViews.frontScreenReader = { screenOf(cart) }
        val countly = init(TestUtils.createBaseConfig(testScheduler, server))
        post(UIApplicationDidBecomeActiveNotification)
        assertEquals("", countly.moduleViews!!.currentViewName)

        runCurrent()
        runMainQueue()

        assertEquals("Cart", countly.moduleViews!!.currentViewName)
        assertEquals(1, countly.moduleViews!!.viewDataMap.size)
    }

    /**
     * The controller on top is where tracking starts from, and no more: a controller that appeared inside it since
     * keeps its view when settings change that leave tracking on.
     */
    @Test
    fun theServerChangingOtherSettings_leavesTheViewOfTheControllerThatAppearedLast() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        server.respond("/o/sdk", body = ServerConfigBuilder().defaults().automaticViewTracking(true).keyLengthLimit(77).build())
        val container = controller("Container")
        IosAutomaticViews.frontScreenReader = { screenOf(container) }
        val countly = init(TestUtils.createBaseConfig(testScheduler, server).enableAutomaticViewTracking())
        post(UIApplicationDidBecomeActiveNotification)
        controller("Details").viewDidAppear(false)
        assertEquals("Details", countly.moduleViews!!.currentViewName)

        runCurrent()

        assertEquals(77, countly.sdkInternalLimits.maxKeyLength)
        assertEquals("Details", countly.moduleViews!!.currentViewName)
    }

    /** A process that UIKit did not start as an app, such as this one, has no window to read a controller from. */
    @Test
    fun withoutAWindow_noScreenIsInFront() {
        assertNull(IosAutomaticViews.frontScreenReader())
    }

    /** Kotlin holds one UIKit object through more than one of its own, so the controllers are compared as UIKit's. */
    @Test
    fun theTopController_isTheOneShownThroughPresentedNavigationAndTabBarControllers() {
        val cart = controller("Cart")
        val navigation = UINavigationController(rootViewController = controller("Shop"))
        navigation.pushViewController(cart, animated = false)
        val tabs = UITabBarController(nibName = null, bundle = null)
        tabs.setViewControllers(listOf(controller("Home"), navigation), animated = false)
        tabs.selectedIndex = 1uL
        val help = controller("Help")

        assertEquals(cart, CLYTopOf(tabs))
        assertEquals(help, CLYTopOf(PresentingController(help)))
        assertEquals(cart, CLYTopOf(PresentingController(tabs)))
        assertEquals(cart, CLYTopOf(cart))
        assertNull(CLYTopOf(null))
    }

    /** A page sheet that goes away leaves its presenter in view without UIKit telling the presenter that it appeared. */
    @Test
    fun aPageSheetThatDisappears_startsTheViewOfTheControllerThatPresentedIt() = runCountlyTest {
        val countly = trackingInAnActiveApp()
        val cart = controller("Cart")
        val sheet = PresentedPageSheet(cart).also {
            it.title = "Options"
            it.modalPresentationStyle = UIModalPresentationPageSheet
        }

        cart.viewDidAppear(false)
        clock.advanceBy(1000)
        sheet.viewDidAppear(true)
        clock.advanceBy(2000)
        sheet.viewDidDisappear(true)

        assertEquals(listOf("+Cart", "-Cart=1", "+Options", "-Options=2", "+Cart"), viewTimeline(countly))
    }

    @Test
    fun aPageSheetPresentedByANavigationController_bringsBackTheControllerOnTopOfIt() = runCountlyTest {
        val countly = trackingInAnActiveApp()
        val cart = controller("Cart")
        val navigation = UINavigationController(rootViewController = cart)
        val sheet = PresentedPageSheet(navigation).also {
            it.title = "Options"
            it.modalPresentationStyle = UIModalPresentationPageSheet
        }

        cart.viewDidAppear(false)
        sheet.viewDidAppear(true)
        sheet.viewDidDisappear(true)

        assertEquals(listOf("+Cart", "-Cart=0", "+Options", "-Options=0", "+Cart"), viewTimeline(countly))
    }

    /** The sheet does not keep its presenter alive: one that is gone when the sheet disappears brings back no view. */
    @OptIn(NativeRuntimeApi::class, BetaInteropApi::class)
    @Test
    fun aPageSheetWhosePresenterIsGone_bringsBackNoView() = runCountlyTest {
        val countly = trackingInAnActiveApp()
        val sheet = PresentedPageSheet(null).also {
            it.title = "Options"
            it.modalPresentationStyle = UIModalPresentationPageSheet
        }

        val presenterWhileItLives = autoreleasepool { presentFromAControllerNothingElseHolds(sheet) }
        //Kotlin lets go of the presenter when its collector ran, and UIKit's object goes on the main run loop
        var waits = 0
        while (!holdsNothing(presenterWhileItLives) && waits++ < 200) {
            GC.collect()
            NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(0.05))
        }
        assertTrue(holdsNothing(presenterWhileItLives), "the presenter is gone")
        sheet.viewDidDisappear(true)

        assertEquals(listOf("+Cart", "-Cart=0", "+Options"), viewTimeline(countly))
    }

    /**
     * Has a controller appear and present [sheet], and keeps no reference to the controller.
     *
     * @return a table that holds the controller for as long as something else keeps it alive
     */
    private fun presentFromAControllerNothingElseHolds(sheet: PresentedPageSheet): NSHashTable {
        val cart = controller("Cart")
        cart.viewDidAppear(false)
        sheet.presenter = cart
        sheet.viewDidAppear(true)
        sheet.presenter = null
        return NSHashTable.weakObjectsHashTable().also { it.addObject(cart) }
    }

    /**
     * Whether the object [table] held is gone. A function of its own: what a look at the object leaves in the
     * function that looks keeps the object alive until that function returns.
     */
    @OptIn(BetaInteropApi::class)
    private fun holdsNothing(table: NSHashTable): Boolean = autoreleasepool { table.anyObject() == null }

    @Test
    fun aControllerThatIsNoPageSheet_bringsBackNoViewWhenItDisappears() = runCountlyTest {
        val countly = trackingInAnActiveApp()
        val cart = controller("Cart")
        val pushed = controller("Details")

        cart.viewDidAppear(false)
        pushed.viewDidAppear(true)
        pushed.viewDidDisappear(true)

        assertEquals(listOf("+Cart", "-Cart=0", "+Details"), viewTimeline(countly))
    }
}

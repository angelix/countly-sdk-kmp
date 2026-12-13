// Automatic view tracking with view controllers written in Swift: a controller that appears while the app is active
// is recorded as a view, under the name the controller gives its view when it has the function for it; the SDK keeps
// no controller alive; and the SDK's viewDidAppear and viewDidDisappear run the methods they replaced. The tests call
// viewDidAppear on the controllers, as UIKit does, and post the system's notifications of the app's state.
//
// The SDK knows the app's state and its screen in front for the whole process. So each test has a launch screen
// appear before the app becomes active, as at an app's launch, and sends the app back when it ends.
import XCTest
import UIKit
import Countly

/// A screen that names its own view.
private final class CheckoutViewController: UIViewController {
    @objc func countlyAutoViewTrackingName() -> String { "Checkout of the shop" }
}

/// A screen the app leaves out by the name of its class.
private final class DebugMenuViewController: UIViewController {}

/// A controller that answers as UIKit has a page sheet answer while it appears: being presented, by `presenter`.
private final class PresentedPageSheet: UIViewController {
    weak var presenter: UIViewController?

    override var isBeingPresented: Bool { true }

    override var presentingViewController: UIViewController? { presenter }
}

final class AutomaticViewsTests: SdkTestCase {
    override func setUpWithError() throws {
        // The SDK replaces viewDidAppear and viewDidDisappear at the first launchApp of the process, and the
        // counting of the calls that reach the replaced methods has to be in place before that.
        ReplacedMethodCalls.begin()
        try super.setUpWithError()
    }

    override func tearDown() {
        NotificationCenter.default.post(name: UIApplication.didEnterBackgroundNotification, object: nil)
        super.tearDown()
    }

    /// Starts the SDK with automatic view tracking, and the app with a screen named Launch in front.
    @MainActor
    private func launchApp(configure: (CountlyConfig) -> Void = { _ in }) {
        startSdk {
            _ = $0.enableAutomaticViewTracking()
            configure($0)
        }
        appears(UIViewController(), titled: "Launch")
        NotificationCenter.default.post(name: UIApplication.didBecomeActiveNotification, object: nil)
    }

    @MainActor
    private func appears(_ controller: UIViewController, titled title: String? = nil) {
        controller.title = title
        controller.viewDidAppear(false)
    }

    /// The names of the views that started, in the order the server received them, once it received the view `last`.
    private func viewsStarted(upTo last: String) async -> [String] {
        countly.requestQueue().attemptToSendStoredRequests()
        _ = await listener.requests(containing: "\"name\":\"\(last)\"", timeout: 10)
        return await listener.requests(containing: "[CLY]_view", timeout: 0)
            .compactMap { segmentation(ofEvent: "[CLY]_view", in: $0) }
            .filter { $0["visit"] != nil }
            .compactMap { $0["name"] as? String }
    }

    @MainActor
    func testAControllerThatNamesItsView_isRecordedUnderThatName() async {
        launchApp()

        appears(CheckoutViewController(), titled: "A title that is not the view's name")

        let started = await viewsStarted(upTo: "Checkout of the shop")
        XCTAssertEqual(started, ["Launch", "Checkout of the shop"])
    }

    /// An exclusion is the name of a view or of a class, and a Swift class is named with its module.
    @MainActor
    func testAControllerTheAppExcludedByItsClass_isNotRecorded() async {
        launchApp { _ = $0.setAutomaticViewTrackingExclusions(names: [NSStringFromClass(DebugMenuViewController.self)]) }

        appears(DebugMenuViewController(), titled: "Debug menu")
        appears(UIViewController(), titled: "Settings")

        let started = await viewsStarted(upTo: "Settings")
        XCTAssertEqual(started, ["Launch", "Settings"])
    }

    /// With tracking on for no instance the SDK does not touch a controller that appears, so the controller is
    /// released as the app lets it go.
    @MainActor
    func testAfterTrackingStopped_aControllerThatAppearedIsReleasedAsTheAppLetsItGo() {
        launchApp()
        countly.halt()

        weak var controller: UIViewController?
        autoreleasepool {
            let appearing = UIViewController()
            controller = appearing
            appearing.viewDidAppear(false)
        }

        XCTAssertNil(controller)
    }

    /// The SDK takes the names of a controller that appears and keeps nothing of the controller, so the controller
    /// is released as the app lets it go.
    @MainActor
    func testWhileTracking_aControllerThatAppearedAndDisappearedIsReleasedAsTheAppLetsItGo() async {
        launchApp()

        weak var controller: UIViewController?
        autoreleasepool {
            let appearing = UIViewController()
            controller = appearing
            appears(appearing, titled: "Cart")
            appearing.viewDidDisappear(false)
        }

        XCTAssertNil(controller)
        let started = await viewsStarted(upTo: "Cart")
        XCTAssertEqual(started, ["Launch", "Cart"])
    }

    /// The SDK remembers which controller presented a page sheet until the sheet disappears, when it brings back the
    /// presenter's view, and keeps neither of the two alive.
    @MainActor
    func testWhileTracking_aPageSheetThatDisappearedAndItsPresenterAreReleasedAsTheAppLetsThemGo() async {
        launchApp()

        weak var presenter: UIViewController?
        weak var sheet: UIViewController?
        autoreleasepool {
            let cart = UIViewController()
            let options = PresentedPageSheet()
            options.presenter = cart
            options.modalPresentationStyle = .pageSheet
            presenter = cart
            sheet = options
            appears(cart, titled: "Cart")
            appears(options, titled: "Options")
            options.viewDidDisappear(false)
        }

        XCTAssertNil(presenter)
        XCTAssertNil(sheet)
        appears(UIViewController(), titled: "Done")
        let started = await viewsStarted(upTo: "Done")
        XCTAssertEqual(started, ["Launch", "Cart", "Options", "Cart", "Done"])
    }

    /// While a page sheet is in view the SDK knows the sheet and its presenter, and keeps neither alive: an app may
    /// let go of both without the sheet disappearing first.
    @MainActor
    func testWhileTracking_aPageSheetInViewAndItsPresenterAreReleasedAsTheAppLetsThemGo() async {
        launchApp()

        weak var presenter: UIViewController?
        weak var sheet: UIViewController?
        autoreleasepool {
            let cart = UIViewController()
            let options = PresentedPageSheet()
            options.presenter = cart
            options.modalPresentationStyle = .pageSheet
            presenter = cart
            sheet = options
            appears(cart, titled: "Cart")
            appears(options, titled: "Options")
        }

        XCTAssertNil(presenter)
        XCTAssertNil(sheet)
        let started = await viewsStarted(upTo: "Options")
        XCTAssertEqual(started, ["Launch", "Cart", "Options"])
    }

    /// The SDK's viewDidAppear runs the method it replaced: once, on the controller and with the flag it was called
    /// with.
    @MainActor
    func testAControllerThatAppears_reachesTheMethodTheSdkReplaced() async {
        launchApp()
        XCTAssertTrue(ReplacedMethodCalls.areBeneathTheSdk, "the SDK replaced the methods before the counting began")
        let cart = UIViewController()
        cart.title = "Cart"
        ReplacedMethodCalls.recorded.removeAll()

        cart.viewDidAppear(true)

        let didAppear = #selector(UIViewController.viewDidAppear(_:))
        XCTAssertEqual(
            ReplacedMethodCalls.recorded,
            [ReplacedMethodCall(controller: ObjectIdentifier(cart), selector: didAppear, animated: true)]
        )
        let started = await viewsStarted(upTo: "Cart")
        XCTAssertEqual(started, ["Launch", "Cart"])
    }

    /// The SDK's viewDidDisappear runs the method it replaced: once, on the controller and with the flag it was called
    /// with. The controller is a page sheet, at whose disappearance the SDK brings back the presenter's view.
    @MainActor
    func testAControllerThatDisappears_reachesTheMethodTheSdkReplaced() async {
        launchApp()
        XCTAssertTrue(ReplacedMethodCalls.areBeneathTheSdk, "the SDK replaced the methods before the counting began")
        let cart = UIViewController()
        let options = PresentedPageSheet()
        options.presenter = cart
        options.modalPresentationStyle = .pageSheet
        appears(cart, titled: "Cart")
        appears(options, titled: "Options")
        ReplacedMethodCalls.recorded.removeAll()

        options.viewDidDisappear(true)

        let didDisappear = #selector(UIViewController.viewDidDisappear(_:))
        XCTAssertEqual(
            ReplacedMethodCalls.recorded,
            [ReplacedMethodCall(controller: ObjectIdentifier(options), selector: didDisappear, animated: true)]
        )
        appears(UIViewController(), titled: "Done")
        let started = await viewsStarted(upTo: "Done")
        XCTAssertEqual(started, ["Launch", "Cart", "Options", "Cart", "Done"])
    }
}

// Counts the calls that reach the viewDidAppear and viewDidDisappear of UIViewController that the SDK replaces, for
// the tests of automatic view tracking. The SDK replaces the two methods the first time an instance tracks views,
// and each replacement has to run the method it took the place of. The counting functions here take the place of the
// methods before the SDK's do, so they are the methods the SDK's replacements run, and they run the methods they
// replaced themselves: UIKit's, or what a tool such as Xcode's Main Thread Checker put there.
import ObjectiveC
import UIKit

/// A call that reached a counting function: on which controller, by which selector and with which flag.
struct ReplacedMethodCall: Equatable {
    let controller: ObjectIdentifier
    let selector: Selector
    let animated: Bool
}

enum ReplacedMethodCalls {
    /// The calls that reached the counting functions, in order. A test empties it before the calls it looks at.
    static var recorded: [ReplacedMethodCall] = []

    /// Puts the counting functions in the place of the two methods, the first time it is called in the process.
    static func begin() {
        _ = began
    }

    /// Whether other methods took the place of the counting functions since `begin`: the SDK's, which then run the
    /// counting functions as the methods they replaced. False while the counting functions are the methods in place,
    /// as when the SDK replaced the methods before the counting began: they would tell nothing about the SDK's then.
    static var areBeneathTheSdk: Bool {
        methodInPlace(didAppear) != unsafeBitCast(countingDidAppear, to: IMP.self)
            && methodInPlace(didDisappear) != unsafeBitCast(countingDidDisappear, to: IMP.self)
    }

    private static let began: Void = {
        replacedDidAppear = takeThePlace(of: didAppear, countingDidAppear)
        replacedDidDisappear = takeThePlace(of: didDisappear, countingDidDisappear)
    }()
}

private let didAppear = #selector(UIViewController.viewDidAppear(_:))
private let didDisappear = #selector(UIViewController.viewDidDisappear(_:))

/// The shape of viewDidAppear and viewDidDisappear as functions: the controller, the selector and the flag.
private typealias AppearanceMethod = @convention(c) (UIViewController, Selector, Bool) -> Void

private var replacedDidAppear: AppearanceMethod?
private var replacedDidDisappear: AppearanceMethod?

private let countingDidAppear: AppearanceMethod = { controller, selector, animated in
    record(controller, selector, animated)
    replacedDidAppear?(controller, selector, animated)
}

private let countingDidDisappear: AppearanceMethod = { controller, selector, animated in
    record(controller, selector, animated)
    replacedDidDisappear?(controller, selector, animated)
}

private func record(_ controller: UIViewController, _ selector: Selector, _ animated: Bool) {
    let call = ReplacedMethodCall(controller: ObjectIdentifier(controller), selector: selector, animated: animated)
    ReplacedMethodCalls.recorded.append(call)
}

/// The function that UIViewController's method `selector` runs at this moment.
private func methodInPlace(_ selector: Selector) -> IMP? {
    class_getInstanceMethod(UIViewController.self, selector).map(method_getImplementation)
}

/// Puts `counting` in the place of UIViewController's method `selector` and returns the method it replaced.
private func takeThePlace(of selector: Selector, _ counting: AppearanceMethod) -> AppearanceMethod? {
    guard let method = class_getInstanceMethod(UIViewController.self, selector) else { return nil }
    let replaced = method_setImplementation(method, unsafeBitCast(counting, to: IMP.self))
    return unsafeBitCast(replaced, to: AppearanceMethod.self)
}

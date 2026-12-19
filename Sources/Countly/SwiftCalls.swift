// The calls the Swift package adds to the API that Swift export generates from the SDK's Kotlin API, for what an app
// written in Swift does most: starting the SDK, and recording events and errors with Swift's own values. It also reads
// what a crash filter and an experiment hold, which the generated API can not hand over. The file is part of the Swift
// module Countly, beside the generated Countly.swift, so an app gets both with `import Countly`.
import ExportedKotlinPackages
import Foundation
import KotlinRuntimeSupport
import KotlinStdlib

extension Countly {
    /// The SDK's shared instance, which most apps use alone.
    public static var shared: Countly {
        Countly.Companion.shared.sharedInstance()
    }

    /// Starts the shared instance with `config` and returns it.
    ///
    /// A config the SDK can not start with ends the app, such as one without a server URL or an app key.
    @discardableResult
    public static func start(_ config: CountlyConfig) -> Countly {
        shared.`init`(config: config)
    }

    /// Records the custom event `event`.
    ///
    /// As every feature of the SDK, this ends the app when the instance was not started.
    ///
    /// - Parameters:
    ///   - segmentation: What the event is told apart by. A value is a text, a number, a flag, or a list of them; any
    ///     other value is left out.
    ///   - count: How often it happened, more than zero.
    ///   - sum: A value to add up over the events, such as a price.
    public func record(_ event: String, segmentation: [String: Any] = [:], count: Int = 1, sum: Double = 0) {
        events().recordEvent(key: event, segmentation: kotlinValues(segmentation), count: Int32(clamping: count), sum: sum)
    }

    /// Reports `error` as a crash that did not end the app. The report has the error's description, and the stack of
    /// this call.
    ///
    /// As every feature of the SDK, this ends the app when the instance was not started.
    ///
    /// - Parameter segmentation: What the report is told apart by, with the values an event's segmentation takes.
    public func record(_ error: any Error, segmentation: [String: Any] = [:]) {
        let exception = ExportedKotlinPackages.kotlin.Throwable(message: String(describing: error))
        _ = crashes().recordHandledException(exception: exception, customSegmentation: kotlinValues(segmentation))
    }
}

extension CrashData {
    /// The crash's segmentation, for a crash filter to read and to change. A whole number is an `Int`.
    public var segmentation: [String: Any] {
        get { swiftValues(of: crashSegmentationKeys()) { crashSegmentationValue(key: $0) } }
        set { setCrashSegmentation(crashSegmentation: kotlinValues(newValue)) }
    }

    /// The metrics of the device and the app in the crash's report, for a crash filter to read and to change. A whole
    /// number is an `Int`.
    public var metrics: [String: Any] {
        get { swiftValues(of: crashMetricsKeys()) { crashMetricsValue(key: $0) } }
        set { setCrashMetrics(crashMetrics: kotlinValues(newValue)) }
    }

    /// The crash's breadcrumbs, oldest first, for a crash filter to read and to change.
    public var breadcrumbs: [String] {
        get { breadcrumbList() }
        set { setBreadcrumbs(breadcrumbs: newValue) }
    }
}

extension ExperimentInformation {
    /// The values of each variant's keys, by the variant's name. A whole number is an `Int`.
    public var variantValues: [String: [String: Any]] {
        variantNames().reduce(into: [:]) { variants, name in
            variants[name] = swiftValues(of: variantKeys(variantName: name)) { variantValue(variantName: name, key: $0) }
        }
    }
}

private typealias KotlinValue = any KotlinRuntimeSupport._KotlinBridgeable

/// The value `read` gives for each of `keys`, without the keys that have none.
private func swiftValues(of keys: [String], read: (String) -> KotlinValue?) -> [String: Any] {
    keys.reduce(into: [:]) { values, key in
        switch read(key) {
        case let number as Int32: values[key] = Int(number)
        case let number as Int64: values[key] = Int(number)
        case let value?: values[key] = value
        case nil: break
        }
    }
}

/// `values` as the generated API takes them, without those the SDK has no use for.
private func kotlinValues(_ values: [String: Any]) -> [String: KotlinValue?] {
    values.compactMapValues(kotlinValue)
}

/// `value` as the generated API takes it, which takes no `Int`. Nil for a value that is none of Swift's plain ones nor
/// one of Kotlin's.
private func kotlinValue(_ value: Any) -> KotlinValue? {
    switch value {
    case let text as String: text
    case let number as NSNumber: kotlinNumber(number)
    case let list as [Any]: list.compactMap(kotlinValue)
    case let value as KotlinValue: value
    default: nil
    }
}

/// A flag as a `Bool`, a whole number as an `Int32`, or an `Int64` when it is beyond one, and any other number as the
/// `Float` or the `Double` it is. Swift's numbers and flags and those Foundation reads from JSON are all an `NSNumber`.
private func kotlinNumber(_ number: NSNumber) -> KotlinValue {
    if CFGetTypeID(number) == CFBooleanGetTypeID() {
        return number.boolValue
    }
    if CFNumberIsFloatType(number) {
        return CFNumberGetType(number) == .float32Type ? number.floatValue : number.doubleValue
    }
    if let number = Int32(exactly: number) {
        return number
    }
    return number.int64Value
}

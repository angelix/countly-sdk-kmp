// swift-tools-version: 5.9
// The Swift tests of the SDK's Swift API. They call the API that Kotlin's Swift export generates, on a simulator, with
// a local HTTP listener as the server. The package under test is built first:
// ./gradlew :swift-package:exportDebugSwiftPackage
// ../run-swift-tests.sh does both. With SWIFT_PACKAGE_BUILD=Release in the environment the package under test is the
// release one.
// GuideSamples holds the Swift code of docs/swift-api.md; the tests depend on it so that it is built with them.
import PackageDescription

let build = Context.environment["SWIFT_PACKAGE_BUILD"] ?? "Debug"

let package = Package(
    name: "CountlySwiftTests",
    platforms: [.iOS("18.0")],
    products: [.library(name: "RequestListener", targets: ["RequestListener"])],
    dependencies: [.package(name: "CountlySDK", path: "../SwiftPackage/\(build)")],
    targets: [
        .target(name: "RequestListener"),
        .target(name: "GuideSamples", dependencies: [.product(name: "CountlySDKLibrary", package: "CountlySDK")]),
        .testTarget(
            name: "CountlySwiftTests",
            dependencies: [
                "RequestListener",
                "GuideSamples",
                .product(name: "CountlySDKLibrary", package: "CountlySDK"),
                .product(name: "CountlyNotificationService", package: "CountlySDK"),
            ]
        ),
    ]
)

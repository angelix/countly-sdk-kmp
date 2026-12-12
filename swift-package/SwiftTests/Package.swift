// swift-tools-version: 5.9
// The Swift tests of the SDK's Swift API. They call the API that Kotlin's Swift export generates, on a simulator, with
// a local HTTP listener as the server. The package under test is built first:
// ./gradlew :swift-package:exportDebugSwiftPackage
import PackageDescription

let package = Package(
    name: "CountlySwiftTests",
    platforms: [.iOS("18.0")],
    products: [.library(name: "RequestListener", targets: ["RequestListener"])],
    dependencies: [.package(name: "CountlySDK", path: "../SwiftPackage/Debug")],
    targets: [
        .target(name: "RequestListener"),
        .testTarget(
            name: "CountlySwiftTests",
            dependencies: ["RequestListener", .product(name: "CountlySDKLibrary", package: "CountlySDK")]
        ),
    ]
)

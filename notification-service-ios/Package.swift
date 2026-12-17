// swift-tools-version: 6.0
// The package around the one Swift file that an iOS app adds to its notification service extension. An app takes the
// file itself, or the product that the SDK's Swift package has of it, and not this package: it is here so that the file
// has unit tests, which `swift test` runs.
import PackageDescription

let package = Package(
    name: "CountlyNotificationService",
    platforms: [.iOS(.v15), .macOS(.v12)],
    targets: [
        .target(name: "CountlyNotificationService"),
        .testTarget(name: "CountlyNotificationServiceTests", dependencies: ["CountlyNotificationService"]),
    ]
)

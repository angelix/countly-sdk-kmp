// The privacy manifest of the Swift package: it reaches an app that adds the package, as a resource, and gives a reason
// for each of the system's APIs that the SDK uses and Apple asks a reason for.
import XCTest

final class PrivacyManifestTests: XCTestCase {
    /// The manifest in the bundle that holds the resources of the package's target Countly.
    private func manifest() throws -> [String: Any] {
        let resources = Bundle(for: Self.self).url(forResource: "CountlySDK_Countly", withExtension: "bundle")
        let bundle = try XCTUnwrap(resources.flatMap { Bundle(url: $0) }, "the package brings no resources")
        let file = try XCTUnwrap(bundle.url(forResource: "PrivacyInfo", withExtension: "xcprivacy"), "no manifest in \(bundle)")
        let content = try PropertyListSerialization.propertyList(from: Data(contentsOf: file), format: nil)
        return try XCTUnwrap(content as? [String: Any])
    }

    func testManifest_givesTheReasonsOfTheApisTheSdkUses() throws {
        let accessed = try XCTUnwrap(manifest()["NSPrivacyAccessedAPITypes"] as? [[String: Any]])

        let reasons = try accessed.reduce(into: [String: [String]]()) { reasons, api in
            let category = try XCTUnwrap(api["NSPrivacyAccessedAPIType"] as? String)
            reasons[category] = api["NSPrivacyAccessedAPITypeReasons"] as? [String]
        }
        XCTAssertEqual(reasons, [
            "NSPrivacyAccessedAPICategoryUserDefaults": ["CA92.1"],
            "NSPrivacyAccessedAPICategoryFileTimestamp": ["C617.1"],
            "NSPrivacyAccessedAPICategoryDiskSpace": ["7D9E.1"],
        ])
    }

    func testManifest_saysThatTheSdkDoesNotTrack() throws {
        let manifest = try manifest()

        XCTAssertEqual(manifest["NSPrivacyTracking"] as? Bool, false)
        XCTAssertEqual(manifest["NSPrivacyTrackingDomains"] as? [String], [])
    }
}

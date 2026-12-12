// The SDK's functions that take lists of names, and the push functions whose notification options are numbers: each
// is called from Swift and does what it says.
import XCTest
import Countly
import UserNotifications

final class ListAndPushFunctionsTests: SdkTestCase {
    func testConsentFeatureLists() {
        let consent = startSdk { _ = $0.setRequiresConsent(shouldRequireConsent: true) }.consent()

        consent.giveConsent(featureNames: ["events", "views"])
        XCTAssertTrue(consent.getConsent(featureName: "events"))
        XCTAssertTrue(consent.getConsent(featureName: "views"))
        XCTAssertFalse(consent.getConsent(featureName: "crashes"))

        consent.removeConsent(featureNames: ["views"])
        XCTAssertFalse(consent.getConsent(featureName: "views"))

        consent.setConsent(featureNames: ["crashes"], isConsentGiven: true)
        XCTAssertTrue(consent.getConsent(featureName: "crashes"))

        consent.createFeatureGroup(groupName: "places", features: ["location"])
        consent.setConsentFeatureGroup(groupName: "places", isConsentGiven: true)
        XCTAssertTrue(consent.getConsent(featureName: "location"))
    }

    func testConfigLists() {
        let countly = startSdk { config in
            _ = config.setRequiresConsent(shouldRequireConsent: true)
                .setConsentEnabled(featureNames: ["events"])
                .setAppCrawlerNames(appCrawlerNames: ["crawler"])
        }

        XCTAssertTrue(countly.consent().getConsent(featureName: "events"))
        XCTAssertFalse(countly.consent().getConsent(featureName: "views"))

        // an init reads the pinned certificates and takes only real ones, so this config starts no SDK
        _ = CountlyConfig(appKey: "swift-tests", serverURL: listener.url)
            .enableCertificatePinning(certificates: ["a certificate"])
            .enablePublicKeyPinning(certificates: ["a certificate"])
    }

    func testRemoteConfigKeyLists() async throws {
        let countly = startSdk()
        let remoteConfig = countly.remoteConfig()

        _ = try await remoteConfig.downloadSpecificKeys(keysToInclude: ["awaited"])
        _ = try await remoteConfig.downloadOmittingKeys(keysToOmit: ["left_out"])
        let heard = expectation(description: "both callbacks hear their downloads end")
        heard.expectedFulfillmentCount = 2
        remoteConfig.downloadSpecificKeys(keysToInclude: ["called"], callback: rcDownloadCallback { _, _, _, _ in heard.fulfill() })
        remoteConfig.downloadOmittingKeys(keysToOmit: ["skipped"], callback: rcDownloadCallback { _, _, _, _ in heard.fulfill() })
        await fulfillment(of: [heard], timeout: 10)
        remoteConfig.enrollIntoABTestsForKeys(keys: ["joined"])
        remoteConfig.exitABTestsForKeys(keys: ["left"])
        countly.requestQueue().attemptToSendStoredRequests()

        for parameters in [
            #"&keys=["awaited"]"#, #"omit_keys=["left_out"]"#, #"&keys=["called"]"#, #"omit_keys=["skipped"]"#,
            #"&keys=["joined"]"#, #"&keys=["left"]"#,
        ] {
            let requests = await listener.requests(containing: parameters, timeout: 10)
            XCTAssertEqual(requests.count, 1, "requests with \(parameters)")
        }
    }

    /// Nothing is asked before the push code is initialised, so the completion hears that nothing was granted.
    func testPushFunctionsAreAvailable() {
        let push = messaging.CountlyPush.shared
        let answered = expectation(description: "the completion hears the answer")

        push.askForNotificationPermission(options: UInt64(UNAuthorizationOptions.alert.rawValue)) { granted, _ in
            XCTAssertFalse(granted)
            answered.fulfill()
        }

        wait(for: [answered], timeout: 5)
        let optionsToPresent: (UNNotification) -> UInt64? = push.willPresent(notification:)
        XCTAssertNotNil(optionsToPresent)
    }
}

// Starting the SDK and recording an event from Swift.
import XCTest
import Countly

final class StartAndEventsTests: SdkTestCase {
    func testInit_startsTheSdk_andGivesADeviceId() {
        XCTAssertFalse(countly.isInitialized())

        startSdk()

        XCTAssertTrue(countly.isInitialized())
        XCTAssertTrue(countly.initialized.value)
        XCTAssertEqual(countly.deviceId().getID(), deviceId)
    }

    /// A Swift dictionary is the event's segmentation, and each kind of value arrives as it was given. A number in it
    /// is an Int32, an Int64 or a Double; a number written out is a Double.
    func testEvent_arrivesWithItsSegmentation() async throws {
        startSdk()

        countly.events().recordEvent(
            key: "swift_event",
            segmentation: [
                "small": Int32(7), "big": Int64(5_000_000_000), "ratio": 0.5, "written": 3,
                "on": true, "name": "first", "tags": ["a", "b"],
            ]
        )
        countly.requestQueue().attemptToSendStoredRequests()

        let request = await listener.requests(containing: "swift_event", timeout: 10).first ?? ""
        let segmentation = try XCTUnwrap(segmentation(ofEvent: "swift_event", in: request), "the event is not in the request: \(request)")
        XCTAssertEqual(segmentation["small"] as? Int, 7)
        XCTAssertEqual(segmentation["big"] as? Int, 5_000_000_000)
        XCTAssertEqual(segmentation["ratio"] as? Double, 0.5)
        XCTAssertEqual(segmentation["written"] as? Int, 3)
        XCTAssertEqual(segmentation["on"] as? Bool, true)
        XCTAssertEqual(segmentation["name"] as? String, "first")
        XCTAssertEqual(segmentation["tags"] as? [String], ["a", "b"])
    }
}

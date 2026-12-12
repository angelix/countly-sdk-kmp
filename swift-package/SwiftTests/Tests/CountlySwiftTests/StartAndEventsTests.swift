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

    /// A Swift dictionary is the event's segmentation, and each kind of value arrives as it was given.
    func testEvent_arrivesWithItsSegmentation() async {
        startSdk()

        countly.events().recordEvent(
            key: "swift_event",
            segmentation: ["level": 3, "small": Int32(7), "ratio": 0.5, "on": true, "name": "first", "tags": ["a", "b"]]
        )
        countly.requestQueue().attemptToSendStoredRequests()

        let request = await listener.requests(containing: "swift_event", timeout: 10).first ?? ""
        for part in [#""level":3"#, #""small":7"#, #""ratio":0.5"#, #""on":true"#, #""name":"first""#, #""tags":["a","b"]"#] {
            XCTAssertTrue(request.contains(part), "\(part) is not in the request: \(request)")
        }
    }
}

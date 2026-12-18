// The privacy options from Swift: the proxy of the config and of the running instance, alone and with the app's
// choice of the URL its requests go to, the onion URL of the server, and the timestamp offset of the config and of a
// device ID change.
import XCTest
import Countly

final class PrivacyOptionsTests: SdkTestCase {
    /// How many milliseconds before now the `timestamp` of `request`, the decoded parameters of a request, lies.
    private func age(of request: String) throws -> Double {
        let parameter = try XCTUnwrap(
            request.components(separatedBy: "&").first { $0.hasPrefix("timestamp=") },
            "the request has no timestamp: \(request)"
        )
        let timestamp = try XCTUnwrap(Double(parameter.dropFirst("timestamp=".count)))
        return Date().timeIntervalSince1970 * 1000 - timestamp
    }

    /// A proxy text that cannot be read holds every request. Once the instance is told to use no proxy, what was
    /// held goes to the server URL: the onion URL is for a proxy the app chose it for.
    func testProxy_holdsRequestsWhileItCannotBeUsed_andIsChangedWhileRunning() async {
        startSdk { config in
            _ = config.setProxy(proxy: "not ready").setServerURLOnion(serverURLOnion: "http://swifttestsonionaddress.onion")
        }
        XCTAssertEqual(countly.requestQueue().getProxy(), "not ready")

        countly.events().recordEvent(key: "held_event")
        countly.requestQueue().attemptToSendStoredRequests()
        let held = await listener.requests(containing: "held_event", timeout: 1)
        XCTAssertEqual(held, [])

        countly.requestQueue().setProxy(proxy: nil)

        XCTAssertNil(countly.requestQueue().getProxy())
        let sent = await listener.requests(containing: "held_event", timeout: 10)
        XCTAssertEqual(sent.count, 1)
    }

    /// The proxy is set together with the app's choice of the URL its requests go to, on the config and on the
    /// running instance. A text that cannot be read holds every request whatever the choice, and without a proxy
    /// and chosen for the server URL, what was held arrives there.
    func testProxy_isSetWithTheChoiceOfTheUrl() async {
        startSdk { config in
            _ = config.setServerURLOnion(serverURLOnion: "http://swifttestsonionaddress.onion")
                .setProxy(proxy: "not ready", useOnionUrl: true)
        }
        XCTAssertEqual(countly.requestQueue().getProxy(), "not ready")

        countly.events().recordEvent(key: "held_event")
        countly.requestQueue().attemptToSendStoredRequests()
        let held = await listener.requests(containing: "held_event", timeout: 1)
        XCTAssertEqual(held, [])

        countly.requestQueue().setProxy(proxy: nil, useOnionUrl: false)

        XCTAssertNil(countly.requestQueue().getProxy())
        let sent = await listener.requests(containing: "held_event", timeout: 10)
        XCTAssertEqual(sent.count, 1)
    }

    /// The offset of the config is taken off the times the instance reports, and a device ID change without merge
    /// that carries an offset makes it the offset of the next ID.
    func testTimestampOffset_ofTheConfigAndOfADeviceIdChange() async throws {
        let hourMs: Int64 = 3_600_000
        let minuteMs: Double = 60_000
        startSdk { config in _ = config.setTimestampOffset(offsetMs: hourMs) }

        countly.events().recordEvent(key: "shifted_event")
        countly.requestQueue().attemptToSendStoredRequests()
        let shifted = await listener.requests(containing: "shifted_event", timeout: 10).first ?? ""
        XCTAssertEqual(try age(of: shifted), Double(hourMs), accuracy: minuteMs)

        let nextDeviceId = "next-" + deviceId
        countly.deviceId().changeWithoutMerge(deviceId: nextDeviceId, timestampOffsetMs: 0)
        countly.events().recordEvent(key: "unshifted_event")
        countly.requestQueue().attemptToSendStoredRequests()
        let unshifted = await listener.requests(containing: "unshifted_event", timeout: 10).first ?? ""
        XCTAssertTrue(unshifted.contains("device_id=\(nextDeviceId)"), "the request is not of the next device ID: \(unshifted)")
        XCTAssertEqual(try age(of: unshifted), 0, accuracy: minuteMs)
    }
}

// The base of the Swift tests: each test starts with the SDK halted and nothing stored, with a local listener for its
// server, and leaves the SDK halted.
import XCTest
import Countly
import RequestListener

class SdkTestCase: XCTestCase {
    /// The listener the test's SDK sends its requests to.
    private(set) var listener: RequestListener!

    /// The device ID `startSdk` gives the SDK: each test has its own.
    let deviceId = "device-" + UUID().uuidString

    /// The SDK's default instance.
    var countly: Countly { Countly.Companion.shared.sharedInstance() }

    override func setUpWithError() throws {
        // halt() erases what an initialised instance stored, so an init and a halt erase what an earlier test or
        // run left. No server listens at this address, so nothing of it is sent meanwhile.
        _ = countly.`init`(config: CountlyConfig(appKey: "swift-tests", serverURL: "http://127.0.0.1:1"))
        countly.halt()

        listener = try RequestListener()
    }

    override func tearDown() {
        countly.halt()
        listener.stop()
        listener = nil
    }

    /// The segmentation of the event `key` in `request`, the decoded parameters of a request; nil when the request
    /// carries no such event.
    func segmentation(ofEvent key: String, in request: String) -> [String: Any]? {
        guard let parameter = request.components(separatedBy: "&").first(where: { $0.hasPrefix("events=") }),
              let events = try? JSONSerialization.jsonObject(with: Data(parameter.dropFirst("events=".count).utf8)) as? [[String: Any]]
        else { return nil }
        return events.first { $0["key"] as? String == key }?["segmentation"] as? [String: Any]
    }

    /// Starts the SDK with the listener for its server, after `configure` changed the config.
    @discardableResult
    func startSdk(configure: (CountlyConfig) -> Void = { _ in }) -> Countly {
        let config = CountlyConfig(appKey: "swift-tests", serverURL: listener.url)
        _ = config.setDeviceId(deviceID: deviceId).setEventQueueSizeToSend(threshold: 1)
        configure(config)
        return countly.`init`(config: config)
    }
}

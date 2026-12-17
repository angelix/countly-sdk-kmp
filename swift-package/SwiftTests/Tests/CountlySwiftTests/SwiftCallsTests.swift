// The calls the Swift package adds to the generated API for Swift code: starting the SDK, recording events and errors
// with Swift values, and reading what a crash filter and an experiment hold.
import Countly
import XCTest

final class SwiftCallsTests: SdkTestCase {
    private struct CartError: Error {
        let reason: String
    }

    /// The report of the first crash the server got.
    private func crashReport() async throws -> [String: Any] {
        Countly.shared.requestQueue().attemptToSendStoredRequests()
        let request = await listener.requests(containing: "crash=").first ?? ""
        let parameter = try XCTUnwrap(request.components(separatedBy: "&crash=").last, "no crash in \(request)")
        // the report ends with its last brace, and the request's other parameters follow
        let end = try XCTUnwrap(parameter.lastIndex(of: "}"), "no report in \(request)")
        return try XCTUnwrap(JSONSerialization.jsonObject(with: Data(parameter[...end].utf8)) as? [String: Any])
    }

    /// The request that carries the event `key`.
    private func request(withEvent key: String) async -> String {
        Countly.shared.requestQueue().attemptToSendStoredRequests()
        return await listener.requests(containing: key).first ?? ""
    }

    func testStart_startsTheSharedInstance() {
        let started = Countly.start(CountlyConfig(appKey: "swift-tests", serverURL: listener.url))

        XCTAssertTrue(started.isInitialized())
        XCTAssertTrue(Countly.shared.isInitialized())
    }

    func testRecordEvent_takesSwiftValues() async throws {
        startSdk()
        let items = 3

        Countly.shared.record(
            "purchase",
            segmentation: ["plan": "yearly", "items": items, "total": 5_000_000_000, "price": 9.5, "share": Float(0.1), "trial": false, "sizes": [1, 2], "tags": ["a", "b"]],
            count: 2,
            sum: 19
        )

        let request = await request(withEvent: "purchase")
        let segmentation = try XCTUnwrap(segmentation(ofEvent: "purchase", in: request), "no event in \(request)")
        XCTAssertEqual(segmentation["plan"] as? String, "yearly")
        XCTAssertEqual(segmentation["total"] as? Int, 5_000_000_000)
        XCTAssertEqual(segmentation["price"] as? Double, 9.5)
        XCTAssertEqual(segmentation["sizes"] as? [Int], [1, 2])
        XCTAssertEqual(segmentation["tags"] as? [String], ["a", "b"])
        // as they are written: an integer without a fraction, and a flag that is not a number
        XCTAssertNotNil(request.range(of: #""items":3[,}]"#, options: .regularExpression), request)
        XCTAssertTrue(request.contains(#""trial":false"#), request)
        XCTAssertNotNil(request.range(of: #""share":0\.1[,}]"#, options: .regularExpression), request)
        XCTAssertTrue(request.contains(#""count":2"#), request)
        XCTAssertNotNil(request.range(of: #""sum":19(\.0)?[,}]"#, options: .regularExpression), request)
    }

    func testRecordEvent_withItsNameAlone_countsOne() async {
        startSdk()

        Countly.shared.record("opened")

        let request = await request(withEvent: "opened")
        XCTAssertTrue(request.contains(#""count":1"#), request)
    }

    /// Foundation keeps the numbers and the flags it reads from JSON in one class, and each stays what it was.
    func testRecordEvent_withValuesReadFromJson_keepsNumbersAndFlagsApart() async throws {
        startSdk()
        let json = try JSONSerialization.jsonObject(with: Data(#"{"one":1,"flag":true,"half":0.5}"#.utf8))

        Countly.shared.record("read", segmentation: try XCTUnwrap(json as? [String: Any]))

        let request = await request(withEvent: "read")
        XCTAssertNotNil(request.range(of: #""one":1[,}]"#, options: .regularExpression), request)
        XCTAssertTrue(request.contains(#""flag":true"#), request)
        XCTAssertTrue(request.contains(#""half":0.5"#), request)
    }

    func testRecordEvent_leavesOutWhatIsNoTextNumberFlagOrList() async throws {
        startSdk()
        let nothing: String? = nil

        Countly.shared.record("mixed", segmentation: ["kept": "yes", "date": Date(), "nothing": nothing as Any, "nested": ["a": 1]])

        let request = await request(withEvent: "mixed")
        let segmentation = try XCTUnwrap(segmentation(ofEvent: "mixed", in: request), "no event in \(request)")
        XCTAssertEqual(segmentation["kept"] as? String, "yes")
        for key in ["date", "nothing", "nested"] {
            XCTAssertNil(segmentation[key], "\(key) was sent")
        }
    }

    func testRecordError_reportsItWithItsSegmentation() async throws {
        startSdk()

        Countly.shared.record(CartError(reason: "empty"), segmentation: ["items": 0])

        let report = try await crashReport()
        let error = try XCTUnwrap(report["_error"] as? String)
        XCTAssertTrue(error.contains(#"CartError(reason: "empty")"#), error)
        XCTAssertEqual(report["_nonfatal"] as? String, "true")
        XCTAssertEqual((report["_custom"] as? [String: Any])?["items"] as? Int, 0)
    }

    /// A filter reads the segmentation, the metrics and the breadcrumbs, and what it changes is what is reported.
    func testCrashFilter_readsAndChangesTheCrash() async throws {
        startSdk { config in
            _ = config.crashes.setGlobalCrashFilterCallback(callback: globalCrashFilterCallback { crash in
                // what the filter read goes into the report, where the test finds it
                crash.segmentation["read"] = [
                    crash.segmentation["card"] as? String ?? "no card",
                    crash.metrics["_os"] as? String ?? "no system",
                    crash.breadcrumbs.joined(separator: ","),
                ]
                crash.segmentation["double"] = (crash.segmentation["items"] as? Int).map { $0 * 2 }
                crash.segmentation["card"] = nil
                crash.segmentation["filtered"] = true
                crash.metrics["_os_version"] = "hidden"
                crash.breadcrumbs.removeAll { $0.contains("card") }
                return false
            })
        }
        _ = Countly.shared.crashes().addCrashBreadcrumb(record: "opened the cart")
        _ = Countly.shared.crashes().addCrashBreadcrumb(record: "typed the card 4242")

        Countly.shared.record(CartError(reason: "declined"), segmentation: ["card": "4242", "items": 2])

        let report = try await crashReport()
        let custom = try XCTUnwrap(report["_custom"] as? [String: Any])
        XCTAssertEqual(custom["read"] as? [String], ["4242", "iOS", "opened the cart,typed the card 4242"])
        XCTAssertEqual(custom["double"] as? Int, 4)
        XCTAssertEqual(custom["filtered"] as? Bool, true)
        XCTAssertEqual(custom["items"] as? Int, 2)
        XCTAssertNil(custom["card"])
        XCTAssertEqual(report["_os_version"] as? String, "hidden")
        XCTAssertEqual(report["_logs"] as? String, "opened the cart\n")
    }

    func testExperiment_givesTheValuesOfItsVariants() async throws {
        listener.answer(
            requestsContaining: "method=ab_fetch_experiments",
            with: #"[{"id":"e1","name":"Colors","description":"","currentVariant":"B","variants":{"A":{"color":"red"},"B":{"color":"blue","size":2}}}]"#
        )
        let remoteConfig = startSdk().remoteConfig()

        _ = try await remoteConfig.testingDownloadExperimentInformation()

        let experiment = try XCTUnwrap(remoteConfig.testingGetAllExperimentInfo()["e1"])
        XCTAssertEqual(experiment.variantValues["A"]?["color"] as? String, "red")
        XCTAssertEqual(experiment.variantValues["B"]?["color"] as? String, "blue")
        XCTAssertEqual(experiment.variantValues["B"]?["size"] as? Int, 2)
    }
}

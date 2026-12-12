// Numbers inside values of any type: what Swift writes for the SDK to take a number as an integer, and what the
// SDK's numbers are when Swift reads them.
import XCTest
import Countly

final class NumberValuesTests: SdkTestCase {
    /// The result of an NPS widget carries its rating as an integer, which in Swift is an Int32.
    func testNpsResult_withAnInt32Rating_isReported() async throws {
        let countly = startSdk()
        let widget = ModuleFeedback.CountlyFeedbackWidget(widgetId: "nps-widget", type: .nps, name: "How likely", tags: [], widgetVersion: "")

        countly.feedback().reportFeedbackWidgetManually(widgetInfo: widget, widgetData: nil, widgetResult: ["rating": Int32(9), "comment": "works"])
        countly.requestQueue().attemptToSendStoredRequests()

        let request = await listener.requests(containing: "nps-widget", timeout: 5).first ?? ""
        let segmentation = try XCTUnwrap(segmentation(ofEvent: "[CLY]_nps", in: request), "the result is not in a request: \(request)")
        XCTAssertEqual(segmentation["rating"] as? Int, 9)
        XCTAssertEqual(segmentation["comment"] as? String, "works")
        XCTAssertEqual(segmentation["widget_id"] as? String, "nps-widget")
    }

    /// A number written out is a Double in a dictionary of mixed values. The SDK takes a whole number of any type as
    /// a widget's rating and reports the integer it stands for.
    func testNpsResult_withARatingWrittenOut_isReportedAsAnInteger() async throws {
        let countly = startSdk()
        let widget = ModuleFeedback.CountlyFeedbackWidget(widgetId: "nps-widget", type: .nps, name: "How likely", tags: [], widgetVersion: "")

        countly.feedback().reportFeedbackWidgetManually(widgetInfo: widget, widgetData: nil, widgetResult: ["rating": 9, "comment": "works"])
        countly.requestQueue().attemptToSendStoredRequests()

        let request = await listener.requests(containing: "nps-widget", timeout: 5).first ?? ""
        // A Swift dictionary has no order, so the rating is followed by the comment or ends the segmentation.
        let integerRating = request.range(of: #""rating":9[,}]"#, options: .regularExpression)
        XCTAssertNotNil(integerRating, "the rating is not sent as an integer: \(request)")
    }

    /// A number the SDK hands out as a value of any type is an Int32, an Int64 when it is beyond an Int32, or a
    /// Double. None of them is a Swift Int.
    func testRemoteConfigNumbers_comeBackAsInt32Int64AndDouble() async throws {
        listener.answer(requestsContaining: "method=rc", with: #"{"count":3,"big":5000000000,"ratio":0.5,"on":true}"#)
        let remoteConfig = startSdk().remoteConfig()

        _ = try await remoteConfig.downloadAllKeys()

        XCTAssertEqual(remoteConfig.getValue(key: "count").value as? Int32, 3)
        XCTAssertEqual(remoteConfig.getValue(key: "big").value as? Int64, 5_000_000_000)
        XCTAssertEqual(remoteConfig.getValue(key: "ratio").value as? Double, 0.5)
        XCTAssertEqual(remoteConfig.getValue(key: "on").value as? Bool, true)
    }
}

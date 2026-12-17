// The notification service file as a product of the Swift package: an app's notification service extension links it
// without the SDK. The file's own tests are in notification-service-ios; this one calls what an extension calls.
import CountlyNotificationService
import UserNotifications
import XCTest

final class NotificationServiceTests: XCTestCase {
    func testNotificationOfAnotherSender_isHandedOnAsItCame() {
        let content = UNMutableNotificationContent()
        content.title = "Not from Countly"
        content.userInfo = ["sender": "another"]
        let handedOn = expectation(description: "the content is handed on")

        CountlyNotificationService.didReceive(UNNotificationRequest(identifier: "1", content: content, trigger: nil)) { shown in
            XCTAssertEqual(shown.title, "Not from Countly")
            XCTAssertEqual(shown.categoryIdentifier, "")
            handedOn.fulfill()
        }

        wait(for: [handedOn], timeout: 5)
    }
}

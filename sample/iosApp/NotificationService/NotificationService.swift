// The sample's notification service extension: the system runs it for a notification sent with mutable-content,
// before the notification is shown. It hands the notification to the SDK's Swift file, which gives a Countly
// notification its buttons and its picture.
import UserNotifications

class NotificationService: UNNotificationServiceExtension {
    override func didReceive(
        _ request: UNNotificationRequest,
        withContentHandler contentHandler: @escaping (UNNotificationContent) -> Void
    ) {
        CountlyNotificationService.didReceive(request, withContentHandler: contentHandler)
    }
}

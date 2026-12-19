// The part of Countly push that runs in an iOS app's notification service extension, where the SDK itself is not
// linked: it gives a notification of the Countly server the buttons and the picture its payload names. The app adds
// this one file to its extension target and calls `CountlyNotificationService.didReceive` from its
// `UNNotificationServiceExtension`. A tap on a button reaches the app, where the SDK records it and opens its link.
import Foundation
import UserNotifications

/// What the extension reads of the Countly part of a notification's user info.
struct CountlyPayload {
    /// A button of the notification. Its number, from 1, is its place in the payload, by which the SDK finds its link.
    struct Button: Equatable {
        let number: Int
        let title: String
    }

    let id: String
    let buttons: [Button]
    let attachmentURL: URL?

    /// Nil for a notification that is not Countly's, which is one without an ID of the server's. A button without a
    /// title is left out, and so is an attachment that is not an address on the web.
    init?(userInfo: [AnyHashable: Any]) {
        guard let countly = userInfo["c"] as? [AnyHashable: Any], let id = countly["i"] as? String else {
            return nil
        }
        self.id = id

        let buttons = countly["b"] as? [Any] ?? []
        self.buttons = buttons.enumerated().compactMap { place, button in
            guard let title = (button as? [AnyHashable: Any])?["t"] as? String, !title.isEmpty else {
                return nil
            }
            return Button(number: place + 1, title: title)
        }

        let attachment = (countly["a"] as? String).flatMap { URL(string: $0) }
        attachmentURL = ["http", "https"].contains(attachment?.scheme?.lowercased()) ? attachment : nil
    }
}

public enum CountlyNotificationService {
    /// What the identifier of a button's action starts with; the button's number follows. The SDK reads the number
    /// from the action the user tapped.
    static let actionIdentifierPrefix = "CountlyActionIdentifier"

    /// What the identifier of the category of a notification's buttons starts with; the notification's ID follows.
    static let categoryIdentifierPrefix = "CountlyCategoryIdentifier"

    /// How long the download of an attachment may take, in seconds. The system gives the extension about thirty
    /// seconds for a notification and then shows it as it came, without its buttons too, so an attachment that is not
    /// there by this time is left out and the buttons are kept.
    static let attachmentTimeLimit: TimeInterval = 20

    /// To be called from the extension's `didReceive(_:withContentHandler:)`. For a notification of the Countly
    /// server it adds the buttons and the attachment that the payload names, then hands the content to
    /// `contentHandler`; any other notification is handed on as it came. Whatever fails, `contentHandler` is called
    /// once, with as much as could be done.
    public static func didReceive(_ request: UNNotificationRequest, withContentHandler contentHandler: @escaping (UNNotificationContent) -> Void) {
        didReceive(request, attachmentTimeLimit: attachmentTimeLimit, withContentHandler: contentHandler)
    }

    /// What `didReceive(_:withContentHandler:)` does, with the download of an attachment given up after
    /// `attachmentTimeLimit` seconds.
    static func didReceive(_ request: UNNotificationRequest, attachmentTimeLimit: TimeInterval, withContentHandler contentHandler: @escaping (UNNotificationContent) -> Void) {
        guard let payload = CountlyPayload(userInfo: request.content.userInfo),
              let content = request.content.mutableCopy() as? UNMutableNotificationContent
        else {
            contentHandler(request.content)
            return
        }
        let delivery = Delivery(content: content, contentHandler: contentHandler)

        guard let category = category(for: payload) else {
            addAttachment(of: payload, to: delivery, within: attachmentTimeLimit)
            return
        }
        content.categoryIdentifier = category.identifier
        register(category) {
            addAttachment(of: payload, to: delivery, within: attachmentTimeLimit)
        }
    }

    /// An action for each button of the notification, which brings the app to the foreground when tapped.
    static func actions(for payload: CountlyPayload) -> [UNNotificationAction] {
        payload.buttons.map { button in
            UNNotificationAction(identifier: actionIdentifierPrefix + String(button.number), title: button.title, options: .foreground)
        }
    }

    /// The category that gives the notification its buttons; nil for a notification without buttons.
    static func category(for payload: CountlyPayload) -> UNNotificationCategory? {
        let actions = actions(for: payload)
        guard !actions.isEmpty else {
            return nil
        }
        return UNNotificationCategory(identifier: categoryIdentifierPrefix + payload.id, actions: actions, intentIdentifiers: [])
    }

    /// The categories to register for `category` to be among them: the app's own stay, and the ones of earlier
    /// Countly notifications go, so that their number does not grow with every notification.
    static func mergedCategories(_ existing: Set<UNNotificationCategory>, adding category: UNNotificationCategory) -> Set<UNNotificationCategory> {
        existing.filter { !$0.identifier.hasPrefix(categoryIdentifierPrefix) }.union([category])
    }

    /// Registers `category` with the notification centre, next to the app's own categories, then calls `next`. This
    /// is the one function that calls the centre.
    private static func register(_ category: UNNotificationCategory, then next: @escaping @Sendable () -> Void) {
        let registration = Registration(category: category)
        UNUserNotificationCenter.current().getNotificationCategories { existing in
            UNUserNotificationCenter.current().setNotificationCategories(mergedCategories(existing, adding: registration.category))
            // The Countly iOS SDK lets a hundredth of a second pass between setting the categories and handing the
            // content on, and so does this.
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.01, execute: next)
        }
    }

    /// Downloads the attachment the payload names and attaches it, then hands the content on; without one, or when
    /// the download fails or takes longer than `timeLimit` seconds, the content is handed on without it.
    private static func addAttachment(of payload: CountlyPayload, to delivery: Delivery, within timeLimit: TimeInterval) {
        guard let url = payload.attachmentURL else {
            delivery.finish()
            return
        }

        let configuration = URLSessionConfiguration.default
        configuration.timeoutIntervalForResource = timeLimit
        let session = URLSession(configuration: configuration)
        let download = session.downloadTask(with: url) { location, response, error in
            if let location, error == nil, isSuccessful(response) {
                let name = attachmentFileName(id: payload.id, suggested: response?.suggestedFilename, url: response?.url ?? url)
                attach(fileAt: location, named: name, to: delivery.content)
            } else {
                log("The attachment was not downloaded: \(error?.localizedDescription ?? "the server answered with an error")")
            }
            delivery.finish()
        }
        download.resume()
        // the session ends with its one download
        session.finishTasksAndInvalidate()
    }

    /// Whether `response` is a web server's answer that brought what was asked for, and not a page about an error.
    static func isSuccessful(_ response: URLResponse?) -> Bool {
        guard let status = (response as? HTTPURLResponse)?.statusCode else {
            return false
        }
        return (200..<300).contains(status)
    }

    /// The name of the file that the downloaded attachment is kept under: the notification's ID, then the name the
    /// server's answer suggests, or else the last part of the address. The system tells by the name's ending what
    /// kind of file it is.
    static func attachmentFileName(id: String, suggested: String?, url: URL) -> String {
        "\(id)-\(suggested ?? url.lastPathComponent)".replacingOccurrences(of: "/", with: "_")
    }

    /// Moves the downloaded file at `location` into the temporary directory under `name`, in place of a file left
    /// there under that name, and makes it the attachment of `content`. When the file can not be moved, or the system
    /// does not take it for a picture, a sound or a video, `content` stays without an attachment and the file does
    /// not stay in the directory.
    static func attach(fileAt location: URL, named name: String, to content: UNMutableNotificationContent) {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(name)
        do {
            try? FileManager.default.removeItem(at: file)
            try FileManager.default.moveItem(at: location, to: file)
            content.attachments = [try UNNotificationAttachment(identifier: name, url: file, options: nil)]
        } catch {
            try? FileManager.default.removeItem(at: file)
            log("The attachment was not added: \(error.localizedDescription)")
        }
    }

    /// Writes `message` to the device's log in a debug build, as the Countly iOS SDK's extension code does.
    private static func log(_ message: String) {
        #if DEBUG
        NSLog("[CountlyNSE] %@", message)
        #endif
    }
}

/// A notification's content on its way through the extension, and where it goes at the end. The system's callbacks
/// hand it on from one to the next, so no two of them use it at once.
private final class Delivery: @unchecked Sendable {
    let content: UNMutableNotificationContent
    private let contentHandler: (UNNotificationContent) -> Void

    init(content: UNMutableNotificationContent, contentHandler: @escaping (UNNotificationContent) -> Void) {
        self.content = content
        self.contentHandler = contentHandler
    }

    func finish() {
        contentHandler(content)
    }
}

/// A category on its way to the notification centre, whose answer comes on a queue of its own. A category does not
/// change once it is made.
private struct Registration: @unchecked Sendable {
    let category: UNNotificationCategory
}

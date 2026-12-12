// Tests for the Swift file of the notification service extension: what it reads from a notification's payload, the
// actions and the category it makes of the buttons, which categories it leaves registered, the file it attaches, and
// the way of a notification without buttons through it, and how long it waits for an attachment. A test process has
// no notification centre, so the one function that calls the centre is not run here, and neither is a download that
// brings a file.
import UserNotifications
import XCTest

@testable import CountlyNotificationService

final class CountlyNotificationServiceTests: XCTestCase {
    /// The user info of a notification of the server's with `payload` as its Countly part.
    private func userInfo(_ payload: Any) -> [AnyHashable: Any] {
        ["aps": ["alert": "A message"], "c": payload]
    }

    private func payload(_ countly: [String: Any]) throws -> CountlyPayload {
        try XCTUnwrap(CountlyPayload(userInfo: userInfo(countly)))
    }

    private func category(_ identifier: String) -> UNNotificationCategory {
        UNNotificationCategory(identifier: identifier, actions: [], intentIdentifiers: [])
    }

    /// A picture of one pixel, as a download leaves it: in a file whose name says nothing about what it is.
    private func downloadedPicture() throws -> URL {
        let png = try XCTUnwrap(Data(base64Encoded: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg=="))
        let location = FileManager.default.temporaryDirectory.appendingPathComponent("CFNetworkDownload-\(UUID().uuidString).tmp")
        try png.write(to: location)
        return location
    }

    // The payload

    func testPayload_readsIdButtonsAndAttachment() throws {
        let payload = try payload([
            "i": "id-1",
            "l": "https://example.com/offer",
            "b": [["t": "Yes", "l": "https://example.com/yes"], ["t": "No", "l": "https://example.com/no"]],
            "a": "https://example.com/picture.png",
        ])

        XCTAssertEqual(payload.id, "id-1")
        XCTAssertEqual(payload.buttons, [CountlyPayload.Button(number: 1, title: "Yes"), CountlyPayload.Button(number: 2, title: "No")])
        XCTAssertEqual(payload.attachmentURL, URL(string: "https://example.com/picture.png"))
    }

    func testPayload_withoutAnId_isNil() {
        XCTAssertNil(CountlyPayload(userInfo: ["aps": ["alert": "A message"]]))
        XCTAssertNil(CountlyPayload(userInfo: userInfo(["b": [["t": "Yes"]], "a": "https://example.com/picture.png"])))
        XCTAssertNil(CountlyPayload(userInfo: userInfo("text")))
        XCTAssertNil(CountlyPayload(userInfo: userInfo(["i": 7])))
    }

    func testPayload_buttonsAndAttachmentOfTheWrongTypes_areLeftOut() throws {
        let nothingUsable = try payload(["i": "id-1", "b": "text", "a": 7])
        XCTAssertEqual(nothingUsable.id, "id-1")
        XCTAssertEqual(nothingUsable.buttons, [])
        XCTAssertNil(nothingUsable.attachmentURL)

        XCTAssertEqual(try payload(["i": "id-1"]).buttons, [])
        XCTAssertNil(try payload(["i": "id-1"]).attachmentURL)
        XCTAssertNil(try payload(["i": "id-1", "a": ""]).attachmentURL)
    }

    /// The SDK finds the link of a tapped button by the button's place in the payload, so a button keeps its number
    /// when one before it is left out.
    func testPayload_aButtonWithoutATitle_isLeftOutAndTheOthersKeepTheirNumbers() throws {
        let payload = try payload(["i": "id-1", "b": [["l": "https://example.com/1"], "text", ["t": 7], ["t": ""], ["t": "Fifth"]]])

        XCTAssertEqual(payload.buttons, [CountlyPayload.Button(number: 5, title: "Fifth")])
        XCTAssertEqual(CountlyNotificationService.actions(for: payload).map(\.identifier), ["CountlyActionIdentifier5"])
    }

    /// Only a picture from the web is downloaded: an address of another kind names a file of the device, or nothing.
    func testPayload_anAttachmentThatIsNotOnTheWeb_isLeftOut() throws {
        XCTAssertEqual(try payload(["i": "id-1", "a": "http://example.com/picture.png"]).attachmentURL, URL(string: "http://example.com/picture.png"))
        XCTAssertEqual(try payload(["i": "id-1", "a": "HTTPS://example.com/picture.png"]).attachmentURL, URL(string: "HTTPS://example.com/picture.png"))

        XCTAssertNil(try payload(["i": "id-1", "a": "file:///etc/passwd"]).attachmentURL)
        XCTAssertNil(try payload(["i": "id-1", "a": "picture.png"]).attachmentURL)
        XCTAssertNil(try payload(["i": "id-1", "a": "data:image/png;base64,AAAA"]).attachmentURL)
    }

    // The buttons

    func testActions_areNumberedFromOne_andOpenTheApp() throws {
        let actions = CountlyNotificationService.actions(for: try payload(["i": "id-1", "b": [["t": "Yes"], ["t": "No"]]]))

        XCTAssertEqual(actions.map(\.identifier), ["CountlyActionIdentifier1", "CountlyActionIdentifier2"])
        XCTAssertEqual(actions.map(\.title), ["Yes", "No"])
        XCTAssertEqual(actions.map(\.options), [.foreground, .foreground])
    }

    func testCategory_isNamedAfterTheNotification() throws {
        let payload = try payload(["i": "id-1", "b": [["t": "Yes"], ["t": "No"]]])

        let category = try XCTUnwrap(CountlyNotificationService.category(for: payload))

        XCTAssertEqual(category.identifier, "CountlyCategoryIdentifierid-1")
        XCTAssertEqual(category.actions.map(\.identifier), ["CountlyActionIdentifier1", "CountlyActionIdentifier2"])
        XCTAssertEqual(category.actions.map(\.title), ["Yes", "No"])
    }

    func testCategory_withoutButtons_isNil() throws {
        XCTAssertNil(CountlyNotificationService.category(for: try payload(["i": "id-1"])))
        XCTAssertNil(CountlyNotificationService.category(for: try payload(["i": "id-1", "b": [["l": "https://example.com/1"]]])))
    }

    /// The categories are the app's as much as the SDK's: the app's stay, and of the SDK's only the one of the
    /// notification at hand, so that their number does not grow with every notification.
    func testMergedCategories_keepTheAppsAndReplaceEarlierCountlyOnes() {
        let existing: Set = [category("AppsOwn"), category("AnotherOfTheApps"), category("CountlyCategoryIdentifierid-0")]

        let merged = CountlyNotificationService.mergedCategories(existing, adding: category("CountlyCategoryIdentifierid-1"))

        XCTAssertEqual(Set(merged.map(\.identifier)), ["AppsOwn", "AnotherOfTheApps", "CountlyCategoryIdentifierid-1"])
        XCTAssertEqual(Set(CountlyNotificationService.mergedCategories([], adding: category("CountlyCategoryIdentifierid-1")).map(\.identifier)), ["CountlyCategoryIdentifierid-1"])
    }

    // The attachment

    func testAttachmentFileName_usesTheSuggestedNameOrTheLastPathComponent() throws {
        let url = try XCTUnwrap(URL(string: "https://example.com/media/picture.png?size=large"))

        XCTAssertEqual(CountlyNotificationService.attachmentFileName(id: "id-1", suggested: "offer.jpg", url: url), "id-1-offer.jpg")
        XCTAssertEqual(CountlyNotificationService.attachmentFileName(id: "id-1", suggested: nil, url: url), "id-1-picture.png")
    }

    /// The name becomes a file in the temporary directory, and has to stay one whatever the payload and the server say.
    func testAttachmentFileName_isOneFileNameWhateverItIsMadeOf() throws {
        let url = try XCTUnwrap(URL(string: "https://example.com/picture.png"))

        XCTAssertEqual(CountlyNotificationService.attachmentFileName(id: "../../id", suggested: "a/b.png", url: url), ".._.._id-a_b.png")
    }

    func testAttach_movesTheFileAndAttachesIt() throws {
        let location = try downloadedPicture()
        let name = "\(UUID().uuidString)-picture.png"
        let content = UNMutableNotificationContent()

        CountlyNotificationService.attach(fileAt: location, named: name, to: content)

        XCTAssertFalse(FileManager.default.fileExists(atPath: location.path))
        XCTAssertEqual(content.attachments.map(\.identifier), [name])
    }

    /// An extension that the system ended before it was done can leave a file behind, and a later download of the same
    /// notification gets the same name.
    func testAttach_overAFileOfTheSameNameLeftFromBefore_attachesTheDownloadedOne() throws {
        let name = "\(UUID().uuidString)-picture.png"
        let left = FileManager.default.temporaryDirectory.appendingPathComponent(name)
        try Data("<html>Not found</html>".utf8).write(to: left)
        addTeardownBlock { try? FileManager.default.removeItem(at: left) }
        let content = UNMutableNotificationContent()

        CountlyNotificationService.attach(fileAt: try downloadedPicture(), named: name, to: content)

        XCTAssertEqual(content.attachments.map(\.identifier), [name])
    }

    /// What was downloaded is whatever the address gave: when the system does not take it for a picture, a sound or a
    /// video, the notification goes on without it.
    func testAttach_aFileTheSystemDoesNotTake_attachesNothing() throws {
        let location = FileManager.default.temporaryDirectory.appendingPathComponent("CFNetworkDownload-\(UUID().uuidString).tmp")
        try Data("<html>Not found</html>".utf8).write(to: location)
        let page = "\(UUID().uuidString)-missing.html"
        addTeardownBlock { try? FileManager.default.removeItem(at: FileManager.default.temporaryDirectory.appendingPathComponent(page)) }
        let content = UNMutableNotificationContent()

        CountlyNotificationService.attach(fileAt: location, named: page, to: content)
        // and a download that is no longer where it was
        CountlyNotificationService.attach(fileAt: location, named: "\(UUID().uuidString)-gone.png", to: content)

        XCTAssertEqual(content.attachments, [])
    }

    /// A file the system did not take is of no use to the notification: it does not stay in the temporary directory.
    func testAttach_aFileTheSystemDoesNotTake_isRemoved() throws {
        let location = FileManager.default.temporaryDirectory.appendingPathComponent("CFNetworkDownload-\(UUID().uuidString).tmp")
        try Data("<html>Not found</html>".utf8).write(to: location)
        let moved = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString)-missing.html")
        addTeardownBlock { try? FileManager.default.removeItem(at: moved) }

        CountlyNotificationService.attach(fileAt: location, named: moved.lastPathComponent, to: UNMutableNotificationContent())

        XCTAssertFalse(FileManager.default.fileExists(atPath: moved.path))
        XCTAssertFalse(FileManager.default.fileExists(atPath: location.path))
    }

    /// A server that has no such picture answers with a page that says so, which is not the picture.
    func testDownloadedFile_ofAnAnswerThatIsAnError_isNotUsed() throws {
        let url = try XCTUnwrap(URL(string: "https://example.com/picture.png"))
        func answer(_ status: Int) -> URLResponse? {
            HTTPURLResponse(url: url, statusCode: status, httpVersion: nil, headerFields: nil)
        }

        XCTAssertTrue(CountlyNotificationService.isSuccessful(answer(200)))
        XCTAssertTrue(CountlyNotificationService.isSuccessful(answer(299)))
        XCTAssertFalse(CountlyNotificationService.isSuccessful(answer(404)))
        XCTAssertFalse(CountlyNotificationService.isSuccessful(answer(500)))
        XCTAssertFalse(CountlyNotificationService.isSuccessful(answer(199)))
        XCTAssertFalse(CountlyNotificationService.isSuccessful(answer(300)))
        XCTAssertFalse(CountlyNotificationService.isSuccessful(nil))
        XCTAssertFalse(CountlyNotificationService.isSuccessful(URLResponse(url: url, mimeType: nil, expectedContentLength: 0, textEncodingName: nil)))
    }

    // A notification that is not Countly's

    func testDidReceive_forANotificationThatIsNotCountlys_handsTheContentOnUnchanged() {
        let content = UNMutableNotificationContent()
        content.title = "The app's own"
        content.body = "A message"
        content.categoryIdentifier = "AppsOwn"
        content.userInfo = ["aps": ["alert": "A message"], "app": ["id": 1]]
        let request = UNNotificationRequest(identifier: "request-1", content: content, trigger: nil)
        var handedOn: [UNNotificationContent] = []

        CountlyNotificationService.didReceive(request) { handedOn.append($0) }

        XCTAssertEqual(handedOn.count, 1)
        XCTAssertEqual(handedOn.first?.title, "The app's own")
        XCTAssertEqual(handedOn.first?.body, "A message")
        XCTAssertEqual(handedOn.first?.categoryIdentifier, "AppsOwn")
        XCTAssertEqual(handedOn.first?.attachments, [])
        XCTAssertEqual(handedOn.first?.userInfo.count, 2)
    }

    // A notification of the server's

    /// The request of a notification of the server's with `payload` as its Countly part.
    private func countlyRequest(_ payload: [String: Any]) -> UNNotificationRequest {
        let content = UNMutableNotificationContent()
        content.title = "From the server"
        content.body = "A message"
        content.userInfo = userInfo(payload)
        return UNNotificationRequest(identifier: "request-1", content: content, trigger: nil)
    }

    /// Without buttons there is no category to register, and without an attachment nothing to download.
    func testDidReceive_forACountlyNotificationWithoutButtonsOrAttachment_handsTheContentOnAtOnce() {
        var handedOn: [UNNotificationContent] = []

        CountlyNotificationService.didReceive(countlyRequest(["i": "id-1", "l": "https://example.com/offer"])) { handedOn.append($0) }

        XCTAssertEqual(handedOn.count, 1)
        XCTAssertEqual(handedOn.first?.title, "From the server")
        XCTAssertEqual(handedOn.first?.body, "A message")
        XCTAssertEqual(handedOn.first?.categoryIdentifier, "")
        XCTAssertEqual(handedOn.first?.attachments, [])
    }

    /// Nothing listens at the attachment's address, so the download fails as soon as it starts.
    func testDidReceive_forACountlyNotificationWhoseAttachmentCanNotBeDownloaded_handsTheContentOnWithoutIt() {
        let handed = expectation(description: "the content is handed on")
        let handedOn = HandedOn()

        CountlyNotificationService.didReceive(countlyRequest(["i": "id-1", "a": "http://127.0.0.1:1/picture.png"])) { content in
            handedOn.add(content)
            handed.fulfill()
        }

        wait(for: [handed], timeout: 30)
        XCTAssertEqual(handedOn.contents.count, 1)
        XCTAssertEqual(handedOn.contents.first?.title, "From the server")
        XCTAssertEqual(handedOn.contents.first?.attachments, [])
    }

    /// The system shows a notification as it came once the extension's time is over, so an attachment that does not
    /// arrive is given up before that.
    func testDidReceive_forACountlyNotificationWhoseAttachmentDoesNotArrive_handsTheContentOnWhenItsTimeIsOver() throws {
        let server = try SilentServer()
        let handed = expectation(description: "the content is handed on")
        let handedOn = HandedOn()

        CountlyNotificationService.didReceive(countlyRequest(["i": "id-1", "a": "http://127.0.0.1:\(server.port)/picture.png"]), attachmentTimeLimit: 1) { content in
            handedOn.add(content)
            handed.fulfill()
        }

        wait(for: [handed], timeout: 10)
        XCTAssertEqual(handedOn.contents.count, 1)
        XCTAssertEqual(handedOn.contents.first?.title, "From the server")
        XCTAssertEqual(handedOn.contents.first?.attachments, [])
    }

    /// An app's extension gets the time limit that leaves the system's thirty seconds room for the rest.
    func testAttachmentTimeLimit_isWellUnderTheExtensionsThirtySeconds() {
        XCTAssertEqual(CountlyNotificationService.attachmentTimeLimit, 20)
    }
}

/// A server on this computer that takes a connection and never answers it.
private final class SilentServer {
    let port: UInt16
    private let descriptor: Int32

    init() throws {
        let descriptor = socket(AF_INET, SOCK_STREAM, 0)
        var address = sockaddr_in()
        address.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        address.sin_family = sa_family_t(AF_INET)
        address.sin_addr.s_addr = inet_addr("127.0.0.1")
        let size = socklen_t(MemoryLayout<sockaddr_in>.size)
        let bound = withUnsafePointer(to: &address) { $0.withMemoryRebound(to: sockaddr.self, capacity: 1) { bind(descriptor, $0, size) } }
        var length = size
        let named = withUnsafeMutablePointer(to: &address) { $0.withMemoryRebound(to: sockaddr.self, capacity: 1) { getsockname(descriptor, $0, &length) } }
        guard descriptor >= 0, bound == 0, named == 0, listen(descriptor, 1) == 0 else {
            throw POSIXError(.EADDRNOTAVAIL)
        }
        self.descriptor = descriptor
        port = UInt16(bigEndian: address.sin_port)
    }

    deinit {
        close(descriptor)
    }
}

/// The contents a test was handed, which come on a queue of the download's.
private final class HandedOn: @unchecked Sendable {
    private let lock = NSLock()
    private var handed: [UNNotificationContent] = []

    var contents: [UNNotificationContent] {
        lock.withLock { handed }
    }

    func add(_ content: UNNotificationContent) {
        lock.withLock { handed.append(content) }
    }
}

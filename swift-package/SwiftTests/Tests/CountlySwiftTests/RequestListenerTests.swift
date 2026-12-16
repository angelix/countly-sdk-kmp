// The listener the Swift tests use for their server: what a request meets that is on its way when the listener stops,
// and what a test gets when the listener cannot listen.
import XCTest
import Network
import RequestListener

final class RequestListenerTests: XCTestCase {
    /// A test stops its listener right after it halts the SDK, while the SDK's last request may be on its way. That
    /// request has to end at once, answered or failed: the SDK sends the requests of its next start after it.
    func testARequestOnItsWayWhenTheListenerStops_doesNotWaitOutItsTimeLimit() async throws {
        let configuration = URLSessionConfiguration.ephemeral
        // Far above the seconds for which a busy machine holds the test process up, so that only a request that nobody
        // answers reaches the limit.
        configuration.timeoutIntervalForRequest = 30
        let timedOut = "timed out"
        var outcomes: [String: Int] = [:]

        // The moment of the stop moves across the first milliseconds of the request, where the request is between
        // reaching the listener and being read by it.
        for round in 0..<400 {
            let session = URLSession(configuration: configuration)
            var listener: RequestListener? = try RequestListener()
            let url = try XCTUnwrap(URL(string: listener!.url + "/i?round=\(round)"))

            async let outcome: String = {
                do {
                    _ = try await session.data(from: url)
                    return "answered"
                } catch URLError.timedOut {
                    return timedOut
                } catch {
                    return "failed"
                }
            }()
            try await Task.sleep(nanoseconds: UInt64(round % 40) * 100_000)
            listener!.stop()
            listener = nil

            let ended = await outcome
            outcomes[ended, default: 0] += 1
            session.invalidateAndCancel()
            // One request that waited fails the test, and each later one that waits would take as long again.
            if ended == timedOut { break }
        }

        XCTAssertNil(outcomes[timedOut], "requests waited out their time limit; all outcomes: \(outcomes)")
    }

    /// A listener that cannot listen has no address for the SDK. Making it has to fail, where the test that asked for it
    /// sees why: an address that nothing answers at only shows later, as requests that fail.
    func testAListenerThatCannotListen_isNotHandedOut() throws {
        let listening = try RequestListener()
        defer { listening.stop() }
        let taken = try XCTUnwrap(URL(string: listening.url)?.port)

        XCTAssertThrowsError(try RequestListener(port: UInt16(taken))) { error in
            XCTAssertEqual(error as? NWError, .posix(.EADDRINUSE))
        }
    }
}

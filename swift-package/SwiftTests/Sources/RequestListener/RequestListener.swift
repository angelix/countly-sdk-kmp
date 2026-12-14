// A local HTTP listener for the Swift tests: it answers every request the way a Countly server that accepted it
// does, and keeps what each request carried, so a test can wait for a request the SDK makes and read its parameters.
import Foundation
import Network

public final class RequestListener: @unchecked Sendable {
    private let listener: NWListener
    private let queue = DispatchQueue(label: "ly.count.kmp.swifttests.RequestListener")

    /// The parameters of each request received, decoded; read and written on `queue`.
    private var received: [String] = []

    /// The answers of the requests that are not answered with `{"result":"Success"}`, each with the text that
    /// its requests contain; read and written on `queue`.
    private var answers: [(part: String, body: String)] = []

    /// The connections that are open; read and written on `queue`.
    private var open: [ObjectIdentifier: NWConnection] = [:]

    /// Starts listening on a port of the loopback address: on `port`, or on a free one when it is 0.
    public init(port: UInt16 = 0) throws {
        let parameters = NWParameters.tcp
        parameters.requiredLocalEndpoint = NWEndpoint.hostPort(host: "127.0.0.1", port: NWEndpoint.Port(integerLiteral: port))
        listener = try NWListener(using: parameters)
        let started = DispatchSemaphore(value: 0)
        listener.stateUpdateHandler = { state in
            switch state {
            case .ready, .failed, .cancelled: started.signal()
            default: break
            }
        }
        listener.newConnectionHandler = { [weak self] connection in
            // A connection handed over once the listener is released is cut off as the open ones were: left alone, it
            // would stay open with nobody to answer it.
            guard let self else { return connection.cancel() }
            self.serve(connection)
        }
        listener.start(queue: queue)
        _ = started.wait(timeout: .now() + 5)
        // A listener that is not ready has port 0, an address that nothing answers at.
        switch listener.state {
        case .ready:
            return
        case .failed(let error):
            listener.cancel()
            throw error
        default:
            listener.cancel()
            throw NWError.posix(.ETIMEDOUT)
        }
    }

    /// The server URL to give the SDK.
    public var url: String { "http://127.0.0.1:\(listener.port!.rawValue)" }

    /// The parameters of the requests received so far that contain `text`, waiting up to `timeout` for the first.
    public func requests(containing text: String, timeout: TimeInterval = 10) async -> [String] {
        let deadline = Date().addingTimeInterval(timeout)
        while true {
            let matching = queue.sync { received.filter { $0.contains(text) } }
            if !matching.isEmpty || Date() >= deadline { return matching }
            try? await Task.sleep(nanoseconds: 50_000_000)
        }
    }

    /// Makes `body` the answer to every request that contains `part`.
    public func answer(requestsContaining part: String, with body: String) {
        queue.sync { answers.append((part, body)) }
    }

    /// Stops listening; requests made afterwards find no server. A request on its way is cut off, so the SDK hears
    /// at once that it failed and does not wait out its time limit.
    public func stop() {
        listener.cancel()
        queue.sync { open.values.forEach(close) }
    }

    private func serve(_ connection: NWConnection) {
        open[ObjectIdentifier(connection)] = connection
        connection.start(queue: queue)
        read(connection, buffered: Data())
    }

    private func close(_ connection: NWConnection) {
        open[ObjectIdentifier(connection)] = nil
        connection.cancel()
    }

    /// Reads until the request's head and the body its Content-Length announces are complete, then answers.
    private func read(_ connection: NWConnection, buffered: Data) {
        connection.receive(minimumIncompleteLength: 1, maximumLength: 1 << 20) { [weak self] data, _, isComplete, error in
            guard let self, self.open[ObjectIdentifier(connection)] != nil else { return connection.cancel() }
            var buffer = buffered
            if let data { buffer.append(data) }
            if let request = Self.completeRequest(in: buffer) {
                self.received.append(request)
                self.answer(connection, to: request)
            } else if isComplete || error != nil {
                self.close(connection)
            } else {
                self.read(connection, buffered: buffer)
            }
        }
    }

    /// The decoded parameters of the request in `buffer`: its query and its body, or nil while it is incomplete.
    private static func completeRequest(in buffer: Data) -> String? {
        guard let headEnd = buffer.range(of: Data("\r\n\r\n".utf8)) else { return nil }
        let head = String(decoding: buffer[..<headEnd.lowerBound], as: UTF8.self)
        let lines = head.components(separatedBy: "\r\n")
        let contentLength = lines.dropFirst().compactMap { line -> Int? in
            let parts = line.split(separator: ":", maxSplits: 1)
            guard parts.count == 2, parts[0].lowercased() == "content-length" else { return nil }
            return Int(parts[1].trimmingCharacters(in: .whitespaces))
        }.first ?? 0
        let body = buffer[headEnd.upperBound...]
        guard body.count >= contentLength else { return nil }
        let target = lines.first?.split(separator: " ").dropFirst().first.map(String.init) ?? ""
        let query = target.split(separator: "?", maxSplits: 1).dropFirst().first.map(String.init) ?? ""
        let parameters = [query, String(decoding: body.prefix(contentLength), as: UTF8.self)].filter { !$0.isEmpty }.joined(separator: "&")
        return parameters.replacingOccurrences(of: "+", with: " ").removingPercentEncoding ?? parameters
    }

    private func answer(_ connection: NWConnection, to request: String) {
        let body = answers.first { request.contains($0.part) }?.body ?? #"{"result":"Success"}"#
        let response = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: \(body.utf8.count)\r\nConnection: close\r\n\r\n\(body)"
        connection.send(content: Data(response.utf8), completion: .contentProcessed { [weak self] _ in
            connection.cancel()
            self?.open[ObjectIdentifier(connection)] = nil
        })
    }
}

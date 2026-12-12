// What a test collected from an asynchronous sequence, such as a flow of the SDK, with a wait for what is expected of it.
import Foundation

actor Collected<Value: Sendable & Equatable> {
    private(set) var values: [Value] = []

    func append(_ value: Value) {
        values.append(value)
    }

    /// Whether the values collected are `expected`, waiting up to `timeout` seconds for them to be.
    func become(_ expected: [Value], timeout: TimeInterval = 5) async -> Bool {
        await wait(timeout) { $0 == expected }
    }

    /// Whether a value that passes `test` was collected, waiting up to `timeout` seconds for one.
    func hold(timeout: TimeInterval, where test: @Sendable (Value) -> Bool) async -> Bool {
        await wait(timeout) { $0.contains(where: test) }
    }

    private func wait(_ timeout: TimeInterval, until condition: ([Value]) -> Bool) async -> Bool {
        let deadline = Date().addingTimeInterval(timeout)
        while !condition(values) && Date() < deadline {
            try? await Task.sleep(nanoseconds: 20_000_000)
        }
        return condition(values)
    }
}

// What the generated API gives a Swift app beyond plain calls: callbacks written in Swift, calls that are awaited, and
// flows read as asynchronous sequences.
import XCTest
import Countly
import KotlinStdlib

final class CallbacksAndFlowsTests: SdkTestCase {
    func testCrashFilterWrittenInSwift_changesTheReport() async {
        let countly = startSdk { config in
            _ = config.crashes.setGlobalCrashFilterCallback(callback: globalCrashFilterCallback { crash in
                crash.setCrashSegmentation(crashSegmentation: ["from": "swift"])
                return false
            })
        }

        _ = countly.crashes().recordHandledException(exception: ExportedKotlinPackages.kotlin.Throwable(message: "made in Swift"))
        countly.requestQueue().attemptToSendStoredRequests()

        let request = await listener.requests(containing: "made in Swift", timeout: 10).first ?? ""
        XCTAssertTrue(request.contains(#""from":"swift""#), "the filter's segmentation is not in the request: \(request)")
    }

    /// A filter written in Swift reads the crash's stack trace and whether it is fatal.
    func testCrashFilterWrittenInSwift_readsTheCrash() async {
        let seen = Collected<String>()
        let countly = startSdk { config in
            _ = config.crashes.setGlobalCrashFilterCallback(callback: globalCrashFilterCallback { crash in
                let fatal = crash.getFatal()
                let firstLine = String(crash.getStackTrace().prefix { $0 != "\n" })
                Task { await seen.append("fatal: \(fatal), trace: \(firstLine)") }
                return false
            })
        }

        _ = countly.crashes().recordHandledException(exception: ExportedKotlinPackages.kotlin.Throwable(message: "read in Swift"))

        let read = await seen.become(["fatal: false, trace: kotlin.Throwable: read in Swift"])
        let values = await seen.values
        XCTAssertTrue(read, "the filter saw: \(values)")
    }

    func testRemoteConfigDownload_async_reportsTheFailureOfAnUnreachableServer() async throws {
        let countly = startSdk()
        listener.stop()

        let result = try await countly.remoteConfig().downloadAllKeys()

        XCTAssertNotEqual(result.requestResult, .Success)
        XCTAssertNotNil(result.error)
    }

    /// The listener answers every request with {"result":"Success"}, which a download stores as the value of "result".
    func testRemoteConfigValue_comesBackAsASwiftString() async throws {
        let remoteConfig = startSdk().remoteConfig()

        _ = try await remoteConfig.downloadAllKeys()

        XCTAssertEqual(remoteConfig.getValue(key: "result").value as? String, "Success")
    }

    /// An array of the SDK comes to Swift as Kotlin's `Array`, which is read by its size and by index.
    func testVariantsOfAKey_comeAsAKotlinArray() async throws {
        listener.answer(requestsContaining: "method=ab_fetch_variants", with: #"{"button":[{"name":"blue"},{"name":"red"}]}"#)
        let remoteConfig = startSdk().remoteConfig()

        _ = try await remoteConfig.testingDownloadVariantInformation()

        let variants = remoteConfig.testingGetVariantsForKey(key: "button")
        XCTAssertEqual(variants?.size, 2)
        XCTAssertEqual(variants?[1] as? String, "red")
        XCTAssertEqual(remoteConfig.testingGetAllVariants()["button"]?.size, 2)
    }

    func testRemoteConfigDownload_callback_reportsTheFailureOfAnUnreachableServer() async {
        let countly = startSdk()
        listener.stop()
        let heard = expectation(description: "the callback hears the download end")

        countly.remoteConfig().downloadAllKeys(callback: rcDownloadCallback { result, error, _, _ in
            XCTAssertNotEqual(result, .Success)
            XCTAssertNotNil(error)
            heard.fulfill()
        })

        await fulfillment(of: [heard], timeout: 40)
    }

    /// The flow gives its value at once and each change after it, and cancelling the task ends the collection.
    func testInitializedFlow_followsInitAndHalt() async throws {
        let seen = Collected<Bool>()
        let ended = expectation(description: "the collection ends when its task is cancelled")
        let initialized = countly.initialized
        let collecting = Task {
            do {
                for try await value in initialized.asAsyncSequence() {
                    await seen.append(value)
                }
            } catch {}
            ended.fulfill()
        }

        let before = await seen.become([false])
        startSdk()
        let started = await seen.become([false, true])
        countly.halt()
        let halted = await seen.become([false, true, false])
        collecting.cancel()

        XCTAssertTrue(before)
        XCTAssertTrue(started)
        XCTAssertTrue(halted)
        await fulfillment(of: [ended], timeout: 5)
    }

    /// What the SDK's state flows hold comes to Swift as Swift values and as the SDK's own types.
    func testStateFlows_giveWhatTheyHoldToSwift() async throws {
        let countly = startSdk { config in
            _ = config.setRequiresConsent(shouldRequireConsent: true).setConsentEnabled(featureNames: ["events", "remote-config"])
        }

        _ = try await countly.remoteConfig().downloadAllKeys()

        XCTAssertEqual(countly.consent().state.value["events"], true)
        XCTAssertEqual(countly.consent().state.value["views"], false)
        XCTAssertEqual(countly.deviceId().state.value.id, deviceId)
        XCTAssertEqual(countly.remoteConfig().cachedValues.value["result"]?.value as? String, "Success")
        XCTAssertFalse(countly.sessions().isRunning.value)
    }

    /// Nothing is replayed to a late collector, so events are recorded until a line that names one is collected.
    func testLogMessages_arriveAsAnAsyncSequence() async {
        let lines = Collected<String>()
        let countly = startSdk()
        let logMessages = countly.logMessages
        let collecting = Task {
            do {
                for try await line in logMessages.asAsyncSequence() {
                    await lines.append(line.message)
                }
            } catch {}
        }

        var arrived = false
        for _ in 0..<50 where !arrived {
            countly.events().recordEvent(key: "logged")
            arrived = await lines.hold(timeout: 0.1) { $0.contains("[logged]") }
        }
        collecting.cancel()

        XCTAssertTrue(arrived)
    }

    func testUserProfileAndViews_reachTheServer() async {
        let countly = startSdk()

        countly.userProfile().setProperty(key: "plan", value: "swift")
        countly.userProfile().save()
        let viewId = countly.views().startView(viewName: "swift_view")
        countly.views().stopViewWithName(viewName: "swift_view")
        countly.requestQueue().attemptToSendStoredRequests()

        XCTAssertNotNil(viewId)
        let userDetails = await listener.requests(containing: #""plan":"swift""#, timeout: 10)
        XCTAssertFalse(userDetails.isEmpty)
        let views = await listener.requests(containing: "swift_view", timeout: 10)
        XCTAssertFalse(views.isEmpty)
    }
}

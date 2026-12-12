// Tests that a remote config download's answer, which arrives on a background thread, applies as one step against
// the app's calls on other threads: an answer arriving while the app changes the device ID without merge, after the
// change cleared the stored values and before it set the next ID, is not stored as the next user's values. It runs
// on the JVM, where the test can hold the change on a thread of its own at a chosen point.
package ly.count.kmp.sdk

import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RemoteConfigAnswerJvmTest {
    @Test
    fun answerArrivingWhileTheDeviceIdChanges_isNotStoredForTheNextUser() = runCountlyTest {
        val server = TestServer(StandardTestDispatcher(testScheduler))
        val answerOnItsWay = CompletableDeferred<Unit>()
        server.route = { request ->
            if (request.params["method"] == "rc") {
                answerOnItsWay.await()
                respond("{\"a\":1}")
            } else {
                null
            }
        }
        val valuesCleared = CountDownLatch(1)
        val answerApplied = CountDownLatch(1)
        var changing: Thread? = null
        val config = TestUtils.createBaseConfig(testScheduler, server).setLogListener { line, _ ->
            //the change cleared the stored values by now and sets the next ID after this; an answer that the change
            //let in would be applied while it waits here
            if (Thread.currentThread() === changing && line.contains("[ModuleConsent] removeConsentAllInternal")) {
                valuesCleared.countDown()
                answerApplied.await(300, TimeUnit.MILLISECONDS)
            }
        }
        val countly = Countly().init(config)
        val reported = mutableListOf<Pair<RequestResult, String?>>()
        countly.remoteConfig().downloadAllKeys { result, error, _, _ -> reported += result to error }
        runCurrent()

        //the log listener tells the changing thread by this variable, so it is set before the thread starts
        changing = thread(start = false) { countly.deviceId().changeWithoutMerge("next_user") }
        changing.start()
        assertTrue(valuesCleared.await(5, TimeUnit.SECONDS))
        answerOnItsWay.complete(Unit)
        runCurrent()
        answerApplied.countDown()
        changing.join()

        assertEquals("next_user", countly.deviceId().state.value.id)
        assertEquals(emptyMap(), countly.remoteConfig().getValues())
        assertEquals(listOf<Pair<RequestResult, String?>>(RequestResult.Error to "The device ID changed before the remote config response arrived"), reported)
        countly.halt()
    }
}

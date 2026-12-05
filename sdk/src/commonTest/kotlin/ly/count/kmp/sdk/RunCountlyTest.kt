// runTest for tests that initialise the SDK. When the test body ends, the background work of every instance it
// initialised is cancelled, before runTest runs the scheduler's remaining tasks: an instance a failing test left
// running would otherwise run its global timer forever there, and the failure would never be reported.
package ly.count.kmp.sdk

import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** Runs [testBody] as [runTest] does, then cancels the background work of the instances it initialised. */
internal fun runCountlyTest(testBody: suspend TestScope.() -> Unit): TestResult = runTest {
    try {
        testBody()
    } finally {
        TestUtils.cancelBackgroundWork(testScheduler)
    }
}

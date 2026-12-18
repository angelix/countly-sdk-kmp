// What an app does on a Java runtime that holds only some of the JDK's modules, as an app packaged with jlink or
// jpackage has, each run by ReducedRuntimeTest in a JVM of its own that is limited to the modules the test names: the
// memory metrics are read, and a handled exception is recorded. Each prints what happened to its standard output.
package ly.count.kmp.sdk

object ReducedRuntimeScenarios {
    /** The memory metrics of the machine are read. */
    const val MEMORY_METRICS = "memory-metrics"

    /** An app records an exception it handled. */
    const val HANDLED_EXCEPTION = "handled-exception"

    /** Runs the scenario named by the first argument, keeping the SDK's files in the directory the second names. */
    @JvmStatic
    fun main(args: Array<String>) {
        val (scenario, directory) = args
        when (scenario) {
            MEMORY_METRICS -> {
                val provider = JvmMetricProvider(null)
                println("total: ${provider.getTotalRAM()}, current: ${provider.getRamCurrent()}")
            }
            HANDLED_EXCEPTION -> {
                //a server that does not answer: the request stays in the queue
                val config = CountlyConfig(TestUtils.commonAppKey, "http://localhost:1").setStorageDirectory(directory)
                val countly = Countly.sharedInstance().init(config)
                countly.crashes().recordHandledException(IllegalStateException("handled"))
                val crashes = TestUtils.getCurrentRQ(countly, "crash=").map { it.getValue("crash") }
                println("crash requests: ${crashes.size}, with memory: ${crashes.count { "_ram_total" in it || "_ram_current" in it }}")
            }
            else -> error("unknown scenario [$scenario]")
        }
    }
}

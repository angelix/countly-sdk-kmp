// What an app does around the JVM's exit, each run by JvmLifecycleTest in a JVM of its own, as only a real exit runs
// the shutdown hooks: an init made while the JVM shuts down, and an exit called from a log listener while the SDK
// holds its store's lock. Each prints what happened to its standard output.
package ly.count.kmp.sdk

import kotlin.system.exitProcess

object ShutdownScenarios {
    /** The log line marker on which [EXIT_FROM_LOG_LISTENER]'s listener exits. */
    private const val EXIT_MARKER = "exit_from_listener"

    /** An app's own shutdown hook initialises the SDK. */
    const val INIT_DURING_SHUTDOWN = "init-during-shutdown"

    /** A log listener exits the JVM on a line the SDK logs while holding its store's lock. */
    const val EXIT_FROM_LOG_LISTENER = "exit-from-log-listener"

    /** Runs the scenario named by the first argument, keeping the SDK's files in the directory the second names. */
    @JvmStatic
    fun main(args: Array<String>) {
        val (scenario, directory) = args
        when (scenario) {
            INIT_DURING_SHUTDOWN -> Runtime.getRuntime().addShutdownHook(
                Thread {
                    try {
                        val countly = Countly.sharedInstance().init(config(directory))
                        println("initialised: ${countly.isInitialized()}")
                    } catch (t: Throwable) {
                        println("init failed: $t")
                    }
                },
            )
            EXIT_FROM_LOG_LISTENER -> {
                val config = config(directory).enableExplicitStorageMode().setLogListener { message, _ ->
                    if (message.startsWith("[CountlyStore] addRequest") && message.contains(EXIT_MARKER)) {
                        println("exiting")
                        exitProcess(0)
                    }
                }
                Countly.sharedInstance().init(config).requestQueue().addDirectRequest(mapOf(EXIT_MARKER to "yes"))
            }
            else -> error("unknown scenario [$scenario]")
        }
    }

    /** A config whose server does not answer, keeping its files in [directory]. */
    private fun config(directory: String): CountlyConfig =
        CountlyConfig(TestUtils.commonAppKey, "http://localhost:1").setStorageDirectory(directory)
}

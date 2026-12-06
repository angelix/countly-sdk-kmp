// What an app does around the JVM's exit, each run by JvmLifecycleTest in a JVM of its own, as only a real exit runs
// the shutdown hooks: an init made while the JVM shuts down, an exit called from a log listener while the SDK holds its
// store's lock, and a main that returns after the SDK sent a request. Each prints what happened to its standard output.
package ly.count.kmp.sdk

import mockwebserver3.MockWebServer
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

object ShutdownScenarios {
    /** The log line marker on which [EXIT_FROM_LOG_LISTENER]'s listener exits. */
    private const val EXIT_MARKER = "exit_from_listener"

    /** An app's own shutdown hook initialises the SDK. */
    const val INIT_DURING_SHUTDOWN = "init-during-shutdown"

    /** A log listener exits the JVM on a line the SDK logs while holding its store's lock. */
    const val EXIT_FROM_LOG_LISTENER = "exit-from-log-listener"

    /** The app's main returns once the SDK sent a request, without halting the SDK. */
    const val MAIN_RETURNS_AFTER_A_REQUEST = "main-returns-after-a-request"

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
            MAIN_RETURNS_AFTER_A_REQUEST -> {
                val server = MockWebServer()
                server.start()
                Countly.sharedInstance().init(config(directory, server.url("/").toString().trimEnd('/')))
                val request = server.takeRequest(10, TimeUnit.SECONDS)
                server.close()
                println(if (request != null) "sent" else "nothing sent")
            }
            else -> error("unknown scenario [$scenario]")
        }
    }

    /** A config for [serverUrl], by default a server that does not answer, keeping its files in [directory]. */
    private fun config(directory: String, serverUrl: String = "http://localhost:1"): CountlyConfig =
        CountlyConfig(TestUtils.commonAppKey, serverUrl).setStorageDirectory(directory)
}

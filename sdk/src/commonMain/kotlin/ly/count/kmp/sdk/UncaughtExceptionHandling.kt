// The platform's handling of uncaught exceptions, as crash reporting uses it: putting a handler in the process's chain
// of handlers and taking it out again, reading the stack traces a crash report carries, and what a report carries for
// the server to turn a trace's addresses into names.
package ly.count.kmp.sdk

/** A handler of uncaught exceptions that [installUncaughtExceptionHandler] put in place. */
internal interface InstalledUncaughtExceptionHandler {
    /**
     * Stops the handler's action and takes the handler out of the process's chain of handlers, putting back the one
     * before it. Returns false when another handler was put in place on top of it: the handler then stays in the chain
     * and only hands exceptions on.
     */
    fun uninstall(): Boolean
}

/**
 * Puts a handler of the exceptions nothing caught in place, on top of the one there now. The handler calls [onUncaught]
 * with each such exception and then hands it to the handler that was there before; with none, to the platform's own
 * handling of it.
 */
internal expect fun installUncaughtExceptionHandler(onUncaught: (Throwable) -> Unit): InstalledUncaughtExceptionHandler

/** The stack trace of [throwable], as a crash report carries it. */
internal expect fun crashStackTrace(throwable: Throwable): String

/**
 * The length a crash report's stack trace lines are cut to when neither the app nor the server sets one: 200 where the
 * Android SDK's traces come from, and no cut on iOS, where the iOS SDK sends the lines whole.
 */
internal expect val maxStackTraceLineLengthDefault: Int

/**
 * The stack traces of up to [maxThreadCount] of the process's threads, each cut to [maxLinesPerThread] frames, and each
 * after an empty line and a line naming the thread. Empty where the platform can not read the other threads' stacks.
 */
internal expect fun allThreadsStackTraces(maxThreadCount: Int, maxLinesPerThread: Int): String

/**
 * What a crash report whose stack trace is [stackTrace] carries for the server to turn the trace's addresses into
 * names. On iOS, as the iOS SDK sends them: the binary images the addresses are in, and the app's executable and
 * architecture. Nothing on the JVM and Android, whose stack traces name their frames.
 */
internal expect fun crashSymbolicationFields(stackTrace: String): Map<String, Any>

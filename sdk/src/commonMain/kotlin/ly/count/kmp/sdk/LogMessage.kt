// A single line logged by the SDK, as delivered on the SDK's flow of log messages.
package ly.count.kmp.sdk

/**
 * A line the SDK logged.
 *
 * @property level how severe the line is
 * @property message the text of the line; for errors logged with an exception it ends with the stack trace
 */
public data class LogMessage(val level: ModuleLog.LogLevel, val message: String)

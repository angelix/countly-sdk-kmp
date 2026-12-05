// The outcome of a request whose answer the developer waits for, such as a remote config download.
package ly.count.kmp.sdk

/** How a request whose answer is reported back ended. */
public enum class RequestResult {
    /** The server answered and its answer was used. */
    Success,

    /** The server could not be reached, or its answer could not be read. */
    NetworkIssue,

    /** The request could not be made, or the server answered with an error. */
    Error,
}

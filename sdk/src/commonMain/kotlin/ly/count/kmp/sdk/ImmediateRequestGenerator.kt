// Where the SDK's modules get the makers of their immediate requests; tests can give them others.
package ly.count.kmp.sdk

/** Creates the makers of immediate requests and of preflight checks. */
internal interface ImmediateRequestGenerator {
    fun CreateImmediateRequestMaker(): ImmediateRequestI

    fun CreatePreflightRequestMaker(): ImmediateRequestI
}

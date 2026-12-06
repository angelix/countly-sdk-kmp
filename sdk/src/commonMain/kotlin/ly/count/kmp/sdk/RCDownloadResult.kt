// What a remote config download ended with, as one value: what the suspend downloads return and the flow of finished
// downloads emits.
package ly.count.kmp.sdk

/**
 * The result of a remote config download, with what [RCDownloadCallback] hears.
 *
 * @property requestResult how the download ended
 * @property error why the download failed, null when it did not or when no reason was given
 * @property fullValueUpdate true when every key was downloaded, which replaced the stored values
 * @property downloadedValues the values the download brought, empty when it brought none
 */
public data class RCDownloadResult(
    val requestResult: RequestResult,
    val error: String?,
    val fullValueUpdate: Boolean,
    val downloadedValues: Map<String, RCData>,
)

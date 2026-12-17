// Reads of a crash and of an experiment for apps written in Swift. Kotlin's Swift export can not hand over a collection
// that can be changed, nor a map of mixed values that holds a string, but a list of keys and a single value it can. The
// Swift package puts them together again as Swift dictionaries.
package ly.count.kmp.sdk

/** The keys of the crash's segmentation. [crashSegmentationValue] gives the value of each. */
public fun CrashData.crashSegmentationKeys(): List<String> = getCrashSegmentation().keys.toList()

/** The value of [key] in the crash's segmentation, or null when it has none. */
public fun CrashData.crashSegmentationValue(key: String): Any? = getCrashSegmentation()[key]

/** The keys of the crash's metrics. [crashMetricsValue] gives the value of each. */
public fun CrashData.crashMetricsKeys(): List<String> = getCrashMetrics().keys.toList()

/** The value of [key] in the crash's metrics, or null when they have none. */
public fun CrashData.crashMetricsValue(key: String): Any? = getCrashMetrics()[key]

/** A copy of the crash's breadcrumbs, oldest first. */
public fun CrashData.breadcrumbList(): List<String> = getBreadcrumbs().toList()

/** The names of the experiment's variants. [variantKeys] gives the keys of each. */
public fun ExperimentInformation.variantNames(): List<String> = variants.keys.toList()

/** The keys of the variant [variantName], none when there is no such variant. [variantValue] gives the value of each. */
public fun ExperimentInformation.variantKeys(variantName: String): List<String> =
    variants[variantName].orEmpty().keys.toList()

/** The value of [key] in the variant [variantName], or null when there is none. */
public fun ExperimentInformation.variantValue(variantName: String, key: String): Any? = variants[variantName]?.get(key)

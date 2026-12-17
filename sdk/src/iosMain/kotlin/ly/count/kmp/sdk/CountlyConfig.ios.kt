// The settings of CountlyConfig that only iOS has: the one that names the app's view controllers, and the one that puts
// the device's disk space into crash reports, which Apple lets an app send only for a reason it declares.
package ly.count.kmp.sdk

/**
 * Set which view controllers automatic view tracking leaves out, beside the system's own, which it always leaves
 * out. A name excludes the controllers whose view has that name, the controllers of the class of that name, and the
 * controllers of every class below that class.
 *
 * @param names view names and class names of view controllers
 * @return Returns the same config object for convenient linking
 */
public fun CountlyConfig.setAutomaticViewTrackingExclusions(names: List<String>): CountlyConfig {
    automaticViewTrackingExceptions = names.toTypedArray()
    return this
}

/**
 * Puts the device's total and used disk space into crash reports. Without this, the SDK does not read the disk space
 * on iOS, and a crash report has it only when the app's own metric provider gives it.
 *
 * The reason Apple accepts for sending disk space in a report, 7D9E.1 in a privacy manifest, is a bug report that
 * the person using the device chooses to submit, and that shows them the disk space. An app that calls this has to
 * meet that condition.
 *
 * @return Returns the same config object for convenient linking
 */
public fun CountlyConfig.enableDiskSpaceInCrashReports(): CountlyConfig {
    platformContext = PlatformContext(readsDiskSpace = true)
    return this
}

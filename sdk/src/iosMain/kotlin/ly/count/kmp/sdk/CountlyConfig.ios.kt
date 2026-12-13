// The settings of CountlyConfig that only iOS has: the ones that name the app's view controllers.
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

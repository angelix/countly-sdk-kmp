// The storage of the official Countly SDK on iOS. The Countly iOS SDK keeps its request queue in the file Countly.dat
// in the app's Application Support directory, a keyed archive of a dictionary that holds the queue as an array of
// request texts, each naming its device ID, and in some versions a count of crash reports next to it, and its device
// ID in the standard user defaults. The events it has not put in a request are in memory only, so there are none to
// read.
package ly.count.kmp.sdk

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSArray
import platform.Foundation.NSData
import platform.Foundation.NSDictionary
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSKeyedUnarchiver
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfFile

internal actual fun createOfficialSdkStorage(context: PlatformContext, L: ModuleLog): OfficialSdkStorage? = CountlyIosSdkStorage(
    (NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String) + "/" + REQUEST_QUEUE_FILE,
    NSUserDefaults.standardUserDefaults,
    L,
)

/** The file of the Countly iOS SDK's request queue, in the Application Support directory. */
private const val REQUEST_QUEUE_FILE = "Countly.dat"

/** The key of the queue in the dictionary that the file archives. */
private const val KEY_QUEUED_REQUESTS = "kCountlyQueuedRequestsPersistencyKey"

private const val KEY_DEVICE_ID = "kCountlyStoredDeviceIDKey"

/** The key of the iOS SDK's note that the app gave the device ID. */
private const val KEY_DEVICE_ID_IS_CUSTOM = "kCountlyIsCustomDeviceIDKey"

/** What the Countly iOS SDK stored: its request queue in the file at [requestQueuePath], its device ID in [defaults]. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class CountlyIosSdkStorage(
    private val requestQueuePath: String,
    private val defaults: NSUserDefaults,
    private val L: ModuleLog,
) : OfficialSdkStorage {
    override fun read(customDeviceIdProvided: Boolean): OfficialSdkData? {
        if (defaults.boolForKey(OFFICIAL_SDK_MIGRATED_KEY)) {
            return null
        }
        val requests = queuedRequests() ?: return null

        val deviceId = defaults.stringForKey(KEY_DEVICE_ID)?.takeIf { it.isNotEmpty() }
        //the iOS SDK reads a device ID without the note as one it generated
        val deviceIdType = when {
            deviceId == null -> null
            deviceId == DeviceId.temporaryCountlyDeviceId -> DeviceIdType.TEMPORARY_ID
            defaults.boolForKey(KEY_DEVICE_ID_IS_CUSTOM) -> DeviceIdType.DEVELOPER_SUPPLIED
            else -> DeviceIdType.OPEN_UDID
        }
        return OfficialSdkData(deviceId, deviceIdType, requests, emptyList())
    }

    override fun markMigrated(): Boolean {
        //the file before the mark: an official SDK that found the file next to the mark would send its requests too
        val fileManager = NSFileManager.defaultManager
        if (fileManager.fileExistsAtPath(requestQueuePath) && !fileManager.removeItemAtPath(requestQueuePath, null)) {
            L.w("[OfficialSdkStorage] The official SDK's request queue file could not be removed")
        }
        defaults.setBool(true, forKey = OFFICIAL_SDK_MIGRATED_KEY)
        return defaults.synchronize()
    }

    /**
     * The requests of the queue file, none when there is no file or what was read of it is not a queue. Null when
     * the file is there and could not be read, as the app may not read it before the first unlock after the device
     * restarted: its requests may be there to take once it can be read.
     */
    private fun queuedRequests(): List<String>? {
        if (!NSFileManager.defaultManager.fileExistsAtPath(requestQueuePath)) {
            return emptyList()
        }
        return memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            val archive = NSData.dataWithContentsOfFile(requestQueuePath, 0u, error.ptr)
            if (archive == null) {
                L.w("[OfficialSdkStorage] The official SDK's request queue file could not be read, nothing is migrated before it can be, [${error.value?.code}]")
                return@memScoped null
            }
            // An archive of the classes the iOS SDK's archive is made of: one that holds anything else is not read
            val archivedClasses = setOf(NSDictionary.`class`(), NSArray.`class`(), NSString.`class`(), NSNumber.`class`())
            val root = NSKeyedUnarchiver.unarchivedObjectOfClasses(archivedClasses, archive, null)
            val queue = (root as? Map<*, *>)?.get(KEY_QUEUED_REQUESTS) as? List<*>
            val requests = queue?.filterIsInstance<String>()
            if (requests == null || requests.size != queue.size) {
                L.w("[OfficialSdkStorage] The official SDK's request queue file does not hold a request queue, no request of it is migrated")
                return@memScoped emptyList()
            }
            //an entry without text is no request, and this SDK's queue would not give it up
            requests.filter { it.isNotEmpty() }
        }
    }
}

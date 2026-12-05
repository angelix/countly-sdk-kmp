// The device ID value: the ID the developer supplied, one the SDK generated, or the temporary ID,
// with its type. Both are kept in storage, so an ID chosen once outlives later inits.
package ly.count.kmp.sdk

/**
 * The device ID the SDK uses and its type. A stored ID and type take precedence over the
 * [providedId]; without them, [providedId] is used, or a generated ID when it is null.
 */
internal class DeviceId(
    providedId: String?,
    private val storageProvider: StorageProvider,
    private val L: ModuleLog,
    private val openUDIDProvider: OpenUDIDProvider,
) {
    private lateinit var id: String
    private lateinit var type: DeviceIdType

    init {
        if (providedId == "") {
            throw IllegalStateException("Empty device ID is not a valid value, [$providedId]")
        }

        L.d("[DeviceId-int] initialising with values, device ID:[$providedId]")

        //check if there wasn't a value set before. Read if from storage
        val storedId = storageProvider.getDeviceID()
        val storedType = retrieveStoredType()

        L.d("[DeviceId-int] The following values were stored, device ID:[$storedId] type:[$storedType]")

        if (storedId != null && storedType != null) {
            //values are set, just use them and ignore the provided ones
            id = storedId
            type = storedType
        } else if (storedId != null) {
            // if we know that only the type is 'null'
            // that would mean that either there is no value or a old type is stored
            // In that case fallback to OPEN_UDID
            L.e("[DeviceId-int] init, device id type currently is 'null', falling back to OPEN_UDID")
            setAndStoreId(DeviceIdType.OPEN_UDID, storedId)
        } else if (providedId == null) {
            // if we reach here then that means that either the value is 'null' or both value and type were 'null'
            // In this case we will regenerate the value and set the type accordingly
            //if the provided ID is 'null' then that means that a new ID must be generated
            L.i("[DeviceId-int] Using UUID")
            setAndStoreId(DeviceIdType.OPEN_UDID, openUDIDProvider.getUUID())
        } else if (providedId == temporaryCountlyDeviceId) {
            L.i("[DeviceId-int] Entering temp ID mode")
            setAndStoreId(DeviceIdType.TEMPORARY_ID, providedId)
        } else {
            //it's a non null value that is not empty string
            // use it as the developer provided device ID value
            L.i("[DeviceId-int] Using dev provided ID")
            setAndStoreId(DeviceIdType.DEVELOPER_SUPPLIED, providedId)
        }
    }

    /**
     * Retrieved stored device ID type
     *
     * @return The currently stored data type
     */
    private fun retrieveStoredType(): DeviceIdType? {
        // Using strings is safer when it comes to extending Enum values list
        val typeString = storageProvider.getDeviceIDType() ?: return null
        val storedType = DeviceIdType.entries.firstOrNull { it.name == typeString }
        if (storedType == null) {
            L.e("[DeviceId-int] device ID type can't be determined, [$typeString]")
        }
        return storedType
    }

    fun getCurrentId(): String = id

    /**
     * Used only for tests
     */
    fun setId(setType: DeviceIdType, setId: String) {
        L.v("[DeviceId-int] setId, Device ID is $setId (type $setType)")
        this.type = setType
        this.id = setId
    }

    /**
     * If a value is provided, it will take precedence and will not matter what the type is
     */
    fun changeToCustomId(deviceId: String) {
        L.v("[DeviceId-int] changeToCustomId, current Device ID is [$id] new ID is[$deviceId]")
        setAndStoreId(DeviceIdType.DEVELOPER_SUPPLIED, deviceId)
    }

    fun enterTempIDMode() {
        L.v("[DeviceId-int] enterTempIDMode")
        setAndStoreId(DeviceIdType.TEMPORARY_ID, temporaryCountlyDeviceId)
    }

    fun setAndStoreId(setType: DeviceIdType, setDeviceId: String) {
        this.id = setDeviceId
        this.type = setType

        storageProvider.setDeviceID(setDeviceId)
        storageProvider.setDeviceIDType(setType.name)
    }

    /**
     * Returns the current type which would be returned to the developer
     *
     * @return Currently used device ID type
     */
    fun getType(): DeviceIdType = type

    /**
     * Checks if temporary device ID mode is enabled by checking the currently set ID
     */
    fun isTemporaryIdModeEnabled(): Boolean = id == temporaryCountlyDeviceId

    companion object {
        const val temporaryCountlyDeviceId: String = "CLYTemporaryDeviceID"
    }
}

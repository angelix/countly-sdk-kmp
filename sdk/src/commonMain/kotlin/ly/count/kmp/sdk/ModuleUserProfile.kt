// The user profile of an SDK instance: the predefined user properties (name, username, email, organization, phone,
// picture, gender, birth year), the custom properties and the modifiers of custom properties the app sets, held until a
// save sends them in one user_details request. The SDK saves before each event, with each session call, on the timer's
// tick, before a device ID change without merge and before a change of the app key, so the properties reach the
// server ahead of what follows them.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.synchronized
import ly.count.kmp.sdk.internal.json.JSONObject
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toPath
import okio.SYSTEM

/** Holds the user properties the app sets until they are saved, and sends them as the user's profile. */
public class ModuleUserProfile internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    internal var isSynced: Boolean = true
    internal var userProfileInterface: UserProfile? = null

    internal var name: String? = null
    internal var username: String? = null
    internal var email: String? = null
    internal var org: String? = null
    internal var phone: String? = null
    internal var picture: String? = null
    internal var picturePath: String? = null
    internal var gender: String? = null
    internal var custom: MutableMap<String, Any?>? = null
    internal var customMods: MutableMap<String, JSONObject>? = null
    internal var byear: Int = 0

    init {
        L.v("[ModuleUserProfile] Initialising")

        userProfileInterface = UserProfile()
    }

    /**
     * Returns &user_details= prefixed url to add to request data when making request to server, with the picture
     * path when one is set; empty when nothing changed since the last save.
     *
     * @return a String user_details url part with provided user data
     */
    internal fun getDataForRequest(): String {
        if (isSynced) {
            return ""
        }
        isSynced = true

        val result = StringBuilder("&user_details=").append(UtilsNetworking.urlEncodeString(toJSON().toString()))
        picturePath?.let { result.append("&").append(ConnectionProcessor.PICTURE_PATH_KEY).append("=").append(UtilsNetworking.urlEncodeString(it)) }
        return result.toString()
    }

    /**
     * Creates and returns a JSONObject containing the user data from this object. An empty predefined property is sent
     * as null, which removes it on the server, as is a negative birth year.
     *
     * @return a JSONObject containing the user data from this object
     */
    internal fun toJSON(): JSONObject {
        val json = JSONObject()

        putPredefined(json, NAME_KEY, name)
        putPredefined(json, USERNAME_KEY, username)
        putPredefined(json, EMAIL_KEY, email)
        putPredefined(json, ORG_KEY, org)
        putPredefined(json, PHONE_KEY, phone)
        putPredefined(json, PICTURE_KEY, picture)
        putPredefined(json, GENDER_KEY, gender)
        if (byear != 0) {
            json.put(BYEAR_KEY, if (byear > 0) byear else JSONObject.NULL)
        }

        val customValues = custom
        val ob = if (customValues != null) {
            UtilsInternalLimits.truncateSegmentationValues(customValues, _cly.sdkInternalLimits.maxSegmentationValues!!, "[ModuleUserProfile] toJSON", L)
            JSONObject(customValues)
        } else {
            JSONObject()
        }
        customMods?.forEach { (key, mod) -> ob.put(key, mod) }
        json.put(CUSTOM_KEY, ob)

        return json
    }

    /** Puts a predefined property that is set into [json]: an empty one as null. */
    private fun putPredefined(json: JSONObject, key: String, value: String?) {
        if (value != null) {
            json.put(key, if (value.isEmpty()) JSONObject.NULL else value)
        }
    }

    /**
     * Atomic modifications on custom user property.
     *
     * @param key String with property name to modify
     * @param value String, Int or Double value to use in modification
     * @param mod String with modification command
     */
    internal fun modifyCustomData(key: String?, value: Any?, mod: String) {
        if (key == null) {
            L.w("[ModuleUserProfile] modifyCustomData, provided a null key, omitting call")
            healthTracker.recordLogCode("w700")
            return
        }

        if (!(value is Double || value is Int || value is String)) {
            L.w("[ModuleUserProfile] modifyCustomDataCommon, provided an unsupported type for 'value'")
            healthTracker.recordLogCode("w700")
            return
        }

        // apply user property filter
        if (!UtilsListingFilters.applyUserPropertyFilter(key, configProvider)) {
            L.w("[ModuleUserProfile] modifyCustomData, key: [$key] is filtered out by user property filter, omitting call")
            return
        }

        val truncatedKey = UtilsInternalLimits.truncateKeyLength(key, _cly.sdkInternalLimits.maxKeyLength!!, L, "[ModuleUserProfile] modifyCustomData")
        val valueAdded = if (value is String) {
            UtilsInternalLimits.truncateValueSize(value, _cly.sdkInternalLimits.maxValueSize!!, L, "[ModuleUserProfile] modifyCustomData")
        } else {
            value
        }

        val mods = customMods ?: LinkedHashMap<String, JSONObject>().also { customMods = it }

        //the array modifiers collect every value given for the property, the others keep the value given last
        val ob = if (mod != "\$pull" && mod != "\$push" && mod != "\$addToSet") {
            JSONObject().put(mod, valueAdded)
        } else {
            (mods[truncatedKey] ?: JSONObject()).accumulate(mod, valueAdded)
        }

        mods[truncatedKey] = ob
        onUserPropertiesChanged(mods)
    }

    /**
     * This mainly performs the filtering of provided values
     * This single call would be used for both predefined properties and custom user properties
     *
     * @param data the properties to set, by key
     */
    internal fun setPropertiesInternal(data: Map<String, Any?>) {
        if (data.isEmpty()) {
            L.w("[ModuleUserProfile] setPropertiesInternal, no data was provided")
            healthTracker.recordLogCode("w700")
            return
        }

        val dataNamedFields = LinkedHashMap<String, String?>()
        val dataCustomFields = LinkedHashMap<String, Any?>()

        for ((key, givenValue) in data) {
            if (givenValue == null) {
                L.w("[ModuleUserProfile] setPropertiesInternal, provided value for key [$key] is 'null'")
                healthTracker.recordLogCode("w700")
                continue
            }

            //the picture and its path have their own size limit
            val value = when {
                givenValue !is String -> givenValue
                key == ConnectionProcessor.PICTURE_PATH_KEY || key == PICTURE_KEY ->
                    UtilsInternalLimits.truncateValueSize(givenValue, _cly.sdkInternalLimits.maxValueSizePicture, L, "[ModuleUserProfile] setPropertiesInternal")
                else -> UtilsInternalLimits.truncateValueSize(givenValue, _cly.sdkInternalLimits.maxValueSize!!, L, "[ModuleUserProfile] setPropertiesInternal")
            }

            if (key in namedFields) {
                dataNamedFields[key] = value.toString()
                continue
            }

            // user property filter
            if (!UtilsListingFilters.applyUserPropertyFilter(key, configProvider)) {
                L.w("[ModuleUserProfile] setPropertiesInternal, key: [$key] is filtered out by user property filter, omitting call")
                continue
            }

            val truncatedKey = UtilsInternalLimits.truncateKeyLength(key, _cly.sdkInternalLimits.maxKeyLength!!, L, "[ModuleUserProfile] setPropertiesInternal")
            if (UtilsInternalLimits.isSupportedDataType(value)) {
                dataCustomFields[truncatedKey] = value
            } else {
                L.w("[ModuleUserProfile] setPropertiesInternal, provided an unsupported type for key: [$key], value: [$value], type: [${value::class.simpleName}], omitting call")
                healthTracker.recordLogCode("w700")
            }
        }

        //setting predefined properties
        setData(dataNamedFields)

        //setting custom properties
        val customValues = custom ?: LinkedHashMap<String, Any?>().also { custom = it }
        customValues.putAll(dataCustomFields)
        onUserPropertiesChanged(customValues)
    }

    /**
     * Keeps [sourceMap] within the cache limit, marks the profile as changed, and packs the events recorded so far, so
     * they reach the server before the properties set after them.
     */
    private fun onUserPropertiesChanged(sourceMap: MutableMap<String, *>) {
        applyUserPropertyCacheLimit(sourceMap)
        isSynced = false
        val requestQueueModule = _cly.moduleRequestQueue
        if (requestQueueModule != null && storageProvider.getEventQueueSize() > 0) {
            requestQueueModule.sendEventsIfNeeded(true)
        }
    }

    /** Drops the properties set first from [map] until it holds no more than the user property cache limit. */
    private fun applyUserPropertyCacheLimit(map: MutableMap<String, *>) {
        val cacheLimit = configProvider.getUserPropertyCacheLimit()
        while (map.size > cacheLimit && map.isNotEmpty()) {
            map.remove(map.keys.first())
        }
    }

    /**
     * Sets user data values. A picture path that names no file the SDK can read is left out, and a birth year that is
     * not a whole number is cleared.
     *
     * @param data Map with user data
     */
    public fun setData(data: Map<String, String?>) {
        if (data.containsKey(NAME_KEY)) {
            name = data[NAME_KEY]
        }
        if (data.containsKey(USERNAME_KEY)) {
            username = data[USERNAME_KEY]
        }
        if (data.containsKey(EMAIL_KEY)) {
            email = data[EMAIL_KEY]
        }
        if (data.containsKey(ORG_KEY)) {
            org = data[ORG_KEY]
        }
        if (data.containsKey(PHONE_KEY)) {
            phone = data[PHONE_KEY]
        }
        if (data.containsKey(ConnectionProcessor.PICTURE_PATH_KEY)) {
            picturePath = data[ConnectionProcessor.PICTURE_PATH_KEY]
        }
        val path = picturePath
        if (path != null && !isFile(path)) {
            L.w("[UserData] Provided Picture path file [$path] can not be opened")
            healthTracker.recordLogCode("w700")
            picturePath = null
        }
        if (data.containsKey(PICTURE_KEY)) {
            picture = data[PICTURE_KEY]
        }
        if (data.containsKey(GENDER_KEY)) {
            gender = data[GENDER_KEY]
        }
        if (data.containsKey(BYEAR_KEY)) {
            val year = data[BYEAR_KEY]?.toIntOrNull()
            if (year == null) {
                L.w("[UserData] Incorrect byear number format")
                healthTracker.recordLogCode("w700")
            }
            byear = year ?: 0
        }
    }

    /** Whether [path] names a file, which the picture upload can read. */
    private fun isFile(path: String): Boolean = try {
        FileSystem.SYSTEM.metadataOrNull(path.toPath())?.isRegularFile == true
    } catch (e: IOException) {
        false
    } catch (e: IllegalArgumentException) {
        //the JVM refuses a path it can not take, such as one holding a NUL character
        false
    }

    /** Sends the properties changed since the last save in one request, after the events recorded before them. */
    internal fun saveInternal() {
        L.d("[ModuleUserProfile] saveInternal")
        val cachedUserData = getDataForRequest()
        if (cachedUserData.isEmpty()) {
            L.d("[ModuleUserProfile] saveInternal, no user data to save")
            return
        }

        //a teardown can have cleared the request queue module already; then only the events are not packed, and the
        //user data, which the teardown saves, is still sent
        val requestQueueModule = _cly.moduleRequestQueue
        if (requestQueueModule != null) {
            requestQueueModule.sendEventsIfNeeded(true)
        }

        requestQueueProvider.sendUserData(cachedUserData)
        clearInternal()
    }

    /** Forgets every property set since the last save. */
    internal fun clearInternal() {
        L.d("[ModuleUserProfile] clearInternal")

        name = null
        username = null
        email = null
        org = null
        phone = null
        picture = null
        picturePath = null
        gender = null
        custom = null
        customMods = null
        byear = 0
        isSynced = true
    }

    override fun initFinished(config: CountlyConfig) {
        val providedUserProperties = config.providedUserProperties ?: return
        L.i("[ModuleUserProfile] Custom user properties were provided during init [${providedUserProperties.size}]")
        setPropertiesInternal(providedUserProperties)
        saveInternal()
    }

    override fun halt() {
        userProfileInterface = null
    }

    /**
     * Sets the user's predefined and custom properties and changes custom properties on the server. The changes are
     * sent with the next save, which the SDK also makes by itself before the requests that follow them.
     */
    public inner class UserProfile internal constructor() {
        /**
         * Increment custom property value by 1.
         *
         * @param key String with property name to increment
         */
        public fun increment(key: String?): Unit = synchronized(_cly.lock) {
            if (!isLiveHandle("[UserProfile] increment")) {
                return@synchronized
            }
            modifyCustomData(key, 1, "\$inc")
        }

        /**
         * Increment custom property value by provided value.
         *
         * @param key String with property name to increment
         * @param value int value by which to increment
         */
        public fun incrementBy(key: String?, value: Int): Unit = synchronized(_cly.lock) {
            if (!isLiveHandle("[UserProfile] incrementBy")) {
                return@synchronized
            }
            modifyCustomData(key, value, "\$inc")
        }

        /**
         * Multiply custom property value by provided value.
         *
         * @param key String with property name to multiply
         * @param value int value by which to multiply
         */
        public fun multiply(key: String?, value: Int): Unit = synchronized(_cly.lock) {
            if (!isLiveHandle("[UserProfile] multiply")) {
                return@synchronized
            }
            modifyCustomData(key, value, "\$mul")
        }

        /**
         * Save maximal value between existing and provided.
         *
         * @param key String with property name to check for max
         * @param value int value to check for max
         */
        public fun saveMax(key: String?, value: Int): Unit = synchronized(_cly.lock) {
            if (!isLiveHandle("[UserProfile] saveMax")) {
                return@synchronized
            }
            modifyCustomData(key, value, "\$max")
        }

        /**
         * Save minimal value between existing and provided.
         *
         * @param key String with property name to check for min
         * @param value int value to check for min
         */
        public fun saveMin(key: String?, value: Int): Unit = synchronized(_cly.lock) {
            if (!isLiveHandle("[UserProfile] saveMin")) {
                return@synchronized
            }
            modifyCustomData(key, value, "\$min")
        }

        /**
         * Set value only if property does not exist yet
         *
         * @param key String with property name to set
         * @param value String value to set
         */
        public fun setOnce(key: String?, value: String?): Unit = synchronized(_cly.lock) {
            if (!isLiveHandle("[UserProfile] setOnce")) {
                return@synchronized
            }
            modifyCustomData(key, value, "\$setOnce")
        }

        /**
         * Create array property, if property does not exist and add value to array
         * You can only use it on array properties or properties that do not exist yet
         *
         * @param key String with property name for array property
         * @param value String with value to add to array
         */
        public fun push(key: String?, value: String?): Unit = synchronized(_cly.lock) {
            if (!isLiveHandle("[UserProfile] push")) {
                return@synchronized
            }
            modifyCustomData(key, value, "\$push")
        }

        /**
         * Create array property, if property does not exist and add value to array, only if value is not yet in the array
         * You can only use it on array properties or properties that do not exist yet
         *
         * @param key String with property name for array property
         * @param value String with value to add to array
         */
        public fun pushUnique(key: String?, value: String?): Unit = synchronized(_cly.lock) {
            if (!isLiveHandle("[UserProfile] pushUnique")) {
                return@synchronized
            }
            modifyCustomData(key, value, "\$addToSet")
        }

        /**
         * Create array property, if property does not exist and remove value from array
         * You can only use it on array properties or properties that do not exist yet
         *
         * @param key String with property name for array property
         * @param value String with value to remove from array
         */
        public fun pull(key: String?, value: String?): Unit = synchronized(_cly.lock) {
            if (!isLiveHandle("[UserProfile] pull")) {
                return@synchronized
            }
            modifyCustomData(key, value, "\$pull")
        }

        /**
         * Set a single user property. It can be either a custom one or one of the predefined ones.
         *
         * @param key the key for the user property
         * @param value the value for the user property to be set. The value should be the allowed data type.
         */
        public fun setProperty(key: String?, value: Any?): Unit = synchronized(_cly.lock) {
            L.i("[UserProfile] Calling 'setProperty'")
            if (!isLiveHandle("[UserProfile] setProperty")) {
                return@synchronized
            }

            if (key == null) {
                L.w("[UserProfile] setProperty, provided a null key, omitting call")
                healthTracker.recordLogCode("w700")
                return@synchronized
            }

            setPropertiesInternal(mapOf(key to value))
        }

        /**
         * Provide a map of user properties to set.
         * Those can be either custom user properties or predefined user properties
         *
         * @param data the properties to set, by key
         */
        public fun setProperties(data: Map<String, Any?>?): Unit = synchronized(_cly.lock) {
            L.i("[UserProfile] Calling 'setProperties'")
            if (!isLiveHandle("[UserProfile] setProperties")) {
                return@synchronized
            }

            if (data == null) {
                L.i("[UserProfile] Provided data can not be 'null'")
                return@synchronized
            }
            setPropertiesInternal(data)
        }

        /**
         * Send provided values to server
         */
        public fun save(): Unit = synchronized(_cly.lock) {
            L.i("[UserProfile] Calling 'save'")
            if (!isLiveHandle("[UserProfile] save")) {
                return@synchronized
            }
            saveInternal()
        }

        /**
         * Clear queued operations / modifications
         */
        public fun clear(): Unit = synchronized(_cly.lock) {
            L.i("[UserProfile] Calling 'clear'")
            if (!isLiveHandle("[UserProfile] clear")) {
                return@synchronized
            }
            clearInternal()
        }
    }

    internal companion object {
        const val NAME_KEY: String = "name"
        const val USERNAME_KEY: String = "username"
        const val EMAIL_KEY: String = "email"
        const val ORG_KEY: String = "organization"
        const val PHONE_KEY: String = "phone"
        const val PICTURE_KEY: String = "picture" //the one sending the url
        const val GENDER_KEY: String = "gender"
        const val BYEAR_KEY: String = "byear"
        const val CUSTOM_KEY: String = "custom"

        /** The keys of the predefined properties; any other key names a custom property. */
        val namedFields: Set<String> = setOf(
            NAME_KEY,
            USERNAME_KEY,
            EMAIL_KEY,
            ORG_KEY,
            PHONE_KEY,
            PICTURE_KEY,
            ConnectionProcessor.PICTURE_PATH_KEY,
            GENDER_KEY,
            BYEAR_KEY,
        )
    }
}

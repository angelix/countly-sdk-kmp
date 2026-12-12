// Crash reporting. It records the handled and unhandled exceptions the app reports, the exceptions nothing caught,
// which the platform's handler of uncaught exceptions hands over, and the dumps of native crashes it finds at init.
// Each crash report carries the app's breadcrumbs and crash segmentation, except that a native crash's carries no
// breadcrumbs. The global crash filter sees each crash before it is sent, and the internal limits apply after the
// filter.
package ly.count.kmp.sdk

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.launch
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.concurrent.Volatile
import kotlin.io.encoding.Base64

/**
 * The largest dump of a native crash that is reported. A dump's report is one text that is copied several times on its
 * way into the request queue, which is stored whole: a larger dump would take the memory the app needs to start.
 */
private const val MAX_NATIVE_CRASH_DUMP_BYTES = 3 * 1024 * 1024

/**
 * How many characters may wait in the request queue for the dump of a native crash still to join it. An app that
 * crashes at each start leaves a dump each time and sends nothing, and the queue is read and written whole: its dumps
 * would fill it until the app has no memory left to start with. Of the dumps that do not join the queue, the newest
 * stays on the disk for a later start.
 */
private const val NATIVE_CRASH_REQUEST_QUEUE_ROOM = 1024 * 1024

/** The crash reporting module of an SDK instance; the app reaches it through [Crashes]. */
public class ModuleCrash internal constructor(cly: Countly, config: CountlyConfig) : ModuleBase(cly, config) {
    //crash filtering
    internal var globalCrashFilterCallback: GlobalCrashFilterCallback? = config.crashes.globalCrashFilterCallback

    internal var recordAllThreads: Boolean = config.crashes.recordAllThreadsWithCrash

    //what this instance's own config asked for, before the server behaviour settings are applied
    private val unhandledCrashReportingInConfig = config.crashes.enableUnhandledCrashReporting

    //guards crashHandler, so an install racing halt can not slip between halt's check and its uninstall
    private val crashHandlerLock = SynchronizedObject()

    //the handler of uncaught exceptions this instance put in place, until halt takes it away
    private var crashHandler: InstalledUncaughtExceptionHandler? = null

    //set by halt; the handler then only hands exceptions on and is never put in place again. Volatile: crashes hit any thread.
    @Volatile
    private var crashHandlerDetached = false

    internal var customCrashSegments: Map<String, Any?>? = null

    internal var metricOverride: Map<String, String?>? = config.metricOverride

    //interface for SDK users
    internal val crashesInterface: Crashes

    internal val breadcrumbHelper: BreadcrumbHelper = BreadcrumbHelper(L)

    /** Whether this instance's handler of uncaught exceptions is in place. */
    internal val unhandledCrashHandlerInstalled: Boolean
        get() = synchronized(crashHandlerLock) { crashHandler != null }

    init {
        L.v("[ModuleCrash] Initialising")

        //a copy: the limits change the map in place, and it belongs to the app's config, which a second instance may
        //also be built from
        setCustomCrashSegmentsInternal(config.crashes.customCrashSegment?.let { LinkedHashMap(it) })

        crashesInterface = Crashes()
    }

    /**
     * Sets custom segments to be reported with crash reports
     * In custom segments you can provide any string key values to segments crashes by
     *
     * @param segments key segments and their values, which the limits change in place
     */
    internal fun setCustomCrashSegmentsInternal(segments: MutableMap<String, Any?>?) {
        L.d("[ModuleCrash] Calling setCustomCrashSegmentsInternal")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.crashes)) {
            return
        }

        val customSegments = segments ?: LinkedHashMap()

        UtilsInternalLimits.applySdkInternalLimitsToSegmentation(customSegments, _cly.sdkInternalLimits, L, "[ModuleCrash] setCustomCrashSegmentsInternal")

        customCrashSegments = customSegments
    }

    private fun prepareCrashData(error: String, handled: Boolean, isNativeCrash: Boolean, customSegmentation: Map<String, Any?>?): CrashData {
        val combinedSegmentationValues = LinkedHashMap<String, Any?>()
        customCrashSegments?.let { combinedSegmentationValues.putAll(it) }
        if (customSegmentation != null) {
            //a copy: the limits change the map in place, and it is the app's
            val callSegmentation = LinkedHashMap(customSegmentation)
            UtilsInternalLimits.applySdkInternalLimitsToSegmentation(callSegmentation, _cly.sdkInternalLimits, L, "[ModuleCrash] sendCrashReportToQueue")
            combinedSegmentationValues.putAll(callSegmentation)
        }

        UtilsInternalLimits.truncateSegmentationValues(combinedSegmentationValues, _cly.sdkInternalLimits.maxSegmentationValues!!, "[ModuleCrash] prepareCrashData", L)

        //copies of the breadcrumbs and metrics, so what the crash filter changes, and the limits applied after it, stay
        //with this crash
        return CrashData(
            //the dump of a native crash is one text that only means something whole
            if (isNativeCrash) error else error.take(20_000),
            combinedSegmentationValues,
            ArrayList(breadcrumbHelper.getBreadcrumbs()),
            LinkedHashMap<String, Any?>(deviceInfo.getCrashMetrics(isNativeCrash, metricOverride)),
            !handled,
        )
    }

    /**
     * The stack trace a crash report carries: [exceptionTrace], the exception's trace as [crashStackTrace] gives it, the
     * traces of the other threads when they are recorded, and the line limits applied.
     */
    private fun prepareStackTrace(exceptionTrace: String): String {
        val limits = _cly.sdkInternalLimits
        var stackTrace = exceptionTrace

        if (recordAllThreads) {
            stackTrace += allThreadsStackTraces(limits.maxStackTraceThreadCount, limits.maxStackTraceLinesPerThread!!)
        }

        return UtilsInternalLimits.applyInternalLimitsToStackTraces(stackTrace, limits.maxStackTraceLineLength!!, "[ModuleCrash] prepareStackTrace", L)
    }

    /**
     * Queues the crash report of [crashData]; a fatal crash is written to storage at once. Unless [isNativeCrash], the
     * report also carries what the platform gives the server to turn the stack trace's addresses into names.
     */
    internal fun sendCrashReportToQueue(crashData: CrashData, isNativeCrash: Boolean) {
        L.d("[ModuleCrash] sendCrashReportToQueue")

        val crashReport = deviceInfo.getCrashDataJSON(crashData, isNativeCrash)
        if (!isNativeCrash) {
            //put in the report and not among the crash's metrics, which are the crash filter's to change
            for ((key, value) in crashSymbolicationFields(crashData.getStackTrace())) {
                crashReport.put(key, JSONObject.wrap(value))
            }
        }
        requestQueueProvider.sendCrashReport(crashReport.toString(), !crashData.getFatal())
    }

    /**
     * Reports the dumps of native crashes that wait on the disk, the oldest first, and removes them. The app's native
     * crash catcher writes the dumps of a process to one place, whichever instances the app uses, so only the default
     * instance reports them: a named one would send them all to its own server under its own app key.
     */
    private fun checkForNativeCrashDumps() {
        L.d("[ModuleCrash] Checking for native crash dumps")

        val dumps = nativeCrashDumps(_cly.context)
        if (dumps.isEmpty()) {
            L.d("[ModuleCrash] There are no native crash dumps")
            return
        }

        if (_cly.storageNamespace.isNotEmpty()) {
            //Warn, not debug: reporting the dumps is also what removes them, so in an app that only ever initialises
            //named instances nothing does and they pile up on the disk.
            L.w("[ModuleCrash] checkForNativeCrashDumps, leaving [${dumps.size}] native crash dumps: the dumps of the process belong to the default instance, so native crashes are only reported (and the dumps only removed) when the default instance is initialised")
            return
        }

        L.d("[ModuleCrash] Found [${dumps.size}] native crash dumps")

        //the dump that stays on the disk for a later start: the newest of those that find no room in the request queue
        var dumpLeftWaiting: NativeCrashDump? = null

        for (dump in dumps) {
            L.d("[ModuleCrash] Recording native crash dump: [${dump.name}]")

            val isReported = isNativeCrashDumpReported(dump)
            if (isReported && storageProvider.getRequestQueueRaw().length > NATIVE_CRASH_REQUEST_QUEUE_ROOM) {
                L.w("[ModuleCrash] Leaving the native crash dump [${dump.name}] for a later start: too much waits in the request queue for a dump to join it")
                dumpLeftWaiting?.delete()
                dumpLeftWaiting = dump
                continue
            }

            val bytes = if (isReported) readNativeCrashDump(dump) else null

            //Drop the dump, including when consent is missing: keeping it would need a cache with its own
            //retention policy, and a dump is the raw memory of the process, which is not left on the device waiting
            //for a consent that may never come. It is dropped before its report is made, so a report that fails to
            //be made does not fail again at every start.
            dump.delete()

            //record crash
            if (bytes != null) {
                recordNativeException(bytes)
            }
        }
    }

    /** Whether [dump] is one to report: not without consent, and not when it is too large to report. */
    private fun isNativeCrashDumpReported(dump: NativeCrashDump): Boolean {
        //check for consent
        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.crashes)) {
            return false
        }

        if (dump.size > MAX_NATIVE_CRASH_DUMP_BYTES) {
            L.w("[ModuleCrash] Dropping the native crash dump [${dump.name}]: its [${dump.size}] bytes are more than the [$MAX_NATIVE_CRASH_DUMP_BYTES] a report carries")
            return false
        }

        return true
    }

    /** The bytes of [dump]; null when the dump can not be read. */
    private fun readNativeCrashDump(dump: NativeCrashDump): ByteArray? {
        //read bytes
        return try {
            dump.readBytes()
        } catch (e: Exception) {
            L.w("[ModuleCrash] Failed to read dump file bytes, [$e]")
            healthTracker.recordLogCode("w504")
            null
        }
    }

    private fun recordNativeException(bytes: ByteArray) {
        //convert to base64
        val dumpString = Base64.Default.encode(bytes)

        val crashData = prepareCrashData(dumpString, false, true, null)
        if (!crashFilterCheck(crashData, true)) {
            sendCrashReportToQueue(crashData, true)
            healthTracker.recordUsage("crashes", "record:a")
        }
    }

    /**
     * Puts this instance's handler of uncaught exceptions in place, unless it is already there or this module was torn
     * down: a torn down module would leave a dead instance in the process's chain of handlers with nothing left to take
     * it out.
     */
    private fun enableCrashReporting() {
        val installed = synchronized(crashHandlerLock) {
            if (crashHandler != null || crashHandlerDetached) {
                return@synchronized false
            }
            crashHandler = installUncaughtExceptionHandler(::onUncaughtException)
            true
        }

        //log outside the lock: the log listener is app code
        if (installed) {
            L.d("[ModuleCrash] Enabling unhandled crash reporting")
        }
    }

    /**
     * What this instance's handler of uncaught exceptions does with [e] before handing it on. Recording runs the app's
     * crash filter and collects metrics on a thread that is already crashing. If any of it throws, the failure must not
     * escape: the handlers further down the chain, the platform's own included, would then never run.
     */
    private fun onUncaughtException(e: Throwable) {
        //a halted instance only hands exceptions on, its queues are torn down
        if (crashHandlerDetached) {
            return
        }

        try {
            recordUnhandledCrash(e)
        } catch (recordFailure: Throwable) {
            try {
                L.e("[ModuleCrash] uncaughtException, failed to record the crash, delegating anyway [$recordFailure]")
            } catch (ignored: Throwable) {
                //the logger itself may run app code (log listener); nothing may stop the delegation
            }
        }
    }

    /**
     * Reports a crash the handler of uncaught exceptions caught. The health check counters are stopped first, so the
     * code the report runs never calls into them; the crash itself is counted in storage and reported by the next start.
     */
    private fun recordUnhandledCrash(e: Throwable) {
        L.d("[ModuleCrash] Uncaught crash handler triggered")
        if (consentProvider.getConsent(Countly.CountlyFeatureNames.crashes) && configProvider.getCrashReportingEnabled() && configProvider.getAutomaticCrashReportingEnabled()) {
            healthTracker.stopRecordingForCrash()
            val stackTrace = prepareStackTrace(crashStackTrace(e))
            val crashData = prepareCrashData(stackTrace, false, false, null)
            if (!crashFilterCheck(crashData, false)) {
                //counted before the report is queued, so the report's synchronous save writes the count too
                storageProvider.incrementAutomaticCrashCount()
                sendCrashReportToQueue(crashData, false)
            }
        }
    }

    /**
     * Call to check if crash matches one of the filters
     * If it does, the crash should be ignored
     *
     * @param crashData CrashData object to check
     * @param isNativeCrash whether the crash is the dump of a native crash (one line of Base64, not a stack trace)
     * @return true if a match was found
     */
    internal fun crashFilterCheck(crashData: CrashData, isNativeCrash: Boolean): Boolean {
        L.d("[ModuleCrash] Calling crashFilterCheck")

        val filter = globalCrashFilterCallback ?: return false

        if (filter.filterCrash(crashData)) {
            L.d("[ModuleCrash] crashFilterCheck, Global Crash filter found a match, exception will be ignored, [${crashData.getStackTrace().take(60)}]")
            return true
        }

        crashData.calculateChangedFields()

        val limits = _cly.sdkInternalLimits
        UtilsInternalLimits.applyInternalLimitsToBreadcrumbs(crashData.getBreadcrumbs(), limits, L, "[ModuleCrash] sendCrashReportToQueue")
        UtilsInternalLimits.applySdkInternalLimitsToSegmentation(crashData.getCrashSegmentation(), limits, L, "[ModuleCrash] sendCrashReportToQueue")
        //The limits of stack trace lines are not for a native crash: its "stack trace" is a dump in one line of
        //Base64, which a cut would break.
        if (!isNativeCrash) {
            val truncatedStackTrace = UtilsInternalLimits.applyInternalLimitsToStackTraces(crashData.getStackTrace(), limits.maxStackTraceLineLength!!, "[ModuleCrash] sendCrashReportToQueue", L)
            crashData.setStackTrace(truncatedStackTrace)
        }
        UtilsInternalLimits.removeUnsupportedDataTypes(crashData.getCrashSegmentation(), L)
        UtilsInternalLimits.removeUnsupportedDataTypes(crashData.getCrashMetrics(), L)

        return false
    }

    /**
     * Common call for handling exceptions
     *
     * @param exceptionTrace stack trace of the exception to log, as [crashStackTrace] gives it; null when no exception was given
     * @param itIsHandled If the exception is handled or not (fatal)
     * @param customSegmentation segmentation of this crash, added to the crash segmentation of the config
     * @return Returns link to Countly for call chaining
     */
    internal fun recordExceptionInternal(exceptionTrace: String?, itIsHandled: Boolean, customSegmentation: Map<String, Any?>?): Countly {
        L.i("[ModuleCrash] Logging exception, handled:[$itIsHandled]")
        healthTracker.recordUsage("crashes", "record")

        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.crashes)) {
            return _cly
        }

        if (!configProvider.getCrashReportingEnabled()) {
            L.d("[ModuleCrash] recordExceptionInternal, Crash reporting is disabled in the server configuration")
            return _cly
        }

        if (exceptionTrace == null) {
            L.d("[ModuleCrash] recordException, provided exception was null, returning")
            return _cly
        }

        val exceptionString = prepareStackTrace(exceptionTrace)

        val crashData = prepareCrashData(exceptionString, itIsHandled, false, customSegmentation)
        if (crashFilterCheck(crashData, false)) {
            L.d("[ModuleCrash] Crash filter found a match, exception will be ignored, [${exceptionString.take(60)}]")
        } else {
            sendCrashReportToQueue(crashData, false)
        }
        return _cly
    }

    internal fun addBreadcrumbInternal(breadcrumb: String?): Countly {
        if (!consentProvider.getConsent(Countly.CountlyFeatureNames.crashes)) {
            return _cly
        }

        if (breadcrumb.isNullOrEmpty()) {
            L.w("[ModuleCrash] addBreadcrumbInternal, Can't add a null or empty crash breadcrumb")
            healthTracker.recordLogCode("w700", "crashes")
            return _cly
        }

        breadcrumbHelper.addBreadcrumb(breadcrumb, _cly.sdkInternalLimits.maxValueSize!!, _cly.sdkInternalLimits.maxBreadcrumbCount!!)
        return _cly
    }

    override fun initFinished(config: CountlyConfig) {
        //the root check of the crash metrics reads the disk, so it is resolved in the background, where it is kept, for
        //a crash recorded on the main thread to find it; also while crash reporting is disabled, as the server can
        //enable it later
        _cly.scope.launch {
            try {
                deviceInfo.mp.isRooted()
            } catch (e: Exception) {
                L.w("[ModuleCrash] initFinished, the root check failed, a crash report resolves it again [$e]")
            }
        }

        //enable unhandled crash reporting
        if (!configProvider.getCrashReportingEnabled()) {
            L.d("[ModuleCrash] initFinished, Crash reporting is disabled in the server configuration")
            return
        }

        // Install the uncaught-exception handler when automatic crash reporting is enabled. The flag is resolved through
        // the SDK behavior settings (seeded from the developer's enableCrashReporting, overridden by the server), so the
        // server can enable it even if the developer did not. The process's handler is never wrapped while automatic
        // crash reporting is disabled, so apps that did not enable it (and whose server does not enable it) keep their
        // own handler intact, avoiding interference with other crash tools.
        installUnhandledCrashHandlerIfEnabled()

        //check for previous native crash dumps
        checkForNativeCrashDumps()
    }

    /**
     * Installs the unhandled crash handler if automatic crash reporting is enabled (resolved through the SDK behavior
     * settings) and it has not been installed yet. Called at init and whenever the SDK configuration changes, so a
     * server that enables 'acr' at runtime starts catching crashes.
     */
    private fun installUnhandledCrashHandlerIfEnabled() {
        if (unhandledCrashHandlerInstalled || !configProvider.getCrashReportingEnabled() || !configProvider.getAutomaticCrashReportingEnabled()) {
            return
        }

        //every instance with a handler records a process-wide crash, so a named one installs it only when its config asks
        if (_cly.storageNamespace.isNotEmpty() && !unhandledCrashReportingInConfig) {
            L.d("[ModuleCrash] installUnhandledCrashHandlerIfEnabled, a named instance records unhandled crashes only when its config enables them, not installing the handler")
            return
        }

        enableCrashReporting()
    }

    override fun onSdkConfigurationChanged(config: CountlyConfig) {
        installUnhandledCrashHandlerIfEnabled()
    }

    override fun halt() {
        //stop recording first, so a crash racing this teardown can not touch the dying queues: the teardown reaches the
        //module halts after the store and the connection queue are already gone
        crashHandlerDetached = true

        val outcome = synchronized(crashHandlerLock) {
            val handler = crashHandler ?: return@synchronized null
            crashHandler = null
            if (handler.uninstall()) {
                "[ModuleCrash] halt, restored the previously installed uncaught exception handler"
            } else {
                //another handler sits on top and a link can not be taken out of the middle of the chain, so ours stays
                //there for the life of the process, neutralised: it keeps handing exceptions on, and holds this module no more
                "[ModuleCrash] halt, another uncaught exception handler was installed on top of this one, it stays in the chain but will no longer record crashes"
            }
        }

        //log outside the lock: the log listener is app code
        if (outcome != null) {
            L.d(outcome)
        }
    }

    /** Records crashes: handled and unhandled exceptions, and the breadcrumbs a crash report carries. */
    public inner class Crashes internal constructor() {
        /**
         * Add crash breadcrumb like log record to the log that will be send together with crash report
         *
         * @param record String a bread crumb for the crash report
         * @return Returns link to Countly for call chaining
         */
        public fun addCrashBreadcrumb(record: String?): Countly = synchronized(_cly.lock) {
            L.i("[Crashes] Adding crash breadcrumb")
            if (!isLiveHandle("[Crashes] addCrashBreadcrumb")) {
                return@synchronized _cly
            }
            healthTracker.recordUsage("crashes", "log")

            addBreadcrumbInternal(record)
        }

        /**
         * Log handled exception to report it to server as non fatal crash
         *
         * @param exception Throwable to log
         * @return Returns link to Countly for call chaining
         */
        public fun recordHandledException(exception: Throwable?): Countly = recordException(exception, true, null)

        /**
         * Log unhandled exception to report it to server as fatal crash
         *
         * @param exception Throwable to log
         * @return Returns link to Countly for call chaining
         */
        public fun recordUnhandledException(exception: Throwable?): Countly = recordException(exception, false, null)

        /**
         * Log handled exception to report it to server as non fatal crash
         *
         * @param exception Throwable to log
         * @param customSegmentation segmentation of this crash, added to the crash segmentation of the config
         * @return Returns link to Countly for call chaining
         */
        public fun recordHandledException(exception: Throwable?, customSegmentation: Map<String, Any?>?): Countly =
            recordException(exception, true, customSegmentation)

        /**
         * Log unhandled exception to report it to server as fatal crash
         *
         * @param exception Throwable to log
         * @param customSegmentation segmentation of this crash, added to the crash segmentation of the config
         * @return Returns link to Countly for call chaining
         */
        public fun recordUnhandledException(exception: Throwable?, customSegmentation: Map<String, Any?>?): Countly =
            recordException(exception, false, customSegmentation)

        /**
         * Records [exception], whose stack trace text is built before the instance lock is taken: on iOS symbolicating
         * the trace can wait for a GCD worker thread, and callers blocked on the lock may be holding every one of them.
         */
        private fun recordException(exception: Throwable?, itIsHandled: Boolean, customSegmentation: Map<String, Any?>?): Countly {
            val exceptionTrace = exception?.let(::crashStackTrace)
            return synchronized(_cly.lock) {
                if (!isLiveHandle(if (itIsHandled) "[Crashes] recordHandledException" else "[Crashes] recordUnhandledException")) {
                    return@synchronized _cly
                }
                recordExceptionInternal(exceptionTrace, itIsHandled, customSegmentation)
            }
        }
    }
}

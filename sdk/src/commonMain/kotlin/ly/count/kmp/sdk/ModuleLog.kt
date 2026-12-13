// The SDK's logger. Each line goes to the platform console when console logging is enabled, to the
// developer's log listener when one is set, and to the flow of log messages for its collectors. It also gathers the
// SDK's own lines when the server's log gathering directive asks for them, and uploads them as 'sdk_logs' requests.
package ly.count.kmp.sdk

import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ly.count.kmp.sdk.ModuleConfiguration.LogGatheringState
import ly.count.kmp.sdk.internal.json.JSONArray
import ly.count.kmp.sdk.internal.json.JSONObject
import kotlin.concurrent.Volatile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * The SDK's logger. Every Countly instance owns one, so console output and listeners follow that
 * instance's configuration.
 */
public class ModuleLog {
    /** Receives every line the SDK logs. */
    public fun interface LogCallback {
        /** Called for each logged line, with its text and level. */
        public fun LogHappened(logMessage: String, logLevel: LogLevel)
    }

    /** How severe a log line is, from the most detailed to the most severe. */
    public enum class LogLevel { Verbose, Debug, Info, Warning, Error }

    @Volatile
    internal var logListener: LogCallback? = null

    @Volatile
    private var consoleLoggingEnabled: Boolean = false

    @Volatile
    internal var tag: String = "Countly"

    private val messageFlow = MutableSharedFlow<LogMessage>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Every line the SDK logs, for as long as it is collected. */
    internal val messages: SharedFlow<LogMessage> = messageFlow.asSharedFlow()

    private val pendingLogCodesLock = SynchronizedObject()

    /** Receives warnings, errors and log codes once the health check exists. */
    @Volatile
    private var healthTracker: HealthTracker? = null

    /** Health check log codes recorded before the health check exists, with how often each was recorded. */
    private val pendingLogCodeCounts = LinkedHashMap<String, Int>()

    /** Warnings logged before the health check exists. */
    private var pendingWarnings = 0

    /** Errors logged before the health check exists. */
    private var pendingErrors = 0

    // PER USER LOG GATHERING
    // The logger gathers the SDK's own lines when the server's 'lg' directive asks for them and uploads them as
    // 'sdk_logs' = {"i":gatherId,"d":dropped,"l":[{"t":ms,"l":"e","m":message}]}. Capture starts at the first log line,
    // into a provisional buffer, since the init lines are the ones worth having, and a live directive adopts or drops
    // it. A line whose consent is not given when it is logged is held apart until it is, see logLineConsentFeatures.

    /** Guards the buffers and the directive mirror. Nothing is called out of while it is held, not even a log line. */
    private val logBufferLock = SynchronizedObject()

    private val gatheredLines = LogLineList()

    /** The lines dropped from the buffer since the last batch, which the next batch reports in 'd'. */
    internal var droppedLogLineCount = 0
        private set

    //lines dropped while undecided, per level in the order of logGatheringAllLevels; see trimBufferLocked
    private val undecidedDropsPerLevel = IntArray(ModuleConfiguration.logGatheringAllLevels.length)

    //the last batch of a gather that just stopped, taken under the lock and handed to the queue outside it
    private var pendingTailBatch: LogBatch? = null

    //lines whose consent was not given when they were logged, kept out of every batch until it is
    private val linesAwaitingConsent = LogLineList()

    //orders the lines of both lists, since the wall clock's milliseconds do not order the lines of a burst
    private var nextLineSequence = 0L

    //mirror of the directive, held here so that capturing a line never has to call the configuration provider.
    //the state is read on every single log call, without taking the lock
    @Volatile
    internal var logGatheringState: LogGatheringState = LogGatheringState.UNDECIDED
        private set
    internal var logGatherId: String? = null
        private set
    internal var logGatherLevels: String = ModuleConfiguration.logGatheringAllLevels
        private set
    internal var logGatherBatchSize: Int = ModuleConfiguration.logGatheringDefaultBatchSize
        private set

    //set on a thread while it does this feature's own transport work, so what it logs meanwhile is not gathered
    private val uploadingLogBatch = ThreadFlag()

    /** Held while a delivery runs, so that the flush before a device ID change waits for one already under way. */
    private val deliveryLock = Mutex()

    //set while a delivery waits for the request queue to send the log batch it holds, see resumeDeliveryWhenQueueDrains
    private val deliveryAwaitsQueueDrain = atomic(false)

    @Volatile
    private var sdkInitFinished = false

    @Volatile
    private var configProvider: ConfigurationProvider? = null

    @Volatile
    private var consentProvider: ConsentProvider? = null

    /** Gives the device ID the lines of a batch are gathered for. */
    @Volatile
    private var deviceIdProvider: DeviceIdProvider? = null

    /**
     * The device IDs the server was asked to merge into another, for a batch taken before a merge and queued after it.
     * Guarded by [logBufferLock].
     */
    private val mergedDeviceIds = MergedDeviceIds()

    @Volatile
    private var requestQueueProvider: RequestQueueProvider? = null

    /** The time of the instance the logger belongs to, on which a gathered line's time is reported; the clock's until the instance sets its own. */
    @Volatile
    internal var reportedTime: ReportedTime = ReportedTime()

    /** The scope of the instance, which the deliveries run on; null while there is no instance to deliver for. */
    @Volatile
    private var deliveryScope: CoroutineScope? = null

    internal fun SetListener(logListener: LogCallback?) {
        this.logListener = logListener
    }

    internal fun setLoggingEnabled(loggingEnabled: Boolean) {
        consoleLoggingEnabled = loggingEnabled
    }

    /** Logs [msg] at [LogLevel.Verbose]. */
    public fun v(msg: String) {
        if (!logLineWanted()) return
        if (consoleLoggingEnabled) PlatformLog.write(tag, LogLevel.Verbose, msg, null)
        informListener(msg, null, LogLevel.Verbose)
    }

    /** Logs [msg] at [LogLevel.Debug]. */
    public fun d(msg: String) {
        if (!logLineWanted()) return
        if (consoleLoggingEnabled) PlatformLog.write(tag, LogLevel.Debug, msg, null)
        informListener(msg, null, LogLevel.Debug)
    }

    /** Logs [msg] at [LogLevel.Info]. */
    public fun i(msg: String) {
        if (!logLineWanted()) return
        if (consoleLoggingEnabled) PlatformLog.write(tag, LogLevel.Info, msg, null)
        informListener(msg, null, LogLevel.Info)
    }

    /**
     * Logs [msg] at [LogLevel.Warning] and counts it for the health check, also when nothing receives
     * log lines. The throwable [t] is accepted but not written.
     */
    public fun w(msg: String, t: Throwable? = null) {
        trackWarning()
        if (!logLineWanted()) return
        if (consoleLoggingEnabled) PlatformLog.write(tag, LogLevel.Warning, msg, null)
        informListener(msg, null, LogLevel.Warning)
    }

    /**
     * Logs [msg] at [LogLevel.Error], followed by the stack trace of [t] when there is one, and counts
     * it for the health check, also when nothing receives log lines.
     */
    public fun e(msg: String, t: Throwable? = null) {
        trackError()
        if (!logLineWanted()) return
        if (consoleLoggingEnabled) PlatformLog.write(tag, LogLevel.Error, msg, t)
        informListener(msg, t, LogLevel.Error)
    }

    /**
     * True when anything receives log lines: console logging, a log listener, or a collector of the
     * SDK's log messages. Use it to skip building expensive log text that nobody would see.
     */
    public fun logEnabled(): Boolean =
        logListener != null || consoleLoggingEnabled || messageFlow.subscriptionCount.value > 0

    /** Whether anything at all wants a line: one of the receivers [logEnabled] names, or the log gathering capture. */
    private fun logLineWanted(): Boolean = logEnabled() || isCapturingLogs()

    /**
     * Records that the condition behind a health check log code happened [count] times. A code
     * recorded before the health check exists, for example by a call made before init or by init
     * itself, is kept and handed over by [setHealthChecker].
     */
    internal fun trackLogCode(code: String, count: Int = 1) {
        trackerOrHold { pendingLogCodeCounts[code] = (pendingLogCodeCounts[code] ?: 0) + count }?.recordLogCode(code, count)
    }

    private fun trackWarning() {
        trackerOrHold { pendingWarnings++ }?.logWarning()
    }

    private fun trackError() {
        trackerOrHold { pendingErrors++ }?.logError()
    }

    /** Returns the health tracker, or runs [hold] to keep a count for it when there is none yet. */
    private inline fun trackerOrHold(hold: () -> Unit): HealthTracker? = synchronized(pendingLogCodesLock) {
        healthTracker.also { if (it == null) hold() }
    }

    /** The log codes recorded and not yet taken by the health check, with how often each was recorded. */
    internal fun pendingLogCodes(): Map<String, Int> = synchronized(pendingLogCodesLock) { pendingLogCodeCounts.toMap() }

    /**
     * Sends warnings, errors and log codes to [healthTracker] from now on, and hands it those counted
     * before. With null, counts are kept again until a tracker is set.
     */
    internal fun setHealthChecker(healthTracker: HealthTracker?) {
        var warnings = 0
        var errors = 0
        var codes = emptyMap<String, Int>()
        synchronized(pendingLogCodesLock) {
            this.healthTracker = healthTracker
            if (healthTracker != null) {
                warnings = pendingWarnings
                errors = pendingErrors
                codes = pendingLogCodeCounts.toMap()
                pendingWarnings = 0
                pendingErrors = 0
                pendingLogCodeCounts.clear()
            }
        }
        v("[ModuleLog] Setting healthTracker W:$warnings E:$errors")
        if (healthTracker == null) {
            return
        }
        repeat(errors) { healthTracker.logError() }
        repeat(warnings) { healthTracker.logWarning() }
        for ((code, count) in codes) {
            healthTracker.recordLogCode(code, count)
        }
    }

    private fun informListener(msg: String, t: Throwable?, level: LogLevel) {
        try {
            val line = if (t == null) msg else msg + t.stackTraceToString()
            messageFlow.tryEmit(LogMessage(level, line))
            logListener?.LogHappened(line, level)
            captureLogLine(line, level)
        } catch (ex: Exception) {
            PlatformLog.write(tag, LogLevel.Error, "[ModuleLog] Failed to inform listener [$ex]", null)
        }
    }

    // ---- per user log gathering ----

    /**
     * Hands the logger what it needs to act on the log gathering directive, which the configuration module has read by
     * now, and applies the directive right away. Setters, not constructor parameters: the logger exists long before
     * these do. Deliveries run on [scope], the instance's.
     */
    internal fun setLogGatheringProviders(
        configProvider: ConfigurationProvider,
        consentProvider: ConsentProvider,
        requestQueueProvider: RequestQueueProvider,
        deviceIdProvider: DeviceIdProvider,
        scope: CoroutineScope,
    ) {
        v("[ModuleLog] Setting the log gathering providers, held lines:[${heldLogLineCount()}], awaiting consent:[${awaitingConsentLineCount()}]")
        this.configProvider = configProvider
        this.consentProvider = consentProvider
        this.requestQueueProvider = requestQueueProvider
        this.deviceIdProvider = deviceIdProvider
        deliveryScope = scope

        releaseConsentedLogLines()
        applyLogGatheringDirective("init")
    }

    /** Applies the provider's current directive to what is held. [source] is for the log line only. */
    internal fun applyLogGatheringDirective(source: String) {
        val provider = configProvider
        if (provider == null) {
            //the configuration module hands itself over during init, so until it does there is no directive to read.
            //Capture keeps going in the meantime
            v("[ModuleLog] applyLogGatheringDirective, no configuration provider yet, source:[$source]")
            return
        }

        val state = provider.getLogGatheringState()
        val gatherId = provider.getLogGatheringId()
        val levels = provider.getLogGatheringLevels()
        val batchSize = provider.getLogGatheringBatchSize()

        if (!adoptLogGatheringDirective(state, gatherId, levels, batchSize)) {
            return
        }

        d("[ModuleLog] applyLogGatheringDirective, source:[$source], state:[$state], id:[$gatherId], levels:[$levels], batch size:[$batchSize], held lines:[${heldLogLineCount()}]")

        if (state != LogGatheringState.GATHERING) {
            uploadTailBatch()
            return
        }

        scheduleLogDelivery(false)
    }

    /** The queue is usable only from here on, so this is the first chance for the init lines to go out. */
    internal fun onSdkInitFinished() {
        sdkInitFinished = true

        if (isGatheringLogs()) {
            d("[ModuleLog] onSdkInitFinished, uploading the lines gathered during init")
            scheduleLogDelivery(true)
        }
    }

    /** Sends the partial batch too, so that a buffer that never fills a batch still goes out; the timer calls it. */
    internal fun flushGatheredLogs() {
        if (isGatheringLogs() && heldLogLineCount() > 0) {
            scheduleLogDelivery(true)
        }
    }

    /**
     * Uploads every buffered line on the calling thread, so that each request is queued with the current device ID.
     * Called right before the device ID changes without merge, after which the gather is stopped. A delivery already
     * under way is let finish first, for a second at most; the batch it took is queued under the device ID it was
     * taken for whenever it finishes, or the one that was merged into since.
     */
    internal fun flushGatheredLogsBeforeDeviceIdChange() {
        val requestQueue = requestQueueProvider
        if (!isGatheringLogs() || requestQueue == null) {
            return
        }

        //waits for a delivery that is running; one that starts after the gather stopped finds nothing to take
        val deliveryFinished = takeDeliveryLockWithin(deliveryWaitLimit)
        if (!deliveryFinished) {
            w("[ModuleLog] flushGatheredLogsBeforeDeviceIdChange, a log batch delivery is still running")
        }
        setOwnTransportWork(true)
        try {
            //a refused batch ends the loop, it is put back and the stop that follows drops it
            do {
                val uploaded = uploadLogBatch(requestQueue, true)
            } while (uploaded)
        } catch (ex: Exception) {
            e("[ModuleLog] flushGatheredLogsBeforeDeviceIdChange, failed to upload the gathered lines, $ex")
        } finally {
            setOwnTransportWork(false)
            if (deliveryFinished) {
                deliveryLock.unlock()
            }
        }
    }

    /**
     * Notes that the server is about to be asked to merge the user of [mergedDeviceId] into [deviceId]: a batch taken
     * for [mergedDeviceId] that is queued from here on goes out under [deviceId], as the server knows the other no more
     * once it merged.
     */
    internal fun onDeviceIdMerge(mergedDeviceId: String, deviceId: String) {
        synchronized(logBufferLock) { mergedDeviceIds.merge(mergedDeviceId, deviceId) }
    }

    /** The device ID to queue [batch] under: the one it was taken for, or the one that was merged into since. */
    private fun deviceIdToQueueUnder(batch: LogBatch): String? = synchronized(logBufferLock) { mergedDeviceIds.current(batch.deviceId) }

    /**
     * Takes [deliveryLock] on the calling thread once the delivery holding it finishes, waiting [limit] at most, as the
     * caller holds the instance's lock: a delivery whose line reaches an app log listener that calls the SDK waits for
     * that lock in turn. False when the delivery did not finish in time, or the waiting thread was interrupted, and
     * the lock was not taken.
     */
    private fun takeDeliveryLockWithin(limit: Duration): Boolean = try {
        runBlocking {
            val deadline = TimeSource.Monotonic.markNow() + limit
            while (!deliveryLock.tryLock()) {
                if (deadline.hasPassedNow()) {
                    return@runBlocking false
                }
                delay(5)
            }
            true
        }
    } catch (e: Exception) {
        if (!restoreInterrupt(e)) {
            throw e
        }
        false
    }

    /**
     * Marks the calling thread as sending a gathered batch, so what it logs meanwhile is not gathered. A coroutine
     * clears the mark before it suspends, as it may resume on another thread.
     */
    internal fun setOwnTransportWork(transporting: Boolean) {
        uploadingLogBatch.set(transporting)
    }

    /** The app may not come back, get the partial batch out now. */
    internal fun onAppEnteredBackground() {
        if (!isGatheringLogs()) {
            return
        }

        //nothing is persisted, so the only way the tail survives the app going away is getting it out now
        scheduleLogDelivery(true)
    }

    /** Back to the fresh process state: undecided, nothing held, capturing speculatively. Nothing is persisted. */
    internal fun haltLogGathering() {
        configProvider = null
        consentProvider = null
        requestQueueProvider = null
        deviceIdProvider = null
        deliveryScope = null
        sdkInitFinished = false

        synchronized(logBufferLock) {
            logGatheringState = LogGatheringState.UNDECIDED
            logGatherId = null
            logGatherLevels = ModuleConfiguration.logGatheringAllLevels
            logGatherBatchSize = ModuleConfiguration.logGatheringDefaultBatchSize
            pendingTailBatch = null
            mergedDeviceIds.clear()
            clearBufferLocked()
        }
    }

    /** Whether lines still have to be held, so that the level methods reach the capture when nothing else listens. */
    internal fun isCapturingLogs(): Boolean = logGatheringState != LogGatheringState.NOT_GATHERING

    internal fun isGatheringLogs(): Boolean = logGatheringState == LogGatheringState.GATHERING

    /** How many lines the buffer holds for the next batches. */
    internal fun heldLogLineCount(): Int = synchronized(logBufferLock) { gatheredLines.size }

    /** How many lines wait for their consent, outside of the buffer. */
    internal fun awaitingConsentLineCount(): Int = synchronized(logBufferLock) { linesAwaitingConsent.size }

    private fun captureLogLine(msg: String, level: LogLevel) {
        if (uploadingLogBatch.get()) {
            //this thread is uploading a batch, everything it logs is this feature's own transport commentary
            return
        }
        if (!isCapturingLogs()) {
            return
        }
        if (msg.contains(transportMarker)) {
            //a line that carries an uploaded batch. The request path logs the request it queues, and gathering that
            //would nest every batch inside the next one and keep an idle SDK gathering forever
            return
        }

        val levelChar = levelToChar(level)
        val consentFeatures = logLineConsentFeatures(msg)
        val consentGiven = logLineConsentGiven(consentFeatures)
        var completesBatch = false

        synchronized(logBufferLock) {
            if (!isCapturingLogs()) {
                return
            }
            if (isGatheringLogs() && levelChar !in logGatherLevels) {
                //level filtering is deferred while nothing is decided: the wanted levels are not known yet, so every
                //level is captured and the buffer is filtered when a directive names them
                return
            }

            //the wall clock and not UtilsTime.currentTimestampMs, whose unique values would shift the timestamps of events
            val line = LogLine(nextLineSequence++, UtilsTime.clock.now().toEpochMilliseconds(), levelChar, trimLogMessage(msg), consentFeatures)
            if (consentGiven) {
                val heldFullBatch = gatheredLines.holdsFullBatch(logGatherBatchSize)
                gatheredLines.add(line)
                trimBufferLocked()

                //only the line that completes a batch asks for a delivery, so lines held back by tracking do not queue one each
                completesBatch = isGatheringLogs() && !heldFullBatch && gatheredLines.holdsFullBatch(logGatherBatchSize)
            } else {
                linesAwaitingConsent.add(line)
                //not counted into 'd', a line waiting for its consent has not joined the gather
                linesAwaitingConsent.trim()
            }
        }

        if (completesBatch) {
            scheduleLogDelivery(false)
        } else if (!consentGiven && logLineConsentGiven(consentFeatures)) {
            //given since it was read above, possibly right after the release that would have moved this line
            releaseConsentedLogLines()
        }
    }

    /**
     * Tells whether a line needing [consentFeatures] may be gathered now. Reads the consent without logging, as it runs
     * inside log calls, and says no until the consent provider is set, so the lines logged before that are held.
     *
     * @param consentFeatures what [logLineConsentFeatures] returned for the line
     * @return true when consent is not required or the consent the line needs is given
     */
    private fun logLineConsentGiven(consentFeatures: Array<String>?): Boolean {
        val consent = consentProvider ?: return false
        if (consentFeatures == null) {
            return consent.getConsentSilently(Countly.CountlyFeatureNames.events) && consent.getConsentSilently(Countly.CountlyFeatureNames.users)
        }
        return consentFeatures.any { consent.getConsentSilently(it) }
    }

    /**
     * Moves the lines whose consent is given by now into the buffer, in capture order with the lines already in it, and
     * asks for a delivery when a full batch is held. Called when consent is given, when the settings change, which can
     * lift the consent requirement or turn tracking back on, and when the providers are set.
     */
    internal fun releaseConsentedLogLines() {
        val consent = consentProvider ?: return

        //decided before taking the lock, which nothing may call out of
        val givenFeatures = ModuleConsent.validFeatureNames.filterTo(HashSet()) { consent.getConsentSilently(it) }
        val unattributedGiven = Countly.CountlyFeatureNames.events in givenFeatures && Countly.CountlyFeatureNames.users in givenFeatures

        synchronized(logBufferLock) {
            val released = linesAwaitingConsent.removeIf { line -> line.consentFeatures?.any { it in givenFeatures } ?: unattributedGiven }
            if (released.isNotEmpty()) {
                gatheredLines.merge(released)
                trimBufferLocked()
            }
        }

        if (hasFullLogBatch()) {
            scheduleLogDelivery(false)
        }
    }

    /** Applies a directive to what is held. Returns true if anything changed. */
    private fun adoptLogGatheringDirective(newState: LogGatheringState, newGatherId: String?, newLevels: String, newBatchSize: Int): Boolean =
        synchronized(logBufferLock) {
            val changed = logGatheringState != newState ||
                logGatherId != newGatherId ||
                logGatherLevels != newLevels ||
                logGatherBatchSize != newBatchSize

            if (!changed) {
                return@synchronized false
            }

            val wasGathering = isGatheringLogs()
            val previousGatherId = logGatherId

            logGatheringState = newState
            logGatherId = newGatherId
            logGatherLevels = newLevels
            logGatherBatchSize = newBatchSize

            when (newState) {
                LogGatheringState.NOT_GATHERING -> {
                    //a stopped gather's held lines go out once under its id; lines held while undecided are dropped
                    if (wasGathering && previousGatherId != null) {
                        pendingTailBatch = takeAllLinesLocked(previousGatherId)
                    }
                    clearBufferLocked()
                }
                LogGatheringState.GATHERING -> {
                    if (wasGathering && previousGatherId != null && previousGatherId != newGatherId) {
                        //a new gather, the held lines belong to the previous one and the server would reject them
                        clearBufferLocked()
                    } else {
                        //adoption, or a levels or batch size change inside the same gather: what is held is this gather's
                        adoptUndecidedDropsLocked(newLevels)
                        filterBufferLocked()
                        trimBufferLocked()
                    }
                }
                LogGatheringState.UNDECIDED -> {
                    //nothing has decided anything yet, keep capturing every level and wait for the server
                }
            }

            true
        }

    /** Runs a delivery on the instance's scope, never on the caller's thread, which may be inside a store write. */
    private fun scheduleLogDelivery(includePartialBatch: Boolean) {
        if (!sdkInitFinished) {
            //the request queue is not usable before init finishes, the tail goes out from 'onSdkInitFinished'
            return
        }

        val scope = deliveryScope ?: return
        scope.launch {
            deliveryLock.withLock {
                deliverLogBatches(includePartialBatch)
            }
        }
    }

    /** Uploads one batch, with capture suppressed on this thread, and queues another run while full batches remain. */
    private fun deliverLogBatches(includePartialBatch: Boolean) {
        val requestQueue = requestQueueProvider ?: return

        setOwnTransportWork(true)
        try {
            val provider = configProvider
            if (provider != null && !provider.getTrackingEnabled()) {
                //the request queue refuses everything while tracking is off, so taking the lines out of the buffer now
                //would only lose them. They stay held, oldest first, until tracking is back on
                d("[ModuleLog] deliverLogBatches, tracking is disabled, keeping the gathered lines buffered")
                return
            }

            //one batch waits in the queue at a time, so offline lines stay in the capped buffer instead of crowding it
            if (requestQueue.queueContainsSdkLogs()) {
                d("[ModuleLog] deliverLogBatches, a log batch is still waiting in the request queue, delivering the rest once it is sent")
                resumeDeliveryWhenQueueDrains(requestQueue)
                return
            }
            //no batch is waiting, so a resume that was asked for and lost would only hold up the next one
            deliveryAwaitsQueueDrain.value = false

            if (uploadLogBatch(requestQueue, includePartialBatch) && hasMoreToDeliver(includePartialBatch)) {
                scheduleLogDelivery(includePartialBatch)
            }
        } catch (ex: Exception) {
            e("[ModuleLog] deliverLogBatches, failed to upload the gathered log batch, $ex")
        } finally {
            setOwnTransportWork(false)
        }
    }

    /**
     * Runs the delivery again once the request queue has sent everything it holds, the waiting log batch included, so a
     * backlog keeps going out one batch at a time instead of one batch per timer tick. A partial batch may go out then
     * too, since nothing else sends the remainder while the app is in the background. Only one such run waits at a time.
     *
     * @param requestQueue the queue holding the waiting batch
     */
    private fun resumeDeliveryWhenQueueDrains(requestQueue: RequestQueueProvider) {
        if (!deliveryAwaitsQueueDrain.compareAndSet(expect = false, update = true)) {
            return
        }

        requestQueue.registerInternalGlobalRequestCallbackAction {
            deliveryAwaitsQueueDrain.value = false
            scheduleLogDelivery(true)
        }

        //the queue may have been sent between the check and the registration, and then only its next request would run it
        if (!requestQueue.queueContainsSdkLogs() && deliveryAwaitsQueueDrain.compareAndSet(expect = true, update = false)) {
            scheduleLogDelivery(true)
        }
    }

    /**
     * Takes one batch out of the buffer and hands it to the request queue, putting it back if the queue refuses it. The
     * caller marks its thread as this feature's own transport work.
     *
     * @param requestQueue the queue to hand the batch to
     * @param includePartialBatch whether a batch smaller than the batch size may be taken
     * @return true when a batch was handed over
     */
    private fun uploadLogBatch(requestQueue: RequestQueueProvider, includePartialBatch: Boolean): Boolean {
        val batch = takeLogBatch(includePartialBatch) ?: return false

        d("[ModuleLog] uploadLogBatch, uploading a gathered log batch, size:[${batch.payload.length}] characters")
        if (!requestQueue.sendSdkLogs(batch.payload, deviceIdToQueueUnder(batch))) {
            //the queue refused it (torn down, or tracking flipped off in between), so the lines are still ours
            restoreLogBatch(batch)
            return false
        }
        return true
    }

    /**
     * One batch taken out of the buffer: the payload plus what it was built from, so a refused send can put it back,
     * and the device ID when it was taken, which its lines were gathered for ([deviceIdToQueueUnder]).
     */
    private class LogBatch(val gatherId: String, val payload: String, val lines: List<LogLine>, val dropped: Int, val deviceId: String?)

    /** Takes up to one batch of the oldest lines, or null when there is nothing to upload. */
    private fun takeLogBatch(includePartialBatch: Boolean): LogBatch? = synchronized(logBufferLock) {
        val gatherId = logGatherId
        if (!isGatheringLogs() || gatherId == null || gatheredLines.size == 0) {
            return@synchronized null
        }
        if (!includePartialBatch && !gatheredLines.holdsFullBatch(logGatherBatchSize)) {
            return@synchronized null
        }

        val count = gatheredLines.batchLineCount(logGatherBatchSize)
        val taken = gatheredLines.first(count)
        val batch = LogBatch(gatherId, buildLogBatchPayload(gatherId, droppedLogLineCount, taken, reportedTime), taken, droppedLogLineCount, deviceIdProvider?.getDeviceId())
        gatheredLines.removeFirst(count)
        //the loss is reported once, with the batch that follows it
        droppedLogLineCount = 0

        batch
    }

    /**
     * Puts a batch the queue refused back at the front of the buffer, oldest first, drop count included. A batch of a
     * gather that has ended since is dropped instead, the next gather must not adopt it.
     */
    private fun restoreLogBatch(batch: LogBatch) {
        synchronized(logBufferLock) {
            if (!isGatheringLogs() || batch.gatherId != logGatherId) {
                return
            }
            gatheredLines.addFirst(batch.lines)
            droppedLogLineCount += batch.dropped
            trimBufferLocked()
        }
    }

    private fun hasFullLogBatch(): Boolean = synchronized(logBufferLock) {
        isGatheringLogs() && gatheredLines.holdsFullBatch(logGatherBatchSize)
    }

    /**
     * @param includePartialBatch whether a batch smaller than the batch size may go, as for a flush
     * @return true while a full batch is held, or any line at all when a partial batch may go
     */
    private fun hasMoreToDeliver(includePartialBatch: Boolean): Boolean {
        if (!includePartialBatch) {
            return hasFullLogBatch()
        }
        return synchronized(logBufferLock) { isGatheringLogs() && gatheredLines.size > 0 }
    }

    /**
     * Enforces both ceilings on the buffer by dropping the oldest lines. While gathering they count into 'd'. While still
     * undecided every level is captured, so the drops are counted per level, and only the levels the adopted directive
     * asks for are added to 'd' later.
     */
    private fun trimBufferLocked() {
        val dropped = gatheredLines.trim()
        if (isGatheringLogs()) {
            droppedLogLineCount += dropped.size
            return
        }

        for (line in dropped) {
            val levelIndex = ModuleConfiguration.logGatheringAllLevels.indexOf(line.level)
            if (levelIndex >= 0) {
                undecidedDropsPerLevel[levelIndex]++
            }
        }
    }

    /**
     * Adds the lines dropped while undecided to 'd', for the levels the gather asks for only.
     *
     * @param levels the levels of the adopted directive
     */
    private fun adoptUndecidedDropsLocked(levels: String) {
        for (i in undecidedDropsPerLevel.indices) {
            if (ModuleConfiguration.logGatheringAllLevels[i] in levels) {
                droppedLogLineCount += undecidedDropsPerLevel[i]
            }
            undecidedDropsPerLevel[i] = 0
        }
    }

    /**
     * Takes every held line as one batch of the given gather.
     *
     * @param gatherId the gather the lines belong to
     * @return the batch, or null when nothing is held
     */
    private fun takeAllLinesLocked(gatherId: String): LogBatch? {
        if (gatheredLines.size == 0) {
            return null
        }
        val lines = gatheredLines.first(gatheredLines.size)
        return LogBatch(gatherId, buildLogBatchPayload(gatherId, droppedLogLineCount, lines, reportedTime), lines, droppedLogLineCount, deviceIdProvider?.getDeviceId())
    }

    /** Hands the last batch of a stopped gather to the request queue, once. The lines are gone if the queue refuses it. */
    private fun uploadTailBatch() {
        val tail = synchronized(logBufferLock) {
            pendingTailBatch.also { pendingTailBatch = null }
        }

        val requestQueue = requestQueueProvider
        if (tail == null || requestQueue == null || !sdkInitFinished) {
            return
        }

        setOwnTransportWork(true)
        try {
            d("[ModuleLog] uploadTailBatch, uploading the last [${tail.lines.size}] lines of the stopped gather")
            if (!requestQueue.sendSdkLogs(tail.payload, deviceIdToQueueUnder(tail))) {
                d("[ModuleLog] uploadTailBatch, the request queue refused the last batch, its lines are dropped")
            }
        } catch (ex: Exception) {
            e("[ModuleLog] uploadTailBatch, failed to upload the last batch, $ex")
        } finally {
            setOwnTransportWork(false)
        }
    }

    /** Drops the lines of unwanted levels from both lists. Not counted as dropped, they were never wanted. */
    private fun filterBufferLocked() {
        val levels = logGatherLevels
        gatheredLines.removeIf { it.level !in levels }
        linesAwaitingConsent.removeIf { it.level !in levels }
    }

    private fun clearBufferLocked() {
        gatheredLines.clear()
        linesAwaitingConsent.clear()
        droppedLogLineCount = 0
        undecidedDropsPerLevel.fill(0)
    }

    private class LogLine(
        val sequence: Long,
        val timestamp: Long,
        val level: Char,
        val message: String,
        //the features any one of whose consent lets the line go, null when it needs both the events and the users consent
        val consentFeatures: Array<String>?,
    )

    /** Lines in capture order and the characters they hold, kept within both ceilings by dropping the oldest. */
    private class LogLineList {
        private val lines = ArrayList<LogLine>()
        private var chars = 0

        /** How many lines the list holds. */
        val size: Int
            get() = lines.size

        /**
         * Whether the oldest lines make a full batch: [batchSize] of them, or as many as fill [batchCharBudget]. Long
         * lines fill it before the buffer reaches its character ceiling, which would drop them.
         */
        fun holdsFullBatch(batchSize: Int): Boolean = lines.size >= batchSize || chars >= batchCharBudget

        /** How many of the oldest lines one batch takes: at most [batchSize], within [batchCharBudget], at least one. */
        fun batchLineCount(batchSize: Int): Int {
            var count = 0
            var batchChars = 0
            while (count < minOf(batchSize, lines.size)) {
                batchChars += lines[count].message.length
                if (count > 0 && batchChars > batchCharBudget) {
                    break
                }
                count++
            }
            return count
        }

        /** Adds [line] after the others. */
        fun add(line: LogLine) {
            lines.add(line)
            chars += line.message.length
        }

        /** Adds [added], after which the list is put back in capture order. */
        fun merge(added: List<LogLine>) {
            for (line in added) {
                add(line)
            }
            lines.sortBy { it.sequence }
        }

        /** Puts [restored], lines taken from the front, back in front of the rest. */
        fun addFirst(restored: List<LogLine>) {
            lines.addAll(0, restored)
            for (line in restored) {
                chars += line.message.length
            }
        }

        /** A copy of the [count] oldest lines, which stay in the list; [count] is at most the size. */
        fun first(count: Int): List<LogLine> = ArrayList(lines.subList(0, count))

        /** Removes the [count] oldest lines; [count] is at most the size. */
        fun removeFirst(count: Int) {
            val removed = lines.subList(0, count)
            for (line in removed) {
                chars -= line.message.length
            }
            removed.clear()
        }

        /** Removes the lines [predicate] selects and returns them, in their order. */
        fun removeIf(predicate: (LogLine) -> Boolean): List<LogLine> {
            val removed = ArrayList<LogLine>()
            val iterator = lines.iterator()
            while (iterator.hasNext()) {
                val line = iterator.next()
                if (predicate(line)) {
                    iterator.remove()
                    chars -= line.message.length
                    removed.add(line)
                }
            }
            return removed
        }

        /** Drops the oldest lines until the list is within both ceilings, and returns them, oldest first. */
        fun trim(): List<LogLine> {
            val dropped = ArrayList<LogLine>()
            while (lines.size > ModuleConfiguration.logGatheringMaxBufferedLines || (chars > gatheredCharCeiling && lines.size > 1)) {
                val line = lines.removeAt(0)
                chars -= line.message.length
                dropped.add(line)
            }
            return dropped
        }

        /** Removes every line. */
        fun clear() {
            lines.clear()
            chars = 0
        }
    }

    internal companion object {
        //'sdk_logs' payload keys
        const val keyBatchGatherId = "i"
        const val keyBatchDroppedCount = "d"
        const val keyBatchLines = "l"

        //keys of a single line inside the payload
        const val keyLineTimestamp = "t"
        const val keyLineLevel = "l"
        const val keyLineMessage = "m"

        //the server stores at most this many characters of a single message, so there is no point in uploading more
        const val maxMessageLength = 4096

        //second ceiling, on the characters each list of lines holds, since one line can be 'maxMessageLength' long
        const val gatheredCharCeiling = 128 * 1024

        //the characters that complete a batch before its lines do: half the ceiling, so the lines logged while it is
        //delivered still fit in the buffer
        const val batchCharBudget = gatheredCharCeiling / 2

        //a log line carrying an uploaded batch is never gathered, or each batch would nest the previous one
        const val keySdkLogs = "sdk_logs"
        const val transportMarker = keySdkLogs + "="

        //where the events module logs the key of the event it records, as in "recordEventInternal, key:[[CLY]_view]"
        private const val eventKeyField = "key:["

        //how long the flush before a device ID change waits for a delivery under way, as long as the Android SDK waits
        private val deliveryWaitLimit = 1.seconds

        /**
         * The consent a gathered line needs while consent is required, by the name its message starts with in brackets,
         * as in "[ModuleEvents] ..." or "[CountlyPush, init] ...". A line of any other name, such as those of the store,
         * the request queue and init, can quote any feature's data, so it needs both the events and the users consent.
         */
        private val logLineConsent: Map<String, Array<String>> = HashMap<String, Array<String>>().apply {
            mapLogLineConsent(Countly.CountlyFeatureNames.events, "ModuleEvents", "Events")
            mapLogLineConsent(Countly.CountlyFeatureNames.sessions, "ModuleSessions", "Sessions")
            mapLogLineConsent(Countly.CountlyFeatureNames.views, "ModuleViews", "Views", "View")
            mapLogLineConsent(Countly.CountlyFeatureNames.users, "ModuleUserProfile", "UserProfile", "UserData")
            mapLogLineConsent(Countly.CountlyFeatureNames.crashes, "ModuleCrash", "Crashes", "BreadcrumbHelper")
            mapLogLineConsent(Countly.CountlyFeatureNames.location, "ModuleLocation", "Location")
            mapLogLineConsent(Countly.CountlyFeatureNames.attribution, "ModuleAttribution", "Attribution")
            mapLogLineConsent(Countly.CountlyFeatureNames.starRating, "ModuleRatings", "Ratings")
            mapLogLineConsent(Countly.CountlyFeatureNames.feedback, "ModuleFeedback", "Feedback", "FeedbackDialogWebViewClient", "reportFeedbackWidgetCancelButton")
            mapLogLineConsent(Countly.CountlyFeatureNames.remoteConfig, "ModuleRemoteConfig", "RemoteConfig", "RemoteConfigValueStore")
            mapLogLineConsent(Countly.CountlyFeatureNames.apm, "ModuleAPM", "Apm")
            mapLogLineConsent(Countly.CountlyFeatureNames.content, "ModuleContent")
            mapLogLineConsent(Countly.CountlyFeatureNames.push, "CountlyPush", "CountlyPushActivity", "CountlyConfigPush", "MessageImpl", "onRegistrationId")
        }

        /** Maps the bracketed [names] a feature's log lines start with, without the brackets, to the consent of [feature]. */
        private fun MutableMap<String, Array<String>>.mapLogLineConsent(feature: String, vararg names: String) {
            val features = arrayOf(feature)
            for (name in names) {
                put(name, features)
            }
        }

        /**
         * Finds the consent a log line needs from the bracketed name it starts with, up to the closing bracket or a comma.
         * An events line about another feature's internal event, such as a view, needs the consent that event is
         * recorded under, see [InternalEvents.consents].
         *
         * @param msg the line as it was logged
         * @return the features any one of whose consent lets the line go, or null for a line that needs both the events
         * and the users consent
         */
        fun logLineConsentFeatures(msg: String): Array<String>? {
            if (msg.isEmpty() || msg[0] != '[') {
                return null
            }
            var end = msg.indexOf(']')
            val comma = msg.indexOf(',')
            if (comma > 0 && (end < 0 || comma < end)) {
                end = comma
            }
            val features = if (end > 1) logLineConsent[msg.substring(1, end)] else null
            if (features == null || features[0] != Countly.CountlyFeatureNames.events) {
                return features
            }

            //the events module logs every internal event before checking the consent of the feature it belongs to
            val keyStart = msg.indexOf(eventKeyField)
            if (keyStart < 0 || !msg.startsWith(InternalEvents.keyPrefix, keyStart + eventKeyField.length)) {
                return features
            }
            val key = keyStart + eventKeyField.length
            val keyEnd = msg.indexOf(']', key + InternalEvents.keyPrefix.length)
            return if (keyEnd < 0) null else InternalEvents.consents[msg.substring(key, keyEnd)]
        }

        private fun buildLogBatchPayload(gatherId: String, dropped: Int, batch: List<LogLine>, reportedTime: ReportedTime): String {
            val payloadLines = JSONArray()
            for (line in batch) {
                val payloadLine = JSONObject()
                payloadLine.put(keyLineTimestamp, reportedTime.shifted(line.timestamp))
                payloadLine.put(keyLineLevel, line.level.toString())
                payloadLine.put(keyLineMessage, line.message)
                payloadLines.put(payloadLine)
            }

            val payload = JSONObject()
            //the id has to be the one the directive named, the server rejects a batch that carries another
            payload.put(keyBatchGatherId, gatherId)
            payload.put(keyBatchDroppedCount, dropped)
            payload.put(keyBatchLines, payloadLines)

            return payload.toString()
        }

        private fun trimLogMessage(msg: String): String = if (msg.length <= maxMessageLength) msg else msg.substring(0, maxMessageLength)

        private fun levelToChar(level: LogLevel): Char = when (level) {
            LogLevel.Error -> 'e'
            LogLevel.Warning -> 'w'
            LogLevel.Info -> 'i'
            LogLevel.Debug -> 'd'
            LogLevel.Verbose -> 'v'
        }
    }
}

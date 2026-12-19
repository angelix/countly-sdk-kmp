@_exported import ExportedKotlinPackages
@_exported import KotlinCoroutineSupport
import KotlinRuntime
import KotlinRuntimeSupport
@_implementationOnly import SharedBridge_OrgJetbrainsKotlinxKotlinxCoroutinesCore

@_documentation(visibility: internal)
extension ExportedKotlinPackages.kotlinx.coroutines.flow.Flow where Self : ExportedKotlinPackages.kotlinx.coroutines.flow.__Flow {
    /// Accepts the given [collector] and [emits][FlowCollector.emit] values into it.
    /// 
    /// This method can be used along with SAM-conversion of [FlowCollector]:
    /// ```
    /// myFlow.collect { value -> println("Collected $value") }
    /// ```
    /// 
    /// ### Method inheritance
    /// 
    /// To ensure the context preservation property, it is not recommended implementing this method directly.
    /// Instead, [AbstractFlow] can be used as the base type to properly ensure flow's properties.
    /// 
    /// All default flow implementations ensure context preservation and exception transparency properties on a best-effort basis
    /// and throw [IllegalStateException] if a violation was detected.
    public func collect(
        collector: any ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector
    ) async throws -> Swift.Void {
        return try await withKotlinContinuation { continuation, exception, cancellation in
            let _: Bool = kotlinx_coroutines_flow_Flow_collect__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_coroutines_flow_FlowCollector__(self.__externalRCRef(), collector.__externalRCRef(), Unmanaged.passRetained((continuation as (Swift.Void) -> Swift.Void) as AnyObject).toOpaque(), Unmanaged.passRetained((exception as (Swift.Optional<Swift.Error>) -> Swift.Void) as AnyObject).toOpaque(), cancellation.__externalRCRef())
        }
    }
}
extension ExportedKotlinPackages.kotlinx.coroutines.flow.Flow {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector where Self : ExportedKotlinPackages.kotlinx.coroutines.flow.__FlowCollector {
    /// Collects the value emitted by the upstream.
    /// This method is not thread-safe and should not be invoked concurrently.
    public func emit(
        value: (any KotlinRuntimeSupport._KotlinBridgeable)?
    ) async throws -> Swift.Void {
        return try await withKotlinContinuation { continuation, exception, cancellation in
            let _: Bool = kotlinx_coroutines_flow_FlowCollector_emit__TypesOfArguments__Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable___(self.__externalRCRef(), value.map { it in it.__externalRCRef() } ?? nil, Unmanaged.passRetained((continuation as (Swift.Void) -> Swift.Void) as AnyObject).toOpaque(), Unmanaged.passRetained((exception as (Swift.Optional<Swift.Error>) -> Swift.Void) as AnyObject).toOpaque(), cancellation.__externalRCRef())
        }
    }
}
extension ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.kotlinx.coroutines.flow.SharedFlow where Self : ExportedKotlinPackages.kotlinx.coroutines.flow.__SharedFlow {
    /// A snapshot of the replay cache.
    public var replayCache: [(any KotlinRuntimeSupport._KotlinBridgeable)?] {
        get {
            return kotlinx_coroutines_flow_SharedFlow_replayCache_get(self.__externalRCRef()) as! Swift.Array<Swift.Optional<any KotlinRuntimeSupport._KotlinBridgeable>>
        }
    }
    /// Accepts the given [collector] and [emits][FlowCollector.emit] values into it.
    /// To emit values from a shared flow into a specific collector, either `collector.emitAll(flow)` or `collect { ... }`
    /// SAM-conversion can be used.
    /// 
    /// **A shared flow never completes**. A call to [Flow.collect] or any other terminal operator
    /// on a shared flow never completes normally.
    /// 
    /// It is guaranteed that, by the time the first suspension happens, [collect] has already subscribed to the
    /// [SharedFlow] and is eligible for receiving emissions. In particular, the following code will always print `1`:
    /// ```
    /// val flow = MutableSharedFlow<Int>()
    /// launch(start = CoroutineStart.UNDISPATCHED) {
    ///     flow.collect { println(1) }
    /// }
    /// flow.emit(1)
    /// ```
    /// 
    /// - See: `Flow.collect` for implementation and inheritance details.
    public func collect(
        collector: any ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector
    ) async throws -> Swift.Never {
        return try await withKotlinContinuation { continuation, exception, cancellation in
            let _: Bool = kotlinx_coroutines_flow_SharedFlow_collect__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_coroutines_flow_FlowCollector__(self.__externalRCRef(), collector.__externalRCRef(), Unmanaged.passRetained((continuation as (Swift.Never) -> Swift.Void) as AnyObject).toOpaque(), Unmanaged.passRetained((exception as (Swift.Optional<Swift.Error>) -> Swift.Void) as AnyObject).toOpaque(), cancellation.__externalRCRef())
        }
    }
}
extension ExportedKotlinPackages.kotlinx.coroutines.flow.SharedFlow {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow where Self : ExportedKotlinPackages.kotlinx.coroutines.flow.__StateFlow {
    /// The current value of this state flow.
    public var value: (any KotlinRuntimeSupport._KotlinBridgeable)? {
        get {
            return { switch kotlinx_coroutines_flow_StateFlow_value_get(self.__externalRCRef()) { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }()
        }
    }
}
extension ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.kotlinx.coroutines.flow.SharedFlow, ExportedKotlinPackages.kotlinx.coroutines.flow.__SharedFlow, KotlinCoroutineSupport.KotlinSharedFlow where Wrapped : ExportedKotlinPackages.kotlinx.coroutines.flow._SharedFlow {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow, ExportedKotlinPackages.kotlinx.coroutines.flow.__StateFlow, KotlinCoroutineSupport.KotlinStateFlow where Wrapped : ExportedKotlinPackages.kotlinx.coroutines.flow._StateFlow {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.kotlinx.coroutines.flow.Flow, ExportedKotlinPackages.kotlinx.coroutines.flow.__Flow, KotlinCoroutineSupport.KotlinFlow where Wrapped : ExportedKotlinPackages.kotlinx.coroutines.flow._Flow {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector, ExportedKotlinPackages.kotlinx.coroutines.flow.__FlowCollector where Wrapped : ExportedKotlinPackages.kotlinx.coroutines.flow._FlowCollector {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.kotlinx.coroutines.flow._SharedFlow {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.kotlinx.coroutines.flow._StateFlow {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.kotlinx.coroutines.flow._Flow {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.kotlinx.coroutines.flow._FlowCollector {
}
extension ExportedKotlinPackages.kotlinx.coroutines.flow {
    /// An asynchronous data stream that sequentially emits values and completes normally or with an exception.
    /// 
    /// _Intermediate operators_ on the flow such as [map], [filter], [take], [zip], etc are functions that are
    /// applied to the _upstream_ flow or flows and return a _downstream_ flow where further operators can be applied to.
    /// Intermediate operations do not execute any code in the flow and are not suspending functions themselves.
    /// They only set up a chain of operations for future execution and quickly return.
    /// This is known as a _cold flow_ property.
    /// 
    /// _Terminal operators_ on the flow are either suspending functions such as [collect], [single], [reduce], [toList], etc.
    /// or [launchIn] operator that starts collection of the flow in the given scope.
    /// They are applied to the upstream flow and trigger execution of all operations.
    /// Execution of the flow is also called _collecting the flow_  and is always performed in a suspending manner
    /// without actual blocking. Terminal operators complete normally or exceptionally depending on successful or failed
    /// execution of all the flow operations in the upstream. The most basic terminal operator is [collect], for example:
    /// 
    /// ```
    /// try {
    ///     flow.collect { value ->
    ///         println("Received $value")
    ///     }
    /// } catch (e: Exception) {
    ///     println("The flow has thrown an exception: $e")
    /// }
    /// ```
    /// 
    /// By default, flows are _sequential_ and all flow operations are executed sequentially in the same coroutine,
    /// with an exception for a few operations specifically designed to introduce concurrency into flow
    /// execution such as [buffer] and [flatMapMerge]. See their documentation for details.
    /// 
    /// The `Flow` interface does not carry information whether a flow is a _cold_ stream that can be collected repeatedly and
    /// triggers execution of the same code every time it is collected, or if it is a _hot_ stream that emits different
    /// values from the same running source on each collection. Usually flows represent _cold_ streams, but
    /// there is a [SharedFlow] subtype that represents _hot_ streams. In addition to that, any flow can be turned
    /// into a _hot_ one by the [stateIn] and [shareIn] operators, or by converting the flow into a hot channel
    /// via the [produceIn] operator.
    /// 
    /// ### Flow builders
    /// 
    /// There are the following basic ways to create a flow:
    /// 
    /// - [flowOf(...)][flowOf] functions to create a flow from a fixed set of values.
    /// - [asFlow()][asFlow] extension functions on various types to convert them into flows.
    /// - [flow { ... }][flow] builder function to construct arbitrary flows from
    /// sequential calls to [emit][FlowCollector.emit] function.
    /// - [channelFlow { ... }][channelFlow] builder function to construct arbitrary flows from
    /// potentially concurrent calls to the [send][kotlinx.coroutines.channels.SendChannel.send] function.
    /// - [MutableStateFlow] and [MutableSharedFlow] define the corresponding constructor functions to create
    /// a _hot_ flow that can be directly updated.
    /// 
    /// ### Flow constraints
    /// 
    /// All implementations of the `Flow` interface must adhere to two key properties described in detail below:
    /// 
    /// - Context preservation.
    /// - Exception transparency.
    /// 
    /// These properties ensure the ability to perform local reasoning about the code with flows and modularize the code
    /// in such a way that upstream flow emitters can be developed separately from downstream flow collectors.
    /// A user of a flow does not need to be aware of implementation details of the upstream flows it uses.
    /// 
    /// ### Context preservation
    /// 
    /// The flow has a context preservation property: it encapsulates its own execution context and never propagates or leaks
    /// it downstream, thus making reasoning about the execution context of particular transformations or terminal
    /// operations trivial.
    /// 
    /// There is only one way to change the context of a flow: the [flowOn][Flow.flowOn] operator
    /// that changes the upstream context ("everything above the `flowOn` operator").
    /// For additional information refer to its documentation.
    /// 
    /// This reasoning can be demonstrated in practice:
    /// 
    /// ```
    /// val flowA = flowOf(1, 2, 3)
    ///     .map { it + 1 } // Will be executed in ctxA
    ///     .flowOn(ctxA) // Changes the upstream context: flowOf and map
    /// 
    /// // Now we have a context-preserving flow: it is executed somewhere but this information is encapsulated in the flow itself
    /// 
    /// val filtered = flowA // ctxA is encapsulated in flowA
    ///    .filter { it == 3 } // Pure operator without a context yet
    /// 
    /// withContext(Dispatchers.Main) {
    ///     // All non-encapsulated operators will be executed in Main: filter and single
    ///     val result = filtered.single()
    ///     myUi.text = result
    /// }
    /// ```
    /// 
    /// From the implementation point of view, it means that all flow implementations should
    /// only emit from the same coroutine context.
    /// This constraint is efficiently enforced by the default [flow] builder.
    /// The [flow] builder should be used if the flow implementation does not start any coroutines.
    /// Its implementation prevents most of the development mistakes:
    /// 
    /// ```
    /// val myFlow = flow {
    ///     // GlobalScope.launch { // is prohibited
    ///     // launch(Dispatchers.IO) { // is prohibited
    ///     // withContext(CoroutineName("myFlow")) { // is prohibited
    ///     emit(1) // OK
    ///     coroutineScope {
    ///         emit(2) // OK -- still the same coroutine
    ///     }
    /// }
    /// ```
    /// 
    /// Use [channelFlow] if the collection and emission of a flow are to be separated into multiple coroutines.
    /// It encapsulates all the context preservation work and allows you to focus on your
    /// domain-specific problem, rather than invariant implementation details.
    /// It is possible to use any combination of coroutine builders from within [channelFlow].
    /// 
    /// If you are looking for performance and are sure that no concurrent emits and context jumps will happen,
    /// the [flow] builder can be used alongside a [coroutineScope] or [supervisorScope] instead:
    /// - Scoped primitive should be used to provide a [CoroutineScope].
    /// - Changing the context of emission is prohibited, no matter whether it is `withContext(ctx)` or
    /// a builder argument (e.g. `launch(ctx)`).
    /// - Collecting another flow from a separate context is allowed, but it has the same effect as
    /// applying the [flowOn] operator to that flow, which is more efficient.
    /// 
    /// ### Exception transparency
    /// 
    /// When `emit` or `emitAll` throws, the Flow implementations must immediately stop emitting new values and finish with an exception.
    /// For diagnostics or application-specific purposes, the exception may be different from the one thrown by the emit operation,
    /// suppressing the original exception as discussed below.
    /// If there is a need to emit values after the downstream failed, please use the [catch][Flow.catch] operator.
    /// 
    /// The [catch][Flow.catch] operator only catches upstream exceptions, but passes
    /// all downstream exceptions. Similarly, terminal operators like [collect][Flow.collect]
    /// throw any unhandled exceptions that occur in their code or in upstream flows, for example:
    /// 
    /// ```
    /// flow { emitData() }
    ///     .map { computeOne(it) }
    ///     .catch { ... } // catches exceptions in emitData and computeOne
    ///     .map { computeTwo(it) }
    ///     .collect { process(it) } // throws exceptions from process and computeTwo
    /// ```
    /// The same reasoning can be applied to the [onCompletion] operator that is a declarative replacement for the `finally` block.
    /// 
    /// All exception-handling Flow operators follow the principle of exception suppression:
    /// 
    /// If the upstream flow throws an exception during its completion when the downstream exception has been thrown,
    /// the downstream exception becomes superseded and suppressed by the upstream exception, being a semantic
    /// equivalent of throwing from `finally` block. However, this doesn't affect the operation of the exception-handling operators,
    /// which consider the downstream exception to be the root cause and behave as if the upstream didn't throw anything.
    /// 
    /// Failure to adhere to the exception transparency requirement can lead to strange behaviors which make
    /// it hard to reason about the code because an exception in the `collect { ... }` could be somehow "caught"
    /// by an upstream flow, limiting the ability of local reasoning about the code.
    /// 
    /// Flow machinery enforces exception transparency at runtime and throws [IllegalStateException] on any attempt to emit a value,
    /// if an exception has been thrown on previous attempt.
    /// 
    /// ### Reactive streams
    /// 
    /// Flow is [Reactive Streams](http://www.reactive-streams.org/) compliant, you can safely interop it with
    /// reactive streams using `Flow.asPublisher` and `Publisher.asFlow` from `kotlinx-coroutines-reactive` module.
    /// 
    /// ### Not stable for inheritance
    /// 
    /// **The `Flow` interface is not stable for inheritance in 3rd party libraries**, as new methods
    /// might be added to this interface in the future, but is stable for use.
    /// 
    /// Use the `flow { ... }` builder function to create an implementation, or extend [AbstractFlow].
    /// These implementations ensure that the context preservation property is not violated, and prevent most
    /// of the developer mistakes related to concurrency, inconsistent flow dispatchers, and cancellation.
    public protocol Flow: KotlinRuntime.KotlinBase, ExportedKotlinPackages.kotlinx.coroutines.flow._Flow, KotlinCoroutineSupport.KotlinFlow {
        /// Accepts the given [collector] and [emits][FlowCollector.emit] values into it.
        /// 
        /// This method can be used along with SAM-conversion of [FlowCollector]:
        /// ```
        /// myFlow.collect { value -> println("Collected $value") }
        /// ```
        /// 
        /// ### Method inheritance
        /// 
        /// To ensure the context preservation property, it is not recommended implementing this method directly.
        /// Instead, [AbstractFlow] can be used as the base type to properly ensure flow's properties.
        /// 
        /// All default flow implementations ensure context preservation and exception transparency properties on a best-effort basis
        /// and throw [IllegalStateException] if a violation was detected.
        func collect(
            collector: any ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector
        ) async throws -> Swift.Void
    }
    /// [FlowCollector] is used as an intermediate or a terminal collector of the flow and represents
    /// an entity that accepts values emitted by the [Flow].
    /// 
    /// This interface should usually not be implemented directly, but rather used as a receiver in a [flow] builder when implementing a custom operator,
    /// or with SAM-conversion.
    /// Implementations of this interface are not thread-safe.
    /// 
    /// Example of usage:
    /// 
    /// ```
    /// val flow = getMyEvents()
    /// try {
    ///     flow.collect { value ->
    ///         println("Received $value")
    ///     }
    ///     println("My events are consumed successfully")
    /// } catch (e: Throwable) {
    ///     println("Exception from the flow: $e")
    /// }
    /// ```
    public protocol FlowCollector: KotlinRuntime.KotlinBase, ExportedKotlinPackages.kotlinx.coroutines.flow._FlowCollector {
        /// Collects the value emitted by the upstream.
        /// This method is not thread-safe and should not be invoked concurrently.
        func emit(
            value: (any KotlinRuntimeSupport._KotlinBridgeable)?
        ) async throws -> Swift.Void
    }
    /// A _hot_ [Flow] that shares emitted values among all its collectors in a broadcast fashion, so that all collectors
    /// get all emitted values. A shared flow is called _hot_ because its active instance exists independently of the
    /// presence of collectors. This is opposed to a regular [Flow], such as defined by the [`flow { ... }`][flow] function,
    /// which is _cold_ and is started separately for each collector.
    /// 
    /// **Shared flow never completes**. A call to [Flow.collect] on a shared flow never completes normally, and
    /// neither does a coroutine started by the [Flow.launchIn] function. An active collector of a shared flow is called a _subscriber_.
    /// 
    /// A subscriber of a shared flow can be cancelled. This usually happens when the scope in which the coroutine is running
    /// is cancelled. A subscriber to a shared flow is always [cancellable][Flow.cancellable], and checks for
    /// cancellation before each emission. Note that most terminal operators like [Flow.toList] would also not complete,
    /// when applied to a shared flow, but flow-truncating operators like [Flow.take] and [Flow.takeWhile] can be used on a
    /// shared flow to turn it into a completing one.
    /// 
    /// A [mutable shared flow][MutableSharedFlow] is created using the [MutableSharedFlow(...)] constructor function.
    /// Its state can be updated by [emitting][MutableSharedFlow.emit] values to it and performing other operations.
    /// See the [MutableSharedFlow] documentation for details.
    /// 
    /// [SharedFlow] is useful for broadcasting events that happen inside an application to subscribers that can come and go.
    /// For example, the following class encapsulates an event bus that distributes events to all subscribers
    /// in a _rendezvous_ manner, suspending until all subscribers receive emitted event:
    /// 
    /// ```
    /// class EventBus {
    ///     private val _events = MutableSharedFlow<Event>() // private mutable shared flow
    ///     val events = _events.asSharedFlow() // publicly exposed as read-only shared flow
    /// 
    ///     suspend fun produceEvent(event: Event) {
    ///         _events.emit(event) // suspends until all subscribers receive it
    ///     }
    /// }
    /// ```
    /// 
    /// As an alternative to the above usage with the `MutableSharedFlow(...)` constructor function,
    /// any _cold_ [Flow] can be converted to a shared flow using the [shareIn] operator.
    /// 
    /// There is a specialized implementation of shared flow for the case where the most recent state value needs
    /// to be shared. See [StateFlow] for details.
    /// 
    /// ### Replay cache and buffer
    /// 
    /// A shared flow keeps a specific number of the most recent values in its _replay cache_. Every new subscriber first
    /// gets the values from the replay cache and then gets new emitted values. The maximum size of the replay cache is
    /// specified when the shared flow is created by the `replay` parameter. A snapshot of the current replay cache
    /// is available via the [replayCache] property and it can be reset with the [MutableSharedFlow.resetReplayCache] function.
    /// 
    /// A replay cache also provides buffer for emissions to the shared flow, allowing slow subscribers to
    /// get values from the buffer without suspending emitters. The buffer space determines how much slow subscribers
    /// can lag from the fast ones. When creating a shared flow, additional buffer capacity beyond replay can be reserved
    /// using the `extraBufferCapacity` parameter.
    /// 
    /// A shared flow with a buffer can be configured to avoid suspension of emitters on buffer overflow using
    /// the `onBufferOverflow` parameter, which is equal to one of the entries of the [BufferOverflow] enum. When a strategy other
    /// than [SUSPENDED][BufferOverflow.SUSPEND] is configured, emissions to the shared flow never suspend.
    /// 
    /// **Buffer overflow condition can happen only when there is at least one subscriber that is not ready to accept
    /// the new value.**  In the absence of subscribers only the most recent `replay` values are stored and the buffer
    /// overflow behavior is never triggered and has no effect. In particular, in the absence of subscribers emitter never
    /// suspends despite [BufferOverflow.SUSPEND] option and [BufferOverflow.DROP_LATEST] option does not have effect either.
    /// Essentially, the behavior in the absence of subscribers is always similar to [BufferOverflow.DROP_OLDEST],
    /// but the buffer is just of `replay` size (without any `extraBufferCapacity`).
    /// 
    /// ### Unbuffered shared flow
    /// 
    /// A default implementation of a shared flow that is created with `MutableSharedFlow()` constructor function
    /// without parameters has no replay cache nor additional buffer.
    /// [emit][MutableSharedFlow.emit] call to such a shared flow suspends until all subscribers receive the emitted value
    /// and returns immediately if there are no subscribers.
    /// Thus, [tryEmit][MutableSharedFlow.tryEmit] call succeeds and returns `true` only if
    /// there are no subscribers (in which case the emitted value is immediately lost).
    /// 
    /// ### SharedFlow vs BroadcastChannel
    /// 
    /// Conceptually shared flow is similar to [BroadcastChannel][BroadcastChannel]
    /// and is designed to completely replace it.
    /// It has the following important differences:
    /// 
    /// - `SharedFlow` is simpler, because it does not have to implement all the [Channel] APIs, which allows
    /// for faster and simpler implementation.
    /// - `SharedFlow` supports configurable replay and buffer overflow strategy.
    /// - `SharedFlow` has a clear separation into a read-only `SharedFlow` interface and a [MutableSharedFlow].
    /// - `SharedFlow` cannot be closed like `BroadcastChannel` and can never represent a failure.
    /// All errors and completion signals should be explicitly _materialized_ if needed.
    /// 
    /// To migrate [BroadcastChannel] usage to [SharedFlow], start by replacing usages of the `BroadcastChannel(capacity)`
    /// constructor with `MutableSharedFlow(0, extraBufferCapacity=capacity)` (broadcast channel does not replay
    /// values to new subscribers). Replace [send][BroadcastChannel.send] and [trySend][BroadcastChannel.trySend] calls
    /// with [emit][MutableStateFlow.emit] and [tryEmit][MutableStateFlow.tryEmit], and convert subscribers' code to flow operators.
    /// 
    /// ### Concurrency
    /// 
    /// All methods of shared flow are **thread-safe** and can be safely invoked from concurrent coroutines without
    /// external synchronization.
    /// 
    /// ### Operator fusion
    /// 
    /// Application of [flowOn][Flow.flowOn], [buffer] with [RENDEZVOUS][Channel.RENDEZVOUS] capacity,
    /// or [cancellable] operators to a shared flow has no effect.
    /// 
    /// ### Implementation notes
    /// 
    /// Shared flow implementation uses a lock to ensure thread-safety, but suspending collector and emitter coroutines are
    /// resumed outside of this lock to avoid deadlocks when using unconfined coroutines. Adding new subscribers
    /// has `O(1)` amortized cost, but emitting has `O(N)` cost, where `N` is the number of subscribers.
    /// 
    /// ### Not stable for inheritance
    /// 
    /// **The `SharedFlow` interface is not stable for inheritance in 3rd party libraries**, as new methods
    /// might be added to this interface in the future, but is stable for use.
    /// Use the `MutableSharedFlow(replay, ...)` constructor function to create an implementation.
    public protocol SharedFlow: KotlinRuntime.KotlinBase, ExportedKotlinPackages.kotlinx.coroutines.flow.Flow, ExportedKotlinPackages.kotlinx.coroutines.flow._SharedFlow, KotlinCoroutineSupport.KotlinSharedFlow {
        /// A snapshot of the replay cache.
        var replayCache: [(any KotlinRuntimeSupport._KotlinBridgeable)?] {
            get
        }
        /// Accepts the given [collector] and [emits][FlowCollector.emit] values into it.
        /// To emit values from a shared flow into a specific collector, either `collector.emitAll(flow)` or `collect { ... }`
        /// SAM-conversion can be used.
        /// 
        /// **A shared flow never completes**. A call to [Flow.collect] or any other terminal operator
        /// on a shared flow never completes normally.
        /// 
        /// It is guaranteed that, by the time the first suspension happens, [collect] has already subscribed to the
        /// [SharedFlow] and is eligible for receiving emissions. In particular, the following code will always print `1`:
        /// ```
        /// val flow = MutableSharedFlow<Int>()
        /// launch(start = CoroutineStart.UNDISPATCHED) {
        ///     flow.collect { println(1) }
        /// }
        /// flow.emit(1)
        /// ```
        /// 
        /// - See: `Flow.collect` for implementation and inheritance details.
        func collect(
            collector: any ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector
        ) async throws -> Swift.Never
    }
    /// A [SharedFlow] that represents a read-only state with a single updatable data [value] that emits updates
    /// to the value to its collectors. A state flow is a _hot_ flow because its active instance exists independently
    /// of the presence of collectors. Its current value can be retrieved via the [value] property.
    /// 
    /// **State flow never completes**. A call to [Flow.collect] on a state flow never completes normally, and
    /// neither does a coroutine started by the [Flow.launchIn] function. An active collector of a state flow is called a _subscriber_.
    /// 
    /// A [mutable state flow][MutableStateFlow] is created using `MutableStateFlow(value)` constructor function with
    /// the initial value. The value of mutable state flow can be updated by setting its [value] property.
    /// Updates to the [value] are always [conflated][Flow.conflate]. So a slow collector skips fast updates,
    /// but always collects the most recently emitted value.
    /// 
    /// [StateFlow] is useful as a data-model class to represent any kind of state.
    /// Derived values can be defined using various operators on the flows, with [combine] operator being especially
    /// useful to combine values from multiple state flows using arbitrary functions.
    /// 
    /// For example, the following class encapsulates an integer state and increments its value on each call to `inc`:
    /// 
    /// ```
    /// class CounterModel {
    ///     private val _counter = MutableStateFlow(0) // private mutable state flow
    ///     val counter = _counter.asStateFlow() // publicly exposed as read-only state flow
    /// 
    ///     fun inc() {
    ///         _counter.update { count -> count + 1 } // atomic, safe for concurrent use
    ///     }
    /// }
    /// ```
    /// 
    /// Having two instances of the above `CounterModel` class one can define the sum of their counters like this:
    /// 
    /// ```
    /// val aModel = CounterModel()
    /// val bModel = CounterModel()
    /// val sumFlow: Flow<Int> = aModel.counter.combine(bModel.counter) { a, b -> a + b }
    /// ```
    /// 
    /// As an alternative to the above usage with the `MutableStateFlow(...)` constructor function,
    /// any _cold_ [Flow] can be converted to a state flow using the [stateIn] operator.
    /// 
    /// ### Strong equality-based conflation
    /// 
    /// Values in state flow are conflated using [Any.equals] comparison in a similar way to
    /// [distinctUntilChanged] operator. It is used to conflate incoming updates
    /// to [value][MutableStateFlow.value] in [MutableStateFlow] and to suppress emission of the values to collectors
    /// when new value is equal to the previously emitted one. State flow behavior with classes that violate
    /// the contract for [Any.equals] is unspecified.
    /// 
    /// ### State flow is a shared flow
    /// 
    /// State flow is a special-purpose, high-performance, and efficient implementation of [SharedFlow] for the narrow,
    /// but widely used case of sharing a state. See the [SharedFlow] documentation for the basic rules,
    /// constraints, and operators that are applicable to all shared flows.
    /// 
    /// State flow always has an initial value, replays one most recent value to new subscribers, does not buffer any
    /// more values, but keeps the last emitted one, and does not support [resetReplayCache][MutableSharedFlow.resetReplayCache].
    /// A state flow behaves identically to a shared flow when it is created
    /// with the following parameters and the [distinctUntilChanged] operator is applied to it:
    /// 
    /// ```
    /// // MutableStateFlow(initialValue) is a shared flow with the following parameters:
    /// val shared = MutableSharedFlow(
    ///     replay = 1,
    ///     onBufferOverflow = BufferOverflow.DROP_OLDEST
    /// )
    /// shared.tryEmit(initialValue) // emit the initial value
    /// val state = shared.distinctUntilChanged() // get StateFlow-like behavior
    /// ```
    /// 
    /// Use [SharedFlow] when you need a [StateFlow] with tweaks in its behavior such as extra buffering, replaying more
    /// values, or omitting the initial value.
    /// 
    /// ### StateFlow vs ConflatedBroadcastChannel
    /// 
    /// Conceptually, state flow is similar to [ConflatedBroadcastChannel]
    /// and is designed to completely replace it.
    /// It has the following important differences:
    /// 
    /// - `StateFlow` is simpler, because it does not have to implement all the [Channel] APIs, which allows
    /// for faster, garbage-free implementation, unlike `ConflatedBroadcastChannel` implementation that
    /// allocates objects on each emitted value.
    /// - `StateFlow` always has a value which can be safely read at any time via [value] property.
    /// Unlike `ConflatedBroadcastChannel`, there is no way to create a state flow without a value.
    /// - `StateFlow` has a clear separation into a read-only `StateFlow` interface and a [MutableStateFlow].
    /// - `StateFlow` conflation is based on equality like [distinctUntilChanged] operator,
    /// unlike conflation in `ConflatedBroadcastChannel` that is based on reference identity.
    /// - `StateFlow` cannot be closed like `ConflatedBroadcastChannel` and can never represent a failure.
    /// All errors and completion signals should be explicitly _materialized_ if needed.
    /// 
    /// `StateFlow` is designed to better cover typical use-cases of keeping track of state changes in time, taking
    /// more pragmatic design choices for the sake of convenience.
    /// 
    /// To migrate [ConflatedBroadcastChannel] usage to [StateFlow], start by replacing usages of the `ConflatedBroadcastChannel()`
    /// constructor with `MutableStateFlow(initialValue)`, using `null` as an initial value if you don't have one.
    /// Replace [send][ConflatedBroadcastChannel.send] and [trySend][ConflatedBroadcastChannel.trySend] calls
    /// with updates to the state flow's [MutableStateFlow.value], and convert subscribers' code to flow operators.
    /// You can use the [filterNotNull] operator to mimic behavior of a `ConflatedBroadcastChannel` without initial value.
    /// 
    /// ### Concurrency
    /// 
    /// All methods of state flow are **thread-safe** and can be safely invoked from concurrent coroutines without
    /// external synchronization.
    /// 
    /// ### Operator fusion
    /// 
    /// Application of [flowOn][Flow.flowOn], [conflate][Flow.conflate],
    /// [buffer] with [CONFLATED][Channel.CONFLATED] or [RENDEZVOUS][Channel.RENDEZVOUS] capacity,
    /// [distinctUntilChanged][Flow.distinctUntilChanged], or [cancellable] operators to a state flow has no effect.
    /// 
    /// ### Implementation notes
    /// 
    /// State flow implementation is optimized for memory consumption and allocation-freedom. It uses a lock to ensure
    /// thread-safety, but suspending collector coroutines are resumed outside of this lock to avoid dead-locks when
    /// using unconfined coroutines. Adding new subscribers has `O(1)` amortized cost, but updating a [value] has `O(N)`
    /// cost, where `N` is the number of active subscribers.
    /// 
    /// ### Not stable for inheritance
    /// 
    /// **`The StateFlow` interface is not stable for inheritance in 3rd party libraries**, as new methods
    /// might be added to this interface in the future, but is stable for use.
    /// Use the `MutableStateFlow(value)` constructor function to create an implementation.
    public protocol StateFlow: KotlinRuntime.KotlinBase, ExportedKotlinPackages.kotlinx.coroutines.flow.SharedFlow, ExportedKotlinPackages.kotlinx.coroutines.flow._StateFlow, KotlinCoroutineSupport.KotlinStateFlow {
        /// The current value of this state flow.
        var value: (any KotlinRuntimeSupport._KotlinBridgeable)? {
            get
        }
    }
    @objc(_ExportedKotlinPackages_kotlinx_coroutines_flow_Flow)
    public protocol _Flow {
    }
    @objc(_ExportedKotlinPackages_kotlinx_coroutines_flow_FlowCollector)
    public protocol _FlowCollector {
    }
    @objc(_ExportedKotlinPackages_kotlinx_coroutines_flow_SharedFlow)
    public protocol _SharedFlow: ExportedKotlinPackages.kotlinx.coroutines.flow._Flow {
    }
    @objc(_ExportedKotlinPackages_kotlinx_coroutines_flow_StateFlow)
    public protocol _StateFlow: ExportedKotlinPackages.kotlinx.coroutines.flow._SharedFlow {
    }
    public protocol __Flow: KotlinRuntimeSupport._KotlinBridgeable {
    }
    public protocol __FlowCollector: KotlinRuntimeSupport._KotlinBridgeable {
    }
    public protocol __SharedFlow: KotlinRuntimeSupport._KotlinBridgeable, ExportedKotlinPackages.kotlinx.coroutines.flow.__Flow {
    }
    public protocol __StateFlow: KotlinRuntimeSupport._KotlinBridgeable, ExportedKotlinPackages.kotlinx.coroutines.flow.__SharedFlow {
    }
    public static func flowCollector(
        function: @escaping ((any KotlinRuntimeSupport._KotlinBridgeable)?) async throws -> Swift.Void
    ) -> any ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: kotlinx_coroutines_flow_FlowCollector__TypesOfArguments__U28Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_U2920asyncU20throwsU202D_U20Swift_Void__(Unmanaged.passRetained((function as (Swift.Optional<any KotlinRuntimeSupport._KotlinBridgeable>) async throws -> Swift.Void) as AnyObject).toOpaque()), conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector
    }
}
@_cdecl("OrgJetbrainsKotlinxKotlinxCoroutinesCore_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_Error___")
package func OrgJetbrainsKotlinxKotlinxCoroutinesCore_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_Error___(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.UnsafeMutableRawPointer?) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (Swift.Optional<Swift.Error>) -> Swift.Void)({ switch _1 { case nil: .none; case let res?: KotlinRuntimeSupport.swiftError(fromKotlinThrowable: KotlinRuntime.KotlinBase.__createClassWrapper(externalRCRef: res)); } }())
    return { _result; return true }()
}

@_cdecl("OrgJetbrainsKotlinxKotlinxCoroutinesCore_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Void__")
package func OrgJetbrainsKotlinxKotlinxCoroutinesCore_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Void__(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.Bool) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (Swift.Void) -> Swift.Void)({ _1; return () }())
    return { _result; return true }()
}

@_cdecl("OrgJetbrainsKotlinxKotlinxCoroutinesCore_internal_functional_type_callee_async_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable___")
package func OrgJetbrainsKotlinxKotlinxCoroutinesCore_internal_functional_type_callee_async_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable___(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.UnsafeMutableRawPointer?, _ continuation: Swift.UnsafeMutableRawPointer, _ exception: Swift.UnsafeMutableRawPointer, _ cancellation: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let __continuation: (Swift.Void) -> Swift.Void = {
    let pointerToBlock = KotlinRuntime.KotlinBase(__externalRCRefUnsafe: continuation, options: .asBestFittingWrapper)
    return { _1 in return { OrgJetbrainsKotlinxKotlinxCoroutinesCore_internal_functional_type_caller_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Void__(pointerToBlock.__externalRCRef(), { _1; return true }()); return () }() }
}()
    let __exception: (Swift.Optional<Swift.Error>) -> Swift.Void = {
    let pointerToBlock = KotlinRuntime.KotlinBase(__externalRCRefUnsafe: exception, options: .asBestFittingWrapper)
    return { _1 in return { OrgJetbrainsKotlinxKotlinxCoroutinesCore_internal_functional_type_caller_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_Error___(pointerToBlock.__externalRCRef(), _1.map { it in KotlinRuntimeSupport.kotlinThrowableRCRef(for: it) } ?? nil); return () }() }
}()
    let __cancellation: KotlinCoroutineSupport.KotlinTask = KotlinCoroutineSupport.KotlinTask.__createClassWrapper(externalRCRef: cancellation)
    withKotlinTask(__continuation, __exception, __cancellation) {
        try await (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (Swift.Optional<any KotlinRuntimeSupport._KotlinBridgeable>) async throws -> Swift.Void)({ switch _1 { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }())
    }
    return true
}

@_cdecl("kotlinx_coroutines_flow_FlowCollector_emit__TypesOfArguments__Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift")
package func kotlinx_coroutines_flow_FlowCollector_emit__TypesOfArguments__Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ value: Swift.UnsafeMutableRawPointer?, _ continuation: Swift.UnsafeMutableRawPointer, _ exception: Swift.UnsafeMutableRawPointer, _ cancellation: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector
    let __continuation: (Swift.Void) -> Swift.Void = {
    let pointerToBlock = KotlinRuntime.KotlinBase(__externalRCRefUnsafe: continuation, options: .asBestFittingWrapper)
    return { _1 in return { OrgJetbrainsKotlinxKotlinxCoroutinesCore_internal_functional_type_caller_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Void__(pointerToBlock.__externalRCRef(), { _1; return true }()); return () }() }
}()
    let __exception: (Swift.Optional<Swift.Error>) -> Swift.Void = {
    let pointerToBlock = KotlinRuntime.KotlinBase(__externalRCRefUnsafe: exception, options: .asBestFittingWrapper)
    return { _1 in return { OrgJetbrainsKotlinxKotlinxCoroutinesCore_internal_functional_type_caller_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_Error___(pointerToBlock.__externalRCRef(), _1.map { it in KotlinRuntimeSupport.kotlinThrowableRCRef(for: it) } ?? nil); return () }() }
}()
    let __cancellation: KotlinCoroutineSupport.KotlinTask = KotlinCoroutineSupport.KotlinTask.__createClassWrapper(externalRCRef: cancellation)
    withKotlinTask(__continuation, __exception, __cancellation) {
        try await _self.emit(value: { switch value { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }())
    }
    return true
}

@_cdecl("kotlinx_coroutines_flow_Flow_collect__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_coroutines_flow_FlowCollector____reverse_swift")
package func kotlinx_coroutines_flow_Flow_collect__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_coroutines_flow_FlowCollector____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ collector: Swift.UnsafeMutableRawPointer, _ continuation: Swift.UnsafeMutableRawPointer, _ exception: Swift.UnsafeMutableRawPointer, _ cancellation: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.Flow.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.Flow
    let __continuation: (Swift.Void) -> Swift.Void = {
    let pointerToBlock = KotlinRuntime.KotlinBase(__externalRCRefUnsafe: continuation, options: .asBestFittingWrapper)
    return { _1 in return { OrgJetbrainsKotlinxKotlinxCoroutinesCore_internal_functional_type_caller_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Void__(pointerToBlock.__externalRCRef(), { _1; return true }()); return () }() }
}()
    let __exception: (Swift.Optional<Swift.Error>) -> Swift.Void = {
    let pointerToBlock = KotlinRuntime.KotlinBase(__externalRCRefUnsafe: exception, options: .asBestFittingWrapper)
    return { _1 in return { OrgJetbrainsKotlinxKotlinxCoroutinesCore_internal_functional_type_caller_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_Error___(pointerToBlock.__externalRCRef(), _1.map { it in KotlinRuntimeSupport.kotlinThrowableRCRef(for: it) } ?? nil); return () }() }
}()
    let __cancellation: KotlinCoroutineSupport.KotlinTask = KotlinCoroutineSupport.KotlinTask.__createClassWrapper(externalRCRef: cancellation)
    withKotlinTask(__continuation, __exception, __cancellation) {
        try await _self.collect(collector: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: collector, conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector)
    }
    return true
}

@_cdecl("kotlinx_coroutines_flow_SharedFlow_collect__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_coroutines_flow_FlowCollector____reverse_swift")
package func kotlinx_coroutines_flow_SharedFlow_collect__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_coroutines_flow_FlowCollector____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ collector: Swift.UnsafeMutableRawPointer, _ continuation: Swift.UnsafeMutableRawPointer, _ exception: Swift.UnsafeMutableRawPointer, _ cancellation: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.SharedFlow.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.SharedFlow
    let __continuation: (Swift.Never) -> Swift.Void = {
    let _ = KotlinRuntime.KotlinBase(__externalRCRefUnsafe: continuation, options: .asBestFittingWrapper)
    return { _ in fatalError() }
}()
    let __exception: (Swift.Optional<Swift.Error>) -> Swift.Void = {
    let pointerToBlock = KotlinRuntime.KotlinBase(__externalRCRefUnsafe: exception, options: .asBestFittingWrapper)
    return { _1 in return { OrgJetbrainsKotlinxKotlinxCoroutinesCore_internal_functional_type_caller_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_Error___(pointerToBlock.__externalRCRef(), _1.map { it in KotlinRuntimeSupport.kotlinThrowableRCRef(for: it) } ?? nil); return () }() }
}()
    let __cancellation: KotlinCoroutineSupport.KotlinTask = KotlinCoroutineSupport.KotlinTask.__createClassWrapper(externalRCRef: cancellation)
    withKotlinTask(__continuation, __exception, __cancellation) {
        try await _self.collect(collector: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: collector, conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.FlowCollector)
    }
    return true
}

@_cdecl("kotlinx_coroutines_flow_SharedFlow_replayCache_get__reverse_swift")
package func kotlinx_coroutines_flow_SharedFlow_replayCache_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Any {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.SharedFlow.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.SharedFlow
    let _result: Swift.Array<Swift.Optional<any KotlinRuntimeSupport._KotlinBridgeable>> = _self.replayCache
    return _result.map { it in it as! NSObject? ?? NSNull() }
}

@_cdecl("kotlinx_coroutines_flow_StateFlow_value_get__reverse_swift")
package func kotlinx_coroutines_flow_StateFlow_value_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow
    let _result: Swift.Optional<any KotlinRuntimeSupport._KotlinBridgeable> = _self.value
    return _result.map { it in it.__externalRCRef() } ?? nil
}


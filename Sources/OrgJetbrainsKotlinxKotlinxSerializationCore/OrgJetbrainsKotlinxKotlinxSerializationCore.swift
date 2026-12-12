@_exported import ExportedKotlinPackages
@_exported import KotlinCoroutineSupport
import KotlinRuntime
import KotlinRuntimeSupport
import KotlinStdlib
@_implementationOnly import SharedBridge_OrgJetbrainsKotlinxKotlinxSerializationCore

/// Results of [decodeElementIndex] used for decoding control flow.
public final class _ExportedKotlinPackages_kotlinx_serialization_encoding_CompositeDecoder_Companion: KotlinRuntime.KotlinBase {
    /// Value returned by [decodeElementIndex] when the underlying input has no more data in the current structure.
    /// When this value is returned, no methods of the decoder should be called but [endStructure].
    public var DECODE_DONE: Swift.Int32 {
        get {
            return kotlinx_serialization_encoding_CompositeDecoder_Companion_DECODE_DONE_get(self.__externalRCRef())
        }
    }
    /// Value returned by [decodeElementIndex] when the format encountered an unknown element
    /// (expected neither by the structure of serial descriptor, nor by the format itself).
    public var UNKNOWN_NAME: Swift.Int32 {
        get {
            return kotlinx_serialization_encoding_CompositeDecoder_Companion_UNKNOWN_NAME_get(self.__externalRCRef())
        }
    }
    public static var shared: OrgJetbrainsKotlinxKotlinxSerializationCore._ExportedKotlinPackages_kotlinx_serialization_encoding_CompositeDecoder_Companion {
        get {
            return OrgJetbrainsKotlinxKotlinxSerializationCore._ExportedKotlinPackages_kotlinx_serialization_encoding_CompositeDecoder_Companion.__createClassWrapper(externalRCRef: kotlinx_serialization_encoding_CompositeDecoder_Companion_get())
        }
    }
    private override init() {
        fatalError()
    }
    package override init(
        __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
        options: KotlinRuntime.KotlinBaseConstructionOptions
    ) {
        super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
    }
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder where Self : ExportedKotlinPackages.kotlinx.serialization.encoding.__CompositeDecoder {
    /// Context of the current decoding process, including contextual and polymorphic serialization and,
    /// potentially, a format-specific configuration.
    public var serializersModule: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule {
        get {
            return ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule.__createClassWrapper(externalRCRef: kotlinx_serialization_encoding_CompositeDecoder_serializersModule_get(self.__externalRCRef()))
        }
    }
    /// Decodes a boolean value from the underlying input.
    /// The resulting value is associated with the [descriptor] element at the given [index].
    /// The element at the given index should have [PrimitiveKind.BOOLEAN] kind.
    public func decodeBooleanElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> Swift.Bool {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeBooleanElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), index)
    }
    /// Decodes a single byte value from the underlying input.
    /// The resulting value is associated with the [descriptor] element at the given [index].
    /// The element at the given index should have [PrimitiveKind.BYTE] kind.
    public func decodeByteElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> Swift.Int8 {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeByteElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), index)
    }
    /// Decodes a 16-bit unicode character value from the underlying input.
    /// The resulting value is associated with the [descriptor] element at the given [index].
    /// The element at the given index should have [PrimitiveKind.CHAR] kind.
    public func decodeCharElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> Swift.Unicode.UTF16.CodeUnit {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeCharElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), index)
    }
    /// Method to decode collection size that may be called before the collection decoding.
    /// Collection type includes [Collection], [Map] and [Array] (including primitive arrays).
    /// Method can return `-1` if the size is not known in advance, though for [sequential decoding][decodeSequentially]
    /// knowing precise size is a mandatory requirement.
    public func decodeCollectionSize(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    ) -> Swift.Int32 {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeCollectionSize__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor__(self.__externalRCRef(), descriptor.__externalRCRef())
    }
    /// Decodes a 64-bit IEEE 754 floating point value from the underlying input.
    /// The resulting value is associated with the [descriptor] element at the given [index].
    /// The element at the given index should have [PrimitiveKind.DOUBLE] kind.
    public func decodeDoubleElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> Swift.Double {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeDoubleElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), index)
    }
    /// Decodes the index of the next element to be decoded.
    /// Index represents a position of the current element in the serial descriptor element that can be found
    /// with [SerialDescriptor.getElementIndex].
    /// 
    /// If this method returns non-negative index, the caller should call one of the `decode*Element` methods
    /// with a resulting index.
    /// Apart from positive values, this method can return [DECODE_DONE] to indicate that no more elements
    /// are left or [UNKNOWN_NAME] to indicate that symbol with an unknown name was encountered.
    /// 
    /// Example of usage:
    /// ```
    /// class MyPair(i: Int, d: Double)
    /// 
    /// object MyPairSerializer : KSerializer<MyPair> {
    ///     // ... other methods omitted
    /// 
    ///    fun deserialize(decoder: Decoder): MyPair {
    ///        val composite = decoder.beginStructure(descriptor)
    ///        var i: Int? = null
    ///        var d: Double? = null
    ///        while (true) {
    ///            when (val index = composite.decodeElementIndex(descriptor)) {
    ///                0 -> i = composite.decodeIntElement(descriptor, 0)
    ///                1 -> d = composite.decodeDoubleElement(descriptor, 1)
    ///                DECODE_DONE -> break // Input is over
    ///                else -> error("Unexpected index: $index)
    ///            }
    ///        }
    ///        composite.endStructure(descriptor)
    ///        require(i != null && d != null)
    ///        return MyPair(i, d)
    ///    }
    /// }
    /// ```
    /// This example is a rough equivalent of what serialization plugin generates for serializable pair class.
    /// 
    /// The need in such a loop comes from unstructured nature of most serialization formats.
    /// For example, JSON for the following input `{"d": 2.0, "i": 1}`, will first read `d` key with index `1`
    /// and only after `i` with the index `0`.
    /// 
    /// A potential implementation of this method for JSON format can be the following:
    /// ```
    /// fun decodeElementIndex(descriptor: SerialDescriptor): Int {
    ///     // Ignore arrays
    ///     val nextKey: String? = myStringJsonParser.nextKey()
    ///     if (nextKey == null) return DECODE_DONE
    ///     return descriptor.getElementIndex(nextKey) // getElementIndex can return UNKNOWN_NAME
    /// }
    /// ```
    /// 
    /// If [decodeSequentially] returns `true`, the caller might skip calling this method.
    public func decodeElementIndex(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    ) -> Swift.Int32 {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeElementIndex__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor__(self.__externalRCRef(), descriptor.__externalRCRef())
    }
    /// Decodes a 32-bit IEEE 754 floating point value from the underlying input.
    /// The resulting value is associated with the [descriptor] element at the given [index].
    /// The element at the given index should have [PrimitiveKind.FLOAT] kind.
    public func decodeFloatElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> Swift.Float {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeFloatElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), index)
    }
    /// Returns [Decoder] for decoding an underlying type of a value class in an inline manner.
    /// Serializable value class is described by the [child descriptor][SerialDescriptor.getElementDescriptor]
    /// of given [descriptor] at [index].
    /// 
    /// Namely, for the `@Serializable @JvmInline value class MyInt(val my: Int)`,
    /// and `@Serializable class MyData(val myInt: MyInt)` the following sequence is used:
    /// ```
    /// thisDecoder.decodeInlineElement(MyData.serializer().descriptor, 0).decodeInt()
    /// ```
    /// 
    /// This method provides an opportunity for the optimization to avoid boxing of a carried value
    /// and its invocation should be equivalent to the following:
    /// ```
    /// thisDecoder.decodeSerializableElement(MyData.serializer.descriptor, 0, MyInt.serializer())
    /// ```
    /// 
    /// Current decoder may return any other instance of [Decoder] class, depending on the provided descriptor.
    /// For example, when this function is called on `Json` decoder with descriptor that has
    /// `UInt.serializer().descriptor` at the given [index], the returned decoder is able
    /// to decode unsigned integers.
    /// 
    /// Note that this function returns [Decoder] instead of the [CompositeDecoder]
    /// because value classes always have the single property.
    /// Calling [Decoder.beginStructure] on returned instance leads to an unspecified behavior and, in general, is prohibited.
    /// 
    /// - See: `Decoder.decodeInline`
    /// - See: `SerialDescriptor.getElementDescriptor`
    public func decodeInlineElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: kotlinx_serialization_encoding_CompositeDecoder_decodeInlineElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), index), conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    }
    /// Decodes a 32-bit integer value from the underlying input.
    /// The resulting value is associated with the [descriptor] element at the given [index].
    /// The element at the given index should have [PrimitiveKind.INT] kind.
    public func decodeIntElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> Swift.Int32 {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeIntElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), index)
    }
    /// Decodes a 64-bit integer value from the underlying input.
    /// The resulting value is associated with the [descriptor] element at the given [index].
    /// The element at the given index should have [PrimitiveKind.LONG] kind.
    public func decodeLongElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> Swift.Int64 {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeLongElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), index)
    }
    /// Decodes nullable value of the type [T] with the given [deserializer].
    /// 
    /// If value at given [index] was already decoded with previous [decodeSerializableElement] call with the same index,
    /// [previousValue] would contain a previously decoded value.
    /// This parameter can be used to aggregate multiple values of the given property to the only one.
    /// Implementation can safely ignore it and return a new value, efficiently using 'the last one wins' strategy,
    /// or apply format-specific aggregating strategies, e.g. appending scattered Protobuf lists to a single one.
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func decodeNullableSerializableElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        deserializer: any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy,
        previousValue: (any KotlinRuntimeSupport._KotlinBridgeable)?
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        return { switch kotlinx_serialization_encoding_CompositeDecoder_decodeNullableSerializableElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable___(self.__externalRCRef(), descriptor.__externalRCRef(), index, deserializer.__externalRCRef(), previousValue.map { it in it.__externalRCRef() } ?? nil) { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }()
    }
    /// Checks whether the current decoder supports strictly ordered decoding of the data
    /// without calling to [decodeElementIndex].
    /// If the method returns `true`, the caller might skip [decodeElementIndex] calls
    /// and start invoking `decode*Element` directly, incrementing the index of the element one by one.
    /// This method can be called by serializers (either generated or user-defined) as a performance optimization,
    /// but there is no guarantee that the method will be ever called. Practically, it means that implementations
    /// that may benefit from sequential decoding should also support a regular [decodeElementIndex]-based decoding as well.
    /// 
    /// Example of usage:
    /// ```
    /// class MyPair(i: Int, d: Double)
    /// 
    /// object MyPairSerializer : KSerializer<MyPair> {
    ///     // ... other methods omitted
    /// 
    ///    fun deserialize(decoder: Decoder): MyPair {
    ///        val composite = decoder.beginStructure(descriptor)
    ///        if (composite.decodeSequentially()) {
    ///            val i = composite.decodeIntElement(descriptor, index = 0) // Mind the sequential indexing
    ///            val d = composite.decodeIntElement(descriptor, index = 1)
    ///            composite.endStructure(descriptor)
    ///            return MyPair(i, d)
    ///        } else {
    ///            // Fallback to `decodeElementIndex` loop, refer to its documentation for details
    ///        }
    ///    }
    /// }
    /// ```
    /// This example is a rough equivalent of what serialization plugin generates for serializable pair class.
    /// 
    /// Sequential decoding is a performance optimization for formats with strictly ordered schema,
    /// usually binary ones. Regular formats such as JSON or ProtoBuf cannot use this optimization,
    /// because e.g. in the latter example, the same data can be represented both as
    /// `{"i": 1, "d": 1.0}` and `{"d": 1.0, "i": 1}` (thus, unordered).
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func decodeSequentially() -> Swift.Bool {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeSequentially(self.__externalRCRef())
    }
    /// Decodes value of the type [T] with the given [deserializer].
    /// 
    /// Implementations of [CompositeDecoder] may use their format-specific deserializers
    /// for particular data types, e.g. handle [ByteArray] specifically if format is binary.
    /// 
    /// If value at given [index] was already decoded with previous [decodeSerializableElement] call with the same index,
    /// [previousValue] would contain a previously decoded value.
    /// This parameter can be used to aggregate multiple values of the given property to the only one.
    /// Implementation can safely ignore it and return a new value, effectively using 'the last one wins' strategy,
    /// or apply format-specific aggregating strategies, e.g. appending scattered Protobuf lists to a single one.
    public func decodeSerializableElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        deserializer: any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy,
        previousValue: (any KotlinRuntimeSupport._KotlinBridgeable)?
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        return { switch kotlinx_serialization_encoding_CompositeDecoder_decodeSerializableElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable___(self.__externalRCRef(), descriptor.__externalRCRef(), index, deserializer.__externalRCRef(), previousValue.map { it in it.__externalRCRef() } ?? nil) { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }()
    }
    /// Decodes a 16-bit short value from the underlying input.
    /// The resulting value is associated with the [descriptor] element at the given [index].
    /// The element at the given index should have [PrimitiveKind.SHORT] kind.
    public func decodeShortElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> Swift.Int16 {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeShortElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), index)
    }
    /// Decodes a string value from the underlying input.
    /// The resulting value is associated with the [descriptor] element at the given [index].
    /// The element at the given index should have [PrimitiveKind.STRING] kind.
    public func decodeStringElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> Swift.String {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeStringElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), index)
    }
    /// Denotes the end of the structure associated with current decoder.
    /// For example, composite decoder of JSON format will expect (and parse)
    /// a closing bracket in the underlying input.
    public func endStructure(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_CompositeDecoder_endStructure__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor__(self.__externalRCRef(), descriptor.__externalRCRef()); return () }()
    }
}
extension ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder {
    public typealias Companion = OrgJetbrainsKotlinxKotlinxSerializationCore._ExportedKotlinPackages_kotlinx_serialization_encoding_CompositeDecoder_Companion
    /// Method to decode collection size that may be called before the collection decoding.
    /// Collection type includes [Collection], [Map] and [Array] (including primitive arrays).
    /// Method can return `-1` if the size is not known in advance, though for [sequential decoding][decodeSequentially]
    /// knowing precise size is a mandatory requirement.
    public func decodeCollectionSize(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    ) -> Swift.Int32 {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeCollectionSize__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor___direct(self.__externalRCRef(), descriptor.__externalRCRef())
    }
    /// Decodes nullable value of the type [T] with the given [deserializer].
    /// 
    /// If value at given [index] was already decoded with previous [decodeSerializableElement] call with the same index,
    /// [previousValue] would contain a previously decoded value.
    /// This parameter can be used to aggregate multiple values of the given property to the only one.
    /// Implementation can safely ignore it and return a new value, efficiently using 'the last one wins' strategy,
    /// or apply format-specific aggregating strategies, e.g. appending scattered Protobuf lists to a single one.
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func decodeNullableSerializableElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        deserializer: any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy,
        previousValue: (any KotlinRuntimeSupport._KotlinBridgeable)?
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        fatalError("'decodeNullableSerializableElement' is an @_spi requirement that must be implemented by Swift conformers")
    }
    /// Checks whether the current decoder supports strictly ordered decoding of the data
    /// without calling to [decodeElementIndex].
    /// If the method returns `true`, the caller might skip [decodeElementIndex] calls
    /// and start invoking `decode*Element` directly, incrementing the index of the element one by one.
    /// This method can be called by serializers (either generated or user-defined) as a performance optimization,
    /// but there is no guarantee that the method will be ever called. Practically, it means that implementations
    /// that may benefit from sequential decoding should also support a regular [decodeElementIndex]-based decoding as well.
    /// 
    /// Example of usage:
    /// ```
    /// class MyPair(i: Int, d: Double)
    /// 
    /// object MyPairSerializer : KSerializer<MyPair> {
    ///     // ... other methods omitted
    /// 
    ///    fun deserialize(decoder: Decoder): MyPair {
    ///        val composite = decoder.beginStructure(descriptor)
    ///        if (composite.decodeSequentially()) {
    ///            val i = composite.decodeIntElement(descriptor, index = 0) // Mind the sequential indexing
    ///            val d = composite.decodeIntElement(descriptor, index = 1)
    ///            composite.endStructure(descriptor)
    ///            return MyPair(i, d)
    ///        } else {
    ///            // Fallback to `decodeElementIndex` loop, refer to its documentation for details
    ///        }
    ///    }
    /// }
    /// ```
    /// This example is a rough equivalent of what serialization plugin generates for serializable pair class.
    /// 
    /// Sequential decoding is a performance optimization for formats with strictly ordered schema,
    /// usually binary ones. Regular formats such as JSON or ProtoBuf cannot use this optimization,
    /// because e.g. in the latter example, the same data can be represented both as
    /// `{"i": 1, "d": 1.0}` and `{"d": 1.0, "i": 1}` (thus, unordered).
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func decodeSequentially() -> Swift.Bool {
        return kotlinx_serialization_encoding_CompositeDecoder_decodeSequentially_direct(self.__externalRCRef())
    }
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder where Self : ExportedKotlinPackages.kotlinx.serialization.encoding.__CompositeEncoder {
    /// Context of the current serialization process, including contextual and polymorphic serialization and,
    /// potentially, a format-specific configuration.
    public var serializersModule: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule {
        get {
            return ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule.__createClassWrapper(externalRCRef: kotlinx_serialization_encoding_CompositeEncoder_serializersModule_get(self.__externalRCRef()))
        }
    }
    /// Encodes a boolean [value] associated with an element at the given [index] in [serial descriptor][descriptor].
    /// The element at the given [index] should have [PrimitiveKind.BOOLEAN] kind.
    public func encodeBooleanElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        value: Swift.Bool
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_CompositeEncoder_encodeBooleanElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Bool__(self.__externalRCRef(), descriptor.__externalRCRef(), index, value); return () }()
    }
    /// Encodes a single byte [value] associated with an element at the given [index] in [serial descriptor][descriptor].
    /// The element at the given [index] should have [PrimitiveKind.BYTE] kind.
    public func encodeByteElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        value: Swift.Int8
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_CompositeEncoder_encodeByteElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Int8__(self.__externalRCRef(), descriptor.__externalRCRef(), index, value); return () }()
    }
    /// Encodes a 16-bit unicode character [value] associated with an element at the given [index] in [serial descriptor][descriptor].
    /// The element at the given [index] should have [PrimitiveKind.CHAR] kind.
    public func encodeCharElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        value: Swift.Unicode.UTF16.CodeUnit
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_CompositeEncoder_encodeCharElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Unicode_UTF16_CodeUnit__(self.__externalRCRef(), descriptor.__externalRCRef(), index, value); return () }()
    }
    /// Encodes a 64-bit IEEE 754 floating point [value] associated with an element
    /// at the given [index] in [serial descriptor][descriptor].
    /// The element at the given [index] should have [PrimitiveKind.DOUBLE] kind.
    public func encodeDoubleElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        value: Swift.Double
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_CompositeEncoder_encodeDoubleElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Double__(self.__externalRCRef(), descriptor.__externalRCRef(), index, value); return () }()
    }
    /// Encodes a 32-bit IEEE 754 floating point [value] associated with an element
    /// at the given [index] in [serial descriptor][descriptor].
    /// The element at the given [index] should have [PrimitiveKind.FLOAT] kind.
    public func encodeFloatElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        value: Swift.Float
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_CompositeEncoder_encodeFloatElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Float__(self.__externalRCRef(), descriptor.__externalRCRef(), index, value); return () }()
    }
    /// Returns [Encoder] for decoding an underlying type of a value class in an inline manner.
    /// Serializable value class is described by the [child descriptor][SerialDescriptor.getElementDescriptor]
    /// of given [descriptor] at [index].
    /// 
    /// Namely, for the `@Serializable @JvmInline value class MyInt(val my: Int)`,
    /// and `@Serializable class MyData(val myInt: MyInt)` the following sequence is used:
    /// ```
    /// thisEncoder.encodeInlineElement(MyData.serializer.descriptor, 0).encodeInt(my)
    /// ```
    /// 
    /// This method provides an opportunity for the optimization to avoid boxing of a carried value
    /// and its invocation should be equivalent to the following:
    /// ```
    /// thisEncoder.encodeSerializableElement(MyData.serializer.descriptor, 0, MyInt.serializer(), myInt)
    /// ```
    /// 
    /// Current encoder may return any other instance of [Encoder] class, depending on provided descriptor.
    /// For example, when this function is called on Json encoder with descriptor that has
    /// `UInt.serializer().descriptor` at the given [index], the returned encoder is able
    /// to encode unsigned integers.
    /// 
    /// Note that this function returns [Encoder] instead of the [CompositeEncoder]
    /// because value classes always have the single property.
    /// Calling [Encoder.beginStructure] on returned instance leads to an unspecified behavior and, in general, is prohibited.
    /// 
    /// - See: `Encoder.encodeInline`
    /// - See: `SerialDescriptor.getElementDescriptor`
    public func encodeInlineElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: kotlinx_serialization_encoding_CompositeEncoder_encodeInlineElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), index), conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    }
    /// Encodes a 32-bit integer [value] associated with an element at the given [index] in [serial descriptor][descriptor].
    /// The element at the given [index] should have [PrimitiveKind.INT] kind.
    public func encodeIntElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        value: Swift.Int32
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_CompositeEncoder_encodeIntElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), index, value); return () }()
    }
    /// Encodes a 64-bit integer [value] associated with an element at the given [index] in [serial descriptor][descriptor].
    /// The element at the given [index] should have [PrimitiveKind.LONG] kind.
    public func encodeLongElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        value: Swift.Int64
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_CompositeEncoder_encodeLongElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Int64__(self.__externalRCRef(), descriptor.__externalRCRef(), index, value); return () }()
    }
    /// Delegates nullable [value] encoding of the type [T] to the given [serializer].
    /// [value] is associated with an element at the given [index] in [serial descriptor][descriptor].
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func encodeNullableSerializableElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        serializer: any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy,
        value: (any KotlinRuntimeSupport._KotlinBridgeable)?
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_CompositeEncoder_encodeNullableSerializableElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable___(self.__externalRCRef(), descriptor.__externalRCRef(), index, serializer.__externalRCRef(), value.map { it in it.__externalRCRef() } ?? nil); return () }()
    }
    /// Delegates [value] encoding of the type [T] to the given [serializer].
    /// [value] is associated with an element at the given [index] in [serial descriptor][descriptor].
    public func encodeSerializableElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        serializer: any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy,
        value: (any KotlinRuntimeSupport._KotlinBridgeable)?
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_CompositeEncoder_encodeSerializableElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable___(self.__externalRCRef(), descriptor.__externalRCRef(), index, serializer.__externalRCRef(), value.map { it in it.__externalRCRef() } ?? nil); return () }()
    }
    /// Encodes a 16-bit short [value] associated with an element at the given [index] in [serial descriptor][descriptor].
    /// The element at the given [index] should have [PrimitiveKind.SHORT] kind.
    public func encodeShortElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        value: Swift.Int16
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_CompositeEncoder_encodeShortElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Int16__(self.__externalRCRef(), descriptor.__externalRCRef(), index, value); return () }()
    }
    /// Encodes a string [value] associated with an element at the given [index] in [serial descriptor][descriptor].
    /// The element at the given [index] should have [PrimitiveKind.STRING] kind.
    public func encodeStringElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        value: Swift.String
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_CompositeEncoder_encodeStringElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_String__(self.__externalRCRef(), descriptor.__externalRCRef(), index, value); return () }()
    }
    /// Denotes the end of the structure associated with current encoder.
    /// For example, composite encoder of JSON format will write
    /// a closing bracket in the underlying input and reduce the number of nesting for pretty printing.
    public func endStructure(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_CompositeEncoder_endStructure__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor__(self.__externalRCRef(), descriptor.__externalRCRef()); return () }()
    }
    /// Whether the format should encode values that are equal to the default values.
    /// This method is used by plugin-generated serializers for properties with default values:
    /// ```
    /// @Serializable
    /// class WithDefault(val int: Int = 42)
    /// // serialize method
    /// if (value.int != 42 || output.shouldEncodeElementDefault(serialDesc, 0)) {
    ///    encoder.encodeIntElement(serialDesc, 0, value.int);
    /// }
    /// ```
    /// 
    /// This method is never invoked for properties annotated with [EncodeDefault].
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func shouldEncodeElementDefault(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> Swift.Bool {
        return kotlinx_serialization_encoding_CompositeEncoder_shouldEncodeElementDefault__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), index)
    }
}
extension ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder {
    /// Delegates nullable [value] encoding of the type [T] to the given [serializer].
    /// [value] is associated with an element at the given [index] in [serial descriptor][descriptor].
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func encodeNullableSerializableElement(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32,
        serializer: any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy,
        value: (any KotlinRuntimeSupport._KotlinBridgeable)?
    ) -> Swift.Void {
        fatalError("'encodeNullableSerializableElement' is an @_spi requirement that must be implemented by Swift conformers")
    }
    /// Whether the format should encode values that are equal to the default values.
    /// This method is used by plugin-generated serializers for properties with default values:
    /// ```
    /// @Serializable
    /// class WithDefault(val int: Int = 42)
    /// // serialize method
    /// if (value.int != 42 || output.shouldEncodeElementDefault(serialDesc, 0)) {
    ///    encoder.encodeIntElement(serialDesc, 0, value.int);
    /// }
    /// ```
    /// 
    /// This method is never invoked for properties annotated with [EncodeDefault].
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func shouldEncodeElementDefault(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> Swift.Bool {
        return kotlinx_serialization_encoding_CompositeEncoder_shouldEncodeElementDefault__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32___direct(self.__externalRCRef(), descriptor.__externalRCRef(), index)
    }
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder where Self : ExportedKotlinPackages.kotlinx.serialization.encoding.__Decoder {
    /// Context of the current serialization process, including contextual and polymorphic serialization and,
    /// potentially, a format-specific configuration.
    public var serializersModule: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule {
        get {
            return ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule.__createClassWrapper(externalRCRef: kotlinx_serialization_encoding_Decoder_serializersModule_get(self.__externalRCRef()))
        }
    }
    /// Decodes the beginning of the nested structure in a serialized form
    /// and returns [CompositeDecoder] responsible for decoding this very structure.
    /// 
    /// Typically, classes, collections and maps are represented as a nested structure in a serialized form.
    /// E.g. the following JSON
    /// ```
    /// {
    ///     "a": 2,
    ///     "b": { "nested": "c" }
    ///     "c": [1, 2, 3],
    ///     "d": null
    /// }
    /// ```
    /// has three nested structures: the very beginning of the data, "b" value and "c" value.
    public func beginStructure(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: kotlinx_serialization_encoding_Decoder_beginStructure__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor__(self.__externalRCRef(), descriptor.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    }
    /// Decodes a boolean value.
    /// Corresponding kind is [PrimitiveKind.BOOLEAN].
    public func decodeBoolean() -> Swift.Bool {
        return kotlinx_serialization_encoding_Decoder_decodeBoolean(self.__externalRCRef())
    }
    /// Decodes a single byte value.
    /// Corresponding kind is [PrimitiveKind.BYTE].
    public func decodeByte() -> Swift.Int8 {
        return kotlinx_serialization_encoding_Decoder_decodeByte(self.__externalRCRef())
    }
    /// Decodes a 16-bit unicode character value.
    /// Corresponding kind is [PrimitiveKind.CHAR].
    public func decodeChar() -> Swift.Unicode.UTF16.CodeUnit {
        return kotlinx_serialization_encoding_Decoder_decodeChar(self.__externalRCRef())
    }
    /// Decodes a 64-bit IEEE 754 floating point value.
    /// Corresponding kind is [PrimitiveKind.DOUBLE].
    public func decodeDouble() -> Swift.Double {
        return kotlinx_serialization_encoding_Decoder_decodeDouble(self.__externalRCRef())
    }
    /// Decodes a enum value and returns its index in [enumDescriptor] elements collection.
    /// Corresponding kind is [SerialKind.ENUM].
    /// 
    /// E.g. for the enum `enum class Letters { A, B, C, D }` and
    /// underlying input "C", [decodeEnum] method should return `2` as a result.
    /// 
    /// This method does not imply any restrictions on the input format,
    /// the format is free to store the enum by its name, index, ordinal or any other enum representation.
    public func decodeEnum(
        enumDescriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    ) -> Swift.Int32 {
        return kotlinx_serialization_encoding_Decoder_decodeEnum__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor__(self.__externalRCRef(), enumDescriptor.__externalRCRef())
    }
    /// Decodes a 32-bit IEEE 754 floating point value.
    /// Corresponding kind is [PrimitiveKind.FLOAT].
    public func decodeFloat() -> Swift.Float {
        return kotlinx_serialization_encoding_Decoder_decodeFloat(self.__externalRCRef())
    }
    /// Returns [Decoder] for decoding an underlying type of a value class in an inline manner.
    /// [descriptor] describes a target value class.
    /// 
    /// Namely, for the `@Serializable @JvmInline value class MyInt(val my: Int)`, the following sequence is used:
    /// ```
    /// thisDecoder.decodeInline(MyInt.serializer().descriptor).decodeInt()
    /// ```
    /// 
    /// Current decoder may return any other instance of [Decoder] class, depending on the provided [descriptor].
    /// For example, when this function is called on `Json` decoder with
    /// `UInt.serializer().descriptor`, the returned decoder is able to decode unsigned integers.
    /// 
    /// Note that this function returns [Decoder] instead of the [CompositeDecoder]
    /// because value classes always have the single property.
    /// 
    /// Calling [Decoder.beginStructure] on returned instance leads to an unspecified behavior and, in general, is prohibited.
    public func decodeInline(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: kotlinx_serialization_encoding_Decoder_decodeInline__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor__(self.__externalRCRef(), descriptor.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    }
    /// Decodes a 32-bit integer value.
    /// Corresponding kind is [PrimitiveKind.INT].
    public func decodeInt() -> Swift.Int32 {
        return kotlinx_serialization_encoding_Decoder_decodeInt(self.__externalRCRef())
    }
    /// Decodes a 64-bit integer value.
    /// Corresponding kind is [PrimitiveKind.LONG].
    public func decodeLong() -> Swift.Int64 {
        return kotlinx_serialization_encoding_Decoder_decodeLong(self.__externalRCRef())
    }
    /// Returns `true` if the current value in decoder is not null, false otherwise.
    /// This method is usually used to decode potentially nullable data:
    /// ```
    /// // Could be String? deserialize() method
    /// public fun deserialize(decoder: Decoder): String? {
    ///     if (decoder.decodeNotNullMark()) {
    ///         return decoder.decodeString()
    ///     } else {
    ///         return decoder.decodeNull()
    ///     }
    /// }
    /// ```
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func decodeNotNullMark() -> Swift.Bool {
        return kotlinx_serialization_encoding_Decoder_decodeNotNullMark(self.__externalRCRef())
    }
    /// Decodes the `null` value and returns it.
    /// 
    /// It is expected that `decodeNotNullMark` was called
    /// prior to `decodeNull` invocation and the case when it returned `true` was handled.
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func decodeNull() -> Swift.Never? {
        return { kotlinx_serialization_encoding_Decoder_decodeNull(self.__externalRCRef()); return nil }()
    }
    /// Decodes the nullable value of type [T] by delegating the decoding process to the given [deserializer].
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func decodeNullableSerializableValue(
        deserializer: any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        return { switch kotlinx_serialization_encoding_Decoder_decodeNullableSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy__(self.__externalRCRef(), deserializer.__externalRCRef()) { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }()
    }
    /// Decodes the value of type [T] by delegating the decoding process to the given [deserializer].
    /// For example, `decodeInt` call is equivalent to delegating integer decoding to [Int.serializer][Int.Companion.serializer]:
    /// `decodeSerializableValue(Int.serializer())`
    public func decodeSerializableValue(
        deserializer: any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        return { switch kotlinx_serialization_encoding_Decoder_decodeSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy__(self.__externalRCRef(), deserializer.__externalRCRef()) { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }()
    }
    /// Decodes a 16-bit short value.
    /// Corresponding kind is [PrimitiveKind.SHORT].
    public func decodeShort() -> Swift.Int16 {
        return kotlinx_serialization_encoding_Decoder_decodeShort(self.__externalRCRef())
    }
    /// Decodes a string value.
    /// Corresponding kind is [PrimitiveKind.STRING].
    public func decodeString() -> Swift.String {
        return kotlinx_serialization_encoding_Decoder_decodeString(self.__externalRCRef())
    }
}
extension ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder {
    /// Returns `true` if the current value in decoder is not null, false otherwise.
    /// This method is usually used to decode potentially nullable data:
    /// ```
    /// // Could be String? deserialize() method
    /// public fun deserialize(decoder: Decoder): String? {
    ///     if (decoder.decodeNotNullMark()) {
    ///         return decoder.decodeString()
    ///     } else {
    ///         return decoder.decodeNull()
    ///     }
    /// }
    /// ```
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func decodeNotNullMark() -> Swift.Bool {
        fatalError("'decodeNotNullMark' is an @_spi requirement that must be implemented by Swift conformers")
    }
    /// Decodes the `null` value and returns it.
    /// 
    /// It is expected that `decodeNotNullMark` was called
    /// prior to `decodeNull` invocation and the case when it returned `true` was handled.
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func decodeNull() -> Swift.Never? {
        fatalError("'decodeNull' is an @_spi requirement that must be implemented by Swift conformers")
    }
    /// Decodes the nullable value of type [T] by delegating the decoding process to the given [deserializer].
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func decodeNullableSerializableValue(
        deserializer: any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        return { switch kotlinx_serialization_encoding_Decoder_decodeNullableSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy___direct(self.__externalRCRef(), deserializer.__externalRCRef()) { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }()
    }
    /// Decodes the value of type [T] by delegating the decoding process to the given [deserializer].
    /// For example, `decodeInt` call is equivalent to delegating integer decoding to [Int.serializer][Int.Companion.serializer]:
    /// `decodeSerializableValue(Int.serializer())`
    public func decodeSerializableValue(
        deserializer: any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        return { switch kotlinx_serialization_encoding_Decoder_decodeSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy___direct(self.__externalRCRef(), deserializer.__externalRCRef()) { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }()
    }
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy where Self : ExportedKotlinPackages.kotlinx.serialization.__DeserializationStrategy {
    /// Describes the structure of the serializable representation of [T], that current
    /// deserializer is able to deserialize.
    public var descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor {
        get {
            return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: kotlinx_serialization_DeserializationStrategy_descriptor_get(self.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
        }
    }
    /// Deserializes the value of type [T] using the format that is represented by the given [decoder].
    /// [deserialize] method is format-agnostic and operates with a high-level structured [Decoder] API.
    /// As long as most of the formats imply an arbitrary order of properties, deserializer should be able
    /// to decode these properties in an arbitrary order and in a format-agnostic way.
    /// For that purposes, [CompositeDecoder.decodeElementIndex]-based loop is used: decoder firstly
    /// signals property at which index it is ready to decode and then expects caller to decode
    /// property with the given index.
    /// 
    /// Throws [SerializationException] if value cannot be deserialized.
    /// 
    /// Example of deserialize method:
    /// ```
    /// class MyData(int: Int, stringList: List<String>, alwaysZero: Long)
    /// 
    /// fun deserialize(decoder: Decoder): MyData = decoder.decodeStructure(descriptor) {
    ///     // decodeStructure decodes beginning and end of the structure
    ///     var int: Int? = null
    ///     var list: List<String>? = null
    ///     loop@ while (true) {
    ///         when (val index = decodeElementIndex(descriptor)) {
    ///             DECODE_DONE -> break@loop
    ///             0 -> {
    ///                 // Decode 'int' property as Int
    ///                 int = decodeIntElement(descriptor, index = 0)
    ///             }
    ///             1 -> {
    ///                 // Decode 'stringList' property as List<String>
    ///                 list = decodeSerializableElement(descriptor, index = 1, serializer<List<String>>())
    ///             }
    ///             else -> throw SerializationException("Unexpected index $index")
    ///         }
    ///      }
    ///     if (int == null || list == null) throwMissingFieldException()
    ///     // Always use 0 as a value for alwaysZero property because we decided to do so.
    ///     return MyData(int, list, alwaysZero = 0L)
    /// }
    /// ```
    /// 
    /// - Throws:
    ///   - `MissingFieldException`: if non-optional fields were not found during deserialization
    ///   - `SerializationException`: in case of any deserialization-specific error
    ///   - `IllegalArgumentException`: if the decoded input is not a valid instance of [T]
    /// 
    /// - See: `KSerializer` for additional information about general contracts and exception specifics
    public func deserialize(
        decoder: any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        return { switch kotlinx_serialization_DeserializationStrategy_deserialize__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_encoding_Decoder__(self.__externalRCRef(), decoder.__externalRCRef()) { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }()
    }
}
extension ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder where Self : ExportedKotlinPackages.kotlinx.serialization.encoding.__Encoder {
    /// Context of the current serialization process, including contextual and polymorphic serialization and,
    /// potentially, a format-specific configuration.
    public var serializersModule: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule {
        get {
            return ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule.__createClassWrapper(externalRCRef: kotlinx_serialization_encoding_Encoder_serializersModule_get(self.__externalRCRef()))
        }
    }
    /// Encodes the beginning of the collection with size [collectionSize] and the given serializer of its type parameters.
    /// This method has to be implemented only if you need to know collection size in advance, otherwise, [beginStructure] can be used.
    public func beginCollection(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        collectionSize: Swift.Int32
    ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: kotlinx_serialization_encoding_Encoder_beginCollection__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), descriptor.__externalRCRef(), collectionSize), conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    }
    /// Encodes the beginning of the nested structure in a serialized form
    /// and returns [CompositeDecoder] responsible for encoding this very structure.
    /// E.g the hierarchy:
    /// ```
    /// class StringHolder(val stringValue: String)
    /// class Holder(val stringHolder: StringHolder)
    /// ```
    /// 
    /// with the following serialized form in JSON:
    /// ```
    /// {
    ///   "stringHolder" : { "stringValue": "value" }
    /// }
    /// ```
    /// 
    /// will be roughly represented as the following sequence of calls:
    /// ```
    /// // Holder serializer
    /// fun serialize(encoder: Encoder, value: Holder) {
    ///     val composite = encoder.beginStructure(descriptor) // the very first opening bracket '{'
    ///     composite.encodeSerializableElement(descriptor, 0, value.stringHolder) // Serialize nested StringHolder
    ///     composite.endStructure(descriptor) // The very last closing bracket
    /// }
    /// 
    /// // StringHolder serializer
    /// fun serialize(encoder: Encoder, value: StringHolder) {
    ///     val composite = encoder.beginStructure(descriptor) // One more '{' when the key "stringHolder" is already written
    ///     composite.encodeStringElement(descriptor, 0, value.stringValue) // Serialize actual value
    ///     composite.endStructure(descriptor) // Closing bracket
    /// }
    /// ```
    public func beginStructure(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: kotlinx_serialization_encoding_Encoder_beginStructure__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor__(self.__externalRCRef(), descriptor.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    }
    /// Encodes a boolean value.
    /// Corresponding kind is [PrimitiveKind.BOOLEAN].
    public func encodeBoolean(
        value: Swift.Bool
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeBoolean__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), value); return () }()
    }
    /// Encodes a single byte value.
    /// Corresponding kind is [PrimitiveKind.BYTE].
    public func encodeByte(
        value: Swift.Int8
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeByte__TypesOfArguments__Swift_Int8__(self.__externalRCRef(), value); return () }()
    }
    /// Encodes a 16-bit unicode character value.
    /// Corresponding kind is [PrimitiveKind.CHAR].
    public func encodeChar(
        value: Swift.Unicode.UTF16.CodeUnit
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeChar__TypesOfArguments__Swift_Unicode_UTF16_CodeUnit__(self.__externalRCRef(), value); return () }()
    }
    /// Encodes a 64-bit IEEE 754 floating point value.
    /// Corresponding kind is [PrimitiveKind.DOUBLE].
    public func encodeDouble(
        value: Swift.Double
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeDouble__TypesOfArguments__Swift_Double__(self.__externalRCRef(), value); return () }()
    }
    /// Encodes a enum value that is stored at the [index] in [enumDescriptor] elements collection.
    /// Corresponding kind is [SerialKind.ENUM].
    /// 
    /// E.g. for the enum `enum class Letters { A, B, C, D }` and
    /// serializable value "C", [encodeEnum] method should be called with `2` as am index.
    /// 
    /// This method does not imply any restrictions on the output format,
    /// the format is free to store the enum by its name, index, ordinal or any other
    public func encodeEnum(
        enumDescriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        index: Swift.Int32
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeEnum__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32__(self.__externalRCRef(), enumDescriptor.__externalRCRef(), index); return () }()
    }
    /// Encodes a 32-bit IEEE 754 floating point value.
    /// Corresponding kind is [PrimitiveKind.FLOAT].
    public func encodeFloat(
        value: Swift.Float
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeFloat__TypesOfArguments__Swift_Float__(self.__externalRCRef(), value); return () }()
    }
    /// Returns [Encoder] for encoding an underlying type of a value class in an inline manner.
    /// [descriptor] describes a serializable value class.
    /// 
    /// Namely, for the `@Serializable @JvmInline value class MyInt(val my: Int)`,
    /// the following sequence is used:
    /// ```
    /// thisEncoder.encodeInline(MyInt.serializer().descriptor).encodeInt(my)
    /// ```
    /// 
    /// Current encoder may return any other instance of [Encoder] class, depending on the provided [descriptor].
    /// For example, when this function is called on Json encoder with `UInt.serializer().descriptor`, the returned encoder is able
    /// to encode unsigned integers.
    /// 
    /// Note that this function returns [Encoder] instead of the [CompositeEncoder]
    /// because value classes always have the single property.
    /// Calling [Encoder.beginStructure] on returned instance leads to an unspecified behavior and, in general, is prohibited.
    public func encodeInline(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: kotlinx_serialization_encoding_Encoder_encodeInline__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor__(self.__externalRCRef(), descriptor.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    }
    /// Encodes a 32-bit integer value.
    /// Corresponding kind is [PrimitiveKind.INT].
    public func encodeInt(
        value: Swift.Int32
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeInt__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), value); return () }()
    }
    /// Encodes a 64-bit integer value.
    /// Corresponding kind is [PrimitiveKind.LONG].
    public func encodeLong(
        value: Swift.Int64
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeLong__TypesOfArguments__Swift_Int64__(self.__externalRCRef(), value); return () }()
    }
    /// Notifies the encoder that value of a nullable type that is
    /// being serialized is not null. It should be called before writing a non-null value
    /// of nullable type:
    /// ```
    /// // Could be String? serialize method
    /// if (value != null) {
    ///     encoder.encodeNotNullMark()
    ///     encoder.encodeStringValue(value)
    /// } else {
    ///     encoder.encodeNull()
    /// }
    /// ```
    /// 
    /// This method has a use in highly-performant binary formats and can
    /// be safely ignore by most of the regular formats.
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func encodeNotNullMark() -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeNotNullMark(self.__externalRCRef()); return () }()
    }
    /// Encodes `null` value.
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func encodeNull() -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeNull(self.__externalRCRef()); return () }()
    }
    /// Encodes the nullable [value] of type [T] by delegating the encoding process to the given [serializer].
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func encodeNullableSerializableValue(
        serializer: any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy,
        value: (any KotlinRuntimeSupport._KotlinBridgeable)?
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeNullableSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable___(self.__externalRCRef(), serializer.__externalRCRef(), value.map { it in it.__externalRCRef() } ?? nil); return () }()
    }
    /// Encodes the [value] of type [T] by delegating the encoding process to the given [serializer].
    /// For example, `encodeInt` call is equivalent to delegating integer encoding to [Int.serializer][Int.Companion.serializer]:
    /// `encodeSerializableValue(Int.serializer())`
    public func encodeSerializableValue(
        serializer: any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy,
        value: (any KotlinRuntimeSupport._KotlinBridgeable)?
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable___(self.__externalRCRef(), serializer.__externalRCRef(), value.map { it in it.__externalRCRef() } ?? nil); return () }()
    }
    /// Encodes a 16-bit short value.
    /// Corresponding kind is [PrimitiveKind.SHORT].
    public func encodeShort(
        value: Swift.Int16
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeShort__TypesOfArguments__Swift_Int16__(self.__externalRCRef(), value); return () }()
    }
    /// Encodes a string value.
    /// Corresponding kind is [PrimitiveKind.STRING].
    public func encodeString(
        value: Swift.String
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeString__TypesOfArguments__Swift_String__(self.__externalRCRef(), value); return () }()
    }
}
extension ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder {
    /// Encodes the beginning of the collection with size [collectionSize] and the given serializer of its type parameters.
    /// This method has to be implemented only if you need to know collection size in advance, otherwise, [beginStructure] can be used.
    public func beginCollection(
        descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
        collectionSize: Swift.Int32
    ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: kotlinx_serialization_encoding_Encoder_beginCollection__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32___direct(self.__externalRCRef(), descriptor.__externalRCRef(), collectionSize), conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    }
    /// Notifies the encoder that value of a nullable type that is
    /// being serialized is not null. It should be called before writing a non-null value
    /// of nullable type:
    /// ```
    /// // Could be String? serialize method
    /// if (value != null) {
    ///     encoder.encodeNotNullMark()
    ///     encoder.encodeStringValue(value)
    /// } else {
    ///     encoder.encodeNull()
    /// }
    /// ```
    /// 
    /// This method has a use in highly-performant binary formats and can
    /// be safely ignore by most of the regular formats.
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func encodeNotNullMark() -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeNotNullMark_direct(self.__externalRCRef()); return () }()
    }
    /// Encodes `null` value.
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func encodeNull() -> Swift.Void {
        fatalError("'encodeNull' is an @_spi requirement that must be implemented by Swift conformers")
    }
    /// Encodes the nullable [value] of type [T] by delegating the encoding process to the given [serializer].
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public func encodeNullableSerializableValue(
        serializer: any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy,
        value: (any KotlinRuntimeSupport._KotlinBridgeable)?
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeNullableSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable____direct(self.__externalRCRef(), serializer.__externalRCRef(), value.map { it in it.__externalRCRef() } ?? nil); return () }()
    }
    /// Encodes the [value] of type [T] by delegating the encoding process to the given [serializer].
    /// For example, `encodeInt` call is equivalent to delegating integer encoding to [Int.serializer][Int.Companion.serializer]:
    /// `encodeSerializableValue(Int.serializer())`
    public func encodeSerializableValue(
        serializer: any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy,
        value: (any KotlinRuntimeSupport._KotlinBridgeable)?
    ) -> Swift.Void {
        return { kotlinx_serialization_encoding_Encoder_encodeSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable____direct(self.__externalRCRef(), serializer.__externalRCRef(), value.map { it in it.__externalRCRef() } ?? nil); return () }()
    }
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.kotlinx.serialization.KSerializer where Self : ExportedKotlinPackages.kotlinx.serialization.__KSerializer {
    /// Describes the structure of the serializable representation of [T], produced
    /// by this serializer. Knowing the structure of the descriptor is required to determine
    /// the shape of the serialized form (e.g. what elements are encoded as lists and what as primitives)
    /// along with its metadata such as alternative names.
    /// 
    /// The descriptor is used during serialization by encoders and decoders
    /// to introspect the type and metadata of [T]'s elements being encoded or decoded, and
    /// to introspect the type, infer the schema or to compare against the predefined schema.
    public var descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor {
        get {
            return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: kotlinx_serialization_KSerializer_descriptor_get(self.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
        }
    }
}
extension ExportedKotlinPackages.kotlinx.serialization.KSerializer {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor where Self : ExportedKotlinPackages.kotlinx.serialization.descriptors.__SerialDescriptor {
    /// Returns serial annotations of the associated class.
    /// Serial annotations can be used to specify additional metadata that may be used during serialization.
    /// Only annotations marked with [SerialInfo] are added to the resulting list.
    /// 
    /// Do not confuse with [getElementAnnotations]:
    /// ```
    /// @Serializable
    /// @OnClassSerialAnnotation
    /// class Nested(...)
    /// 
    /// @Serializable
    /// class Outer(@OnPropertySerialAnnotation val nested: Nested)
    /// 
    /// val outerDescriptor = Outer.serializer().descriptor
    /// 
    /// outerDescriptor.getElementAnnotations(0) // Returns [@OnPropertySerialAnnotation]
    /// outerDescriptor.getElementDescriptor(0).annotations // Returns [@OnClassSerialAnnotation]
    /// ```
    public var annotations: [any ExportedKotlinPackages.kotlin.Annotation] {
        get {
            return kotlinx_serialization_descriptors_SerialDescriptor_annotations_get(self.__externalRCRef()) as! Swift.Array<any ExportedKotlinPackages.kotlin.Annotation>
        }
    }
    /// The number of elements this descriptor describes, besides from the class itself.
    /// [elementsCount] describes the number of **semantic** elements, not the number
    /// of actual fields/properties in the serialized form, even though they frequently match.
    /// 
    /// For example, for the following class
    /// `class Complex(val real: Long, val imaginary: Long)` the corresponding descriptor
    /// and the serialized form both have two elements, while for `List<Int>`
    /// the corresponding descriptor has a single element (`IntDescriptor`, the type of list element),
    /// but from zero up to `Int.MAX_VALUE` values in the serialized form:
    /// 
    /// ```
    /// @Serializable
    /// class Complex(val real: Long, val imaginary: Long)
    /// 
    /// Complex.serializer().descriptor.elementsCount // Returns 2
    /// 
    /// @Serializable
    /// class OuterList(val list: List<Int>)
    /// 
    /// OuterList.serializer().descriptor.getElementDescriptor(0).elementsCount // Returns 1
    /// ```
    public var elementsCount: Swift.Int32 {
        get {
            return kotlinx_serialization_descriptors_SerialDescriptor_elementsCount_get(self.__externalRCRef())
        }
    }
    /// Returns `true` if this descriptor describes a serializable value class which underlying value
    /// is serialized directly.
    /// 
    /// This property is true for serializable `@JvmInline value` classes:
    /// ```
    /// @Serializable
    /// class User(val name: Name)
    /// 
    /// @Serializable
    /// @JvmInline
    /// value class Name(val value: String)
    /// 
    /// User.serializer().descriptor.isInline // false
    /// User.serializer().descriptor.getElementDescriptor(0).isInline // true
    /// Name.serializer().descriptor.isInline // true
    /// ```
    public var isInline: Swift.Bool {
        get {
            return kotlinx_serialization_descriptors_SerialDescriptor_isInline_get(self.__externalRCRef())
        }
    }
    /// Whether the descriptor describes a nullable type.
    /// Returns `true` if associated serializer can serialize/deserialize nullable elements of the described type.
    /// 
    /// Example:
    /// 
    /// ```
    /// @Serializable
    /// class User(val name: String, val alias: String?)
    /// 
    /// val userDescriptor = User.serializer().descriptor
    /// 
    /// userDescriptor.isNullable // Returns false
    /// userDescriptor.getElementDescriptor(0).isNullable // Returns false
    /// userDescriptor.getElementDescriptor(1).isNullable // Returns true
    /// ```
    public var isNullable: Swift.Bool {
        get {
            return kotlinx_serialization_descriptors_SerialDescriptor_isNullable_get(self.__externalRCRef())
        }
    }
    /// The kind of the serialized form that determines **the shape** of the serialized data.
    /// Formats use serial kind to add and parse serializer-agnostic metadata to the result.
    /// 
    /// For example, JSON format wraps [classes][StructureKind.CLASS] and [StructureKind.MAP] into
    /// brackets, while ProtoBuf just serialize these types in separate ways.
    /// 
    /// Kind should be consistent with the implementation, for example, if it is a [primitive][PrimitiveKind],
    /// then its element count should be zero and vice versa.
    /// 
    /// Example of introspecting kinds:
    /// 
    /// ```
    /// @Serializable
    /// class User(val name: String)
    /// 
    /// val userDescriptor = User.serializer().descriptor
    /// 
    /// userDescriptor.kind // Returns StructureKind.CLASS
    /// userDescriptor.getElementDescriptor(0).kind // Returns PrimitiveKind.STRING
    /// ```
    public var kind: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind {
        get {
            return ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_SerialDescriptor_kind_get(self.__externalRCRef()))
        }
    }
    /// Serial name of the descriptor that identifies a pair of the associated serializer and target class.
    /// 
    /// For generated and default serializers, the serial name is equal to the corresponding class's fully qualified name
    /// or, if overridden, [SerialName].
    /// Custom serializers should provide a unique serial name that identifies both the serializable class and
    /// the serializer itself, ignoring type arguments if they are present, for example: `my.package.LongAsTrimmedString`.
    /// 
    /// Do not confuse with [getElementName], which returns property name:
    /// 
    /// ```
    /// package my.app
    /// 
    /// @Serializable
    /// class User(val name: String)
    /// 
    /// val userDescriptor = User.serializer().descriptor
    /// 
    /// userDescriptor.serialName // Returns "my.app.User"
    /// userDescriptor.getElementName(0) // Returns "name"
    /// ```
    public var serialName: Swift.String {
        get {
            return kotlinx_serialization_descriptors_SerialDescriptor_serialName_get(self.__externalRCRef())
        }
    }
    /// Returns serial annotations of the child element at the given [index].
    /// This method differs from `getElementDescriptor(index).annotations` by reporting only
    /// element-specific annotations:
    /// ```
    /// @Serializable
    /// @OnClassSerialAnnotation
    /// class Nested(...)
    /// 
    /// @Serializable
    /// class Outer(@OnPropertySerialAnnotation val nested: Nested)
    /// 
    /// val outerDescriptor = Outer.serializer().descriptor
    /// 
    /// outerDescriptor.getElementAnnotations(0) // Returns [@OnPropertySerialAnnotation]
    /// outerDescriptor.getElementDescriptor(0).annotations // Returns [@OnClassSerialAnnotation]
    /// ```
    /// Only annotations marked with [SerialInfo] are added to the resulting list.
    /// 
    /// - Throws:
    ///   - `IndexOutOfBoundsException`: for an illegal [index] values.
    ///   - `IllegalStateException`: if the current descriptor does not support children elements (e.g. is a primitive).
    public func getElementAnnotations(
        index: Swift.Int32
    ) -> [any ExportedKotlinPackages.kotlin.Annotation] {
        return kotlinx_serialization_descriptors_SerialDescriptor_getElementAnnotations__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), index) as! Swift.Array<any ExportedKotlinPackages.kotlin.Annotation>
    }
    /// Retrieves the descriptor of the child element for the given [index].
    /// For the property of type `T` on the position `i`, `getElementDescriptor(i)` yields the same result
    /// as for `T.serializer().descriptor`, if the serializer for this property is not explicitly overridden
    /// with `@Serializable(with = ...`)`, [Polymorphic] or [Contextual].
    /// This method can be used to completely introspect the type that the current descriptor describes.
    /// 
    /// Example:
    /// ```
    /// @Serializable
    /// @OnClassSerialAnnotation
    /// class Nested(...)
    /// 
    /// @Serializable
    /// class Outer(val nested: Nested)
    /// 
    /// val outerDescriptor = Outer.serializer().descriptor
    /// 
    /// outerDescriptor.getElementDescriptor(0).serialName // Returns "Nested"
    /// outerDescriptor.getElementDescriptor(0).annotations // Returns [@OnClassSerialAnnotation]
    /// ```
    /// 
    /// - Throws:
    ///   - `IndexOutOfBoundsException`: for illegal [index] values.
    ///   - `IllegalStateException`: if the current descriptor does not support children elements (e.g. is a primitive).
    public func getElementDescriptor(
        index: Swift.Int32
    ) -> any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: kotlinx_serialization_descriptors_SerialDescriptor_getElementDescriptor__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), index), conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    }
    /// Returns an index in the children list of the given element by its name or [CompositeDecoder.UNKNOWN_NAME]
    /// if there is no such element.
    /// The resulting index, if it is not [CompositeDecoder.UNKNOWN_NAME], is guaranteed to be usable with [getElementName].
    /// 
    /// Example:
    /// 
    /// ```
    /// @Serializable
    /// class User(val name: String, val alias: String?)
    /// 
    /// val userDescriptor = User.serializer().descriptor
    /// 
    /// userDescriptor.getElementIndex("name") // Returns 0
    /// userDescriptor.getElementIndex("alias") // Returns 1
    /// userDescriptor.getElementIndex("lastName") // Returns CompositeDecoder.UNKNOWN_NAME = -3
    /// ```
    /// 
    /// - Throws:
    ///   - `IllegalStateException`: if the current descriptor does not support children elements (e.g. is a primitive)
    public func getElementIndex(
        name: Swift.String
    ) -> Swift.Int32 {
        return kotlinx_serialization_descriptors_SerialDescriptor_getElementIndex__TypesOfArguments__Swift_String__(self.__externalRCRef(), name)
    }
    /// Returns a positional name of the child at the given [index].
    /// Positional name represents a corresponding property name in the class, associated with
    /// the current descriptor.
    /// 
    /// Do not confuse with [serialName], which returns class name:
    /// 
    /// ```
    /// package my.app
    /// 
    /// @Serializable
    /// class User(val name: String)
    /// 
    /// val userDescriptor = User.serializer().descriptor
    /// 
    /// userDescriptor.serialName // Returns "my.app.User"
    /// userDescriptor.getElementName(0) // Returns "name"
    /// ```
    /// 
    /// - Throws:
    ///   - `IndexOutOfBoundsException`: for an illegal [index] values.
    ///   - `IllegalStateException`: if the current descriptor does not support children elements (e.g. is a primitive)
    public func getElementName(
        index: Swift.Int32
    ) -> Swift.String {
        return kotlinx_serialization_descriptors_SerialDescriptor_getElementName__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), index)
    }
    /// Whether the element at the given [index] is optional (can be absent in serialized form).
    /// For generated descriptors, all elements that have a corresponding default parameter value are
    /// marked as optional. Custom serializers can treat optional values in a serialization-specific manner
    /// without a default parameters constraint.
    /// 
    /// Example of optionality:
    /// ```
    /// @Serializable
    /// class Holder(
    ///     val a: Int, // isElementOptional(0) == false
    ///     val b: Int?, // isElementOptional(1) == false
    ///     val c: Int? = null, // isElementOptional(2) == true
    ///     val d: List<Int>, // isElementOptional(3) == false
    ///     val e: List<Int> = listOf(1), // isElementOptional(4) == true
    /// )
    /// ```
    /// Returns `false` for valid indices of collections, maps, and enums.
    /// 
    /// - Throws:
    ///   - `IndexOutOfBoundsException`: for an illegal [index] values.
    ///   - `IllegalStateException`: if the current descriptor does not support children elements (e.g. is a primitive).
    public func isElementOptional(
        index: Swift.Int32
    ) -> Swift.Bool {
        return kotlinx_serialization_descriptors_SerialDescriptor_isElementOptional__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), index)
    }
}
extension ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor {
    /// Returns serial annotations of the associated class.
    /// Serial annotations can be used to specify additional metadata that may be used during serialization.
    /// Only annotations marked with [SerialInfo] are added to the resulting list.
    /// 
    /// Do not confuse with [getElementAnnotations]:
    /// ```
    /// @Serializable
    /// @OnClassSerialAnnotation
    /// class Nested(...)
    /// 
    /// @Serializable
    /// class Outer(@OnPropertySerialAnnotation val nested: Nested)
    /// 
    /// val outerDescriptor = Outer.serializer().descriptor
    /// 
    /// outerDescriptor.getElementAnnotations(0) // Returns [@OnPropertySerialAnnotation]
    /// outerDescriptor.getElementDescriptor(0).annotations // Returns [@OnClassSerialAnnotation]
    /// ```
    public var annotations: [any ExportedKotlinPackages.kotlin.Annotation] {
        get {
            return kotlinx_serialization_descriptors_SerialDescriptor_annotations_get_direct(self.__externalRCRef()) as! Swift.Array<any ExportedKotlinPackages.kotlin.Annotation>
        }
    }
    /// Returns `true` if this descriptor describes a serializable value class which underlying value
    /// is serialized directly.
    /// 
    /// This property is true for serializable `@JvmInline value` classes:
    /// ```
    /// @Serializable
    /// class User(val name: Name)
    /// 
    /// @Serializable
    /// @JvmInline
    /// value class Name(val value: String)
    /// 
    /// User.serializer().descriptor.isInline // false
    /// User.serializer().descriptor.getElementDescriptor(0).isInline // true
    /// Name.serializer().descriptor.isInline // true
    /// ```
    public var isInline: Swift.Bool {
        get {
            return kotlinx_serialization_descriptors_SerialDescriptor_isInline_get_direct(self.__externalRCRef())
        }
    }
    /// Whether the descriptor describes a nullable type.
    /// Returns `true` if associated serializer can serialize/deserialize nullable elements of the described type.
    /// 
    /// Example:
    /// 
    /// ```
    /// @Serializable
    /// class User(val name: String, val alias: String?)
    /// 
    /// val userDescriptor = User.serializer().descriptor
    /// 
    /// userDescriptor.isNullable // Returns false
    /// userDescriptor.getElementDescriptor(0).isNullable // Returns false
    /// userDescriptor.getElementDescriptor(1).isNullable // Returns true
    /// ```
    public var isNullable: Swift.Bool {
        get {
            return kotlinx_serialization_descriptors_SerialDescriptor_isNullable_get_direct(self.__externalRCRef())
        }
    }
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy where Self : ExportedKotlinPackages.kotlinx.serialization.__SerializationStrategy {
    /// Describes the structure of the serializable representation of [T], produced
    /// by this serializer.
    public var descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor {
        get {
            return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: kotlinx_serialization_SerializationStrategy_descriptor_get(self.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
        }
    }
    /// Serializes the [value] of type [T] using the format that is represented by the given [encoder].
    /// [serialize] method is format-agnostic and operates with a high-level structured [Encoder] API.
    /// Throws [SerializationException] if value cannot be serialized.
    /// 
    /// Example of serialize method:
    /// ```
    /// class MyData(int: Int, stringList: List<String>, alwaysZero: Long)
    /// 
    /// fun serialize(encoder: Encoder, value: MyData): Unit = encoder.encodeStructure(descriptor) {
    ///     // encodeStructure encodes beginning and end of the structure
    ///     // encode 'int' property as Int
    ///     encodeIntElement(descriptor, index = 0, value.int)
    ///     // encode 'stringList' property as List<String>
    ///     encodeSerializableElement(descriptor, index = 1, serializer<List<String>>, value.stringList)
    ///     // don't encode 'alwaysZero' property because we decided to do so
    /// } // end of the structure
    /// ```
    /// 
    /// - Throws:
    ///   - `SerializationException`: in case of any serialization-specific error
    ///   - `IllegalArgumentException`: if the supplied input does not comply encoder's specification
    /// 
    /// - See: `KSerializer` for additional information about general contracts and exception specifics
    public func serialize(
        encoder: any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder,
        value: (any KotlinRuntimeSupport._KotlinBridgeable)?
    ) -> Swift.Void {
        return { kotlinx_serialization_SerializationStrategy_serialize__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_encoding_Encoder_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable___(self.__externalRCRef(), encoder.__externalRCRef(), value.map { it in it.__externalRCRef() } ?? nil); return () }()
    }
}
extension ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModuleCollector where Self : ExportedKotlinPackages.kotlinx.serialization.modules.__SerializersModuleCollector {
}
extension ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModuleCollector {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.kotlinx.serialization.KSerializer, ExportedKotlinPackages.kotlinx.serialization.__KSerializer where Wrapped : ExportedKotlinPackages.kotlinx.serialization._KSerializer {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, ExportedKotlinPackages.kotlinx.serialization.descriptors.__SerialDescriptor where Wrapped : ExportedKotlinPackages.kotlinx.serialization.descriptors._SerialDescriptor {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy, ExportedKotlinPackages.kotlinx.serialization.__SerializationStrategy where Wrapped : ExportedKotlinPackages.kotlinx.serialization._SerializationStrategy {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy, ExportedKotlinPackages.kotlinx.serialization.__DeserializationStrategy where Wrapped : ExportedKotlinPackages.kotlinx.serialization._DeserializationStrategy {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder, ExportedKotlinPackages.kotlinx.serialization.encoding.__Decoder where Wrapped : ExportedKotlinPackages.kotlinx.serialization.encoding._Decoder {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder, ExportedKotlinPackages.kotlinx.serialization.encoding.__Encoder where Wrapped : ExportedKotlinPackages.kotlinx.serialization.encoding._Encoder {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder, ExportedKotlinPackages.kotlinx.serialization.encoding.__CompositeDecoder where Wrapped : ExportedKotlinPackages.kotlinx.serialization.encoding._CompositeDecoder {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder, ExportedKotlinPackages.kotlinx.serialization.encoding.__CompositeEncoder where Wrapped : ExportedKotlinPackages.kotlinx.serialization.encoding._CompositeEncoder {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModuleCollector, ExportedKotlinPackages.kotlinx.serialization.modules.__SerializersModuleCollector where Wrapped : ExportedKotlinPackages.kotlinx.serialization.modules._SerializersModuleCollector {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.kotlinx.serialization._KSerializer {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.kotlinx.serialization.descriptors._SerialDescriptor {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.kotlinx.serialization._SerializationStrategy {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.kotlinx.serialization._DeserializationStrategy {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.kotlinx.serialization.encoding._Decoder {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.kotlinx.serialization.encoding._Encoder {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.kotlinx.serialization.encoding._CompositeDecoder {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.kotlinx.serialization.encoding._CompositeEncoder {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.kotlinx.serialization.modules._SerializersModuleCollector {
}
extension ExportedKotlinPackages.kotlinx.serialization.descriptors {
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    public enum PolymorphicKind_SealedType: KotlinRuntimeSupport.SealedType {
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        case `open`(ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind.OPEN_SealedType)
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        case sealed(ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind.SEALED_SealedType)
        public var value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind {
            get {
                switch self {
                case let .`open`(type): type.value
                case let .sealed(type): type.value
                }
            }
        }
    }
    public enum PrimitiveKind_SealedType: KotlinRuntimeSupport.SealedType {
        case boolean(ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.BOOLEAN_SealedType)
        case byte(ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.BYTE_SealedType)
        case char(ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.CHAR_SealedType)
        case double(ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.DOUBLE_SealedType)
        case float(ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.FLOAT_SealedType)
        case int(ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.INT_SealedType)
        case long(ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.LONG_SealedType)
        case short(ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.SHORT_SealedType)
        case string(ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.STRING_SealedType)
        public var value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind {
            get {
                switch self {
                case let .boolean(type): type.value
                case let .byte(type): type.value
                case let .char(type): type.value
                case let .double(type): type.value
                case let .float(type): type.value
                case let .int(type): type.value
                case let .long(type): type.value
                case let .short(type): type.value
                case let .string(type): type.value
                }
            }
        }
    }
    public enum SerialKind_SealedType: KotlinRuntimeSupport.SealedType {
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        case polymorphicKind(ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind_SealedType)
        case primitiveKind(ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind_SealedType)
        case contextual(ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind.CONTEXTUAL_SealedType)
        case `enum`(ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind.ENUM_SealedType)
        case structureKind(ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind_SealedType)
        public var value: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind {
            get {
                switch self {
                case let .polymorphicKind(type): type.value
                case let .primitiveKind(type): type.value
                case let .contextual(type): type.value
                case let .`enum`(type): type.value
                case let .structureKind(type): type.value
                }
            }
        }
    }
    public enum StructureKind_SealedType: KotlinRuntimeSupport.SealedType {
        case `class`(ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.CLASS_SealedType)
        case list(ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.LIST_SealedType)
        case map(ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.MAP_SealedType)
        case object(ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.OBJECT_SealedType)
        public var value: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind {
            get {
                switch self {
                case let .`class`(type): type.value
                case let .list(type): type.value
                case let .map(type): type.value
                case let .object(type): type.value
                }
            }
        }
    }
    /// Serial descriptor is an inherent property of [KSerializer] that describes the structure of the serializable type.
    /// The structure of the serializable type is not only the characteristic of the type itself, but also of the serializer as well,
    /// meaning that one type can have multiple descriptors that have completely different structures.
    /// 
    /// For example, the class `class Color(val rgb: Int)` can have multiple serializable representations,
    /// such as `{"rgb": 255}`, `"#0000FF"`, `[0, 0, 255]` and `{"red": 0, "green": 0, "blue": 255}`.
    /// Representations are determined by serializers, and each such serializer has its own descriptor that identifies
    /// each structure in a distinguishable and format-agnostic manner.
    /// 
    /// ### Structure
    /// Serial descriptor is identified by its [name][serialName] and consists of a kind, potentially empty set of
    /// children elements, and additional metadata.
    /// 
    /// * [serialName] uniquely identifies the descriptor (and the corresponding serializer) for non-generic types.
    /// For generic types, the actual type substitution is omitted from the string representation, and the name
    /// identifies the family of the serializers without type substitutions. However, type substitution is accounted for
    /// in [equals] and [hashCode] operations, meaning that descriptors of generic classes with the same name but different type
    /// arguments are not equal to each other.
    /// [serialName] is typically used to specify the type of the target class during serialization of polymorphic and sealed
    /// classes, for observability and diagnostics.
    /// * [Kind][SerialKind] defines what this descriptor represents: primitive, enum, object, collection, etc.
    /// * Children elements are represented as serial descriptors as well and define the structure of the type's elements.
    /// * Metadata carries additional information, such as [nullability][nullable], [optionality][isElementOptional]
    /// and [serial annotations][getElementAnnotations].
    /// 
    /// ### Usages
    /// There are two general usages of the descriptors: THE serialization process and serialization introspection.
    /// 
    /// #### Serialization
    /// Serial descriptor is used as a bridge between decoders/encoders and serializers.
    /// When asking for a next element, the serializer provides an expected descriptor to the decoder, and,
    /// based on the descriptor content, the decoder decides how to parse its input.
    /// In JSON, for example, when the encoder is asked to encode the next element and this element
    /// is a subtype of [List], the encoder receives a descriptor with [StructureKind.LIST] and, based on that,
    /// first writes an opening square bracket before writing the content of the list.
    /// 
    /// Serial descriptor _encapsulates_ the structure of the data, so serializers can be free from
    /// format-specific details. `ListSerializer` knows nothing about JSON and square brackets, providing
    /// only the structure of the data and delegating encoding decision to the format itself.
    /// 
    /// #### Introspection
    /// Another usage of a serial descriptor is type introspection without its serialization.
    /// Introspection can be used to check whether the given serializable class complies the
    /// corresponding scheme and to generate JSON or ProtoBuf schema from the given class.
    /// 
    /// ### Indices
    /// Serial descriptor API operates with children indices.
    /// For the fixed-size structures, such as regular classes, index is represented by a value in
    /// the range from zero to [elementsCount] and represent and index of the property in this class.
    /// Consequently, primitives do not have children and their element count is zero.
    /// 
    /// For collections and maps indices do not have a fixed bound. Regular collections descriptors usually
    /// have one element (`T`, maps have two, one for keys and one for values), but potentially unlimited
    /// number of actual children values. Valid indices range is not known statically,
    /// and implementations of such a descriptor should provide consistent and unbounded names and indices.
    /// 
    /// In practice, for regular classes it is allowed to invoke `getElement*(index)` methods
    /// with an index from `0` to [elementsCount] range and the element at the particular index corresponds to the
    /// serializable property at the given position.
    /// For collections and maps, index parameter for `getElement*(index)` methods should be non-negative and is effectively bounded
    /// by the maximal number of collection/map elements.
    /// 
    /// ### Thread-safety and mutability
    /// Serial descriptor implementation should be immutable and, thus, thread-safe.
    /// 
    /// ### Equality and caching
    /// Serial descriptor can be used as a unique identifier for format-specific data or schemas and
    /// this implies the following restrictions on its `equals` and `hashCode`:
    /// 
    /// An [equals] implementation should use both [serialName] and elements structure.
    /// Comparing [elementDescriptors] directly is discouraged,
    /// because it may cause a stack overflow error, e.g., if a serializable class `T` contains elements of type `T`.
    /// To avoid it, a serial descriptor implementation should compare only descriptors
    /// of class' type parameters, in a way that `serializer<Box<Int>>().descriptor != serializer<Box<String>>().descriptor`.
    /// If type parameters are equal, descriptor structure should be compared by using children elements
    /// descriptors' [serialName]s, which correspond to class names
    /// (do not confuse with elements' own names, which correspond to properties' names); and/or other [SerialDescriptor]
    /// properties, such as [kind].
    /// An example of [equals] implementation:
    /// ```
    /// if (this === other) return true
    /// if (other::class != this::class) return false
    /// if (serialName != other.serialName) return false
    /// if (!typeParametersAreEqual(other)) return false
    /// if (this.elementDescriptors().map { it.serialName } != other.elementDescriptors().map { it.serialName }) return false
    /// return true
    /// ```
    /// 
    /// [hashCode] implementation should use the same properties for computing the result.
    /// 
    /// ### User-defined serial descriptors
    /// The best way to define a custom descriptor is to use [buildClassSerialDescriptor] builder function, where
    /// for each serializable property the corresponding element is declared.
    /// 
    /// Example:
    /// ```
    /// // Class with custom serializer and custom serial descriptor
    /// class Data(
    ///     val intField: Int, // This field is ignored by custom serializer
    ///     val longField: Long, // This field is written as long, but in serialized form is named as "_longField"
    ///     val stringList: List<String> // This field is written as regular list of strings
    /// )
    /// 
    /// // Descriptor for such class:
    /// buildClassSerialDescriptor("my.package.Data") {
    ///     // intField is deliberately ignored by serializer -- not present in the descriptor as well
    ///     element<Long>("_longField") // longField is named as _longField
    ///     element("stringField", listSerialDescriptor<String>())
    /// }
    /// 
    /// // Example of 'serialize' function for such descriptor
    /// override fun serialize(encoder: Encoder, value: Data) {
    ///     encoder.encodeStructure(descriptor) {
    ///         encodeLongElement(descriptor, 0, value.longField) // Will be written as "_longField" because descriptor's child at index 0 says so
    ///         encodeSerializableElement(descriptor, 1, ListSerializer(String.serializer()), value.stringList)
    ///     }
    /// }
    /// ```
    /// 
    /// For classes that are represented as a single primitive value, [PrimitiveSerialDescriptor] builder function can be used instead.
    /// 
    /// ### Consistency violations
    /// An implementation of [SerialDescriptor] should be consistent with the implementation of the corresponding [KSerializer].
    /// Yet it is not type-checked statically, thus making it possible to declare a non-consistent implementation of descriptor and serializer.
    /// In such cases, the behavior of an underlying format is unspecified and may lead to both runtime errors and encoding of
    /// corrupted data that is impossible to decode back.
    /// 
    /// ### Not for implementation
    /// 
    /// `SerialDescriptor` interface should not be implemented in 3rd party libraries, as new methods
    /// might be added to this interface when kotlinx.serialization adds support for new Kotlin features.
    /// This interface is safe to use and construct via [buildClassSerialDescriptor], [PrimitiveSerialDescriptor], and `SerialDescriptor` factory function.
    public protocol SerialDescriptor: KotlinRuntime.KotlinBase, ExportedKotlinPackages.kotlinx.serialization.descriptors._SerialDescriptor {
        /// Returns serial annotations of the associated class.
        /// Serial annotations can be used to specify additional metadata that may be used during serialization.
        /// Only annotations marked with [SerialInfo] are added to the resulting list.
        /// 
        /// Do not confuse with [getElementAnnotations]:
        /// ```
        /// @Serializable
        /// @OnClassSerialAnnotation
        /// class Nested(...)
        /// 
        /// @Serializable
        /// class Outer(@OnPropertySerialAnnotation val nested: Nested)
        /// 
        /// val outerDescriptor = Outer.serializer().descriptor
        /// 
        /// outerDescriptor.getElementAnnotations(0) // Returns [@OnPropertySerialAnnotation]
        /// outerDescriptor.getElementDescriptor(0).annotations // Returns [@OnClassSerialAnnotation]
        /// ```
        var annotations: [any ExportedKotlinPackages.kotlin.Annotation] {
            get
        }
        /// The number of elements this descriptor describes, besides from the class itself.
        /// [elementsCount] describes the number of **semantic** elements, not the number
        /// of actual fields/properties in the serialized form, even though they frequently match.
        /// 
        /// For example, for the following class
        /// `class Complex(val real: Long, val imaginary: Long)` the corresponding descriptor
        /// and the serialized form both have two elements, while for `List<Int>`
        /// the corresponding descriptor has a single element (`IntDescriptor`, the type of list element),
        /// but from zero up to `Int.MAX_VALUE` values in the serialized form:
        /// 
        /// ```
        /// @Serializable
        /// class Complex(val real: Long, val imaginary: Long)
        /// 
        /// Complex.serializer().descriptor.elementsCount // Returns 2
        /// 
        /// @Serializable
        /// class OuterList(val list: List<Int>)
        /// 
        /// OuterList.serializer().descriptor.getElementDescriptor(0).elementsCount // Returns 1
        /// ```
        var elementsCount: Swift.Int32 {
            get
        }
        /// Returns `true` if this descriptor describes a serializable value class which underlying value
        /// is serialized directly.
        /// 
        /// This property is true for serializable `@JvmInline value` classes:
        /// ```
        /// @Serializable
        /// class User(val name: Name)
        /// 
        /// @Serializable
        /// @JvmInline
        /// value class Name(val value: String)
        /// 
        /// User.serializer().descriptor.isInline // false
        /// User.serializer().descriptor.getElementDescriptor(0).isInline // true
        /// Name.serializer().descriptor.isInline // true
        /// ```
        var isInline: Swift.Bool {
            get
        }
        /// Whether the descriptor describes a nullable type.
        /// Returns `true` if associated serializer can serialize/deserialize nullable elements of the described type.
        /// 
        /// Example:
        /// 
        /// ```
        /// @Serializable
        /// class User(val name: String, val alias: String?)
        /// 
        /// val userDescriptor = User.serializer().descriptor
        /// 
        /// userDescriptor.isNullable // Returns false
        /// userDescriptor.getElementDescriptor(0).isNullable // Returns false
        /// userDescriptor.getElementDescriptor(1).isNullable // Returns true
        /// ```
        var isNullable: Swift.Bool {
            get
        }
        /// The kind of the serialized form that determines **the shape** of the serialized data.
        /// Formats use serial kind to add and parse serializer-agnostic metadata to the result.
        /// 
        /// For example, JSON format wraps [classes][StructureKind.CLASS] and [StructureKind.MAP] into
        /// brackets, while ProtoBuf just serialize these types in separate ways.
        /// 
        /// Kind should be consistent with the implementation, for example, if it is a [primitive][PrimitiveKind],
        /// then its element count should be zero and vice versa.
        /// 
        /// Example of introspecting kinds:
        /// 
        /// ```
        /// @Serializable
        /// class User(val name: String)
        /// 
        /// val userDescriptor = User.serializer().descriptor
        /// 
        /// userDescriptor.kind // Returns StructureKind.CLASS
        /// userDescriptor.getElementDescriptor(0).kind // Returns PrimitiveKind.STRING
        /// ```
        var kind: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind {
            get
        }
        /// Serial name of the descriptor that identifies a pair of the associated serializer and target class.
        /// 
        /// For generated and default serializers, the serial name is equal to the corresponding class's fully qualified name
        /// or, if overridden, [SerialName].
        /// Custom serializers should provide a unique serial name that identifies both the serializable class and
        /// the serializer itself, ignoring type arguments if they are present, for example: `my.package.LongAsTrimmedString`.
        /// 
        /// Do not confuse with [getElementName], which returns property name:
        /// 
        /// ```
        /// package my.app
        /// 
        /// @Serializable
        /// class User(val name: String)
        /// 
        /// val userDescriptor = User.serializer().descriptor
        /// 
        /// userDescriptor.serialName // Returns "my.app.User"
        /// userDescriptor.getElementName(0) // Returns "name"
        /// ```
        var serialName: Swift.String {
            get
        }
        /// Returns serial annotations of the child element at the given [index].
        /// This method differs from `getElementDescriptor(index).annotations` by reporting only
        /// element-specific annotations:
        /// ```
        /// @Serializable
        /// @OnClassSerialAnnotation
        /// class Nested(...)
        /// 
        /// @Serializable
        /// class Outer(@OnPropertySerialAnnotation val nested: Nested)
        /// 
        /// val outerDescriptor = Outer.serializer().descriptor
        /// 
        /// outerDescriptor.getElementAnnotations(0) // Returns [@OnPropertySerialAnnotation]
        /// outerDescriptor.getElementDescriptor(0).annotations // Returns [@OnClassSerialAnnotation]
        /// ```
        /// Only annotations marked with [SerialInfo] are added to the resulting list.
        /// 
        /// - Throws:
        ///   - `IndexOutOfBoundsException`: for an illegal [index] values.
        ///   - `IllegalStateException`: if the current descriptor does not support children elements (e.g. is a primitive).
        func getElementAnnotations(
            index: Swift.Int32
        ) -> [any ExportedKotlinPackages.kotlin.Annotation]
        /// Retrieves the descriptor of the child element for the given [index].
        /// For the property of type `T` on the position `i`, `getElementDescriptor(i)` yields the same result
        /// as for `T.serializer().descriptor`, if the serializer for this property is not explicitly overridden
        /// with `@Serializable(with = ...`)`, [Polymorphic] or [Contextual].
        /// This method can be used to completely introspect the type that the current descriptor describes.
        /// 
        /// Example:
        /// ```
        /// @Serializable
        /// @OnClassSerialAnnotation
        /// class Nested(...)
        /// 
        /// @Serializable
        /// class Outer(val nested: Nested)
        /// 
        /// val outerDescriptor = Outer.serializer().descriptor
        /// 
        /// outerDescriptor.getElementDescriptor(0).serialName // Returns "Nested"
        /// outerDescriptor.getElementDescriptor(0).annotations // Returns [@OnClassSerialAnnotation]
        /// ```
        /// 
        /// - Throws:
        ///   - `IndexOutOfBoundsException`: for illegal [index] values.
        ///   - `IllegalStateException`: if the current descriptor does not support children elements (e.g. is a primitive).
        func getElementDescriptor(
            index: Swift.Int32
        ) -> any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
        /// Returns an index in the children list of the given element by its name or [CompositeDecoder.UNKNOWN_NAME]
        /// if there is no such element.
        /// The resulting index, if it is not [CompositeDecoder.UNKNOWN_NAME], is guaranteed to be usable with [getElementName].
        /// 
        /// Example:
        /// 
        /// ```
        /// @Serializable
        /// class User(val name: String, val alias: String?)
        /// 
        /// val userDescriptor = User.serializer().descriptor
        /// 
        /// userDescriptor.getElementIndex("name") // Returns 0
        /// userDescriptor.getElementIndex("alias") // Returns 1
        /// userDescriptor.getElementIndex("lastName") // Returns CompositeDecoder.UNKNOWN_NAME = -3
        /// ```
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: if the current descriptor does not support children elements (e.g. is a primitive)
        func getElementIndex(
            name: Swift.String
        ) -> Swift.Int32
        /// Returns a positional name of the child at the given [index].
        /// Positional name represents a corresponding property name in the class, associated with
        /// the current descriptor.
        /// 
        /// Do not confuse with [serialName], which returns class name:
        /// 
        /// ```
        /// package my.app
        /// 
        /// @Serializable
        /// class User(val name: String)
        /// 
        /// val userDescriptor = User.serializer().descriptor
        /// 
        /// userDescriptor.serialName // Returns "my.app.User"
        /// userDescriptor.getElementName(0) // Returns "name"
        /// ```
        /// 
        /// - Throws:
        ///   - `IndexOutOfBoundsException`: for an illegal [index] values.
        ///   - `IllegalStateException`: if the current descriptor does not support children elements (e.g. is a primitive)
        func getElementName(
            index: Swift.Int32
        ) -> Swift.String
        /// Whether the element at the given [index] is optional (can be absent in serialized form).
        /// For generated descriptors, all elements that have a corresponding default parameter value are
        /// marked as optional. Custom serializers can treat optional values in a serialization-specific manner
        /// without a default parameters constraint.
        /// 
        /// Example of optionality:
        /// ```
        /// @Serializable
        /// class Holder(
        ///     val a: Int, // isElementOptional(0) == false
        ///     val b: Int?, // isElementOptional(1) == false
        ///     val c: Int? = null, // isElementOptional(2) == true
        ///     val d: List<Int>, // isElementOptional(3) == false
        ///     val e: List<Int> = listOf(1), // isElementOptional(4) == true
        /// )
        /// ```
        /// Returns `false` for valid indices of collections, maps, and enums.
        /// 
        /// - Throws:
        ///   - `IndexOutOfBoundsException`: for an illegal [index] values.
        ///   - `IllegalStateException`: if the current descriptor does not support children elements (e.g. is a primitive).
        func isElementOptional(
            index: Swift.Int32
        ) -> Swift.Bool
    }
    @objc(_ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor)
    public protocol _SerialDescriptor {
    }
    public protocol __SerialDescriptor: KotlinRuntimeSupport._KotlinBridgeable {
    }
    /// Polymorphic kind represents a (bounded) polymorphic value, that is referred
    /// by some base class or interface, but its structure is defined by one of the possible implementations.
    /// Polymorphic kind is, by its definition, a union kind and is extracted to its own subtype to emphasize
    /// bounded and sealed polymorphism common property: not knowing the actual type statically and requiring
    /// formats to additionally encode it.
    @_spi(kotlinx$serialization$ExperimentalSerializationApi)
    open class PolymorphicKind: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind {
        /// Open polymorphic kind represents statically unknown type that is hidden behind a given base class or interface.
        /// [PolymorphicSerializer] can be used as an example of polymorphic serialization.
        /// 
        /// Due to security concerns and typical mistakes that arises from polymorphic serialization, by default
        /// `kotlinx.serialization` provides only bounded polymorphic serialization, forcing users to register all possible
        /// serializers for a given base class or interface.
        /// 
        /// To introspect descriptor of this kind (e.g. list possible subclasses), an instance of [SerializersModule] is required.
        /// See [capturedKClass] extension property for more details.
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        public final class OPEN: ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind {
            @_spi(kotlinx$serialization$ExperimentalSerializationApi)
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind.OPEN {
                @_spi(kotlinx$serialization$ExperimentalSerializationApi)
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind.OPEN.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_PolymorphicKind_OPEN_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            @_spi(kotlinx$serialization$ExperimentalSerializationApi)
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind_SealedType {
                .`open`(.init(self))
            }
        }
        /// Sealed kind represents Kotlin sealed classes, where all subclasses are known statically at the moment of declaration.
        /// [SealedClassSerializer] can be used as an example of sealed serialization.
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        public final class SEALED: ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind {
            @_spi(kotlinx$serialization$ExperimentalSerializationApi)
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind.SEALED {
                @_spi(kotlinx$serialization$ExperimentalSerializationApi)
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind.SEALED.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_PolymorphicKind_SEALED_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            @_spi(kotlinx$serialization$ExperimentalSerializationApi)
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind_SealedType {
                .sealed(.init(self))
            }
        }
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        public struct OPEN_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind.OPEN
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind.OPEN
            ) {
                self.value = value
            }
        }
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        public struct SEALED_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind.SEALED
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind.SEALED
            ) {
                self.value = value
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        open func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind_SealedType {
            switch self {
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind.OPEN: .`open`(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind.SEALED: .sealed(.init(value))
            default: fatalError("missing sealedType for \(self)")
            }
        }
        @_disfavoredOverload
        public final override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind_SealedType {
            .polymorphicKind(sealedType())
        }
    }
    /// Values of primitive kinds usually are represented as a single value.
    /// All default serializers for Kotlin [primitives types](https://kotlinlang.org/docs/tutorials/kotlin-for-py/primitive-data-types-and-their-limitations.html)
    /// and [String] have primitive kind.
    /// 
    /// ### Serializers interaction
    /// 
    /// Serialization formats typically handle these kinds by calling a corresponding primitive method on encoder or decoder.
    /// For example, if the following serializable class `class Color(val red: Byte, val green: Byte, val blue: Byte)` is represented by your serializer
    /// as a single [Int] value, a typical serializer will serialize its value in the following manner:
    /// ```
    /// val intValue = color.rgbToInt()
    /// encoder.encodeInt(intValue)
    /// ```
    /// and a corresponding [Decoder] counterpart.
    /// 
    /// ### Implementation note
    /// 
    /// Serial descriptors for primitive kinds are not expected to have any nested elements, thus its element count should be zero.
    /// If a class is represented as a primitive value, its corresponding serial name *should not* be equal to the corresponding primitive type name.
    /// For the `Color` example, represented as single [Int], its descriptor should have [INT] kind, zero elements and serial name **not equals**
    /// to `kotlin.Int`: `PrimitiveDescriptor("my.package.ColorAsInt", PrimitiveKind.INT)`
    open class PrimitiveKind: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind {
        /// Primitive kind that represents a boolean `true`/`false` value.
        /// Corresponding Kotlin primitive is [Boolean].
        /// Corresponding encoder and decoder methods are [Encoder.encodeBoolean] and [Decoder.decodeBoolean].
        public final class BOOLEAN: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.BOOLEAN {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.BOOLEAN.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_PrimitiveKind_BOOLEAN_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind_SealedType {
                .boolean(.init(self))
            }
        }
        /// Primitive kind that represents a single byte value.
        /// Corresponding Kotlin primitive is [Byte].
        /// Corresponding encoder and decoder methods are [Encoder.encodeByte] and [Decoder.decodeByte].
        public final class BYTE: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.BYTE {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.BYTE.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_PrimitiveKind_BYTE_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind_SealedType {
                .byte(.init(self))
            }
        }
        /// Primitive kind that represents a 16-bit unicode character value.
        /// Corresponding Kotlin primitive is [Char].
        /// Corresponding encoder and decoder methods are [Encoder.encodeChar] and [Decoder.decodeChar].
        public final class CHAR: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.CHAR {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.CHAR.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_PrimitiveKind_CHAR_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind_SealedType {
                .char(.init(self))
            }
        }
        /// Primitive kind that represents a 64-bit IEEE 754 floating point value.
        /// Corresponding Kotlin primitive is [Double].
        /// Corresponding encoder and decoder methods are [Encoder.encodeDouble] and [Decoder.decodeDouble].
        public final class DOUBLE: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.DOUBLE {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.DOUBLE.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_PrimitiveKind_DOUBLE_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind_SealedType {
                .double(.init(self))
            }
        }
        /// Primitive kind that represents a 32-bit IEEE 754 floating point value.
        /// Corresponding Kotlin primitive is [Float].
        /// Corresponding encoder and decoder methods are [Encoder.encodeFloat] and [Decoder.decodeFloat].
        public final class FLOAT: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.FLOAT {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.FLOAT.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_PrimitiveKind_FLOAT_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind_SealedType {
                .float(.init(self))
            }
        }
        /// Primitive kind that represents a 32-bit int value.
        /// Corresponding Kotlin primitive is [Int].
        /// Corresponding encoder and decoder methods are [Encoder.encodeInt] and [Decoder.decodeInt].
        public final class INT: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.INT {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.INT.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_PrimitiveKind_INT_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind_SealedType {
                .int(.init(self))
            }
        }
        /// Primitive kind that represents a 64-bit long value.
        /// Corresponding Kotlin primitive is [Long].
        /// Corresponding encoder and decoder methods are [Encoder.encodeLong] and [Decoder.decodeLong].
        public final class LONG: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.LONG {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.LONG.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_PrimitiveKind_LONG_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind_SealedType {
                .long(.init(self))
            }
        }
        /// Primitive kind that represents a 16-bit short value.
        /// Corresponding Kotlin primitive is [Short].
        /// Corresponding encoder and decoder methods are [Encoder.encodeShort] and [Decoder.decodeShort].
        public final class SHORT: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.SHORT {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.SHORT.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_PrimitiveKind_SHORT_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind_SealedType {
                .short(.init(self))
            }
        }
        /// Primitive kind that represents a string value.
        /// Corresponding Kotlin primitive is [String].
        /// Corresponding encoder and decoder methods are [Encoder.encodeString] and [Decoder.decodeString].
        public final class STRING: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.STRING {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.STRING.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_PrimitiveKind_STRING_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind_SealedType {
                .string(.init(self))
            }
        }
        public struct BOOLEAN_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.BOOLEAN
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.BOOLEAN
            ) {
                self.value = value
            }
        }
        public struct BYTE_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.BYTE
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.BYTE
            ) {
                self.value = value
            }
        }
        public struct CHAR_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.CHAR
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.CHAR
            ) {
                self.value = value
            }
        }
        public struct DOUBLE_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.DOUBLE
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.DOUBLE
            ) {
                self.value = value
            }
        }
        public struct FLOAT_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.FLOAT
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.FLOAT
            ) {
                self.value = value
            }
        }
        public struct INT_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.INT
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.INT
            ) {
                self.value = value
            }
        }
        public struct LONG_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.LONG
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.LONG
            ) {
                self.value = value
            }
        }
        public struct SHORT_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.SHORT
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.SHORT
            ) {
                self.value = value
            }
        }
        public struct STRING_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.STRING
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.STRING
            ) {
                self.value = value
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        open func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind_SealedType {
            switch self {
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.BOOLEAN: .boolean(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.BYTE: .byte(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.CHAR: .char(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.DOUBLE: .double(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.FLOAT: .float(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.INT: .int(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.LONG: .long(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.SHORT: .short(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind.STRING: .string(.init(value))
            default: fatalError("missing sealedType for \(self)")
            }
        }
        @_disfavoredOverload
        public final override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind_SealedType {
            .primitiveKind(sealedType())
        }
    }
    /// Serial kind is an intrinsic property of [SerialDescriptor] that indicates how
    /// the corresponding type is structurally represented by its serializer.
    /// 
    /// Kind is used by serialization formats to determine how exactly the given type
    /// should be serialized. For example, JSON format detects the kind of the value and,
    /// depending on that, may write it as a plain value for primitive kinds, open a
    /// curly brace '{' for class-like structures and square bracket '[' for list- and array- like structures.
    /// 
    /// Kinds are used both during serialization, to serialize a value properly and statically, and
    /// to introspect the type structure or build serialization schema.
    /// 
    /// Kind should match the structure of the serialized form, not the structure of the corresponding Kotlin class.
    /// Meaning that if serializable class `class IntPair(val left: Int, val right: Int)` is represented by the serializer
    /// as a single `Long` value, its descriptor should have [PrimitiveKind.LONG] without nested elements even though the class itself
    /// represents a structure with two primitive fields.
    open class SerialKind: KotlinRuntime.KotlinBase {
        /// Represents an "unknown" type that will be known only at the moment of the serialization.
        /// Effectively it defers the choice of the serializer to a moment of the serialization, and can
        /// be used for [contextual][Contextual] serialization.
        /// 
        /// To introspect descriptor of this kind, an instance of [SerializersModule] is required.
        /// See [capturedKClass] extension property for more details.
        /// However, if possible options are known statically (e.g. for sealed classes), they can be
        /// enumerated in child descriptors similarly to [ENUM].
        public final class CONTEXTUAL: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind.CONTEXTUAL {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind.CONTEXTUAL.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_SerialKind_CONTEXTUAL_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind_SealedType {
                .contextual(.init(self))
            }
        }
        /// Represents a Kotlin [Enum] with statically known values.
        /// All enum values should be enumerated in descriptor elements.
        /// Each element descriptor of a [Enum] kind represents an instance of a particular enum
        /// and has an [StructureKind.OBJECT] kind.
        /// Each [positional name][SerialDescriptor.getElementName] contains a corresponding enum element [name][Enum.name].
        /// 
        /// Corresponding encoder and decoder methods are [Encoder.encodeEnum] and [Decoder.decodeEnum].
        public final class ENUM: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind.ENUM {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind.ENUM.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_SerialKind_ENUM_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind_SealedType {
                .`enum`(.init(self))
            }
        }
        public struct CONTEXTUAL_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind.CONTEXTUAL
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind.CONTEXTUAL
            ) {
                self.value = value
            }
        }
        public struct ENUM_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind.ENUM
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind.ENUM
            ) {
                self.value = value
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        open func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind_SealedType {
            switch self {
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.PolymorphicKind: .polymorphicKind(value.sealedType())
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.PrimitiveKind: .primitiveKind(value.sealedType())
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind.CONTEXTUAL: .contextual(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind.ENUM: .`enum`(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind: .structureKind(value.sealedType())
            default: fatalError("missing sealedType for \(self)")
            }
        }
    }
    /// Structure kind represents values with composite structure of nested elements of depth and arbitrary number.
    /// We acknowledge following structured kinds:
    /// 
    /// ### Regular classes
    /// The most common case for serialization, that represents an arbitrary structure with fixed count of elements.
    /// When the regular Kotlin class is marked as [Serializable], its descriptor kind will be [CLASS].
    /// 
    /// ### Lists
    /// [LIST] represent a structure with potentially unknown in advance number of elements of the same type.
    /// All standard serializable [List] implementors and arrays are represented as [LIST] kind of the same type.
    /// 
    /// ### Maps
    /// [MAP] represent a structure with potentially unknown in advance number of key-value pairs of the same type.
    /// All standard serializable [Map] implementors are represented as [Map] kind of the same type.
    /// 
    /// ### Kotlin objects
    /// A singleton object defined with `object` keyword with an [OBJECT] kind.
    /// By default, objects are serialized as empty structures without any states and their identity is preserved
    /// across serialization within the same process, so you always have the same instance of the object.
    /// 
    /// ### Serializers interaction
    /// Serialization formats typically handle these kinds by marking structure start and end.
    /// E.g. the following serializable class `class IntHolder(myValue: Int)` of structure kind [CLASS] is handled by
    /// serializer as the following call sequence:
    /// ```
    /// val composite = encoder.beginStructure(descriptor) // Denotes the start of the structure
    /// composite.encodeIntElement(descriptor, index = 0, holder.myValue)
    /// composite.endStructure(descriptor) // Denotes the end of the structure
    /// ```
    /// and its corresponding [Decoder] counterpart.
    /// 
    /// ### Serial descriptor implementors note
    /// These kinds can be used not only for collection and regular classes.
    /// For example, provided serializer for [Map.Entry] represents it as [Map] type, so it is serialized
    /// as `{"actualKey": "actualValue"}` map directly instead of `{"key": "actualKey", "value": "actualValue"}`
    open class StructureKind: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind {
        /// Structure kind for regular classes with an arbitrary, but known statically, structure.
        /// Serializers typically encode classes with calls to [Encoder.beginStructure] and [CompositeEncoder.endStructure],
        /// writing the elements of the class between these calls.
        public final class CLASS: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.CLASS {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.CLASS.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_StructureKind_CLASS_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind_SealedType {
                .`class`(.init(self))
            }
        }
        /// Structure kind for lists and arrays of an arbitrary length.
        /// Serializers typically encode classes with calls to [Encoder.beginCollection] and [CompositeEncoder.endStructure],
        /// writing the elements of the list between these calls.
        /// Built-in list serializers treat elements as homogeneous, though application-specific serializers may impose
        /// application-specific restrictions on specific [LIST] types.
        /// 
        /// Example of such application-specific serialization may be class `class ListOfThreeElements() : List<Any>`,
        /// for which an author of the serializer knows that while it is `List<Any>`, in fact, is always has three elements
        /// of a known type (e.g. the first is always a string, the second one is always an int etc.)
        public final class LIST: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.LIST {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.LIST.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_StructureKind_LIST_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind_SealedType {
                .list(.init(self))
            }
        }
        /// Structure kind for maps of an arbitrary length.
        /// Serializers typically encode classes with calls to [Encoder.beginCollection] and [CompositeEncoder.endStructure],
        /// writing the elements of the map between these calls.
        /// 
        /// Built-in map serializers treat elements as homogeneous, though application-specific serializers may impose
        /// application-specific restrictions on specific [MAP] types.
        public final class MAP: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.MAP {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.MAP.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_StructureKind_MAP_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind_SealedType {
                .map(.init(self))
            }
        }
        /// Structure kind for singleton objects defined with `object` keyword.
        /// By default, objects are serialized as empty structures without any state and their identity is preserved
        /// across serialization within the same process, so you always have the same instance of the object.
        /// 
        /// Empty structure is represented as a call to [Encoder.beginStructure] with the following [CompositeEncoder.endStructure]
        /// without any intermediate encodings.
        public final class OBJECT: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind {
            public static var shared: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.OBJECT {
                get {
                    return ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.OBJECT.__createClassWrapper(externalRCRef: kotlinx_serialization_descriptors_StructureKind_OBJECT_get())
                }
            }
            private init() {
                fatalError()
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            public override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind_SealedType {
                .object(.init(self))
            }
        }
        public struct CLASS_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.CLASS
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.CLASS
            ) {
                self.value = value
            }
        }
        public struct LIST_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.LIST
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.LIST
            ) {
                self.value = value
            }
        }
        public struct MAP_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.MAP
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.MAP
            ) {
                self.value = value
            }
        }
        public struct OBJECT_SealedType: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.OBJECT
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.OBJECT
            ) {
                self.value = value
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        open func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind_SealedType {
            switch self {
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.CLASS: .`class`(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.LIST: .list(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.MAP: .map(.init(value))
            case let value as ExportedKotlinPackages.kotlinx.serialization.descriptors.StructureKind.OBJECT: .object(.init(value))
            default: fatalError("missing sealedType for \(self)")
            }
        }
        @_disfavoredOverload
        public final override func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind_SealedType {
            .structureKind(sealedType())
        }
    }
}
extension ExportedKotlinPackages.kotlinx.serialization.encoding {
    /// [CompositeDecoder] is a part of decoding process that is bound to a particular structured part of
    /// the serialized form, described by the serial descriptor passed to [Decoder.beginStructure].
    /// 
    /// Typically, for unordered data, [CompositeDecoder] is used by a serializer withing a [decodeElementIndex]-based
    /// loop that decodes all the required data one-by-one in any order and then terminates by calling [endStructure].
    /// Please refer to [decodeElementIndex] for example of such loop.
    /// 
    /// All `decode*` methods have `index` and `serialDescriptor` parameters with a strict semantics and constraints:
    /// * `descriptor` argument is always the same as one used in [Decoder.beginStructure].
    /// * `index` of the element being decoded. For [sequential][decodeSequentially] decoding, it is always a monotonic
    ///       sequence from `0` to `descriptor.elementsCount` and for indexing-loop it is always an index that [decodeElementIndex]
    ///       has returned from the last call.
    /// 
    /// The symmetric interface for the serialization process is [CompositeEncoder].
    /// 
    /// ### Not stable for inheritance
    /// 
    /// `CompositeDecoder` interface is not stable for inheritance in 3rd party libraries, as new methods
    /// might be added to this interface or contracts of the existing methods can be changed.
    public protocol CompositeDecoder: KotlinRuntime.KotlinBase, ExportedKotlinPackages.kotlinx.serialization.encoding._CompositeDecoder {
        /// Context of the current decoding process, including contextual and polymorphic serialization and,
        /// potentially, a format-specific configuration.
        var serializersModule: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule {
            get
        }
        /// Decodes a boolean value from the underlying input.
        /// The resulting value is associated with the [descriptor] element at the given [index].
        /// The element at the given index should have [PrimitiveKind.BOOLEAN] kind.
        func decodeBooleanElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32
        ) -> Swift.Bool
        /// Decodes a single byte value from the underlying input.
        /// The resulting value is associated with the [descriptor] element at the given [index].
        /// The element at the given index should have [PrimitiveKind.BYTE] kind.
        func decodeByteElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32
        ) -> Swift.Int8
        /// Decodes a 16-bit unicode character value from the underlying input.
        /// The resulting value is associated with the [descriptor] element at the given [index].
        /// The element at the given index should have [PrimitiveKind.CHAR] kind.
        func decodeCharElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32
        ) -> Swift.Unicode.UTF16.CodeUnit
        /// Method to decode collection size that may be called before the collection decoding.
        /// Collection type includes [Collection], [Map] and [Array] (including primitive arrays).
        /// Method can return `-1` if the size is not known in advance, though for [sequential decoding][decodeSequentially]
        /// knowing precise size is a mandatory requirement.
        func decodeCollectionSize(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
        ) -> Swift.Int32
        /// Decodes a 64-bit IEEE 754 floating point value from the underlying input.
        /// The resulting value is associated with the [descriptor] element at the given [index].
        /// The element at the given index should have [PrimitiveKind.DOUBLE] kind.
        func decodeDoubleElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32
        ) -> Swift.Double
        /// Decodes the index of the next element to be decoded.
        /// Index represents a position of the current element in the serial descriptor element that can be found
        /// with [SerialDescriptor.getElementIndex].
        /// 
        /// If this method returns non-negative index, the caller should call one of the `decode*Element` methods
        /// with a resulting index.
        /// Apart from positive values, this method can return [DECODE_DONE] to indicate that no more elements
        /// are left or [UNKNOWN_NAME] to indicate that symbol with an unknown name was encountered.
        /// 
        /// Example of usage:
        /// ```
        /// class MyPair(i: Int, d: Double)
        /// 
        /// object MyPairSerializer : KSerializer<MyPair> {
        ///     // ... other methods omitted
        /// 
        ///    fun deserialize(decoder: Decoder): MyPair {
        ///        val composite = decoder.beginStructure(descriptor)
        ///        var i: Int? = null
        ///        var d: Double? = null
        ///        while (true) {
        ///            when (val index = composite.decodeElementIndex(descriptor)) {
        ///                0 -> i = composite.decodeIntElement(descriptor, 0)
        ///                1 -> d = composite.decodeDoubleElement(descriptor, 1)
        ///                DECODE_DONE -> break // Input is over
        ///                else -> error("Unexpected index: $index)
        ///            }
        ///        }
        ///        composite.endStructure(descriptor)
        ///        require(i != null && d != null)
        ///        return MyPair(i, d)
        ///    }
        /// }
        /// ```
        /// This example is a rough equivalent of what serialization plugin generates for serializable pair class.
        /// 
        /// The need in such a loop comes from unstructured nature of most serialization formats.
        /// For example, JSON for the following input `{"d": 2.0, "i": 1}`, will first read `d` key with index `1`
        /// and only after `i` with the index `0`.
        /// 
        /// A potential implementation of this method for JSON format can be the following:
        /// ```
        /// fun decodeElementIndex(descriptor: SerialDescriptor): Int {
        ///     // Ignore arrays
        ///     val nextKey: String? = myStringJsonParser.nextKey()
        ///     if (nextKey == null) return DECODE_DONE
        ///     return descriptor.getElementIndex(nextKey) // getElementIndex can return UNKNOWN_NAME
        /// }
        /// ```
        /// 
        /// If [decodeSequentially] returns `true`, the caller might skip calling this method.
        func decodeElementIndex(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
        ) -> Swift.Int32
        /// Decodes a 32-bit IEEE 754 floating point value from the underlying input.
        /// The resulting value is associated with the [descriptor] element at the given [index].
        /// The element at the given index should have [PrimitiveKind.FLOAT] kind.
        func decodeFloatElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32
        ) -> Swift.Float
        /// Returns [Decoder] for decoding an underlying type of a value class in an inline manner.
        /// Serializable value class is described by the [child descriptor][SerialDescriptor.getElementDescriptor]
        /// of given [descriptor] at [index].
        /// 
        /// Namely, for the `@Serializable @JvmInline value class MyInt(val my: Int)`,
        /// and `@Serializable class MyData(val myInt: MyInt)` the following sequence is used:
        /// ```
        /// thisDecoder.decodeInlineElement(MyData.serializer().descriptor, 0).decodeInt()
        /// ```
        /// 
        /// This method provides an opportunity for the optimization to avoid boxing of a carried value
        /// and its invocation should be equivalent to the following:
        /// ```
        /// thisDecoder.decodeSerializableElement(MyData.serializer.descriptor, 0, MyInt.serializer())
        /// ```
        /// 
        /// Current decoder may return any other instance of [Decoder] class, depending on the provided descriptor.
        /// For example, when this function is called on `Json` decoder with descriptor that has
        /// `UInt.serializer().descriptor` at the given [index], the returned decoder is able
        /// to decode unsigned integers.
        /// 
        /// Note that this function returns [Decoder] instead of the [CompositeDecoder]
        /// because value classes always have the single property.
        /// Calling [Decoder.beginStructure] on returned instance leads to an unspecified behavior and, in general, is prohibited.
        /// 
        /// - See: `Decoder.decodeInline`
        /// - See: `SerialDescriptor.getElementDescriptor`
        func decodeInlineElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32
        ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
        /// Decodes a 32-bit integer value from the underlying input.
        /// The resulting value is associated with the [descriptor] element at the given [index].
        /// The element at the given index should have [PrimitiveKind.INT] kind.
        func decodeIntElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32
        ) -> Swift.Int32
        /// Decodes a 64-bit integer value from the underlying input.
        /// The resulting value is associated with the [descriptor] element at the given [index].
        /// The element at the given index should have [PrimitiveKind.LONG] kind.
        func decodeLongElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32
        ) -> Swift.Int64
        /// Decodes nullable value of the type [T] with the given [deserializer].
        /// 
        /// If value at given [index] was already decoded with previous [decodeSerializableElement] call with the same index,
        /// [previousValue] would contain a previously decoded value.
        /// This parameter can be used to aggregate multiple values of the given property to the only one.
        /// Implementation can safely ignore it and return a new value, efficiently using 'the last one wins' strategy,
        /// or apply format-specific aggregating strategies, e.g. appending scattered Protobuf lists to a single one.
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        func decodeNullableSerializableElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32,
            deserializer: any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy,
            previousValue: (any KotlinRuntimeSupport._KotlinBridgeable)?
        ) -> (any KotlinRuntimeSupport._KotlinBridgeable)?
        /// Checks whether the current decoder supports strictly ordered decoding of the data
        /// without calling to [decodeElementIndex].
        /// If the method returns `true`, the caller might skip [decodeElementIndex] calls
        /// and start invoking `decode*Element` directly, incrementing the index of the element one by one.
        /// This method can be called by serializers (either generated or user-defined) as a performance optimization,
        /// but there is no guarantee that the method will be ever called. Practically, it means that implementations
        /// that may benefit from sequential decoding should also support a regular [decodeElementIndex]-based decoding as well.
        /// 
        /// Example of usage:
        /// ```
        /// class MyPair(i: Int, d: Double)
        /// 
        /// object MyPairSerializer : KSerializer<MyPair> {
        ///     // ... other methods omitted
        /// 
        ///    fun deserialize(decoder: Decoder): MyPair {
        ///        val composite = decoder.beginStructure(descriptor)
        ///        if (composite.decodeSequentially()) {
        ///            val i = composite.decodeIntElement(descriptor, index = 0) // Mind the sequential indexing
        ///            val d = composite.decodeIntElement(descriptor, index = 1)
        ///            composite.endStructure(descriptor)
        ///            return MyPair(i, d)
        ///        } else {
        ///            // Fallback to `decodeElementIndex` loop, refer to its documentation for details
        ///        }
        ///    }
        /// }
        /// ```
        /// This example is a rough equivalent of what serialization plugin generates for serializable pair class.
        /// 
        /// Sequential decoding is a performance optimization for formats with strictly ordered schema,
        /// usually binary ones. Regular formats such as JSON or ProtoBuf cannot use this optimization,
        /// because e.g. in the latter example, the same data can be represented both as
        /// `{"i": 1, "d": 1.0}` and `{"d": 1.0, "i": 1}` (thus, unordered).
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        func decodeSequentially() -> Swift.Bool
        /// Decodes value of the type [T] with the given [deserializer].
        /// 
        /// Implementations of [CompositeDecoder] may use their format-specific deserializers
        /// for particular data types, e.g. handle [ByteArray] specifically if format is binary.
        /// 
        /// If value at given [index] was already decoded with previous [decodeSerializableElement] call with the same index,
        /// [previousValue] would contain a previously decoded value.
        /// This parameter can be used to aggregate multiple values of the given property to the only one.
        /// Implementation can safely ignore it and return a new value, effectively using 'the last one wins' strategy,
        /// or apply format-specific aggregating strategies, e.g. appending scattered Protobuf lists to a single one.
        func decodeSerializableElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32,
            deserializer: any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy,
            previousValue: (any KotlinRuntimeSupport._KotlinBridgeable)?
        ) -> (any KotlinRuntimeSupport._KotlinBridgeable)?
        /// Decodes a 16-bit short value from the underlying input.
        /// The resulting value is associated with the [descriptor] element at the given [index].
        /// The element at the given index should have [PrimitiveKind.SHORT] kind.
        func decodeShortElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32
        ) -> Swift.Int16
        /// Decodes a string value from the underlying input.
        /// The resulting value is associated with the [descriptor] element at the given [index].
        /// The element at the given index should have [PrimitiveKind.STRING] kind.
        func decodeStringElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32
        ) -> Swift.String
        /// Denotes the end of the structure associated with current decoder.
        /// For example, composite decoder of JSON format will expect (and parse)
        /// a closing bracket in the underlying input.
        func endStructure(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
        ) -> Swift.Void
    }
    /// [CompositeEncoder] is a part of encoding process that is bound to a particular structured part of
    /// the serialized form, described by the serial descriptor passed to [Encoder.beginStructure].
    /// 
    /// All `encode*` methods have `index` and `serialDescriptor` parameters with a strict semantics and constraints:
    /// * `descriptor` is always the same as one used in [Encoder.beginStructure]. While this parameter may seem redundant,
    ///       it is required for efficient serialization process to avoid excessive field spilling.
    ///       If you are writing your own format, you can safely ignore this parameter and use one used in `beginStructure`
    ///       for simplicity.
    /// * `index` of the element being encoded. This element at this index in the descriptor should be associated with
    ///       the one being written.
    /// 
    /// The symmetric interface for the deserialization process is [CompositeDecoder].
    /// 
    /// ### Not stable for inheritance
    /// 
    /// `CompositeEncoder` interface is not stable for inheritance in 3rd party libraries, as new methods
    /// might be added to this interface or contracts of the existing methods can be changed.
    public protocol CompositeEncoder: KotlinRuntime.KotlinBase, ExportedKotlinPackages.kotlinx.serialization.encoding._CompositeEncoder {
        /// Context of the current serialization process, including contextual and polymorphic serialization and,
        /// potentially, a format-specific configuration.
        var serializersModule: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule {
            get
        }
        /// Encodes a boolean [value] associated with an element at the given [index] in [serial descriptor][descriptor].
        /// The element at the given [index] should have [PrimitiveKind.BOOLEAN] kind.
        func encodeBooleanElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32,
            value: Swift.Bool
        ) -> Swift.Void
        /// Encodes a single byte [value] associated with an element at the given [index] in [serial descriptor][descriptor].
        /// The element at the given [index] should have [PrimitiveKind.BYTE] kind.
        func encodeByteElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32,
            value: Swift.Int8
        ) -> Swift.Void
        /// Encodes a 16-bit unicode character [value] associated with an element at the given [index] in [serial descriptor][descriptor].
        /// The element at the given [index] should have [PrimitiveKind.CHAR] kind.
        func encodeCharElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32,
            value: Swift.Unicode.UTF16.CodeUnit
        ) -> Swift.Void
        /// Encodes a 64-bit IEEE 754 floating point [value] associated with an element
        /// at the given [index] in [serial descriptor][descriptor].
        /// The element at the given [index] should have [PrimitiveKind.DOUBLE] kind.
        func encodeDoubleElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32,
            value: Swift.Double
        ) -> Swift.Void
        /// Encodes a 32-bit IEEE 754 floating point [value] associated with an element
        /// at the given [index] in [serial descriptor][descriptor].
        /// The element at the given [index] should have [PrimitiveKind.FLOAT] kind.
        func encodeFloatElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32,
            value: Swift.Float
        ) -> Swift.Void
        /// Returns [Encoder] for decoding an underlying type of a value class in an inline manner.
        /// Serializable value class is described by the [child descriptor][SerialDescriptor.getElementDescriptor]
        /// of given [descriptor] at [index].
        /// 
        /// Namely, for the `@Serializable @JvmInline value class MyInt(val my: Int)`,
        /// and `@Serializable class MyData(val myInt: MyInt)` the following sequence is used:
        /// ```
        /// thisEncoder.encodeInlineElement(MyData.serializer.descriptor, 0).encodeInt(my)
        /// ```
        /// 
        /// This method provides an opportunity for the optimization to avoid boxing of a carried value
        /// and its invocation should be equivalent to the following:
        /// ```
        /// thisEncoder.encodeSerializableElement(MyData.serializer.descriptor, 0, MyInt.serializer(), myInt)
        /// ```
        /// 
        /// Current encoder may return any other instance of [Encoder] class, depending on provided descriptor.
        /// For example, when this function is called on Json encoder with descriptor that has
        /// `UInt.serializer().descriptor` at the given [index], the returned encoder is able
        /// to encode unsigned integers.
        /// 
        /// Note that this function returns [Encoder] instead of the [CompositeEncoder]
        /// because value classes always have the single property.
        /// Calling [Encoder.beginStructure] on returned instance leads to an unspecified behavior and, in general, is prohibited.
        /// 
        /// - See: `Encoder.encodeInline`
        /// - See: `SerialDescriptor.getElementDescriptor`
        func encodeInlineElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32
        ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
        /// Encodes a 32-bit integer [value] associated with an element at the given [index] in [serial descriptor][descriptor].
        /// The element at the given [index] should have [PrimitiveKind.INT] kind.
        func encodeIntElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32,
            value: Swift.Int32
        ) -> Swift.Void
        /// Encodes a 64-bit integer [value] associated with an element at the given [index] in [serial descriptor][descriptor].
        /// The element at the given [index] should have [PrimitiveKind.LONG] kind.
        func encodeLongElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32,
            value: Swift.Int64
        ) -> Swift.Void
        /// Delegates nullable [value] encoding of the type [T] to the given [serializer].
        /// [value] is associated with an element at the given [index] in [serial descriptor][descriptor].
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        func encodeNullableSerializableElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32,
            serializer: any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy,
            value: (any KotlinRuntimeSupport._KotlinBridgeable)?
        ) -> Swift.Void
        /// Delegates [value] encoding of the type [T] to the given [serializer].
        /// [value] is associated with an element at the given [index] in [serial descriptor][descriptor].
        func encodeSerializableElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32,
            serializer: any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy,
            value: (any KotlinRuntimeSupport._KotlinBridgeable)?
        ) -> Swift.Void
        /// Encodes a 16-bit short [value] associated with an element at the given [index] in [serial descriptor][descriptor].
        /// The element at the given [index] should have [PrimitiveKind.SHORT] kind.
        func encodeShortElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32,
            value: Swift.Int16
        ) -> Swift.Void
        /// Encodes a string [value] associated with an element at the given [index] in [serial descriptor][descriptor].
        /// The element at the given [index] should have [PrimitiveKind.STRING] kind.
        func encodeStringElement(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32,
            value: Swift.String
        ) -> Swift.Void
        /// Denotes the end of the structure associated with current encoder.
        /// For example, composite encoder of JSON format will write
        /// a closing bracket in the underlying input and reduce the number of nesting for pretty printing.
        func endStructure(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
        ) -> Swift.Void
        /// Whether the format should encode values that are equal to the default values.
        /// This method is used by plugin-generated serializers for properties with default values:
        /// ```
        /// @Serializable
        /// class WithDefault(val int: Int = 42)
        /// // serialize method
        /// if (value.int != 42 || output.shouldEncodeElementDefault(serialDesc, 0)) {
        ///    encoder.encodeIntElement(serialDesc, 0, value.int);
        /// }
        /// ```
        /// 
        /// This method is never invoked for properties annotated with [EncodeDefault].
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        func shouldEncodeElementDefault(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32
        ) -> Swift.Bool
    }
    /// Decoder is a core deserialization primitive that encapsulates the knowledge of the underlying
    /// format and an underlying storage, exposing only structural methods to the deserializer, making it completely
    /// format-agnostic. Deserialization process takes a decoder and asks him for a sequence of primitive elements,
    /// defined by a deserializer serial form, while decoder knows how to retrieve these primitive elements from an actual format
    /// representations.
    /// 
    /// Decoder provides high-level API that operates with basic primitive types, collections
    /// and nested structures. Internally, the decoder represents input storage, and operates with its state
    /// and lower level format-specific details.
    /// 
    /// To be more specific, serialization asks a decoder for a sequence of "give me an int, give me
    /// a double, give me a list of strings and give me another object that is a nested int", while decoding
    /// transforms this sequence into a format-specific commands such as "parse the part of the string until the next quotation mark
    /// as an int to retrieve an int, parse everything within the next curly braces to retrieve elements of a nested object etc."
    /// 
    /// The symmetric interface for the serialization process is [Encoder].
    /// 
    /// ### Deserialization. Primitives
    /// 
    /// If a class is represented as a single [primitive][PrimitiveKind] value in its serialized form,
    /// then one of the `decode*` methods (e.g. [decodeInt]) can be used directly.
    /// 
    /// ### Deserialization. Structured types
    /// 
    /// If a class is represented as a structure or has multiple values in its serialized form,
    /// `decode*` methods are not that helpful, because format may not require a strict order of data
    /// (e.g. JSON or XML), do not allow working with collection types or establish structure boundaries.
    /// All these capabilities are delegated to the [CompositeDecoder] interface with a more specific API surface.
    /// To denote a structure start, [beginStructure] should be used.
    /// ```
    /// // Denote the structure start,
    /// val composite = decoder.beginStructure(descriptor)
    /// // Decode all elements within the structure using 'composite'
    /// ...
    /// // Denote the structure end
    /// composite.endStructure(descriptor)
    /// ```
    /// 
    /// E.g. if the decoder belongs to JSON format, then [beginStructure] will parse an opening bracket
    /// (`{` or `[`, depending on the descriptor kind), returning the [CompositeDecoder] that is aware of colon separator,
    /// that should be read after each key-value pair, whilst [CompositeDecoder.endStructure] will parse a closing bracket.
    /// 
    /// ### Exception guarantees
    /// 
    /// For the regular exceptions, such as invalid input, missing control symbols or attributes, and unknown symbols,
    /// [SerializationException] can be thrown by any decoder methods. It is recommended to declare a format-specific
    /// subclass of [SerializationException] and throw it.
    /// 
    /// ### Exception safety
    /// 
    /// In general, catching [SerializationException] from any of `decode*` methods is not allowed and produces unspecified behavior.
    /// After thrown exception, the current decoder is left in an arbitrary state, no longer suitable for further decoding.
    /// 
    /// ### Format encapsulation
    /// 
    /// For example, for the following deserializer:
    /// ```
    /// class StringHolder(val stringValue: String)
    /// 
    /// object StringPairDeserializer : DeserializationStrategy<StringHolder> {
    ///    override val descriptor = ...
    /// 
    ///    override fun deserializer(decoder: Decoder): StringHolder {
    ///        // Denotes start of the structure, StringHolder is not a "plain" data type
    ///        val composite = decoder.beginStructure(descriptor)
    ///        if (composite.decodeElementIndex(descriptor) != 0)
    ///            throw MissingFieldException("Field 'stringValue' is missing")
    ///        // Decode the nested string value
    ///        val value = composite.decodeStringElement(descriptor, index = 0)
    ///        // Denotes end of the structure
    ///        composite.endStructure(descriptor)
    ///    }
    /// }
    /// ```
    /// 
    /// This deserializer does not know anything about the underlying data and will work with any properly-implemented decoder.
    /// JSON, for example, parses an opening bracket `{` during the `beginStructure` call, checks that the next key
    /// after this bracket is `stringValue` (using the descriptor), returns the value after the colon as string value
    /// and parses closing bracket `}` during the `endStructure`.
    /// XML would do roughly the same, but with different separators and parsing structures, while ProtoBuf
    /// machinery could be completely different.
    /// In any case, all these parsing details are encapsulated by a decoder.
    /// 
    /// ### Decoder implementation
    /// 
    /// While being strictly typed, an underlying format can transform actual types in the way it wants.
    /// For example, a format can support only string types and encode/decode all primitives in a string form:
    /// ```
    /// StringFormatDecoder : Decoder {
    /// 
    ///     ...
    ///     override fun decodeDouble(): Double = decodeString().toDouble()
    ///     override fun decodeInt(): Int = decodeString().toInt()
    ///     ...
    /// }
    /// ```
    /// 
    /// ### Not stable for inheritance
    /// 
    /// `Decoder` interface is not stable for inheritance in 3rd-party libraries, as new methods
    /// might be added to this interface or contracts of the existing methods can be changed.
    public protocol Decoder: KotlinRuntime.KotlinBase, ExportedKotlinPackages.kotlinx.serialization.encoding._Decoder {
        /// Context of the current serialization process, including contextual and polymorphic serialization and,
        /// potentially, a format-specific configuration.
        var serializersModule: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule {
            get
        }
        /// Decodes the beginning of the nested structure in a serialized form
        /// and returns [CompositeDecoder] responsible for decoding this very structure.
        /// 
        /// Typically, classes, collections and maps are represented as a nested structure in a serialized form.
        /// E.g. the following JSON
        /// ```
        /// {
        ///     "a": 2,
        ///     "b": { "nested": "c" }
        ///     "c": [1, 2, 3],
        ///     "d": null
        /// }
        /// ```
        /// has three nested structures: the very beginning of the data, "b" value and "c" value.
        func beginStructure(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
        ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
        /// Decodes a boolean value.
        /// Corresponding kind is [PrimitiveKind.BOOLEAN].
        func decodeBoolean() -> Swift.Bool
        /// Decodes a single byte value.
        /// Corresponding kind is [PrimitiveKind.BYTE].
        func decodeByte() -> Swift.Int8
        /// Decodes a 16-bit unicode character value.
        /// Corresponding kind is [PrimitiveKind.CHAR].
        func decodeChar() -> Swift.Unicode.UTF16.CodeUnit
        /// Decodes a 64-bit IEEE 754 floating point value.
        /// Corresponding kind is [PrimitiveKind.DOUBLE].
        func decodeDouble() -> Swift.Double
        /// Decodes a enum value and returns its index in [enumDescriptor] elements collection.
        /// Corresponding kind is [SerialKind.ENUM].
        /// 
        /// E.g. for the enum `enum class Letters { A, B, C, D }` and
        /// underlying input "C", [decodeEnum] method should return `2` as a result.
        /// 
        /// This method does not imply any restrictions on the input format,
        /// the format is free to store the enum by its name, index, ordinal or any other enum representation.
        func decodeEnum(
            enumDescriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
        ) -> Swift.Int32
        /// Decodes a 32-bit IEEE 754 floating point value.
        /// Corresponding kind is [PrimitiveKind.FLOAT].
        func decodeFloat() -> Swift.Float
        /// Returns [Decoder] for decoding an underlying type of a value class in an inline manner.
        /// [descriptor] describes a target value class.
        /// 
        /// Namely, for the `@Serializable @JvmInline value class MyInt(val my: Int)`, the following sequence is used:
        /// ```
        /// thisDecoder.decodeInline(MyInt.serializer().descriptor).decodeInt()
        /// ```
        /// 
        /// Current decoder may return any other instance of [Decoder] class, depending on the provided [descriptor].
        /// For example, when this function is called on `Json` decoder with
        /// `UInt.serializer().descriptor`, the returned decoder is able to decode unsigned integers.
        /// 
        /// Note that this function returns [Decoder] instead of the [CompositeDecoder]
        /// because value classes always have the single property.
        /// 
        /// Calling [Decoder.beginStructure] on returned instance leads to an unspecified behavior and, in general, is prohibited.
        func decodeInline(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
        ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
        /// Decodes a 32-bit integer value.
        /// Corresponding kind is [PrimitiveKind.INT].
        func decodeInt() -> Swift.Int32
        /// Decodes a 64-bit integer value.
        /// Corresponding kind is [PrimitiveKind.LONG].
        func decodeLong() -> Swift.Int64
        /// Returns `true` if the current value in decoder is not null, false otherwise.
        /// This method is usually used to decode potentially nullable data:
        /// ```
        /// // Could be String? deserialize() method
        /// public fun deserialize(decoder: Decoder): String? {
        ///     if (decoder.decodeNotNullMark()) {
        ///         return decoder.decodeString()
        ///     } else {
        ///         return decoder.decodeNull()
        ///     }
        /// }
        /// ```
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        func decodeNotNullMark() -> Swift.Bool
        /// Decodes the `null` value and returns it.
        /// 
        /// It is expected that `decodeNotNullMark` was called
        /// prior to `decodeNull` invocation and the case when it returned `true` was handled.
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        func decodeNull() -> Swift.Never?
        /// Decodes the nullable value of type [T] by delegating the decoding process to the given [deserializer].
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        func decodeNullableSerializableValue(
            deserializer: any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy
        ) -> (any KotlinRuntimeSupport._KotlinBridgeable)?
        /// Decodes the value of type [T] by delegating the decoding process to the given [deserializer].
        /// For example, `decodeInt` call is equivalent to delegating integer decoding to [Int.serializer][Int.Companion.serializer]:
        /// `decodeSerializableValue(Int.serializer())`
        func decodeSerializableValue(
            deserializer: any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy
        ) -> (any KotlinRuntimeSupport._KotlinBridgeable)?
        /// Decodes a 16-bit short value.
        /// Corresponding kind is [PrimitiveKind.SHORT].
        func decodeShort() -> Swift.Int16
        /// Decodes a string value.
        /// Corresponding kind is [PrimitiveKind.STRING].
        func decodeString() -> Swift.String
    }
    /// Encoder is a core serialization primitive that encapsulates the knowledge of the underlying
    /// format and its storage, exposing only structural methods to the serializer, making it completely
    /// format-agnostic. Serialization process transforms a single value into the sequence of its
    /// primitive elements, also called its serial form, while encoding transforms these primitive elements into an actual
    /// format representation: JSON string, ProtoBuf ByteArray, in-memory map representation etc.
    /// 
    /// Encoder provides high-level API that operates with basic primitive types, collections
    /// and nested structures. Internally, encoder represents output storage and operates with its state
    /// and lower level format-specific details.
    /// 
    /// To be more specific, serialization transforms a value into a sequence of "here is an int, here is
    /// a double, here a list of strings and here is another object that is a nested int", while encoding
    /// transforms this sequence into a format-specific commands such as "insert opening curly bracket
    /// for a nested object start, insert a name of the value, and the value separated with colon for an int etc."
    /// 
    /// The symmetric interface for the deserialization process is [Decoder].
    /// 
    /// ### Serialization. Primitives
    /// 
    /// If a class is represented as a single [primitive][PrimitiveKind] value in its serialized form,
    /// then one of the `encode*` methods (e.g. [encodeInt]) can be used directly.
    /// 
    /// ### Serialization. Structured types.
    /// 
    /// If a class is represented as a structure or has multiple values in its serialized form,
    /// `encode*` methods are not that helpful, because they do not allow working with collection types or establish structure boundaries.
    /// All these capabilities are delegated to the [CompositeEncoder] interface with a more specific API surface.
    /// To denote a structure start, [beginStructure] should be used.
    /// ```
    /// // Denote the structure start,
    /// val composite = encoder.beginStructure(descriptor)
    /// // Encoding all elements within the structure using 'composite'
    /// ...
    /// // Denote the structure end
    /// composite.endStructure(descriptor)
    /// ```
    /// 
    /// E.g. if the encoder belongs to JSON format, then [beginStructure] will write an opening bracket
    /// (`{` or `[`, depending on the descriptor kind), returning the [CompositeEncoder] that is aware of colon separator,
    /// that should be appended between each key-value pair, whilst [CompositeEncoder.endStructure] will write a closing bracket.
    /// 
    /// ### Exception guarantees
    /// 
    /// For the regular exceptions, such as invalid input, conflicting serial names,
    /// [SerializationException] can be thrown by any encoder methods.
    /// It is recommended to declare a format-specific subclass of [SerializationException] and throw it.
    /// 
    /// ### Exception safety
    /// 
    /// In general, catching [SerializationException] from any of `encode*` methods is not allowed and produces unspecified behaviour.
    /// After thrown exception, the current encoder is left in an arbitrary state, no longer suitable for further encoding.
    /// 
    /// ### Format encapsulation
    /// 
    /// For example, for the following serializer:
    /// ```
    /// class StringHolder(val stringValue: String)
    /// 
    /// object StringPairDeserializer : SerializationStrategy<StringHolder> {
    ///    override val descriptor = ...
    /// 
    ///    override fun serializer(encoder: Encoder, value: StringHolder) {
    ///        // Denotes start of the structure, StringHolder is not a "plain" data type
    ///        val composite = encoder.beginStructure(descriptor)
    ///        // Encode the nested string value
    ///        composite.encodeStringElement(descriptor, index = 0)
    ///        // Denotes end of the structure
    ///        composite.endStructure(descriptor)
    ///    }
    /// }
    /// ```
    /// 
    /// This serializer does not know anything about the underlying storage and will work with any properly-implemented encoder.
    /// JSON, for example, writes an opening bracket `{` during the `beginStructure` call, writes `stringValue` key along
    /// with its value in `encodeStringElement` and writes the closing bracket `}` during the `endStructure`.
    /// XML would do roughly the same, but with different separators and structures, while ProtoBuf
    /// machinery could be completely different.
    /// In any case, all these parsing details are encapsulated by an encoder.
    /// 
    /// ### Encoder implementation.
    /// 
    /// While being strictly typed, an underlying format can transform actual types in the way it wants.
    /// For example, a format can support only string types and encode/decode all primitives in a string form:
    /// ```
    /// StringFormatEncoder : Encoder {
    /// 
    ///     ...
    ///     override fun encodeDouble(value: Double) = encodeString(value.toString())
    ///     override fun encodeInt(value: Int) = encodeString(value.toString())
    ///     ...
    /// }
    /// ```
    /// 
    /// ### Not stable for inheritance
    /// 
    /// `Encoder` interface is not stable for inheritance in 3rd party libraries, as new methods
    /// might be added to this interface or contracts of the existing methods can be changed.
    public protocol Encoder: KotlinRuntime.KotlinBase, ExportedKotlinPackages.kotlinx.serialization.encoding._Encoder {
        /// Context of the current serialization process, including contextual and polymorphic serialization and,
        /// potentially, a format-specific configuration.
        var serializersModule: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule {
            get
        }
        /// Encodes the beginning of the collection with size [collectionSize] and the given serializer of its type parameters.
        /// This method has to be implemented only if you need to know collection size in advance, otherwise, [beginStructure] can be used.
        func beginCollection(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            collectionSize: Swift.Int32
        ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
        /// Encodes the beginning of the nested structure in a serialized form
        /// and returns [CompositeDecoder] responsible for encoding this very structure.
        /// E.g the hierarchy:
        /// ```
        /// class StringHolder(val stringValue: String)
        /// class Holder(val stringHolder: StringHolder)
        /// ```
        /// 
        /// with the following serialized form in JSON:
        /// ```
        /// {
        ///   "stringHolder" : { "stringValue": "value" }
        /// }
        /// ```
        /// 
        /// will be roughly represented as the following sequence of calls:
        /// ```
        /// // Holder serializer
        /// fun serialize(encoder: Encoder, value: Holder) {
        ///     val composite = encoder.beginStructure(descriptor) // the very first opening bracket '{'
        ///     composite.encodeSerializableElement(descriptor, 0, value.stringHolder) // Serialize nested StringHolder
        ///     composite.endStructure(descriptor) // The very last closing bracket
        /// }
        /// 
        /// // StringHolder serializer
        /// fun serialize(encoder: Encoder, value: StringHolder) {
        ///     val composite = encoder.beginStructure(descriptor) // One more '{' when the key "stringHolder" is already written
        ///     composite.encodeStringElement(descriptor, 0, value.stringValue) // Serialize actual value
        ///     composite.endStructure(descriptor) // Closing bracket
        /// }
        /// ```
        func beginStructure(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
        ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
        /// Encodes a boolean value.
        /// Corresponding kind is [PrimitiveKind.BOOLEAN].
        func encodeBoolean(
            value: Swift.Bool
        ) -> Swift.Void
        /// Encodes a single byte value.
        /// Corresponding kind is [PrimitiveKind.BYTE].
        func encodeByte(
            value: Swift.Int8
        ) -> Swift.Void
        /// Encodes a 16-bit unicode character value.
        /// Corresponding kind is [PrimitiveKind.CHAR].
        func encodeChar(
            value: Swift.Unicode.UTF16.CodeUnit
        ) -> Swift.Void
        /// Encodes a 64-bit IEEE 754 floating point value.
        /// Corresponding kind is [PrimitiveKind.DOUBLE].
        func encodeDouble(
            value: Swift.Double
        ) -> Swift.Void
        /// Encodes a enum value that is stored at the [index] in [enumDescriptor] elements collection.
        /// Corresponding kind is [SerialKind.ENUM].
        /// 
        /// E.g. for the enum `enum class Letters { A, B, C, D }` and
        /// serializable value "C", [encodeEnum] method should be called with `2` as am index.
        /// 
        /// This method does not imply any restrictions on the output format,
        /// the format is free to store the enum by its name, index, ordinal or any other
        func encodeEnum(
            enumDescriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor,
            index: Swift.Int32
        ) -> Swift.Void
        /// Encodes a 32-bit IEEE 754 floating point value.
        /// Corresponding kind is [PrimitiveKind.FLOAT].
        func encodeFloat(
            value: Swift.Float
        ) -> Swift.Void
        /// Returns [Encoder] for encoding an underlying type of a value class in an inline manner.
        /// [descriptor] describes a serializable value class.
        /// 
        /// Namely, for the `@Serializable @JvmInline value class MyInt(val my: Int)`,
        /// the following sequence is used:
        /// ```
        /// thisEncoder.encodeInline(MyInt.serializer().descriptor).encodeInt(my)
        /// ```
        /// 
        /// Current encoder may return any other instance of [Encoder] class, depending on the provided [descriptor].
        /// For example, when this function is called on Json encoder with `UInt.serializer().descriptor`, the returned encoder is able
        /// to encode unsigned integers.
        /// 
        /// Note that this function returns [Encoder] instead of the [CompositeEncoder]
        /// because value classes always have the single property.
        /// Calling [Encoder.beginStructure] on returned instance leads to an unspecified behavior and, in general, is prohibited.
        func encodeInline(
            descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
        ) -> any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
        /// Encodes a 32-bit integer value.
        /// Corresponding kind is [PrimitiveKind.INT].
        func encodeInt(
            value: Swift.Int32
        ) -> Swift.Void
        /// Encodes a 64-bit integer value.
        /// Corresponding kind is [PrimitiveKind.LONG].
        func encodeLong(
            value: Swift.Int64
        ) -> Swift.Void
        /// Notifies the encoder that value of a nullable type that is
        /// being serialized is not null. It should be called before writing a non-null value
        /// of nullable type:
        /// ```
        /// // Could be String? serialize method
        /// if (value != null) {
        ///     encoder.encodeNotNullMark()
        ///     encoder.encodeStringValue(value)
        /// } else {
        ///     encoder.encodeNull()
        /// }
        /// ```
        /// 
        /// This method has a use in highly-performant binary formats and can
        /// be safely ignore by most of the regular formats.
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        func encodeNotNullMark() -> Swift.Void
        /// Encodes `null` value.
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        func encodeNull() -> Swift.Void
        /// Encodes the nullable [value] of type [T] by delegating the encoding process to the given [serializer].
        @_spi(kotlinx$serialization$ExperimentalSerializationApi)
        func encodeNullableSerializableValue(
            serializer: any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy,
            value: (any KotlinRuntimeSupport._KotlinBridgeable)?
        ) -> Swift.Void
        /// Encodes the [value] of type [T] by delegating the encoding process to the given [serializer].
        /// For example, `encodeInt` call is equivalent to delegating integer encoding to [Int.serializer][Int.Companion.serializer]:
        /// `encodeSerializableValue(Int.serializer())`
        func encodeSerializableValue(
            serializer: any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy,
            value: (any KotlinRuntimeSupport._KotlinBridgeable)?
        ) -> Swift.Void
        /// Encodes a 16-bit short value.
        /// Corresponding kind is [PrimitiveKind.SHORT].
        func encodeShort(
            value: Swift.Int16
        ) -> Swift.Void
        /// Encodes a string value.
        /// Corresponding kind is [PrimitiveKind.STRING].
        func encodeString(
            value: Swift.String
        ) -> Swift.Void
    }
    @objc(_ExportedKotlinPackages_kotlinx_serialization_encoding_CompositeDecoder)
    public protocol _CompositeDecoder {
    }
    @objc(_ExportedKotlinPackages_kotlinx_serialization_encoding_CompositeEncoder)
    public protocol _CompositeEncoder {
    }
    @objc(_ExportedKotlinPackages_kotlinx_serialization_encoding_Decoder)
    public protocol _Decoder {
    }
    @objc(_ExportedKotlinPackages_kotlinx_serialization_encoding_Encoder)
    public protocol _Encoder {
    }
    public protocol __CompositeDecoder: KotlinRuntimeSupport._KotlinBridgeable {
    }
    public protocol __CompositeEncoder: KotlinRuntimeSupport._KotlinBridgeable {
    }
    public protocol __Decoder: KotlinRuntimeSupport._KotlinBridgeable {
    }
    public protocol __Encoder: KotlinRuntimeSupport._KotlinBridgeable {
    }
}
extension ExportedKotlinPackages.kotlinx.serialization.modules {
    public enum SerializersModule_SealedType: KotlinRuntimeSupport.SealedType {
        case unknown(ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule_SealedType.Unknown)
        public struct Unknown: KotlinRuntimeSupport.SealedType {
            public let value: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule
            init(
                _ value: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule
            ) {
                self.value = value
            }
        }
        public var value: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule {
            get {
                switch self {
                case let .unknown(type): type.value
                }
            }
        }
    }
    /// [SerializersModuleCollector] can introspect and accumulate content of any [SerializersModule] via [SerializersModule.dumpTo],
    /// using a visitor-like pattern: [contextual] and [polymorphic] functions are invoked for each registered serializer.
    public protocol SerializersModuleCollector: KotlinRuntime.KotlinBase, ExportedKotlinPackages.kotlinx.serialization.modules._SerializersModuleCollector {
    }
    @objc(_ExportedKotlinPackages_kotlinx_serialization_modules_SerializersModuleCollector)
    public protocol _SerializersModuleCollector {
    }
    public protocol __SerializersModuleCollector: KotlinRuntimeSupport._KotlinBridgeable {
    }
    /// [SerializersModule] is a collection of serializers used by [ContextualSerializer] and [PolymorphicSerializer]
    /// to override or provide serializers at the runtime, whereas at the compile-time they provided by the serialization plugin.
    /// It can be considered as a map where serializers can be found using their statically known KClasses.
    /// 
    /// To enable runtime serializers resolution, one of the special annotations must be used on target types
    /// ([Polymorphic] or [Contextual]), and a serial module with serializers should be used during construction of [SerialFormat].
    /// 
    /// Serializers module can be built with `SerializersModule {}` builder function.
    /// Empty module can be obtained with `EmptySerializersModule()` factory function.
    /// 
    /// - See: `Contextual`
    /// - See: `Polymorphic`
    open class SerializersModule: KotlinRuntime.KotlinBase {
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// Copies contents of this module to the given [collector].
        open func dumpTo(
            collector: any ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModuleCollector
        ) -> Swift.Void {
            if Self.self == ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule.self {
                return { kotlinx_serialization_modules_SerializersModule_dumpTo__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_modules_SerializersModuleCollector__(self.__externalRCRef(), collector.__externalRCRef()); return () }()
            } else {
                fatalError("Cannot invoke the inherited implementation of abstract member 'ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule.dumpTo': a Swift subclass must override it and must not call super.")
            }
        }
        /// Returns a contextual serializer associated with a given [kClass].
        /// If given class has generic parameters and module has provider for [kClass],
        /// [typeArgumentsSerializers] are used to create serializer.
        /// This method is used in context-sensitive operations on a property marked with [Contextual] by a [ContextualSerializer].
        /// 
        /// - See: `SerializersModuleBuilder.contextual`
        @available(*, unavailable, message: "Declaration uses unsupported types")
        open func getContextual(
            kClass: Swift.Never,
            typeArgumentsSerializers: [any ExportedKotlinPackages.kotlinx.serialization.KSerializer]
        ) -> (any ExportedKotlinPackages.kotlinx.serialization.KSerializer)? {
            fatalError()
        }
        /// Returns a polymorphic deserializer registered for a [serializedClassName] in the scope of [baseClass]
        /// or default value constructed from [serializedClassName] if a default serializer provider was registered.
        @available(*, unavailable, message: "Declaration uses unsupported types")
        open func getPolymorphic(
            baseClass: Swift.Never,
            serializedClassName: Swift.String?
        ) -> (any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy)? {
            fatalError()
        }
        /// Returns a polymorphic serializer registered for a class of the given [value] in the scope of [baseClass].
        @available(*, unavailable, message: "Declaration uses unsupported types")
        open func getPolymorphic(
            baseClass: Swift.Never,
            value: any KotlinRuntimeSupport._KotlinBridgeable
        ) -> (any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy)? {
            fatalError()
        }
        open func sealedType() -> ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule_SealedType {
            switch self {
            default: .unknown(.init(self))
            }
        }
    }
}
extension ExportedKotlinPackages.kotlinx.serialization {
    /// Deserialization strategy defines the serial form of a type [T], including its structural description,
    /// declared by the [descriptor] and the actual deserialization process, defined by the implementation
    /// of the [deserialize] method.
    /// 
    /// [deserialize] method takes an instance of [Decoder], and, knowing the serial form of the [T],
    /// invokes primitive retrieval methods on the decoder and then transforms the received primitives
    /// to an instance of [T].
    /// 
    /// A serial form of the type is a transformation of the concrete instance into a sequence of primitive values
    /// and vice versa. The serial form is not required to completely mimic the structure of the class, for example,
    /// a specific implementation may represent multiple integer values as a single string, omit or add some
    /// values that are present in the type, but not in the instance.
    /// 
    /// For a more detailed explanation of the serialization process, please refer to [KSerializer] documentation.
    public protocol DeserializationStrategy: KotlinRuntime.KotlinBase, ExportedKotlinPackages.kotlinx.serialization._DeserializationStrategy {
        /// Describes the structure of the serializable representation of [T], that current
        /// deserializer is able to deserialize.
        var descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor {
            get
        }
        /// Deserializes the value of type [T] using the format that is represented by the given [decoder].
        /// [deserialize] method is format-agnostic and operates with a high-level structured [Decoder] API.
        /// As long as most of the formats imply an arbitrary order of properties, deserializer should be able
        /// to decode these properties in an arbitrary order and in a format-agnostic way.
        /// For that purposes, [CompositeDecoder.decodeElementIndex]-based loop is used: decoder firstly
        /// signals property at which index it is ready to decode and then expects caller to decode
        /// property with the given index.
        /// 
        /// Throws [SerializationException] if value cannot be deserialized.
        /// 
        /// Example of deserialize method:
        /// ```
        /// class MyData(int: Int, stringList: List<String>, alwaysZero: Long)
        /// 
        /// fun deserialize(decoder: Decoder): MyData = decoder.decodeStructure(descriptor) {
        ///     // decodeStructure decodes beginning and end of the structure
        ///     var int: Int? = null
        ///     var list: List<String>? = null
        ///     loop@ while (true) {
        ///         when (val index = decodeElementIndex(descriptor)) {
        ///             DECODE_DONE -> break@loop
        ///             0 -> {
        ///                 // Decode 'int' property as Int
        ///                 int = decodeIntElement(descriptor, index = 0)
        ///             }
        ///             1 -> {
        ///                 // Decode 'stringList' property as List<String>
        ///                 list = decodeSerializableElement(descriptor, index = 1, serializer<List<String>>())
        ///             }
        ///             else -> throw SerializationException("Unexpected index $index")
        ///         }
        ///      }
        ///     if (int == null || list == null) throwMissingFieldException()
        ///     // Always use 0 as a value for alwaysZero property because we decided to do so.
        ///     return MyData(int, list, alwaysZero = 0L)
        /// }
        /// ```
        /// 
        /// - Throws:
        ///   - `MissingFieldException`: if non-optional fields were not found during deserialization
        ///   - `SerializationException`: in case of any deserialization-specific error
        ///   - `IllegalArgumentException`: if the decoded input is not a valid instance of [T]
        /// 
        /// - See: `KSerializer` for additional information about general contracts and exception specifics
        func deserialize(
            decoder: any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
        ) -> (any KotlinRuntimeSupport._KotlinBridgeable)?
    }
    /// KSerializer is responsible for the representation of a serial form of a type [T]
    /// in terms of [encoders][Encoder] and [decoders][Decoder] and for constructing and deconstructing [T]
    /// from/to a sequence of encoding primitives. For classes marked with [@Serializable][Serializable], can be
    /// obtained from generated companion extension `.serializer()` or from [serializer<T>()][serializer] function.
    /// 
    /// Serialization is decoupled from the encoding process to make it completely format-agnostic.
    /// Serialization represents a type as its serial form and is abstracted from the actual
    /// format (whether its JSON, ProtoBuf or a hashing) and unaware of the underlying storage
    /// (whether it is a string builder, byte array or a network socket), while
    /// encoding/decoding is abstracted from a particular type and its serial form and is responsible
    /// for transforming primitives ("here in an int property 'foo'" call from a serializer) into a particular
    /// format-specific representation ("for a given int, append a property name in quotation marks,
    /// then append a colon, then append an actual value" for JSON) and how to retrieve a primitive
    /// ("give me an int that is 'foo' property") from the underlying representation ("expect the next string to be 'foo',
    /// parse it, then parse colon, then parse a string until the next comma as an int and return it).
    /// 
    /// Serial form consists of a structural description, declared by the [descriptor] and
    /// actual serialization and deserialization processes, defined by the corresponding
    /// [serialize] and [deserialize] methods implementation.
    /// 
    /// Structural description specifies how the [T] is represented in the serial form:
    /// its [kind][SerialKind] (e.g. whether it is represented as a primitive, a list or a class),
    /// its [elements][SerialDescriptor.elementNames] and their [positional names][SerialDescriptor.getElementName].
    /// 
    /// Serialization process is defined as a sequence of calls to an [Encoder], and transforms a type [T]
    /// into a stream of format-agnostic primitives that represent [T], such as "here is an int, here is a double
    /// and here is another nested object". It can be demonstrated by the example:
    /// ```
    /// class MyData(int: Int, stringList: List<String>, alwaysZero: Long)
    /// 
    /// // .. serialize method of a corresponding serializer
    /// fun serialize(encoder: Encoder, value: MyData): Unit = encoder.encodeStructure(descriptor) {
    ///     // encodeStructure encodes beginning and end of the structure
    ///     // encode 'int' property as Int
    ///     encodeIntElement(descriptor, index = 0, value.int)
    ///     // encode 'stringList' property as List<String>
    ///     encodeSerializableElement(descriptor, index = 1, serializer<List<String>>, value.stringList)
    ///     // don't encode 'alwaysZero' property because we decided to do so
    /// } // end of the structure
    /// ```
    /// 
    /// Deserialization process is symmetric and uses [Decoder].
    /// 
    /// ### Exception types for `KSerializer` implementation
    /// 
    /// Implementations of [serialize] and [deserialize] methods are allowed to throw
    /// any subtype of [IllegalArgumentException] in order to indicate serialization
    /// and deserialization errors.
    /// 
    /// For serializer implementations, it is recommended to throw subclasses of [SerializationException] for
    /// any serialization-specific errors related to invalid or unsupported format of the data
    /// and [IllegalStateException] for errors during validation of the data.
    public protocol KSerializer: KotlinRuntime.KotlinBase, ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy, ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy, ExportedKotlinPackages.kotlinx.serialization._KSerializer {
        /// Describes the structure of the serializable representation of [T], produced
        /// by this serializer. Knowing the structure of the descriptor is required to determine
        /// the shape of the serialized form (e.g. what elements are encoded as lists and what as primitives)
        /// along with its metadata such as alternative names.
        /// 
        /// The descriptor is used during serialization by encoders and decoders
        /// to introspect the type and metadata of [T]'s elements being encoded or decoded, and
        /// to introspect the type, infer the schema or to compare against the predefined schema.
        var descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor {
            get
        }
    }
    /// Serialization strategy defines the serial form of a type [T], including its structural description,
    /// declared by the [descriptor] and the actual serialization process, defined by the implementation
    /// of the [serialize] method.
    /// 
    /// [serialize] method takes an instance of [T] and transforms it into its serial form (a sequence of primitives),
    /// calling the corresponding [Encoder] methods.
    /// 
    /// A serial form of the type is a transformation of the concrete instance into a sequence of primitive values
    /// and vice versa. The serial form is not required to completely mimic the structure of the class, for example,
    /// a specific implementation may represent multiple integer values as a single string, omit or add some
    /// values that are present in the type, but not in the instance.
    /// 
    /// For a more detailed explanation of the serialization process, please refer to [KSerializer] documentation.
    public protocol SerializationStrategy: KotlinRuntime.KotlinBase, ExportedKotlinPackages.kotlinx.serialization._SerializationStrategy {
        /// Describes the structure of the serializable representation of [T], produced
        /// by this serializer.
        var descriptor: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor {
            get
        }
        /// Serializes the [value] of type [T] using the format that is represented by the given [encoder].
        /// [serialize] method is format-agnostic and operates with a high-level structured [Encoder] API.
        /// Throws [SerializationException] if value cannot be serialized.
        /// 
        /// Example of serialize method:
        /// ```
        /// class MyData(int: Int, stringList: List<String>, alwaysZero: Long)
        /// 
        /// fun serialize(encoder: Encoder, value: MyData): Unit = encoder.encodeStructure(descriptor) {
        ///     // encodeStructure encodes beginning and end of the structure
        ///     // encode 'int' property as Int
        ///     encodeIntElement(descriptor, index = 0, value.int)
        ///     // encode 'stringList' property as List<String>
        ///     encodeSerializableElement(descriptor, index = 1, serializer<List<String>>, value.stringList)
        ///     // don't encode 'alwaysZero' property because we decided to do so
        /// } // end of the structure
        /// ```
        /// 
        /// - Throws:
        ///   - `SerializationException`: in case of any serialization-specific error
        ///   - `IllegalArgumentException`: if the supplied input does not comply encoder's specification
        /// 
        /// - See: `KSerializer` for additional information about general contracts and exception specifics
        func serialize(
            encoder: any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder,
            value: (any KotlinRuntimeSupport._KotlinBridgeable)?
        ) -> Swift.Void
    }
    @objc(_ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy)
    public protocol _DeserializationStrategy {
    }
    @objc(_ExportedKotlinPackages_kotlinx_serialization_KSerializer)
    public protocol _KSerializer: ExportedKotlinPackages.kotlinx.serialization._SerializationStrategy, ExportedKotlinPackages.kotlinx.serialization._DeserializationStrategy {
    }
    @objc(_ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy)
    public protocol _SerializationStrategy {
    }
    public protocol __DeserializationStrategy: KotlinRuntimeSupport._KotlinBridgeable {
    }
    public protocol __KSerializer: KotlinRuntimeSupport._KotlinBridgeable, ExportedKotlinPackages.kotlinx.serialization.__SerializationStrategy, ExportedKotlinPackages.kotlinx.serialization.__DeserializationStrategy {
    }
    public protocol __SerializationStrategy: KotlinRuntimeSupport._KotlinBridgeable {
    }
}
@_cdecl("kotlinx_serialization_DeserializationStrategy_descriptor_get__reverse_swift")
package func kotlinx_serialization_DeserializationStrategy_descriptor_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy
    let _result: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor = _self.descriptor
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_DeserializationStrategy_deserialize__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_encoding_Decoder____reverse_swift")
package func kotlinx_serialization_DeserializationStrategy_deserialize__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_encoding_Decoder____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ decoder: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy
    let _result: Swift.Optional<any KotlinRuntimeSupport._KotlinBridgeable> = _self.deserialize(decoder: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: decoder, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder)
    return _result.map { it in it.__externalRCRef() } ?? nil
}

@_cdecl("kotlinx_serialization_KSerializer_descriptor_get__reverse_swift")
package func kotlinx_serialization_KSerializer_descriptor_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.KSerializer.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.KSerializer
    let _result: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor = _self.descriptor
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_SerializationStrategy_descriptor_get__reverse_swift")
package func kotlinx_serialization_SerializationStrategy_descriptor_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy
    let _result: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor = _self.descriptor
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_SerializationStrategy_serialize__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_encoding_Encoder_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift")
package func kotlinx_serialization_SerializationStrategy_serialize__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_encoding_Encoder_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ encoder: Swift.UnsafeMutableRawPointer, _ value: Swift.UnsafeMutableRawPointer?) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy
    let _result: Swift.Void = _self.serialize(encoder: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: encoder, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder, value: { switch value { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }())
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_descriptors_SerialDescriptor_annotations_get__reverse_swift")
package func kotlinx_serialization_descriptors_SerialDescriptor_annotations_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Any {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    let _result: Swift.Array<any ExportedKotlinPackages.kotlin.Annotation> = _self.annotations
    return _result
}

@_cdecl("kotlinx_serialization_descriptors_SerialDescriptor_elementsCount_get__reverse_swift")
package func kotlinx_serialization_descriptors_SerialDescriptor_elementsCount_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Int32 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    let _result: Swift.Int32 = _self.elementsCount
    return _result
}

@_cdecl("kotlinx_serialization_descriptors_SerialDescriptor_getElementAnnotations__TypesOfArguments__Swift_Int32____reverse_swift")
package func kotlinx_serialization_descriptors_SerialDescriptor_getElementAnnotations__TypesOfArguments__Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Any {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    let _result: Swift.Array<any ExportedKotlinPackages.kotlin.Annotation> = _self.getElementAnnotations(index: index)
    return _result
}

@_cdecl("kotlinx_serialization_descriptors_SerialDescriptor_getElementDescriptor__TypesOfArguments__Swift_Int32____reverse_swift")
package func kotlinx_serialization_descriptors_SerialDescriptor_getElementDescriptor__TypesOfArguments__Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    let _result: any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor = _self.getElementDescriptor(index: index)
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_descriptors_SerialDescriptor_getElementIndex__TypesOfArguments__Swift_String____reverse_swift")
package func kotlinx_serialization_descriptors_SerialDescriptor_getElementIndex__TypesOfArguments__Swift_String____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ name: Swift.String) -> Swift.Int32 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    let _result: Swift.Int32 = _self.getElementIndex(name: name)
    return _result
}

@_cdecl("kotlinx_serialization_descriptors_SerialDescriptor_getElementName__TypesOfArguments__Swift_Int32____reverse_swift")
package func kotlinx_serialization_descriptors_SerialDescriptor_getElementName__TypesOfArguments__Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.String {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    let _result: Swift.String = _self.getElementName(index: index)
    return _result
}

@_cdecl("kotlinx_serialization_descriptors_SerialDescriptor_isElementOptional__TypesOfArguments__Swift_Int32____reverse_swift")
package func kotlinx_serialization_descriptors_SerialDescriptor_isElementOptional__TypesOfArguments__Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    let _result: Swift.Bool = _self.isElementOptional(index: index)
    return _result
}

@_cdecl("kotlinx_serialization_descriptors_SerialDescriptor_isInline_get__reverse_swift")
package func kotlinx_serialization_descriptors_SerialDescriptor_isInline_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    let _result: Swift.Bool = _self.isInline
    return _result
}

@_cdecl("kotlinx_serialization_descriptors_SerialDescriptor_isNullable_get__reverse_swift")
package func kotlinx_serialization_descriptors_SerialDescriptor_isNullable_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    let _result: Swift.Bool = _self.isNullable
    return _result
}

@_cdecl("kotlinx_serialization_descriptors_SerialDescriptor_kind_get__reverse_swift")
package func kotlinx_serialization_descriptors_SerialDescriptor_kind_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    let _result: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialKind = _self.kind
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_descriptors_SerialDescriptor_serialName_get__reverse_swift")
package func kotlinx_serialization_descriptors_SerialDescriptor_serialName_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor
    let _result: Swift.String = _self.serialName
    return _result
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeBooleanElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeBooleanElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Bool = _self.decodeBooleanElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index)
    return _result
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeByteElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeByteElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.Int8 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Int8 = _self.decodeByteElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index)
    return _result
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeCharElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeCharElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.UInt16 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Unicode.UTF16.CodeUnit = _self.decodeCharElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index)
    return _result
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeCollectionSize__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeCollectionSize__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer) -> Swift.Int32 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Int32 = _self.decodeCollectionSize(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor)
    return _result
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeDoubleElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeDoubleElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.Double {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Double = _self.decodeDoubleElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index)
    return _result
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeElementIndex__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeElementIndex__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer) -> Swift.Int32 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Int32 = _self.decodeElementIndex(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor)
    return _result
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeFloatElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeFloatElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.Float {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Float = _self.decodeFloatElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index)
    return _result
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeInlineElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeInlineElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder = _self.decodeInlineElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index)
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeIntElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeIntElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.Int32 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Int32 = _self.decodeIntElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index)
    return _result
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeLongElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeLongElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.Int64 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Int64 = _self.decodeLongElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index)
    return _result
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeNullableSerializableElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeNullableSerializableElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32, _ deserializer: Swift.UnsafeMutableRawPointer, _ previousValue: Swift.UnsafeMutableRawPointer?) -> Swift.UnsafeMutableRawPointer? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Optional<any KotlinRuntimeSupport._KotlinBridgeable> = _self.decodeNullableSerializableElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index, deserializer: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: deserializer, conformsTo: ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy, previousValue: { switch previousValue { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }())
    return _result.map { it in it.__externalRCRef() } ?? nil
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeSequentially__reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeSequentially__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Bool = _self.decodeSequentially()
    return _result
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeSerializableElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeSerializableElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32, _ deserializer: Swift.UnsafeMutableRawPointer, _ previousValue: Swift.UnsafeMutableRawPointer?) -> Swift.UnsafeMutableRawPointer? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Optional<any KotlinRuntimeSupport._KotlinBridgeable> = _self.decodeSerializableElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index, deserializer: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: deserializer, conformsTo: ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy, previousValue: { switch previousValue { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }())
    return _result.map { it in it.__externalRCRef() } ?? nil
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeShortElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeShortElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.Int16 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Int16 = _self.decodeShortElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index)
    return _result
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_decodeStringElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_decodeStringElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.String {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.String = _self.decodeStringElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index)
    return _result
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_endStructure__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_endStructure__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: Swift.Void = _self.endStructure(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_CompositeDecoder_serializersModule_get__reverse_swift")
package func kotlinx_serialization_encoding_CompositeDecoder_serializersModule_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder
    let _result: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule = _self.serializersModule
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_encodeBooleanElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Bool____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_encodeBooleanElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Bool____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32, _ value: Swift.Bool) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: Swift.Void = _self.encodeBooleanElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index, value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_encodeByteElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Int8____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_encodeByteElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Int8____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32, _ value: Swift.Int8) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: Swift.Void = _self.encodeByteElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index, value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_encodeCharElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Unicode_UTF16_CodeUnit____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_encodeCharElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Unicode_UTF16_CodeUnit____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32, _ value: Swift.UInt16) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: Swift.Void = _self.encodeCharElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index, value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_encodeDoubleElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Double____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_encodeDoubleElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Double____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32, _ value: Swift.Double) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: Swift.Void = _self.encodeDoubleElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index, value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_encodeFloatElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Float____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_encodeFloatElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Float____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32, _ value: Swift.Float) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: Swift.Void = _self.encodeFloatElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index, value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_encodeInlineElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_encodeInlineElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder = _self.encodeInlineElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index)
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_encodeIntElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_encodeIntElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32, _ value: Swift.Int32) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: Swift.Void = _self.encodeIntElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index, value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_encodeLongElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Int64____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_encodeLongElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Int64____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32, _ value: Swift.Int64) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: Swift.Void = _self.encodeLongElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index, value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_encodeNullableSerializableElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_encodeNullableSerializableElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32, _ serializer: Swift.UnsafeMutableRawPointer, _ value: Swift.UnsafeMutableRawPointer?) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: Swift.Void = _self.encodeNullableSerializableElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index, serializer: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: serializer, conformsTo: ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy, value: { switch value { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }())
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_encodeSerializableElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_encodeSerializableElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32, _ serializer: Swift.UnsafeMutableRawPointer, _ value: Swift.UnsafeMutableRawPointer?) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: Swift.Void = _self.encodeSerializableElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index, serializer: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: serializer, conformsTo: ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy, value: { switch value { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }())
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_encodeShortElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Int16____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_encodeShortElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_Int16____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32, _ value: Swift.Int16) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: Swift.Void = _self.encodeShortElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index, value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_encodeStringElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_String____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_encodeStringElement__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32_Swift_String____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32, _ value: Swift.String) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: Swift.Void = _self.encodeStringElement(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index, value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_endStructure__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_endStructure__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: Swift.Void = _self.endStructure(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_serializersModule_get__reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_serializersModule_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule = _self.serializersModule
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_encoding_CompositeEncoder_shouldEncodeElementDefault__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_CompositeEncoder_shouldEncodeElementDefault__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder
    let _result: Swift.Bool = _self.shouldEncodeElementDefault(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index)
    return _result
}

@_cdecl("kotlinx_serialization_encoding_Decoder_beginStructure__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift")
package func kotlinx_serialization_encoding_Decoder_beginStructure__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeDecoder = _self.beginStructure(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor)
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeBoolean__reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeBoolean__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.Bool = _self.decodeBoolean()
    return _result
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeByte__reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeByte__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Int8 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.Int8 = _self.decodeByte()
    return _result
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeChar__reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeChar__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.UInt16 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.Unicode.UTF16.CodeUnit = _self.decodeChar()
    return _result
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeDouble__reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeDouble__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Double {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.Double = _self.decodeDouble()
    return _result
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeEnum__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeEnum__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ enumDescriptor: Swift.UnsafeMutableRawPointer) -> Swift.Int32 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.Int32 = _self.decodeEnum(enumDescriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: enumDescriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor)
    return _result
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeFloat__reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeFloat__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Float {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.Float = _self.decodeFloat()
    return _result
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeInline__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeInline__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder = _self.decodeInline(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor)
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeInt__reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeInt__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Int32 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.Int32 = _self.decodeInt()
    return _result
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeLong__reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeLong__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Int64 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.Int64 = _self.decodeLong()
    return _result
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeNotNullMark__reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeNotNullMark__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.Bool = _self.decodeNotNullMark()
    return _result
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeNull__reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeNull__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.Optional<Swift.Never> = _self.decodeNull()
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeNullableSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy____reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeNullableSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ deserializer: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.Optional<any KotlinRuntimeSupport._KotlinBridgeable> = _self.decodeNullableSerializableValue(deserializer: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: deserializer, conformsTo: ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy)
    return _result.map { it in it.__externalRCRef() } ?? nil
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy____reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_DeserializationStrategy____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ deserializer: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.Optional<any KotlinRuntimeSupport._KotlinBridgeable> = _self.decodeSerializableValue(deserializer: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: deserializer, conformsTo: ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.DeserializationStrategy)
    return _result.map { it in it.__externalRCRef() } ?? nil
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeShort__reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeShort__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Int16 {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.Int16 = _self.decodeShort()
    return _result
}

@_cdecl("kotlinx_serialization_encoding_Decoder_decodeString__reverse_swift")
package func kotlinx_serialization_encoding_Decoder_decodeString__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: Swift.String = _self.decodeString()
    return _result
}

@_cdecl("kotlinx_serialization_encoding_Decoder_serializersModule_get__reverse_swift")
package func kotlinx_serialization_encoding_Decoder_serializersModule_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Decoder
    let _result: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule = _self.serializersModule
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_beginCollection__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_beginCollection__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer, _ collectionSize: Swift.Int32) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder = _self.beginCollection(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, collectionSize: collectionSize)
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_beginStructure__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_beginStructure__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: any ExportedKotlinPackages.kotlinx.serialization.encoding.CompositeEncoder = _self.beginStructure(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor)
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeBoolean__TypesOfArguments__Swift_Bool____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeBoolean__TypesOfArguments__Swift_Bool____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ value: Swift.Bool) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeBoolean(value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeByte__TypesOfArguments__Swift_Int8____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeByte__TypesOfArguments__Swift_Int8____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ value: Swift.Int8) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeByte(value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeChar__TypesOfArguments__Swift_Unicode_UTF16_CodeUnit____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeChar__TypesOfArguments__Swift_Unicode_UTF16_CodeUnit____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ value: Swift.UInt16) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeChar(value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeDouble__TypesOfArguments__Swift_Double____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeDouble__TypesOfArguments__Swift_Double____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ value: Swift.Double) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeDouble(value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeEnum__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeEnum__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor_Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ enumDescriptor: Swift.UnsafeMutableRawPointer, _ index: Swift.Int32) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeEnum(enumDescriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: enumDescriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor, index: index)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeFloat__TypesOfArguments__Swift_Float____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeFloat__TypesOfArguments__Swift_Float____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ value: Swift.Float) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeFloat(value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeInline__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeInline__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_descriptors_SerialDescriptor____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ descriptor: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder = _self.encodeInline(descriptor: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: descriptor, conformsTo: ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.descriptors.SerialDescriptor)
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeInt__TypesOfArguments__Swift_Int32____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeInt__TypesOfArguments__Swift_Int32____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ value: Swift.Int32) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeInt(value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeLong__TypesOfArguments__Swift_Int64____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeLong__TypesOfArguments__Swift_Int64____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ value: Swift.Int64) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeLong(value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeNotNullMark__reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeNotNullMark__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeNotNullMark()
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeNull__reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeNull__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeNull()
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeNullableSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeNullableSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ serializer: Swift.UnsafeMutableRawPointer, _ value: Swift.UnsafeMutableRawPointer?) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeNullableSerializableValue(serializer: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: serializer, conformsTo: ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy, value: { switch value { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }())
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeSerializableValue__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_SerializationStrategy_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ serializer: Swift.UnsafeMutableRawPointer, _ value: Swift.UnsafeMutableRawPointer?) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeSerializableValue(serializer: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: serializer, conformsTo: ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.SerializationStrategy, value: { switch value { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }())
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeShort__TypesOfArguments__Swift_Int16____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeShort__TypesOfArguments__Swift_Int16____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ value: Swift.Int16) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeShort(value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_encodeString__TypesOfArguments__Swift_String____reverse_swift")
package func kotlinx_serialization_encoding_Encoder_encodeString__TypesOfArguments__Swift_String____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ value: Swift.String) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: Swift.Void = _self.encodeString(value: value)
    return { _result; return true }()
}

@_cdecl("kotlinx_serialization_encoding_Encoder_serializersModule_get__reverse_swift")
package func kotlinx_serialization_encoding_Encoder_serializersModule_get__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.encoding.Encoder
    let _result: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule = _self.serializersModule
    return _result.__externalRCRef()
}

@_cdecl("kotlinx_serialization_modules_SerializersModule_dumpTo__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_modules_SerializersModuleCollector____reverse_swift")
package func kotlinx_serialization_modules_SerializersModule_dumpTo__TypesOfArguments__anyU20ExportedKotlinPackages_kotlinx_serialization_modules_SerializersModuleCollector____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ collector: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModule.__createClassWrapper(externalRCRef: `self`)
    let _result: Swift.Void = _self.dumpTo(collector: KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: collector, conformsTo: ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModuleCollector.Type.self) as! any ExportedKotlinPackages.kotlinx.serialization.modules.SerializersModuleCollector)
    return { _result; return true }()
}


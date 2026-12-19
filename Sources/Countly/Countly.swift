@_exported import ExportedKotlinPackages
import Foundation
@_exported import KotlinCoroutineSupport
import KotlinRuntime
import KotlinRuntimeSupport
import KotlinStdlib
import OrgJetbrainsKotlinxKotlinxCoroutinesCore
import OrgJetbrainsKotlinxKotlinxSerializationJson
@_implementationOnly import SharedBridge_Countly
import UserNotifications

/// The keys of the user IDs given for indirect attribution, as in [ModuleAttribution.Attribution.recordIndirectAttribution].
public typealias AttributionIndirectKey = ExportedKotlinPackages.ly.count.kmp.sdk.AttributionIndirectKey
/// Performance monitoring options, set through [CountlyConfig.apm].
public typealias ConfigApm = ExportedKotlinPackages.ly.count.kmp.sdk.ConfigApm
/// Crash reporting options, set through [CountlyConfig.crashes].
public typealias ConfigCrashes = ExportedKotlinPackages.ly.count.kmp.sdk.ConfigCrashes
/// Experimental settings, reached through [CountlyConfig.experimental].
/// 
/// This is an EXPERIMENTAL feature, and it can have breaking changes.
public typealias ConfigExperimental = ExportedKotlinPackages.ly.count.kmp.sdk.ConfigExperimental
/// Limits the SDK applies to recorded data. Data over a limit is truncated or dropped, as each setter
/// describes. A limit that is not set uses the SDK's default.
public typealias ConfigSdkInternalLimits = ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits
/// An instance of the Countly SDK. Get the shared instance with [sharedInstance], or a named one with [instance],
/// initialise it with [init], and reach each feature through its accessor, such as [consent] or [deviceId].
public typealias Countly = ExportedKotlinPackages.ly.count.kmp.sdk.Countly
/// The settings a Countly instance is initialised with. Create one, set what the app needs through
/// the chained setters, and pass it to init.
public typealias CountlyConfig = ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig
/// This class is used to store crash data.
public typealias CrashData = ExportedKotlinPackages.ly.count.kmp.sdk.CrashData
/// callback for filtering crashes
@available(*, deprecated, message: "No SDK call takes this callback. Filter crashes with GlobalCrashFilterCallback, through ConfigCrashes.setGlobalCrashFilterCallback.")
public typealias CrashFilterCallback = ExportedKotlinPackages.ly.count.kmp.sdk.CrashFilterCallback
/// The device ID the SDK uses, and its type.
public typealias DeviceIdState = ExportedKotlinPackages.ly.count.kmp.sdk.DeviceIdState
/// Enum used throughout Countly which controls what kind of ID Countly should use.
public typealias DeviceIdType = ExportedKotlinPackages.ly.count.kmp.sdk.DeviceIdType
/// The disk space of the device.
public typealias DiskMetric = ExportedKotlinPackages.ly.count.kmp.sdk.DiskMetric
/// An A/B testing experiment.
public typealias ExperimentInformation = ExportedKotlinPackages.ly.count.kmp.sdk.ExperimentInformation
/// Called when a write of the explicit storage cache finishes.
public typealias ExplicitStorageCallback = ExportedKotlinPackages.ly.count.kmp.sdk.ExplicitStorageCallback
/// The result of retrieving a feedback widget's data, with what [ModuleFeedback.RetrieveFeedbackWidgetData] hears.
public typealias FeedbackWidgetDataResult = ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetDataResult
/// The result of retrieving the feedback widget list, with what [ModuleFeedback.RetrieveFeedbackWidgets] hears.
public typealias FeedbackWidgetsResult = ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetsResult
/// Sees every crash before it is reported, and can change it or keep it from being sent.
public typealias GlobalCrashFilterCallback = ExportedKotlinPackages.ly.count.kmp.sdk.GlobalCrashFilterCallback
/// A line the SDK logged.
public typealias LogMessage = ExportedKotlinPackages.ly.count.kmp.sdk.LogMessage
/// Supplies device metrics. Every method returns null by default, which leaves that metric to the
/// SDK: set a provider with the metric provider setting of the configuration and override only the
/// metrics to replace. Values are sent as given; a metric whose value is empty is left out.
public typealias MetricProvider = ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
/// The performance monitoring module of an SDK instance; the app reaches it through [Apm].
public typealias ModuleAPM = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleAPM
/// The attribution module of an SDK instance; the app reaches it through [Attribution].
public typealias ModuleAttribution = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleAttribution
/// A feature module of the SDK instance [cly]. The hooks are called by iterating the instance's modules in the order
/// init adds them; a module that reaches a sibling module through [cly] reads it into a local and checks it for null,
/// as a teardown on another thread can clear it.
/// 
/// Public only so that a module whose calls the app reaches, such as ModuleConsent with its Consent class, can be
/// public too; nothing in it is visible outside the SDK, and only the SDK can build a module.
public typealias ModuleBase = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase
/// The consent module of an SDK instance; the app reaches it through [Consent].
public typealias ModuleConsent = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleConsent
/// The crash reporting module of an SDK instance; the app reaches it through [Crashes].
public typealias ModuleCrash = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleCrash
/// The device ID module of an SDK instance; the app reaches it through [DeviceId].
public typealias ModuleDeviceId = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleDeviceId
/// The events module of an SDK instance; the app reaches it through [Events].
public typealias ModuleEvents = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleEvents
/// The feedback widgets of an SDK instance; the app reaches them through [Feedback].
public typealias ModuleFeedback = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback
/// The location module of an SDK instance; the app reaches it through [Location].
public typealias ModuleLocation = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLocation
/// The SDK's logger. Every Countly instance owns one, so console output and listeners follow that
/// instance's configuration.
public typealias ModuleLog = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog
/// The ratings of an SDK instance; the app reaches them through [Ratings].
public typealias ModuleRatings = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleRatings
/// The remote config and A/B testing of an SDK instance; the app reaches it through [RemoteConfig].
public typealias ModuleRemoteConfig = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleRemoteConfig
/// The request queue module of an SDK instance; the app reaches it through [RequestQueue].
public typealias ModuleRequestQueue = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleRequestQueue
/// The sessions module of an SDK instance; the app reaches it through [Sessions].
public typealias ModuleSessions = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleSessions
/// Holds the user properties the app sets until they are saved, and sends them as the user's profile.
public typealias ModuleUserProfile = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleUserProfile
/// The views module of an SDK instance; the app reaches it through [Views].
public typealias ModuleViews = ExportedKotlinPackages.ly.count.kmp.sdk.ModuleViews
/// A remote config value.
public typealias RCData = ExportedKotlinPackages.ly.count.kmp.sdk.RCData
/// Hears how a remote config download ended. On Android and iOS it is called on the main thread.
public typealias RCDownloadCallback = ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback
/// The result of a remote config download, with what [RCDownloadCallback] hears.
public typealias RCDownloadResult = ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult
/// Hears how an A/B test variant or experiment download, or an enrollment into a variant, ended. On Android and iOS
/// it is called on the main thread.
public typealias RCVariantCallback = ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantCallback
/// The result of an A/B test variant or experiment download, or of an enrollment into a variant, with what
/// [RCVariantCallback] hears.
public typealias RCVariantResult = ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantResult
/// Hears the result of a remote config update.
@available(*, deprecated, message: "No SDK call takes this callback any more. Use RCDownloadCallback with the remote config download calls, or register it with CountlyConfig.RemoteConfigRegisterGlobalCallback.")
public typealias RemoteConfigCallback = ExportedKotlinPackages.ly.count.kmp.sdk.RemoteConfigCallback
/// How a request whose answer is reported back ended.
public typealias RequestResult = ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult
/// Generates unique ID values, for example for events and views.
public typealias SafeIDGenerator = ExportedKotlinPackages.ly.count.kmp.sdk.SafeIDGenerator
public typealias _CrashFilterCallback = ExportedKotlinPackages.ly.count.kmp.sdk._CrashFilterCallback
public typealias _ExplicitStorageCallback = ExportedKotlinPackages.ly.count.kmp.sdk._ExplicitStorageCallback
public typealias _GlobalCrashFilterCallback = ExportedKotlinPackages.ly.count.kmp.sdk._GlobalCrashFilterCallback
public typealias _MetricProvider = ExportedKotlinPackages.ly.count.kmp.sdk._MetricProvider
public typealias _RCDownloadCallback = ExportedKotlinPackages.ly.count.kmp.sdk._RCDownloadCallback
public typealias _RCVariantCallback = ExportedKotlinPackages.ly.count.kmp.sdk._RCVariantCallback
public typealias _RemoteConfigCallback = ExportedKotlinPackages.ly.count.kmp.sdk._RemoteConfigCallback
public typealias _SafeIDGenerator = ExportedKotlinPackages.ly.count.kmp.sdk._SafeIDGenerator
@available(*, deprecated, message: "No SDK call takes this callback. Filter crashes with GlobalCrashFilterCallback, through ConfigCrashes.setGlobalCrashFilterCallback.")
public typealias __CrashFilterCallback = ExportedKotlinPackages.ly.count.kmp.sdk.__CrashFilterCallback
public typealias __ExplicitStorageCallback = ExportedKotlinPackages.ly.count.kmp.sdk.__ExplicitStorageCallback
public typealias __GlobalCrashFilterCallback = ExportedKotlinPackages.ly.count.kmp.sdk.__GlobalCrashFilterCallback
public typealias __MetricProvider = ExportedKotlinPackages.ly.count.kmp.sdk.__MetricProvider
public typealias __RCDownloadCallback = ExportedKotlinPackages.ly.count.kmp.sdk.__RCDownloadCallback
public typealias __RCVariantCallback = ExportedKotlinPackages.ly.count.kmp.sdk.__RCVariantCallback
@available(*, deprecated, message: "No SDK call takes this callback any more. Use RCDownloadCallback with the remote config download calls, or register it with CountlyConfig.RemoteConfigRegisterGlobalCallback.")
public typealias __RemoteConfigCallback = ExportedKotlinPackages.ly.count.kmp.sdk.__RemoteConfigCallback
public typealias __SafeIDGenerator = ExportedKotlinPackages.ly.count.kmp.sdk.__SafeIDGenerator
public typealias messaging = ExportedKotlinPackages.ly.count.kmp.sdk.messaging
public func crashFilterCallback(
    function: @escaping (Swift.String?) -> Swift.Bool
) -> any ExportedKotlinPackages.ly.count.kmp.sdk.CrashFilterCallback {
    return ExportedKotlinPackages.ly.count.kmp.sdk.crashFilterCallback(function: function)
}
public func explicitStorageCallback(
    function: @escaping (Swift.Bool) -> Swift.Void
) -> any ExportedKotlinPackages.ly.count.kmp.sdk.ExplicitStorageCallback {
    return ExportedKotlinPackages.ly.count.kmp.sdk.explicitStorageCallback(function: function)
}
public func globalCrashFilterCallback(
    function: @escaping (ExportedKotlinPackages.ly.count.kmp.sdk.CrashData) -> Swift.Bool
) -> any ExportedKotlinPackages.ly.count.kmp.sdk.GlobalCrashFilterCallback {
    return ExportedKotlinPackages.ly.count.kmp.sdk.globalCrashFilterCallback(function: function)
}
public func rcDownloadCallback(
    function: @escaping (ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult, Swift.String?, Swift.Bool, ([Swift.String: ExportedKotlinPackages.ly.count.kmp.sdk.RCData])?) -> Swift.Void
) -> any ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback {
    return ExportedKotlinPackages.ly.count.kmp.sdk.rcDownloadCallback(function: function)
}
public func rcVariantCallback(
    function: @escaping (ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult, Swift.String?) -> Swift.Void
) -> any ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantCallback {
    return ExportedKotlinPackages.ly.count.kmp.sdk.rcVariantCallback(function: function)
}
public func remoteConfigCallback(
    function: @escaping (Swift.String?) -> Swift.Void
) -> any ExportedKotlinPackages.ly.count.kmp.sdk.RemoteConfigCallback {
    return ExportedKotlinPackages.ly.count.kmp.sdk.remoteConfigCallback(function: function)
}
public func safeIDGenerator(
    function: @escaping () -> Swift.String
) -> any ExportedKotlinPackages.ly.count.kmp.sdk.SafeIDGenerator {
    return ExportedKotlinPackages.ly.count.kmp.sdk.safeIDGenerator(function: function)
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
    /// Set which view controllers automatic view tracking leaves out, beside the system's own, which it always leaves
    /// out. A name excludes the controllers whose view has that name, the controllers of the class of that name, and the
    /// controllers of every class below that class.
    /// 
    /// - Parameters:
    ///   - names: view names and class names of view controllers
    /// 
    /// - Returns: Returns the same config object for convenient linking
    public func setAutomaticViewTrackingExclusions(
        names: [Swift.String]
    ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
        let receiver = self
        return ExportedKotlinPackages.ly.count.kmp.sdk.setAutomaticViewTrackingExclusions(receiver, names: names)
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
    /// Puts the device's total and used disk space into crash reports. Without this, the SDK does not read the disk space
    /// on iOS, and a crash report has it only when the app's own metric provider gives it.
    /// 
    /// The reason Apple accepts for sending disk space in a report, 7D9E.1 in a privacy manifest, is a bug report that
    /// the person using the device chooses to submit, and that shows them the disk space. An app that calls this has to
    /// meet that condition.
    /// 
    /// - Returns: Returns the same config object for convenient linking
    public func enableDiskSpaceInCrashReports() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
        let receiver = self
        return ExportedKotlinPackages.ly.count.kmp.sdk.enableDiskSpaceInCrashReports(receiver)
    }
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyNotificationButtonURLHandler where Self : ExportedKotlinPackages.ly.count.kmp.sdk.messaging.__CountlyNotificationButtonURLHandler {
    /// Called when a notification or one of its buttons is tapped and has a link.
    /// 
    /// - Parameters:
    ///   - url: The link of the notification or of the button.
    /// 
    /// - Returns: true if the app handled the link, false to have the SDK open it.
    public func onClick(
        url: Swift.String
    ) -> Swift.Bool {
        return ly_count_kmp_sdk_messaging_CountlyNotificationButtonURLHandler_onClick__TypesOfArguments__Swift_String__(self.__externalRCRef(), url)
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyNotificationButtonURLHandler {
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.CrashData {
    /// The keys of the crash's segmentation. [crashSegmentationValue] gives the value of each.
    public func crashSegmentationKeys() -> [Swift.String] {
        let receiver = self
        return ExportedKotlinPackages.ly.count.kmp.sdk.crashSegmentationKeys(receiver)
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.CrashData {
    /// The value of [key] in the crash's segmentation, or null when it has none.
    public func crashSegmentationValue(
        key: Swift.String
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        let receiver = self
        return ExportedKotlinPackages.ly.count.kmp.sdk.crashSegmentationValue(receiver, key: key)
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.CrashData {
    /// The keys of the crash's metrics. [crashMetricsValue] gives the value of each.
    public func crashMetricsKeys() -> [Swift.String] {
        let receiver = self
        return ExportedKotlinPackages.ly.count.kmp.sdk.crashMetricsKeys(receiver)
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.CrashData {
    /// The value of [key] in the crash's metrics, or null when they have none.
    public func crashMetricsValue(
        key: Swift.String
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        let receiver = self
        return ExportedKotlinPackages.ly.count.kmp.sdk.crashMetricsValue(receiver, key: key)
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.CrashData {
    /// A copy of the crash's breadcrumbs, oldest first.
    public func breadcrumbList() -> [Swift.String] {
        let receiver = self
        return ExportedKotlinPackages.ly.count.kmp.sdk.breadcrumbList(receiver)
    }
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.ly.count.kmp.sdk.CrashFilterCallback where Self : ExportedKotlinPackages.ly.count.kmp.sdk.__CrashFilterCallback {
    /// Callback for filtering the crash
    /// 
    /// - Parameters:
    ///   - crash: the crash's text
    /// 
    /// - Returns: return true if the crash should not be sent to the server
    public func filterCrash(
        crash: Swift.String?
    ) -> Swift.Bool {
        return ly_count_kmp_sdk_CrashFilterCallback_filterCrash__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), crash ?? nil)
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.CrashFilterCallback {
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.ExperimentInformation {
    /// The names of the experiment's variants. [variantKeys] gives the keys of each.
    public func variantNames() -> [Swift.String] {
        let receiver = self
        return ExportedKotlinPackages.ly.count.kmp.sdk.variantNames(receiver)
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.ExperimentInformation {
    /// The keys of the variant [variantName], none when there is no such variant. [variantValue] gives the value of each.
    public func variantKeys(
        variantName: Swift.String
    ) -> [Swift.String] {
        let receiver = self
        return ExportedKotlinPackages.ly.count.kmp.sdk.variantKeys(receiver, variantName: variantName)
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.ExperimentInformation {
    /// The value of [key] in the variant [variantName], or null when there is none.
    public func variantValue(
        variantName: Swift.String,
        key: Swift.String
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        let receiver = self
        return ExportedKotlinPackages.ly.count.kmp.sdk.variantValue(receiver, variantName: variantName, key: key)
    }
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.ly.count.kmp.sdk.ExplicitStorageCallback where Self : ExportedKotlinPackages.ly.count.kmp.sdk.__ExplicitStorageCallback {
    /// [writeWasPerformed] is true when the cache held changes that were written to storage.
    public func WriteToStorageFinished(
        writeWasPerformed: Swift.Bool
    ) -> Swift.Void {
        return { ly_count_kmp_sdk_ExplicitStorageCallback_WriteToStorageFinished__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), writeWasPerformed); return () }()
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.ExplicitStorageCallback {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.ly.count.kmp.sdk.GlobalCrashFilterCallback where Self : ExportedKotlinPackages.ly.count.kmp.sdk.__GlobalCrashFilterCallback {
    /// Callback for filtering the crash
    /// 
    /// - Parameters:
    ///   - crash: happened
    /// 
    /// - Returns: true if the crash should not be sent to the server
    public func filterCrash(
        crash: ExportedKotlinPackages.ly.count.kmp.sdk.CrashData
    ) -> Swift.Bool {
        return ly_count_kmp_sdk_GlobalCrashFilterCallback_filterCrash__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_CrashData__(self.__externalRCRef(), crash.__externalRCRef())
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.GlobalCrashFilterCallback {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogCallback where Self : ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.__LogCallback {
    /// Called for each logged line, with its text and level.
    public func LogHappened(
        logMessage: Swift.String,
        logLevel: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogLevel
    ) -> Swift.Void {
        return { ly_count_kmp_sdk_ModuleLog_LogCallback_LogHappened__TypesOfArguments__Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleLog_LogLevel__(self.__externalRCRef(), logMessage, logLevel.__externalRCRef()); return () }()
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogCallback {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider where Self : ExportedKotlinPackages.ly.count.kmp.sdk.__MetricProvider {
    /// The version of the app, sent as `_app_version`.
    public func getAppVersion() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getAppVersion(self.__externalRCRef())
    }
    /// The battery level in percent, sent with crash reports as `_bat`.
    public func getBatteryLevel() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getBatteryLevel(self.__externalRCRef())
    }
    /// The name of the mobile network operator, sent as `_carrier`.
    public func getCarrier() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getCarrier(self.__externalRCRef())
    }
    /// The processor architecture, sent with crash reports as `_cpu`.
    public func getCpu() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getCpu(self.__externalRCRef())
    }
    /// The screen density class, such as `"XHDPI"`, sent as `_density`.
    public func getDensity() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getDensity(self.__externalRCRef())
    }
    /// The device model, sent as `_device`.
    public func getDevice() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getDevice(self.__externalRCRef())
    }
    /// The kind of device, such as `"mobile"`, `"tablet"` or `"smarttv"`, sent as `_device_type`.
    public func getDeviceType() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getDeviceType(self.__externalRCRef())
    }
    /// The total and used disk space, sent with crash reports as `_disk_total` and `_disk_current`.
    public func getDiskSpaces() -> ExportedKotlinPackages.ly.count.kmp.sdk.DiskMetric? {
        return { switch ly_count_kmp_sdk_MetricProvider_getDiskSpaces(self.__externalRCRef()) { case nil: .none; case let res?: ExportedKotlinPackages.ly.count.kmp.sdk.DiskMetric.__createClassWrapper(externalRCRef: res); } }()
    }
    /// The language and country of the device as `"language_COUNTRY"`, sent as `_locale` and `locale`.
    public func getLocale() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getLocale(self.__externalRCRef())
    }
    /// The device manufacturer, sent as `_manufacturer`.
    public func getManufacturer() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getManufacturer(self.__externalRCRef())
    }
    /// The name of the operating system, sent as `_os`.
    public func getOS() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getOS(self.__externalRCRef())
    }
    /// The version of the operating system, sent as `_os_version`.
    public func getOSVersion() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getOSVersion(self.__externalRCRef())
    }
    /// The OpenGL ES major version, sent with crash reports as `_opengl`.
    public func getOpenGL() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getOpenGL(self.__externalRCRef())
    }
    /// The screen orientation, such as `"Portrait"` or `"Landscape"`, sent with crash reports as `_orientation`.
    public func getOrientation() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getOrientation(self.__externalRCRef())
    }
    /// The RAM in use in megabytes, sent with crash reports as `_ram_current`.
    public func getRamCurrent() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getRamCurrent(self.__externalRCRef())
    }
    /// The total RAM of the device in megabytes, sent with crash reports as `_ram_total`.
    public func getRamTotal() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getRamTotal(self.__externalRCRef())
    }
    /// The screen resolution in pixels as `"WxH"`, sent as `_resolution`.
    public func getResolution() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getResolution(self.__externalRCRef())
    }
    /// How long the SDK has been running in seconds, sent with crash reports as `_run`.
    public func getRunningTime() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getRunningTime(self.__externalRCRef())
    }
    /// The store the app was installed from, sent as `_store`.
    public func getStore() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getStore(self.__externalRCRef())
    }
    /// The offset of the device's time zone from UTC in minutes, sent as `tz`.
    public func getTimezoneOffset() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getTimezoneOffset(self.__externalRCRef())
    }
    /// The total RAM of the device in megabytes.
    public func getTotalRAM() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getTotalRAM(self.__externalRCRef())
    }
    /// `"true"` when the device has a hinge, as foldables do, sent as `_has_hinge`.
    public func hasHinge() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_hasHinge(self.__externalRCRef())
    }
    /// `"true"` when the device's sound is muted, sent with crash reports as `_muted`.
    public func isMuted() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_isMuted(self.__externalRCRef())
    }
    /// `"true"` when the device has a network connection, sent with crash reports as `_online`.
    public func isOnline() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_isOnline(self.__externalRCRef())
    }
    /// `"true"` when the device is rooted or jailbroken, sent with crash reports as `_root`.
    public func isRooted() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_isRooted(self.__externalRCRef())
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider {
    /// The version of the app, sent as `_app_version`.
    public func getAppVersion() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getAppVersion_direct(self.__externalRCRef())
    }
    /// The battery level in percent, sent with crash reports as `_bat`.
    public func getBatteryLevel() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getBatteryLevel_direct(self.__externalRCRef())
    }
    /// The name of the mobile network operator, sent as `_carrier`.
    public func getCarrier() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getCarrier_direct(self.__externalRCRef())
    }
    /// The processor architecture, sent with crash reports as `_cpu`.
    public func getCpu() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getCpu_direct(self.__externalRCRef())
    }
    /// The screen density class, such as `"XHDPI"`, sent as `_density`.
    public func getDensity() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getDensity_direct(self.__externalRCRef())
    }
    /// The device model, sent as `_device`.
    public func getDevice() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getDevice_direct(self.__externalRCRef())
    }
    /// The kind of device, such as `"mobile"`, `"tablet"` or `"smarttv"`, sent as `_device_type`.
    public func getDeviceType() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getDeviceType_direct(self.__externalRCRef())
    }
    /// The total and used disk space, sent with crash reports as `_disk_total` and `_disk_current`.
    public func getDiskSpaces() -> ExportedKotlinPackages.ly.count.kmp.sdk.DiskMetric? {
        return { switch ly_count_kmp_sdk_MetricProvider_getDiskSpaces_direct(self.__externalRCRef()) { case nil: .none; case let res?: ExportedKotlinPackages.ly.count.kmp.sdk.DiskMetric.__createClassWrapper(externalRCRef: res); } }()
    }
    /// The language and country of the device as `"language_COUNTRY"`, sent as `_locale` and `locale`.
    public func getLocale() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getLocale_direct(self.__externalRCRef())
    }
    /// The device manufacturer, sent as `_manufacturer`.
    public func getManufacturer() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getManufacturer_direct(self.__externalRCRef())
    }
    /// The name of the operating system, sent as `_os`.
    public func getOS() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getOS_direct(self.__externalRCRef())
    }
    /// The version of the operating system, sent as `_os_version`.
    public func getOSVersion() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getOSVersion_direct(self.__externalRCRef())
    }
    /// The OpenGL ES major version, sent with crash reports as `_opengl`.
    public func getOpenGL() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getOpenGL_direct(self.__externalRCRef())
    }
    /// The screen orientation, such as `"Portrait"` or `"Landscape"`, sent with crash reports as `_orientation`.
    public func getOrientation() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getOrientation_direct(self.__externalRCRef())
    }
    /// The RAM in use in megabytes, sent with crash reports as `_ram_current`.
    public func getRamCurrent() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getRamCurrent_direct(self.__externalRCRef())
    }
    /// The total RAM of the device in megabytes, sent with crash reports as `_ram_total`.
    public func getRamTotal() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getRamTotal_direct(self.__externalRCRef())
    }
    /// The screen resolution in pixels as `"WxH"`, sent as `_resolution`.
    public func getResolution() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getResolution_direct(self.__externalRCRef())
    }
    /// How long the SDK has been running in seconds, sent with crash reports as `_run`.
    public func getRunningTime() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getRunningTime_direct(self.__externalRCRef())
    }
    /// The store the app was installed from, sent as `_store`.
    public func getStore() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getStore_direct(self.__externalRCRef())
    }
    /// The offset of the device's time zone from UTC in minutes, sent as `tz`.
    public func getTimezoneOffset() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getTimezoneOffset_direct(self.__externalRCRef())
    }
    /// The total RAM of the device in megabytes.
    public func getTotalRAM() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_getTotalRAM_direct(self.__externalRCRef())
    }
    /// `"true"` when the device has a hinge, as foldables do, sent as `_has_hinge`.
    public func hasHinge() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_hasHinge_direct(self.__externalRCRef())
    }
    /// `"true"` when the device's sound is muted, sent with crash reports as `_muted`.
    public func isMuted() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_isMuted_direct(self.__externalRCRef())
    }
    /// `"true"` when the device has a network connection, sent with crash reports as `_online`.
    public func isOnline() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_isOnline_direct(self.__externalRCRef())
    }
    /// `"true"` when the device is rooted or jailbroken, sent with crash reports as `_root`.
    public func isRooted() -> Swift.String? {
        return ly_count_kmp_sdk_MetricProvider_isRooted_direct(self.__externalRCRef())
    }
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback where Self : ExportedKotlinPackages.ly.count.kmp.sdk.__RCDownloadCallback {
    /// Called after a remote config download finished
    /// 
    /// - Parameters:
    ///   - downloadResult: provides an enum for the result of the download request
    ///   - error: provides an error string if it exists
    ///   - fullValueUpdate: true when every key was downloaded, which replaced the stored values; false when some
    ///     keys were asked for or omitted
    ///   - downloadedValues: the values the download brought, null when it brought none
    public func callback(
        downloadResult: ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult,
        error: Swift.String?,
        fullValueUpdate: Swift.Bool,
        downloadedValues: ([Swift.String: ExportedKotlinPackages.ly.count.kmp.sdk.RCData])?
    ) -> Swift.Void {
        return { ly_count_kmp_sdk_RCDownloadCallback_callback__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String__Swift_Bool_Swift_Optional_Swift_Dictionary_Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_RCData____(self.__externalRCRef(), downloadResult.__externalRCRef(), error ?? nil, fullValueUpdate, downloadedValues ?? nil); return () }()
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantCallback where Self : ExportedKotlinPackages.ly.count.kmp.sdk.__RCVariantCallback {
    /// Called after fetching A/B test variants (can be used while fetching the experiment information too)
    /// 
    /// - Parameters:
    ///   - rResult: provides an enum for the result of the download request
    ///   - error: provides an error string if it exists
    public func callback(
        rResult: ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult,
        error: Swift.String?
    ) -> Swift.Void {
        return { ly_count_kmp_sdk_RCVariantCallback_callback__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String___(self.__externalRCRef(), rResult.__externalRCRef(), error ?? nil); return () }()
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantCallback {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.ly.count.kmp.sdk.RemoteConfigCallback where Self : ExportedKotlinPackages.ly.count.kmp.sdk.__RemoteConfigCallback {
    /// Called after receiving remote config update result
    /// 
    /// - Parameters:
    ///   - error: if is null, it means that no errors were encountered
    public func callback(
        error: Swift.String?
    ) -> Swift.Void {
        return { ly_count_kmp_sdk_RemoteConfigCallback_callback__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), error ?? nil); return () }()
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.RemoteConfigCallback {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgetData where Self : ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.__RetrieveFeedbackWidgetData {
    /// Called once, when the widget's data is retrieved or could not be.
    /// 
    /// - Parameters:
    ///   - retrievedWidgetData: the widget's data, as the server answered with it, null when it could not be retrieved
    ///   - error: why it could not be retrieved, null when it was
    public func onFinished(
        retrievedWidgetData: ExportedKotlinPackages.kotlinx.serialization.json.JsonObject?,
        error: Swift.String?
    ) -> Swift.Void {
        return { ly_count_kmp_sdk_ModuleFeedback_RetrieveFeedbackWidgetData_onFinished__TypesOfArguments__Swift_Optional_ExportedKotlinPackages_kotlinx_serialization_json_JsonObject__Swift_Optional_Swift_String___(self.__externalRCRef(), retrievedWidgetData.map { it in it.__externalRCRef() } ?? nil, error ?? nil); return () }()
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgetData {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgets where Self : ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.__RetrieveFeedbackWidgets {
    /// Called once, when the widget list is retrieved or could not be.
    /// 
    /// - Parameters:
    ///   - retrievedWidgets: the widgets, null when they could not be retrieved
    ///   - error: why they could not be retrieved, null when they were
    public func onFinished(
        retrievedWidgets: [ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget]?,
        error: Swift.String?
    ) -> Swift.Void {
        return { ly_count_kmp_sdk_ModuleFeedback_RetrieveFeedbackWidgets_onFinished__TypesOfArguments__Swift_Optional_Swift_Array_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget___Swift_Optional_Swift_String___(self.__externalRCRef(), retrievedWidgets ?? nil, error ?? nil); return () }()
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgets {
}
@_documentation(visibility: internal)
extension ExportedKotlinPackages.ly.count.kmp.sdk.SafeIDGenerator where Self : ExportedKotlinPackages.ly.count.kmp.sdk.__SafeIDGenerator {
    /// Returns a new ID value.
    public func GenerateValue() -> Swift.String {
        return ly_count_kmp_sdk_SafeIDGenerator_GenerateValue(self.__externalRCRef())
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.SafeIDGenerator {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyNotificationButtonURLHandler, ExportedKotlinPackages.ly.count.kmp.sdk.messaging.__CountlyNotificationButtonURLHandler where Wrapped : ExportedKotlinPackages.ly.count.kmp.sdk.messaging._CountlyNotificationButtonURLHandler {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.ly.count.kmp.sdk.CrashFilterCallback, ExportedKotlinPackages.ly.count.kmp.sdk.__CrashFilterCallback where Wrapped : ExportedKotlinPackages.ly.count.kmp.sdk._CrashFilterCallback {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.ly.count.kmp.sdk.ExplicitStorageCallback, ExportedKotlinPackages.ly.count.kmp.sdk.__ExplicitStorageCallback where Wrapped : ExportedKotlinPackages.ly.count.kmp.sdk._ExplicitStorageCallback {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.ly.count.kmp.sdk.GlobalCrashFilterCallback, ExportedKotlinPackages.ly.count.kmp.sdk.__GlobalCrashFilterCallback where Wrapped : ExportedKotlinPackages.ly.count.kmp.sdk._GlobalCrashFilterCallback {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider, ExportedKotlinPackages.ly.count.kmp.sdk.__MetricProvider where Wrapped : ExportedKotlinPackages.ly.count.kmp.sdk._MetricProvider {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback, ExportedKotlinPackages.ly.count.kmp.sdk.__RCDownloadCallback where Wrapped : ExportedKotlinPackages.ly.count.kmp.sdk._RCDownloadCallback {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantCallback, ExportedKotlinPackages.ly.count.kmp.sdk.__RCVariantCallback where Wrapped : ExportedKotlinPackages.ly.count.kmp.sdk._RCVariantCallback {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.ly.count.kmp.sdk.RemoteConfigCallback, ExportedKotlinPackages.ly.count.kmp.sdk.__RemoteConfigCallback where Wrapped : ExportedKotlinPackages.ly.count.kmp.sdk._RemoteConfigCallback {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.ly.count.kmp.sdk.SafeIDGenerator, ExportedKotlinPackages.ly.count.kmp.sdk.__SafeIDGenerator where Wrapped : ExportedKotlinPackages.ly.count.kmp.sdk._SafeIDGenerator {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgets, ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.__RetrieveFeedbackWidgets where Wrapped : ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback._RetrieveFeedbackWidgets {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgetData, ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.__RetrieveFeedbackWidgetData where Wrapped : ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback._RetrieveFeedbackWidgetData {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistential: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogCallback, ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.__LogCallback where Wrapped : ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog._LogCallback {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.ly.count.kmp.sdk.messaging._CountlyNotificationButtonURLHandler {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.ly.count.kmp.sdk._CrashFilterCallback {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.ly.count.kmp.sdk._ExplicitStorageCallback {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.ly.count.kmp.sdk._GlobalCrashFilterCallback {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.ly.count.kmp.sdk._MetricProvider {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.ly.count.kmp.sdk._RCDownloadCallback {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.ly.count.kmp.sdk._RCVariantCallback {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.ly.count.kmp.sdk._RemoteConfigCallback {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.ly.count.kmp.sdk._SafeIDGenerator {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback._RetrieveFeedbackWidgets {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback._RetrieveFeedbackWidgetData {
}
@_documentation(visibility: internal)
extension KotlinRuntimeSupport._KotlinExistentialPenBox: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog._LogCallback {
}
extension ExportedKotlinPackages.ly.count.kmp.sdk.messaging {
    /// How a build that is not from the App Store gets its notifications, which the server has to know to reach it.
    /// A build from the App Store sets none.
    public enum CountlyPushTestMode: KotlinRuntimeSupport._KotlinBridgeable, Swift.CaseIterable, Swift.LosslessStringConvertible, Swift.RawRepresentable {
        case Development
        case TestFlightOrAdHoc
        public var description: Swift.String {
            get {
                switch self {
                case .Development: "Development"
                case .TestFlightOrAdHoc: "TestFlightOrAdHoc"
                default: fatalError()
                }
            }
        }
        public var rawValue: Swift.Int32 {
            get {
                switch self {
                case .Development: 0
                case .TestFlightOrAdHoc: 1
                default: fatalError()
                }
            }
        }
        public init?(
            _ description: Swift.String
        ) {
            switch description {
            case "Development": self = .Development
            case "TestFlightOrAdHoc": self = .TestFlightOrAdHoc
            default: return nil
            }
        }
        public init?(
            rawValue: Swift.Int32
        ) {
            guard 0..<2 ~= rawValue else { return nil }
            self = CountlyPushTestMode.allCases[Int(rawValue)]
        }
        public init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            switch ly_count_kmp_sdk_messaging_CountlyPushTestMode_ordinal(__externalRCRefUnsafe) {
            case 0: self = .Development
            case 1: self = .TestFlightOrAdHoc
            default: fatalError()
            }
        }
        public func __externalRCRef() -> Swift.UnsafeMutableRawPointer {
            return switch self {
            case .Development: ly_count_kmp_sdk_messaging_CountlyPushTestMode_Development()
            case .TestFlightOrAdHoc: ly_count_kmp_sdk_messaging_CountlyPushTestMode_TestFlightOrAdHoc()
            default: fatalError()
            }
        }
    }
    /// An app's own handling of the link of a tapped notification or of one of its buttons, set through
    /// [CountlyConfigPush.setNotificationButtonURLHandler].
    public protocol CountlyNotificationButtonURLHandler: KotlinRuntime.KotlinBase, ExportedKotlinPackages.ly.count.kmp.sdk.messaging._CountlyNotificationButtonURLHandler {
        /// Called when a notification or one of its buttons is tapped and has a link.
        /// 
        /// - Parameters:
        ///   - url: The link of the notification or of the button.
        /// 
        /// - Returns: true if the app handled the link, false to have the SDK open it.
        func onClick(
            url: Swift.String
        ) -> Swift.Bool
    }
    @objc(_ExportedKotlinPackages_ly_count_kmp_sdk_messaging_CountlyNotificationButtonURLHandler)
    public protocol _CountlyNotificationButtonURLHandler {
    }
    public protocol __CountlyNotificationButtonURLHandler: KotlinRuntimeSupport._KotlinBridgeable {
    }
    /// The configuration of push notifications, which an app gives to [CountlyPush.init]: the test mode of the build, when
    /// the token is sent, whether notifications are presented in the foreground, the app's own handler of notification
    /// links, and the schemes of the links the SDK opens.
    public final class CountlyConfigPush: KotlinRuntime.KotlinBase {
        /// The configuration of push notifications, which an app gives to [CountlyPush.init]: the test mode of the build, when
        /// the token is sent, whether notifications are presented in the foreground, the app's own handler of notification
        /// links, and the schemes of the links the SDK opens.
        public override init() {
            let __kt = ly_count_kmp_sdk_messaging_CountlyConfigPush_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_messaging_CountlyConfigPush_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer__(__kt); return () }()
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// Sets the schemes that the link of a tapped notification or notification button has to have for the SDK to open
        /// it. With schemes set, a link of another scheme is not opened; the tap is recorded all the same. With none (the
        /// default) every link the system can open is opened. The app's own handler of links is asked about every link,
        /// before the schemes are looked at.
        /// 
        /// - Parameters:
        ///   - schemes: the schemes of the links to open, for example ["https", "myapp"]; null or empty for every scheme
        /// 
        /// - Returns: Returns the same push config object for convenient linking
        public func setAllowedLinkSchemes(
            schemes: [Swift.String]?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyConfigPush {
            return ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyConfigPush.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_messaging_CountlyConfigPush_setAllowedLinkSchemes__TypesOfArguments__Swift_Optional_Swift_Array_Swift_String____(self.__externalRCRef(), schemes ?? nil))
        }
        /// Sets the app's own handler of the links of tapped notifications and notification buttons.
        /// 
        /// - Parameters:
        ///   - handler: the handler, or null to have the SDK open every link
        /// 
        /// - Returns: Returns the same push config object for convenient linking
        public func setNotificationButtonURLHandler(
            handler: (any ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyNotificationButtonURLHandler)?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyConfigPush {
            return ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyConfigPush.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_messaging_CountlyConfigPush_setNotificationButtonURLHandler__TypesOfArguments__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_messaging_CountlyNotificationButtonURLHandler___(self.__externalRCRef(), handler.map { it in it.__externalRCRef() } ?? nil))
        }
        /// Sets whether the token is sent to the server whatever the notification permission says. By default it is sent
        /// while notifications are allowed, and cleared on the server once they are not. A token sent without the
        /// permission can be used for silent notifications, which show the user nothing to act on.
        /// 
        /// - Parameters:
        ///   - enabled: true to send the token always
        /// 
        /// - Returns: Returns the same push config object for convenient linking
        public func setSendTokenAlways(
            enabled: Swift.Bool
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyConfigPush {
            return ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyConfigPush.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_messaging_CountlyConfigPush_setSendTokenAlways__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), enabled))
        }
        /// Sets whether a notification of the server's is shown while the app is in the foreground. On by default.
        /// 
        /// - Parameters:
        ///   - enabled: false to show none while the app is in the foreground
        /// 
        /// - Returns: Returns the same push config object for convenient linking
        public func setShowNotificationsInForeground(
            enabled: Swift.Bool
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyConfigPush {
            return ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyConfigPush.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_messaging_CountlyConfigPush_setShowNotificationsInForeground__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), enabled))
        }
        /// Sets the test mode of a build that is not from the App Store.
        /// 
        /// - Parameters:
        ///   - mode: the test mode of this build
        /// 
        /// - Returns: Returns the same push config object for convenient linking
        public func setTestMode(
            mode: ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyPushTestMode
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyConfigPush {
            return ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyConfigPush.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_messaging_CountlyConfigPush_setTestMode__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_messaging_CountlyPushTestMode__(self.__externalRCRef(), mode.__externalRCRef()))
        }
    }
    /// Holds the push messaging logic of the SDK on iOS. The app's delegates forward the system's calls to it.
    public final class CountlyPush: KotlinRuntime.KotlinBase {
        public static var shared: ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyPush {
            get {
                return ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyPush.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_messaging_CountlyPush_get())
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
        /// Asks the user for the permission to show notifications, and sends the token once the user answered.
        /// 
        /// - Parameters:
        ///   - options: what to ask for, the raw value of `UNAuthorizationOptions`; 0 asks for badge, sound and alert
        ///   - completion: told the user's answer. It is also told when nothing was asked, without push consent or
        ///     before the push code is initialized: that the permission was not granted
        public func askForNotificationPermission(
            options: Swift.UInt64,
            completion: ((Swift.Bool, Foundation.NSError?) -> Swift.Void)?
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_messaging_CountlyPush_askForNotificationPermission__TypesOfArguments__Swift_UInt64_Swift_Optional_U28Swift_Bool_U20Swift_Optional_Foundation_NSError_U29202D_U20Swift_Void___(self.__externalRCRef(), options, completion.map { it in Unmanaged.passRetained((it as (Swift.Bool, Swift.Optional<Foundation.NSError>) -> Swift.Void) as AnyObject).toOpaque() } ?? nil); return () }()
        }
        /// To be called from the notification centre delegate's `userNotificationCenter(_:didReceive:withCompletionHandler:)`.
        /// Records the action and opens the link of a tapped notification or notification button.
        /// 
        /// - Parameters:
        ///   - response: the user's response to a notification
        /// 
        /// - Returns: false when the notification or the action is not Countly's, or there is no push consent
        public func didReceive(
            response: UserNotifications.UNNotificationResponse
        ) -> Swift.Bool {
            return ly_count_kmp_sdk_messaging_CountlyPush_didReceive__TypesOfArguments__UserNotifications_UNNotificationResponse__(self.__externalRCRef(), response)
        }
        /// Initializes push with [config]. The app is registered for remote notifications when the SDK has push consent,
        /// and whenever the consent is given later; when the consent is removed, the registration is undone.
        /// 
        /// - Parameters:
        ///   - config: push configuration
        public func `init`(
            config: ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyConfigPush
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_messaging_CountlyPush_init__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_messaging_CountlyConfigPush__(self.__externalRCRef(), config.__externalRCRef()); return () }()
        }
        /// To be called from the app delegate's `application(_:didFailToRegisterForRemoteNotificationsWithError:)`. The
        /// token the server has for the user reaches no one then, so the server is told to drop it.
        /// 
        /// - Parameters:
        ///   - error: the error as the system gave it
        public func onTokenError(
            error: Foundation.NSError?
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_messaging_CountlyPush_onTokenError__TypesOfArguments__Swift_Optional_Foundation_NSError___(self.__externalRCRef(), error ?? nil); return () }()
        }
        /// To be called from the app delegate's `application(_:didRegisterForRemoteNotificationsWithDeviceToken:)`. The
        /// token goes to the server once the push code and the SDK are initialized, there is push consent and
        /// notifications are allowed, and is kept until then.
        /// 
        /// - Parameters:
        ///   - deviceToken: the device token as the system gave it
        public func onTokenRefresh(
            deviceToken: Foundation.NSData
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_messaging_CountlyPush_onTokenRefresh__TypesOfArguments__Foundation_NSData__(self.__externalRCRef(), deviceToken); return () }()
        }
        /// Records the action on a notification that the app showed or handled itself.
        /// 
        /// - Parameters:
        ///   - userInfo: the user info of the notification
        ///   - clickedButtonIndex: 0 for the notification itself, or the number of its button, from 1
        public func recordActionForNotification(
            userInfo: [Swift.AnyHashable?: any KotlinRuntimeSupport._KotlinBridgeable],
            clickedButtonIndex: Swift.Int32
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_messaging_CountlyPush_recordActionForNotification__TypesOfArguments__Swift_Dictionary_Swift_Optional_Swift_AnyHashable__anyU20KotlinRuntimeSupport__KotlinBridgeable__Swift_Int32__(self.__externalRCRef(), Dictionary(uniqueKeysWithValues: userInfo.map { key, value in (key as! NSObject? ?? NSNull(), value )}), clickedButtonIndex); return () }()
        }
        /// To be called from the notification centre delegate's `userNotificationCenter(_:willPresent:withCompletionHandler:)`.
        /// 
        /// - Parameters:
        ///   - notification: the notification that arrived while the app is in the foreground
        /// 
        /// - Returns: what to present for it, the raw value of `UNNotificationPresentationOptions`; null when it is not
        ///   Countly's
        public func willPresent(
            notification: UserNotifications.UNNotification
        ) -> Swift.UInt64? {
            return ly_count_kmp_sdk_messaging_CountlyPush_willPresent__TypesOfArguments__UserNotifications_UNNotification__(self.__externalRCRef(), notification).map { it in it.uint64Value }
        }
    }
    public static func countlyNotificationButtonURLHandler(
        function: @escaping (Swift.String) -> Swift.Bool
    ) -> any ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyNotificationButtonURLHandler {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_messaging_CountlyNotificationButtonURLHandler__TypesOfArguments__U28Swift_StringU29202D_U20Swift_Bool__(Unmanaged.passRetained((function as (Swift.String) -> Swift.Bool) as AnyObject).toOpaque()), conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyNotificationButtonURLHandler.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyNotificationButtonURLHandler
    }
}
extension ExportedKotlinPackages.ly.count.kmp.sdk {
    /// Enum used throughout Countly which controls what kind of ID Countly should use.
    public enum DeviceIdType: KotlinRuntimeSupport._KotlinBridgeable, Swift.CaseIterable, Swift.LosslessStringConvertible, Swift.RawRepresentable {
        case DEVELOPER_SUPPLIED
        case OPEN_UDID
        case TEMPORARY_ID
        public var description: Swift.String {
            get {
                switch self {
                case .DEVELOPER_SUPPLIED: "DEVELOPER_SUPPLIED"
                case .OPEN_UDID: "OPEN_UDID"
                case .TEMPORARY_ID: "TEMPORARY_ID"
                default: fatalError()
                }
            }
        }
        public var rawValue: Swift.Int32 {
            get {
                switch self {
                case .DEVELOPER_SUPPLIED: 0
                case .OPEN_UDID: 1
                case .TEMPORARY_ID: 2
                default: fatalError()
                }
            }
        }
        public init?(
            _ description: Swift.String
        ) {
            switch description {
            case "DEVELOPER_SUPPLIED": self = .DEVELOPER_SUPPLIED
            case "OPEN_UDID": self = .OPEN_UDID
            case "TEMPORARY_ID": self = .TEMPORARY_ID
            default: return nil
            }
        }
        public init?(
            rawValue: Swift.Int32
        ) {
            guard 0..<3 ~= rawValue else { return nil }
            self = DeviceIdType.allCases[Int(rawValue)]
        }
        public init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            switch ly_count_kmp_sdk_DeviceIdType_ordinal(__externalRCRefUnsafe) {
            case 0: self = .DEVELOPER_SUPPLIED
            case 1: self = .OPEN_UDID
            case 2: self = .TEMPORARY_ID
            default: fatalError()
            }
        }
        public func __externalRCRef() -> Swift.UnsafeMutableRawPointer {
            return switch self {
            case .DEVELOPER_SUPPLIED: ly_count_kmp_sdk_DeviceIdType_DEVELOPER_SUPPLIED()
            case .OPEN_UDID: ly_count_kmp_sdk_DeviceIdType_OPEN_UDID()
            case .TEMPORARY_ID: ly_count_kmp_sdk_DeviceIdType_TEMPORARY_ID()
            default: fatalError()
            }
        }
    }
    /// How a request whose answer is reported back ended.
    public enum RequestResult: KotlinRuntimeSupport._KotlinBridgeable, Swift.CaseIterable, Swift.LosslessStringConvertible, Swift.RawRepresentable {
        case Success
        case NetworkIssue
        case Error
        public var description: Swift.String {
            get {
                switch self {
                case .Success: "Success"
                case .NetworkIssue: "NetworkIssue"
                case .Error: "Error"
                default: fatalError()
                }
            }
        }
        public var rawValue: Swift.Int32 {
            get {
                switch self {
                case .Success: 0
                case .NetworkIssue: 1
                case .Error: 2
                default: fatalError()
                }
            }
        }
        public init?(
            _ description: Swift.String
        ) {
            switch description {
            case "Success": self = .Success
            case "NetworkIssue": self = .NetworkIssue
            case "Error": self = .Error
            default: return nil
            }
        }
        public init?(
            rawValue: Swift.Int32
        ) {
            guard 0..<3 ~= rawValue else { return nil }
            self = RequestResult.allCases[Int(rawValue)]
        }
        public init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            switch ly_count_kmp_sdk_RequestResult_ordinal(__externalRCRefUnsafe) {
            case 0: self = .Success
            case 1: self = .NetworkIssue
            case 2: self = .Error
            default: fatalError()
            }
        }
        public func __externalRCRef() -> Swift.UnsafeMutableRawPointer {
            return switch self {
            case .Success: ly_count_kmp_sdk_RequestResult_Success()
            case .NetworkIssue: ly_count_kmp_sdk_RequestResult_NetworkIssue()
            case .Error: ly_count_kmp_sdk_RequestResult_Error()
            default: fatalError()
            }
        }
    }
    /// callback for filtering crashes
    @available(*, deprecated, message: "No SDK call takes this callback. Filter crashes with GlobalCrashFilterCallback, through ConfigCrashes.setGlobalCrashFilterCallback.")
    public protocol CrashFilterCallback: KotlinRuntime.KotlinBase, ExportedKotlinPackages.ly.count.kmp.sdk._CrashFilterCallback {
        /// Callback for filtering the crash
        /// 
        /// - Parameters:
        ///   - crash: the crash's text
        /// 
        /// - Returns: return true if the crash should not be sent to the server
        func filterCrash(
            crash: Swift.String?
        ) -> Swift.Bool
    }
    /// Called when a write of the explicit storage cache finishes.
    public protocol ExplicitStorageCallback: KotlinRuntime.KotlinBase, ExportedKotlinPackages.ly.count.kmp.sdk._ExplicitStorageCallback {
        /// [writeWasPerformed] is true when the cache held changes that were written to storage.
        func WriteToStorageFinished(
            writeWasPerformed: Swift.Bool
        ) -> Swift.Void
    }
    /// Sees every crash before it is reported, and can change it or keep it from being sent.
    public protocol GlobalCrashFilterCallback: KotlinRuntime.KotlinBase, ExportedKotlinPackages.ly.count.kmp.sdk._GlobalCrashFilterCallback {
        /// Callback for filtering the crash
        /// 
        /// - Parameters:
        ///   - crash: happened
        /// 
        /// - Returns: true if the crash should not be sent to the server
        func filterCrash(
            crash: ExportedKotlinPackages.ly.count.kmp.sdk.CrashData
        ) -> Swift.Bool
    }
    /// Supplies device metrics. Every method returns null by default, which leaves that metric to the
    /// SDK: set a provider with the metric provider setting of the configuration and override only the
    /// metrics to replace. Values are sent as given; a metric whose value is empty is left out.
    public protocol MetricProvider: KotlinRuntime.KotlinBase, ExportedKotlinPackages.ly.count.kmp.sdk._MetricProvider {
        /// The version of the app, sent as `_app_version`.
        func getAppVersion() -> Swift.String?
        /// The battery level in percent, sent with crash reports as `_bat`.
        func getBatteryLevel() -> Swift.String?
        /// The name of the mobile network operator, sent as `_carrier`.
        func getCarrier() -> Swift.String?
        /// The processor architecture, sent with crash reports as `_cpu`.
        func getCpu() -> Swift.String?
        /// The screen density class, such as `"XHDPI"`, sent as `_density`.
        func getDensity() -> Swift.String?
        /// The device model, sent as `_device`.
        func getDevice() -> Swift.String?
        /// The kind of device, such as `"mobile"`, `"tablet"` or `"smarttv"`, sent as `_device_type`.
        func getDeviceType() -> Swift.String?
        /// The total and used disk space, sent with crash reports as `_disk_total` and `_disk_current`.
        func getDiskSpaces() -> ExportedKotlinPackages.ly.count.kmp.sdk.DiskMetric?
        /// The language and country of the device as `"language_COUNTRY"`, sent as `_locale` and `locale`.
        func getLocale() -> Swift.String?
        /// The device manufacturer, sent as `_manufacturer`.
        func getManufacturer() -> Swift.String?
        /// The name of the operating system, sent as `_os`.
        func getOS() -> Swift.String?
        /// The version of the operating system, sent as `_os_version`.
        func getOSVersion() -> Swift.String?
        /// The OpenGL ES major version, sent with crash reports as `_opengl`.
        func getOpenGL() -> Swift.String?
        /// The screen orientation, such as `"Portrait"` or `"Landscape"`, sent with crash reports as `_orientation`.
        func getOrientation() -> Swift.String?
        /// The RAM in use in megabytes, sent with crash reports as `_ram_current`.
        func getRamCurrent() -> Swift.String?
        /// The total RAM of the device in megabytes, sent with crash reports as `_ram_total`.
        func getRamTotal() -> Swift.String?
        /// The screen resolution in pixels as `"WxH"`, sent as `_resolution`.
        func getResolution() -> Swift.String?
        /// How long the SDK has been running in seconds, sent with crash reports as `_run`.
        func getRunningTime() -> Swift.String?
        /// The store the app was installed from, sent as `_store`.
        func getStore() -> Swift.String?
        /// The offset of the device's time zone from UTC in minutes, sent as `tz`.
        func getTimezoneOffset() -> Swift.String?
        /// The total RAM of the device in megabytes.
        func getTotalRAM() -> Swift.String?
        /// `"true"` when the device has a hinge, as foldables do, sent as `_has_hinge`.
        func hasHinge() -> Swift.String?
        /// `"true"` when the device's sound is muted, sent with crash reports as `_muted`.
        func isMuted() -> Swift.String?
        /// `"true"` when the device has a network connection, sent with crash reports as `_online`.
        func isOnline() -> Swift.String?
        /// `"true"` when the device is rooted or jailbroken, sent with crash reports as `_root`.
        func isRooted() -> Swift.String?
    }
    /// Hears how a remote config download ended. On Android and iOS it is called on the main thread.
    public protocol RCDownloadCallback: KotlinRuntime.KotlinBase, ExportedKotlinPackages.ly.count.kmp.sdk._RCDownloadCallback {
        /// Called after a remote config download finished
        /// 
        /// - Parameters:
        ///   - downloadResult: provides an enum for the result of the download request
        ///   - error: provides an error string if it exists
        ///   - fullValueUpdate: true when every key was downloaded, which replaced the stored values; false when some
        ///     keys were asked for or omitted
        ///   - downloadedValues: the values the download brought, null when it brought none
        func callback(
            downloadResult: ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult,
            error: Swift.String?,
            fullValueUpdate: Swift.Bool,
            downloadedValues: ([Swift.String: ExportedKotlinPackages.ly.count.kmp.sdk.RCData])?
        ) -> Swift.Void
    }
    /// Hears how an A/B test variant or experiment download, or an enrollment into a variant, ended. On Android and iOS
    /// it is called on the main thread.
    public protocol RCVariantCallback: KotlinRuntime.KotlinBase, ExportedKotlinPackages.ly.count.kmp.sdk._RCVariantCallback {
        /// Called after fetching A/B test variants (can be used while fetching the experiment information too)
        /// 
        /// - Parameters:
        ///   - rResult: provides an enum for the result of the download request
        ///   - error: provides an error string if it exists
        func callback(
            rResult: ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult,
            error: Swift.String?
        ) -> Swift.Void
    }
    /// Hears the result of a remote config update.
    @available(*, deprecated, message: "No SDK call takes this callback any more. Use RCDownloadCallback with the remote config download calls, or register it with CountlyConfig.RemoteConfigRegisterGlobalCallback.")
    public protocol RemoteConfigCallback: KotlinRuntime.KotlinBase, ExportedKotlinPackages.ly.count.kmp.sdk._RemoteConfigCallback {
        /// Called after receiving remote config update result
        /// 
        /// - Parameters:
        ///   - error: if is null, it means that no errors were encountered
        func callback(
            error: Swift.String?
        ) -> Swift.Void
    }
    /// Generates unique ID values, for example for events and views.
    public protocol SafeIDGenerator: KotlinRuntime.KotlinBase, ExportedKotlinPackages.ly.count.kmp.sdk._SafeIDGenerator {
        /// Returns a new ID value.
        func GenerateValue() -> Swift.String
    }
    @objc(_ExportedKotlinPackages_ly_count_kmp_sdk_CrashFilterCallback)
    public protocol _CrashFilterCallback {
    }
    @objc(_ExportedKotlinPackages_ly_count_kmp_sdk_ExplicitStorageCallback)
    public protocol _ExplicitStorageCallback {
    }
    @objc(_ExportedKotlinPackages_ly_count_kmp_sdk_GlobalCrashFilterCallback)
    public protocol _GlobalCrashFilterCallback {
    }
    @objc(_ExportedKotlinPackages_ly_count_kmp_sdk_MetricProvider)
    public protocol _MetricProvider {
    }
    @objc(_ExportedKotlinPackages_ly_count_kmp_sdk_RCDownloadCallback)
    public protocol _RCDownloadCallback {
    }
    @objc(_ExportedKotlinPackages_ly_count_kmp_sdk_RCVariantCallback)
    public protocol _RCVariantCallback {
    }
    @objc(_ExportedKotlinPackages_ly_count_kmp_sdk_RemoteConfigCallback)
    public protocol _RemoteConfigCallback {
    }
    @objc(_ExportedKotlinPackages_ly_count_kmp_sdk_SafeIDGenerator)
    public protocol _SafeIDGenerator {
    }
    @available(*, deprecated, message: "No SDK call takes this callback. Filter crashes with GlobalCrashFilterCallback, through ConfigCrashes.setGlobalCrashFilterCallback.")
    public protocol __CrashFilterCallback: KotlinRuntimeSupport._KotlinBridgeable {
    }
    public protocol __ExplicitStorageCallback: KotlinRuntimeSupport._KotlinBridgeable {
    }
    public protocol __GlobalCrashFilterCallback: KotlinRuntimeSupport._KotlinBridgeable {
    }
    public protocol __MetricProvider: KotlinRuntimeSupport._KotlinBridgeable {
    }
    public protocol __RCDownloadCallback: KotlinRuntimeSupport._KotlinBridgeable {
    }
    public protocol __RCVariantCallback: KotlinRuntimeSupport._KotlinBridgeable {
    }
    @available(*, deprecated, message: "No SDK call takes this callback any more. Use RCDownloadCallback with the remote config download calls, or register it with CountlyConfig.RemoteConfigRegisterGlobalCallback.")
    public protocol __RemoteConfigCallback: KotlinRuntimeSupport._KotlinBridgeable {
    }
    public protocol __SafeIDGenerator: KotlinRuntimeSupport._KotlinBridgeable {
    }
    /// The keys of the user IDs given for indirect attribution, as in [ModuleAttribution.Attribution.recordIndirectAttribution].
    public final class AttributionIndirectKey: KotlinRuntime.KotlinBase {
        /// The key of the user's advertising ID.
        public var AdvertisingID: Swift.String {
            get {
                return ly_count_kmp_sdk_AttributionIndirectKey_AdvertisingID_get(self.__externalRCRef())
            }
        }
        public static var shared: ExportedKotlinPackages.ly.count.kmp.sdk.AttributionIndirectKey {
            get {
                return ExportedKotlinPackages.ly.count.kmp.sdk.AttributionIndirectKey.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_AttributionIndirectKey_get())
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
    /// Performance monitoring options, set through [CountlyConfig.apm].
    public final class ConfigApm: KotlinRuntime.KotlinBase {
        /// Performance monitoring options, set through [CountlyConfig.apm].
        public override init() {
            let __kt = ly_count_kmp_sdk_ConfigApm_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_ConfigApm_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer__(__kt); return () }()
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// Enable the recording of the app start time
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func enableAppStartTimeTracking() -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigApm {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigApm.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigApm_enableAppStartTimeTracking(self.__externalRCRef()))
        }
        /// Enable the recording of the app foreground / background state
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func enableForegroundBackgroundTracking() -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigApm {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigApm.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigApm_enableForegroundBackgroundTracking(self.__externalRCRef()))
        }
        /// Set to manually trigger the moment when the app has finished loading
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func enableManualAppLoadedTrigger() -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigApm {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigApm.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigApm_enableManualAppLoadedTrigger(self.__externalRCRef()))
        }
        /// Override the app start timestamp in case you have a more precise way to measure it. The timestamp is a time
        /// of the device's clock: with a timestamp offset set, it is sent moved back by the offset, as the SDK's own
        /// times are.
        /// 
        /// - Parameters:
        ///   - appStartTimestampOverride: The timestamp to use as the app start timestamp
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func setAppStartTimestampOverride(
            appStartTimestampOverride: Swift.Int64
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigApm {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigApm.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigApm_setAppStartTimestampOverride__TypesOfArguments__Swift_Int64__(self.__externalRCRef(), appStartTimestampOverride))
        }
    }
    /// Crash reporting options, set through [CountlyConfig.crashes].
    public final class ConfigCrashes: KotlinRuntime.KotlinBase {
        /// Crash reporting options, set through [CountlyConfig.crashes].
        public override init() {
            let __kt = ly_count_kmp_sdk_ConfigCrashes_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_ConfigCrashes_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer__(__kt); return () }()
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// Call to enable uncaught crash reporting
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func enableCrashReporting() -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigCrashes {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigCrashes.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigCrashes_enableCrashReporting(self.__externalRCRef()))
        }
        /// Makes every crash report carry the stack traces of the app's other threads too. Only the JVM and Android can
        /// read them; on iOS a crash report carries the crashing thread's stack trace alone.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func enableRecordAllThreadsWithCrash() -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigCrashes {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigCrashes.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigCrashes_enableRecordAllThreadsWithCrash(self.__externalRCRef()))
        }
        /// Set custom crash segmentation which will be added to all recorded crashes
        /// 
        /// - Parameters:
        ///   - crashSegment: segmentation information. Accepted values are "Integer", "String", "Double", "Boolean"
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func setCustomCrashSegmentation(
            crashSegment: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigCrashes {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigCrashes.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigCrashes_setCustomCrashSegmentation__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), crashSegment.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil))
        }
        /// - Parameters:
        ///   - callback: the callback that will be called for each crash, allowing you to filter it
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func setGlobalCrashFilterCallback(
            callback: (any ExportedKotlinPackages.ly.count.kmp.sdk.GlobalCrashFilterCallback)?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigCrashes {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigCrashes.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigCrashes_setGlobalCrashFilterCallback__TypesOfArguments__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_GlobalCrashFilterCallback___(self.__externalRCRef(), callback.map { it in it.__externalRCRef() } ?? nil))
        }
    }
    /// Experimental settings, reached through [CountlyConfig.experimental].
    /// 
    /// This is an EXPERIMENTAL feature, and it can have breaking changes.
    public final class ConfigExperimental: KotlinRuntime.KotlinBase {
        /// Experimental settings, reached through [CountlyConfig.experimental].
        /// 
        /// This is an EXPERIMENTAL feature, and it can have breaking changes.
        public override init() {
            let __kt = ly_count_kmp_sdk_ConfigExperimental_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_ConfigExperimental_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer__(__kt); return () }()
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// This will enabled view name recording for previous view name for views
        /// and current view name for events.
        /// 
        /// This is an EXPERIMENTAL feature, and it can have breaking changes.
        /// 
        /// - Returns: ConfigExperimental instance for chaining
        public func enablePreviousNameRecording() -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigExperimental {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigExperimental.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigExperimental_enablePreviousNameRecording(self.__externalRCRef()))
        }
        /// This will enable visibility tracking for events and views.
        /// This will track at the view or event creation time, if the app is in the foreground or background.
        /// 
        /// This is an EXPERIMENTAL feature, and it can have breaking changes.
        /// 
        /// - Returns: ConfigExperimental instance for chaining
        public func enableVisibilityTracking() -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigExperimental {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigExperimental.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigExperimental_enableVisibilityTracking(self.__externalRCRef()))
        }
    }
    /// Limits the SDK applies to recorded data. Data over a limit is truncated or dropped, as each setter
    /// describes. A limit that is not set uses the SDK's default.
    public final class ConfigSdkInternalLimits: KotlinRuntime.KotlinBase {
        /// Limits the SDK applies to recorded data. Data over a limit is truncated or dropped, as each setter
        /// describes. A limit that is not set uses the SDK's default.
        public override init() {
            let __kt = ly_count_kmp_sdk_ConfigSdkInternalLimits_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_ConfigSdkInternalLimits_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer__(__kt); return () }()
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// Set the maximum amount of breadcrumbs that can be recorded.
        /// After exceeding the limit, the oldest values will be removed.
        /// Default value is 100.
        /// 
        /// - Parameters:
        ///   - maxBreadcrumbCount: to set
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func setMaxBreadcrumbCount(
            maxBreadcrumbCount: Swift.Int32
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigSdkInternalLimits_setMaxBreadcrumbCount__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), maxBreadcrumbCount))
        }
        /// Set the maximum key length for keys used internally. This affects things like: event names, view names,
        /// custom trace key name (APM), custom metric key (APM), segmentation keys, custom user property keys, custom user property keys
        /// that are used for property modifiers (mul, push, pull, set, increment, etc)
        /// Default value is 128.
        /// 
        /// - Parameters:
        ///   - maxKeyLength: to set
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func setMaxKeyLength(
            maxKeyLength: Swift.Int32
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigSdkInternalLimits_setMaxKeyLength__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), maxKeyLength))
        }
        /// Sets how many segmentation values can be recorded when recording an event or view.
        /// Values exceeding this count will be ignored. The default value is 100 developer entries.
        /// 
        /// - Parameters:
        ///   - maxSegmentationValues: to set
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func setMaxSegmentationValues(
            maxSegmentationValues: Swift.Int32
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigSdkInternalLimits_setMaxSegmentationValues__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), maxSegmentationValues))
        }
        /// Set the maximum length of a stack trace line. Longer lines are truncated.
        /// Default value is 200.
        /// 
        /// - Parameters:
        ///   - maxStackTraceLineLength: to set
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func setMaxStackTraceLineLength(
            maxStackTraceLineLength: Swift.Int32
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigSdkInternalLimits_setMaxStackTraceLineLength__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), maxStackTraceLineLength))
        }
        /// Set the maximum amount of stack trace lines that can be recorded per thread.
        /// Default value is 30.
        /// 
        /// - Parameters:
        ///   - maxStackTraceLinesPerThread: to set
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func setMaxStackTraceLinesPerThread(
            maxStackTraceLinesPerThread: Swift.Int32
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigSdkInternalLimits_setMaxStackTraceLinesPerThread__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), maxStackTraceLinesPerThread))
        }
        /// Set the maximum value size for values used internally.
        /// - segmentation value in case of strings (for all features)
        /// - custom user property string value
        /// - user profile named key (username, email, etc) string values. Except "picture" field, that has a limit of 4096 chars
        /// - custom user property modifier string values. For example, for modifiers like "push", "pull", "setOnce", etc.
        /// - breadcrumb text
        /// - manual feedback widget reporting fields (reported as event)
        /// - rating widget response (reported as event)
        /// Default value is 256.
        /// If those values exceed the set limit, they will be truncated.
        /// 
        /// - Parameters:
        ///   - maxValueSize: to set
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func setMaxValueSize(
            maxValueSize: Swift.Int32
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigSdkInternalLimits_setMaxValueSize__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), maxValueSize))
        }
        /// Set the maximum size of the user profile picture URL or path, which is not covered by
        /// [setMaxValueSize] because a picture URL is regularly longer than any other value.
        /// Default value is 4096.
        /// If the picture value exceeds the set limit, it will be truncated.
        /// 
        /// - Parameters:
        ///   - maxValueSizePicture: to set
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public func setMaxValueSizePicture(
            maxValueSizePicture: Swift.Int32
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ConfigSdkInternalLimits_setMaxValueSizePicture__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), maxValueSizePicture))
        }
    }
    /// An instance of the Countly SDK. Get the shared instance with [sharedInstance], or a named one with [instance],
    /// initialise it with [init], and reach each feature through its accessor, such as [consent] or [deviceId].
    public final class Countly: KotlinRuntime.KotlinBase {
        /// The push providers of an Android app. A push token is sent to the server with the provider that gave it.
        public enum CountlyMessagingProvider: KotlinRuntimeSupport._KotlinBridgeable, Swift.CaseIterable, Swift.LosslessStringConvertible, Swift.RawRepresentable {
            case FCM
            case HMS
            public var description: Swift.String {
                get {
                    switch self {
                    case .FCM: "FCM"
                    case .HMS: "HMS"
                    default: fatalError()
                    }
                }
            }
            public var rawValue: Swift.Int32 {
                get {
                    switch self {
                    case .FCM: 0
                    case .HMS: 1
                    default: fatalError()
                    }
                }
            }
            public init?(
                _ description: Swift.String
            ) {
                switch description {
                case "FCM": self = .FCM
                case "HMS": self = .HMS
                default: return nil
                }
            }
            public init?(
                rawValue: Swift.Int32
            ) {
                guard 0..<2 ~= rawValue else { return nil }
                self = CountlyMessagingProvider.allCases[Int(rawValue)]
            }
            public init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                switch ly_count_kmp_sdk_Countly_CountlyMessagingProvider_ordinal(__externalRCRefUnsafe) {
                case 0: self = .FCM
                case 1: self = .HMS
                default: fatalError()
                }
            }
            public func __externalRCRef() -> Swift.UnsafeMutableRawPointer {
                return switch self {
                case .FCM: ly_count_kmp_sdk_Countly_CountlyMessagingProvider_FCM()
                case .HMS: ly_count_kmp_sdk_Countly_CountlyMessagingProvider_HMS()
                default: fatalError()
                }
            }
        }
        /// The shared instance, the instances registered by name, and their shared constants.
        public final class Companion: KotlinRuntime.KotlinBase {
            /// The name the shared instance is registered under.
            public var DEFAULT_NAME: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_Companion_DEFAULT_NAME_get(self.__externalRCRef())
                }
            }
            public static var shared: ExportedKotlinPackages.ly.count.kmp.sdk.Countly.Companion {
                get {
                    return ExportedKotlinPackages.ly.count.kmp.sdk.Countly.Companion.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_Companion_get())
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
            /// The instance registered under [name], or null when there is none; the shared instance for a null or empty name.
            public func getInstance(
                name: Swift.String?
            ) -> ExportedKotlinPackages.ly.count.kmp.sdk.Countly? {
                return { switch ly_count_kmp_sdk_Countly_Companion_getInstance__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), name ?? nil) { case nil: .none; case let res?: ExportedKotlinPackages.ly.count.kmp.sdk.Countly.__createClassWrapper(externalRCRef: res); } }()
            }
            /// Halts every registered instance, erasing what each stored.
            public func haltAllInstances() -> Swift.Void {
                return { ly_count_kmp_sdk_Countly_Companion_haltAllInstances(self.__externalRCRef()); return () }()
            }
            /// The instance registered under [name], created on first use; the shared instance for a null or empty
            /// name. Each named instance keeps its own storage, device ID and request queue. The dumps of native crashes
            /// are the process's and not an instance's, so the shared instance reports them and a named one leaves them.
            public func instance(
                name: Swift.String?
            ) -> ExportedKotlinPackages.ly.count.kmp.sdk.Countly {
                return ExportedKotlinPackages.ly.count.kmp.sdk.Countly.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_Companion_instance__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), name ?? nil))
            }
            /// The names of the registered instances.
            public func listInstances() -> [Swift.String] {
                return ly_count_kmp_sdk_Countly_Companion_listInstances(self.__externalRCRef()) as! Swift.Array<Swift.String>
            }
            /// Stops the instance registered under [name] and takes it out of the registry; what it stored is kept. The
            /// shared instance can not be removed.
            public func removeInstance(
                name: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_Countly_Companion_removeInstance__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), name ?? nil); return () }()
            }
            /// The shared instance, registered under [DEFAULT_NAME].
            public func sharedInstance() -> ExportedKotlinPackages.ly.count.kmp.sdk.Countly {
                return ExportedKotlinPackages.ly.count.kmp.sdk.Countly.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_Companion_sharedInstance(self.__externalRCRef()))
            }
        }
        /// The names of the features consent is given to.
        public final class CountlyFeatureNames: KotlinRuntime.KotlinBase {
            /// Performance monitoring: custom traces, network traces and the app start time.
            public var apm: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_apm_get(self.__externalRCRef())
                }
            }
            /// Campaign attribution, direct and indirect.
            public var attribution: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_attribution_get(self.__externalRCRef())
                }
            }
            /// Clicks; with [scrolls], the action events reported for heatmaps.
            public var clicks: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_clicks_get(self.__externalRCRef())
                }
            }
            /// Content and journeys, which the SDK does not support yet.
            public var content: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_content_get(self.__externalRCRef())
                }
            }
            /// Crash reports, of handled and unhandled exceptions.
            public var crashes: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_crashes_get(self.__externalRCRef())
                }
            }
            /// The events the app records, timed ones included.
            public var events: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_events_get(self.__externalRCRef())
                }
            }
            /// Feedback widgets: surveys, NPS and rating widgets.
            public var feedback: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_feedback_get(self.__externalRCRef())
                }
            }
            /// The user's location. Without this consent the SDK sends no location and asks the server to erase the one it
            /// has.
            public var location: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_location_get(self.__externalRCRef())
                }
            }
            /// The device metrics sent on their own, through `requestQueue().recordMetrics`, and with the health check.
            public var metrics: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_metrics_get(self.__externalRCRef())
                }
            }
            /// Push notifications: the push token, the server's messages the SDK shows, and the actions on them.
            public var push: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_push_get(self.__externalRCRef())
                }
            }
            /// Remote config and A/B testing.
            public var remoteConfig: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_remoteConfig_get(self.__externalRCRef())
                }
            }
            /// Scrolls; with [clicks], the action events reported for heatmaps.
            public var scrolls: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_scrolls_get(self.__externalRCRef())
                }
            }
            /// Sessions: their begin, update and end requests.
            public var sessions: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_sessions_get(self.__externalRCRef())
                }
            }
            public static var shared: ExportedKotlinPackages.ly.count.kmp.sdk.Countly.CountlyFeatureNames {
                get {
                    return ExportedKotlinPackages.ly.count.kmp.sdk.Countly.CountlyFeatureNames.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_CountlyFeatureNames_get())
                }
            }
            /// Ratings: the results of rating widgets and the rating events.
            public var starRating: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_starRating_get(self.__externalRCRef())
                }
            }
            /// The user's profile, and the orientation the app is in.
            public var users: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_users_get(self.__externalRCRef())
                }
            }
            /// Views, recorded by the app or tracked automatically.
            public var views: Swift.String {
                get {
                    return ly_count_kmp_sdk_Countly_CountlyFeatureNames_views_get(self.__externalRCRef())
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
        /// The name of the SDK sent with every request.
        public var COUNTLY_SDK_NAME: Swift.String {
            get {
                return ly_count_kmp_sdk_Countly_COUNTLY_SDK_NAME_get(self.__externalRCRef())
            }
            set {
                return { ly_count_kmp_sdk_Countly_COUNTLY_SDK_NAME_set__TypesOfArguments__Swift_String__(self.__externalRCRef(), newValue); return () }()
            }
        }
        /// The version of the SDK sent with every request.
        public var COUNTLY_SDK_VERSION_STRING: Swift.String {
            get {
                return ly_count_kmp_sdk_Countly_COUNTLY_SDK_VERSION_STRING_get(self.__externalRCRef())
            }
            set {
                return { ly_count_kmp_sdk_Countly_COUNTLY_SDK_VERSION_STRING_set__TypesOfArguments__Swift_String__(self.__externalRCRef(), newValue); return () }()
            }
        }
        /// The instance's logger.
        public var L: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog {
            get {
                return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_L_get(self.__externalRCRef()))
            }
        }
        /// Whether the instance is initialised: true from the end of [init] until [halt] or [stop].
        public var initialized: any KotlinCoroutineSupport.KotlinTypedStateFlow<Swift.Bool> {
            get {
                return KotlinCoroutineSupport._KotlinTypedStateFlowImpl<Swift.Bool>.create(KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_Countly_initialized_get(self.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow, Swift.Bool.Type.self)
            }
        }
        /// Every line the instance logs, while it is collected; nothing is replayed to a late collector. A collector that
        /// falls behind, as one on a busy main thread can, gets the newest 64 lines it has not taken, and the older ones are
        /// dropped for it.
        public var logMessages: any KotlinCoroutineSupport.KotlinTypedSharedFlow<ExportedKotlinPackages.ly.count.kmp.sdk.LogMessage> {
            get {
                return KotlinCoroutineSupport._KotlinTypedSharedFlowImpl<ExportedKotlinPackages.ly.count.kmp.sdk.LogMessage>.create(KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_Countly_logMessages_get(self.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.SharedFlow.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.SharedFlow, ExportedKotlinPackages.ly.count.kmp.sdk.LogMessage.Type.self)
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// Performance monitoring: custom traces, network request traces, and the moment the app finished loading for the
        /// app start time.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func apm() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleAPM.Apm {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleAPM.Apm.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_apm(self.__externalRCRef()))
        }
        /// The user's attribution: the campaign that brought them, and their advertising IDs.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func attribution() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleAttribution.Attribution {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleAttribution.Attribution.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_attribution(self.__externalRCRef()))
        }
        /// The consent the app's user gave, by feature.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func consent() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleConsent.Consent {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleConsent.Consent.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_consent(self.__externalRCRef()))
        }
        /// The crashes: handled and unhandled exceptions, and the breadcrumbs a crash report carries.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func crashes() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleCrash.Crashes {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleCrash.Crashes.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_crashes(self.__externalRCRef()))
        }
        /// The device ID and its type.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func deviceId() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleDeviceId.DeviceId {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleDeviceId.DeviceId.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_deviceId(self.__externalRCRef()))
        }
        /// The events: custom events, past events and timed events.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func events() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleEvents.Events {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleEvents.Events.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_events(self.__externalRCRef()))
        }
        /// The feedback widgets the app shows with its own interface: their list, their data and their results.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func feedback() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.Feedback {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.Feedback.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_feedback(self.__externalRCRef()))
        }
        /// Stops the instance and erases what it stored, its device ID included, so that the next init starts as a new
        /// user. A request already on its way is still sent.
        public func halt() -> Swift.Void {
            return { ly_count_kmp_sdk_Countly_halt(self.__externalRCRef()); return () }()
        }
        /// Whether the app's first activity start reached the instance.
        public func hasBeenCalledOnStart() -> Swift.Bool {
            return ly_count_kmp_sdk_Countly_hasBeenCalledOnStart(self.__externalRCRef())
        }
        /// Initialises the instance with [config]; must be called before the instance is used. A second call while the
        /// instance runs changes nothing.
        /// 
        /// - Throws:
        ///   - `IllegalArgumentException`: when the config has no context, no valid server URL or no app key
        public func `init`(
            config: ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.Countly {
            return ExportedKotlinPackages.ly.count.kmp.sdk.Countly.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_init__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_CountlyConfig__(self.__externalRCRef(), config.__externalRCRef()))
        }
        /// Whether [init] has been called and the instance was not halted or stopped since.
        public func isInitialized() -> Swift.Bool {
            return ly_count_kmp_sdk_Countly_isInitialized(self.__externalRCRef())
        }
        /// Whether console logging is on.
        public func isLoggingEnabled() -> Swift.Bool {
            return ly_count_kmp_sdk_Countly_isLoggingEnabled(self.__externalRCRef())
        }
        /// The user's location: setting it, sent with the first session or on its own, and disabling it.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func location() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLocation.Location {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLocation.Location.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_location(self.__externalRCRef()))
        }
        /// The rating widgets the app shows with its own interface: recording their results.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func ratings() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleRatings.Ratings {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleRatings.Ratings.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_ratings(self.__externalRCRef()))
        }
        /// The remote config: downloading, reading and clearing its values, the A/B tests of their keys, and the calls
        /// meant for testing A/B test experiments.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func remoteConfig() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleRemoteConfig.RemoteConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleRemoteConfig.RemoteConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_remoteConfig(self.__externalRCRef()))
        }
        /// The request queue: what is sent, where to, and how the stored requests are kept.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func requestQueue() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleRequestQueue.RequestQueue {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleRequestQueue.RequestQueue.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_requestQueue(self.__externalRCRef()))
        }
        /// The sessions, for manual session control: beginning, updating and ending them, and whether one is running.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func sessions() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleSessions.Sessions {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleSessions.Sessions.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_sessions(self.__externalRCRef()))
        }
        /// Turns console logging on or off; it stays off in production builds when the config asks for that.
        public func setLoggingEnabled(
            enableLogging: Swift.Bool
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_Countly_setLoggingEnabled__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), enableLogging); return () }()
        }
        /// Stops the instance and keeps what it stored: the next init sends the requests that are still queued. A
        /// request already on its way is still sent, with the requests queued behind it; in explicit storage mode those
        /// wait for the next init.
        public func stop() -> Swift.Void {
            return { ly_count_kmp_sdk_Countly_stop(self.__externalRCRef()); return () }()
        }
        /// The user profile: the user's predefined and custom properties and the changes to custom properties, sent with
        /// the next save.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func userProfile() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleUserProfile.UserProfile {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleUserProfile.UserProfile.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_userProfile(self.__externalRCRef()))
        }
        /// The views: views started and stopped by name or ID, paused and resumed, and their segmentation.
        /// 
        /// - Throws:
        ///   - `IllegalStateException`: before [init]
        public func views() -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleViews.Views {
            return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleViews.Views.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_Countly_views(self.__externalRCRef()))
        }
    }
    /// The settings a Countly instance is initialised with. Create one, set what the app needs through
    /// the chained setters, and pass it to init.
    open class CountlyConfig: KotlinRuntime.KotlinBase {
        /// APM configuration interface to be used with CountlyConfig
        public final var apm: ExportedKotlinPackages.ly.count.kmp.sdk.ConfigApm {
            get {
                return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigApm.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_apm_get(self.__externalRCRef()))
            }
        }
        /// Crash Reporting configuration interface to be used with CountlyConfig
        public final var crashes: ExportedKotlinPackages.ly.count.kmp.sdk.ConfigCrashes {
            get {
                return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigCrashes.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_crashes_get(self.__externalRCRef()))
            }
        }
        /// Experimental configuration interface to be used with CountlyConfig
        /// 
        /// This is an EXPERIMENTAL feature, and it can have breaking changes.
        public final var experimental: ExportedKotlinPackages.ly.count.kmp.sdk.ConfigExperimental {
            get {
                return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigExperimental.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_experimental_get(self.__externalRCRef()))
            }
        }
        /// SDK Internal Limits configuration interface to be used with CountlyConfig
        public final var sdkInternalLimits: ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits {
            get {
                return ExportedKotlinPackages.ly.count.kmp.sdk.ConfigSdkInternalLimits.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_sdkInternalLimits_get(self.__externalRCRef()))
            }
        }
        public override init() {
             let __kt: Swift.UnsafeMutableRawPointer!
             if Self.self == ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.self {
                 __kt = ly_count_kmp_sdk_CountlyConfig_init_allocate()
             } else {
                 __kt = _kotlinAllocInstanceForSwiftSubclass(Self.self)
             }
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_CountlyConfig_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer__(__kt); return () }()
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// Creates a config for the app with [appKey] on the Countly server at [serverURL].
        /// 
        /// - Parameters:
        ///   - appKey: app key for the application being tracked
        ///   - serverURL: URL of the Countly server to submit data to
        public init(
            appKey: Swift.String,
            serverURL: Swift.String
        ) {
             let __kt: Swift.UnsafeMutableRawPointer!
             if Self.self == ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.self {
                 __kt = ly_count_kmp_sdk_CountlyConfig_init_allocate()
             } else {
                 __kt = _kotlinAllocInstanceForSwiftSubclass(Self.self)
             }
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_CountlyConfig_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_String_Swift_String__(__kt, appKey, serverURL); return () }()
        }
        /// Calling this adds global listeners for remote config download callbacks.
        /// Calling this multiple times would add multiple listeners
        /// 
        /// - Parameters:
        ///   - callback: The callback that will be called after a remote config download finished
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func RemoteConfigRegisterGlobalCallback(
            callback: any ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_RemoteConfigRegisterGlobalCallback__TypesOfArguments__anyU20ExportedKotlinPackages_ly_count_kmp_sdk_RCDownloadCallback__(self.__externalRCRef(), callback.__externalRCRef()))
        }
        /// Allows you to add custom header key/value pairs to each request
        /// 
        /// The config keeps a copy of these entries, so changing the map you passed in afterwards has
        /// no effect on the requests the SDK sends. To change a header while the SDK is running - rotating an
        /// authorization token, for example - use the request queue's `addCustomNetworkRequestHeaders`.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func addCustomNetworkRequestHeaders(
            customHeaderValues: ([Swift.String: Swift.String])?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_addCustomNetworkRequestHeaders__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_String____(self.__externalRCRef(), customHeaderValues ?? nil))
        }
        /// Disable the back off mechanism
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func disableBackoffMechanism() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_disableBackoffMechanism(self.__externalRCRef()))
        }
        /// Disable the gradual request cleaner. By default when the request queue exceeds the configured
        /// maximum size, only a limited number of the oldest requests are removed per cleanup cycle
        /// (capped by an internal loop limit of 100) to gradually shrink the queue. Calling this method changes
        /// the behavior so that whenever the queue exceeds the maximum size, all overflowing requests
        /// (plus one extra slot for the new request) are removed in a single operation.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func disableGradualRequestCleaner() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_disableGradualRequestCleaner(self.__externalRCRef()))
        }
        /// Disable the health check request that the SDK sends to the server once per initialization.
        /// That request reports the SDK's error and warning log counts, the last failed request's status code and error, and back off counts.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func disableHealthCheck() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_disableHealthCheck(self.__externalRCRef()))
        }
        /// Disable the SDK behavior settings update calls to the server
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func disableSDKBehaviorSettingsUpdates() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_disableSDKBehaviorSettingsUpdates(self.__externalRCRef()))
        }
        /// Call this if you want the SDK to keep its console logging disabled
        /// when the host app is built as a production build, even if
        /// logging was enabled through [setLoggingEnabled] or through the
        /// runtime call to enable logging on the Countly instance.
        /// This only affects console output. A log listener provided
        /// through [setLogListener] keeps receiving logs.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func disableSDKLoggingInProduction() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_disableSDKLoggingInProduction(self.__externalRCRef()))
        }
        /// Disable storing the default push consent on initialization.
        /// When consent is not required, the SDK stores at each initialization that push consent is given, so that a push
        /// message which arrives while the SDK is not initialized is shown. With this setting it stores nothing then. When
        /// consent is required, the push consent the user gave or removed is stored either way.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func disableStoringDefaultPushConsent() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_disableStoringDefaultPushConsent(self.__externalRCRef()))
        }
        /// Disable view restart when manual view recording is done.
        /// By default, when automatic view tracking is not enabled, the views the app records end as the app goes to the
        /// background and start again as it comes back, so that their durations count the time in the foreground. With
        /// this option the views the app records keep running through the background and are not restarted.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func disableViewRestartForManualRecording() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_disableViewRestartForManualRecording(self.__externalRCRef()))
        }
        /// Enable short names for automatic view tracking
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enableAutomaticViewShortNames() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enableAutomaticViewShortNames(self.__externalRCRef()))
        }
        /// Enable automatic view tracking. The SDK records a view for each screen of the app that comes into view, which
        /// needs the platform to name its screens: on Android each Activity is a view, and on iOS each view controller
        /// that appears. On the JVM the SDK logs a warning at init and records only the views the app starts.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enableAutomaticViewTracking() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enableAutomaticViewTracking(self.__externalRCRef()))
        }
        /// Allows certificate pinning, as the form that takes an array does, with the SSL certificates in a list.
        /// 
        /// - Parameters:
        ///   - certificates: List of SSL certificates
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enableCertificatePinning(
            certificates: [Swift.String]
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enableCertificatePinning__TypesOfArguments__Swift_Array_Swift_String___(self.__externalRCRef(), certificates))
        }
        /// Clear the device ID that a previous SDK run stored, so that this init resolves a device ID the same way a
        /// first init does: the value given to [setDeviceId] is used if there is one, otherwise the SDK
        /// generates a new one. Without this, a stored device ID is sticky and a device ID given on a later init is
        /// ignored.
        /// 
        /// Only the device ID is cleared. No merge request is sent, and data that is still pending on the device, such
        /// as unsent events and requests held back by temporary ID mode, is sent under the newly resolved device ID.
        /// 
        /// The cleared device ID can't be recovered. Leaving this enabled in a released app creates a new user on every
        /// app start, so it is meant for development and debugging.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enableClearStoredDeviceId() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enableClearStoredDeviceId(self.__externalRCRef()))
        }
        /// If this mode is enabled then the SDK not write the request and event queues to disk
        /// until the explicit write signal is given.
        /// 
        /// The explicit write signal is given with the request queue's `esWriteCachesToPersistence`.
        /// 
        /// If not used properly, this mode will lead to data loss or data duplication.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enableExplicitStorageMode() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enableExplicitStorageMode(self.__externalRCRef()))
        }
        /// Makes the app begin, update and end sessions itself, instead of the SDK following the app
        /// coming to and leaving the foreground. On the JVM, sessions are manual by default.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enableManualSessionControl() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enableManualSessionControl(self.__externalRCRef()))
        }
        /// With manual session control, the app begins and ends sessions and the SDK sends the session
        /// updates on its timer.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enableManualSessionControlHybridMode() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enableManualSessionControlHybridMode(self.__externalRCRef()))
        }
        /// Takes over what the platform's official Countly SDK stored in the app, for an app that moves from it to this
        /// SDK: its device ID, the requests it had not sent and, on Android, the events it had not put in a request. The
        /// first init of the default instance does it, once.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enableMigrationFromOfficialSdk() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enableMigrationFromOfficialSdk(self.__externalRCRef()))
        }
        /// Allows public key pinning, as the form that takes an array does, with the SSL public keys in a list.
        /// 
        /// - Parameters:
        ///   - certificates: List of SSL public keys
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enablePublicKeyPinning(
            certificates: [Swift.String]
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enablePublicKeyPinning__TypesOfArguments__Swift_Array_Swift_String___(self.__externalRCRef(), certificates))
        }
        /// Applies the SDK's recommended security hardening in a single call. This SDK shows no
        /// WebView-based UI, so this keeps console logging off in production builds
        /// ([disableSDKLoggingInProduction]).
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enableRecommendedSecuritySettings() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enableRecommendedSecuritySettings(self.__externalRCRef()))
        }
        /// Calling this would enable automatic download triggers for remote config.
        /// This way the SDK would automatically initiate remote config download at specific points.
        /// For example, those include: the SDK finished initializing, device ID is changed, consent is given
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enableRemoteConfigAutomaticTriggers() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enableRemoteConfigAutomaticTriggers(self.__externalRCRef()))
        }
        /// If this option is not enabled then when the device ID is changed without merging, remote config values are
        /// cleared. If this option is enabled then the previous values are not cleared but they are marked as not from the
        /// current user.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enableRemoteConfigValueCaching() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enableRemoteConfigValueCaching(self.__externalRCRef()))
        }
        /// Compress request bodies between 1 KB and 1 MB with gzip before sending them.
        /// The SDK compresses only after the server's SDK behavior settings answer said it reads compressed bodies,
        /// so older servers keep getting plain requests. It needs the SDK behavior settings updates to be on.
        /// A compressed request that the server, or something in front of it, answers without accepting stops compression
        /// until the next SDK behavior settings answer says again that the server reads compressed bodies.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enableRequestCompression() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enableRequestCompression(self.__externalRCRef()))
        }
        /// Starts the SDK with a temporary device ID when no device ID is given: requests are kept on the
        /// device until a device ID is set.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enableTemporaryDeviceIdMode() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enableTemporaryDeviceIdMode(self.__externalRCRef()))
        }
        /// Calling this would enable automatic enrollment of the user to the available experiments when RC is downloaded.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func enrollABOnRCDownload() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_enrollABOnRCDownload(self.__externalRCRef()))
        }
        /// Give consent to all features
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func giveAllConsents() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_giveAllConsents(self.__externalRCRef()))
        }
        /// The app crawler names that should be ignored, as a list.
        /// 
        /// - Parameters:
        ///   - appCrawlerNames: the names to be ignored
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setAppCrawlerNames(
            appCrawlerNames: [Swift.String]
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setAppCrawlerNames__TypesOfArguments__Swift_Array_Swift_String___(self.__externalRCRef(), appCrawlerNames))
        }
        /// app key for the application being tracked; find in the Countly Dashboard under Management &gt; Applications.
        /// Mandatory field.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setAppKey(
            appKey: Swift.String
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setAppKey__TypesOfArguments__Swift_String__(self.__externalRCRef(), appKey))
        }
        /// Sets which features have consent at init, in case consent is required, from a list of their names.
        /// 
        /// - Parameters:
        ///   - featureNames: the names of the features consent is given to at init
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setConsentEnabled(
            featureNames: [Swift.String]
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setConsentEnabled__TypesOfArguments__Swift_Array_Swift_String___(self.__externalRCRef(), featureNames))
        }
        /// unique ID for the device the app is running on; note that null in deviceID means that Countly will fall back to UUID.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setDeviceId(
            deviceID: Swift.String?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setDeviceId__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), deviceID ?? nil))
        }
        /// Report direct user attribution
        /// 
        /// - Parameters:
        ///   - campaignType: the type of the campaign: "countly"
        ///   - campaignData: the campaign's data: a JSON object with the campaign ID as "cid" and, optionally, the
        ///     campaign user ID as "cuid"
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setDirectAttribution(
            campaignType: Swift.String?,
            campaignData: Swift.String?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setDirectAttribution__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_String___(self.__externalRCRef(), campaignType ?? nil, campaignData ?? nil))
        }
        /// Disable location tracking
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setDisableLocation() -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setDisableLocation(self.__externalRCRef()))
        }
        /// Set the threshold for event grouping. Event count that is bellow the
        /// threshold will be sent on update ticks.
        /// 
        /// - Parameters:
        ///   - threshold: the number of queued events at which they are sent
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setEventQueueSizeToSend(
            threshold: Swift.Int32
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setEventQueueSizeToSend__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), threshold))
        }
        /// - Parameters:
        ///   - segmentation: segmentation values that will be added for all recorded views (manual and automatic)
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setGlobalViewSegmentation(
            segmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setGlobalViewSegmentation__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), segmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil))
        }
        /// Set the override for forcing to use HTTP POST for all connections to the server
        /// 
        /// - Parameters:
        ///   - isForced: the flag for the new status, set "true" if you want it to be forced
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setHttpPostForced(
            isForced: Swift.Bool
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setHttpPostForced__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), isForced))
        }
        /// Report indirect user attribution
        /// 
        /// - Parameters:
        ///   - attributionValues: the user's IDs by their type, such as [AttributionIndirectKey.AdvertisingID]
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setIndirectAttribution(
            attributionValues: ([Swift.String: Swift.String?])?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setIndirectAttribution__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_Swift_String_____(self.__externalRCRef(), attributionValues.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil))
        }
        /// Set location parameters.
        /// This will be ignored if set together with `setDisableLocation`
        /// 
        /// - Parameters:
        ///   - countryCode: ISO Country code for the user's country
        ///   - city: Name of the user's city
        ///   - gpsCoordinates: comma separate lat and lng values. For example, "56.42345,123.45325"
        ///   - ipAddress: the user's IP address
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setLocation(
            countryCode: Swift.String?,
            city: Swift.String?,
            gpsCoordinates: Swift.String?,
            ipAddress: Swift.String?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setLocation__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_String__Swift_Optional_Swift_String__Swift_Optional_Swift_String___(self.__externalRCRef(), countryCode ?? nil, city ?? nil, gpsCoordinates ?? nil, ipAddress ?? nil))
        }
        /// Add a log callback that will duplicate all logs done by the SDK.
        /// For each message you will receive the message string and it's targeted log level.
        /// 
        /// - Parameters:
        ///   - logCallback: receives each log line
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setLogListener(
            logCallback: (any ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogCallback)?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setLogListener__TypesOfArguments__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_ModuleLog_LogCallback___(self.__externalRCRef(), logCallback.map { it in it.__externalRCRef() } ?? nil))
        }
        /// Set to true of you want to enable countly internal debugging logs
        /// Those logs will be printed to the console
        /// 
        /// - Parameters:
        ///   - enabled: Set to true of you want to enable countly internal debugging logs
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setLoggingEnabled(
            enabled: Swift.Bool
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setLoggingEnabled__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), enabled))
        }
        /// Set's the new maximum size for the request queue.
        /// 
        /// - Parameters:
        ///   - newMaxSize: Minimum value is "1".
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setMaxRequestQueueSize(
            newMaxSize: Swift.Int32
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setMaxRequestQueueSize__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), newMaxSize))
        }
        /// Set the metrics you want to override or additional custom metrics you want to provide
        /// 
        /// - Parameters:
        ///   - providedMetricOverride: metric keys and the values sent for them
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setMetricOverride(
            providedMetricOverride: ([Swift.String: Swift.String?])?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setMetricOverride__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_Swift_String_____(self.__externalRCRef(), providedMetricOverride.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil))
        }
        /// Set a custom metric provider to override default device metrics.
        /// Only the methods you override will replace the SDK defaults.
        /// Methods that return null will fall back to the SDK's built-in values.
        /// 
        /// - Parameters:
        ///   - metricProvider: Your custom MetricProvider implementation
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setMetricProvider(
            metricProvider: (any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider)?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setMetricProvider__TypesOfArguments__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_MetricProvider___(self.__externalRCRef(), metricProvider.map { it in it.__externalRCRef() } ?? nil))
        }
        /// Sets the salt the SDK adds to each request's checksum, which the server checks to detect
        /// requests that were tampered with.
        /// 
        /// - Parameters:
        ///   - salt: the salt also configured on the server
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setParameterTamperingProtectionSalt(
            salt: Swift.String?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setParameterTamperingProtectionSalt__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), salt ?? nil))
        }
        /// Sends every request of the SDK through a proxy: `host:port` or `http://host:port` names an HTTP proxy,
        /// `socks5://host:port` a SOCKS5 proxy, which is handed the server's host name to resolve. Null or a blank text
        /// means no proxy. The requests go to the server URL, whatever kind the proxy is; an app sends them to the onion
        /// URL ([setServerURLOnion]) by saying so with the second parameter.
        /// 
        /// While the text is none of these, nothing is sent: the requests stay stored and go out once a proxy that can
        /// be read, or none, is set, and so do the fetch of the behavior settings, the automatic download of the remote
        /// config values and the health check. An app whose proxy is not known yet can hold its requests that way.
        /// 
        /// The proxy can be changed while the SDK runs, with `Countly.sharedInstance().requestQueue().setProxy(...)`.
        /// 
        /// - Parameters:
        ///   - proxy: the proxy as a text, or null for none
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setProxy(
            proxy: Swift.String?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setProxy__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), proxy ?? nil))
        }
        /// Sends every request of the SDK through [proxy], as [setProxy] with the proxy alone does, and says which URL of
        /// the server the requests go to: with [useOnionUrl] the onion URL, when one is set ([setServerURLOnion]), and
        /// without it the server URL, whatever kind the proxy is. With an onion URL set the SDK logs which of the two it
        /// is; with none set, it logs a warning when the onion URL is chosen.
        /// 
        /// An app whose users run Tor or name a SOCKS5 proxy of their own tells the two apart that way: only the one of
        /// Tor reaches an onion service. So does an app that reaches Tor through an HTTP proxy, or on a device whose whole
        /// network is Tor's.
        /// 
        /// The proxy and the choice can be changed while the SDK runs, with
        /// `Countly.sharedInstance().requestQueue().setProxy(...)`.
        /// 
        /// - Parameters:
        ///   - proxy: the proxy as a text, or null for none
        ///   - useOnionUrl: true to send to the onion URL, false to send to the server URL
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setProxy(
            proxy: Swift.String?,
            useOnionUrl: Swift.Bool
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setProxy__TypesOfArguments__Swift_Optional_Swift_String__Swift_Bool__(self.__externalRCRef(), proxy ?? nil, useOnionUrl))
        }
        /// Kept for apps that move from the Android SDK, where the setting has no effect either.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setPushIntentAddMetadata(
            enable: Swift.Bool
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setPushIntentAddMetadata__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), enable))
        }
        /// This would set a time frame in which the requests older than the given hours would be dropped while sending a request
        /// Ex: Setting this to 10 would mean any requests created more than 10 hours ago would be dropped if they were in the queue
        /// 
        /// - Parameters:
        ///   - dropAgeHours: A positive integer. Requests older than the 'dropAgeHours' (with respect to now) would be dropped
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setRequestDropAgeHours(
            dropAgeHours: Swift.Int32
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setRequestDropAgeHours__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), dropAgeHours))
        }
        /// Set the request timeout duration in seconds
        /// Minimum value is "1" second
        /// Default value is "30" seconds
        /// 
        /// - Parameters:
        ///   - requestTimeoutDuration: The request timeout duration in seconds
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setRequestTimeoutDuration(
            requestTimeoutDuration: Swift.Int32
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setRequestTimeoutDuration__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), requestTimeoutDuration))
        }
        /// Set if consent should be required
        /// 
        /// - Parameters:
        ///   - shouldRequireConsent: if set to "true" then the SDK will require consent to be used. If consent for features is not given, they would not function
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setRequiresConsent(
            shouldRequireConsent: Swift.Bool
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setRequiresConsent__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), shouldRequireConsent))
        }
        /// Set the server configuration to be set while initializing the SDK
        /// 
        /// - Parameters:
        ///   - sdkBehaviorSettings: The server configuration to be set
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setSDKBehaviorSettings(
            sdkBehaviorSettings: Swift.String?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setSDKBehaviorSettings__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), sdkBehaviorSettings ?? nil))
        }
        /// URL of the Countly server to submit data to.
        /// Mandatory field.
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setServerURL(
            serverURL: Swift.String
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setServerURL__TypesOfArguments__Swift_String__(self.__externalRCRef(), serverURL))
        }
        /// The URL of the Countly server as an onion service. While the app chose it with its proxy,
        /// `setProxy(proxy, useOnionUrl = true)`, every request goes to this URL in place of the server URL, so that it
        /// does not leave the Tor network. The SDK does not take a SOCKS proxy for the one of Tor: without that choice,
        /// requests go to the server URL.
        /// 
        /// It must be an http or https URL, or init throws; with certificate or public key pinning it must be https.
        /// Null or a blank text means none: every request then goes to the server URL.
        /// 
        /// - Parameters:
        ///   - serverURLOnion: the onion URL of the server, or null for none
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setServerURLOnion(
            serverURLOnion: Swift.String?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setServerURLOnion__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), serverURLOnion ?? nil))
        }
        /// Set if Countly SDK should ignore app crawlers
        /// 
        /// - Parameters:
        ///   - shouldIgnore: if crawlers should be ignored
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setShouldIgnoreAppCrawlers(
            shouldIgnore: Swift.Bool
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setShouldIgnoreAppCrawlers__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), shouldIgnore))
        }
        /// Moves every time the SDK sends back by [offsetMs], so that the server does not learn the device's clock: the
        /// timestamp, hour and day of week of requests and events, the time inside event and view IDs, the start and end
        /// of performance traces, and the times the app gives for past events, network traces and the app start. The
        /// time zone and durations are not changed.
        /// 
        /// - Parameters:
        ///   - offsetMs: milliseconds, zero or more. A negative value is ignored
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setTimestampOffset(
            offsetMs: Swift.Int64
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setTimestampOffset__TypesOfArguments__Swift_Int64__(self.__externalRCRef(), offsetMs))
        }
        /// Whether the SDK records the app's orientation, portrait or landscape, when a session begins and when it
        /// changes. On by default. The JVM reports no orientation.
        /// 
        /// - Parameters:
        ///   - shouldTrackOrientation: false to record no orientation
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setTrackOrientationChanges(
            shouldTrackOrientation: Swift.Bool
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setTrackOrientationChanges__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), shouldTrackOrientation))
        }
        /// Sets the interval for the automatic session update calls
        /// min value 1 (1 second)
        /// 
        /// - Parameters:
        ///   - delay: in seconds
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setUpdateSessionTimerDelay(
            delay: Swift.Int32
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setUpdateSessionTimerDelay__TypesOfArguments__Swift_Int32__(self.__externalRCRef(), delay))
        }
        /// Makes the requests whose answer the SDK waits for, such as remote config downloads, go one
        /// after another instead of side by side. Default is false: they go side by side.
        /// 
        /// - Parameters:
        ///   - useSerial: set to true to send them one after another
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setUseSerialExecutor(
            useSerial: Swift.Bool
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setUseSerialExecutor__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), useSerial))
        }
        /// Used to provide user properties that would be sent as soon as possible
        /// 
        /// - Returns: Returns the same config object for convenient linking
        public final func setUserProperties(
            userProperties: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
            return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_CountlyConfig_setUserProperties__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), userProperties.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil))
        }
    }
    /// This class is used to store crash data.
    public final class CrashData: KotlinRuntime.KotlinBase {
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// Get the breadcrumbs of the crash.
        /// 
        /// In the Swift API that Kotlin's Swift export generates, calling this ends the app: Swift export can not hand a
        /// list that can be changed to Swift. A crash filter written in Swift reads the Swift package's `breadcrumbs`, or
        /// `breadcrumbList`.
        /// 
        /// - Returns: the breadcrumbs of the crash, oldest first, which can be changed in place
        public func getBreadcrumbs() -> any ExportedKotlinPackages.kotlin.collections.MutableList {
            return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_CrashData_getBreadcrumbs(self.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlin.collections.MutableList.Type.self) as! any ExportedKotlinPackages.kotlin.collections.MutableList
        }
        /// Get metrics of a crash
        /// 
        /// In the Swift API that Kotlin's Swift export generates, calling this ends the app: Swift export can not hand a
        /// map that can be changed to Swift. A crash filter written in Swift reads the Swift package's `metrics`, or
        /// `crashMetricsKeys` and the `crashMetricsValue` of each.
        /// 
        /// - Returns: the metrics of the crash, which can be changed in place
        public func getCrashMetrics() -> any ExportedKotlinPackages.kotlin.collections.MutableMap {
            return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_CrashData_getCrashMetrics(self.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlin.collections.MutableMap.Type.self) as! any ExportedKotlinPackages.kotlin.collections.MutableMap
        }
        /// Get the segmentation of the crash.
        /// 
        /// In the Swift API that Kotlin's Swift export generates, calling this ends the app: Swift export can not hand a
        /// map that can be changed to Swift. A crash filter written in Swift reads the Swift package's `segmentation`, or
        /// `crashSegmentationKeys` and the `crashSegmentationValue` of each.
        /// 
        /// - Returns: the segmentation of the crash, which can be changed in place
        public func getCrashSegmentation() -> any ExportedKotlinPackages.kotlin.collections.MutableMap {
            return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_CrashData_getCrashSegmentation(self.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlin.collections.MutableMap.Type.self) as! any ExportedKotlinPackages.kotlin.collections.MutableMap
        }
        /// Get whether crash is fatal
        /// 
        /// - Returns: fatal info of a crash
        public func getFatal() -> Swift.Bool {
            return ly_count_kmp_sdk_CrashData_getFatal(self.__externalRCRef())
        }
        /// Get the stack trace of the crash.
        /// 
        /// - Returns: the stack trace of the crash.
        public func getStackTrace() -> Swift.String {
            return ly_count_kmp_sdk_CrashData_getStackTrace(self.__externalRCRef())
        }
        /// Set the breadcrumbs of the crash. Null breadcrumbs are ignored.
        /// 
        /// - Parameters:
        ///   - breadcrumbs: the breadcrumbs of the crash, which are copied.
        public func setBreadcrumbs(
            breadcrumbs: [Swift.String]?
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_CrashData_setBreadcrumbs__TypesOfArguments__Swift_Optional_Swift_Array_Swift_String____(self.__externalRCRef(), breadcrumbs ?? nil); return () }()
        }
        /// Set metrics of a crash. Null metrics are ignored.
        /// 
        /// - Parameters:
        ///   - crashMetrics: of a crash, which are copied
        public func setCrashMetrics(
            crashMetrics: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_CrashData_setCrashMetrics__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), crashMetrics.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
        }
        /// Set the segmentation of the crash. A null segmentation is ignored.
        /// 
        /// - Parameters:
        ///   - crashSegmentation: the segmentation of the crash, which is copied.
        public func setCrashSegmentation(
            crashSegmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_CrashData_setCrashSegmentation__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), crashSegmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
        }
        /// Set whether crash is fatal
        /// 
        /// - Parameters:
        ///   - fatal: info
        public func setFatal(
            fatal: Swift.Bool
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_CrashData_setFatal__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), fatal); return () }()
        }
        /// Set the stack trace of the crash. A null stack trace is ignored.
        /// 
        /// - Parameters:
        ///   - stackTrace: the stack trace of the crash.
        public func setStackTrace(
            stackTrace: Swift.String?
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_CrashData_setStackTrace__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), stackTrace ?? nil); return () }()
        }
    }
    /// The device ID the SDK uses, and its type.
    public final class DeviceIdState: KotlinRuntime.KotlinBase {
        /// the device ID
        public var id: Swift.String {
            get {
                return ly_count_kmp_sdk_DeviceIdState_id_get(self.__externalRCRef())
            }
        }
        /// where the device ID comes from: the app, the SDK, or temporary device ID mode
        public var type: ExportedKotlinPackages.ly.count.kmp.sdk.DeviceIdType {
            get {
                return ExportedKotlinPackages.ly.count.kmp.sdk.DeviceIdType(__externalRCRefUnsafe: ly_count_kmp_sdk_DeviceIdState_type_get(self.__externalRCRef()), options: .asBestFittingWrapper)
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// - Parameters:
        ///   - id: the device ID
        ///   - type: where the device ID comes from: the app, the SDK, or temporary device ID mode
        public init(
            id: Swift.String,
            type: ExportedKotlinPackages.ly.count.kmp.sdk.DeviceIdType
        ) {
            let __kt = ly_count_kmp_sdk_DeviceIdState_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_DeviceIdState_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_DeviceIdType__(__kt, id, type.__externalRCRef()); return () }()
        }
        public func copy(
            id: Swift.String,
            type: ExportedKotlinPackages.ly.count.kmp.sdk.DeviceIdType
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.DeviceIdState {
            return ExportedKotlinPackages.ly.count.kmp.sdk.DeviceIdState.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_DeviceIdState_copy__TypesOfArguments__Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_DeviceIdType__(self.__externalRCRef(), id, type.__externalRCRef()))
        }
    }
    /// The disk space of the device.
    public final class DiskMetric: KotlinRuntime.KotlinBase {
        /// total disk space in megabytes
        public var totalMb: Swift.String {
            get {
                return ly_count_kmp_sdk_DiskMetric_totalMb_get(self.__externalRCRef())
            }
        }
        /// used (current) disk space in megabytes
        public var usedMb: Swift.String {
            get {
                return ly_count_kmp_sdk_DiskMetric_usedMb_get(self.__externalRCRef())
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// - Parameters:
        ///   - totalMb: total disk space in megabytes
        ///   - usedMb: used (current) disk space in megabytes
        public init(
            totalMb: Swift.String,
            usedMb: Swift.String
        ) {
            let __kt = ly_count_kmp_sdk_DiskMetric_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_DiskMetric_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_String_Swift_String__(__kt, totalMb, usedMb); return () }()
        }
        public func copy(
            totalMb: Swift.String,
            usedMb: Swift.String
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.DiskMetric {
            return ExportedKotlinPackages.ly.count.kmp.sdk.DiskMetric.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_DiskMetric_copy__TypesOfArguments__Swift_String_Swift_String__(self.__externalRCRef(), totalMb, usedMb))
        }
    }
    /// An A/B testing experiment.
    public final class ExperimentInformation: KotlinRuntime.KotlinBase {
        /// the variant the user is in, empty when the server named none
        public var currentVariant: Swift.String {
            get {
                return ly_count_kmp_sdk_ExperimentInformation_currentVariant_get(self.__externalRCRef())
            }
            set {
                return { ly_count_kmp_sdk_ExperimentInformation_currentVariant_set__TypesOfArguments__Swift_String__(self.__externalRCRef(), newValue); return () }()
            }
        }
        /// the description of the experiment
        public var experimentDescription: Swift.String {
            get {
                return ly_count_kmp_sdk_ExperimentInformation_experimentDescription_get(self.__externalRCRef())
            }
            set {
                return { ly_count_kmp_sdk_ExperimentInformation_experimentDescription_set__TypesOfArguments__Swift_String__(self.__externalRCRef(), newValue); return () }()
            }
        }
        /// the ID of the experiment
        public var experimentID: Swift.String {
            get {
                return ly_count_kmp_sdk_ExperimentInformation_experimentID_get(self.__externalRCRef())
            }
            set {
                return { ly_count_kmp_sdk_ExperimentInformation_experimentID_set__TypesOfArguments__Swift_String__(self.__externalRCRef(), newValue); return () }()
            }
        }
        /// the name of the experiment
        public var experimentName: Swift.String {
            get {
                return ly_count_kmp_sdk_ExperimentInformation_experimentName_get(self.__externalRCRef())
            }
            set {
                return { ly_count_kmp_sdk_ExperimentInformation_experimentName_set__TypesOfArguments__Swift_String__(self.__externalRCRef(), newValue); return () }()
            }
        }
        /// the values of each variant's keys, by the variant's name; objects and arrays are kotlinx
        /// `JsonObject` and `JsonArray`. In the Swift API that Kotlin's Swift export generates, reading it ends the app when a
        /// variant holds a string: Swift export can not turn such a map into a Swift dictionary. An app written in Swift reads the
        /// Swift package's `variantValues`, or `variantNames` and the `variantKeys` and `variantValue` of each
        public var variants: [Swift.String: [Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?]] {
            get {
                return ly_count_kmp_sdk_ExperimentInformation_variants_get(self.__externalRCRef()) as! Swift.Dictionary<Swift.String,Swift.Dictionary<Swift.String,Swift.Optional<any KotlinRuntimeSupport._KotlinBridgeable>>>
            }
            set {
                return { ly_count_kmp_sdk_ExperimentInformation_variants_set__TypesOfArguments__Swift_Dictionary_Swift_String_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), Dictionary(uniqueKeysWithValues: newValue.map { key, value in (key, Dictionary(uniqueKeysWithValues: value.map { key, value in (key, value as! NSObject? ?? NSNull() )}) )})); return () }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// - Parameters:
        ///   - experimentID: the ID of the experiment
        ///   - experimentName: the name of the experiment
        ///   - experimentDescription: the description of the experiment
        ///   - currentVariant: the variant the user is in, empty when the server named none
        ///   - variants: the values of each variant's keys, by the variant's name; objects and arrays are kotlinx
        ///     `JsonObject` and `JsonArray`. In the Swift API that Kotlin's Swift export generates, reading it ends the app when a
        ///     variant holds a string: Swift export can not turn such a map into a Swift dictionary. An app written in Swift reads the
        ///     Swift package's `variantValues`, or `variantNames` and the `variantKeys` and `variantValue` of each
        public init(
            experimentID: Swift.String,
            experimentName: Swift.String,
            experimentDescription: Swift.String,
            currentVariant: Swift.String,
            variants: [Swift.String: [Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?]]
        ) {
            let __kt = ly_count_kmp_sdk_ExperimentInformation_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_ExperimentInformation_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_String_Swift_String_Swift_String_Swift_String_Swift_Dictionary_Swift_String_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(__kt, experimentID, experimentName, experimentDescription, currentVariant, Dictionary(uniqueKeysWithValues: variants.map { key, value in (key, Dictionary(uniqueKeysWithValues: value.map { key, value in (key, value as! NSObject? ?? NSNull() )}) )})); return () }()
        }
    }
    /// The result of retrieving a feedback widget's data, with what [ModuleFeedback.RetrieveFeedbackWidgetData] hears.
    public final class FeedbackWidgetDataResult: KotlinRuntime.KotlinBase {
        /// the widget's data, as the server answered with it, null when it could not be retrieved
        public var data: ExportedKotlinPackages.kotlinx.serialization.json.JsonObject? {
            get {
                return { switch ly_count_kmp_sdk_FeedbackWidgetDataResult_data_get(self.__externalRCRef()) { case nil: .none; case let res?: ExportedKotlinPackages.kotlinx.serialization.json.JsonObject.__createClassWrapper(externalRCRef: res); } }()
            }
        }
        /// why the data could not be retrieved, null when it was
        public var error: Swift.String? {
            get {
                return ly_count_kmp_sdk_FeedbackWidgetDataResult_error_get(self.__externalRCRef())
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// - Parameters:
        ///   - data: the widget's data, as the server answered with it, null when it could not be retrieved
        ///   - error: why the data could not be retrieved, null when it was
        public init(
            data: ExportedKotlinPackages.kotlinx.serialization.json.JsonObject?,
            error: Swift.String?
        ) {
            let __kt = ly_count_kmp_sdk_FeedbackWidgetDataResult_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_FeedbackWidgetDataResult_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_ExportedKotlinPackages_kotlinx_serialization_json_JsonObject__Swift_Optional_Swift_String___(__kt, data.map { it in it.__externalRCRef() } ?? nil, error ?? nil); return () }()
        }
        public func copy(
            data: ExportedKotlinPackages.kotlinx.serialization.json.JsonObject?,
            error: Swift.String?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetDataResult {
            return ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetDataResult.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_FeedbackWidgetDataResult_copy__TypesOfArguments__Swift_Optional_ExportedKotlinPackages_kotlinx_serialization_json_JsonObject__Swift_Optional_Swift_String___(self.__externalRCRef(), data.map { it in it.__externalRCRef() } ?? nil, error ?? nil))
        }
    }
    /// The result of retrieving the feedback widget list, with what [ModuleFeedback.RetrieveFeedbackWidgets] hears.
    public final class FeedbackWidgetsResult: KotlinRuntime.KotlinBase {
        /// why the list could not be retrieved, null when it was
        public var error: Swift.String? {
            get {
                return ly_count_kmp_sdk_FeedbackWidgetsResult_error_get(self.__externalRCRef())
            }
        }
        /// the widgets available for this device ID, null when the list could not be retrieved
        public var widgets: [ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget]? {
            get {
                return ly_count_kmp_sdk_FeedbackWidgetsResult_widgets_get(self.__externalRCRef()).map { it in it as! Swift.Array<ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget> }
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// - Parameters:
        ///   - widgets: the widgets available for this device ID, null when the list could not be retrieved
        ///   - error: why the list could not be retrieved, null when it was
        public init(
            widgets: [ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget]?,
            error: Swift.String?
        ) {
            let __kt = ly_count_kmp_sdk_FeedbackWidgetsResult_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_FeedbackWidgetsResult_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_Array_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget___Swift_Optional_Swift_String___(__kt, widgets ?? nil, error ?? nil); return () }()
        }
        public func copy(
            widgets: [ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget]?,
            error: Swift.String?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetsResult {
            return ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetsResult.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_FeedbackWidgetsResult_copy__TypesOfArguments__Swift_Optional_Swift_Array_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget___Swift_Optional_Swift_String___(self.__externalRCRef(), widgets ?? nil, error ?? nil))
        }
    }
    /// A line the SDK logged.
    public final class LogMessage: KotlinRuntime.KotlinBase {
        /// how severe the line is
        public var level: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogLevel {
            get {
                return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogLevel(__externalRCRefUnsafe: ly_count_kmp_sdk_LogMessage_level_get(self.__externalRCRef()), options: .asBestFittingWrapper)
            }
        }
        /// the text of the line; for errors logged with an exception it ends with the stack trace
        public var message: Swift.String {
            get {
                return ly_count_kmp_sdk_LogMessage_message_get(self.__externalRCRef())
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// - Parameters:
        ///   - level: how severe the line is
        ///   - message: the text of the line; for errors logged with an exception it ends with the stack trace
        public init(
            level: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogLevel,
            message: Swift.String
        ) {
            let __kt = ly_count_kmp_sdk_LogMessage_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_LogMessage_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleLog_LogLevel_Swift_String__(__kt, level.__externalRCRef(), message); return () }()
        }
        public func copy(
            level: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogLevel,
            message: Swift.String
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.LogMessage {
            return ExportedKotlinPackages.ly.count.kmp.sdk.LogMessage.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_LogMessage_copy__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_ModuleLog_LogLevel_Swift_String__(self.__externalRCRef(), level.__externalRCRef(), message))
        }
    }
    /// The performance monitoring module of an SDK instance; the app reaches it through [Apm].
    public final class ModuleAPM: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// Performance monitoring: custom traces, network request traces, and the moment the app finished loading.
        public final class Apm: KotlinRuntime.KotlinBase {
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Cancel every custom trace and network trace that is running, without sending them
            public func cancelAllTraces() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleAPM_Apm_cancelAllTraces(self.__externalRCRef()); return () }()
            }
            /// Cancel a trace of a action you started, without sending it
            /// 
            /// - Parameters:
            ///   - traceKey: key by which this action is identified
            public func cancelTrace(
                traceKey: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleAPM_Apm_cancelTrace__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), traceKey ?? nil); return () }()
            }
            /// Mark that a network request has ended
            /// 
            /// - Parameters:
            ///   - networkTraceKey: key that identifies the network trace
            ///   - uniqueId: this is important in cases where multiple requests in parallel are done
            ///     for the same trace. This helps to distinguish them.
            ///   - responseCode: returned response code
            ///   - requestPayloadSize: sent request payload size in bytes
            ///   - responsePayloadSize: received response payload size in bytes
            public func endNetworkRequest(
                networkTraceKey: Swift.String?,
                uniqueId: Swift.String?,
                responseCode: Swift.Int32,
                requestPayloadSize: Swift.Int32,
                responsePayloadSize: Swift.Int32
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleAPM_Apm_endNetworkRequest__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_String__Swift_Int32_Swift_Int32_Swift_Int32__(self.__externalRCRef(), networkTraceKey ?? nil, uniqueId ?? nil, responseCode, requestPayloadSize, responsePayloadSize); return () }()
            }
            /// End a trace of a action you want to track
            /// 
            /// - Parameters:
            ///   - traceKey: key by which this action is identified
            ///   - customMetrics: the metrics to send with the trace; the map is left as it is
            public func endTrace(
                traceKey: Swift.String?,
                customMetrics: ([Swift.String: Swift.Int32?])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleAPM_Apm_endTrace__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_Swift_Int32_____(self.__externalRCRef(), traceKey ?? nil, customMetrics.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
            }
            /// Record a network request that has ended. The two timestamps are times of the device's clock: with a
            /// timestamp offset set, they are sent moved back by the offset, as the SDK's own times are.
            /// 
            /// - Parameters:
            ///   - networkTraceKey: key that identifies the network trace
            ///   - responseCode: returned response code
            ///   - requestPayloadSize: sent request payload size in bytes
            ///   - responsePayloadSize: received response payload size in bytes
            ///   - requestStartTimestampMs: network request start timestamp in milliseconds
            ///   - requestEndTimestampMs: network request end timestamp in milliseconds
            public func recordNetworkTrace(
                networkTraceKey: Swift.String?,
                responseCode: Swift.Int32,
                requestPayloadSize: Swift.Int32,
                responsePayloadSize: Swift.Int32,
                requestStartTimestampMs: Swift.Int64,
                requestEndTimestampMs: Swift.Int64
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleAPM_Apm_recordNetworkTrace__TypesOfArguments__Swift_Optional_Swift_String__Swift_Int32_Swift_Int32_Swift_Int32_Swift_Int64_Swift_Int64__(self.__externalRCRef(), networkTraceKey ?? nil, responseCode, requestPayloadSize, responsePayloadSize, requestStartTimestampMs, requestEndTimestampMs); return () }()
            }
            /// Manually set that the app is loaded so that the app load duration can be recorded.
            /// Should only be used if manual app loading trigger is enabled
            public func setAppIsLoaded() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleAPM_Apm_setAppIsLoaded(self.__externalRCRef()); return () }()
            }
            /// Begin the tracking of a network request
            /// 
            /// - Parameters:
            ///   - networkTraceKey: key that identifies the network trace
            ///   - uniqueId: this is important in cases where multiple requests in parallel are done
            ///     for the same trace. This helps to distinguish them.
            public func startNetworkRequest(
                networkTraceKey: Swift.String?,
                uniqueId: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleAPM_Apm_startNetworkRequest__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_String___(self.__externalRCRef(), networkTraceKey ?? nil, uniqueId ?? nil); return () }()
            }
            /// Start a trace of a action you want to track
            /// 
            /// - Parameters:
            ///   - traceKey: key by which this action is identified
            public func startTrace(
                traceKey: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleAPM_Apm_startTrace__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), traceKey ?? nil); return () }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
    }
    /// The attribution module of an SDK instance; the app reaches it through [Attribution].
    public final class ModuleAttribution: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// Recording the user's direct and indirect attribution.
        public final class Attribution: KotlinRuntime.KotlinBase {
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Report direct user attribution
            /// 
            /// - Parameters:
            ///   - campaignType: the type of the campaign: "countly"
            ///   - campaignData: the campaign's data: a JSON object with the campaign ID as "cid" and, optionally, the
            ///     campaign user ID as "cuid"
            public func recordDirectAttribution(
                campaignType: Swift.String?,
                campaignData: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleAttribution_Attribution_recordDirectAttribution__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_String___(self.__externalRCRef(), campaignType ?? nil, campaignData ?? nil); return () }()
            }
            /// Report indirect user attribution
            /// 
            /// - Parameters:
            ///   - attributionValues: the user's IDs by their type, such as [AttributionIndirectKey.AdvertisingID]
            public func recordIndirectAttribution(
                attributionValues: ([Swift.String: Swift.String?])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleAttribution_Attribution_recordIndirectAttribution__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_Swift_String_____(self.__externalRCRef(), attributionValues.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
    }
    /// A feature module of the SDK instance [cly]. The hooks are called by iterating the instance's modules in the order
    /// init adds them; a module that reaches a sibling module through [cly] reads it into a local and checks it for null,
    /// as a teardown on another thread can clear it.
    /// 
    /// Public only so that a module whose calls the app reaches, such as ModuleConsent with its Consent class, can be
    /// public too; nothing in it is visible outside the SDK, and only the SDK can build a module.
    open class ModuleBase: KotlinRuntime.KotlinBase {
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
    }
    /// The consent module of an SDK instance; the app reaches it through [Consent].
    public final class ModuleConsent: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// The consent the app's user gave, by feature. Without required consent, every feature has consent.
        public final class Consent: KotlinRuntime.KotlinBase {
            /// The consent of each feature in [Countly.CountlyFeatureNames], updated on every change. Every feature has
            /// consent while consent is not required.
            public var state: any KotlinCoroutineSupport.KotlinTypedStateFlow<Swift.Dictionary<Swift.String,Swift.Bool>> {
                get {
                    return KotlinCoroutineSupport._KotlinTypedStateFlowImpl<Swift.Dictionary<Swift.String,Swift.Bool>>.create(KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_ModuleConsent_Consent_state_get(self.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow, Swift.Dictionary<Swift.String,Swift.Bool>.Type.self)
                }
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Logs the consent value of every feature.
            public func checkAllConsent() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleConsent_Consent_checkAllConsent(self.__externalRCRef()); return () }()
            }
            /// Groups the features the list [features] names under [groupName], for [setConsentFeatureGroup].
            public func createFeatureGroup(
                groupName: Swift.String?,
                features: [Swift.String]
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleConsent_Consent_createFeatureGroup__TypesOfArguments__Swift_Optional_Swift_String__Swift_Array_Swift_String___(self.__externalRCRef(), groupName ?? nil, features); return () }()
            }
            /// Whether the feature named [featureName] has consent.
            public func getConsent(
                featureName: Swift.String?
            ) -> Swift.Bool {
                return ly_count_kmp_sdk_ModuleConsent_Consent_getConsent__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), featureName ?? nil)
            }
            /// Gives consent to the features the list [featureNames] names.
            public func giveConsent(
                featureNames: [Swift.String]
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleConsent_Consent_giveConsent__TypesOfArguments__Swift_Array_Swift_String___(self.__externalRCRef(), featureNames); return () }()
            }
            /// Gives consent to every feature.
            public func giveConsentAll() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleConsent_Consent_giveConsentAll(self.__externalRCRef()); return () }()
            }
            /// Removes the consent of the features the list [featureNames] names.
            public func removeConsent(
                featureNames: [Swift.String]
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleConsent_Consent_removeConsent__TypesOfArguments__Swift_Array_Swift_String___(self.__externalRCRef(), featureNames); return () }()
            }
            /// Removes the consent of every feature.
            public func removeConsentAll() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleConsent_Consent_removeConsentAll(self.__externalRCRef()); return () }()
            }
            /// Gives or removes, by [isConsentGiven], the consent of the features the list [featureNames] names.
            public func setConsent(
                featureNames: [Swift.String],
                isConsentGiven: Swift.Bool
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleConsent_Consent_setConsent__TypesOfArguments__Swift_Array_Swift_String__Swift_Bool__(self.__externalRCRef(), featureNames, isConsentGiven); return () }()
            }
            /// Gives or removes, by [isConsentGiven], the consent of the features in the group named [groupName].
            public func setConsentFeatureGroup(
                groupName: Swift.String?,
                isConsentGiven: Swift.Bool
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleConsent_Consent_setConsentFeatureGroup__TypesOfArguments__Swift_Optional_Swift_String__Swift_Bool__(self.__externalRCRef(), groupName ?? nil, isConsentGiven); return () }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
    }
    /// The crash reporting module of an SDK instance; the app reaches it through [Crashes].
    public final class ModuleCrash: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// Records crashes: handled and unhandled exceptions, and the breadcrumbs a crash report carries.
        public final class Crashes: KotlinRuntime.KotlinBase {
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Add crash breadcrumb like log record to the log that will be send together with crash report
            /// 
            /// - Parameters:
            ///   - record: String a bread crumb for the crash report
            /// 
            /// - Returns: Returns link to Countly for call chaining
            public func addCrashBreadcrumb(
                record: Swift.String?
            ) -> ExportedKotlinPackages.ly.count.kmp.sdk.Countly {
                return ExportedKotlinPackages.ly.count.kmp.sdk.Countly.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ModuleCrash_Crashes_addCrashBreadcrumb__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), record ?? nil))
            }
            /// Log handled exception to report it to server as non fatal crash
            /// 
            /// - Parameters:
            ///   - exception: Throwable to log
            /// 
            /// - Returns: Returns link to Countly for call chaining
            public func recordHandledException(
                exception: ExportedKotlinPackages.kotlin.Throwable?
            ) -> ExportedKotlinPackages.ly.count.kmp.sdk.Countly {
                return ExportedKotlinPackages.ly.count.kmp.sdk.Countly.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ModuleCrash_Crashes_recordHandledException__TypesOfArguments__Swift_Optional_ExportedKotlinPackages_kotlin_Throwable___(self.__externalRCRef(), exception.map { it in it.__externalRCRef() } ?? nil))
            }
            /// Log handled exception to report it to server as non fatal crash
            /// 
            /// - Parameters:
            ///   - exception: Throwable to log
            ///   - customSegmentation: segmentation of this crash, added to the crash segmentation of the config
            /// 
            /// - Returns: Returns link to Countly for call chaining
            public func recordHandledException(
                exception: ExportedKotlinPackages.kotlin.Throwable?,
                customSegmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> ExportedKotlinPackages.ly.count.kmp.sdk.Countly {
                return ExportedKotlinPackages.ly.count.kmp.sdk.Countly.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ModuleCrash_Crashes_recordHandledException__TypesOfArguments__Swift_Optional_ExportedKotlinPackages_kotlin_Throwable__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), exception.map { it in it.__externalRCRef() } ?? nil, customSegmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil))
            }
            /// Log unhandled exception to report it to server as fatal crash
            /// 
            /// - Parameters:
            ///   - exception: Throwable to log
            /// 
            /// - Returns: Returns link to Countly for call chaining
            public func recordUnhandledException(
                exception: ExportedKotlinPackages.kotlin.Throwable?
            ) -> ExportedKotlinPackages.ly.count.kmp.sdk.Countly {
                return ExportedKotlinPackages.ly.count.kmp.sdk.Countly.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ModuleCrash_Crashes_recordUnhandledException__TypesOfArguments__Swift_Optional_ExportedKotlinPackages_kotlin_Throwable___(self.__externalRCRef(), exception.map { it in it.__externalRCRef() } ?? nil))
            }
            /// Log unhandled exception to report it to server as fatal crash
            /// 
            /// - Parameters:
            ///   - exception: Throwable to log
            ///   - customSegmentation: segmentation of this crash, added to the crash segmentation of the config
            /// 
            /// - Returns: Returns link to Countly for call chaining
            public func recordUnhandledException(
                exception: ExportedKotlinPackages.kotlin.Throwable?,
                customSegmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> ExportedKotlinPackages.ly.count.kmp.sdk.Countly {
                return ExportedKotlinPackages.ly.count.kmp.sdk.Countly.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ModuleCrash_Crashes_recordUnhandledException__TypesOfArguments__Swift_Optional_ExportedKotlinPackages_kotlin_Throwable__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), exception.map { it in it.__externalRCRef() } ?? nil, customSegmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil))
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
    }
    /// The device ID module of an SDK instance; the app reaches it through [DeviceId].
    public final class ModuleDeviceId: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// The device ID of an SDK instance and its type.
        public final class DeviceId: KotlinRuntime.KotlinBase {
            /// The current device ID and its type, updated on every change.
            public var state: any KotlinCoroutineSupport.KotlinTypedStateFlow<ExportedKotlinPackages.ly.count.kmp.sdk.DeviceIdState> {
                get {
                    return KotlinCoroutineSupport._KotlinTypedStateFlowImpl<ExportedKotlinPackages.ly.count.kmp.sdk.DeviceIdState>.create(KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_ModuleDeviceId_DeviceId_state_get(self.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow, ExportedKotlinPackages.ly.count.kmp.sdk.DeviceIdState.Type.self)
                }
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Changes the device ID and has the server merge the user's data under the current ID into the new one.
            public func changeWithMerge(
                deviceId: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleDeviceId_DeviceId_changeWithMerge__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), deviceId ?? nil); return () }()
            }
            /// Changes the device ID without merging the user's data on the server: the new ID starts as a new user. The
            /// events recorded so far are sent under the current ID, and the consent of every feature is removed.
            public func changeWithoutMerge(
                deviceId: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleDeviceId_DeviceId_changeWithoutMerge__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), deviceId ?? nil); return () }()
            }
            /// Changes the device ID without merging the user's data on the server, as [changeWithoutMerge] with the ID
            /// alone does, and makes [timestampOffsetMs] the instance's timestamp offset from the next ID on: what is sent
            /// under the current ID keeps the current offset. A call that changes no ID changes no offset.
            /// 
            /// The next ID starts apart from the current one: the views that are open end under the current ID, the
            /// timed events that are running are cancelled, and the events of the next ID name no event or view from
            /// before the change. Leaving temporary ID mode is no such start, as the requests held in that mode get the
            /// ID.
            /// 
            /// - Parameters:
            ///   - timestampOffsetMs: milliseconds, zero or more, see [CountlyConfig.setTimestampOffset]. With a negative
            ///     value the ID changes and the offset stays as it is
            public func changeWithoutMerge(
                deviceId: Swift.String?,
                timestampOffsetMs: Swift.Int64
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleDeviceId_DeviceId_changeWithoutMerge__TypesOfArguments__Swift_Optional_Swift_String__Swift_Int64__(self.__externalRCRef(), deviceId ?? nil, timestampOffsetMs); return () }()
            }
            /// Enters temporary ID mode: requests are held until a device ID is set, then sent with it.
            public func enableTemporaryIdMode() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleDeviceId_DeviceId_enableTemporaryIdMode(self.__externalRCRef()); return () }()
            }
            /// The current device ID.
            public func getID() -> Swift.String {
                return ly_count_kmp_sdk_ModuleDeviceId_DeviceId_getID(self.__externalRCRef())
            }
            /// The type of the current device ID.
            public func getType() -> ExportedKotlinPackages.ly.count.kmp.sdk.DeviceIdType {
                return ExportedKotlinPackages.ly.count.kmp.sdk.DeviceIdType(__externalRCRefUnsafe: ly_count_kmp_sdk_ModuleDeviceId_DeviceId_getType(self.__externalRCRef()), options: .asBestFittingWrapper)
            }
            /// Changes the device ID: an ID the SDK generated is merged into [newDeviceID] on the server, an ID the
            /// developer supplied is changed without merging.
            public func setID(
                newDeviceID: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleDeviceId_DeviceId_setID__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), newDeviceID ?? nil); return () }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
    }
    /// The events module of an SDK instance; the app reaches it through [Events].
    public final class ModuleEvents: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// Records the app's events: custom events, past events and timed events.
        public final class Events: KotlinRuntime.KotlinBase {
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Cancels the timed event [key] without recording it.
            /// 
            /// - Returns: true if an event with this key was running, false otherwise
            public func cancelEvent(
                key: Swift.String
            ) -> Swift.Bool {
                return ly_count_kmp_sdk_ModuleEvents_Events_cancelEvent__TypesOfArguments__Swift_String__(self.__externalRCRef(), key)
            }
            /// Ends the timed event [key] and records it, with its duration.
            /// 
            /// - Returns: true if an event with this key was running, false otherwise
            public func endEvent(
                key: Swift.String
            ) -> Swift.Bool {
                return ly_count_kmp_sdk_ModuleEvents_Events_endEvent__TypesOfArguments__Swift_String__(self.__externalRCRef(), key)
            }
            /// Ends the timed event [key] and records it, with its duration.
            /// 
            /// - Parameters:
            ///   - segmentation: the segmentation to record with it, or null for none
            ///   - count: the count to record with it, more than zero
            ///   - sum: the sum to record with it
            /// 
            /// - Returns: true if an event with this key was running, false otherwise
            public func endEvent(
                key: Swift.String,
                segmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?,
                count: Swift.Int32,
                sum: Swift.Double
            ) -> Swift.Bool {
                return ly_count_kmp_sdk_ModuleEvents_Events_endEvent__TypesOfArguments__Swift_String_Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable____Swift_Int32_Swift_Double__(self.__externalRCRef(), key, segmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil, count, sum)
            }
            /// Records the custom event [key], which must not be empty, with no segmentation, a count of one and a sum of zero.
            public func recordEvent(
                key: Swift.String
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleEvents_Events_recordEvent__TypesOfArguments__Swift_String__(self.__externalRCRef(), key); return () }()
            }
            /// Records the custom event [key] with no segmentation, the [count] given, more than zero, and a sum of zero.
            public func recordEvent(
                key: Swift.String,
                count: Swift.Int32
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleEvents_Events_recordEvent__TypesOfArguments__Swift_String_Swift_Int32__(self.__externalRCRef(), key, count); return () }()
            }
            /// Records the custom event [key] with the [segmentation] given, a count of one and a sum of zero.
            /// 
            /// - Parameters:
            ///   - segmentation: the segmentation to record with it, or null for none. Allowed values are String, Int,
            ///     Long, Double, Float and Boolean, and arrays and lists of them
            public func recordEvent(
                key: Swift.String,
                segmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleEvents_Events_recordEvent__TypesOfArguments__Swift_String_Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), key, segmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
            }
            /// Records the custom event [key] with no segmentation, and the [count], more than zero, and [sum] given.
            public func recordEvent(
                key: Swift.String,
                count: Swift.Int32,
                sum: Swift.Double
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleEvents_Events_recordEvent__TypesOfArguments__Swift_String_Swift_Int32_Swift_Double__(self.__externalRCRef(), key, count, sum); return () }()
            }
            /// Records the custom event [key] with the [segmentation] and [count] given, and a sum of zero.
            /// 
            /// - Parameters:
            ///   - segmentation: the segmentation to record with it, or null for none. Allowed values are String, Int,
            ///     Long, Double, Float and Boolean, and arrays and lists of them
            ///   - count: the count to record with it, more than zero
            public func recordEvent(
                key: Swift.String,
                segmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?,
                count: Swift.Int32
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleEvents_Events_recordEvent__TypesOfArguments__Swift_String_Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable____Swift_Int32__(self.__externalRCRef(), key, segmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil, count); return () }()
            }
            /// Records the custom event [key] with the values given.
            /// 
            /// - Parameters:
            ///   - segmentation: the segmentation to record with it, or null for none. Allowed values are String, Int,
            ///     Long, Double, Float and Boolean, and arrays and lists of them
            ///   - count: the count to record with it, more than zero
            ///   - sum: the sum to record with it
            public func recordEvent(
                key: Swift.String,
                segmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?,
                count: Swift.Int32,
                sum: Swift.Double
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleEvents_Events_recordEvent__TypesOfArguments__Swift_String_Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable____Swift_Int32_Swift_Double__(self.__externalRCRef(), key, segmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil, count, sum); return () }()
            }
            /// Records the custom event [key] with the values given.
            /// 
            /// - Parameters:
            ///   - segmentation: the segmentation to record with it, or null for none. Allowed values are String, Int,
            ///     Long, Double, Float and Boolean, and arrays and lists of them
            ///   - count: the count to record with it, more than zero
            ///   - sum: the sum to record with it
            ///   - dur: the duration of the event, in seconds
            public func recordEvent(
                key: Swift.String,
                segmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?,
                count: Swift.Int32,
                sum: Swift.Double,
                dur: Swift.Double
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleEvents_Events_recordEvent__TypesOfArguments__Swift_String_Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable____Swift_Int32_Swift_Double_Swift_Double__(self.__externalRCRef(), key, segmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil, count, sum, dur); return () }()
            }
            /// Records the event [key] that happened at [timestamp], a unix timestamp in milliseconds. Use this to record
            /// events that you tracked and stored yourself. The timestamp is a time of the device's clock: with a timestamp
            /// offset set, it is sent moved back by the offset, as the SDK's own times are.
            /// 
            /// - Parameters:
            ///   - segmentation: the segmentation to record with it, or null for none
            public func recordPastEvent(
                key: Swift.String,
                segmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?,
                timestamp: Swift.Int64
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleEvents_Events_recordPastEvent__TypesOfArguments__Swift_String_Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable____Swift_Int64__(self.__externalRCRef(), key, segmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil, timestamp); return () }()
            }
            /// Records the event [key] that happened at [timestamp], a unix timestamp in milliseconds. Use this to record
            /// events that you tracked and stored yourself. The timestamp is a time of the device's clock: with a timestamp
            /// offset set, it is sent moved back by the offset, as the SDK's own times are.
            /// 
            /// - Parameters:
            ///   - segmentation: the segmentation to record with it, or null for none
            ///   - count: how many of these events have occurred
            ///   - sum: the sum to record with it
            ///   - dur: the duration of the event, in seconds
            public func recordPastEvent(
                key: Swift.String,
                segmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?,
                count: Swift.Int32,
                sum: Swift.Double,
                dur: Swift.Double,
                timestamp: Swift.Int64
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleEvents_Events_recordPastEvent__TypesOfArguments__Swift_String_Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable____Swift_Int32_Swift_Double_Swift_Double_Swift_Int64__(self.__externalRCRef(), key, segmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil, count, sum, dur, timestamp); return () }()
            }
            /// Starts the timed event [key], which must not be empty.
            /// 
            /// - Returns: true if no event with this key was running and the event started, false otherwise
            public func startEvent(
                key: Swift.String
            ) -> Swift.Bool {
                return ly_count_kmp_sdk_ModuleEvents_Events_startEvent__TypesOfArguments__Swift_String__(self.__externalRCRef(), key)
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
    }
    /// The feedback widgets of an SDK instance; the app reaches them through [Feedback].
    public final class ModuleFeedback: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// The kinds of feedback widget, named as the server names them.
        public enum FeedbackWidgetType: KotlinRuntimeSupport._KotlinBridgeable, Swift.CaseIterable, Swift.LosslessStringConvertible, Swift.RawRepresentable {
            case survey
            case nps
            case rating
            public var description: Swift.String {
                get {
                    switch self {
                    case .survey: "survey"
                    case .nps: "nps"
                    case .rating: "rating"
                    default: fatalError()
                    }
                }
            }
            public var rawValue: Swift.Int32 {
                get {
                    switch self {
                    case .survey: 0
                    case .nps: 1
                    case .rating: 2
                    default: fatalError()
                    }
                }
            }
            public init?(
                _ description: Swift.String
            ) {
                switch description {
                case "survey": self = .survey
                case "nps": self = .nps
                case "rating": self = .rating
                default: return nil
                }
            }
            public init?(
                rawValue: Swift.Int32
            ) {
                guard 0..<3 ~= rawValue else { return nil }
                self = FeedbackWidgetType.allCases[Int(rawValue)]
            }
            public init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                switch ly_count_kmp_sdk_ModuleFeedback_FeedbackWidgetType_ordinal(__externalRCRefUnsafe) {
                case 0: self = .survey
                case 1: self = .nps
                case 2: self = .rating
                default: fatalError()
                }
            }
            public func __externalRCRef() -> Swift.UnsafeMutableRawPointer {
                return switch self {
                case .survey: ly_count_kmp_sdk_ModuleFeedback_FeedbackWidgetType_survey()
                case .nps: ly_count_kmp_sdk_ModuleFeedback_FeedbackWidgetType_nps()
                case .rating: ly_count_kmp_sdk_ModuleFeedback_FeedbackWidgetType_rating()
                default: fatalError()
                }
            }
        }
        /// Hears a feedback widget's data, or why it could not be retrieved. On Android and iOS it is called on the main
        /// thread.
        public protocol RetrieveFeedbackWidgetData: KotlinRuntime.KotlinBase, ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback._RetrieveFeedbackWidgetData {
            /// Called once, when the widget's data is retrieved or could not be.
            /// 
            /// - Parameters:
            ///   - retrievedWidgetData: the widget's data, as the server answered with it, null when it could not be retrieved
            ///   - error: why it could not be retrieved, null when it was
            func onFinished(
                retrievedWidgetData: ExportedKotlinPackages.kotlinx.serialization.json.JsonObject?,
                error: Swift.String?
            ) -> Swift.Void
        }
        /// Hears the feedback widgets available for the device ID, or why they could not be retrieved. On Android and
        /// iOS it is called on the main thread.
        public protocol RetrieveFeedbackWidgets: KotlinRuntime.KotlinBase, ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback._RetrieveFeedbackWidgets {
            /// Called once, when the widget list is retrieved or could not be.
            /// 
            /// - Parameters:
            ///   - retrievedWidgets: the widgets, null when they could not be retrieved
            ///   - error: why they could not be retrieved, null when they were
            func onFinished(
                retrievedWidgets: [ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget]?,
                error: Swift.String?
            ) -> Swift.Void
        }
        @objc(_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_RetrieveFeedbackWidgetData)
        public protocol _RetrieveFeedbackWidgetData {
        }
        @objc(_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_RetrieveFeedbackWidgets)
        public protocol _RetrieveFeedbackWidgets {
        }
        public protocol __RetrieveFeedbackWidgetData: KotlinRuntimeSupport._KotlinBridgeable {
        }
        public protocol __RetrieveFeedbackWidgets: KotlinRuntimeSupport._KotlinBridgeable {
        }
        /// A feedback widget, as the widget list describes it.
        public final class CountlyFeedbackWidget: KotlinRuntime.KotlinBase {
            /// the widget's name, empty when the server gave none
            public var name: Swift.String {
                get {
                    return ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget_name_get(self.__externalRCRef())
                }
            }
            /// the widget's tags
            public var tags: [Swift.String] {
                get {
                    return ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget_tags_get(self.__externalRCRef()) as! Swift.Array<Swift.String>
                }
            }
            /// the widget's kind
            public var type: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.FeedbackWidgetType {
                get {
                    return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.FeedbackWidgetType(__externalRCRefUnsafe: ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget_type_get(self.__externalRCRef()), options: .asBestFittingWrapper)
                }
            }
            /// the widget's ID
            public var widgetId: Swift.String {
                get {
                    return ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget_widgetId_get(self.__externalRCRef())
                }
            }
            /// the widget's version, null when the server gave none
            public var widgetVersion: Swift.String? {
                get {
                    return ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget_widgetVersion_get(self.__externalRCRef())
                }
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// - Parameters:
            ///   - widgetId: the widget's ID
            ///   - type: the widget's kind
            ///   - name: the widget's name, empty when the server gave none
            ///   - tags: the widget's tags
            ///   - widgetVersion: the widget's version, null when the server gave none
            public init(
                widgetId: Swift.String,
                type: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.FeedbackWidgetType,
                name: Swift.String,
                tags: [Swift.String],
                widgetVersion: Swift.String?
            ) {
                let __kt = ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget_init_allocate()
                super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
                { ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_FeedbackWidgetType_Swift_String_Swift_Array_Swift_String__Swift_Optional_Swift_String___(__kt, widgetId, type.__externalRCRef(), name, tags, widgetVersion ?? nil); return () }()
            }
            public func copy(
                widgetId: Swift.String,
                type: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.FeedbackWidgetType,
                name: Swift.String,
                tags: [Swift.String],
                widgetVersion: Swift.String?
            ) -> ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget {
                return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget_copy__TypesOfArguments__Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_FeedbackWidgetType_Swift_String_Swift_Array_Swift_String__Swift_Optional_Swift_String___(self.__externalRCRef(), widgetId, type.__externalRCRef(), name, tags, widgetVersion ?? nil))
            }
        }
        /// Retrieving the feedback widgets and their data for the app's own interface, and reporting their results.
        public final class Feedback: KotlinRuntime.KotlinBase {
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Get a list of available feedback widgets for this device ID, and return what [RetrieveFeedbackWidgets]
            /// would hear: the widgets, or why they could not be retrieved.
            public func getAvailableFeedbackWidgets() async throws -> ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetsResult {
                return try await withKotlinContinuation { continuation, exception, cancellation in
                    let _: Bool = ly_count_kmp_sdk_ModuleFeedback_Feedback_getAvailableFeedbackWidgets(self.__externalRCRef(), Unmanaged.passRetained((continuation as (ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetsResult) -> Swift.Void) as AnyObject).toOpaque(), Unmanaged.passRetained((exception as (Swift.Optional<Swift.Error>) -> Swift.Void) as AnyObject).toOpaque(), cancellation.__externalRCRef())
                }
            }
            /// Get a list of available feedback widgets for this device ID
            /// 
            /// - Parameters:
            ///   - callback: hears the widgets, or why they could not be retrieved
            public func getAvailableFeedbackWidgets(
                callback: (any ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgets)?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleFeedback_Feedback_getAvailableFeedbackWidgets__TypesOfArguments__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_RetrieveFeedbackWidgets___(self.__externalRCRef(), callback.map { it in it.__externalRCRef() } ?? nil); return () }()
            }
            /// Download data for a specific widget so that it can be displayed with a custom UI, and return what
            /// [RetrieveFeedbackWidgetData] would hear: the data, or why it could not be retrieved, also for a null widget.
            /// When requesting this data, it will count as a shown widget (will increment that "shown" count in the dashboard)
            /// 
            /// - Parameters:
            ///   - widgetInfo: the widget, as the widget list gave it
            public func getFeedbackWidgetData(
                widgetInfo: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget?
            ) async throws -> ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetDataResult {
                return try await withKotlinContinuation { continuation, exception, cancellation in
                    let _: Bool = ly_count_kmp_sdk_ModuleFeedback_Feedback_getFeedbackWidgetData__TypesOfArguments__Swift_Optional_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget___(self.__externalRCRef(), widgetInfo.map { it in it.__externalRCRef() } ?? nil, Unmanaged.passRetained((continuation as (ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetDataResult) -> Swift.Void) as AnyObject).toOpaque(), Unmanaged.passRetained((exception as (Swift.Optional<Swift.Error>) -> Swift.Void) as AnyObject).toOpaque(), cancellation.__externalRCRef())
                }
            }
            /// Download data for a specific widget so that it can be displayed with a custom UI
            /// When requesting this data, it will count as a shown widget (will increment that "shown" count in the dashboard)
            /// 
            /// - Parameters:
            ///   - widgetInfo: the widget, as the widget list gave it
            ///   - callback: hears the widget's data, or why it could not be retrieved
            public func getFeedbackWidgetData(
                widgetInfo: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget?,
                callback: (any ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgetData)?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleFeedback_Feedback_getFeedbackWidgetData__TypesOfArguments__Swift_Optional_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_RetrieveFeedbackWidgetData___(self.__externalRCRef(), widgetInfo.map { it in it.__externalRCRef() } ?? nil, callback.map { it in it.__externalRCRef() } ?? nil); return () }()
            }
            /// Manually report a feedback widget in case a custom interface was used
            /// In case widgetResult is passed as "null", it would be assumed that the widget was cancelled
            /// 
            /// - Parameters:
            ///   - widgetInfo: the widget, as the widget list gave it
            ///   - widgetData: the widget's data, as [getFeedbackWidgetData] gave it, to check the widget against
            ///   - widgetResult: the widget's result: a "rating" for an NPS or rating widget, which is an integer or a
            ///     whole number of another type, and the answers
            public func reportFeedbackWidgetManually(
                widgetInfo: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget?,
                widgetData: ExportedKotlinPackages.kotlinx.serialization.json.JsonObject?,
                widgetResult: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleFeedback_Feedback_reportFeedbackWidgetManually__TypesOfArguments__Swift_Optional_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget__Swift_Optional_ExportedKotlinPackages_kotlinx_serialization_json_JsonObject__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), widgetInfo.map { it in it.__externalRCRef() } ?? nil, widgetData.map { it in it.__externalRCRef() } ?? nil, widgetResult.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        public static func retrieveFeedbackWidgetData(
            function: @escaping (ExportedKotlinPackages.kotlinx.serialization.json.JsonObject?, Swift.String?) -> Swift.Void
        ) -> any ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgetData {
            return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_ModuleFeedback_RetrieveFeedbackWidgetData__TypesOfArguments__U28Swift_Optional_ExportedKotlinPackages_kotlinx_serialization_json_JsonObject__U20Swift_Optional_Swift_String_U29202D_U20Swift_Void__(Unmanaged.passRetained((function as (Swift.Optional<ExportedKotlinPackages.kotlinx.serialization.json.JsonObject>, Swift.Optional<Swift.String>) -> Swift.Void) as AnyObject).toOpaque()), conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgetData.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgetData
        }
        public static func retrieveFeedbackWidgets(
            function: @escaping ([ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget]?, Swift.String?) -> Swift.Void
        ) -> any ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgets {
            return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_ModuleFeedback_RetrieveFeedbackWidgets__TypesOfArguments__U28Swift_Optional_Swift_Array_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget___U20Swift_Optional_Swift_String_U29202D_U20Swift_Void__(Unmanaged.passRetained((function as (Swift.Optional<Swift.Array<ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget>>, Swift.Optional<Swift.String>) -> Swift.Void) as AnyObject).toOpaque()), conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgets.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgets
        }
    }
    /// The location module of an SDK instance; the app reaches it through [Location].
    public final class ModuleLocation: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// Setting and disabling the user's location.
        public final class Location: KotlinRuntime.KotlinBase {
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Disable sending of location data. Erases server side saved location information
            public func disableLocation() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleLocation_Location_disableLocation(self.__externalRCRef()); return () }()
            }
            /// Set location parameters. If they are set before begin_session, they will be sent as part of it.
            /// If they are set after, then they will be sent as a separate request.
            /// If this is called after disabling location, it will enable it.
            /// 
            /// - Parameters:
            ///   - countryCode: ISO Country code for the user's country
            ///   - city: Name of the user's city
            ///   - gpsCoordinates: comma separate lat and lng values. For example, "56.42345,123.45325"
            ///   - ipAddress: ipAddress like "192.168.88.33"
            public func setLocation(
                countryCode: Swift.String?,
                city: Swift.String?,
                gpsCoordinates: Swift.String?,
                ipAddress: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleLocation_Location_setLocation__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_String__Swift_Optional_Swift_String__Swift_Optional_Swift_String___(self.__externalRCRef(), countryCode ?? nil, city ?? nil, gpsCoordinates ?? nil, ipAddress ?? nil); return () }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
    }
    /// The SDK's logger. Every Countly instance owns one, so console output and listeners follow that
    /// instance's configuration.
    public final class ModuleLog: KotlinRuntime.KotlinBase {
        /// How severe a log line is, from the most detailed to the most severe.
        public enum LogLevel: KotlinRuntimeSupport._KotlinBridgeable, Swift.CaseIterable, Swift.LosslessStringConvertible, Swift.RawRepresentable {
            case Verbose
            case Debug
            case Info
            case Warning
            case Error
            public var description: Swift.String {
                get {
                    switch self {
                    case .Verbose: "Verbose"
                    case .Debug: "Debug"
                    case .Info: "Info"
                    case .Warning: "Warning"
                    case .Error: "Error"
                    default: fatalError()
                    }
                }
            }
            public var rawValue: Swift.Int32 {
                get {
                    switch self {
                    case .Verbose: 0
                    case .Debug: 1
                    case .Info: 2
                    case .Warning: 3
                    case .Error: 4
                    default: fatalError()
                    }
                }
            }
            public init?(
                _ description: Swift.String
            ) {
                switch description {
                case "Verbose": self = .Verbose
                case "Debug": self = .Debug
                case "Info": self = .Info
                case "Warning": self = .Warning
                case "Error": self = .Error
                default: return nil
                }
            }
            public init?(
                rawValue: Swift.Int32
            ) {
                guard 0..<5 ~= rawValue else { return nil }
                self = LogLevel.allCases[Int(rawValue)]
            }
            public init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                switch ly_count_kmp_sdk_ModuleLog_LogLevel_ordinal(__externalRCRefUnsafe) {
                case 0: self = .Verbose
                case 1: self = .Debug
                case 2: self = .Info
                case 3: self = .Warning
                case 4: self = .Error
                default: fatalError()
                }
            }
            public func __externalRCRef() -> Swift.UnsafeMutableRawPointer {
                return switch self {
                case .Verbose: ly_count_kmp_sdk_ModuleLog_LogLevel_Verbose()
                case .Debug: ly_count_kmp_sdk_ModuleLog_LogLevel_Debug()
                case .Info: ly_count_kmp_sdk_ModuleLog_LogLevel_Info()
                case .Warning: ly_count_kmp_sdk_ModuleLog_LogLevel_Warning()
                case .Error: ly_count_kmp_sdk_ModuleLog_LogLevel_Error()
                default: fatalError()
                }
            }
        }
        /// Receives every line the SDK logs.
        public protocol LogCallback: KotlinRuntime.KotlinBase, ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog._LogCallback {
            /// Called for each logged line, with its text and level.
            func LogHappened(
                logMessage: Swift.String,
                logLevel: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogLevel
            ) -> Swift.Void
        }
        @objc(_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleLog_LogCallback)
        public protocol _LogCallback {
        }
        public protocol __LogCallback: KotlinRuntimeSupport._KotlinBridgeable {
        }
        /// The SDK's logger. Every Countly instance owns one, so console output and listeners follow that
        /// instance's configuration.
        public override init() {
            let __kt = ly_count_kmp_sdk_ModuleLog_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_ModuleLog_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer__(__kt); return () }()
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// Logs [msg] at [LogLevel.Debug].
        public func d(
            msg: Swift.String
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_ModuleLog_d__TypesOfArguments__Swift_String__(self.__externalRCRef(), msg); return () }()
        }
        /// Logs [msg] at [LogLevel.Error], followed by the stack trace of [t] when there is one, and counts
        /// it for the health check, also when nothing receives log lines.
        public func e(
            msg: Swift.String,
            t: ExportedKotlinPackages.kotlin.Throwable?
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_ModuleLog_e__TypesOfArguments__Swift_String_Swift_Optional_ExportedKotlinPackages_kotlin_Throwable___(self.__externalRCRef(), msg, t.map { it in it.__externalRCRef() } ?? nil); return () }()
        }
        /// Logs [msg] at [LogLevel.Info].
        public func i(
            msg: Swift.String
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_ModuleLog_i__TypesOfArguments__Swift_String__(self.__externalRCRef(), msg); return () }()
        }
        public static func logCallback(
            function: @escaping (Swift.String, ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogLevel) -> Swift.Void
        ) -> any ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogCallback {
            return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_ModuleLog_LogCallback__TypesOfArguments__U28Swift_String_U20ExportedKotlinPackages_ly_count_kmp_sdk_ModuleLog_LogLevelU29202D_U20Swift_Void__(Unmanaged.passRetained((function as (Swift.String, ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogLevel) -> Swift.Void) as AnyObject).toOpaque()), conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogCallback
        }
        /// True when anything receives log lines: console logging, a log listener, or a collector of the
        /// SDK's log messages. Use it to skip building expensive log text that nobody would see.
        public func logEnabled() -> Swift.Bool {
            return ly_count_kmp_sdk_ModuleLog_logEnabled(self.__externalRCRef())
        }
        /// Logs [msg] at [LogLevel.Verbose].
        public func v(
            msg: Swift.String
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_ModuleLog_v__TypesOfArguments__Swift_String__(self.__externalRCRef(), msg); return () }()
        }
        /// Logs [msg] at [LogLevel.Warning] and counts it for the health check, also when nothing receives
        /// log lines. The throwable [t] is accepted but not written.
        public func w(
            msg: Swift.String,
            t: ExportedKotlinPackages.kotlin.Throwable?
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_ModuleLog_w__TypesOfArguments__Swift_String_Swift_Optional_ExportedKotlinPackages_kotlin_Throwable___(self.__externalRCRef(), msg, t.map { it in it.__externalRCRef() } ?? nil); return () }()
        }
    }
    /// The ratings of an SDK instance; the app reaches them through [Ratings].
    public final class ModuleRatings: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// Recording the results of rating widgets the app shows with its own interface.
        public final class Ratings: KotlinRuntime.KotlinBase {
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Record user rating widget manually without showing any message dialog.
            /// 
            /// - Parameters:
            ///   - widgetId: widget ID to which this rating will be tied. You get it from the dashboard
            ///   - rating: value from 1 to 5 that will be set as the rating value
            ///   - email: email of the user
            ///   - comment: comment set by the user
            ///   - userCanBeContacted: set true if the user wants you to contact them
            /// 
            /// - Throws:
            ///   - `IllegalStateException`: when [widgetId] is null or empty
            public func recordRatingWidgetWithID(
                widgetId: Swift.String?,
                rating: Swift.Int32,
                email: Swift.String?,
                comment: Swift.String?,
                userCanBeContacted: Swift.Bool
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRatings_Ratings_recordRatingWidgetWithID__TypesOfArguments__Swift_Optional_Swift_String__Swift_Int32_Swift_Optional_Swift_String__Swift_Optional_Swift_String__Swift_Bool__(self.__externalRCRef(), widgetId ?? nil, rating, email ?? nil, comment ?? nil, userCanBeContacted); return () }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
    }
    /// The remote config and A/B testing of an SDK instance; the app reaches it through [RemoteConfig].
    public final class ModuleRemoteConfig: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// The constants of the remote config API.
        public final class Companion: KotlinRuntime.KotlinBase {
            public static var shared: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleRemoteConfig.Companion {
                get {
                    return ExportedKotlinPackages.ly.count.kmp.sdk.ModuleRemoteConfig.Companion.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ModuleRemoteConfig_Companion_get())
                }
            }
            /// The key of a variant's name in the variants the server answers with.
            public var variantObjectNameKey: Swift.String {
                get {
                    return ly_count_kmp_sdk_ModuleRemoteConfig_Companion_variantObjectNameKey_get(self.__externalRCRef())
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
        /// The remote config of an SDK instance: downloading, reading and clearing its values, the A/B tests of their
        /// keys, and the calls meant for testing A/B test experiments.
        public final class RemoteConfig: KotlinRuntime.KotlinBase {
            /// The stored values, as [getValues] returns them. A new map is published whenever the SDK changes them: after
            /// a download, a device ID change that caches or clears them, and [clearAll].
            public var cachedValues: any KotlinCoroutineSupport.KotlinTypedStateFlow<Swift.Dictionary<Swift.String,ExportedKotlinPackages.ly.count.kmp.sdk.RCData>> {
                get {
                    return KotlinCoroutineSupport._KotlinTypedStateFlowImpl<Swift.Dictionary<Swift.String,ExportedKotlinPackages.ly.count.kmp.sdk.RCData>>.create(KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_cachedValues_get(self.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow, Swift.Dictionary<Swift.String,ExportedKotlinPackages.ly.count.kmp.sdk.RCData>.Type.self)
                }
            }
            /// The result of every finished download, emitted after the global download callbacks heard it and before the
            /// download's own callback does. A download refused for missing consent is not emitted. Results are not
            /// replayed to later collectors. A suspend download does not wait for them: on Android and iOS, where the
            /// global download callbacks run on the main thread, it can return before they and this flow heard of it.
            public var downloads: any KotlinCoroutineSupport.KotlinTypedSharedFlow<ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult> {
                get {
                    return KotlinCoroutineSupport._KotlinTypedSharedFlowImpl<ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult>.create(KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_downloads_get(self.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.SharedFlow.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.SharedFlow, ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult.Type.self)
                }
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Clear all stored remote config values.
            public func clearAll() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_clearAll(self.__externalRCRef()); return () }()
            }
            /// Downloads every remote config value and returns what [RCDownloadCallback] would hear.
            public func downloadAllKeys() async throws -> ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult {
                return try await withKotlinContinuation { continuation, exception, cancellation in
                    let _: Bool = ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_downloadAllKeys(self.__externalRCRef(), Unmanaged.passRetained((continuation as (ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult) -> Swift.Void) as AnyObject).toOpaque(), Unmanaged.passRetained((exception as (Swift.Optional<Swift.Error>) -> Swift.Void) as AnyObject).toOpaque(), cancellation.__externalRCRef())
                }
            }
            /// Manual remote config call that will initiate a download of all available remote config keys.
            /// 
            /// - Parameters:
            ///   - callback: This is called when the operation concludes
            public func downloadAllKeys(
                callback: (any ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback)?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_downloadAllKeys__TypesOfArguments__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_RCDownloadCallback___(self.__externalRCRef(), callback.map { it in it.__externalRCRef() } ?? nil); return () }()
            }
            /// Downloads every remote config value except those of the keys in the list [keysToOmit], every value when the
            /// list is empty, and returns what [RCDownloadCallback] would hear.
            public func downloadOmittingKeys(
                keysToOmit: [Swift.String]
            ) async throws -> ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult {
                return try await withKotlinContinuation { continuation, exception, cancellation in
                    let _: Bool = ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_downloadOmittingKeys__TypesOfArguments__Swift_Array_Swift_String___(self.__externalRCRef(), keysToOmit, Unmanaged.passRetained((continuation as (ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult) -> Swift.Void) as AnyObject).toOpaque(), Unmanaged.passRetained((exception as (Swift.Optional<Swift.Error>) -> Swift.Void) as AnyObject).toOpaque(), cancellation.__externalRCRef())
                }
            }
            /// Downloads every remote config value except those of the keys in the list [keysToOmit], every value when the
            /// list is empty.
            /// 
            /// - Parameters:
            ///   - callback: This is called when the operation concludes
            public func downloadOmittingKeys(
                keysToOmit: [Swift.String],
                callback: (any ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback)?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_downloadOmittingKeys__TypesOfArguments__Swift_Array_Swift_String__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_RCDownloadCallback___(self.__externalRCRef(), keysToOmit, callback.map { it in it.__externalRCRef() } ?? nil); return () }()
            }
            /// Downloads the remote config values of the keys in the list [keysToInclude], every value when the list is
            /// empty, and returns what [RCDownloadCallback] would hear.
            public func downloadSpecificKeys(
                keysToInclude: [Swift.String]
            ) async throws -> ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult {
                return try await withKotlinContinuation { continuation, exception, cancellation in
                    let _: Bool = ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_downloadSpecificKeys__TypesOfArguments__Swift_Array_Swift_String___(self.__externalRCRef(), keysToInclude, Unmanaged.passRetained((continuation as (ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult) -> Swift.Void) as AnyObject).toOpaque(), Unmanaged.passRetained((exception as (Swift.Optional<Swift.Error>) -> Swift.Void) as AnyObject).toOpaque(), cancellation.__externalRCRef())
                }
            }
            /// Downloads the remote config values of the keys in the list [keysToInclude], every value when the list is
            /// empty.
            /// 
            /// - Parameters:
            ///   - callback: This is called when the operation concludes
            public func downloadSpecificKeys(
                keysToInclude: [Swift.String],
                callback: (any ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback)?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_downloadSpecificKeys__TypesOfArguments__Swift_Array_Swift_String__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_RCDownloadCallback___(self.__externalRCRef(), keysToInclude, callback.map { it in it.__externalRCRef() } ?? nil); return () }()
            }
            /// Enrolls the user into the A/B tests of the keys in the list [keys].
            public func enrollIntoABTestsForKeys(
                keys: [Swift.String]
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_enrollIntoABTestsForKeys__TypesOfArguments__Swift_Array_Swift_String___(self.__externalRCRef(), keys); return () }()
            }
            /// Takes the user out of the A/B tests of the keys in the list [keys], out of every test when the list is empty.
            public func exitABTestsForKeys(
                keys: [Swift.String]
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_exitABTestsForKeys__TypesOfArguments__Swift_Array_Swift_String___(self.__externalRCRef(), keys); return () }()
            }
            /// Returns all available remote config values and enrolls to A/B tests for those values
            /// 
            /// - Returns: The available RC values
            public func getAllValuesAndEnroll() -> [Swift.String: ExportedKotlinPackages.ly.count.kmp.sdk.RCData] {
                return ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_getAllValuesAndEnroll(self.__externalRCRef()) as! Swift.Dictionary<Swift.String,ExportedKotlinPackages.ly.count.kmp.sdk.RCData>
            }
            /// Return the remote config value for a specific key
            /// 
            /// - Parameters:
            ///   - key: Key for which the remote config value needs to be returned
            /// 
            /// - Returns: The returned value. If no value existed for the key then the inner object (value) will be returned as "null"
            public func getValue(
                key: Swift.String?
            ) -> ExportedKotlinPackages.ly.count.kmp.sdk.RCData {
                return ExportedKotlinPackages.ly.count.kmp.sdk.RCData.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_getValue__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), key ?? nil))
            }
            /// Returns the remote config value for a specific key and enrolls to A/B tests for it
            /// 
            /// - Parameters:
            ///   - key: Key for which the remote config value needs to be returned
            /// 
            /// - Returns: The returned value. If no value existed for the key then the inner object will be returned as "null"
            public func getValueAndEnroll(
                key: Swift.String?
            ) -> ExportedKotlinPackages.ly.count.kmp.sdk.RCData {
                return ExportedKotlinPackages.ly.count.kmp.sdk.RCData.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_getValueAndEnroll__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), key ?? nil))
            }
            /// Returns all available remote config values
            /// 
            /// - Returns: The available RC values
            public func getValues() -> [Swift.String: ExportedKotlinPackages.ly.count.kmp.sdk.RCData] {
                return ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_getValues(self.__externalRCRef()) as! Swift.Dictionary<Swift.String,ExportedKotlinPackages.ly.count.kmp.sdk.RCData>
            }
            /// Register a global callback for when download operations have finished
            /// 
            /// - Parameters:
            ///   - callback: The callback that should be added
            public func registerDownloadCallback(
                callback: (any ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback)?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_registerDownloadCallback__TypesOfArguments__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_RCDownloadCallback___(self.__externalRCRef(), callback.map { it in it.__externalRCRef() } ?? nil); return () }()
            }
            /// Unregister a global download callback
            /// 
            /// - Parameters:
            ///   - callback: The callback that should be removed
            public func removeDownloadCallback(
                callback: (any ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback)?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_removeDownloadCallback__TypesOfArguments__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_RCDownloadCallback___(self.__externalRCRef(), callback.map { it in it.__externalRCRef() } ?? nil); return () }()
            }
            /// Downloads all A/B testing experiments information and returns what [RCVariantCallback] would hear; an error
            /// when the remote config consent is not given.
            /// 
            /// This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
            public func testingDownloadExperimentInformation() async throws -> ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantResult {
                return try await withKotlinContinuation { continuation, exception, cancellation in
                    let _: Bool = ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_testingDownloadExperimentInformation(self.__externalRCRef(), Unmanaged.passRetained((continuation as (ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantResult) -> Swift.Void) as AnyObject).toOpaque(), Unmanaged.passRetained((exception as (Swift.Optional<Swift.Error>) -> Swift.Void) as AnyObject).toOpaque(), cancellation.__externalRCRef())
                }
            }
            /// Download all A/B testing experiments information
            /// 
            /// This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
            /// 
            /// - Parameters:
            ///   - completionCallback: this callback will be called when the network request finished
            public func testingDownloadExperimentInformation(
                completionCallback: (any ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantCallback)?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_testingDownloadExperimentInformation__TypesOfArguments__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_RCVariantCallback___(self.__externalRCRef(), completionCallback.map { it in it.__externalRCRef() } ?? nil); return () }()
            }
            /// Downloads all variants of A/B testing experiments and returns what [RCVariantCallback] would hear; an error
            /// when the remote config consent is not given.
            /// 
            /// This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
            public func testingDownloadVariantInformation() async throws -> ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantResult {
                return try await withKotlinContinuation { continuation, exception, cancellation in
                    let _: Bool = ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_testingDownloadVariantInformation(self.__externalRCRef(), Unmanaged.passRetained((continuation as (ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantResult) -> Swift.Void) as AnyObject).toOpaque(), Unmanaged.passRetained((exception as (Swift.Optional<Swift.Error>) -> Swift.Void) as AnyObject).toOpaque(), cancellation.__externalRCRef())
                }
            }
            /// Download all variants of A/B testing experiments
            /// 
            /// This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
            /// 
            /// - Parameters:
            ///   - completionCallback: this callback will be called when the network request finished
            public func testingDownloadVariantInformation(
                completionCallback: (any ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantCallback)?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_testingDownloadVariantInformation__TypesOfArguments__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_RCVariantCallback___(self.__externalRCRef(), completionCallback.map { it in it.__externalRCRef() } ?? nil); return () }()
            }
            /// Enrolls user for a specific variant of A/B testing experiment and returns what [RCVariantCallback] would
            /// hear; an error when the remote config consent is not given or [keyName] is null.
            /// 
            /// This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
            /// 
            /// - Parameters:
            ///   - keyName: 
            ///     - key value retrieved from the fetched variants
            ///   - variantName: 
            ///     - name of the variant for the key to enroll
            public func testingEnrollIntoVariant(
                keyName: Swift.String?,
                variantName: Swift.String
            ) async throws -> ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantResult {
                return try await withKotlinContinuation { continuation, exception, cancellation in
                    let _: Bool = ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_testingEnrollIntoVariant__TypesOfArguments__Swift_Optional_Swift_String__Swift_String__(self.__externalRCRef(), keyName ?? nil, variantName, Unmanaged.passRetained((continuation as (ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantResult) -> Swift.Void) as AnyObject).toOpaque(), Unmanaged.passRetained((exception as (Swift.Optional<Swift.Error>) -> Swift.Void) as AnyObject).toOpaque(), cancellation.__externalRCRef())
                }
            }
            /// Enrolls user for a specific variant of A/B testing experiment
            /// 
            /// This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
            /// 
            /// - Parameters:
            ///   - keyName: 
            ///     - key value retrieved from the fetched variants
            ///   - variantName: 
            ///     - name of the variant for the key to enroll
            ///   - completionCallback: this callback will be called when the network request finished
            public func testingEnrollIntoVariant(
                keyName: Swift.String?,
                variantName: Swift.String?,
                completionCallback: (any ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantCallback)?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_testingEnrollIntoVariant__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_String__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_RCVariantCallback___(self.__externalRCRef(), keyName ?? nil, variantName ?? nil, completionCallback.map { it in it.__externalRCRef() } ?? nil); return () }()
            }
            /// Returns all experiment information as a Map<String, ExperimentInformation>
            /// 
            /// This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
            /// 
            /// - Returns: Return the information of all available variants
            public func testingGetAllExperimentInfo() -> [Swift.String: ExportedKotlinPackages.ly.count.kmp.sdk.ExperimentInformation] {
                return ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_testingGetAllExperimentInfo(self.__externalRCRef()) as! Swift.Dictionary<Swift.String,ExportedKotlinPackages.ly.count.kmp.sdk.ExperimentInformation>
            }
            /// Returns all variant information as a Map<String, String[]>
            /// 
            /// This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
            /// 
            /// - Returns: Return the information of all available variants
            public func testingGetAllVariants() -> [Swift.String: ExportedKotlinPackages.kotlin.Array] {
                return ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_testingGetAllVariants(self.__externalRCRef()) as! Swift.Dictionary<Swift.String,ExportedKotlinPackages.kotlin.Array>
            }
            /// Returns variant information for a key as a String[]
            /// 
            /// This call is not meant for production. It should only be used to facilitate testing of A/B test experiments.
            /// 
            /// - Parameters:
            ///   - key: 
            ///     - key value to get variant information for
            /// 
            /// - Returns: If returns the stored variants for the given key. Returns "null" if there are no variants for that key.
            public func testingGetVariantsForKey(
                key: Swift.String?
            ) -> ExportedKotlinPackages.kotlin.Array? {
                return { switch ly_count_kmp_sdk_ModuleRemoteConfig_RemoteConfig_testingGetVariantsForKey__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), key ?? nil) { case nil: .none; case let res?: ExportedKotlinPackages.kotlin.Array.__createClassWrapper(externalRCRef: res); } }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
    }
    /// The request queue module of an SDK instance; the app reaches it through [RequestQueue].
    public final class ModuleRequestQueue: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// The request queue of an SDK instance: what is sent, where to, and how the stored requests are kept.
        public final class RequestQueue: KotlinRuntime.KotlinBase {
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Adds header fields to every request sent from now on, or replaces the value of fields with the same name.
            /// A null or empty map, and an empty name, are ignored.
            public func addCustomNetworkRequestHeaders(
                customHeaderValues: ([Swift.String: Swift.String])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_addCustomNetworkRequestHeaders__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_String____(self.__externalRCRef(), customHeaderValues ?? nil); return () }()
            }
            /// Queues [requestMap] as a request of its own, with the parameters every request carries. The keys the SDK
            /// sets itself, such as "app_key" and "device_id", are removed from it.
            public func addDirectRequest(
                requestMap: [Swift.String: Swift.String]
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_addDirectRequest__TypesOfArguments__Swift_Dictionary_Swift_String_Swift_String___(self.__externalRCRef(), requestMap); return () }()
            }
            /// Combines the queued events into a request and starts sending the stored requests.
            public func attemptToSendStoredRequests() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_attemptToSendStoredRequests(self.__externalRCRef()); return () }()
            }
            /// Sends every later request with [appKey]; the stored requests keep the key they were created with, see
            /// [overwriteAppKeys] and [eraseWrongAppKeyRequests]. The new app gets the consent state. The change is not
            /// stored: the next init uses the app key of its config. A null or empty key is ignored.
            public func changeAppKey(
                appKey: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_changeAppKey__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), appKey ?? nil); return () }()
            }
            /// Sends the stored requests and every later request to [serverUrl]. The new server gets the consent state.
            /// The change is not stored: the next init uses the server URL of its config. A URL that is null, empty, not
            /// http(s) or without a host is ignored.
            public func changeServerUrl(
                serverUrl: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_changeServerUrl__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), serverUrl ?? nil); return () }()
            }
            /// Deletes the stored requests that do not carry the current app key, then sends the rest.
            public func eraseWrongAppKeyRequests() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_eraseWrongAppKeyRequests(self.__externalRCRef()); return () }()
            }
            /// In explicit storage mode, writes the queues held in memory to storage.
            public func esWriteCachesToPersistence() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_esWriteCachesToPersistence(self.__externalRCRef()); return () }()
            }
            /// In explicit storage mode, writes the queues held in memory to storage, then tells [callback] whether anything was written.
            public func esWriteCachesToPersistence(
                callback: (any ExportedKotlinPackages.ly.count.kmp.sdk.ExplicitStorageCallback)?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_esWriteCachesToPersistence__TypesOfArguments__Swift_Optional_anyU20ExportedKotlinPackages_ly_count_kmp_sdk_ExplicitStorageCallback___(self.__externalRCRef(), callback.map { it in it.__externalRCRef() } ?? nil); return () }()
            }
            /// In explicit storage mode, writes the queues held in memory to storage on the SDK's background dispatcher.
            /// 
            /// - Returns: true when anything was written; false when nothing was waiting to be written, or outside explicit storage mode
            public func esWriteCachesToPersistenceAndWait() async throws -> Swift.Bool {
                return try await withKotlinContinuation { continuation, exception, cancellation in
                    let _: Bool = ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_esWriteCachesToPersistenceAndWait(self.__externalRCRef(), Unmanaged.passRetained((continuation as (Swift.Bool) -> Swift.Void) as AnyObject).toOpaque(), Unmanaged.passRetained((exception as (Swift.Optional<Swift.Error>) -> Swift.Void) as AnyObject).toOpaque(), cancellation.__externalRCRef())
                }
            }
            /// Deletes every stored request and event without sending them. A request already on its way is still sent.
            public func flushQueues() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_flushQueues(self.__externalRCRef()); return () }()
            }
            /// The proxy in force, as the text it was set with, also when that text cannot be used; null when none was set.
            public func getProxy() -> Swift.String? {
                return ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_getProxy(self.__externalRCRef())
            }
            /// Whether the SDK sends nothing from app crawlers.
            public func ifShouldIgnoreCrawlers() -> Swift.Bool {
                return ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_ifShouldIgnoreCrawlers(self.__externalRCRef())
            }
            /// Whether this device is an app crawler, by its device name.
            public func isDeviceAppCrawler() -> Swift.Bool {
                return ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_isDeviceAppCrawler(self.__externalRCRef())
            }
            /// Whether every request is sent with HTTP POST.
            public func isHttpPostForced() -> Swift.Bool {
                return ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_isHttpPostForced(self.__externalRCRef())
            }
            /// Replaces the app key of every stored request with the current app key, then sends them.
            public func overwriteAppKeys() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_overwriteAppKeys(self.__externalRCRef()); return () }()
            }
            /// Queues a metrics request, with [metricsOverride] replacing or adding metrics. Needs the metrics consent.
            public func recordMetrics(
                metricsOverride: ([Swift.String: Swift.String])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_recordMetrics__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_String____(self.__externalRCRef(), metricsOverride ?? nil); return () }()
            }
            /// Sends the stored requests and every later request through [proxy]: `host:port` or `http://host:port` names
            /// an HTTP proxy, `socks5://host:port` a SOCKS5 proxy, null or a blank text none. While the text is none of
            /// these, nothing is sent and the requests stay stored. A change that ends such a time also fetches the
            /// behavior settings, downloads the remote config values when automatic downloads are on, and sends the
            /// health check unless it was sent. A request on its way when the proxy changes ends as it would have. The
            /// change is not stored: the next init uses the proxy of its config.
            /// 
            /// The requests go to the server URL, whatever kind the proxy is. An app sends them to the onion URL of the
            /// config ([CountlyConfig.setServerURLOnion]) by saying so with the second parameter.
            public func setProxy(
                proxy: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_setProxy__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), proxy ?? nil); return () }()
            }
            /// Sends the stored requests and every later request through [proxy], as [setProxy] with the proxy alone does,
            /// and to the URL of the server the app chooses: with [useOnionUrl] the onion URL of the config, when it has
            /// one ([CountlyConfig.setServerURLOnion]), and without it the server URL, whatever kind the proxy is. For a
            /// config with an onion URL the SDK logs which of the two it is; for one without, it logs a warning when the
            /// onion URL is chosen.
            /// 
            /// The proxy and the choice change together: no request goes through one proxy to the URL chosen for
            /// another. With the proxy in force and another choice, only where the requests go changes. The choice is
            /// not stored either: the next init uses the one of its config.
            public func setProxy(
                proxy: Swift.String?,
                useOnionUrl: Swift.Bool
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleRequestQueue_RequestQueue_setProxy__TypesOfArguments__Swift_Optional_Swift_String__Swift_Bool__(self.__externalRCRef(), proxy ?? nil, useOnionUrl); return () }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
    }
    /// The sessions module of an SDK instance; the app reaches it through [Sessions].
    public final class ModuleSessions: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// The app's own session calls, for manual session control. With automatic session tracking the SDK begins,
        /// updates and ends the sessions itself, and these calls are ignored.
        public final class Sessions: KotlinRuntime.KotlinBase {
            /// Whether a session is running, updated as sessions begin and end. It turns false when the instance is
            /// halted or stopped.
            public var isRunning: any KotlinCoroutineSupport.KotlinTypedStateFlow<Swift.Bool> {
                get {
                    return KotlinCoroutineSupport._KotlinTypedStateFlowImpl<Swift.Bool>.create(KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_ModuleSessions_Sessions_isRunning_get(self.__externalRCRef()), conformsTo: ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow.Type.self) as! any ExportedKotlinPackages.kotlinx.coroutines.flow.StateFlow, Swift.Bool.Type.self)
                }
            }
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Begins a session. Ignored with automatic session tracking, and while a session is running.
            public func beginSession() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleSessions_Sessions_beginSession(self.__externalRCRef()); return () }()
            }
            /// Ends the running session, sending the queued events before it. Ignored with automatic session tracking,
            /// and while no session is running.
            public func endSession() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleSessions_Sessions_endSession(self.__externalRCRef()); return () }()
            }
            /// Sends the time since the last session request as part of the running session. Ignored with automatic
            /// session tracking, in hybrid mode, where the SDK sends the updates, and while no session is running.
            public func updateSession() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleSessions_Sessions_updateSession(self.__externalRCRef()); return () }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
    }
    /// Holds the user properties the app sets until they are saved, and sends them as the user's profile.
    public final class ModuleUserProfile: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// Sets the user's predefined and custom properties and changes custom properties on the server. The changes are
        /// sent with the next save, which the SDK also makes by itself before the requests that follow them.
        public final class UserProfile: KotlinRuntime.KotlinBase {
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Clear queued operations / modifications
            public func clear() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleUserProfile_UserProfile_clear(self.__externalRCRef()); return () }()
            }
            /// Increment custom property value by 1.
            /// 
            /// - Parameters:
            ///   - key: String with property name to increment
            public func increment(
                key: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleUserProfile_UserProfile_increment__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), key ?? nil); return () }()
            }
            /// Increment custom property value by provided value.
            /// 
            /// - Parameters:
            ///   - key: String with property name to increment
            ///   - value: int value by which to increment
            public func incrementBy(
                key: Swift.String?,
                value: Swift.Int32
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleUserProfile_UserProfile_incrementBy__TypesOfArguments__Swift_Optional_Swift_String__Swift_Int32__(self.__externalRCRef(), key ?? nil, value); return () }()
            }
            /// Multiply custom property value by provided value.
            /// 
            /// - Parameters:
            ///   - key: String with property name to multiply
            ///   - value: int value by which to multiply
            public func multiply(
                key: Swift.String?,
                value: Swift.Int32
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleUserProfile_UserProfile_multiply__TypesOfArguments__Swift_Optional_Swift_String__Swift_Int32__(self.__externalRCRef(), key ?? nil, value); return () }()
            }
            /// Create array property, if property does not exist and remove value from array
            /// You can only use it on array properties or properties that do not exist yet
            /// 
            /// - Parameters:
            ///   - key: String with property name for array property
            ///   - value: String with value to remove from array
            public func pull(
                key: Swift.String?,
                value: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleUserProfile_UserProfile_pull__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_String___(self.__externalRCRef(), key ?? nil, value ?? nil); return () }()
            }
            /// Create array property, if property does not exist and add value to array
            /// You can only use it on array properties or properties that do not exist yet
            /// 
            /// - Parameters:
            ///   - key: String with property name for array property
            ///   - value: String with value to add to array
            public func push(
                key: Swift.String?,
                value: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleUserProfile_UserProfile_push__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_String___(self.__externalRCRef(), key ?? nil, value ?? nil); return () }()
            }
            /// Create array property, if property does not exist and add value to array, only if value is not yet in the array
            /// You can only use it on array properties or properties that do not exist yet
            /// 
            /// - Parameters:
            ///   - key: String with property name for array property
            ///   - value: String with value to add to array
            public func pushUnique(
                key: Swift.String?,
                value: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleUserProfile_UserProfile_pushUnique__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_String___(self.__externalRCRef(), key ?? nil, value ?? nil); return () }()
            }
            /// Send provided values to server
            public func save() -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleUserProfile_UserProfile_save(self.__externalRCRef()); return () }()
            }
            /// Save maximal value between existing and provided.
            /// 
            /// - Parameters:
            ///   - key: String with property name to check for max
            ///   - value: int value to check for max
            public func saveMax(
                key: Swift.String?,
                value: Swift.Int32
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleUserProfile_UserProfile_saveMax__TypesOfArguments__Swift_Optional_Swift_String__Swift_Int32__(self.__externalRCRef(), key ?? nil, value); return () }()
            }
            /// Save minimal value between existing and provided.
            /// 
            /// - Parameters:
            ///   - key: String with property name to check for min
            ///   - value: int value to check for min
            public func saveMin(
                key: Swift.String?,
                value: Swift.Int32
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleUserProfile_UserProfile_saveMin__TypesOfArguments__Swift_Optional_Swift_String__Swift_Int32__(self.__externalRCRef(), key ?? nil, value); return () }()
            }
            /// Set value only if property does not exist yet
            /// 
            /// - Parameters:
            ///   - key: String with property name to set
            ///   - value: String value to set
            public func setOnce(
                key: Swift.String?,
                value: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleUserProfile_UserProfile_setOnce__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_String___(self.__externalRCRef(), key ?? nil, value ?? nil); return () }()
            }
            /// Provide a map of user properties to set.
            /// Those can be either custom user properties or predefined user properties
            /// 
            /// - Parameters:
            ///   - data: the properties to set, by key
            public func setProperties(
                data: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleUserProfile_UserProfile_setProperties__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), data.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
            }
            /// Set a single user property. It can be either a custom one or one of the predefined ones.
            /// 
            /// - Parameters:
            ///   - key: the key for the user property
            ///   - value: the value for the user property to be set. The value should be the allowed data type.
            public func setProperty(
                key: Swift.String?,
                value: (any KotlinRuntimeSupport._KotlinBridgeable)?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleUserProfile_UserProfile_setProperty__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable___(self.__externalRCRef(), key ?? nil, value.map { it in it.__externalRCRef() } ?? nil); return () }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// Sets user data values. A picture path that names no file the SDK can read is left out, and a birth year that is
        /// not a whole number is cleared.
        /// 
        /// - Parameters:
        ///   - data: Map with user data
        public func setData(
            data: [Swift.String: Swift.String?]
        ) -> Swift.Void {
            return { ly_count_kmp_sdk_ModuleUserProfile_setData__TypesOfArguments__Swift_Dictionary_Swift_String_Swift_Optional_Swift_String____(self.__externalRCRef(), Dictionary(uniqueKeysWithValues: data.map { key, value in (key, value as! NSObject? ?? NSNull() )})); return () }()
        }
    }
    /// The views module of an SDK instance; the app reaches it through [Views].
    public final class ModuleViews: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleBase {
        /// Records the app's views: views started and stopped by name or ID, paused and resumed, and their segmentation.
        public final class Views: KotlinRuntime.KotlinBase {
            package override init(
                __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
                options: KotlinRuntime.KotlinBaseConstructionOptions
            ) {
                super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
            }
            /// Updates the segmentation of a view
            /// 
            /// - Parameters:
            ///   - viewID: View ID of the view
            ///   - viewSegmentation: New segmentation to update the segmentation of a view in memory
            public func addSegmentationToViewWithID(
                viewID: Swift.String?,
                viewSegmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleViews_Views_addSegmentationToViewWithID__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), viewID ?? nil, viewSegmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
            }
            /// Updates the segmentation of a view
            /// 
            /// - Parameters:
            ///   - viewName: Name of the view
            ///   - viewSegmentation: New segmentation to update the segmentation of a view in memory
            public func addSegmentationToViewWithName(
                viewName: Swift.String?,
                viewSegmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleViews_Views_addSegmentationToViewWithName__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), viewName ?? nil, viewSegmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
            }
            /// Pauses a view with the given ID
            /// 
            /// - Parameters:
            ///   - viewID: view ID
            public func pauseViewWithID(
                viewID: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleViews_Views_pauseViewWithID__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), viewID ?? nil); return () }()
            }
            /// Resumes a view with the given ID
            /// 
            /// - Parameters:
            ///   - viewID: view ID
            public func resumeViewWithID(
                viewID: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleViews_Views_resumeViewWithID__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), viewID ?? nil); return () }()
            }
            /// Set a segmentation to be recorded with all views
            /// 
            /// - Parameters:
            ///   - segmentation: global view segmentation
            public func setGlobalViewSegmentation(
                segmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleViews_Views_setGlobalViewSegmentation__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), segmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
            }
            /// Record a view manually, without automatic tracking
            /// or tracks a view that is not automatically tracked
            /// like a fragment, Message box or a transparent Activity
            /// 
            /// - Parameters:
            ///   - viewName: name of the view
            /// 
            /// - Returns: the view ID, or null when no view started
            public func startAutoStoppedView(
                viewName: Swift.String?
            ) -> Swift.String? {
                return ly_count_kmp_sdk_ModuleViews_Views_startAutoStoppedView__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), viewName ?? nil)
            }
            /// Record a view manually, without automatic tracking
            /// or tracks a view that is not automatically tracked
            /// like a fragment, Message box or a transparent Activity
            /// with segmentation. (This is the main function that is used)
            /// 
            /// - Parameters:
            ///   - viewName: name of the view
            ///   - viewSegmentation: segmentation that will be added to the view, set 'null' if none should be added
            /// 
            /// - Returns: the view ID, or null when no view started
            public func startAutoStoppedView(
                viewName: Swift.String?,
                viewSegmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> Swift.String? {
                return ly_count_kmp_sdk_ModuleViews_Views_startAutoStoppedView__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), viewName ?? nil, viewSegmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil)
            }
            /// Starts a view which would not close automatically (For multi view tracking)
            /// 
            /// - Parameters:
            ///   - viewName: name of the view
            /// 
            /// - Returns: the view ID, or null when no view started
            public func startView(
                viewName: Swift.String?
            ) -> Swift.String? {
                return ly_count_kmp_sdk_ModuleViews_Views_startView__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), viewName ?? nil)
            }
            /// Starts a view which would not close automatically (For multi view tracking)
            /// 
            /// - Parameters:
            ///   - viewName: name of the view
            ///   - viewSegmentation: segmentation that will be added to the view, set 'null' if none should be added
            /// 
            /// - Returns: the view ID, or null when no view started
            public func startView(
                viewName: Swift.String?,
                viewSegmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> Swift.String? {
                return ly_count_kmp_sdk_ModuleViews_Views_startView__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), viewName ?? nil, viewSegmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil)
            }
            /// Stops all views and records a segmentation if set
            /// 
            /// - Parameters:
            ///   - viewSegmentation: view segmentation
            public func stopAllViews(
                viewSegmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleViews_Views_stopAllViews__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), viewSegmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
            }
            /// Stops a view with the given ID if it was open
            /// 
            /// - Parameters:
            ///   - viewID: view ID
            public func stopViewWithID(
                viewID: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleViews_Views_stopViewWithID__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), viewID ?? nil); return () }()
            }
            /// Stops a view with the given ID if it was open
            /// 
            /// - Parameters:
            ///   - viewID: view ID
            ///   - viewSegmentation: view segmentation
            public func stopViewWithID(
                viewID: Swift.String?,
                viewSegmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleViews_Views_stopViewWithID__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), viewID ?? nil, viewSegmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
            }
            /// Stops a view with the given name if it was open
            /// 
            /// - Parameters:
            ///   - viewName: view name
            public func stopViewWithName(
                viewName: Swift.String?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleViews_Views_stopViewWithName__TypesOfArguments__Swift_Optional_Swift_String___(self.__externalRCRef(), viewName ?? nil); return () }()
            }
            /// Stops a view with the given name if it was open
            /// 
            /// - Parameters:
            ///   - viewName: view name
            ///   - viewSegmentation: view segmentation
            public func stopViewWithName(
                viewName: Swift.String?,
                viewSegmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleViews_Views_stopViewWithName__TypesOfArguments__Swift_Optional_Swift_String__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), viewName ?? nil, viewSegmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
            }
            /// Updates the global segmentation for views
            /// 
            /// - Parameters:
            ///   - segmentation: global view segmentation
            public func updateGlobalViewSegmentation(
                segmentation: ([Swift.String: (any KotlinRuntimeSupport._KotlinBridgeable)?])?
            ) -> Swift.Void {
                return { ly_count_kmp_sdk_ModuleViews_Views_updateGlobalViewSegmentation__TypesOfArguments__Swift_Optional_Swift_Dictionary_Swift_String_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable_____(self.__externalRCRef(), segmentation.map { it in Dictionary(uniqueKeysWithValues: it.map { key, value in (key, value as! NSObject? ?? NSNull() )}) } ?? nil); return () }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
    }
    /// A remote config value.
    public final class RCData: KotlinRuntime.KotlinBase {
        /// true when the value was downloaded for the current device ID; false when it was
        /// downloaded for an earlier one and kept, as value caching keeps the values over a device ID change
        public var isCurrentUsersData: Swift.Bool {
            get {
                return ly_count_kmp_sdk_RCData_isCurrentUsersData_get(self.__externalRCRef())
            }
            set {
                return { ly_count_kmp_sdk_RCData_isCurrentUsersData_set__TypesOfArguments__Swift_Bool__(self.__externalRCRef(), newValue); return () }()
            }
        }
        /// the value of the key: a String, Int, Long, Double or Boolean, a kotlinx `JsonObject` or
        /// `JsonArray`, `JsonNull` when the server sent null for the key, or null when there is no value for the key
        public var value: (any KotlinRuntimeSupport._KotlinBridgeable)? {
            get {
                return { switch ly_count_kmp_sdk_RCData_value_get(self.__externalRCRef()) { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }()
            }
            set {
                return { ly_count_kmp_sdk_RCData_value_set__TypesOfArguments__Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable___(self.__externalRCRef(), newValue.map { it in it.__externalRCRef() } ?? nil); return () }()
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// - Parameters:
        ///   - value: the value of the key: a String, Int, Long, Double or Boolean, a kotlinx `JsonObject` or
        ///     `JsonArray`, `JsonNull` when the server sent null for the key, or null when there is no value for the key
        ///   - isCurrentUsersData: true when the value was downloaded for the current device ID; false when it was
        ///     downloaded for an earlier one and kept, as value caching keeps the values over a device ID change
        public init(
            value: (any KotlinRuntimeSupport._KotlinBridgeable)?,
            isCurrentUsersData: Swift.Bool
        ) {
            let __kt = ly_count_kmp_sdk_RCData_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_RCData_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_anyU20KotlinRuntimeSupport__KotlinBridgeable__Swift_Bool__(__kt, value.map { it in it.__externalRCRef() } ?? nil, isCurrentUsersData); return () }()
        }
    }
    /// The result of a remote config download, with what [RCDownloadCallback] hears.
    public final class RCDownloadResult: KotlinRuntime.KotlinBase {
        /// the values the download brought, empty when it brought none
        public var downloadedValues: [Swift.String: ExportedKotlinPackages.ly.count.kmp.sdk.RCData] {
            get {
                return ly_count_kmp_sdk_RCDownloadResult_downloadedValues_get(self.__externalRCRef()) as! Swift.Dictionary<Swift.String,ExportedKotlinPackages.ly.count.kmp.sdk.RCData>
            }
        }
        /// why the download failed, null when it did not or when no reason was given
        public var error: Swift.String? {
            get {
                return ly_count_kmp_sdk_RCDownloadResult_error_get(self.__externalRCRef())
            }
        }
        /// true when every key was downloaded, which replaced the stored values
        public var fullValueUpdate: Swift.Bool {
            get {
                return ly_count_kmp_sdk_RCDownloadResult_fullValueUpdate_get(self.__externalRCRef())
            }
        }
        /// how the download ended
        public var requestResult: ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult {
            get {
                return ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult(__externalRCRefUnsafe: ly_count_kmp_sdk_RCDownloadResult_requestResult_get(self.__externalRCRef()), options: .asBestFittingWrapper)
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// - Parameters:
        ///   - requestResult: how the download ended
        ///   - error: why the download failed, null when it did not or when no reason was given
        ///   - fullValueUpdate: true when every key was downloaded, which replaced the stored values
        ///   - downloadedValues: the values the download brought, empty when it brought none
        public init(
            requestResult: ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult,
            error: Swift.String?,
            fullValueUpdate: Swift.Bool,
            downloadedValues: [Swift.String: ExportedKotlinPackages.ly.count.kmp.sdk.RCData]
        ) {
            let __kt = ly_count_kmp_sdk_RCDownloadResult_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_RCDownloadResult_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String__Swift_Bool_Swift_Dictionary_Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_RCData___(__kt, requestResult.__externalRCRef(), error ?? nil, fullValueUpdate, downloadedValues); return () }()
        }
        public func copy(
            requestResult: ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult,
            error: Swift.String?,
            fullValueUpdate: Swift.Bool,
            downloadedValues: [Swift.String: ExportedKotlinPackages.ly.count.kmp.sdk.RCData]
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult {
            return ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_RCDownloadResult_copy__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String__Swift_Bool_Swift_Dictionary_Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_RCData___(self.__externalRCRef(), requestResult.__externalRCRef(), error ?? nil, fullValueUpdate, downloadedValues))
        }
    }
    /// The result of an A/B test variant or experiment download, or of an enrollment into a variant, with what
    /// [RCVariantCallback] hears.
    public final class RCVariantResult: KotlinRuntime.KotlinBase {
        /// why the call failed, null when it did not
        public var error: Swift.String? {
            get {
                return ly_count_kmp_sdk_RCVariantResult_error_get(self.__externalRCRef())
            }
        }
        /// how the call ended
        public var requestResult: ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult {
            get {
                return ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult(__externalRCRefUnsafe: ly_count_kmp_sdk_RCVariantResult_requestResult_get(self.__externalRCRef()), options: .asBestFittingWrapper)
            }
        }
        package override init(
            __externalRCRefUnsafe: Swift.UnsafeMutableRawPointer,
            options: KotlinRuntime.KotlinBaseConstructionOptions
        ) {
            super.init(__externalRCRefUnsafe: __externalRCRefUnsafe, options: options);
        }
        /// - Parameters:
        ///   - requestResult: how the call ended
        ///   - error: why the call failed, null when it did not
        public init(
            requestResult: ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult,
            error: Swift.String?
        ) {
            let __kt = ly_count_kmp_sdk_RCVariantResult_init_allocate()
            super.init(__externalRCRefUnsafe: __kt, options: .asBoundBridge);
            { ly_count_kmp_sdk_RCVariantResult_init_initialize__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String___(__kt, requestResult.__externalRCRef(), error ?? nil); return () }()
        }
        public func copy(
            requestResult: ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult,
            error: Swift.String?
        ) -> ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantResult {
            return ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantResult.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_RCVariantResult_copy__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String___(self.__externalRCRef(), requestResult.__externalRCRef(), error ?? nil))
        }
    }
    /// A copy of the crash's breadcrumbs, oldest first.
    public static func breadcrumbList(
        _ receiver: ExportedKotlinPackages.ly.count.kmp.sdk.CrashData
    ) -> [Swift.String] {
        return ly_count_kmp_sdk_breadcrumbList__TypesOfArgumentsE__ExportedKotlinPackages_ly_count_kmp_sdk_CrashData__(receiver.__externalRCRef()) as! Swift.Array<Swift.String>
    }
    public static func crashFilterCallback(
        function: @escaping (Swift.String?) -> Swift.Bool
    ) -> any ExportedKotlinPackages.ly.count.kmp.sdk.CrashFilterCallback {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_CrashFilterCallback__TypesOfArguments__U28Swift_Optional_Swift_String_U29202D_U20Swift_Bool__(Unmanaged.passRetained((function as (Swift.Optional<Swift.String>) -> Swift.Bool) as AnyObject).toOpaque()), conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.CrashFilterCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.CrashFilterCallback
    }
    /// The keys of the crash's metrics. [crashMetricsValue] gives the value of each.
    public static func crashMetricsKeys(
        _ receiver: ExportedKotlinPackages.ly.count.kmp.sdk.CrashData
    ) -> [Swift.String] {
        return ly_count_kmp_sdk_crashMetricsKeys__TypesOfArgumentsE__ExportedKotlinPackages_ly_count_kmp_sdk_CrashData__(receiver.__externalRCRef()) as! Swift.Array<Swift.String>
    }
    /// The value of [key] in the crash's metrics, or null when they have none.
    public static func crashMetricsValue(
        _ receiver: ExportedKotlinPackages.ly.count.kmp.sdk.CrashData,
        key: Swift.String
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        return { switch ly_count_kmp_sdk_crashMetricsValue__TypesOfArgumentsE__ExportedKotlinPackages_ly_count_kmp_sdk_CrashData_Swift_String__(receiver.__externalRCRef(), key) { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }()
    }
    /// The keys of the crash's segmentation. [crashSegmentationValue] gives the value of each.
    public static func crashSegmentationKeys(
        _ receiver: ExportedKotlinPackages.ly.count.kmp.sdk.CrashData
    ) -> [Swift.String] {
        return ly_count_kmp_sdk_crashSegmentationKeys__TypesOfArgumentsE__ExportedKotlinPackages_ly_count_kmp_sdk_CrashData__(receiver.__externalRCRef()) as! Swift.Array<Swift.String>
    }
    /// The value of [key] in the crash's segmentation, or null when it has none.
    public static func crashSegmentationValue(
        _ receiver: ExportedKotlinPackages.ly.count.kmp.sdk.CrashData,
        key: Swift.String
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        return { switch ly_count_kmp_sdk_crashSegmentationValue__TypesOfArgumentsE__ExportedKotlinPackages_ly_count_kmp_sdk_CrashData_Swift_String__(receiver.__externalRCRef(), key) { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }()
    }
    /// Puts the device's total and used disk space into crash reports. Without this, the SDK does not read the disk space
    /// on iOS, and a crash report has it only when the app's own metric provider gives it.
    /// 
    /// The reason Apple accepts for sending disk space in a report, 7D9E.1 in a privacy manifest, is a bug report that
    /// the person using the device chooses to submit, and that shows them the disk space. An app that calls this has to
    /// meet that condition.
    /// 
    /// - Returns: Returns the same config object for convenient linking
    public static func enableDiskSpaceInCrashReports(
        _ receiver: ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig
    ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
        return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_enableDiskSpaceInCrashReports__TypesOfArgumentsE__ExportedKotlinPackages_ly_count_kmp_sdk_CountlyConfig__(receiver.__externalRCRef()))
    }
    public static func explicitStorageCallback(
        function: @escaping (Swift.Bool) -> Swift.Void
    ) -> any ExportedKotlinPackages.ly.count.kmp.sdk.ExplicitStorageCallback {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_ExplicitStorageCallback__TypesOfArguments__U28Swift_BoolU29202D_U20Swift_Void__(Unmanaged.passRetained((function as (Swift.Bool) -> Swift.Void) as AnyObject).toOpaque()), conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.ExplicitStorageCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.ExplicitStorageCallback
    }
    public static func globalCrashFilterCallback(
        function: @escaping (ExportedKotlinPackages.ly.count.kmp.sdk.CrashData) -> Swift.Bool
    ) -> any ExportedKotlinPackages.ly.count.kmp.sdk.GlobalCrashFilterCallback {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_GlobalCrashFilterCallback__TypesOfArguments__U28ExportedKotlinPackages_ly_count_kmp_sdk_CrashDataU29202D_U20Swift_Bool__(Unmanaged.passRetained((function as (ExportedKotlinPackages.ly.count.kmp.sdk.CrashData) -> Swift.Bool) as AnyObject).toOpaque()), conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.GlobalCrashFilterCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.GlobalCrashFilterCallback
    }
    public static func rcDownloadCallback(
        function: @escaping (ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult, Swift.String?, Swift.Bool, ([Swift.String: ExportedKotlinPackages.ly.count.kmp.sdk.RCData])?) -> Swift.Void
    ) -> any ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_RCDownloadCallback__TypesOfArguments__U28ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_U20Swift_Optional_Swift_String__U20Swift_Bool_U20Swift_Optional_Swift_Dictionary_Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_RCData__U29202D_U20Swift_Void__(Unmanaged.passRetained((function as (ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult, Swift.Optional<Swift.String>, Swift.Bool, Swift.Optional<Swift.Dictionary<Swift.String,ExportedKotlinPackages.ly.count.kmp.sdk.RCData>>) -> Swift.Void) as AnyObject).toOpaque()), conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback
    }
    public static func rcVariantCallback(
        function: @escaping (ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult, Swift.String?) -> Swift.Void
    ) -> any ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantCallback {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_RCVariantCallback__TypesOfArguments__U28ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_U20Swift_Optional_Swift_String_U29202D_U20Swift_Void__(Unmanaged.passRetained((function as (ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult, Swift.Optional<Swift.String>) -> Swift.Void) as AnyObject).toOpaque()), conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantCallback
    }
    public static func remoteConfigCallback(
        function: @escaping (Swift.String?) -> Swift.Void
    ) -> any ExportedKotlinPackages.ly.count.kmp.sdk.RemoteConfigCallback {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_RemoteConfigCallback__TypesOfArguments__U28Swift_Optional_Swift_String_U29202D_U20Swift_Void__(Unmanaged.passRetained((function as (Swift.Optional<Swift.String>) -> Swift.Void) as AnyObject).toOpaque()), conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.RemoteConfigCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.RemoteConfigCallback
    }
    public static func safeIDGenerator(
        function: @escaping () -> Swift.String
    ) -> any ExportedKotlinPackages.ly.count.kmp.sdk.SafeIDGenerator {
        return KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: ly_count_kmp_sdk_SafeIDGenerator__TypesOfArguments__U2829202D_U20Swift_String__(Unmanaged.passRetained((function as () -> Swift.String) as AnyObject).toOpaque()), conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.SafeIDGenerator.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.SafeIDGenerator
    }
    /// Set which view controllers automatic view tracking leaves out, beside the system's own, which it always leaves
    /// out. A name excludes the controllers whose view has that name, the controllers of the class of that name, and the
    /// controllers of every class below that class.
    /// 
    /// - Parameters:
    ///   - names: view names and class names of view controllers
    /// 
    /// - Returns: Returns the same config object for convenient linking
    public static func setAutomaticViewTrackingExclusions(
        _ receiver: ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig,
        names: [Swift.String]
    ) -> ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig {
        return ExportedKotlinPackages.ly.count.kmp.sdk.CountlyConfig.__createClassWrapper(externalRCRef: ly_count_kmp_sdk_setAutomaticViewTrackingExclusions__TypesOfArgumentsE__ExportedKotlinPackages_ly_count_kmp_sdk_CountlyConfig_Swift_Array_Swift_String___(receiver.__externalRCRef(), names))
    }
    /// The keys of the variant [variantName], none when there is no such variant. [variantValue] gives the value of each.
    public static func variantKeys(
        _ receiver: ExportedKotlinPackages.ly.count.kmp.sdk.ExperimentInformation,
        variantName: Swift.String
    ) -> [Swift.String] {
        return ly_count_kmp_sdk_variantKeys__TypesOfArgumentsE__ExportedKotlinPackages_ly_count_kmp_sdk_ExperimentInformation_Swift_String__(receiver.__externalRCRef(), variantName) as! Swift.Array<Swift.String>
    }
    /// The names of the experiment's variants. [variantKeys] gives the keys of each.
    public static func variantNames(
        _ receiver: ExportedKotlinPackages.ly.count.kmp.sdk.ExperimentInformation
    ) -> [Swift.String] {
        return ly_count_kmp_sdk_variantNames__TypesOfArgumentsE__ExportedKotlinPackages_ly_count_kmp_sdk_ExperimentInformation__(receiver.__externalRCRef()) as! Swift.Array<Swift.String>
    }
    /// The value of [key] in the variant [variantName], or null when there is none.
    public static func variantValue(
        _ receiver: ExportedKotlinPackages.ly.count.kmp.sdk.ExperimentInformation,
        variantName: Swift.String,
        key: Swift.String
    ) -> (any KotlinRuntimeSupport._KotlinBridgeable)? {
        return { switch ly_count_kmp_sdk_variantValue__TypesOfArgumentsE__ExportedKotlinPackages_ly_count_kmp_sdk_ExperimentInformation_Swift_String_Swift_String__(receiver.__externalRCRef(), variantName, key) { case nil: .none; case let res?: KotlinRuntime.KotlinBase.__createBridgeable(externalRCRef: res); } }()
    }
}
@_cdecl("Countly_internal_functional_type_callee_SwiftU2EBool__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_CrashData__")
package func Countly_internal_functional_type_callee_SwiftU2EBool__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_CrashData__(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _result: Swift.Bool = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (ExportedKotlinPackages.ly.count.kmp.sdk.CrashData) -> Swift.Bool)(ExportedKotlinPackages.ly.count.kmp.sdk.CrashData.__createClassWrapper(externalRCRef: _1))
    return _result
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EBool__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_String___")
package func Countly_internal_functional_type_callee_SwiftU2EBool__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_String___(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.String?) -> Swift.Bool {
    let _result: Swift.Bool = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (Swift.Optional<Swift.String>) -> Swift.Bool)(_1)
    return _result
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EBool__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_String__")
package func Countly_internal_functional_type_callee_SwiftU2EBool__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_String__(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.String) -> Swift.Bool {
    let _result: Swift.Bool = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (Swift.String) -> Swift.Bool)(_1)
    return _result
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EString__TypesOfArguments__Swift_UnsafeMutableRawPointer__")
package func Countly_internal_functional_type_callee_SwiftU2EString__TypesOfArguments__Swift_UnsafeMutableRawPointer__(_ pointerToClosure: Swift.UnsafeMutableRawPointer) -> Swift.String {
    let _result: Swift.String = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! () -> Swift.String)()
    return _result
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_FeedbackWidgetDataResult__")
package func Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_FeedbackWidgetDataResult__(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetDataResult) -> Swift.Void)(ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetDataResult.__createClassWrapper(externalRCRef: _1))
    return { _result; return true }()
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_FeedbackWidgetsResult__")
package func Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_FeedbackWidgetsResult__(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetsResult) -> Swift.Void)(ExportedKotlinPackages.ly.count.kmp.sdk.FeedbackWidgetsResult.__createClassWrapper(externalRCRef: _1))
    return { _result; return true }()
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_RCDownloadResult__")
package func Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_RCDownloadResult__(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult) -> Swift.Void)(ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadResult.__createClassWrapper(externalRCRef: _1))
    return { _result; return true }()
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_RCVariantResult__")
package func Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_RCVariantResult__(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantResult) -> Swift.Void)(ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantResult.__createClassWrapper(externalRCRef: _1))
    return { _result; return true }()
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String__Swift_Bool_Swift_Optional_Swift_Dictionary_Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_RCData____")
package func Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String__Swift_Bool_Swift_Optional_Swift_Dictionary_Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_RCData____(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.UnsafeMutableRawPointer, _ _2: Swift.String?, _ _3: Swift.Bool, _ _4: Any?) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult, Swift.Optional<Swift.String>, Swift.Bool, Swift.Optional<Swift.Dictionary<Swift.String,ExportedKotlinPackages.ly.count.kmp.sdk.RCData>>) -> Swift.Void)(ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult(__externalRCRefUnsafe: _1, options: .asBestFittingWrapper), _2, _3, _4.map { it in it as! Swift.Dictionary<Swift.String,ExportedKotlinPackages.ly.count.kmp.sdk.RCData> })
    return { _result; return true }()
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String___")
package func Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String___(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.UnsafeMutableRawPointer, _ _2: Swift.String?) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult, Swift.Optional<Swift.String>) -> Swift.Void)(ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult(__externalRCRefUnsafe: _1, options: .asBestFittingWrapper), _2)
    return { _result; return true }()
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Bool_Swift_Optional_Foundation_NSError___")
package func Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Bool_Swift_Optional_Foundation_NSError___(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.Bool, _ _2: Any?) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (Swift.Bool, Swift.Optional<Foundation.NSError>) -> Swift.Void)(_1, _2.map { it in it as! Foundation.NSError })
    return { _result; return true }()
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Bool__")
package func Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Bool__(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.Bool) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (Swift.Bool) -> Swift.Void)(_1)
    return { _result; return true }()
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_ExportedKotlinPackages_kotlinx_serialization_json_JsonObject__Swift_Optional_Swift_String___")
package func Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_ExportedKotlinPackages_kotlinx_serialization_json_JsonObject__Swift_Optional_Swift_String___(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.UnsafeMutableRawPointer?, _ _2: Swift.String?) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (Swift.Optional<ExportedKotlinPackages.kotlinx.serialization.json.JsonObject>, Swift.Optional<Swift.String>) -> Swift.Void)({ switch _1 { case nil: .none; case let res?: ExportedKotlinPackages.kotlinx.serialization.json.JsonObject.__createClassWrapper(externalRCRef: res); } }(), _2)
    return { _result; return true }()
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_Array_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget___Swift_Optional_Swift_String___")
package func Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_Array_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget___Swift_Optional_Swift_String___(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Any?, _ _2: Swift.String?) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (Swift.Optional<Swift.Array<ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget>>, Swift.Optional<Swift.String>) -> Swift.Void)(_1.map { it in it as! Swift.Array<ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget> }, _2)
    return { _result; return true }()
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_Error___")
package func Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_Error___(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.UnsafeMutableRawPointer?) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (Swift.Optional<Swift.Error>) -> Swift.Void)({ switch _1 { case nil: .none; case let res?: KotlinRuntimeSupport.swiftError(fromKotlinThrowable: KotlinRuntime.KotlinBase.__createClassWrapper(externalRCRef: res)); } }())
    return { _result; return true }()
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_String___")
package func Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_Optional_Swift_String___(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.String?) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (Swift.Optional<Swift.String>) -> Swift.Void)(_1)
    return { _result; return true }()
}

@_cdecl("Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleLog_LogLevel__")
package func Countly_internal_functional_type_callee_SwiftU2EVoid__TypesOfArguments__Swift_UnsafeMutableRawPointer_Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleLog_LogLevel__(_ pointerToClosure: Swift.UnsafeMutableRawPointer, _ _1: Swift.String, _ _2: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _result: Swift.Void = (Unmanaged<AnyObject>.fromOpaque(pointerToClosure).takeUnretainedValue() as! (Swift.String, ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogLevel) -> Swift.Void)(_1, ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogLevel(__externalRCRefUnsafe: _2, options: .asBestFittingWrapper))
    return { _result; return true }()
}

@available(*, deprecated, message: "No SDK call takes this callback. Filter crashes with GlobalCrashFilterCallback, through ConfigCrashes.setGlobalCrashFilterCallback.")
@_cdecl("ly_count_kmp_sdk_CrashFilterCallback_filterCrash__TypesOfArguments__Swift_Optional_Swift_String_____reverse_swift")
package func ly_count_kmp_sdk_CrashFilterCallback_filterCrash__TypesOfArguments__Swift_Optional_Swift_String_____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ crash: Swift.String?) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.CrashFilterCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.CrashFilterCallback
    let _result: Swift.Bool = _self.filterCrash(crash: crash)
    return _result
}

@_cdecl("ly_count_kmp_sdk_ExplicitStorageCallback_WriteToStorageFinished__TypesOfArguments__Swift_Bool____reverse_swift")
package func ly_count_kmp_sdk_ExplicitStorageCallback_WriteToStorageFinished__TypesOfArguments__Swift_Bool____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ writeWasPerformed: Swift.Bool) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.ExplicitStorageCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.ExplicitStorageCallback
    let _result: Swift.Void = _self.WriteToStorageFinished(writeWasPerformed: writeWasPerformed)
    return { _result; return true }()
}

@_cdecl("ly_count_kmp_sdk_GlobalCrashFilterCallback_filterCrash__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_CrashData____reverse_swift")
package func ly_count_kmp_sdk_GlobalCrashFilterCallback_filterCrash__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_CrashData____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ crash: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.GlobalCrashFilterCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.GlobalCrashFilterCallback
    let _result: Swift.Bool = _self.filterCrash(crash: ExportedKotlinPackages.ly.count.kmp.sdk.CrashData.__createClassWrapper(externalRCRef: crash))
    return _result
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getAppVersion__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getAppVersion__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getAppVersion()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getBatteryLevel__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getBatteryLevel__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getBatteryLevel()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getCarrier__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getCarrier__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getCarrier()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getCpu__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getCpu__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getCpu()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getDensity__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getDensity__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getDensity()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getDeviceType__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getDeviceType__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getDeviceType()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getDevice__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getDevice__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getDevice()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getDiskSpaces__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getDiskSpaces__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.UnsafeMutableRawPointer? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<ExportedKotlinPackages.ly.count.kmp.sdk.DiskMetric> = _self.getDiskSpaces()
    return _result.map { it in it.__externalRCRef() } ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getLocale__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getLocale__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getLocale()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getManufacturer__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getManufacturer__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getManufacturer()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getOSVersion__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getOSVersion__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getOSVersion()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getOS__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getOS__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getOS()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getOpenGL__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getOpenGL__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getOpenGL()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getOrientation__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getOrientation__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getOrientation()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getRamCurrent__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getRamCurrent__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getRamCurrent()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getRamTotal__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getRamTotal__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getRamTotal()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getResolution__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getResolution__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getResolution()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getRunningTime__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getRunningTime__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getRunningTime()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getStore__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getStore__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getStore()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getTimezoneOffset__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getTimezoneOffset__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getTimezoneOffset()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_getTotalRAM__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_getTotalRAM__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.getTotalRAM()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_hasHinge__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_hasHinge__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.hasHinge()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_isMuted__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_isMuted__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.isMuted()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_isOnline__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_isOnline__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.isOnline()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_MetricProvider_isRooted__reverse_swift")
package func ly_count_kmp_sdk_MetricProvider_isRooted__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String? {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.MetricProvider
    let _result: Swift.Optional<Swift.String> = _self.isRooted()
    return _result ?? nil
}

@_cdecl("ly_count_kmp_sdk_ModuleFeedback_RetrieveFeedbackWidgetData_onFinished__TypesOfArguments__Swift_Optional_ExportedKotlinPackages_kotlinx_serialization_json_JsonObject__Swift_Optional_Swift_String_____reverse_swift")
package func ly_count_kmp_sdk_ModuleFeedback_RetrieveFeedbackWidgetData_onFinished__TypesOfArguments__Swift_Optional_ExportedKotlinPackages_kotlinx_serialization_json_JsonObject__Swift_Optional_Swift_String_____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ retrievedWidgetData: Swift.UnsafeMutableRawPointer?, _ error: Swift.String?) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgetData.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgetData
    let _result: Swift.Void = _self.onFinished(retrievedWidgetData: { switch retrievedWidgetData { case nil: .none; case let res?: ExportedKotlinPackages.kotlinx.serialization.json.JsonObject.__createClassWrapper(externalRCRef: res); } }(), error: error)
    return { _result; return true }()
}

@_cdecl("ly_count_kmp_sdk_ModuleFeedback_RetrieveFeedbackWidgets_onFinished__TypesOfArguments__Swift_Optional_Swift_Array_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget___Swift_Optional_Swift_String_____reverse_swift")
package func ly_count_kmp_sdk_ModuleFeedback_RetrieveFeedbackWidgets_onFinished__TypesOfArguments__Swift_Optional_Swift_Array_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleFeedback_CountlyFeedbackWidget___Swift_Optional_Swift_String_____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ retrievedWidgets: Any?, _ error: Swift.String?) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgets.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.RetrieveFeedbackWidgets
    let _result: Swift.Void = _self.onFinished(retrievedWidgets: retrievedWidgets.map { it in it as! Swift.Array<ExportedKotlinPackages.ly.count.kmp.sdk.ModuleFeedback.CountlyFeedbackWidget> }, error: error)
    return { _result; return true }()
}

@_cdecl("ly_count_kmp_sdk_ModuleLog_LogCallback_LogHappened__TypesOfArguments__Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleLog_LogLevel____reverse_swift")
package func ly_count_kmp_sdk_ModuleLog_LogCallback_LogHappened__TypesOfArguments__Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_ModuleLog_LogLevel____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ logMessage: Swift.String, _ logLevel: Swift.UnsafeMutableRawPointer) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogCallback
    let _result: Swift.Void = _self.LogHappened(logMessage: logMessage, logLevel: ExportedKotlinPackages.ly.count.kmp.sdk.ModuleLog.LogLevel(__externalRCRefUnsafe: logLevel, options: .asBestFittingWrapper))
    return { _result; return true }()
}

@_cdecl("ly_count_kmp_sdk_RCDownloadCallback_callback__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String__Swift_Bool_Swift_Optional_Swift_Dictionary_Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_RCData______reverse_swift")
package func ly_count_kmp_sdk_RCDownloadCallback_callback__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String__Swift_Bool_Swift_Optional_Swift_Dictionary_Swift_String_ExportedKotlinPackages_ly_count_kmp_sdk_RCData______reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ downloadResult: Swift.UnsafeMutableRawPointer, _ error: Swift.String?, _ fullValueUpdate: Swift.Bool, _ downloadedValues: Any?) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.RCDownloadCallback
    let _result: Swift.Void = _self.callback(downloadResult: ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult(__externalRCRefUnsafe: downloadResult, options: .asBestFittingWrapper), error: error, fullValueUpdate: fullValueUpdate, downloadedValues: downloadedValues.map { it in it as! Swift.Dictionary<Swift.String,ExportedKotlinPackages.ly.count.kmp.sdk.RCData> })
    return { _result; return true }()
}

@_cdecl("ly_count_kmp_sdk_RCVariantCallback_callback__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String_____reverse_swift")
package func ly_count_kmp_sdk_RCVariantCallback_callback__TypesOfArguments__ExportedKotlinPackages_ly_count_kmp_sdk_RequestResult_Swift_Optional_Swift_String_____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ rResult: Swift.UnsafeMutableRawPointer, _ error: Swift.String?) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.RCVariantCallback
    let _result: Swift.Void = _self.callback(rResult: ExportedKotlinPackages.ly.count.kmp.sdk.RequestResult(__externalRCRefUnsafe: rResult, options: .asBestFittingWrapper), error: error)
    return { _result; return true }()
}

@available(*, deprecated, message: "No SDK call takes this callback any more. Use RCDownloadCallback with the remote config download calls, or register it with CountlyConfig.RemoteConfigRegisterGlobalCallback.")
@_cdecl("ly_count_kmp_sdk_RemoteConfigCallback_callback__TypesOfArguments__Swift_Optional_Swift_String_____reverse_swift")
package func ly_count_kmp_sdk_RemoteConfigCallback_callback__TypesOfArguments__Swift_Optional_Swift_String_____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ error: Swift.String?) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.RemoteConfigCallback.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.RemoteConfigCallback
    let _result: Swift.Void = _self.callback(error: error)
    return { _result; return true }()
}

@_cdecl("ly_count_kmp_sdk_SafeIDGenerator_GenerateValue__reverse_swift")
package func ly_count_kmp_sdk_SafeIDGenerator_GenerateValue__reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer) -> Swift.String {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.SafeIDGenerator.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.SafeIDGenerator
    let _result: Swift.String = _self.GenerateValue()
    return _result
}

@_cdecl("ly_count_kmp_sdk_messaging_CountlyNotificationButtonURLHandler_onClick__TypesOfArguments__Swift_String____reverse_swift")
package func ly_count_kmp_sdk_messaging_CountlyNotificationButtonURLHandler_onClick__TypesOfArguments__Swift_String____reverse_swift(_ `self`: Swift.UnsafeMutableRawPointer, _ url: Swift.String) -> Swift.Bool {
    let _self = KotlinRuntime.KotlinBase.__createProtocolWrapper(externalRCRef: `self`, conformsTo: ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyNotificationButtonURLHandler.Type.self) as! any ExportedKotlinPackages.ly.count.kmp.sdk.messaging.CountlyNotificationButtonURLHandler
    let _result: Swift.Bool = _self.onClick(url: url)
    return _result
}


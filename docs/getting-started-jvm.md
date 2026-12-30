# Getting started on the JVM

On the JVM the SDK runs on Java 17 and later, in desktop apps and in other long-running JVM processes. Add it to your
shared module's `commonMain` as the [README](../README.md#installation) shows, or to a JVM-only project as
`io.github.angelix:countly-sdk-kmp-jvm:0.3.1`.

## Initialising

A JVM app tells the SDK two things it can not find out by itself: the directory to keep its files in, and the app's
version. Without them the SDK keeps its files in a directory of the app key's own under `.countly-kmp` in the user's
home directory, and reports version `1.0`. Two processes that share a directory write over each other's files, so an
app that runs more than one process at a time gives each its own directory.

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    .setStorageDirectory(System.getProperty("user.home") + "/.example-app/countly")
    .setApplicationVersion("1.4.0")
val countly = Countly.sharedInstance().init(config)

countly.sessions().beginSession()
// ... the app is in use
countly.sessions().endSession()
```

## The app's lifecycle

Nothing on the JVM tells the SDK when the app is in use, so the app does. Call `onStart()` when the app comes to the
foreground, such as when its window gains focus, and `onStop()` when it leaves it. The calls come in pairs: the app is
in the foreground from the first `onStart()` until the `onStop()` that balances every `onStart()` before it, and an
`onStop()` without an `onStart()` is ignored.

Sessions on the JVM are manual by default: the app begins, updates and ends them itself, as a process without a
foreground, such as a server, has to. `updateSession()` sends a running session's update; with
`enableManualSessionControlHybridMode()` the SDK sends the updates on its timer instead. A desktop app whose sessions
should follow its foreground turns manual session control off: a session then begins with the first `onStart()` and
ends with the balancing `onStop()`:

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    .setStorageDirectory(System.getProperty("user.home") + "/.example-app/countly")
    .disableManualSessionControl()
val countly = Countly.sharedInstance().init(config)

countly.onStart()
// ... the app is in use
countly.onStop()
```

An app that runs its sessions itself also ends the session of a user who signs out, before
`deviceId().changeWithoutMerge(...)`. The change leaves a manual session running, and while one runs the next
`beginSession()` is ignored, so the next user would have no session.

## Device metrics

The SDK reads the operating system and its version, the CPU architecture, the locale, the time zone, and the memory and
disk space. It reports the machine's model as the device, and its manufacturer: on macOS the model `sysctl` gives, such
as `Mac16,5`, made by Apple; on Linux the `product_name` and `sys_vendor` of the firmware's tables in
`/sys/devices/virtual/dmi/id`; on Windows the `SystemProductName` and `SystemManufacturer` of the BIOS in the registry.
It reads them once, on a background thread from the init on, and leaves out what the operating system does not tell. It
does not read the screen resolution, as that would load the desktop's graphics, which on macOS gives the process a Dock
icon. Give the resolution, or replace any other metric, with a metric provider, which leaves out a metric it gives as
an empty text:

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    .setMetricProvider(object : MetricProvider {
        override fun getDevice(): String = "Example Workstation"
        override fun getManufacturer(): String = "Example Computers"
    })
Countly.sharedInstance().init(config)
```

The memory, which a crash report carries, is told by the JDK's module `jdk.management`. An app packaged with jlink or
jpackage has a Java runtime that holds only the modules it names: it names `jdk.management` to have the memory in its
crash reports. Without that module the SDK leaves the memory out.

## What the SDK does on the JVM

- **Storage**: each SDK instance keeps its data in a properties file of its own in the storage directory.
- **Exit**: the SDK's threads do not keep the JVM running, so it exits when the app's own threads end, without a
  `halt`. On its first init the SDK registers a shutdown hook. When the JVM exits, the hook writes what the SDK holds
  in memory to its files. It sends nothing: requests still queued are sent after the app's next init. The exit waits
  at most 3 seconds for the files, so an exit called from one of the SDK's callbacks still ends the JVM.
- **Requests kept from an earlier run** are sent when the app begins a session, or else with the SDK's timer, a minute
  after the init. `requestQueue().attemptToSendStoredRequests()` sends them at once.
- **Crashes**: with `config.crashes.enableCrashReporting()`, the SDK reports uncaught exceptions through the default
  uncaught exception handler and then hands them on to the handler that was in place before it. With no handler in
  place before it, the exception is printed as the JVM prints it. `enableRecordAllThreadsWithCrash()` adds every
  thread's stack trace to a crash report. A UI framework that catches the exceptions of its own thread and ends the
  app itself keeps them from that handler, and so from the SDK: Nucleus does so on its main thread, unless
  `nucleusApplication(exitProcessOnExit = false)` lets the exception reach the app's `main()`. Such an app records the
  exception with `crashes().recordUnhandledException(exception)` before it exits.
- **App start time**: with `config.apm.enableAppStartTimeTracking()`, the time from the JVM's start until the app is
  loaded. A first screen more than a minute after the JVM started records none; `setAppStartTimestampOverride` gives
  the start for it.
- **Views**: the app records its views through `Countly.sharedInstance().views()`; automatic view tracking is not
  available on the JVM.
- **Networking**: requests go through Ktor with the OkHttp engine. Certificate and public key pinning
  (`enableCertificatePinning`, `enablePublicKeyPinning`) check the server's certificate after the JVM's own checks.

Next: [Kotlin additions](kotlin-additions.md), [differences from the Android SDK](differences-from-android-sdk.md).

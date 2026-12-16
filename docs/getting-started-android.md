# Getting started on Android

The SDK runs on Android 7.0 (API 24) and later. Add it to your shared module as the [README](../README.md#installation)
shows; Android apps that do not share code with other platforms add the same dependency to their app module.

## Core library desugaring

The SDK reads time zones through `java.time`, which Android has from 8.0 (API 26) on. Your app module turns on
[core library desugaring](https://developer.android.com/studio/write/java8-support#library-desugaring), which brings
`java.time` along for the versions before it:

```kts
android {
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
}
```

The build asks for it whatever your app's minSdk is. Without these lines, or with a version of `desugar_jdk_libs`
before 2.1.5, it fails at the `checkAarMetadata` task, which names the SDK as the dependency that requires core
library desugaring.

## Permissions

The SDK sends its data over the network. Declare the permission in your app's manifest, as for the official SDK:

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

An app that targets Android 17 (API 37) or later and reports to a Countly server on the local network, at a private
address such as a server in the office or `10.0.2.2` from the emulator, also needs the `ACCESS_LOCAL_NETWORK` runtime
permission: declare it and request it before the SDK sends. Without it the requests time out and stay queued. An app
that targets API 36 or lower does not declare it; see Android's
[local network permission](https://developer.android.com/privacy-and-security/local-network-permission) guide.

## Initialising

Initialise the SDK once, in your `Application`'s `onCreate`, with the `Application` itself:

```kotlin
class ExampleApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val config = CountlyConfig(this, "YOUR_APP_KEY", "https://your.countly.server")
            .setLoggingEnabled(true)
        Countly.sharedInstance().init(config)
    }
}
```

Given the `Application`, the SDK follows the app's activities by itself: a content provider the SDK merges into your
manifest registers its activity callbacks before `Application.onCreate` runs, so no activity is missed. Sessions begin
when the app comes to the foreground and end when it leaves it, the orientation is tracked, and the app's calls to
`Countly.applicationOnCreate()`, `onStart`, `onStop` and `onConfigurationChanged`, which the official SDK asks for, are
not needed and are ignored.

Turn logging off for release builds, or keep it on in debug builds only.

## Automatic view tracking

The SDK can record a view for every activity the user sees, named after the activity's class. Leave out the activities
that are not screens of their own:

```kotlin
val config = CountlyConfig(application, "YOUR_APP_KEY", "https://your.countly.server")
    .enableAutomaticViewTracking()
    .setAutomaticViewTrackingExclusions(arrayOf(SplashActivity::class.java))
Countly.sharedInstance().init(config)
```

`enableAutomaticViewShortNames()` names the views by the class's simple name instead of its full name. Views the app
records itself, through `Countly.sharedInstance().views()`, work with or without automatic tracking.

## Initialising without the Application

An app that initialises the SDK with a `Context` other than its `Application` tells the SDK about each activity itself,
as with the official SDK:

```kotlin
class ExampleActivity : Activity() {
    override fun onStart() {
        super.onStart()
        Countly.sharedInstance().onStart(this)
    }

    override fun onStop() {
        Countly.sharedInstance().onStop()
        super.onStop()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Countly.sharedInstance().onConfigurationChanged(newConfig)
    }
}
```

## Native crashes

A crash in native (NDK) code ends the process before the SDK can report it. To have such crashes reported, add
Countly's `sdk-native` library to your app. It catches them with Breakpad and writes a dump of each to the
`Countly/CrashDumps` folder of the app's cache directory:

```kts
dependencies {
    implementation("ly.count.android:sdk-native:<version>")
}
```

Start it in your `Application`'s `onCreate`, before anything that can crash:

```kotlin
CountlyNative.initNative(applicationContext)
```

The next time the app starts, the SDK finds the dumps at `init`, reports each as a fatal crash and removes it:

- **The report** carries the dump, the device's metrics and the crash segmentation of the config. It carries no
  breadcrumbs and nothing of the device's state (memory, battery, orientation), which would be the next start's and
  not the crash's.
- **Consent**: without the crashes consent at `init` the dumps are removed and not reported. They hold the memory of
  the process, which the SDK does not keep on the device waiting for a consent.
- **Which instance**: only the default instance, `Countly.sharedInstance()`, reports the dumps, since the library
  writes the dumps of the whole process to the one folder. An app that initialises named instances only keeps its
  dumps on the disk, and each named instance that finds some logs a warning.
- **Order**: the dumps are reported oldest first.
- **Limits**: a dump of more than 3 MB is removed and not reported. A dump that finds more than about 1 MB of
  requests waiting to be sent is not reported at that start: the newest such dump stays in the folder for a later
  start, and the others are removed. A dump's report is as large as the dump and a third, and the SDK reads and
  writes its request queue whole, so an app that crashes at each start, before anything is sent, would otherwise fill
  the queue with its dumps until it has no memory left to start with. Such an app reports the first of its crashes,
  and the last of them once its requests are sent.
- `enableCrashReporting()` is not needed for it. When the server's settings turn crash reporting off, the dumps are
  left where they are.

The server has to take a request as large as a dump and a third. Countly's own nginx configuration takes 100 MB,
while nginx by itself refuses more than 1 MB with the status 413: the SDK then keeps the report and tries it again
before each of the requests behind it, which wait.

To see names in place of the addresses of a dump, upload your app's native symbols to the server, as the official
SDK's documentation describes.

With the [sample app](../sample/README.md) on an emulator and `sdk-native` 26.1.6, a native crash was tried against a
local Countly server: the library wrote the dump, the SDK reported it at the next start, and the server listed a
fatal native crash. Symbols on the server were not tried, nor was a phone.

## What the SDK does on Android

- **Storage**: each SDK instance keeps its data in a `SharedPreferences` file of its own. The files are not the
  official SDK's, so an app moving from it starts with a new device ID unless it sets one.
- **Crashes**: with `config.crashes.enableCrashReporting()`, the SDK reports uncaught exceptions through the default
  uncaught exception handler and then hands them on to the handler that was in place before it. Native (NDK) crashes
  are reported at the next start, from the dumps that Countly's `sdk-native` library writes: see
  [Native crashes](#native-crashes).
- **Device metrics**: the device, OS, screen, carrier, locale and app version are read as the official SDK reads them.
- **Networking**: requests go through Ktor with the OkHttp engine. Certificate and public key pinning
  (`enableCertificatePinning`, `enablePublicKeyPinning`) check the server's certificate after the system's own checks.

Next: [push notifications](push-notifications-android.md), [Kotlin additions](kotlin-additions.md),
[moving from an official Countly SDK](moving-from-the-official-sdk.md),
[differences from the Android SDK](differences-from-android-sdk.md).

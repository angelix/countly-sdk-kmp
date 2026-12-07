# Getting started on Android

The SDK runs on Android 8.0 (API 26) and later. Add it to your shared module as the [README](../README.md#installation)
shows; Android apps that do not share code with other platforms add the same dependency to their app module.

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

## What the SDK does on Android

- **Storage**: each SDK instance keeps its data in a `SharedPreferences` file of its own. The files are not the
  official SDK's, so an app moving from it starts with a new device ID unless it sets one.
- **Crashes**: with `config.crashes.enableCrashReporting()`, the SDK reports uncaught exceptions through the default
  uncaught exception handler and then hands them on to the handler that was in place before it. Native (NDK) crashes
  are not reported yet.
- **Device metrics**: the device, OS, screen, carrier, locale and app version are read as the official SDK reads them.
- **Networking**: requests go through Ktor with the OkHttp engine. Certificate and public key pinning
  (`enableCertificatePinning`, `enablePublicKeyPinning`) check the server's certificate after the system's own checks.

Next: [push notifications](push-notifications-android.md), [Kotlin additions](kotlin-additions.md),
[differences from the Android SDK](differences-from-android-sdk.md).

# Moving from an official Countly SDK

An app that used the Countly Android SDK or the Countly iOS SDK has data of that SDK on its users' devices: the device
ID, and the requests the SDK had not sent yet. This SDK keeps its own data apart from it. With one option on the
config, the SDK takes that data over when it starts, so the app's users stay the users they were and what the
official SDK had queued is sent.

The option is off by default, and it does nothing on the JVM.

## Turning it on

Set the option on the config before `init`. On Android:

```kotlin
val config = CountlyConfig(application, "YOUR_APP_KEY", "https://your.countly.server")
    .enableMigrationFromOfficialSdk()
Countly.sharedInstance().init(config)
```

On iOS:

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    .enableMigrationFromOfficialSdk()
Countly.sharedInstance().init(config)
```

The default instance takes the data over in its `init`, before anything of the SDK reads the device ID or the queues.
An instance with a name does not: the official SDK stored for the app as a whole. Keep the option in the app for as
long as a user may still come from a version that had the official SDK; an `init` that finds the data taken over
already does nothing.

## What is taken over

- **The device ID**, with its kind: one the SDK generated, one the app gave, or the temporary one. It is taken when
  this SDK has stored no device ID, which is the case at its first `init` in the app. A stored device ID goes before
  the one of `setDeviceId`, as in the official SDKs, so with a device ID taken over the config's is not used.
- **The requests that were not sent yet.** They go before this SDK's own requests and are sent as the official SDK
  queued them: with their own times, to which the config's timestamp offset is not added, their own device IDs and the
  `sdk_name` and `sdk_version` of the SDK that made them. Consent is not asked for them again, since the official SDK
  recorded them under the consent of their time. They wait as every queued request does, for instance while a proxy is
  not known.
- **On Android, the events** that were not in a request yet. They join this SDK's event queue and go out in its next
  request with events. The iOS SDK keeps such events in memory only, so there are none to take.

Older versions of the Android SDK queued requests that did not name their device ID, which the SDK added when it sent
them. Such requests get the device ID they would have been sent under, a changed device ID and a merge included;
which ID a request gets follows the Android SDK's own update of such a queue. Every other parameter of the request
stays as it was queued.

Not taken over: remote config values, the server's SDK behavior settings, the state of the star rating and of the
health check, what the Android SDK stored for push, an advertising ID, and on iOS the crash log of the app's
breadcrumbs.

## What happens to the official SDK's data

Once this SDK holds what it took in its own storage, it removes the official SDK's queues and notes in the official
SDK's storage that the data was taken over:

| | Removed | Kept | The note |
|---|---|---|---|
| Android | the request queue and the event queue in the SharedPreferences file `COUNTLY_STORE` | the device ID and everything else in that file | `ly.count.kmp.sdk.migrated` in `COUNTLY_STORE` |
| iOS | the file `Countly.dat` in Application Support, which holds the request queue | the device ID and everything else in the standard user defaults | `ly.count.kmp.sdk.migrated` in the standard user defaults |

A version of the app that has the official SDK again finds its device ID and no queue, so it sends nothing a second
time. On iOS a queue file that could not be removed is logged and counts as taken over all the same.

The data is taken over once. An `init` that finds the note does nothing, also after `halt()`, which makes the next
`init` start as a new user: the official SDK's device ID does not come back. What an official SDK stores after the
note is left to it.

A process that ends in the middle loses nothing and doubles nothing: the next `init` takes over what is left, without
the requests and events this SDK already holds.

When the SDK can not write what it took to its storage, or its note to the official SDK's, the official SDK's data
stays as it is, and the next `init` takes it over again. A request that was sent in between is then sent a second
time.

## Data that can not be read

- On iOS before the device's first unlock after a restart the app may not read its files. A queue file that is there
  and can not be read, for this or any other reason, leaves everything as it is: nothing is taken over then, and the
  next `init` tries again.
- A request queue file on iOS that does not hold a request queue gives no requests, and an event on Android that can
  not be read is left out. The rest is taken over.
- Requests that an older Android SDK queued without device IDs are not taken over when `COUNTLY_STORE` holds no device
  ID to send them under.
- Data of an Android SDK newer than this SDK knows, a data layout above 4, is left as it is.

The SDK logs each of these, and none of them stops `init`.

## Limits

- The official SDK's device ID is taken only while this SDK has stored none. An app that ran this SDK before it turned
  the option on keeps the device ID this SDK stored; the official SDK's requests are still sent under the device ID
  they name, and on Android its events under this SDK's.
- The requests keep the app key they were queued under. An app that changes its app key as it moves handles them as
  any queued request of another app key, with `requestQueue().overwriteAppKeys()` or
  `requestQueue().eraseWrongAppKeyRequests()`.
- An `init` on iOS before the device's first unlock leaves the official SDK's data for a later `init`, and goes on
  with the device ID of the config or one it generates. This SDK stores that device ID, so the later `init` takes the
  official SDK's requests and not its device ID. An app that gives the same device ID in its config as it gave the
  official SDK is not affected.
- An `init` before the device's first unlock was tried on the simulator, with a file the app may not read, and not on
  a locked iPhone.
- On iOS the data is that of the Countly iOS SDK, [countly-sdk-ios](https://github.com/Countly/countly-sdk-ios). The
  Countly Swift SDK, [countly-sdk-swift](https://github.com/Countly/countly-sdk-swift), keeps its device ID in the same
  place and its requests in a database of its own: from an app that used it, the device ID is taken and the requests
  are not. This was read in the source of its version 26.8.0, and not tried with its data.

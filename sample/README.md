# Countly KMP sample

An app that exercises the SDK on every platform it supports: Android, iOS and the desktop JVM. The three apps share one
Compose Multiplatform screen with a section per feature, and they report to a local Countly server that runs in
Docker. The sample builds the SDK from this repository, so a change to the SDK shows in the sample at its next build.

| Directory    | What it holds                                                                    |
|--------------|----------------------------------------------------------------------------------|
| `shared`     | The screen, the controller that calls the SDK, and their tests                   |
| `androidApp` | The Android app                                                                  |
| `iosApp`     | The iOS app: a SwiftUI app hosting the screen, as an XcodeGen project            |
| `desktopApp` | The desktop app, built with Compose for Desktop                                  |
| `server`     | A local Countly server, Community Edition                                        |

## What the screen shows

- **State**: whether the SDK runs, whether a session runs, and the device ID with its type.
- **Setup**: the server URL, the app key, an optional device ID, whether the SDK requires consent, whether it logs
  to the console, and an optional proxy. **Start** initialises the SDK with them, **Stop** stops it and keeps its
  stored data, and **Halt and erase** stops it and erases what it stored, the device ID included. **Run every
  action** begins a session if none runs, then records an example of each feature below and sends what is queued.
  **Set proxy** makes the proxy field's text the running SDK's proxy and saves it; **Activity** then shows the proxy
  the SDK reports. [Privacy options](../docs/privacy.md) lists the texts the SDK reads as a proxy.
- One section per feature: sessions, events and timed events, views, crashes (breadcrumbs, a handled exception,
  **Crash the app**, and on Android and iOS **Crash natively**), the user profile, consent, push notifications (on
  Android and iOS), remote config, the device ID, performance traces, location, and the request queue. Each field
  starts with an example value.
- **Activity**: the SDK's log, newest first, with the sample's own notes marked `[Sample]`.

The sample sends each event as soon as it is recorded, so it reaches the server without waiting for a queue to fill.
It turns on crash reporting and app start time tracking. The Android app also starts Countly's `sdk-native` library,
which catches native crashes.

## The local server

The server needs Docker. From the repository's root:

```shell
docker compose -f sample/server/docker-compose.yml up -d
```

The dashboard is at <http://localhost:8080> once its containers are up, a minute or two at the first start. The
server answers this computer only; a phone needs it open to the network, as its section shows. On the first visit:

1. Create the admin account the dashboard asks for.
2. Create an application. **Management > Applications** shows its **App Key**, which the sample needs.
3. To try remote config, open **Improve > Remote Config**, choose **Add parameter**, and add `sample_greeting` with
   any text as its value. The sample's **Download all** shows it.

If you keep the admin password or the app key in `sample/server/.local-credentials`, git ignores that file.

The server is the Community Edition, which has no user profiles and no performance monitoring: those two are
Enterprise features. The SDK still sends both, and **Management > Incoming Data Logs** lists the requests, but the
dashboard shows no profiles and no traces.

To stop the server, run `docker compose -f sample/server/docker-compose.yml down`; add `-v` to erase its data too.

## Running the apps

Each app saves Setup's values when you choose Start, so you enter the server URL and the app key once.

### Desktop

```shell
./gradlew -p sample :desktopApp:run
```

The server URL starts as `http://localhost:8080`. The SDK keeps its data in `~/.countly-kmp-sample`. Sessions on the
JVM are manual, so the Sessions section's buttons begin and end them; with **Sessions follow the window** switched on
before Start, a session runs while the window has focus instead.

### Android emulator

```shell
./gradlew -p sample :androidApp:installDebug
```

The server URL starts as `http://10.0.2.2:8080`, the address at which the emulator reaches your computer. On Android
17 and later, the app asks at launch to find and connect to nearby devices: that is its access to the local network,
and without it every request to a server on your network times out.

### Android phone over the local network

Open the server to your network: until you finish the dashboard's first-run setup, anyone on the network can create
its admin account.

```shell
SAMPLE_SERVER_LISTEN_ADDRESS=0.0.0.0 docker compose -f sample/server/docker-compose.yml up -d
```

Install the same way, with the phone on the same network as your computer, and set the server URL to your computer's
address on that network, such as `http://192.168.1.20:8080`. The sample allows plain `http`, which a real app should
not. Running `docker compose -f sample/server/docker-compose.yml up -d` again closes the server to the network.

### iOS simulator

The Xcode project is generated with [XcodeGen](https://github.com/yonaskolb/XcodeGen):

```shell
cd sample/iosApp
xcodegen
open iosApp.xcodeproj
```

Run the `iosApp` scheme on a simulator. Its build runs Gradle to compile the shared Kotlin code into the `Shared`
framework. The server URL starts as `http://localhost:8080`, which the simulator shares with your computer.

To run on an iPhone, open the server to your network and set the server URL to your computer's address on it, as on
an Android phone, and choose your team under the target's **Signing & Capabilities**. iOS asks once for access to the
local network.

## Push notifications

The **Push notifications** section is on Android and iOS; the SDK has no push on the JVM. Start the SDK from Setup
first: until its first start on a device the SDK has stored no push consent and shows no message. If Setup requires
consent, give the `push` consent in the Consent section too: without it the SDK shows no message and sends no token.

### Android

The section shows the push provider, the device's token, the push consent and whether the app may post notifications;
**Ask for permission** asks the user for that on Android 13 and later. The app needs no Firebase project to show a
message: the field holds a message's data as Firebase would hand it to the app, one `key=value` per line, and three
buttons give it to the SDK.

- **Show as the SDK would** shows a dialog while the app is in the foreground and a notification otherwise. To see the
  notification, switch on **Wait 5 seconds first** and leave the app.
- **Notification** and **Dialog** show the message one way, whatever the app's state.

The example message has a link, two buttons, and a picture the local server has, at the emulator's address for it. A
tap on the notification or on a button, the dialog's included, records a `[CLY]_push_action` event and opens the
link. When the tap starts the app's process anew, the link opens and the event is recorded once the SDK is started,
unless Setup requires consent.

To get messages from a Countly server through Firebase Cloud Messaging, add an Android app with the package name
`ly.count.kmp.sample` to a Firebase project of your own, and put its `google-services.json` into `sample/androidApp`;
git ignores the file. The build then applies the Google services plugin and adds the sample's messaging service, and
the app hands Firebase's token to the SDK at each start. The server needs the Firebase project's credentials, which
its dashboard takes in the application's push settings.

### iOS

The section shows what became of the device token and the push consent, and **Ask for permission** asks the user
whether the app may show notifications. The app delegate, in `iosApp/iosApp/AppDelegate.swift`, forwards the token
and the notification centre's calls to the SDK. The `NotificationService` extension gives a notification its buttons
and its picture, with the SDK's Swift file from `notification-service-ios`.

On a simulator, send the running app one of the three payloads of `sample/iosApp/push`:

```shell
xcrun simctl push booted ly.count.kmp.sample sample/iosApp/push/plain.apns
```

`plain.apns` is a notification with a link; `buttons.apns` adds two buttons and `picture.apns` a picture from the
local server. With the app in the foreground the notification is a banner, and a tap on a notification records a
`[CLY]_push_action` event and opens the link.

- The buttons and the picture are the extension's work, and the simulator's push command did not run the extension
  on the iOS 18 simulator this was tried on: there the two payloads show their title and text only. Their buttons
  and picture need a notification that comes through Apple's push service.
- The sample starts the SDK from Setup and not at launch, so a tap on a notification that starts the app is not
  recorded and its link is not opened. Send the notification once the SDK is started from Setup, with the app in
  front or behind.

Notifications from a Countly server need an iPhone, your team under the target's **Signing & Capabilities**, a bundle
identifier of your own with the Push Notifications capability, and your APNs key in the application's push settings
on the dashboard. The sample registers as a development build (`CountlyPushTestMode.Development`).

## Launch options

Each app also takes the server URL, the app key and the proxy when it is launched, and can start the SDK and run
every action at once. The values it is given replace what Setup holds.

| Option              | Effect                                     |
|---------------------|--------------------------------------------|
| `--server URL`      | Sets the server URL                        |
| `--app-key KEY`     | Sets the app key                           |
| `--proxy TEXT`      | Sets the proxy; an empty text sets none    |
| `--autorun`         | Starts the SDK, then runs every action     |
| `--native-crash`    | Starts the SDK, then crashes natively      |
| `--view-tour`       | iOS: automatic views and a tour of screens |

With `--view-tour` the iOS app starts the SDK with automatic view tracking and shows screens of its own one after
the other: one presented over the sample's screen, one pushed onto it, a page sheet over that, and the way back.
The SDK records each as a view under its title, and the sample's own screen under the name of its view controller's
class.

```shell
# Desktop
./gradlew -p sample :desktopApp:run --args="--server http://localhost:8080 --app-key YOUR_APP_KEY --autorun"

# Android: the options are the extras server, appKey, proxy, autorun and nativeCrash (--ez nativeCrash true); -S
# stops the app first, as it reads them only when it starts
adb shell am start -S -n ly.count.kmp.sample/.android.MainActivity \
    --es server http://10.0.2.2:8080 --es appKey YOUR_APP_KEY --ez autorun true

# iOS simulator, once the app is installed
xcrun simctl launch booted ly.count.kmp.sample --server http://localhost:8080 --app-key YOUR_APP_KEY --autorun
```

## What to look for on the dashboard

After **Run every action** on each app:

- **Analytics > Technology**, on its Platforms tab, and **Analytics > Sessions**: users and sessions on Android, iOS
  and the desktop's operating system.
- **Events**: `purchase`, with its `item` and `tier` segments, and the timed event `level`.
- **Analytics > Views**: `Settings`.
- **Improve > Crashes**: the handled exception, `A handled exception from the sample`, as a non-fatal crash for each
  platform.
- **Analytics > Geo**: Greece, from the location the sample sets.

To see an unhandled crash, tap **Crash the app**. On Android and iOS the app ends at once; open it again and choose
**Start**, and the SDK sends the crash it stored. The desktop app keeps running: Compose for Desktop shows an exception
nothing caught in a dialog and closes the window when you dismiss it, while the SDK records the crash and sends it.
**Improve > Crashes** then lists `An unhandled crash from the sample` as a fatal crash.

To see a native crash on Android or iOS, tap **Crash natively**, or launch the app with the native crash option, and
then open the app again and choose **Start**:

- The Android app crashes in the `sdk-native` library, which writes a dump of the crash; the SDK reports the dump at
  its next start, and **Improve > Crashes** lists a fatal native crash. The dump of the sample is over a megabyte,
  which the local server's nginx is set to accept (`client_max_body_size` in `sample/server/nginx.conf`).
- The iOS app writes to memory it does not own, and the SDK records the signal as the app ends:
  **Improve > Crashes** lists `Fatal Signal: App terminated by SIGSEGV`. Run the app without Xcode's debugger for
  it, which takes the signal before the SDK does.

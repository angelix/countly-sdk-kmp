# Push notifications on Android

The SDK shows the messages your Countly server sends through Firebase Cloud Messaging (FCM) or Huawei Push Kit (HMS),
sends the device's push token to the server, and records what the user taps. It works as the Countly Android SDK's
push does, and its classes have the same names, in the package `ly.count.kmp.sdk.messaging`.

The SDK has no dependency on Firebase or on Huawei's push kit. Your app adds the provider's library, and hands the
token and the messages it gets from the provider to the SDK.

## What your app adds

### The provider's library

For Firebase, set your app up as Firebase's own guide says (the `google-services.json` file and the Google services
Gradle plugin), and add the messaging library to your Android app, in the version that guide names:

```kts
dependencies {
    implementation("com.google.firebase:firebase-messaging:<version>")
}
```

At `CountlyPush.init` the SDK looks for Firebase's and Huawei's messaging classes by name. Without either it logs an
error and push stays off.

### The manifest

Declare your messaging service, which the next section shows, and the permission to post notifications, which Android
13 and later ask the user for. Your app requests the permission at a moment of its choosing; the SDK does not ask.

```xml
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

<application>
    <service
        android:name=".ExampleMessagingService"
        android:exported="false">
        <intent-filter>
            <action android:name="com.google.firebase.MESSAGING_EVENT" />
        </intent-filter>
    </service>
</application>
```

The SDK's own manifest, which the build merges into yours, declares `CountlyPushActivity`: the activity a tapped
notification starts. It is not exported, so no other app can start it, and your app does not declare or start it.

### Initialising

Initialise push in your `Application`'s `onCreate`, next to the SDK itself. A message can start your app's process
with no activity on the screen, and `Application.onCreate` is the code that runs then.

```kotlin
class PushExampleApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        // Android has notification channels from 8.0 on
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CountlyPush.CHANNEL_ID, "Messages", NotificationManager.IMPORTANCE_DEFAULT)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val config = CountlyConfig(this, "YOUR_APP_KEY", "https://your.countly.server")
        Countly.sharedInstance().init(config)

        val pushConfig = CountlyConfigPush(this)
            .enableRecommendedSecuritySettings(listOf(MainActivity::class.java.name))
        CountlyPush.init(pushConfig)

        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            CountlyPush.onTokenRefresh(token)
        }
    }
}
```

- **The channel.** From Android 8.0 on the SDK posts its notifications in the channel `CountlyPush.CHANNEL_ID`, which
  your app creates: its name, its importance and its sound are yours to choose. A notification's sound is the
  channel's; a sound named in the message is not applied. Android 7 has no channels: there a notification has the
  sound its message names. An app with a minSdk of 26 or more leaves the version check out.
- **The two inits** can come in either order. A token that reaches the SDK before both are done is kept and sent then.
- **The token at the start.** Firebase calls your service with a token only when the token is new. Asking for it at
  each start also covers an app that had its token before it had Countly. The SDK sends the same token for the same
  user once a minute at most, so the extra call costs nothing.

### The messaging service

```kotlin
class ExampleMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        CountlyPush.onTokenRefresh(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val countlyMessage = CountlyPush.decodeMessage(message.data)
        if (countlyMessage == null) {
            // not a message of the Countly server: handle it as your app's own
            return
        }
        CountlyPush.displayMessage(this, countlyMessage, R.drawable.ic_notification, null)
    }
}
```

`decodeMessage` returns `null` for data that is not a message of the Countly server. `displayMessage` shows a message
as a dialog over the current activity while your app is in the foreground, and as a notification otherwise. It returns
`true` when the message is on its way to the screen, `false` when it can not be shown now, and `null` when there is
nothing to show: a message without text, or no push consent. A message is shown as a dialog only once
`CountlyPush.init` has found a provider; before that every message becomes a notification.

The third argument is the small icon of the notification. The last one is the intent a tap on the notification
starts when the message has no link: `null` starts your app's launch activity. The intent is started in a new task,
and of the flags you set on it that is the only one it keeps. An app without a launch activity has to pass an intent
that names one of its activities. Without one a tap on its notifications does nothing at all: no action is recorded,
and a link is not opened either.

A notification's picture and large icon are downloaded before it is posted, for eight seconds at most; when they do
not arrive in time, or are not pictures, the notification is posted without them. They are read from `http` and
`https` addresses only, and a plain `http` address needs a network security configuration of your app that permits
cleartext traffic to its host. A redirect is followed up to five times, though not from `http` to `https` or back.
With certificate or public key pinning, a picture on the SDK's own server is read only when the server passes the
pins, also when a redirect leads there. A large icon that is not such an address is taken as the name of a drawable
or mipmap resource of your app.
`CountlyPush.setNotificationAccentColor` sets the notifications' accent colour; the system shows it opaque whatever
alpha it is given.

Firebase's library marks `onNewToken` and `FirebaseMessaging.getToken` as deprecated from version 25.1.0 on, in favour
of a registration by installation ID that an app turns on in its manifest. This guide uses the token, as the Countly
Android SDK's guide does. Whether a Countly server can send to an installation ID was not tried.

## Consent

When your app requires consent, push needs the `push` consent (`Countly.CountlyFeatureNames.push`). The token is sent
once the consent is given; one that arrived before is kept until then. When the consent is removed, the server is
told so and drops the token, and a message that still arrives is not shown.

A message can arrive while the SDK is not initialised, in an app that initialises it later than `Application.onCreate`.
The SDK then goes by the push consent it stored. When consent is not required, it stores at each init that the push
consent is given; `CountlyConfig.disableStoringDefaultPushConsent()` turns that off, and such a message is then not
shown. `halt()` removes the stored consent with everything else the SDK stored, so a message that arrives after it is
not shown until the next init; a token that arrives after it is kept and sent at that init.

## Taps, links and what they may open

A tap on a notification, on one of its buttons, or on a button of the dialog records a `[CLY]_push_action` event with
the message's ID and the index of what was tapped: 0 for the message itself, 1 and up for its buttons. Then the link
of the message or of the button is opened; a message without a link starts the intent given to `displayMessage`.

The dialog itself can not be tapped, only its buttons, and it shows the first two buttons of a message. A message
without buttons gets an OK button when it has a link and no picture, which records index 0 and opens the link. One
with a text only is recorded with index 0 when its dialog is shown. One with a picture and no buttons is shown
without a button: its link is not opened and nothing is recorded. The Countly Android SDK's dialog is the same.

```kotlin
val pushConfig = CountlyConfigPush(application)
    .enableRecommendedSecuritySettings(listOf(MainActivity::class.java.name))
    .setAllowedIntentSchemes(listOf("https", "myapp"))
    .setNotificationButtonURLHandler { url, context ->
        // open the link in the app and return true, or return false to have the SDK open it
        false
    }
CountlyPush.init(pushConfig)
```

- **`enableRecommendedSecuritySettings`** takes the full class names of the activities a tap may start. With it, the
  intent of a notification has to name one of them; a tap on a notification whose intent names anything else is
  dropped: nothing is recorded and nothing is opened, its link included. So list your launch activity when you pass
  `null` as the intent, under the name your app's launcher entry has: when that entry is an `activity-alias`, the
  alias's name. Without the setting the intent still has to name an activity of your own app.
- **`setAllowedIntentSchemes`** narrows the links that are opened to the schemes you list. Without it every scheme is
  opened but `file`, `content`, `javascript`, `jar`, `zip`, `intent` and `data`.
- **`setNotificationButtonURLHandler`** lets your app open a link itself, a deep link into one of its screens for
  example. The action is recorded whether or not the handler takes the link.

A tap can come while the SDK is not initialised, in a process the tap itself started and in an app that initialises
the SDK later than `Application.onCreate`. The link is opened all the same, and the action is kept and recorded at
the next init, with the push consent that init has. An app that requires consent gives the push consent in its
config (`setConsentEnabled`): a consent given after init comes too late for the kept action, which is dropped.

## Showing a message yourself

To show a message your own way, decode it and record the taps yourself:

```kotlin
val message = CountlyPush.decodeMessage(data) ?: return
// show the message your own way, then record what the user tapped
message.recordAction(context) // the message itself
message.recordAction(context, 1) // its first button
```

`CountlyPush.displayNotification` and `CountlyPush.displayDialog` show a decoded message in one of the two ways
whatever state the app is in.

## Huawei Push Kit

With Huawei's push kit in the app, name it as the provider, and say so with each token your `HmsMessageService` gets:

```kotlin
val pushConfig = CountlyConfigPush(application)
    .setProvider(Countly.CountlyMessagingProvider.HMS)
CountlyPush.init(pushConfig)

// in your HmsMessageService's onNewToken
CountlyPush.onTokenRefresh(token, Countly.CountlyMessagingProvider.HMS)
```

Hand the data of a received message to `displayMessage` as a `Map<String, String>`, as with Firebase. With this
provider the SDK also asks the push kit for the token itself, when push consent is given and it has none yet. An app
with both libraries gets Firebase unless it names HMS.

## Not verified on a device

The SDK's tests run on the JVM with Android's classes simulated. With the [sample app](../sample/README.md) on an
emulator, a message's data that the app itself hands to the SDK was tried: the dialog, the notification with its
picture and buttons, the taps that record the action and open the link, a tap that starts the app's process, a link
with a refused scheme, and the push consent. These were not tried:

- a message sent by a Countly server through FCM to a device, and a token registered that way;
- anything on a Huawei device, the push kit's token request on its EMUI versions included;
- how the notifications and the dialog look on the devices of different makers.

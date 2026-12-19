# Privacy options

Options for an app that tells the server, and the network on the way to it, as little as it can: a proxy for every
request, an onion URL for a server that is reached through Tor, an offset that hides the device's clock, and device
metrics without the carrier. Each is off until the app asks for it. The proxy, the onion URL and the offset are this
SDK's own: the Android SDK has none of the three.

## A proxy

`setProxy` sends every request of the SDK through a proxy:

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    .setProxy("socks5://127.0.0.1:9050")
Countly.sharedInstance().init(config)
```

The proxy is a text:

| Text | Meaning |
|---|---|
| `socks5://host:port` | A SOCKS5 proxy. It is handed the server's host name, so the device looks no name up itself. |
| `http://host:port` or `host:port` | An HTTP proxy. A request to an `https` server passes through it as a tunnel. |
| null or a blank text | No proxy of the app's: requests go the way the device's network settings send them. |
| Any other text | Nothing is sent, see [Holding requests](#holding-requests). |

The host is a name, an IPv4 address or an IPv6 address in brackets, and the port, 1 to 65535, has to be there. A
proxy that asks for a user name and a password is not supported.

A proxy that cannot be reached, or that answers that it cannot connect, fails the request: the SDK does not send
without its proxy. Two things depend on the platform:

- **A server on the device itself, on iOS.** iOS does not ask a SOCKS5 proxy for a server whose URL gives an
  address of the device itself (`127.0.0.0/8`, `::1`, `0.0.0.0`) or of its link (`169.254.0.0/16`): a request to
  one goes straight. A server that the URL names, or one at any other address, goes through the proxy.
- **The user name a SOCKS5 proxy can ask for, on Android and the JVM.** There the platform offers a SOCKS5 proxy
  to log in with a user name and a password, and a proxy that takes the offer is sent a user name with an empty
  password: the text `root` on Android, the name of the operating system's account on the JVM. Tor takes the offer
  unless its SOCKS port has the `PreferSOCKSNoAuth` flag, and keeps streams with different logins on different
  circuits. iOS does not make the offer.

The proxy can be changed while the SDK runs:

```kotlin
val requestQueue = Countly.sharedInstance().requestQueue()
requestQueue.setProxy("http://proxy.example:8080")
val proxy = requestQueue.getProxy() // the text as it was set
requestQueue.setProxy(null) // no proxy
```

A change holds from the next request on. A request that is on its way ends on the way it left, and the requests
that are stored follow the proxy in force when they are sent. The SDK does not store the proxy: give the config the
proxy at every start.

The proxy carries everything the SDK sends: the stored requests, remote config, the behavior settings, the health
check, feedback widget data and the probes of the connection test, with the redirects of each. Two things go past
it:

- **The pictures of push notifications.** On Android the SDK reads a notification's picture and large icon over a
  connection of its own, and on iOS the notification service extension downloads the attachment.
- **What the app loads itself**, such as a page it opens for a feedback widget.

### Holding requests

While the proxy text is not one the SDK can read as a proxy, nothing is sent. Requests stay stored, within the
limits of the request queue, and go out once a proxy that can be read, or none, is set. What the SDK fetches and
sends by itself at its start waits in the same way and goes out then: the behavior settings, the remote config
values when automatic downloads are on, and the health check. Calls that wait for the server's answer, such as a
remote config download the app asks for, end with an error. The SDK logs an error when it is given such a text,
without the text itself.

An app that must not send before its proxy is known uses this: it starts the SDK with a text that names no proxy,
and sets the proxy when it has one.

### What was tried

With the [sample app](../sample/README.md), a logging proxy on the same machine and a local server, on an Android
emulator and on an iOS simulator: every request arrived through the HTTP proxy and through the SOCKS5 proxy, which
was handed the server's name, and nothing arrived while the proxy text named no proxy. On the iOS simulator the
system's resolver was asked for no name while requests went through either kind of proxy. The tests of the SDK
cover a proxy that is not there, one whose host is not found and one that refuses to connect, on the JVM, on the
Android host and on the iOS simulator. Not tried: a phone. [What was tried with Tor](#what-was-tried-with-tor) is
below.

## Tor and the onion URL

A server that is also an onion service has two addresses. `setServerURLOnion` gives the SDK the onion one, and the
app says with its proxy when requests go to it, as it does for the proxy Tor offers:

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    .setServerURLOnion("http://youronionaddress.onion")
    .setProxy("tor is starting") // names no proxy, so nothing is sent yet
Countly.sharedInstance().init(config)

// once Tor listens for SOCKS connections
Countly.sharedInstance().requestQueue().setProxy("socks5://127.0.0.1:$torSocksPort", useOnionUrl = true)
```

- `setProxy(proxy, useOnionUrl = true)` sends every request to the onion URL. `setProxy(proxy)`, as
  `useOnionUrl = false`, sends every request to the server URL. The SDK does not take a SOCKS5 proxy for the one of
  Tor: only the app knows where its proxy leads.
- The proxy and the choice change in one call: no request goes through one proxy to the URL chosen for another. A
  stored request goes where the choice in force says when it is sent.
- The config takes the same two: `setProxy(proxy, useOnionUrl)`.
- The choice is taken as it is, whatever kind the proxy is. `useOnionUrl = true` sends to the onion URL through an
  HTTP proxy and without a proxy too, for an app that reaches Tor through an HTTP proxy, or on a device whose whole
  network is Tor's.
- Without an onion URL, every request goes to the server URL. `useOnionUrl = true` then logs a warning, as the
  choice is not followed.
- A text that names no proxy holds the requests whatever the choice.
- With an onion URL set, the log says where requests go, at init and after each `setProxy` call, as an info line:
  `Requests go to the onion URL` or `Requests go to the server URL`. A proxy set without the choice sends to the
  server URL, also after the onion URL was chosen, and this line shows it. While the requests are held, the log has
  neither the line nor the warning.
- The onion URL names the same server as the server URL: a proxy change sends the server nothing and downloads
  nothing again, apart from what waited while nothing could be sent, see [Holding requests](#holding-requests).
  `changeServerUrl` changes the server URL and leaves the onion URL.
- The onion URL is an `http` or `https` URL; `init` throws an `IllegalArgumentException` for any other text. Null or
  a blank text means none.
- With certificate or public key pinning the onion URL has to be `https`, as the server URL has to be, and `init`
  throws for one that is not.
- A plain `http` onion URL needs what any plain `http` address needs: on Android a network security configuration
  that permits cleartext traffic to its host, on iOS an App Transport Security exception for it.

### A SOCKS5 proxy that is not Tor's

Only the proxy of Tor reaches an onion service. An app whose users run Tor or name a SOCKS5 proxy of their own sets
each with its choice:

```kotlin
val requestQueue = Countly.sharedInstance().requestQueue()
// Tor: to the onion URL
requestQueue.setProxy("socks5://127.0.0.1:$torSocksPort", useOnionUrl = true)
// a proxy the user named: to the server URL
requestQueue.setProxy(userProxy, useOnionUrl = false)
```

### What was tried with Tor

With Tor 0.4.9 as a private Tor network on the same machine, its onion service in front of a Countly server, on the
JVM and on an iOS simulator:

- With the onion URL chosen, every request arrived through the onion service, and Tor was asked to connect nowhere
  else.
- With Tor's proxy and no choice, every request arrived at the server URL through an exit, which Tor was handed the
  server's name for.
- While the proxy text named no proxy, Tor was asked for no connection and nothing arrived. Once Tor's proxy was set
  with the choice, what had been recorded arrived through the onion service.

On the JVM, sessions, events, views, crashes, user profiles, performance traces, consent, device ID changes and a
remote config download also went through the onion service. Not tried: the public Tor network, Android on an
emulator or a phone, an iPhone, and an app on iOS: the test program that ran on the simulator has no App Transport
Security settings.

## The timestamp offset

The times of an app's requests, set against the times the server receives them, show how the device's clock runs.
`setTimestampOffset` moves every time the SDK sends back by a number of milliseconds:

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    .setTimestampOffset(offsetMs)
Countly.sharedInstance().init(config)

// a device ID that starts as another user, with an offset of its own
Countly.sharedInstance().deviceId().changeWithoutMerge(nextDeviceId, nextOffsetMs)
```

- **What moves:** the timestamp, hour and day of week of requests and events, the time inside the IDs of events and
  views, the start and end of performance traces, the times of the log lines and of the connection test report the
  server asks for, and the times the app gives: those of past events, of network traces and of the app's start.
- **What does not:** the time zone, every duration, and the dump of a native crash on Android, which holds the
  time it was written.
- The offset is zero or more milliseconds. A negative one is ignored with a warning, and a time that would move
  before 1970 is sent as zero.
- `changeWithoutMerge(deviceId, timestampOffsetMs)` makes the offset the next ID's: what was recorded under the
  current ID is sent with the current offset. A call that changes no ID changes no offset.
- With an offset the next ID starts apart from the current one: the views that are open end under the current ID,
  the timed events that are running are cancelled, and no event of the next ID names an event or a view from
  before the change. `changeWithoutMerge(deviceId)` without an offset keeps all of these, as the Android SDK does.
- What the two IDs share is what describes the device: its metrics, the address its requests come from, and the
  push token, which is the same when it is registered for the next ID. A performance trace, or a session the app
  controls itself, that runs across the change goes on and is reported under the next ID with its whole duration.
- When the call ends temporary ID mode, nothing is ended or cancelled, and the requests held there keep the times
  they were given, so that ID has times under both offsets.
- The SDK does not store the offset: give the config the offset in force at every start.
- `setRequestDropAgeHours` measures a stored request's age on the moved clock. A request stored under one offset
  and checked under a smaller one counts as older by the difference, and under a larger one as younger.

## Leaving out the carrier

A metric that the app's `MetricProvider` gives as an empty text is left out of the device metrics. This leaves out
the carrier's name:

```kotlin
val config = CountlyConfig("YOUR_APP_KEY", "https://your.countly.server")
    .setMetricProvider(object : MetricProvider {
        override fun getCarrier() = ""
    })
```

## Device metrics with remote config

A remote config download carries the device metrics, which the server uses for the conditions of its values, when
the consent for `sessions` or the one for `metrics` is given. An app that gives `metrics` without `sessions` gets
values for its device that way without starting sessions.
